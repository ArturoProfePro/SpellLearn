# AGENTS.md — SpellLearn repository guide

This file is the canonical operating manual for **all AI agents and human contributors** working on
this repository. Read it completely, then read:

1. [`docs/PROJECT_VISION.md`](docs/PROJECT_VISION.md) — product vision and hard invariants (source of truth).
2. [`docs/LEARNING_ENGINE_CONTEXT.md`](docs/LEARNING_ENGINE_CONTEXT.md) — architecture, protocols, tests and current state.
3. [`README.md`](README.md) — user-facing overview, controls, build and installation.

If a rule here and an older note in `docs/` conflict, `docs/PROJECT_VISION.md` + this file win; update
the stale doc in the same change. Never silently change a product invariant.

## Project in one paragraph

SpellLearn is a **universal learning-through-Minecraft engine** for Minecraft 1.20.1 / Forge 47.4.29.
On first world entry the player permanently chooses a race: `en` (English IELTS only), `de` (Deutsch
B1→B2 Vlad Popov program only, no English IELTS) or `both` (Polyglot — both tracks, switchable active
track). Mob melee starts an exam for the selected program; victory advances progress and rewards.
Learning words drive **Iron's Spells 'n Spellbooks** through the equipped spellbook (voice word on `R`
casts through Iron's API). One unified Pufferfish's Skills tree (`spelllearn`, 203 nodes) grows from
learning and spellcasting. The `micro-pack/` directory builds the distributable Forge modpack
(`.mrpack` and TLauncher `.zip`).

## Hard invariants — DO NOT WEAKEN

- **Permanent race + domain encapsulation.** `LearnerRace` (`en`/`de`/`both`) is the sole authority
  over allowed tracks. `RaceSelectScreen` is mandatory on first world entry and cannot be dismissed
  with Esc. The first choice locks forever; `SetProgram` and any race-change packet/command in normal
  play must stay rejected. `LearningProfile` keeps `EnglishDomain`/`GermanDomain` private, clears and
  makes disallowed domains unreachable, and rejects cross-domain rewards, tracks, packets and state
  changes. Never expose mutable global `programTracks`, `courseDone`, IELTS counters or
  `rewardLedger`; use the encapsulated profile API and add a hard JUnit test for every new
  profile/domain field or API.
- **Program semantics.** `en` = IELTS Academic (Reading/Listening/Writing/Speaking) only; `de` =
  Deutsch B1→B2 by Vlad Popov + Studienkolleg exam bank (Lesen/Hören/Schreiben/Sprechen exams)
  and **no** English IELTS plan/mistakes/exams for that player; `both` = both tracks with active
  track selecting the combat exam mode. The German mob loop follows strict curriculum order:
  pending test for the first taught-but-not-passed lesson first, otherwise the first untaught lesson
  as explanation (`DeutschLessonScreen` marks it `taught`), then the next lesson; tests only target
  `taught ∪ courseDone` lessons (legacy `courseDone` counts as learned), and after all 20 lessons are
  passed, review tests rotate over learned lessons. Reading uses clickable Richtig/Falsch or
  4-option questions, writing offers sentence or essay tasks, listening uses bundled audio +
  comprehension, and speaking is a free Vosk (`de`, unconstrained) response graded on key ideas and
  fluency — never phrase repetition.
- **Combat.** Mob melee starts the selected race's exam; ranged/spell damage stays vanilla; players
  are never invulnerable (`peacefulCombat = false` in the pack); PvP stays vanilla; **no new mobs or
  encounters**; a finished exam is resolved server-authoritatively. Stuck exams use the three-layer
  protection (client abort packets, `ExpiringMap` timeouts, operator/debug recovery).
- **Magic.** There are no custom 13 skills and no `SpellEffects`/`SpellProgression`/
  `SkillBookScreen` — the magic layer is Iron's Spells. Spells are read from the equipped Iron's
  spellbook (Curios, hand, or inventory), bound dynamically to word activators (`WordBindings`), and
  cast only via `attemptInitiateCast` + `CastSource.SPELLBOOK`. `R` voice-cast must not reveal the
  bound word; `V`/typed recall only train words and give charges. Grimoire (`L` in Codex) shows
  dynamic bindings. Keep the server-side book refresh (`SyncRequest` + equip signature tick) so newly
  equipped books appear without relog.
- **English IELTS content.** Speaking bank = 586 prompts / 984 rounds / 5620 targets (IELTS Liz
  Speaking 2026), Writing = 359 prompts (32 Task 1 + 327 Task 2). Reading = 399 image-free
  Engnovate offline-site tests (1197 sections, 15 960 marks, 15 644 question groups, 212
  multi-select checkbox groups); Listening = 113 fully playable image-free tests (452 sections,
  4520 marks, 4312 question groups, 165 checkbox groups, all with HTTP R2 audio). The exporter
  intentionally excludes 81 Reading tests with content images and 177 Listening tests (133 with
  content images + 44 with missing/non-HTTP audio; 56 overlap) because the mod does not render
  images and broken audio is unplayable; every remaining test must keep all 40 marks. Preserve
  per-question group instructions, tables/notes/summaries, matching headings, checkbox
  `numbers`/multi-marks, answers/evidence/explanations and Listening transcripts; never truncate
  prompts/options or re-add image/audio-broken tests. Task 1 must render real bundled PNG charts from
  `src/main/resources/assets/spelllearn/ielts/charts/` with click-to-zoom; never restore the
  removed synthetic `IeltsChartRenderer`/chart-spec visuals. Sources live in
  `content/ielts-*-2026.json`; regenerate Speaking/Writing with `tools/import_ielts_extras.py`,
  and Reading/Listening with `tools/scrape_engnovate_site.py` (populates gitignored
  `external/engnovate/site`) + `tools/export_engnovate_ielts.py`.
- **Active recall & Anki batches.** English and German packs have 160 words each (8 batches of
  20; original 52 IDs preserved). `WordPlanner` unlocks the next 20 words after every word in
  the current batch has at least one correct recall; locked words never enter the planner or
  dynamic spell bindings. `LearningRules` keeps day-based Anki intervals (`nextDay`
  1/3/6/9/12/14; wrong -> next day) and due reviews outrank fresh cards. `LearningNet` VERSION 8
  carries `packWords/batch/batchCount` in `TrackView`; regenerate packs with
  `tools/expand_vocab_packs.py`.
- **UI.** Player-facing surfaces are `K` Codex with embedded `P` SpellCast, `V` voice recall, `L`
  Grimoire, `T` Theory/Programm, `M` Bestiary, `J` Exam History, `H` AI Settings, `Z` FTB Quests,
  `O` unified Pufferfish tree, plus `R` voice spell cast. The only player-facing command is
  `/learn` (opens Codex); `/fri`, `/ielts`, `/voice`, `/learn` subcommands, rap-battle scoring and
  removed surfaces must stay gone. Operator-only (permission level 2) server-side
  `/learn-debug ...` is allowed for debugging/testing: `race reset|set`, `debug on|off`, `arena`,
  `reset`, `charges`, `track`, `wins set|reset`, `bestiary`, `info`, `exam
  <writing|reading|listening> [task1|task2|<promptId>]` — it must stay permission-gated and
  server-side. AI Settings (`ApiScreen`) is reachable from main/pause menus, world creation,
  Codex `H`, and Forge Mods config.
- **Bestiary (`M`).** Must list **every registered `Mob` entity type** (vanilla + modded) from a
  server-authoritative `BestiaryResponse`: localized name, registry id, role/threat, exam tier,
  wins/required and exams left (`required - wins`). Read-only, no new mobs/behaviour, no client-side
  progress invention. Use `type.create(level) instanceof Mob` (never `EntityType.getBaseClass()`).
- **Data ownership.** Server-authoritative profile lives in `PlayerPersisted.spelllearn_learning`
  (`LegacyMigration` reads old FreestyleRPG keys/configs and copies them once without overwriting
  new data).
  FTB rewards are native idempotent `item` rewards guarded by `rewardLedger`; no `command`/`xp`
  rewards. No API keys in logs/commits; `Groq.completionText` must keep the reasoning fallback for
  OpenCode Go (`content: null` → `reasoning_content` → `reasoning`).

## Repository map

```text
src/main/java/com/spelllearn/mod/
  SpellLearnMod.java          Forge entrypoint, registrations
  Config.java                Common config
  battle/                    Pure-ish IELTS/Deutsch exam logic, score/pacing/mistakes, legacy helpers
  learning/                  Learning engine (api, core, content, adapter, net, server, client)
    core/LearnerRace.java    Race enum + track permissions
    core/LearningProfile.java, EnglishDomain.java, GermanDomain.java
    server/LearningService.java, IronSpellsBridge.java, BestiaryProgress.java
    server/LearningDebugCommands.java (operator /learn-debug)
    net/LearningNet.java     SimpleChannel, VERSION string, packet records
    client/                  Codex, Grimoire, Theory/Course, SpellCast, MobGrade, RaceSelect, API UI
  migration/LegacyMigration.java  one-way FreestyleRPG → SpellLearn player/config/Pufferfish migration
  client/                    Minecraft screens/HUD/session glue (Ielts* screens, ApiScreen, ...)
  server/                    Server events, judge, BattleManager, WorldSetup, config
  voice/, audio/             Vosk speech bundle + TTS/audio helpers
src/main/resources/          Mod metadata, mixins, lang, IELTS/learning content, Vosk bundle
src/test/java/               JUnit 5 tests (260+, boundary + E2E/integration tests)
tools/                       policy check, AI precommit review, generators, pack/release scripts
micro-pack/                  Modpack manifest, overrides, INSTALL/README, LOCKFILES
docs/                        Vision, architecture/context, development, AI/OpenCode notes
content/                     Source course plan consumed by generators (Deutsch-B1-B2-Plan.md)
.githooks/pre-commit         Mandatory local quality gate
.github/workflows/           CI and tagged release workflows
```

## Environment setup

- JDK **17** (e.g. `JAVA_HOME=/usr/lib/jvm/java-17-temurin`).
- Python 3.11+ for `tools/` scripts.
- Install the mandatory hook once per clone:
  ```bash
  git config core.hooksPath .githooks
  ```
- Optional local AI review prerequisite: `opencode` CLI with the configured model (override with
  `PRECOMMIT_AI_MODEL` / `PRECOMMIT_AI_FALLBACK_MODEL`). Without `opencode` the hook intentionally
  blocks; do not bypass hooks (`--no-verify` is forbidden).

## Commands

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-temurin
export PATH="$JAVA_HOME/bin:$PATH"

./gradlew compileJava                 # fast compile
./gradlew spotlessApply               # format Java + misc files
./gradlew spotlessCheck test lint     # formatting, JUnit, Checkstyle
./gradlew build                       # full build -> build/libs/spelllearn-1.0.0.jar
python3 tools/policy_check.py         # deterministic repo policy gate
python3 tools/build_micro_pack.py --no-install   # jar + .mrpack + TLauncher zip (CI/release)
python3 tools/build_micro_pack.py     # same + install into local Prism instance
```

Generators:

```bash
python3 tools/generate_deutsch_course.py      # content/Deutsch-B1-B2-Plan.md -> course_de_b1_b2.json (+ --audio optional)
python3 tools/generate_rpg_tree.py            # regenerates unified spelllearn tree (203 nodes / 274 edges)
python3 tools/import_ielts_extras.py --refresh-images  # rebuild English IELTS banks + chart PNGs
python3 tools/scrape_engnovate_site.py        # cache all 480 Reading + 290 Listening site pages/answers
python3 tools/export_engnovate_ielts.py       # rebuild reading_fallback.json + listening_fallback.json
python3 tools/expand_vocab_packs.py          # rebuild 160-word EN/DE active-recall packs (8x20 batches)
python3 tools/expand_ielts_speaking_bank.py   # adds original IELTS speaking prompts
```

The repo contains embedded binary content (Vosk models/natives, audio, IELTS banks). **Do not commit
generated `build/`, `run*/`, `logs/`, `reference/`, `friend-pack*`, `analysis/` or pack cache files.**
They are ignored; clean them from your working tree when tidying.

## Mandatory quality gate (every commit)

`.githooks/pre-commit` runs all three steps; never use `git commit --no-verify`:

1. `python3 tools/policy_check.py` — deterministic invariant checks (forbidden legacy classes/commands,
   race/domain lock + encapsulation, debug command auth, UI rules, modpack manifest/tree counts,
   quest rewards, bestiary, spellbook sync, docs sync, no key logging).
2. `./gradlew spotlessCheck test lint` — formatting, JUnit 5 tests, Checkstyle.
3. `python3 tools/ai_precommit_review.py` — independent read-only AI review of the staged diff;
   must print `VERDICT: APPROVE`.

If you add/change an invariant, update **all three**: `docs/PROJECT_VISION.md`/`AGENTS.md`,
`tools/policy_check.py` and the relevant JUnit test(s). Keep docs, quests, micro-pack overrides and
tests in sync with behavior.

### UI verification standard

Any UI change must be verified **live with screenshots at the real window size and GUI scale** —
especially **GUI scale 4 (`480×270` logical pixels)** for every affected screen. Check for:
no overlap (no text over buttons/stats/hints/borders), no clipping/truncation/out-of-panel overflow, no missing
icons/buttons, readable scaled text. Long strings must wrap, clip or scale with the same helpers as
the host screen; layouts need responsive/compact branches and buttons must fit their labels (or use
an explicit flow/compact layout). Never claim a UI fix from code alone: rebuild/deploy and inspect
screenshots.

## Workflow recipes

### Java / behavior change
1. Locate the owning module; preserve the module boundaries tested by
   `LearningModuleBoundaryTest` (learning api/core/content must not import Minecraft; learning must
   not import legacy `BattleManager`; `BattleManager` must not import learning).
2. Preserve server authority: client sends intent, server validates/updates/persists and syncs.
3. Add/update focused JUnit tests. For network changes bump `LearningNet.VERSION`, update codec
   tests, and document it.
4. Update `docs/PROJECT_VISION.md`/`docs/LEARNING_ENGINE_CONTEXT.md` if semantics or protocol change.
5. Run the full gate and live-verify affected screens if UI touched.

### Content / catalog change
- Learn catalogs: `src/main/resources/assets/spelllearn/learning/{packs.json,theory.json,course_de_b1_b2.json}`.
  EN/DE packs: edit curated lists in `tools/expand_vocab_packs.py` and run it (do not hand-edit only
  JSON); keep 160 words divisible by 20, unique words/IDs, balanced 13 spell tags, base 52 IDs stable.
- IELTS banks: `src/main/resources/assets/spelllearn/ielts/*.json`; keep `IeltsBankTest`,
  `IeltsOfflineBankTest`, `IeltsTask1ChartTest`, `CourseCatalogTest`, `DeutschExamBankTest`,
  `LearningContentInvariantsTest` green. English extras: edit `content/ielts-*-2026.json` and run
  `python3 tools/import_ielts_extras.py --refresh-images` (Task 1 PNGs under
  `assets/spelllearn/ielts/charts/`, no synthetic chart renderer).
- Deutsch source plan: `content/Deutsch-B1-B2-Plan.md`; regenerate via
  `tools/generate_deutsch_course.py` (do not hand-edit only the generated JSON without source).
- Deutsch exam bank: sources `content/Aufnahmetest-Studienkolleg-100-Tests.md` +
  `course_de_b1_b2.json`; regenerate via `tools/generate_deutsch_exam_bank.py` into
  `src/main/resources/assets/spelllearn/deutsch/deutsch_exam_bank.json` (do not hand-edit only JSON).
- Pufferfish tree: edit `tools/generate_rpg_tree.py`, regenerate, keep 203 nodes/274 edges and
  `micro-pack/overrides/config/puffish_skills/**` synced.
- Quest chapters: `micro-pack/overrides/config/ftbquests/quests/chapters/*.snbt`; rewards must be
  native item rewards; update counts/docs if adding chapters/quests.

### Modpack / release change
- Edit `micro-pack/manifest.json`, `micro-pack/overrides/`, docs; run
  `python3 tools/build_micro_pack.py --no-install`. It produces:
  - `build/micro-pack/SpellLearn-<ver>.mrpack`
  - `build/micro-pack/SpellLearn-TLauncher-<ver>.zip`
  - `build/micro-pack/SHA256SUMS`
  - updated `micro-pack/LOCKFILES.txt`
- Local deploy (adapt paths to your environment): copy the jar + changed configs/overrides into your
  Prism `SpellLearn`/`SpellLearnMP` instances and dedicated server dir, restart server, load a world
  and verify logs (Pufferfish tree, 26 quests, no errors). Use env vars / documented paths, never
  commit machine-specific paths or credentials.

## AI-agent rules

- Work on a feature branch; keep commits small and conventional (`feat(scope): ...`, `fix(scope): ...`,
  `docs: ...`, `chore: ...`).
- Before editing, search for existing helpers/tests; prefer extending the existing module over new
  parallel systems. Do not introduce new libraries without updating the manifest/licenses.
- Never weaken race/domain encapsulation, permissions, server authority, tests, hooks or policy
  checks to make a change pass. Fix the root cause.
- Do not add secrets/API keys, personal paths, proprietary third-party binaries, or huge generated
  files. Use placeholders like `<PRISM_ROOT>`, `<SERVER_DIR>`, `<profile>` in docs.
- Do not remove/rename existing public commands, keys, config fields, network packet IDs or docs
  that external guides rely on unless the task explicitly requires a migration and updates all
  docs/quests/tests/policy.
- Production jars must contain `spelllearn.refmap.json`; Gradle build caching is disabled in
  `gradle.properties` because Mixin APT writes the refmap under `build/tmp` and cache restores can
  otherwise drop it (causing dedicated-server Mixin failures). CI checks the jar contents.
- Keep code formatted (`spotlessApply`), imports clean, comments concise and behavior tested.
- When you finish, report: what changed, how it was tested (including live UI screenshot locations),
  and any remaining risks. If a required check cannot run (e.g. missing `opencode`), report it — do
  not bypass it.
