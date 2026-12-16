#!/usr/bin/env bash
# Creates an isolated dev world for the modular learning/spell debug client.
# The world is a copy of the existing dev server world (never the live one).
set -euo pipefail
cd "$(dirname "$0")/.."

src="run-server/world"
dst="run-debug/saves/LearningDebug"

if [ ! -d "$src" ]; then
  echo "No $src; start ./gradlew runServer once first." >&2
  exit 1
fi

mkdir -p "run-debug/saves"
rm -rf "$dst"
cp -a "$src" "$dst"
printf 'Debug world ready: %s\n' "$dst"
printf 'Run: ./gradlew runClient -PdebugWorld\n'
printf 'Then in game (operator): /learn-debug arena and /learn-debug debug on\n'
