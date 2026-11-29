#!/usr/bin/env bash
# B300: run the Maven quality gate in a pi-style empty environment.
set -euo pipefail

REPO="$(cd "$(dirname "$0")" && pwd)"
MVNW="${MVNW:-$REPO/mvnw}"
TMP_ROOT="${GATE_TMP_ROOT:-$(mktemp -d)}"
SENTINEL="$TMP_ROOT/.pi-gate-owned"

cleanup() {
    local code=$?
    trap - EXIT
    if [[ "${PI_TEST_DROP_SENTINEL:-}" == "1" ]]; then
        rm -f "$SENTINEL"
    fi
    if [[ ! -f "$SENTINEL" ]]; then
        echo "[hermetic] cleanup refused: ownership sentinel missing" >&2
        exit 1
    fi
    rm -rf "$TMP_ROOT"
    exit "$code"
}

mkdir -p "$TMP_ROOT"
touch "$SENTINEL"
trap cleanup EXIT

read -r -a mvn_cmd <<< "$MVNW"
test_env=(
    "PATH=$PATH"
    "HOME=${HOME:-$TMP_ROOT/home}"
    "JAVA_HOME=${JAVA_HOME:-}"
    "MAVEN_OPTS=${MAVEN_OPTS:---enable-native-access=ALL-UNNAMED}"
    "TZ=UTC"
    "GIT_CONFIG_NOSYSTEM=1"
    "GIT_CONFIG_GLOBAL=/dev/null"
    "GIT_TERMINAL_PROMPT=0"
    "GIT_ASKPASS=$TMP_ROOT/git-askpass"
    "PI_NO_LOCAL_LLM=1"
    "AWS_EC2_METADATA_DISABLED=true"
)
for name in SystemRoot SYSTEMROOT WINDIR COMSPEC PATHEXT USERPROFILE CI GITHUB_ACTIONS \
        PI_TEST_ENV_DUMP PI_TEST_ARGS_LOG; do
    if [[ -n "${!name:-}" ]]; then
        test_env+=("$name=${!name}")
    fi
done

: > "$TMP_ROOT/git-askpass"
echo "[hermetic] clean verify in isolated environment"
env -i "${test_env[@]}" "${mvn_cmd[@]}" clean verify --batch-mode
