# Changelog

All notable changes to SpellLearn are documented here. Format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/); versions use [SemVer](https://semver.org/).

## [Unreleased]

### Added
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
