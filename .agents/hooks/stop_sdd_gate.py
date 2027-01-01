#!/usr/bin/env python3
"""Stop hook: enforces SDD + automated test verification before concluding production code edits."""

import json
import os
import subprocess
import sys

PROTECTED_BRANCHES = {"master", "main", "develop"}


def emit(decision: str, reason: str = "") -> None:
    payload = {"decision": decision}
    if reason:
        payload["reason"] = reason
    print(json.dumps(payload))
    sys.exit(0)


def current_branch(cwd: str) -> str:
    try:
        proc = subprocess.run(
            ["git", "-C", cwd, "rev-parse", "--abbrev-ref", "HEAD"],
            capture_output=True,
            text=True,
            timeout=5,
        )
        return proc.stdout.strip() if proc.returncode == 0 else ""
    except Exception:
        return ""


def main() -> None:
    try:
        data = json.load(sys.stdin)
    except Exception:
        emit("allow")

    # Never loop or interfere with errors / cancellations / non-normal stops.
    if data.get("terminationReason") != "NO_TOOL_CALL":
        emit("allow")
    if data.get("continuationActive"):
        emit("allow")
    if (data.get("executionNum") or 0) > 1:
        emit("allow")

    art_dir = data.get("artifactDirectoryPath")
    if not art_dir:
        emit("allow")

    s_path = os.path.join(art_dir, "scratch", ".sdd_guardrail_state.json")
    if not os.path.exists(s_path):
        emit("allow")

    try:
        with open(s_path, "r", encoding="utf-8") as f:
            state = json.load(f)
    except Exception:
        emit("allow")

    prod_files = state.get("prodFiles") or []
    if not prod_files:
        emit("allow")

    # Avoid re-firing on the exact same set of production files.
    already_checked = set(state.get("gateTriggeredFor") or [])
    new_prod_files = [p for p in prod_files if p not in already_checked]
    if not new_prod_files:
        emit("allow")

    issues = []
    if not state.get("testsPassed"):
        issues.append(
            "Automated Gradle tests have not passed since the last production code edit. "
            "Run the verification suite (`:composeApp:desktopTest :composeApp:testAndroidHostTest :app:assembleDebug` with JBR 21 JAVA_HOME)."
        )

    if not state.get("testFiles") and not state.get("specFiles"):
        issues.append(
            "No test files or spec/traceability docs (`specs/*.md`, `docs/TESTING.md`) were updated alongside production edits. "
            "Verify whether `REQ-XXX` specs, `docs/TESTING.md`, tests, or adjacent KDoc/comments need updating."
        )

    branch = current_branch(data.get("cwd") or ".")
    if branch in PROTECTED_BRANCHES:
        issues.append(
            f"You are currently on protected branch '{branch}'. Confirm with the user or switch to a 'tn/<topic>' branch before committing."
        )

    if state.get("uiFiles") and not state.get("visualChecked"):
        issues.append(
            "UI files were modified without a live emulator/simulator visual check (`android screen` or `xcrun simctl io booted screenshot`). "
            "Run a visual check if an emulator/simulator is available, or note it clearly for the user."
        )

    if not issues:
        emit("allow")

    # Mark these files so we only prompt once for this batch.
    state["gateTriggeredFor"] = sorted(already_checked.union(prod_files))
    try:
        with open(s_path, "w", encoding="utf-8") as f:
            json.dump(state, f, indent=2)
    except Exception:
        pass

    bullet_list = "\n".join(f"- {item}" for item in issues)
    emit(
        "continue",
        f"SDD & Verification Gate (touched production files: {', '.join(new_prod_files)}):\n{bullet_list}",
    )


if __name__ == "__main__":
    main()
