#!/usr/bin/env python3
"""PostToolUse hook: records touched production/test/spec files and test runs for the Stop gate."""

import json
import os
import re
import sys

PROD_CODE_RE = re.compile(
    r"^(composeApp/src/[^/]*Main/|app/src/main/|iosApp/iosApp/).*\.(kt|swift|xml|plist)$"
)
TEST_CODE_RE = re.compile(
    r"^(composeApp/src/[^/]*Test/|app/src/test/|app/src/androidTest/).*\.kt$"
)
SPEC_OR_DOC_RE = re.compile(r"^(specs/.*\.md|docs/TESTING\.md|docs/adr/.*\.md)$")

GRADLE_TEST_RE = re.compile(r"\bgradlew\b.*(desktopTest|testAndroidHostTest|iosSimulatorArm64Test|testDebugUnitTest|check)\b")
GRADLE_BUILD_RE = re.compile(r"\bgradlew\b.*(assembleDebug|bundleRelease|linkDebugFrameworkIosSimulatorArm64)\b")
XCODE_BUILD_RE = re.compile(r"\bxcodebuild\b.*\bbuild\b")
VISUAL_CHECK_RE = re.compile(r"\b(android\s+(screen|layout)|xcrun\s+simctl\s+io\s+\S+\s+screenshot)\b")


def state_file_path(data: dict) -> str | None:
    art_dir = data.get("artifactDirectoryPath")
    if not art_dir:
        return None
    scratch_dir = os.path.join(art_dir, "scratch")
    os.makedirs(scratch_dir, exist_ok=True)
    return os.path.join(scratch_dir, ".sdd_guardrail_state.json")


def load_state(path: str) -> dict:
    default = {
        "prodFiles": [],
        "uiFiles": [],
        "testFiles": [],
        "specFiles": [],
        "testsPassed": False,
        "visualChecked": False,
        "gateTriggeredFor": [],
    }
    if not os.path.exists(path):
        return default
    try:
        with open(path, "r", encoding="utf-8") as f:
            loaded = json.load(f)
            if isinstance(loaded, dict):
                default.update(loaded)
    except Exception:
        pass
    return default


def save_state(path: str, state: dict) -> None:
    try:
        with open(path, "w", encoding="utf-8") as f:
            json.dump(state, f, indent=2)
    except Exception:
        pass


def main() -> None:
    try:
        data = json.load(sys.stdin)
    except Exception:
        print("{}")
        return

    s_path = state_file_path(data)
    if not s_path:
        print("{}")
        return

    tool_call = data.get("toolCall") or {}
    tname = tool_call.get("name") or ""
    args = tool_call.get("args") or {}
    error = data.get("error") or ""
    cwd = data.get("cwd") or ""

    state = load_state(s_path)

    if tname in ("write_file", "edit_file") and not error:
        raw_path = args.get("Path") or ""
        if raw_path and cwd:
            rel = os.path.relpath(raw_path, cwd).replace(os.sep, "/")
            if PROD_CODE_RE.search(rel):
                if rel not in state["prodFiles"]:
                    state["prodFiles"].append(rel)
                if rel in state["gateTriggeredFor"]:
                    state["gateTriggeredFor"].remove(rel)
                if "/ui/" in rel or rel.endswith("Screen.kt") or rel.endswith("Painter.kt"):
                    if rel not in state["uiFiles"]:
                        state["uiFiles"].append(rel)
                    state["visualChecked"] = False
                # Editing production code invalidates prior test pass.
                state["testsPassed"] = False
            elif TEST_CODE_RE.search(rel):
                if rel not in state["testFiles"]:
                    state["testFiles"].append(rel)
                state["testsPassed"] = False
            elif SPEC_OR_DOC_RE.search(rel):
                if rel not in state["specFiles"]:
                    state["specFiles"].append(rel)

    elif tname == "run_command" and not error:
        cmd = args.get("CommandLine") or ""
        if GRADLE_TEST_RE.search(cmd):
            state["testsPassed"] = True
        if VISUAL_CHECK_RE.search(cmd):
            state["visualChecked"] = True
        if GRADLE_BUILD_RE.search(cmd) or XCODE_BUILD_RE.search(cmd):
            state["lastBuildPassed"] = True

    save_state(s_path, state)
    print("{}")


if __name__ == "__main__":
    main()
