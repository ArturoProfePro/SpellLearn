# Contributing to FreestyleRPG

Thanks for helping improve FreestyleRPG! This project is developed with both human contributors and
AI coding agents. The canonical rules are in [`AGENTS.md`](AGENTS.md); read it and
[`docs/PROJECT_VISION.md`](docs/PROJECT_VISION.md) before opening a PR.

## Quick start

```bash
git config core.hooksPath .githooks
export JAVA_HOME=/usr/lib/jvm/java-17-temurin
export PATH="$JAVA_HOME/bin:$PATH"
./gradlew spotlessApply test lint build
python3 tools/policy_check.py
```

Requirements: JDK 17, Python 3.11+; optional `opencode` CLI for the local AI pre-commit review gate.
The hook runs `policy_check.py`, `./gradlew spotlessCheck test lint`, and the AI diff review. Never
bypass the hook.

## Pull requests

- One logical change per PR; conventional commit titles.
- Update tests + docs + policy checks together when changing behavior or invariants.
- UI changes need live screenshots at GUI scale 4 (`480×270`) for every affected screen.
- Do not include `build/`, `run*/`, `logs/`, `reference/`, `friend-pack*`, `analysis/`, API keys or
  machine-specific paths.
- Content changes: keep generator source and generated JSON in sync (see AGENTS.md).
- Modpack changes: run `python3 tools/build_micro_pack.py --no-install` and verify the archive.

## Reporting issues

Use GitHub Issues with reproduction steps, environment (Minecraft 1.20.1, Forge version, Java 17),
and relevant `logs/latest.log` lines. Do not attach private keys or personal saves.
