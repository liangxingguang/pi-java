#!/usr/bin/env bash
# B300: single release entry point. Runs the deterministic quality gate,
# checks the packaged consumer, then optionally smokes a native artifact.
set -euo pipefail

REPO="$(cd "$(dirname "$0")" && pwd)"
MVNW="${MVNW:-$REPO/mvnw}"
GIT="${GIT:-git}"
JAVA_BIN="${JAVA_BIN:-java}"
REPORT_DIR="${GATE_REPORT_DIR:-$REPO/target/release-gate}"
TMP_ROOT="${GATE_TMP_ROOT:-$(mktemp -d)}"
SENTINEL="$TMP_ROOT/.pi-gate-owned"
REQUIRE_NATIVE=0
FAILED_STEP=""
STEPS=()
SPLIT_CMD=()

die() {
    echo "[gate] $*" >&2
    exit 1
}

record() {
    STEPS+=("{\"name\":\"$1\",\"status\":\"$2\"}")
}

split_cmd() {
    IFS=' ' read -r -a SPLIT_CMD <<< "$1"
}

write_report() {
    local code="$1" joined="" version step
    version="$(sed -n 's/.*<version>\(.*\)<\/version>.*/\1/p' "$REPO/pom.xml" | head -1)"
    [[ -n "$version" ]] || version="unknown"
    for step in "${STEPS[@]}"; do
        if [[ -z "$joined" ]]; then joined="$step"; else joined="$joined,$step"; fi
    done
    mkdir -p "$REPORT_DIR"
    printf '{\n  "version":"%s",\n  "exitCode":%d,\n  "failedStep":"%s",\n  "steps":[%s]\n}\n' \
        "$version" "$code" "$FAILED_STEP" "$joined" > "$REPORT_DIR/report.json"
}

cleanup_tmp_root() {
    if [[ -n "${GATE_TMP_ROOT:-}" && ! -f "$SENTINEL" ]]; then
        echo "[gate] cleanup refused: ownership sentinel missing at $SENTINEL" >&2
        return 1
    fi
    rm -rf "$TMP_ROOT"
}

on_exit() {
    local code=$?
    trap - EXIT
    if ! cleanup_tmp_root; then
        code=1
    fi
    write_report "$code"
    exit "$code"
}

gate_step() {
    local name="$1"
    shift
    echo "[gate] $name"
    if "$@"; then
        record "$name" pass
    else
        record "$name" failed
        FAILED_STEP="$name"
        die "$name failed"
    fi
}

require_clean_worktree() {
    local status
    split_cmd "$GIT"
    local git_cmd=("${SPLIT_CMD[@]}")
    if ! status="$("${git_cmd[@]}" status --porcelain 2>&1)"; then
        echo "$status" >&2
        return 1
    fi
    if [[ -n "$status" ]]; then
        echo "[gate] worktree is not clean" >&2
        return 1
    fi
}

require_jdk25() {
    local version
    split_cmd "$JAVA_BIN"
    local java_cmd=("${SPLIT_CMD[@]}")
    if ! version="$("${java_cmd[@]}" -version 2>&1)"; then
        echo "$version" >&2
        return 1
    fi
    if [[ "$version" != *'version "25.'* ]]; then
        echo "[gate] JDK 25 required" >&2
        return 1
    fi
}

run_verify() {
    split_cmd "$MVNW"
    local mvn_cmd=("${SPLIT_CMD[@]}")
    "${mvn_cmd[@]}" clean verify --batch-mode
}

check_dist_install() {
    local archive="${DIST_TAR:-}" matches=() launcher launcher_cmd=() out
    if [[ -z "$archive" ]]; then
        matches=("$REPO"/pi-java-dist/target/dist/*.tar.gz)
        if [[ -e "${matches[0]}" ]]; then
            archive="${matches[0]}"
        fi
    fi
    if [[ ! -f "$archive" ]]; then
        echo "[gate] dist archive not found: ${archive:-<none>}" >&2
        return 1
    fi

    rm -rf "$TMP_ROOT/install"
    mkdir -p "$TMP_ROOT/install"
    tar -xzf "$archive" -C "$TMP_ROOT/install" || return 1
    launcher="$(find "$TMP_ROOT/install" -type f -path '*/bin/pi-java*' -print -quit)"
    if [[ -z "$launcher" ]]; then
        echo "[gate] dist launcher not found in $archive" >&2
        return 1
    fi
    if [[ -x "$launcher" ]]; then
        launcher_cmd=("$launcher")
    else
        launcher_cmd=(bash "$launcher")
    fi

    out="$("${launcher_cmd[@]}" --version 2>&1)" || return 1
    if [[ "$out" != *[0-9]* ]]; then
        echo "[gate] dist --version returned no version" >&2
        return 1
    fi
    out="$(printf '%s\n' '{"id":"1","type":"get_state"}' \
        | "${launcher_cmd[@]}" --mode rpc --offline --no-session --no-extensions \
            --no-mcp --no-tools --no-context-files 2>&1)" || return 1
    if [[ "$out" != *'"success":true'* ]]; then
        echo "[gate] RPC response invalid" >&2
        return 1
    fi
}

smoke_native() {
    local binary="${NATIVE_BIN:-}" candidates=() native_cmd=()
    if [[ -z "$binary" ]]; then
        candidates=("$REPO/pi-java-dist/target/pi-java" "$REPO/pi-java-dist/target/pi-java.exe")
        for candidate in "${candidates[@]}"; do
            if [[ -f "$candidate" ]]; then
                binary="$candidate"
                break
            fi
        done
    fi
    if [[ -z "$binary" ]]; then
        if [[ "$REQUIRE_NATIVE" == 1 ]]; then
            echo "[gate] native artifact required but not found" >&2
            return 1
        fi
        echo "[gate] native artifact absent; skipping"
        record native skipped
        return 0
    fi

    split_cmd "$binary"
    native_cmd=("${SPLIT_CMD[@]}")
    "${native_cmd[@]}" -p "hello" --offline --session-id gate-native-smoke \
        --no-extensions --no-mcp --no-tools --no-context-files > /dev/null
    "${native_cmd[@]}" -p "hello" --offline --session gate-native-smoke \
        --no-extensions --no-mcp --no-tools --no-context-files > /dev/null
    record native pass
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --require-native) REQUIRE_NATIVE=1 ;;
        *) die "unknown argument: $1" ;;
    esac
    shift
done

cd "$REPO"
mkdir -p "$TMP_ROOT"
touch "$SENTINEL"
trap on_exit EXIT

gate_step clean_worktree require_clean_worktree
gate_step jdk25 require_jdk25
gate_step verify run_verify
gate_step dist_install check_dist_install
if ! smoke_native; then
    record native failed
    FAILED_STEP=native
    die "native smoke failed"
fi

echo "[gate] all steps passed"
