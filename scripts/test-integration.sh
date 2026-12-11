#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
compose=(docker compose -p paperless-it -f integration/compose.yml)
if [[ -n "${BUILD_CA_FILE:-}" ]]; then
  compose+=(-f compose.build-ca.yml -f integration/build-ca.yml)
fi
cleanup() {
  mkdir -p artifacts
  "${compose[@]}" logs --no-color > artifacts/integration.log 2>&1 || true
  "${compose[@]}" down -v --remove-orphans
}
trap cleanup EXIT
"${compose[@]}" up -d --build --wait --wait-timeout 240
"${compose[@]}" run --build --rm tests
