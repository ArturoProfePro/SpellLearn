---
name: Freestyle Project Context
description: Use BEFORE any work on the FreestyleRPG Minecraft learning mod, micro-pack, learning engine, German B1-B2 program, exams, quests or docs. Restores project vision and anti-regression invariants after context resets.
---

# FreestyleRPG project context

First read these files in `<PROJECT_ROOT>`:

1. `docs/PROJECT_VISION.md` — the product idea and hard invariants.
2. `docs/LEARNING_ENGINE_CONTEXT.md` — architecture, tests, current state.
3. `AGENTS.md` — workflow/delegation rules.

## Non-negotiable idea

- This is a **universal learning-through-Minecraft engine**, not an IELTS mod with a side course tab.
- Choosing a player's program (`en` / `de` / `both`) chooses a **mode**:
  - `en` => English IELTS mode (mob melee hit starts IELTS Reading/Listening/Writing/Speaking exam).
  - `de` => German B1→B2 mode using Vlad Popov's program content (Sprechen/Lesen/Hören/Schreiben
    tasks from `course_de_b1_b2.json`); **no English IELTS exams / plan / mistake import for that player**.
  - `both` => both tracks, active track determines combat mode.
- Mob battle is replaced by a test/exercise from the player's program: melee hit starts exam;
  winning kills the mob; losing damages/penalties. Ranged/spell damage is vanilla. Players must
  **not be invulnerable** to mobs outside exams (`peacefulCombat = false` in the pack).
- Abilities are passive-active word memorization + usage. Bound skill words dynamically rotate
  from the player's mistakes/learning and are shown in the **Grimoire**; pressing `R` must NOT
  reveal which word to say. `V`/typed recall just train words and give charges.
- Keep PvP vanilla; no rap battle in PvP. No new mobs/encounters. Server-authoritative learning
  profile in `PlayerPersisted.freestyle_learning`. FTB rewards are native item rewards and
  idempotent via rewardLedger.
- Old rap-battle/freestyle scoring is removed from player surfaces: exam history (`J`)
  shows only real IELTS Band / Deutsch percent results, never degrees, PIG, OFFLINE, Loyalty.
- Single command `/learn` opens the K Codex; `/fri`, `/ielts`, `/voice` and subcommand trees
  are gone. All actions live in the Codex/keys. AI settings (`ApiScreen`) are reachable from
  the main menu, pause menu, world creation screen, Codex `H`, and Forge Mods config.

## Practical workflow

- Java 17: `JAVA_HOME=/usr/lib/jvm/java-17-temurin PATH=/usr/lib/jvm/java-17-temurin/bin:$PATH ./gradlew spotlessApply test lint build`
- Pack: `python3 tools/build_micro_pack.py`; sync changed configs/options/jar to FreestyleRPG,
  FreestyleMP and `<SERVER_DIR>`; restart/verify live.
- Keep quests (`micro-pack/overrides/config/ftbquests/quests/chapters/*.snbt`), docs
  (`README.md`, `micro-pack/README.md`, `micro-pack/INSTALL.md`, `docs/LEARNING_ENGINE_CONTEXT.md`)
  in sync with behavior.
- Beware keybind conflicts in `micro-pack/overrides/options.txt` (Iron's Spells B/U, Curios G,
  Sophisticated Backpacks default B, Simply Tooltips G).
