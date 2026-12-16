#!/usr/bin/env python3
"""Deterministic repository policy gate for the FreestyleRPG pre-commit hook."""
from __future__ import annotations

import json
import re
import sys
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
errors: list[str] = []


def fail(message: str) -> None:
    errors.append(message)


def read(path: str) -> str:
    try:
        return (ROOT / path).read_text(encoding="utf-8")
    except Exception as exc:  # noqa: BLE001
        fail(f"cannot read {path}: {exc}")
        return ""


def check_forbidden_sources() -> None:
    forbidden_files = [
        "src/main/java/com/freestyle/mod/learning/api/SpellCatalog.java",
        "src/main/java/com/freestyle/mod/learning/api/SpellDefinition.java",
        "src/main/java/com/freestyle/mod/learning/client/SkillBookScreen.java",
        "src/main/java/com/freestyle/mod/learning/core/SpellProgression.java",
        "src/main/java/com/freestyle/mod/learning/server/SpellEffects.java",
    ]
    for rel in forbidden_files:
        if (ROOT / rel).exists():
            fail(f"removed legacy class returned: {rel}")
    patterns = [
        (r"\bSpellProgression\b", "legacy SpellProgression reference"),
        (r"\bSpellEffects\b", "legacy SpellEffects reference"),
        (r"\bSkillBookScreen\b", "legacy SkillBookScreen reference"),
        (r"\bFriCommands\b", "legacy /fri command class"),
    ]
    for path in (ROOT / "src/main/java").rglob("*.java"):
        text = path.read_text(encoding="utf-8")
        for pattern, label in patterns:
            if re.search(pattern, text):
                fail(f"{path.relative_to(ROOT)}: {label}")
    # Player-facing command must stay /learn; old roots stay removed.
    cmd_text = read(
        "src/main/java/com/freestyle/mod/learning/client/LearningCommands.java"
    )
    for cmd in ("/fri", "/ielts", "/voice"):
        if re.search(rf'literal\("{cmd[1:]}"\)', cmd_text):
            fail(f"removed command is still registered: {cmd}")
    if "learn-debug" in cmd_text:
        fail("debug commands must be server-side operator-only, not in player LearningCommands")


def check_race_invariants() -> None:
    profile = read("src/main/java/com/freestyle/mod/learning/core/LearningProfile.java")
    race = read("src/main/java/com/freestyle/mod/learning/core/LearnerRace.java")
    service = read(
        "src/main/java/com/freestyle/mod/learning/server/LearningService.java"
    )
    net = read("src/main/java/com/freestyle/mod/learning/net/LearningNet.java")
    for required in (
        "public boolean chooseRace(",
        "public boolean raceChosen()",
        "public boolean allowsTrack(",
        "public boolean grantReward(",
        "public String raceId()",
    ):
        if required not in profile:
            fail(f"LearningProfile missing hard race API: {required}")
    for required in (
        "private String race",
        "private EnglishDomain english",
        "private GermanDomain german",
        "private String activeTrack",
        "private Set<String> rewardLedger",
    ):
        if required not in profile:
            fail(f"LearningProfile must encapsulate field: {required}")
    if "programTracks" in profile:
        fail("LearningProfile must not retain legacy mutable programTracks")
    english_domain = read("src/main/java/com/freestyle/mod/learning/core/EnglishDomain.java")
    german_domain = read("src/main/java/com/freestyle/mod/learning/core/GermanDomain.java")
    for required in (
        "private TrackState track",
        "private int lastIeltsSessions",
        "private int ieltsSessionsEarned",
        "private Map<String, Integer> ieltsExampleCounts",
        "private Map<String, Integer> ieltsCategoryCounts",
        "Collections.unmodifiableMap",
    ):
        if required not in english_domain:
            fail(f"EnglishDomain must encapsulate state: {required}")
    for required in (
        "private TrackState track",
        "private Set<String> courseDone",
        "Collections.unmodifiableSet",
    ):
        if required not in german_domain:
            fail(f"GermanDomain must encapsulate state: {required}")
    for pattern, label in (
        (r"public\s+[\w.<>]+\s+programTracks\s*[;=]", "programTracks"),
        (r"public\s+String\s+activeTrack\s*[;=]", "activeTrack"),
        (r"public\s+[\w.<>]+\s+courseDone\s*[;=]", "courseDone"),
        (r"public\s+[\w.<>]+\s+rewardLedger\s*[;=]", "rewardLedger"),
    ):
        if re.search(pattern, profile):
            fail(f"LearningProfile exposes mutable legacy field: {label}")
    if "this.raceChosen()" not in profile or "this.race = chosen.id()" not in profile:
        fail("LearnerRace/LearningProfile lock logic looks incomplete")
    if "onChooseRace(" not in service:
        fail("LearningService is missing onChooseRace")
    if "profile.programTracks" in service or "profile.rewardLedger" in service:
        fail("LearningService bypasses encapsulated profile API")
    if re.search(r"profile\.activeTrack\s*=", service):
        fail("LearningService writes profile.activeTrack directly")
    if 'Race is locked' not in service:
        fail("onSetProgram must reject post-race program changes")
    if 'ChooseRace.class' not in net:
        fail("LearningNet must register ChooseRace packet")
    for required in ("BestiaryRequest.class", "BestiaryResponse.class", "BestiaryEntry"):
        if required not in net:
            fail(f"LearningNet missing bestiary packet/record: {required}")
    version = re.search(r'VERSION\s*=\s*"(\d+)"', net)
    if not version or int(version.group(1)) < 6:
        fail("LearningNet protocol VERSION must be >= 6 for race + bestiary sync")
    if "race" not in re.search(r"public record Sync\((.*?)\)", net, re.S).group(1):
        fail("LearningNet.Sync must carry the chosen race")
    screen = read(
        "src/main/java/com/freestyle/mod/learning/client/RaceSelectScreen.java"
    )
    if "ChooseRace" not in read(
        "src/main/java/com/freestyle/mod/learning/client/LearningClient.java"
    ):
        fail("LearningClient must send ChooseRace")
    if "shouldCloseOnEsc" not in screen or "return false" not in screen:
        fail("RaceSelectScreen must not be dismissible without a choice")


def check_debug_commands() -> None:
    debug = read(
        "src/main/java/com/freestyle/mod/learning/server/LearningDebugCommands.java"
    )
    mod = read("src/main/java/com/freestyle/mod/FreestyleMod.java")
    for required in (
        'literal("learn-debug")',
        "source.hasPermission(2)",
        "debugResetRace",
        "debugSetRace",
        "BestiaryProgress.setWins",
        "onArena",
        "debugSetCharges",
        "debugSetTrack",
        "debugSetDebug",
    ):
        if required not in debug:
            fail(f"LearningDebugCommands missing: {required}")
    for sub in ("race", "debug", "arena", "reset", "charges", "track", "wins", "bestiary", "info"):
        if f'literal("{sub}")' not in debug:
            fail(f"LearningDebugCommands missing subcommand: {sub}")
    if "LearningDebugCommands::onRegister" not in mod:
        fail("FreestyleMod must register LearningDebugCommands on the Forge event bus")
    docs = read("README.md") + read("docs/PROJECT_VISION.md") + read("AGENTS.md")
    if "/learn-debug" not in docs:
        fail("docs must document operator-only /learn-debug commands")


def check_ui_rules() -> None:
    agents = read("AGENTS.md")
    for needle in ("GUI scale", "overlap", "pre-commit", "race", "encapsulat"):
        if needle.lower() not in agents.lower():
            fail(f"AGENTS.md is missing standardized rule keyword: {needle}")
    # Existing core screens must keep explicit bounded-width text draws and compact layout.
    codex = read(
        "src/main/java/com/freestyle/mod/learning/client/LearningScreen.java"
    )
    grimoire = read(
        "src/main/java/com/freestyle/mod/learning/client/GrimoireScreen.java"
    )
    for name, text in (("LearningScreen", codex), ("GrimoireScreen", grimoire)):
        if "drawScaled" not in text:
            fail(f"{name} must scale/clip long text to its panel")
    if "compact" not in codex or "actionTop" not in codex:
        fail("LearningScreen must keep the compact 480x270-safe layout")


def check_pack() -> None:
    manifest = json.loads(read("micro-pack/manifest.json"))
    mods = manifest.get("mods", [])
    local = manifest.get("localMods", [])
    counts = Counter(m.get("role") for m in mods)
    if counts.get("core") != 12 or counts.get("qol") != 16 or counts.get("library") != 17:
        fail(f"unexpected manifest roles: {dict(counts)}")
    if len(mods) + len(local) != 46:
        fail(f"expected 46 jars (45 manifest + 1 local), got {len(mods) + len(local)}")
    if any("dynamic" in str(m.get("name", "")).lower() and "skill" in str(m.get("name", "")).lower() for m in mods):
        fail("legacy Dynamic Skill Trees addon is in manifest")
    skills_root = ROOT / "micro-pack/overrides/config/puffish_skills"
    config = json.loads((skills_root / "config.json").read_text())
    if config.get("categories") != ["freestyle"]:
        fail("Pufferfish config must contain only the unified freestyle category")
    for legacy in ("en", "de"):
        if (skills_root / "categories" / legacy).exists():
            fail(f"legacy puffish category dir still exists: {legacy}")
    tree_dir = skills_root / "categories/freestyle"
    skills = json.loads((tree_dir / "skills.json").read_text())
    defs = json.loads((tree_dir / "definitions.json").read_text())
    conns = json.loads((tree_dir / "connections.json").read_text())
    if len(skills) < 150:
        fail(f"unified tree unexpectedly small: {len(skills)}")
    if len(skills) != 203 or len(defs) != 203:
        fail(f"unified tree node count drifted: {len(skills)}/{len(defs)}")
    edges = conns.get("normal", {}).get("bidirectional", [])
    if len(edges) != 274:
        fail(f"unified tree edge count drifted: {len(edges)}")
    for node_id, node in skills.items():
        if node.get("definition") not in defs:
            fail(f"tree node {node_id} has missing definition")
    experience = (tree_dir / "experience.json").read_text()
    if "pufferfish_unofficial_additions:spell_casting" not in experience:
        fail("experience.json must keep Iron's spell casting XP source")
    common = read("micro-pack/overrides/config/freestyle-common.toml")
    for line in ("peacefulCombat = false", "autoChallenge = false", "onSpellCast ="):
        if line not in common:
            fail(f"freestyle-common.toml missing required setting: {line}")
    if "onSkillTest" in common or "irons_skills:" in common:
        fail("freestyle-common.toml still references removed custom skills")
    if "puffish_skills points add {player} freestyle" not in common:
        fail("reward hooks must target the unified freestyle tree")


def check_bestiary() -> None:
    service = read("src/main/java/com/freestyle/mod/learning/server/LearningService.java")
    screen = read("src/main/java/com/freestyle/mod/learning/client/MobGradeScreen.java")
    for required in (
        "public void onBestiaryRequest(",
        "Entity created = type.create(level)",
        "created instanceof Mob",
        "ForgeRegistries.ENTITY_TYPES",
        "BestiaryProgress.tier",
        "BestiaryProgress.required",
        "BestiaryProgress.wins",
    ):
        if required not in service:
            fail(f"LearningService bestiary missing: {required}")
    if "import com.freestyle.mod.server.BattleManager" in service or "BattleManager." in service:
        fail("LearningService must not depend on legacy BattleManager")
    adapter = read("src/main/java/com/freestyle/mod/learning/server/BestiaryProgress.java")
    for required in (
        "freestyle_wins",
        "Progress.maxWins",
        "Tier.forMob",
        "Config.PROGRESSION_WINS",
    ):
        if required not in adapter:
            fail(f"BestiaryProgress missing server progress rule: {required}")
    for required in (
        "LearningClient.bestiary()",
        "entry.remaining()",
        "EXAMS LEFT",
        "DefaultMobGrades",
    ):
        if required not in screen:
            fail(f"MobGradeScreen bestiary missing: {required}")
    if "MobGradeCatalog.knownGrades" in screen:
        fail("MobGradeScreen must not show only the curated 10-mob list")
    docs = read("README.md")
    if "Bestiary" not in docs or "осталось" not in docs:
        fail("README must document full-mob Bestiary with remaining exams")


def check_spellbook_sync() -> None:
    net = read("src/main/java/com/freestyle/mod/learning/net/LearningNet.java")
    service = read("src/main/java/com/freestyle/mod/learning/server/LearningService.java")
    bridge = read("src/main/java/com/freestyle/mod/learning/server/IronSpellsBridge.java")
    client = read("src/main/java/com/freestyle/mod/learning/client/LearningClient.java")
    for required in ("SyncRequest.class", "24, NetworkDirection.PLAY_TO_SERVER"):
        if required not in net:
            fail(f"LearningNet must keep SyncRequest packet: {required}")
    for required in ("onSyncRequest(", "onPlayerTick(", "equippedSignature(", "equippedBookSignatures"):
        if required not in service:
            fail(f"LearningService must refresh spellbook sync on equip changes: {required}")
    for required in ("parseSpellsFromTag", "LEGACY_CONTAINER_KEY", "equippedSignature("):
        if required not in bridge:
            fail(f"IronSpellsBridge must parse equipped spellbook state: {required}")
    if "requestSync()" not in client or "SyncRequest()" not in client:
        fail("LearningClient must request a fresh sync when opening Codex/Grimoire")


def check_agent_docs_and_release() -> None:
    required_files = (
        "AGENTS.md",
        "CLAUDE.md",
        "GEMINI.md",
        "CONTRIBUTING.md",
        "SECURITY.md",
        "CHANGELOG.md",
        ".gitattributes",
        ".github/copilot-instructions.md",
        ".github/workflows/ci.yml",
        ".github/workflows/release.yml",
        "micro-pack/README-TLauncher.txt",
    )
    for rel in required_files:
        if not (ROOT / rel).is_file():
            fail(f"missing production/agent file: {rel}")
    for rel in (
        "README.md",
        "AGENTS.md",
        "CONTRIBUTING.md",
        "docs/DEVELOPMENT.md",
        "docs/PROJECT_VISION.md",
        "docs/LEARNING_ENGINE_CONTEXT.md",
        "tools",
        "micro-pack/README.md",
        "micro-pack/INSTALL.md",
        "micro-pack/README-TLauncher.txt",
    ):
        target = ROOT / rel
        files = [target] if target.is_file() else list(target.rglob("*"))
        for f in files:
            if not f.is_file() or f.suffix in {".png", ".ogg", ".jar", ".zip"}:
                continue
            try:
                text = f.read_text(encoding="utf-8")
            except Exception:
                continue
            if ("/" + "home/") in text:
                fail(f"{f.relative_to(ROOT)} contains a machine-specific absolute home path")
    gradle = read("build.gradle")
    if "tmp/compileJava/freestyle.refmap.json" not in gradle:
        fail("build.gradle must bundle the Mixin APT refmap into the production jar")
    props = read("gradle.properties")
    if "org.gradle.caching=false" not in props:
        fail("gradle.properties must disable build caching to keep Mixin refmap generation reliable")
    packer = read("tools/build_micro_pack.py")
    for required in ("def build_tlauncher(", "def write_checksums(", "SHA256SUMS", "README-TLauncher.txt"):
        if required not in packer:
            fail(f"tools/build_micro_pack.py missing release step: {required}")
    ci = read(".github/workflows/ci.yml")
    for required in ("tools/policy_check.py", "./gradlew spotlessCheck test lint build"):
        if required not in ci:
            fail(f"CI workflow missing step: {required}")
    for lang in ("en_us", "ru_ru", "de_de"):
        path = ROOT / f"src/main/resources/assets/freestyle/lang/{lang}.json"
        try:
            data = json.loads(path.read_text(encoding="utf-8"))
        except Exception as exc:
            fail(f"invalid lang JSON {path.name}: {exc}")
            continue
        if any(key.startswith("freestyle.tablet.") for key in data):
            fail(f"{lang}.json still contains removed rap-battle tablet keys")


def check_quests_and_docs() -> None:
    chapters = ROOT / "micro-pack/overrides/config/ftbquests/quests/chapters"
    for snbt in chapters.glob("*.snbt"):
        text = snbt.read_text(encoding="utf-8")
        if re.search(r'type:\s*"command"', text) or re.search(r'type:\s*"xp"', text):
            fail(f"{snbt.name}: FTB rewards must be native item rewards, not command/xp rewards")
    vision = read("docs/PROJECT_VISION.md")
    if "раса" not in vision.lower() and "race" not in vision.lower():
        fail("PROJECT_VISION must document permanent race/domain separation")
    context = read("docs/LEARNING_ENGINE_CONTEXT.md")
    if "LearnerRace" not in context:
        fail("LEARNING_ENGINE_CONTEXT must document LearnerRace encapsulation")
    for path in (
        "src/main/java/com/freestyle/mod/learning/client/LearningClient.java",
        "src/main/java/com/freestyle/mod/server/Groq.java",
    ):
        text = read(path)
        if re.search(r"LOGGER\.(info|warn|error).*?(\.key|opencode_key|oc_sk_)", text):
            fail(f"{path}: possible API key logging")


def main() -> int:
    check_forbidden_sources()
    check_race_invariants()
    check_debug_commands()
    check_ui_rules()
    check_pack()
    check_bestiary()
    check_spellbook_sync()
    check_agent_docs_and_release()
    check_quests_and_docs()
    if errors:
        print("POLICY CHECK FAILED:")
        for err in errors:
            print(" -", err)
        return 1
    print("policy check: OK")
    return 0


if __name__ == "__main__":
    sys.exit(main())
