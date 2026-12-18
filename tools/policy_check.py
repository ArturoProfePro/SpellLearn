#!/usr/bin/env python3
"""Deterministic repository policy gate for the SpellLearn pre-commit hook."""
from __future__ import annotations

import json
import re
import subprocess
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
        "src/main/java/com/spelllearn/mod/learning/api/SpellCatalog.java",
        "src/main/java/com/spelllearn/mod/learning/api/SpellDefinition.java",
        "src/main/java/com/spelllearn/mod/learning/client/SkillBookScreen.java",
        "src/main/java/com/spelllearn/mod/learning/core/SpellProgression.java",
        "src/main/java/com/spelllearn/mod/learning/server/SpellEffects.java",
        "src/main/java/com/spelllearn/mod/battle/IeltsGrammarDrill.java",
        "src/main/java/com/spelllearn/mod/client/IeltsGrammarDrillScreen.java",
        "src/main/java/com/spelllearn/mod/client/IeltsChartRenderer.java",
    ]
    for rel in forbidden_files:
        if (ROOT / rel).exists():
            fail(f"removed legacy class returned: {rel}")
    patterns = [
        (r"\bSpellProgression\b", "legacy SpellProgression reference"),
        (r"\bSpellEffects\b", "legacy SpellEffects reference"),
        (r"\bSkillBookScreen\b", "legacy SkillBookScreen reference"),
        (r"\bFriCommands\b", "legacy /fri command class"),
        (r"\bIeltsGrammarDrill(Screen)?\b", "removed 3-question grammar drill reference"),
        (r"\bIeltsChartRenderer\b", "removed synthetic Task 1 chart renderer reference"),
    ]
    for path in (ROOT / "src/main/java").rglob("*.java"):
        text = path.read_text(encoding="utf-8")
        for pattern, label in patterns:
            if re.search(pattern, text):
                fail(f"{path.relative_to(ROOT)}: {label}")
    # Player-facing command must stay /learn; old roots stay removed.
    cmd_text = read(
        "src/main/java/com/spelllearn/mod/learning/client/LearningCommands.java"
    )
    for cmd in ("/fri", "/ielts", "/voice"):
        if re.search(rf'literal\("{cmd[1:]}"\)', cmd_text):
            fail(f"removed command is still registered: {cmd}")
    if "learn-debug" in cmd_text:
        fail("debug commands must be server-side operator-only, not in player LearningCommands")


def check_secrets_and_private_paths() -> None:
    """Blocks API keys, tokens, .env files and machine-specific home paths in tracked files."""
    raw = subprocess.run(
        ["git", "ls-files", "-z"], cwd=ROOT, capture_output=True, check=True
    ).stdout
    secret_patterns = (
        (r"AIza[0-9A-Za-z_-]{25,}", "Gemini API key"),
        (r"gsk_[A-Za-z0-9_-]{20,}", "Groq API key"),
        (r"oc_sk_[A-Za-z0-9_-]{10,}", "OpenCode key"),
        (r"sk-(?:or-|proj-)?[A-Za-z0-9_-]{20,}", "OpenAI/OpenRouter key"),
        (r"gh[pousr]_[A-Za-z0-9_]{20,}|github_pat_[A-Za-z0-9_]{20,}", "GitHub token"),
        (r"-----BEGIN [A-Z ]*PRIVATE KEY-----", "private key block"),
        (r"\b\d{8,10}:[A-Za-z0-9_-]{35}\b", "Telegram bot token"),
        (r"/" + r"home/[A-Za-z0-9._-]+/", "machine-specific home path"),
        (r"[A-Za-z]:\\\\Users\\\\", "Windows user path"),
    )
    binary_ext = {".ogg", ".zip", ".jar", ".png", ".so", ".dll", ".dylib", ".class", ".wav"}
    for rel in raw.decode("utf-8").split("\0"):
        if not rel:
            continue
        path = ROOT / rel
        name = path.name.lower()
        if name == ".env" or name.startswith(".env.") or name.endswith(".pem"):
            fail(f"tracked sensitive file is not allowed: {rel}")
            continue
        if path.suffix.lower() in binary_ext or not path.is_file():
            continue
        try:
            text = path.read_text(encoding="utf-8")
        except (UnicodeDecodeError, OSError):
            continue
        for pattern, label in secret_patterns:
            if re.search(pattern, text):
                fail(f"{rel}: possible {label} committed")
    # Also block untracked local env files from accidentally slipping into a later add.
    for name in (".env", ".env.local", ".env.production", ".env.development"):
        if (ROOT / name).exists():
            fail(f"local env file present in repository root: {name}")


def check_project_identity() -> None:
    props = read("gradle.properties")
    for line in ("mod_id=spelllearn", "mod_group_id=com.spelllearn"):
        if line not in props:
            fail(f"gradle.properties missing SpellLearn identity: {line}")
    if "rootProject.name = 'spelllearn'" not in read("settings.gradle"):
        fail("settings.gradle must use rootProject.name = 'spelllearn'")
    mods = read("src/main/resources/META-INF/mods.toml")
    if 'modId = "spelllearn"' not in mods or 'displayName = "SpellLearn"' not in mods:
        fail("mods.toml must declare modId spelllearn and displayName SpellLearn")
    if not (ROOT / "src/main/java/com/spelllearn/mod/SpellLearnMod.java").is_file():
        fail("missing main class com.spelllearn.mod.SpellLearnMod")
    for legacy_path in (
        "src/main/java/com/freestyle",
        "src/test/java/com/freestyle",
        "src/main/resources/assets/freestyle",
        "src/main/resources/data/freestyle",
        "src/main/resources/freestyle-vosk",
        "src/main/resources/freestyle.mixins.json",
        "micro-pack/overrides/config/freestyle-common.toml",
        "micro-pack/overrides/config/puffish_skills/categories/freestyle",
    ):
        if (ROOT / legacy_path).exists():
            fail(f"legacy Freestyle path still exists: {legacy_path}")
    mixins = read("src/main/resources/spelllearn.mixins.json")
    if '"package": "com.spelllearn.mod.mixin"' not in mixins:
        fail("spelllearn.mixins.json must target com.spelllearn.mod.mixin")
    if '"refmap": "spelllearn.refmap.json"' not in mixins:
        fail("spelllearn.mixins.json must reference spelllearn.refmap.json")
    for path in (ROOT / "src/main/java").rglob("*.java"):
        if path.name == "LegacyMigration.java":
            continue
        text = path.read_text(encoding="utf-8")
        if re.search(r"com\.freestyle|FreestyleMod|FreestyleRPG|freestyle_|freestyle-", text):
            fail(f"{path.relative_to(ROOT)}: legacy Freestyle namespace leaked into active code")
    for path in (ROOT / "src/main/resources").rglob("*"):
        if not path.is_file() or path.suffix in {".ogg", ".zip", ".jar", ".png", ".so", ".dll", ".dylib"}:
            continue
        try:
            text = path.read_text(encoding="utf-8")
        except Exception:
            continue
        # Match legacy namespace tokens/identifiers; the ordinary English word "freestyle"
        # (e.g. "freestyle dining" in a verbatim IELTS passage) is legitimate site content.
        if re.search(r"com\.freestyle|FreestyleMod|FreestyleRPG|freestyle_|freestyle-|freestyle\.", text):
            fail(f"{path.relative_to(ROOT)}: legacy Freestyle namespace leaked into resources")


def check_legacy_migration() -> None:
    migration = read("src/main/java/com/spelllearn/mod/migration/LegacyMigration.java")
    for required in (
        "freestyle_learning",
        "freestyle_wins",
        "freestyle_setup",
        "freestyle_world",
        "freestyle-client.properties",
        "freestyle-server.properties",
        "freestyle-common.toml",
        "migratePufferfishConfig",
        "migratePufferfishSkills",
        "puffish_skills",
        "spelllearn",
    ):
        if required not in migration:
            fail(f"LegacyMigration missing compatibility mapping: {required}")
    mod = read("src/main/java/com/spelllearn/mod/SpellLearnMod.java")
    if "LegacyMigration.migrateStartup" not in mod:
        fail("SpellLearnMod must run LegacyMigration.migrateStartup before config registration")
    learning = read("src/main/java/com/spelllearn/mod/learning/server/LearningService.java")
    if "LegacyMigration.migratePlayer" not in learning:
        fail("LearningService must migrate legacy player profile data lazily")
    world = read("src/main/java/com/spelllearn/mod/server/WorldSetup.java")
    for required in (
        "LegacyMigration.migratePlayer",
        "LegacyMigration.LEGACY_WORLD_DATA",
        "LegacyMigration.migratePufferfishSkills",
    ):
        if required not in world:
            fail(f"WorldSetup missing migration hook: {required}")
    bestiary = read("src/main/java/com/spelllearn/mod/learning/server/BestiaryProgress.java")
    if "LegacyMigration.migratePlayer" not in bestiary:
        fail("BestiaryProgress must migrate legacy spelllearn_wins before reading")
    for path, call in (
        ("src/main/java/com/spelllearn/mod/client/ClientConfig.java", "LegacyMigration.migrateClientConfig"),
        ("src/main/java/com/spelllearn/mod/server/JudgeConfig.java", "LegacyMigration.migrateServerConfig"),
    ):
        if call not in read(path):
            fail(f"{path} must migrate legacy properties config before reading")
    test = ROOT / "src/test/java/com/spelllearn/mod/migration/LegacyMigrationTest.java"
    if not test.is_file():
        fail("missing LegacyMigrationTest for renamed persistent keys/config files")


def check_race_invariants() -> None:
    profile = read("src/main/java/com/spelllearn/mod/learning/core/LearningProfile.java")
    race = read("src/main/java/com/spelllearn/mod/learning/core/LearnerRace.java")
    service = read(
        "src/main/java/com/spelllearn/mod/learning/server/LearningService.java"
    )
    net = read("src/main/java/com/spelllearn/mod/learning/net/LearningNet.java")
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
    english_domain = read("src/main/java/com/spelllearn/mod/learning/core/EnglishDomain.java")
    german_domain = read("src/main/java/com/spelllearn/mod/learning/core/GermanDomain.java")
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
        "private Set<String> taught",
        "Collections.unmodifiableSet",
        "public Set<String> learned()",
        "public boolean markTaught(",
    ):
        if required not in german_domain:
            fail(f"GermanDomain must encapsulate state: {required}")
    bank = read(
        "src/main/java/com/spelllearn/mod/learning/content/DeutschExamBank.java"
    )
    for required in (
        'STAGE_LESSON = "lesson"',
        'STAGE_TEST = "test"',
        "public static NextTask nextTask(",
        "public static ReadingExam readingExamForLesson(",
        "public static WritingTask writingTaskForLesson(",
        "public static SpeakingPrompt speakingPromptForLesson(",
        "public static CourseCatalog.ListeningExercise listeningExerciseForLesson(",
    ):
        if required not in bank:
            fail(f"DeutschExamBank missing ordered lesson rule: {required}")
    service = read("src/main/java/com/spelllearn/mod/learning/server/LearningService.java")
    for required in ("nextDeutschTask(", "STAGE_LESSON", "german.markTaught(", "german.learned()"):
        if required not in service:
            fail(f"LearningService missing ordered German progress rule: {required}")
    net_legacy = read("src/main/java/com/spelllearn/mod/net/Net.java")
    if "String stage)" not in net_legacy or 'buf.writeUtf(this.stage' not in net_legacy:
        fail("Net.IeltsOpenExam must carry the lesson/test stage")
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
    if not version or int(version.group(1)) < 8:
        fail("LearningNet protocol VERSION must be >= 8 for race, bestiary and Anki batches")
    if "race" not in re.search(r"public record Sync\((.*?)\)", net, re.S).group(1):
        fail("LearningNet.Sync must carry the chosen race")
    screen = read(
        "src/main/java/com/spelllearn/mod/learning/client/RaceSelectScreen.java"
    )
    if "ChooseRace" not in read(
        "src/main/java/com/spelllearn/mod/learning/client/LearningClient.java"
    ):
        fail("LearningClient must send ChooseRace")
    if "shouldCloseOnEsc" not in screen or "return false" not in screen:
        fail("RaceSelectScreen must not be dismissible without a choice")


def check_debug_commands() -> None:
    debug = read(
        "src/main/java/com/spelllearn/mod/learning/server/LearningDebugCommands.java"
    )
    mod = read("src/main/java/com/spelllearn/mod/SpellLearnMod.java")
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
        "openDebugPracticeExam",
    ):
        if required not in debug:
            fail(f"LearningDebugCommands missing: {required}")
    for sub in (
        "race",
        "debug",
        "arena",
        "reset",
        "charges",
        "track",
        "wins",
        "bestiary",
        "info",
        "exam",
    ):
        if f'literal("{sub}")' not in debug:
            fail(f"LearningDebugCommands missing subcommand: {sub}")
    if "LearningDebugCommands::onRegister" not in mod:
        fail("SpellLearnMod must register LearningDebugCommands on the Forge event bus")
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
        "src/main/java/com/spelllearn/mod/learning/client/LearningScreen.java"
    )
    grimoire = read(
        "src/main/java/com/spelllearn/mod/learning/client/GrimoireScreen.java"
    )
    for name, text in (("LearningScreen", codex), ("GrimoireScreen", grimoire)):
        if "drawScaled" not in text:
            fail(f"{name} must scale/clip long text to its panel")
    if "compact" not in codex or "actionTop" not in codex:
        fail("LearningScreen must keep the compact 480x270-safe layout")


def check_ai_and_tts() -> None:
    """Guards OpenCode Go timeout retry budgets and the Google TTS replacement (no Kokoro)."""
    for path in (ROOT / "src/main/java").rglob("*.java"):
        text = path.read_text(encoding="utf-8")
        if "kokoro" in text.lower():
            fail(f"{path.relative_to(ROOT)}: Kokoro TTS must stay removed (Google TTS is active)")
    groq = re.sub(r"\s+", " ", read("src/main/java/com/spelllearn/mod/server/Groq.java"))
    for required in (
        "OPENCODE_AUDIO_MIN_TIMEOUT_S = 150",
        "OPENCODE_WRITING_MIN_TIMEOUT_S = 120",
        "OPENCODE_TEST_MIN_TIMEOUT_S = 55",
        "OPENCODE_TEXT_MODEL = \"deepseek-v4.1-flash-fast\"",
        "OPENCODE_TEXT_FALLBACK_MODEL = \"deepseek-v4.1-flash\"",
        "OPENCODE_TRANSCRIBE_SHARE = 0.7",
        "TIMEOUT_RETRY_EXTRA_NS = 45_000_000_000L",
        "isTransientFailure",
        "askText",
        "new Groq.Fail(-1",
    ):
        if required not in groq:
            fail(f"Groq OpenCode Go timeout/retry guard missing: {required}")
    session = re.sub(r"\s+", " ", read("src/main/java/com/spelllearn/mod/client/Session.java"))
    if "AI_WAIT_NANOS = 300_000_000_000L" not in session or "this.judging ? AI_WAIT_NANOS" not in session:
        fail("Session AI judge wait must cover the OpenCode 150 s budget + retries (300 s)")
    tts = read("src/main/java/com/spelllearn/mod/audio/IeltsTtsPlayer.java")
    for required in (
        "translate.google.",
        "client=tw-ob",
        "splitGoogleTextChunks",
        "synthesizeGoogleRaw",
        "findOnPath(\"ffmpeg\")",
        "findOnPath(\"mpg123\")",
    ):
        if required not in tts:
            fail(f"IeltsTtsPlayer Google TTS guard missing: {required}")
    if "Google TTS" not in read("src/main/java/com/spelllearn/mod/client/ShowHud.java"):
        fail("ShowHud must label the examiner TTS as Google TTS")
    docs = read("docs/OPENCODE_GO.md") + read("docs/LEARNING_ENGINE_CONTEXT.md")
    if (
        "150" not in docs
        or "Google TTS" not in docs
        or "deepseek-v4.1-flash-fast" not in docs
        or "SPELLLEARN_E2E_AUDIO" not in docs
    ):
        fail("docs must describe the fast text judge, 150 s budget, E2E recordings and Google TTS")


def check_vocab_anki_batches() -> None:
    """Guards expanded active-recall packs and the day-based batch/Anki scheduler."""
    packs_path = ROOT / "src/main/resources/assets/spelllearn/learning/packs.json"
    try:
        data = json.loads(packs_path.read_text(encoding="utf-8"))
    except Exception as exc:  # noqa: BLE001
        fail(f"cannot load learning packs: {exc}")
        return
    tracks = {t.get("id"): t for t in data.get("tracks", []) if isinstance(t, dict)}
    tags = [
        "dash",
        "haste",
        "prospect",
        "heal",
        "shield",
        "fireball",
        "frost",
        "leap",
        "lightning",
        "veil",
        "lumen",
        "strength",
        "tide",
    ]
    for track_id in ("en", "de"):
        track = tracks.get(track_id)
        if not track:
            fail(f"learning packs missing track: {track_id}")
            continue
        words = track.get("words", [])
        if len(words) < 160 or len(words) % 20 != 0:
            fail(f"{track_id} pack must have >=160 words divisible by 20, got {len(words)}")
        ids = set()
        texts = set()
        for w in words:
            wid = str(w.get("id", ""))
            word = str(w.get("word", "")).strip().lower()
            if wid in ids or word in texts:
                fail(f"{track_id} pack duplicate word/id: {wid} {word}")
            ids.add(wid)
            texts.add(word)
            if not str(w.get("prompt", "")).strip() or not str(w.get("example", "")).strip():
                fail(f"{track_id} word {wid} missing prompt/example")
        counts = [sum(1 for w in words if w.get("spell") == tag) for tag in tags]
        if min(counts) < 4 or max(counts) - min(counts) > 1:
            fail(f"{track_id} spell tag pools not balanced/min4: {counts}")
    planner = read("src/main/java/com/spelllearn/mod/learning/core/WordPlanner.java")
    for required in ("BATCH_SIZE = 20", "availableWords(", "currentBatch(", "batchCount("):
        if required not in planner:
            fail(f"WordPlanner missing Anki batch rule: {required}")
    stats = read("src/main/java/com/spelllearn/mod/learning/core/LearningStats.java")
    if "WordPlanner.availableWords" not in stats:
        fail("LearningStats must count only unlocked batch words")
    rules = read("src/main/java/com/spelllearn/mod/learning/core/LearningRules.java")
    for required in ("nextDay", "intervalDays", "recordEvidenceCorrect"):
        if required not in rules:
            fail(f"LearningRules missing day-based Anki scheduling: {required}")
    net = read("src/main/java/com/spelllearn/mod/learning/net/LearningNet.java")
    version = re.search(r'VERSION\s*=\s*"(\d+)"', net)
    if not version or int(version.group(1)) < 8:
        fail("LearningNet protocol VERSION must be >= 8 for Anki batch fields")
    for required in ("packWords", "batchCount", "batch"):
        if required not in net:
            fail(f"LearningNet.TrackView missing batch field: {required}")
    screen = read("src/main/java/com/spelllearn/mod/learning/client/LearningScreen.java")
    if "Batch " not in screen:
        fail("LearningScreen must show active Anki batch progress")
    docs = read("README.md") + read("docs/PROJECT_VISION.md") + read("AGENTS.md")
    if "Anki" not in docs or "160" not in docs:
        fail("docs must describe 160-word packs and Anki batch scheduling")


def check_ielts_content() -> None:
    """Guards the expanded English IELTS banks and real bundled Task 1 chart images."""
    ielts_dir = ROOT / "src/main/resources/assets/spelllearn/ielts"
    try:
        speaking = json.loads((ielts_dir / "prompts_en.json").read_text(encoding="utf-8"))
        writing = json.loads((ielts_dir / "writing_fallback.json").read_text(encoding="utf-8"))
        reading = json.loads((ielts_dir / "reading_fallback.json").read_text(encoding="utf-8"))
        listening = json.loads((ielts_dir / "listening_fallback.json").read_text(encoding="utf-8"))
    except Exception as exc:  # noqa: BLE001
        fail(f"cannot load IELTS banks: {exc}")
        return
    tier_counts = {str(t): len(speaking.get("tiers", {}).get(str(t), [])) for t in range(1, 6)}
    speaking_prompts = sum(tier_counts.values())
    if speaking_prompts < 586 or any(count < 95 for count in tier_counts.values()):
        fail(f"English speaking bank regressed: {tier_counts}")
    rounds = sum(
        len(p.get("rounds", []))
        for prompts in speaking.get("tiers", {}).values()
        for p in prompts
    )
    if rounds < 984:
        fail(f"English speaking round count regressed: {rounds}")
    def test_slug(value: str) -> str:
        return re.sub(r"-p\d+-s\d+$", "", str(value))

    def total_marks(bank: list[dict]) -> int:
        return sum(
            len(q.get("numbers") or [q.get("number")])
            for section in bank
            for q in section.get("questions", [])
        )

    reading_tests = {test_slug(x.get("id", "")) for x in reading}
    if len(reading) < 1197 or len(reading_tests) < 399 or total_marks(reading) < 15960:
        fail(
            "English reading bank regressed: "
            f"sections={len(reading)} tests={len(reading_tests)} marks={total_marks(reading)}"
        )
    listening_playable = [
        x
        for x in listening
        if str(x.get("audioPath", "")).startswith("http") and x.get("questions")
    ]
    listening_tests = {test_slug(x.get("id", "")) for x in listening}
    listening_transcripts = sum(1 for x in listening if x.get("transcript"))
    if (
        len(listening) < 452
        or len(listening_tests) < 113
        or len(listening_playable) != len(listening)
        or total_marks(listening) < 4520
        or listening_transcripts < 452
    ):
        fail(
            "English listening bank regressed (must be fully playable, image-free): "
            f"rows={len(listening)} tests={len(listening_tests)} "
            f"playable={len(listening_playable)} marks={total_marks(listening)} "
            f"transcripts={listening_transcripts}"
        )
    reading_multi = sum(
        1 for sec in reading for q in sec.get("questions", []) if q.get("kind") == "multi"
    )
    listening_multi = sum(
        1 for sec in listening for q in sec.get("questions", []) if q.get("kind") == "multi"
    )
    if reading_multi < 212 or listening_multi < 165:
        fail(
            f"English multi-select checkbox groups regressed: reading={reading_multi} listening={listening_multi}"
        )
    for skill_name, bank in (("reading", reading), ("listening", listening)):
        blank = sum(
            1
            for sec in bank
            for q in sec.get("questions", [])
            if not str(q.get("prompt", "")).strip()
            or not str(q.get("answer", "")).strip()
            or not str(q.get("instructions", "")).strip()
        )
        if blank:
            fail(f"English {skill_name} bank has {blank} question(s) with blank prompt/answer/instructions")
    for doc_name in ("README.md", "AGENTS.md", "docs/PROJECT_VISION.md", "docs/LEARNING_ENGINE_CONTEXT.md"):
        doc_text = read(doc_name)
        if "1197" not in doc_text or "452" not in doc_text or "399" not in doc_text or "113" not in doc_text:
            fail(f"{doc_name} must document filtered 1197/399 Reading and 452/113 Listening bank counts")
    task1 = [w for w in writing if w.get("task") == "task1"]
    task2 = [w for w in writing if w.get("task") == "task2"]
    if len(task1) < 32 or len(task2) < 327 or len(writing) < 359:
        fail(
            f"English writing bank regressed: total={len(writing)} task1={len(task1)} task2={len(task2)}"
        )
    seen_ids: set[str] = set()
    seen_prompts: set[tuple[str, str]] = set()
    seen_images: set[str] = set()
    accounts_asset = ROOT / "src/main/resources/assets/spelllearn"
    for w in writing:
        wid = str(w.get("id", ""))
        if wid in seen_ids:
            fail(f"duplicate writing exam id: {wid}")
        seen_ids.add(wid)
        prompt_key = (str(w.get("task", "")), re.sub(r"\W+", " ", str(w.get("prompt", "")).lower()).strip())
        if prompt_key in seen_prompts:
            fail(f"duplicate writing prompt: {wid}")
        seen_prompts.add(prompt_key)
        if w.get("task") != "task1":
            continue
        resource = str(w.get("imageResource", "")).strip()
        if not resource.startswith("ielts/charts/") or not resource.endswith(".png"):
            fail(f"Task 1 {wid} must bundle a PNG imageResource, got {resource!r}")
            continue
        if resource in seen_images:
            fail(f"duplicate Task 1 chart image resource: {resource}")
        seen_images.add(resource)
        path = accounts_asset / resource
        if not path.is_file():
            fail(f"missing bundled Task 1 chart PNG: {resource}")
            continue
        data = path.read_bytes()
        if len(data) < 1024 or not data.startswith(b"\x89PNG\r\n\x1a\n"):
            fail(f"invalid bundled Task 1 chart PNG: {resource}")
    referenced_charts = {Path(r).name for r in seen_images}
    for png in (ielts_dir / "charts").glob("t1-*.png"):
        if png.name not in referenced_charts:
            fail(f"unreferenced bundled Task 1 chart PNG: {png.name}")
    screen = read("src/main/java/com/spelllearn/mod/client/IeltsWritingScreen.java")
    if "Task1ChartImages.get(" not in screen:
        fail("IeltsWritingScreen must render real Task 1 chart images via Task1ChartImages")
    images = read("src/main/java/com/spelllearn/mod/client/Task1ChartImages.java")
    if "NativeImage.read" not in images or "DynamicTexture" not in images:
        fail("Task1ChartImages must decode bundled PNGs into dynamic textures")
    for doc_name in ("README.md", "docs/LEARNING_ENGINE_CONTEXT.md", "CHANGELOG.md"):
        doc = read(doc_name)
        if not any(url in doc for url in ("ieltsliz.com", "engnovate.com", "Writing9", "writing9.com")):
            fail(f"{doc_name} must document the IELTS content expansion sources")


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
    if config.get("categories") != ["spelllearn"]:
        fail("Pufferfish config must contain only the unified spelllearn category")
    for legacy in ("en", "de", "freestyle"):
        if (skills_root / "categories" / legacy).exists():
            fail(f"legacy puffish category dir still exists: {legacy}")
    tree_dir = skills_root / "categories/spelllearn"
    if not tree_dir.is_dir():
        fail("missing unified spelllearn category dir")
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
    common = read("micro-pack/overrides/config/spelllearn-common.toml")
    for line in ("peacefulCombat = false", "autoChallenge = false", "onSpellCast ="):
        if line not in common:
            fail(f"spelllearn-common.toml missing required setting: {line}")
    if "onSkillTest" in common or "irons_skills:" in common:
        fail("spelllearn-common.toml still references removed custom skills")
    if "puffish_skills points add {player} spelllearn" not in common:
        fail("reward hooks must target the unified spelllearn tree")


def check_bestiary() -> None:
    service = read("src/main/java/com/spelllearn/mod/learning/server/LearningService.java")
    screen = read("src/main/java/com/spelllearn/mod/learning/client/MobGradeScreen.java")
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
    if "import com.spelllearn.mod.server.BattleManager" in service or "BattleManager." in service:
        fail("LearningService must not depend on legacy BattleManager")
    adapter = read("src/main/java/com/spelllearn/mod/learning/server/BestiaryProgress.java")
    for required in (
        "spelllearn_wins",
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
    net = read("src/main/java/com/spelllearn/mod/learning/net/LearningNet.java")
    service = read("src/main/java/com/spelllearn/mod/learning/server/LearningService.java")
    bridge = read("src/main/java/com/spelllearn/mod/learning/server/IronSpellsBridge.java")
    client = read("src/main/java/com/spelllearn/mod/learning/client/LearningClient.java")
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
    if "tmp/compileJava/spelllearn.refmap.json" not in gradle:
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
        path = ROOT / f"src/main/resources/assets/spelllearn/lang/{lang}.json"
        try:
            data = json.loads(path.read_text(encoding="utf-8"))
        except Exception as exc:
            fail(f"invalid lang JSON {path.name}: {exc}")
            continue
        if any(key.startswith("spelllearn.tablet.") for key in data):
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
        "src/main/java/com/spelllearn/mod/learning/client/LearningClient.java",
        "src/main/java/com/spelllearn/mod/server/Groq.java",
    ):
        text = read(path)
        if re.search(r"LOGGER\.(info|warn|error).*?(\.key|opencode_key|oc_sk_)", text):
            fail(f"{path}: possible API key logging")


def main() -> int:
    check_project_identity()
    check_secrets_and_private_paths()
    check_legacy_migration()
    check_forbidden_sources()
    check_race_invariants()
    check_debug_commands()
    check_ui_rules()
    check_ai_and_tts()
    check_vocab_anki_batches()
    check_ielts_content()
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
