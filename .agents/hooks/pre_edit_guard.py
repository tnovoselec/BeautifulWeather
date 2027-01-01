#!/usr/bin/env python3
"""PreToolUse hook for write_file / edit_file: prevents writing secrets into tracked files."""

import json
import os
import re
import sys

SENSITIVE_LOCAL_FILES = re.compile(r"(^|/)local\.properties$|\.(keystore|jks|pem|p12)$", re.IGNORECASE)

SECRET_CONTENT_PATTERNS = [
    ("OpenWeatherMap APPID", re.compile(r"APPID=[a-fA-F0-9]{20,}")),
    ("OPENWEATHER_API_KEY literal", re.compile(r"OPENWEATHER_API_KEY\s*=\s*['\"]?[a-fA-F0-9]{20,}")),
    ("Signing password literal", re.compile(r"UPLOAD_(STORE|KEY)_PASSWORD\s*=\s*[^\s\"'<]{4,}")),
    ("Private key block", re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY-----")),
]


def emit(payload: dict) -> None:
    print(json.dumps(payload))
    sys.exit(0)


def extract_written_texts(args: dict) -> list[str]:
    texts = []
    for key in ("Content", "Replacement"):
        val = args.get(key)
        if isinstance(val, str):
            texts.append(val)
    edits = args.get("Edits")
    if isinstance(edits, list):
        for item in edits:
            if isinstance(item, dict) and isinstance(item.get("Replacement"), str):
                texts.append(item["Replacement"])
    return texts


def main() -> None:
    try:
        data = json.load(sys.stdin)
    except Exception:
        emit({"decision": "allow"})

    tool_call = data.get("toolCall") or {}
    args = tool_call.get("args") or {}
    path = args.get("Path") or ""
    cwd = data.get("cwd") or ""

    if not path:
        emit({"decision": "allow"})

    rel_path = os.path.relpath(path, cwd) if cwd and os.path.isabs(path) else path

    # Ask before modifying local.properties or keystore/certificate files.
    if SENSITIVE_LOCAL_FILES.search(rel_path):
        emit({
            "decision": "ask",
            "reason": f"Confirm modifying sensitive local/signing file '{rel_path}'.",
        })

    # Skip scanning files outside the workspace (e.g., artifacts or scratch scripts).
    if cwd and os.path.isabs(path):
        try:
            if os.path.commonpath([os.path.realpath(cwd), os.path.realpath(path)]) != os.path.realpath(cwd):
                emit({"decision": "allow"})
        except ValueError:
            emit({"decision": "allow"})

    # Skip scanning the hook scripts themselves (they contain regex definitions).
    if rel_path.startswith(".agents/hooks/"):
        emit({"decision": "allow"})

    for text in extract_written_texts(args):
        for label, pat in SECRET_CONTENT_PATTERNS:
            if pat.search(text):
                emit({
                    "decision": "deny",
                    "reason": (
                        f"Blocked writing potential secret ({label}) into tracked file '{rel_path}'. "
                        "Keep secrets in local.properties (gitignored) or environment variables."
                    ),
                })

    emit({"decision": "allow"})


if __name__ == "__main__":
    main()
