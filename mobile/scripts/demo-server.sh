#!/bin/sh
# Starts a Fond server with the demo recipes, for the apps' tests in CI:
#   sh mobile/scripts/demo-server.sh [port]
# Builds the web client and the server, starts it in the background (log in server.log) and fills it
# with scripts/seed_demo.py (user "adam", password "demo-password"). Run from the repository's top folder.
set -eu
port="${1:-8080}"
(cd web && npm ci --no-audit --no-fund && npm run build)
go build -o "${RUNNER_TEMP:-/tmp}/fond-server" ./cmd/fond
data="${RUNNER_TEMP:-/tmp}/fond-demo-data"
rm -rf "$data" && mkdir -p "$data"
FOND_DATA="$data" FOND_ADDR=":$port" nohup "${RUNNER_TEMP:-/tmp}/fond-server" > server.log 2>&1 &
for i in $(seq 1 60); do curl -sf "http://localhost:$port/healthz" > /dev/null && break; sleep 1; done
python3 scripts/seed_demo.py "http://localhost:$port"
