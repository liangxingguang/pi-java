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

ROOT="$(cd "$(dirname "$0")" && pwd)"
DIST_JAR="${PI_JAVA_DIST_JAR:-$ROOT/pi-java-dist/target/pi-java.jar}"
JAVA_BIN=""
if command -v java >/dev/null 2>&1; then
    JAVA_BIN=java
elif [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/java" ]]; then
    JAVA_BIN="$JAVA_HOME/bin/java"
elif [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/java.exe" ]]; then
    JAVA_BIN="$JAVA_HOME/bin/java.exe"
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

WEB_AGENT="$WORK/agent-web"
WEB_LOG="$WORK/web.log"
mkdir -p "$WEB_AGENT"
printf '%s' '{}' > "$WEB_AGENT/settings.json"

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

web_smoke() {
    local name="web_protocol" port ws_port token url pid rc=0 log
    port="${NATIVE_WEB_PORT:-$((19000 + $$ % 1000))}"
    ws_port=$((port + 1))
    token="${NATIVE_WEB_TOKEN:-native-smoke-token}"
    url="ws://127.0.0.1:$ws_port/api/ws?token=$token"
    echo "[native-smoke] $name"
    if [[ -z "$JAVA_BIN" ]]; then
        echo "[native-smoke] $name skipped (java not available)"
        return 0
    fi

    PI_JAVA_WEB_TOKEN="$token" "${CMD[@]}" --mode web --port "$port" \
        --agent-dir "$WEB_AGENT" "${COMMON[@]}" > "$WEB_LOG" 2>&1 &
    pid=$!
    if ! "$JAVA_BIN" -cp "$DIST_JAR" com.pijava.dist.NativeWebProbe \
            "$url" "${NATIVE_WEB_PROBE_WAIT:-8}"; then
        echo "[native-smoke] $name probe failed" >&2
        rc=1
    fi
    kill "$pid" 2>/dev/null || true
    wait "$pid" 2>/dev/null || true

    log="$(cat "$WEB_LOG")"
    if [[ "$log" == *"MissingReflectionRegistrationError"* \
       || "$log" == *"Record components not available"* \
       || "$log" == *"UnsupportedFeatureError"* \
       || "$log" == *"Uncaught exception in thread WebSocketWorker"* \
       || "$log" == *"SLF4J(W): No SLF4J providers were found"* ]]; then
        echo "[native-smoke] $name native reflection failure" >&2
        rc=1
    fi
    if [[ $rc -ne 0 ]]; then
        cat "$WEB_LOG" >&2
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
web_smoke
