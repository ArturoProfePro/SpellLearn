# FreestyleRPG repository instructions

Before changing anything in this repository, read:

- `docs/PROJECT_VISION.md` — the project idea and hard invariants (source of truth after context resets).
- `docs/LEARNING_ENGINE_CONTEXT.md` — architecture and current implementation notes.
- The global skill `freestyle-project` if available.

Key rules: universal learning-through-Minecraft engine; program selection (`en`/`de`/`both`) is a
game mode, German program uses the Vlad Popov Deutsch B1→B2 content as the German exam mode (no
English IELTS for `de` players); mob melee starts a test/exercise, ranged/spell damage is vanilla,
players are not invulnerable; `R` voice-cast never shows the bound word (only Grimoire shows
dynamic mistake-driven bindings); PvP stays vanilla; keep server-authoritative profile, native
item rewards, tests, quests and docs in sync. Build with Java 17 and verify live when deploying.
