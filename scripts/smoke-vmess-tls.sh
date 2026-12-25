#!/usr/bin/env bash
# Cross-platform port of scripts/smoke-vmess-tls.ps1 (Linux, macOS, Git Bash).
#
# Starts an Xray VMess+TLS+WS server and a sing-box client on 127.0.0.1, sends
# one HTTP request through the mixed inbound to a tiny local origin server, and
# checks the response. This exercises TLS/VMess negotiation, not just config
# parsing.
#
# Requires: bash, python3 (port picking + origin server), curl.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SMOKE_DIR="$SCRIPT_DIR/smoke/vmess-tls"

SING_BOX=""
XRAY=""
TIMEOUT_SECONDS=20
KEEP_TEMP=0

usage() {
    cat <<'USAGE'
Usage: scripts/smoke-vmess-tls.sh --sing-box PATH --xray PATH [--timeout SECONDS] [--keep-temp]
USAGE
}

while [ $# -gt 0 ]; do
    case "$1" in
        --sing-box) SING_BOX="${2:-}"; shift 2 ;;
        --xray) XRAY="${2:-}"; shift 2 ;;
        --timeout) TIMEOUT_SECONDS="${2:-}"; shift 2 ;;
        --keep-temp) KEEP_TEMP=1; shift ;;
        -h|--help) usage; exit 0 ;;
        *) echo "Unknown argument: $1" >&2; usage >&2; exit 2 ;;
    esac
done

if [ -z "$SING_BOX" ] || [ -z "$XRAY" ]; then
    echo "Both --sing-box and --xray are required" >&2
    usage >&2
    exit 2
fi
for bin in "$SING_BOX" "$XRAY"; do
    if [ ! -x "$bin" ] && [ ! -f "$bin" ]; then
        echo "Path not found: $bin" >&2
        exit 2
    fi
done
if ! command -v python3 >/dev/null 2>&1; then
    echo "python3 is required for the runtime smoke test" >&2
    exit 2
fi
if ! command -v curl >/dev/null 2>&1; then
    echo "curl is required for the runtime smoke test" >&2
    exit 2
fi

# Xray is a native binary: when this script runs under Git Bash/MSYS on Windows
# it needs Windows-style paths inside the JSON config.
native_path() {
    case "$(uname -s)" in
        MINGW*|MSYS*|CYGWIN*) (cd "$(dirname "$1")" && printf '%s/%s' "$(pwd -W)" "$(basename "$1")") ;;
        *) printf '%s' "$1" ;;
    esac
}

free_port() {
    python3 - <<'PY'
import socket
s = socket.socket()
s.bind(("127.0.0.1", 0))
print(s.getsockname()[1])
s.close()
PY
}

port_open() {
    python3 - "$1" <<'PY'
import socket, sys
s = socket.socket()
s.settimeout(0.3)
try:
    s.connect(("127.0.0.1", int(sys.argv[1])))
except OSError:
    sys.exit(1)
finally:
    s.close()
PY
}

wait_for_port() {
    local port="$1" seconds="$2" name="$3"
    local deadline=$(( $(date +%s) + seconds ))
    while [ "$(date +%s)" -lt "$deadline" ]; do
        if port_open "$port"; then
            return 0
        fi
        sleep 0.25
    done
    echo "Timed out waiting for $name on 127.0.0.1:$port" >&2
    return 1
}

render_template() {
    # render_template SRC DST KEY=VALUE...
    local src="$1" dst="$2"
    shift 2
    python3 - "$src" "$dst" "$@" <<'PY'
import sys
src, dst = sys.argv[1], sys.argv[2]
text = open(src, encoding="utf-8").read()
for pair in sys.argv[3:]:
    key, _, value = pair.partition("=")
    text = text.replace(key, value)
open(dst, "w", encoding="utf-8", newline="\n").write(text)
PY
}

log_tail() {
    local path="$1"
    if [ -f "$path" ]; then
        echo "--- $path ---" >&2
        tail -n 30 "$path" >&2 || true
    fi
}

# On Git Bash TMPDIR is a Windows path (C:\...); keep the scratch directory
# POSIX-shaped so native tools and rm agree on it.
TMP_ROOT="${TMPDIR:-/tmp}"
case "$TMP_ROOT" in *\\*|*:*) TMP_ROOT="/tmp" ;; esac
WORK_DIR="$(mktemp -d "$TMP_ROOT/nb4a-vmess-smoke-XXXXXX")"
SERVER_PID=""
CLIENT_PID=""
ORIGIN_PID=""
PASSED=0

cleanup() {
    for pid in "$CLIENT_PID" "$SERVER_PID" "$ORIGIN_PID"; do
        if [ -n "$pid" ]; then
            kill "$pid" 2>/dev/null || true
            wait "$pid" 2>/dev/null || true
        fi
    done
    if [ "$PASSED" -eq 1 ] && [ "$KEEP_TEMP" -eq 0 ]; then
        rm -rf "$WORK_DIR" 2>/dev/null || true
    elif [ "$PASSED" -eq 0 ]; then
        echo "Leaving logs in $WORK_DIR" >&2
    else
        echo "Kept temp files in $WORK_DIR"
    fi
}
trap cleanup EXIT

VMESS_PORT="$(free_port)"
MIXED_PORT="$(free_port)"
ORIGIN_PORT="$(free_port)"
WS_PATH="/$(python3 -c 'import uuid; print(uuid.uuid4().hex)')"

CERT_PATH="$(native_path "$SMOKE_DIR/cert.pem")"
KEY_PATH="$(native_path "$SMOKE_DIR/key.pem")"

render_template "$SMOKE_DIR/server.template.json" "$WORK_DIR/xray-server.json" \
    "__VMESS_PORT__=$VMESS_PORT" \
    "__WS_PATH__=$WS_PATH" \
    "__ORIGIN_PORT__=$ORIGIN_PORT" \
    "__CERT_PATH__=$CERT_PATH" \
    "__KEY_PATH__=$KEY_PATH"
render_template "$SMOKE_DIR/client.template.json" "$WORK_DIR/sing-box-client.json" \
    "__VMESS_PORT__=$VMESS_PORT" \
    "__MIXED_PORT__=$MIXED_PORT" \
    "__WS_PATH__=$WS_PATH"

cat > "$WORK_DIR/origin.py" <<'PY'
import sys
from http.server import BaseHTTPRequestHandler, HTTPServer

BODY = b"nb4a-smoke-ok"

class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        self.send_response(200)
        self.send_header("Content-Type", "text/plain")
        self.send_header("Content-Length", str(len(BODY)))
        self.end_headers()
        self.wfile.write(BODY)

    def log_message(self, *args):
        pass

HTTPServer(("127.0.0.1", int(sys.argv[1])), Handler).serve_forever()
PY
python3 "$WORK_DIR/origin.py" "$ORIGIN_PORT" >"$WORK_DIR/origin.log" 2>&1 &
ORIGIN_PID=$!

"$XRAY" run -c "$WORK_DIR/xray-server.json" \
    >"$WORK_DIR/xray.out.log" 2>"$WORK_DIR/xray.err.log" &
SERVER_PID=$!

if ! wait_for_port "$VMESS_PORT" "$TIMEOUT_SECONDS" "Xray VMess inbound"; then
    log_tail "$WORK_DIR/xray.err.log"
    exit 1
fi
if ! wait_for_port "$ORIGIN_PORT" "$TIMEOUT_SECONDS" "local origin server"; then
    log_tail "$WORK_DIR/origin.log"
    exit 1
fi

"$SING_BOX" run -c "$WORK_DIR/sing-box-client.json" \
    >"$WORK_DIR/sing-box.out.log" 2>"$WORK_DIR/sing-box.err.log" &
CLIENT_PID=$!

if ! wait_for_port "$MIXED_PORT" "$TIMEOUT_SECONDS" "sing-box mixed inbound"; then
    log_tail "$WORK_DIR/sing-box.err.log"
    exit 1
fi

RESPONSE_FILE="$WORK_DIR/response.txt"
CURL_ERR="$WORK_DIR/curl.err.log"
export NO_PROXY=""
export no_proxy=""
STATUS=""
CURL_EXIT=0
STATUS="$(curl --silent --show-error --max-time 15 \
    --proxy "http://127.0.0.1:$MIXED_PORT" \
    --output "$RESPONSE_FILE" --write-out '%{http_code}' \
    "http://127.0.0.1:$ORIGIN_PORT/smoke" 2>"$CURL_ERR")" || CURL_EXIT=$?
BODY=""
if [ -f "$RESPONSE_FILE" ]; then
    BODY="$(tr -d '\r\n' < "$RESPONSE_FILE")"
fi

if [ "$CURL_EXIT" -ne 0 ] || [ "$STATUS" != "200" ] || [ "$BODY" != "nb4a-smoke-ok" ]; then
    cat "$CURL_ERR" >&2 || true
    log_tail "$WORK_DIR/xray.err.log"
    log_tail "$WORK_DIR/sing-box.err.log"
    echo "FAIL: VMess smoke failed: curl exit=$CURL_EXIT status=$STATUS body='$BODY'" >&2
    exit 1
fi

PASSED=1
echo "PASS: VMess + TLS + WS + aes-128-gcm returned HTTP $STATUS and body '$BODY'"
