# Changelog

All notable changes to SpellLearn are documented here. Format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/); versions use [SemVer](https://semver.org/).

## [Unreleased]

### Added
- Discord Listening Mode setting and UI: during the Listening screens (IELTS Listening, Deutsch
  Hören and the Hörverstehen trainer) Discord audio and the microphone are muted, then restored to
  their previous state (a microphone that was off stays off). New `DiscordListeningScreen` with the
  `[✓]/[ ]` toggle, availability
  status (`ListeningMode.available()` / `backendName()`) and localized hints (`spelllearn.discord.*`
  in `en_us`/`ru_ru`/`de_de`); the `Discord` button in AI Settings (`ApiScreen`) opens it, and
  `discord_listening_mode` (default `true`) is saved in `spelllearn-client.properties`. Every
  Listening screen also has an inline `Discord: ON/OFF` button that toggles the same setting and
  applies it immediately (off restores audio/mic mid-screen, on starts suppression again). Windows
  backend via helper; Linux needs a separate implementation.
- E2E AI Speaking judge coverage (`SpeakingJudgeE2ETest`): deterministic 45 s WAV through the real
  two-stage `AiJudge.judge` path plus an opt-in live mode for saved recordings
  (`SPELLLEARN_E2E_AUDIO` / `SPELLLEARN_E2E_CONFIG`); live-tested on six 41–59 s recordings.
- Complete text/audio-safe Engnovate Reading and Listening banks: **399 Reading tests (1197
  sections, 15,960 marks, 212 checkbox groups)** and **113 Listening tests (452 sections, 4,520
  marks, 165 checkbox groups; all 452 with working R2 audio and transcripts)**. The exporter
  intentionally drops whole tests with content images (81 Reading + 133 Listening) and Listening
  tests with missing/non-HTTP audio (44 more without image overlap; 56 overlap) because the mod
  does not render images and broken audio is unplayable. Preserved group instructions, tables/
  notes/summaries, matching headings, checkbox `numbers`/partial scoring, evidence/explanations,
  and Listening transcripts via `tools/scrape_engnovate_site.py` + `tools/export_engnovate_ielts.py`
  (`IeltsEngnovateBankTest`, expanded bank/grader tests).
- Google TTS examiner/correction voice replaces the removed Kokoro-82M daemon:
  `IeltsTtsPlayer` fetches Google `translate_tts` (UK English / Russian, cached, sentence chunks)
  and decodes MP3 to 24 kHz PCM via `ffmpeg` or `mpg123`; local Piper/Flite/Narrator remain as
  fallbacks.
- Expanded active-recall dictionaries: English and German packs now contain 160 words each
  (original 52 IDs kept + 108 B1→B2/IELTS words), divided into 8 Anki-style batches of 20.
  `WordPlanner` unlocks the next 20-word batch after every word in the current batch is recalled
  correctly; day-based intervals (1/3/6/9/12/14 days, `nextDay`) prioritize due reviews over new
  cards. Codex shows `Batch X/8` progress via `LearningNet` VERSION 8 `packWords/batch/batchCount`;
  `tools/expand_vocab_packs.py` rebuilds the curated packs (`AnkiBatchTest`).
- Expanded English IELTS banks: Speaking 586 prompts / 984 rounds / 5620 target words from
  IELTS Liz Speaking Topics 2026; Writing 359 prompts (32 Task 1 + 327 Task 2) from Engnovate
  Academic Writing Forecast Q3/Q2 2026, IELTS Liz 100 Essay Questions and Writing9.
- 32 real bundled Task 1 chart PNGs under `assets/spelllearn/ielts/charts/` with click-to-zoom
  rendering; removed the synthetic `IeltsChartRenderer`/chart-spec visuals.
- Reproducible `tools/import_ielts_extras.py` import from `content/ielts-*-2026.json`; policy
  check and JUnit tests guard speaking/writing counts, unique prompts and decodable chart PNGs.
- Operator-only `/learn-debug exam <writing|reading|listening> [task1|task2|<promptId>]` opens
  the exact practice exam screen for live UI checks; `IeltsOpenExam` carries `practicePrompt`
  (Net protocol VERSION 13).
- Production repository polish: contribution/agent guides, CI/release workflows, repeatable
  micro-pack release builder (mrpack + TLauncher zip + checksums), security policy.
- Automatic one-way compatibility migration (`LegacyMigration`) for existing worlds/configs:
  old player NBT keys, config property files, cache/recording directories and Pufferfish Skills
  category progress are moved to their SpellLearn names without overwriting new data.

### Changed
- Removed the easy 3-question Grammar Fix Drill substitution from IELTS mob exams; low-tier
  Reading/Writing now always open the full IELTS task like the other tiers.
- Project renamed from FreestyleRPG to SpellLearn across brand, GitHub repository, mod id
  `spelllearn`, Java package `com.spelllearn.mod`, resource namespace, configs, Pufferfish tree
  category, network channels and artifacts (`spelllearn-1.0.0.jar`, `SpellLearn-*.mrpack`/zip).
- Cleaned legacy translation keys and repository scratch files; portable developer tooling paths.
- `IeltsWritingScreen` responsive 480×270 layout: wrapped/fitted headers & footers, scrollbars,
  non-overlapping flow buttons, review mode hides irrelevant controls.

### Fixed
- AI Speaking checks no longer time out on long answers: OpenCode text judging now uses
  `deepseek-v4.1-flash-fast` with fallback to `deepseek-v4.1-flash`, transcription gets 70% of the
  150 s budget, text judging keeps at least 30 s, timeout retries get +45 s, and the client waits
  up to 300 s instead of cancelling after 100 s. Kokoro host cache removed; Google TTS remains active.
- Reading/Listening screens now render per-group instructions, multi-select checkbox choices
  (`kind="multi"`, 2–5 marks), partial-credit review lines, and wrap long answer keys/headers to
  avoid overflow on GUI scale 4 (480×270); listening screens truncate long titles/status safely.
- OpenCode Go AI timeout handling: timeouts are now marked transient and retried once, audio
  judging gets a 150 s two-stage budget (writing 120 s, test 55 s), fixing the IELTS Speaking
  33 s transcription timeout that dropped into offline fallback. Added local HTTP retry/deadline
  tests (`GroqTest`).
- Equipped Iron's spellbook is now detected automatically (Curios/hand/inventory; modern NBT +
  legacy `ISB_Spells`) via periodic equip-signature sync and `SyncRequest` on Codex/Grimoire open.
- Spellbook NBT → bindings → `Sync` E2E test added (`SpellbookSyncEndToEndTest`).

## [1.0.0] - 2026-12-16

### Added
- Universal learning-through-Minecraft engine: permanent race selection (`en` IELTS, `de` Deutsch
  B1→B2 Vlad Popov, `both` Polyglot), race-encapsulated domains/rewards.
- Learning Codex, Spellbook Grimoire, Theory/Course screens, Word Ritual (typed/voice recall),
  all-mob Bestiary with server-authoritative exams-left, Exam History, AI Settings.
- Iron's Spells integration: equipped spellbook spells bound to dynamic voice words, voice-cast via
  Iron's API; unified 203-node Pufferfish's Skills tree.
- Operator-only `/learn-debug` commands (race/debug/arena/reset/charges/track/wins/bestiary/info).
- SpellLearn micro-pack (46 jars, 26 FTB quests, configs, TLauncher zip).
- Deterministic policy check + AI pre-commit review + JUnit suite (260 tests).
