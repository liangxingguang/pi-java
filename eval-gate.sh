#!/usr/bin/env bash
# B300: explicit opt-in entry point for live/host eval calls.
set -euo pipefail

if [[ "${PI_EVAL_GATE:-}" != "1" ]]; then
    echo "[eval-gate] set PI_EVAL_GATE=1 to acknowledge live eval calls" >&2
    exit 1
fi

REPO="$(cd "$(dirname "$0")" && pwd)"
MVNW="${MVNW:-$REPO/mvnw}"
provider="${PI_PROVIDER:-}"
model="${PI_MODEL:-}"
runs="${PI_EVAL_RUNS_PER_VARIANT:-}"
host=0
audit=0
selectors=()

while [[ $# -gt 0 ]]; do
    case "$1" in
        --host) host=1; shift ;;
        --audit) audit=1; shift ;;
        --provider) provider="${2:-}"; shift 2 ;;
        --model) model="${2:-}"; shift 2 ;;
        --runs-per-variant) runs="${2:-}"; shift 2 ;;
        -t|--testNamePattern) selectors+=("$1" "${2:-}"); shift 2 ;;
        -*) echo "[eval-gate] unknown option: $1" >&2; exit 1 ;;
        *) selectors+=("$1"); shift ;;
    esac
done

if [[ "$host" == 1 && "$audit" == 1 ]]; then
    echo "[eval-gate] --host and --audit select different suites" >&2
    exit 1
fi
if [[ -n "$provider" && -z "$model" || -z "$provider" && -n "$model" ]]; then
    echo "[eval-gate] provider/model must be provided together" >&2
    exit 1
fi

exec_args=()
[[ "$host" == 1 ]] && exec_args+=(--host)
[[ "$audit" == 1 ]] && exec_args+=(--audit)
[[ -n "$provider" ]] && exec_args+=(--provider "$provider")
[[ -n "$model" ]] && exec_args+=(--model "$model")
[[ -n "$runs" ]] && exec_args+=(--runs-per-variant "$runs")
exec_args+=("${selectors[@]}")

joined=""
for arg in "${exec_args[@]}"; do
    if [[ -z "$joined" ]]; then joined="$arg"; else joined="$joined $arg"; fi
done

read -r -a mvn_cmd <<< "$MVNW"
"${mvn_cmd[@]}" -q -pl pi-java-evals exec:exec \
    -Dexec.mainClass=com.pijava.evals.cli.EvalCli \
    "-Dexec.args=$joined"
