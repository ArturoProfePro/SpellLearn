#!/usr/bin/env python3
"""Independent read-only AI review of the staged diff before every commit."""
from __future__ import annotations

import os
import re
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_MODEL = "google/antigravity-gemini-4-hydrogen-medium"
MODEL = os.environ.get("PRECOMMIT_AI_MODEL", DEFAULT_MODEL)
FALLBACK_MODEL = os.environ.get("PRECOMMIT_AI_FALLBACK_MODEL", "opencode-go/deepseek-v4.1-flash-fast")
MAX_PAYLOAD = int(os.environ.get("PRECOMMIT_AI_MAX_DIFF", "34000"))


def run(args: list[str], **kwargs) -> subprocess.CompletedProcess[str]:
    return subprocess.run(args, cwd=ROOT, text=True, capture_output=True, **kwargs)


def strip_ansi(text: str) -> str:
    return re.sub(r"\x1b\[[0-9;?]*[ -/]*[@-~]", "", text)


def file_priority(path: str) -> tuple[int, str]:
    name = Path(path).name
    critical = {
        "LearnerRace.java",
        "LearningProfile.java",
        "LearningProfileCodec.java",
        "EnglishDomain.java",
        "GermanDomain.java",
        "LearningService.java",
        "LearningNet.java",
        "Groq.java",
        "WorldSetup.java",
        "BattleManager.java",
        "RaceSelectScreen.java",
        "LearningClient.java",
        "LearningScreen.java",
        "GrimoireScreen.java",
        "LearningUi.java",
        "ClientEvents.java",
    }
    if path.startswith("src/main/java/"):
        return (0 if name in critical else 1, path)
    if path.startswith("tools/") or path.startswith(".githooks/"):
        return (1, path)
    if path.startswith("src/test/"):
        return (2, path)
    if path.startswith("micro-pack/overrides/config/"):
        return (3, path)
    if path.startswith("docs/") or path.endswith("AGENTS.md"):
        return (4, path)
    return (5, path)


def clip(text: str, limit: int) -> str:
    if len(text) <= limit:
        return text
    head = int(limit * 0.72)
    tail = max(200, limit - head - 40)
    return text[:head] + "\n...[excerpt truncated]...\n" + text[-tail:]


def build_payload(staged: list[str]) -> str:
    stat = run(["git", "diff", "--cached", "--stat"]).stdout
    parts = ["STAGED STAT:\n" + stat.strip(), "\nSTAGED FILES:\n" + "\n".join(staged)]
    budget = MAX_PAYLOAD
    for path in sorted(staged, key=file_priority):
        if budget <= 200:
            parts.append("\n... [remaining files omitted; see staged file list] ...")
            break
        # Localisation bodies and markdown docs are validated by policy_check and are
        # represented in the staged file list/stat; do not burn the reviewer budget on them.
        if "/lang/" in path or path.endswith(".md") or path.endswith("LOCKFILES.txt"):
            continue
        diff = run(
            ["git", "diff", "--cached", "--no-color", "--unified=2", "--", path]
        ).stdout
        if not diff.strip():
            continue
        if path.startswith("src/test/"):
            per_file_limit = 900
        elif path.startswith("src/main/java/"):
            per_file_limit = 2400
        elif path.startswith("tools/"):
            per_file_limit = 2200
        else:
            per_file_limit = 1500
        piece = clip(diff, min(per_file_limit, budget))
        parts.append(f"\n--- {path} ---\n{piece}")
        budget -= len(piece)
    return "\n".join(parts)


def main() -> int:
    staged = run(["git", "diff", "--cached", "--name-only"]).stdout.strip().splitlines()
    if not staged:
        print("AI pre-commit review: nothing staged, skipping.")
        return 0
    payload = build_payload(staged)
    agents = (ROOT / "AGENTS.md").read_text(encoding="utf-8")
    vision = (ROOT / "docs/PROJECT_VISION.md").read_text(encoding="utf-8")[:12000]
    prompt = f"""You are the independent read-only AI pre-commit reviewer for SpellLearn.
Answer immediately from the material in this message. Do NOT call tools, do NOT read or modify
files, and do NOT run commands: everything needed is included below.

Repository rules (AGENTS.md):
{agents}

Product invariants (docs/PROJECT_VISION.md, excerpt):
{vision}

Staged changes to review:
{payload}

Check strictly for violations of these important nuances:
1. Race permanence/hard lock: first world entry requires choosing a learning race; race cannot be
   changed; program switching is rejected; disallowed English/German domains are physically
   cleared and unreachable; no cross-domain reward/ledger/profile leakage; legacy profiles must
   get the race screen (not silently both); race selection screen is not dismissible by Esc.
2. Universal engine rules: en=IELTS, de=Deutsch B1-B2 without IELTS, both race semantics; mob
   melee starts exam; ranged/spell damage vanilla; players never invulnerable (peacefulCombat=false);
   PvP vanilla; no new mobs; server-authoritative profile; FTB item rewards idempotent; only /learn;
   no custom 13 skills/SpellEffects; R hides word and casts Iron's spellbook via API; no rap scoring.
3. UI correctness: responsive layout at 480x270 (GUI scale 4); no overlapping/clipping text,
   stats, hints or buttons; long text scaled/clipped; Codex/Grimoire compact layout preserved.
4. Tests/precommit: strong tests cover new logic and invariants; policy check + independent AI
   review present; no API key logging; no stale docs/quests/config.
5. AI judge compatibility: OpenCode Go may return content=null with reasoning_content/reasoning;
   Groq.completionText must fall back to them.

Output format (exactly two lines):
VERDICT: APPROVE
ISSUES: none
or
VERDICT: BLOCK
ISSUES: - concise issue with file/symbol; ...
"""
    timeout = int(os.environ.get("PRECOMMIT_AI_TIMEOUT", "120"))
    models = [MODEL] if os.environ.get("PRECOMMIT_AI_MODEL") else [MODEL, FALLBACK_MODEL]
    out = ""
    result = None
    for model in models:
        prompt_file = None
        try:
            args = [
                "opencode",
                "run",
                "--standalone",
                "--model",
                model,
                "--title",
                "precommit-ai-review",
            ]
            message = prompt
            if os.name == "nt" and len(prompt) > 24000:
                # Windows limits the whole command line to 32767 characters, which the
                # AGENTS + vision + diff prompt exceeds. Attach it as a file in the repo
                # root instead (opencode resolves a relative --file against cwd).
                fd, prompt_path = tempfile.mkstemp(
                    prefix=".precommit-ai-", suffix=".md", dir=str(ROOT)
                )
                with os.fdopen(fd, "w", encoding="utf-8", newline="\n") as fh:
                    fh.write(prompt)
                prompt_file = Path(prompt_path)
                args += ["--file", prompt_file.name]
                message = (
                    "Review the pre-commit material in the attached file and reply only "
                    "with the required two-line VERDICT/ISSUES output."
                )
            args.append(message)
            result = subprocess.run(
                args,
                cwd=ROOT,
                text=True,
                capture_output=True,
                timeout=timeout,
            )
        except FileNotFoundError:
            print("AI pre-commit review FAILED: opencode CLI not found.")
            return 1
        except subprocess.TimeoutExpired:
            print(f"AI pre-commit review: {model} timed out after {timeout}s, trying next model...")
            continue
        finally:
            if prompt_file is not None:
                prompt_file.unlink(missing_ok=True)
        out = strip_ansi((result.stdout or "") + "\n" + (result.stderr or "")).strip()
        if result.returncode == 0 and re.search(r"VERDICT:\s*(APPROVE|BLOCK)", out):
            break
        print(f"AI pre-commit review: {model} returned no valid verdict, trying next model...")
    else:
        print("AI pre-commit review FAILED (no valid verdict):")
        print(out[-3000:])
        return 1
    verdict = re.search(r"VERDICT:\s*(APPROVE|BLOCK)", out)
    if not verdict:
        print("AI pre-commit review FAILED (no valid verdict):")
        print(out[-3000:])
        return 1
    issues_match = re.search(r"ISSUES:\s*(.+)", out, re.S)
    issues = issues_match.group(1).strip() if issues_match else ""
    if verdict.group(1) == "APPROVE":
        print("AI pre-commit review: APPROVE")
        return 0
    print("AI pre-commit review: BLOCK")
    print(issues[:4000])
    return 1


if __name__ == "__main__":
    sys.exit(main())
