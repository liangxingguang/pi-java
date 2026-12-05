#!/usr/bin/env bash
# B310: one native smoke entry shared by release-gate.sh, native.yml and the failsafe IT.
# Usage: bash native-smoke.sh "<native binary command>"
set -euo pipefail

if [[ $# -lt 1 ]]; then
    echo "usage: $0 <native-command>" >&2
    exit 2
fi

IFS=' ' read -r -a CMD <<< "$1"
if [[ ${#CMD[@]} -eq 0 ]]; then
    echo "[native-smoke] empty command" >&2
    exit 2
fi

WORK="${NATIVE_SMOKE_WORK:-$(mktemp -d)}"
mkdir -p "$WORK"
AGENT_SQLITE="$WORK/agent-sqlite"
AGENT_JSONL="$WORK/agent-jsonl"
DB="$WORK/session.db"
JSONL_DIR="$WORK/jsonl"
mkdir -p "$AGENT_SQLITE" "$AGENT_JSONL" "$JSONL_DIR"
printf '%s' '{"sessionBackend":"sqlite"}' > "$AGENT_SQLITE/settings.json"
printf '%s' '{}' > "$AGENT_JSONL/settings.json"

AGENT_HELP="$WORK/agent-help"
mkdir -p "$AGENT_HELP"
printf '%s' '{"compaction":{"enabled":true,"reserveTokens":16384,"keepRecentTokens":20000,"modelOverrides":{"faux/small":{"reserveTokens":1024,"keepRecentTokens":512}}}}' > "$AGENT_HELP/settings.json"

COMMON=(--offline --no-extensions --no-mcp --no-tools --no-context-files)

step() {
    local name="$1"
    shift
    echo "[native-smoke] $name"
    "$@" > /dev/null
}

rpc_step() {
    local name="$1" payload="$2" out
    shift 2
    echo "[native-smoke] $name"
    out="$(printf '%s\n' "$payload" | "$@" 2>&1)" || {
        echo "$out" >&2
        return 1
    }
    if [[ "$out" != *'"success":true'* ]]; then
        echo "[native-smoke] $name invalid response: $out" >&2
        return 1
    fi
}

no_slf4j_warning() {
    local name="$1" out
    shift
    echo "[native-smoke] $name"
    out="$("$@" 2>&1)" || {
        echo "$out" >&2
        return 1
    }
    if [[ "$out" == *"SLF4J(W): No SLF4J providers were found"* \
       || "$out" == *"SLF4J(W): Defaulting to no-operation (NOP) logger implementation"* ]]; then
        echo "[native-smoke] $name: SLF4J provider missing: $out" >&2
        return 1
    fi
}

no_slf4j_warning version "${CMD[@]}" --version
rpc_step sqlite_get_state '{"id":"1","type":"get_state"}' \
    "${CMD[@]}" --mode rpc "${COMMON[@]}" --session-id native-smoke-sqlite \
    --agent-dir "$AGENT_SQLITE" --session-dir "$DB"
rpc_step sqlite_clone '{"id":"2","type":"clone"}' \
    "${CMD[@]}" --mode rpc "${COMMON[@]}" --session native-smoke-sqlite \
    --agent-dir "$AGENT_SQLITE" --session-dir "$DB"
rpc_step jsonl_get_state '{"id":"3","type":"get_state"}' \
    "${CMD[@]}" --mode rpc "${COMMON[@]}" --session-id native-smoke-jsonl \
    --agent-dir "$AGENT_JSONL" --session-dir "$JSONL_DIR"
step list_models "${CMD[@]}" --list-models --offline --agent-dir "$AGENT_SQLITE" \
    --no-extensions --no-mcp --no-context-files
# --help 走 ExtensionFlagSupport -> SettingsManager.load(null)，只认 agent-dir 环境变量；
# 用真实用户设置形状覆盖 compaction/modelOverrides 的反序列化与反射登记。
step help_with_compaction_settings env PI_JAVA_CODING_AGENT_DIR="$AGENT_HELP" "${CMD[@]}" --help
