#!/usr/bin/env python3
"""PreToolUse hook for run_command: enforces Gitflow safety and blocks committing secrets."""

import json
import re
import subprocess
import sys

PROTECTED_BRANCHES = {"master", "main", "develop"}

FORBIDDEN_FILE_PATTERNS = [
    re.compile(r"(^|/)local\.properties$"),
    re.compile(r"\.(keystore|jks|pem|p12)$", re.IGNORECASE),
    re.compile(r"(^|/)google-services\.json$"),
]

SECRET_LINE_PATTERNS = [
    ("OpenWeatherMap APPID", re.compile(r"APPID=[a-fA-F0-9]{20,}")),
    ("OPENWEATHER_API_KEY value", re.compile(r"OPENWEATHER_API_KEY\s*=\s*['\"]?[a-fA-F0-9]{20,}")),
    ("Signing password", re.compile(r"UPLOAD_(STORE|KEY)_PASSWORD\s*=\s*\S+")),
    ("Private key block", re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY-----")),
]


def emit(payload: dict) -> None:
    print(json.dumps(payload))
    sys.exit(0)


def run_git(cwd: str, args: list[str]) -> tuple[int, str]:
    try:
        proc = subprocess.run(
            ["git", "-C", cwd, *args],
            capture_output=True,
            text=True,
            timeout=5,
        )
        return proc.returncode, proc.stdout.strip()
    except Exception:
        return 1, ""


def current_branch(cwd: str) -> str:
    rc, out = run_git(cwd, ["rev-parse", "--abbrev-ref", "HEAD"])
    return out if rc == 0 else ""


def check_staged_secrets(cwd: str) -> str | None:
    rc, names_out = run_git(cwd, ["diff", "--cached", "--name-only"])
    if rc == 0 and names_out:
        for path in names_out.splitlines():
            path = path.strip()
            for pat in FORBIDDEN_FILE_PATTERNS:
                if pat.search(path):
                    return f"Staged forbidden secret/keystore file: '{path}'."

    rc, diff_out = run_git(cwd, ["diff", "--cached", "-U0", "--no-color"])
    if rc == 0 and diff_out:
        for line in diff_out.splitlines():
            if not line.startswith("+") or line.startswith("+++"):
                continue
            added = line[1:]
            for label, pat in SECRET_LINE_PATTERNS:
                if pat.search(added):
                    return f"Staged diff appears to contain a secret ({label})."
    return None


def main() -> None:
    try:
        data = json.load(sys.stdin)
    except Exception:
        emit({"decision": "allow"})

    tool_call = data.get("toolCall") or {}
    args = tool_call.get("args") or {}
    cmd = args.get("CommandLine") or ""
    cwd = data.get("cwd") or "."

    if not cmd.strip():
        emit({"decision": "allow"})

    branch = current_branch(cwd)

    # 1. Hard-block force push or hard reset on protected branches.
    if re.search(r"\bgit\s+push\b.*(\s--force\b|\s-f\b|\s--force-with-lease\b)", cmd):
        if branch in PROTECTED_BRANCHES or re.search(r"\b(master|main|develop)\b", cmd):
            emit({
                "decision": "deny",
                "reason": f"Force-pushing to protected branch ('{branch or 'master/develop'}') is blocked by workspace guardrails.",
            })

    if re.search(r"\bgit\s+reset\s+--hard\b", cmd) and branch in PROTECTED_BRANCHES:
        emit({
            "decision": "ask",
            "reason": f"Confirm hard reset on protected branch '{branch}'.",
        })

    # 2. Hard-block staging forbidden secret/keystore files explicitly.
    if re.search(r"\bgit\s+add\b", cmd):
        for pat_str in (r"\blocal\.properties\b", r"\.keystore\b", r"\.jks\b", r"\.pem\b"):
            if re.search(pat_str, cmd, re.IGNORECASE):
                emit({
                    "decision": "deny",
                    "reason": "Staging local.properties or keystore/certificate files is blocked by workspace guardrails.",
                })

    # 3. Inspect git commit commands for staged secrets and protected-branch commits.
    if re.search(r"\bgit\s+commit\b", cmd):
        secret_issue = check_staged_secrets(cwd)
        if secret_issue:
            emit({
                "decision": "deny",
                "reason": f"{secret_issue} Remove it from the index before committing.",
            })

        if branch in PROTECTED_BRANCHES:
            emit({
                "decision": "ask",
                "reason": (
                    f"Attempting to commit directly on protected branch '{branch}'. "
                    "Gitflow prefers a 'tn/<topic>' branch cut from develop. "
                    "Approve only if this is an intentional release/merge commit."
                ),
            })

    # 4. Ask before direct pushes to master/main.
    if re.search(r"\bgit\s+push\b", cmd):
        if branch in {"master", "main"} or re.search(r"\borigin\s+(master|main)\b", cmd):
            emit({
                "decision": "ask",
                "reason": "Confirm pushing directly to production branch (master/main).",
            })

    emit({"decision": "allow"})


if __name__ == "__main__":
    main()
