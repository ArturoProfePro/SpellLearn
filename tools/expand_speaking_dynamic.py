#!/usr/bin/env python3
"""Expand prompts_en.json with 150+ diverse IELTS Speaking prompts across all 5 tiers,
recycling real academic vocabulary from the Engnovate trainer deck while strictly obeying
every IeltsBankTest constraint (4 lines/round, <=48 chars/line, ^[a-z]+$ targets, exact round counts).
"""

from __future__ import annotations

import argparse
import json
import os
import random
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DEFAULT_BANK = ROOT / "src/main/resources/assets/spelllearn/ielts/prompts_en.json"
DEFAULT_VOCAB = ROOT / "external/engnovate/trainer/vocab.json"

EXAMINERS = {
    1: ["Examiner Cloud [P1 · 5.5]", "Examiner Sparrow [P1 · 5.5]", "Examiner Fox [P1 · 5.5]", "Examiner Owl [P1 · 5.5]", "Examiner Rabbit [P1 · 5.5]"],
    2: ["Examiner Bones [P1+ · 6.0]", "Examiner Trader [P1+ · 6.0]", "Examiner Witch [P1+ · 6.0]", "Examiner Villager [P1+ · 6.0]", "Examiner Piglin [P1+ · 6.0]"],
    3: ["Examiner Kaboom [P2 · 6.5]", "Examiner Piglin [P2 · 6.5]", "Examiner Warden [P2 · 6.5]", "Examiner Golem [P2 · 6.5]", "Examiner Phantom [P2 · 6.5]"],
    4: ["Examiner Ender [P3 · 7.0]", "Examiner Warden [P3 · 7.0]", "Examiner Phantom [P3 · 7.0]", "Examiner Blaze [P3 · 7.0]", "Examiner Wither [P3 · 7.0]"],
    5: ["Chief Warden [P3 · 7.5]", "Final Examiner [P3 · 7.5]", "Examiner Void [P3 · 7.5]", "Examiner Dragon [P3 · 7.5]", "Examiner Titan [P3 · 7.5]"],
}

PART1_TOPICS = [
    ("coffee", "Coffee & Cafes", "Do you enjoy visiting local", "cafes, and what drink do you", "usually order there?", ["cafe", "aroma", "relax", "social", "routine", "cozy"]),
    ("mornings", "Morning Routines", "What does your typical", "morning routine look like", "on busy weekdays?", ["habit", "schedule", "fresh", "focus", "breakfast", "early"]),
    ("photos", "Photography", "Do you like taking photos", "on your phone, and what", "subjects do you capture?", ["memory", "capture", "moment", "portrait", "gallery", "vivid"]),
    ("shoes", "Footwear & Style", "How do you choose comfortable", "shoes, and do you prefer", "style over durability?", ["comfort", "durable", "style", "practical", "pair", "walk"]),
    ("noise", "Quiet & Noise", "Where do you go when you", "need quiet time, and what", "sounds bother you most?", ["peaceful", "quiet", "focus", "noisy", "calm", "distract"]),
    ("gifts", "Gifts & Occasions", "What kind of gift do you", "enjoy choosing for close", "friends or family?", ["thoughtful", "present", "surprise", "grateful", "budget", "memory"]),
    ("cooking", "Home Cooking", "How often do you cook meals", "at home, and what dish can", "you prepare well?", ["recipe", "healthy", "fresh", "flavor", "kitchen", "simple"]),
    ("parks", "Public Parks", "Are there pleasant green", "parks near your home, and", "how do residents use them?", ["greenery", "stroll", "shade", "bench", "outdoor", "fresh"]),
    ("mirrors", "Daily Habits", "How important is appearance", "in daily life, and how long", "do you spend getting ready?", ["neat", "mirror", "habit", "confidence", "brief", "ready"]),
    ("keys", "Memory & Organization", "How do you keep track of", "keys and small items so", "you rarely lose them?", ["habit", "drawer", "remind", "pocket", "careful", "locate"]),
    ("cycling", "Cycling & Walking", "Do you prefer walking or", "cycling short distances in", "your neighborhood?", ["healthy", "commute", "lane", "exercise", "steady", "active"]),
    ("snacks", "Food & Snacks", "What snacks do you eat while", "studying, and have your", "tastes changed since childhood?", ["snack", "crave", "healthy", "habit", "sweet", "moderate"]),
    ("bags", "Bags & Backpacks", "What items do you always", "carry in your backpack", "when leaving home?", ["practical", "pocket", "laptop", "lightweight", "daily", "gear"]),
    ("handwriting", "Writing & Notes", "Do you still write notes", "by hand, or do you type", "almost everything now?", ["notebook", "memory", "digital", "neat", "speed", "journal"]),
    ("museums", "Local Museums", "Did you enjoy visiting", "museums as a child, and do", "you visit them today?", ["exhibit", "history", "curious", "culture", "artifact", "learn"]),
    ("plants", "Indoor Plants", "Do you keep plants at home,", "and why do many people enjoy", "gardening indoors?", ["greenery", "water", "care", "calm", "window", "alive"]),
    ("holidays", "Public Holidays", "Which public holiday in your", "country do you look forward", "to the most, and why?", ["tradition", "gather", "festive", "celebrate", "family", "feast"]),
    ("maps", "Maps & Navigation", "Do you still use paper maps", "or rely strictly on GPS apps", "when visiting new places?", ["route", "explore", "offline", "sense", "landmark", "guide"]),
    ("languages", "Learning Languages", "What part of learning", "English feels most natural", "or challenging for you?", ["fluent", "practice", "phrase", "accent", "listen", "daily"]),
    ("emails", "Messages & Emails", "Do you prefer short voice", "messages or clear emails", "when planning with others?", ["concise", "reply", "formal", "quick", "clarify", "contact"]),
    ("sky", "Night Sky & Stars", "Do you ever look at the night", "sky, and is stargazing easy", "in your area?", ["stars", "clear", "wonder", "city", "horizon", "bright"]),
    ("chocolate", "Treats & Desserts", "Why is chocolate a popular", "gift worldwide, and when do", "you usually eat it?", ["treat", "bitter", "share", "reward", "flavor", "mood"]),
    ("jewelry", "Accessories", "Do you wear watches or", "simple accessories daily,", "or prefer none at all?", ["watch", "subtle", "gift", "classic", "memory", "light"]),
    ("libraries", "Libraries", "How often do you visit", "libraries for quiet study", "or borrowing books?", ["quiet", "shelf", "borrow", "focus", "archive", "study"]),
    ("swimming", "Water & Swimming", "Did you learn to swim young,", "and is swimming popular", "where you live?", ["pool", "fitness", "breathe", "safe", "summer", "stroke"]),
    ("laughter", "Humor & Comedy", "What makes you laugh easily,", "and do you share funny", "clips with friends?", ["humor", "comedy", "smile", "share", "cheer", "story"]),
    ("shoes2", "Shopping Habits", "Do you enjoy browsing small", "shops or ordering quickly", "online from home?", ["browse", "price", "compare", "deliver", "choice", "save"]),
    ("sleep", "Sleep & Rest", "How many hours of sleep do", "you need to feel sharp and", "productive all day?", ["rest", "energy", "alarm", "deep", "habit", "recover"]),
    ("letters", "Postcards & Cards", "Have you ever sent a real", "postcard while travelling,", "or saved handwritten cards?", ["keepsake", "stamp", "personal", "travel", "warm", "write"]),
    ("science", "Everyday Science", "Did science lessons excite", "you at school, and what", "topics interest you now?", ["curious", "experiment", "logic", "physics", "discover", "fact"]),
]

PART2_TOPICS = [
    ("p2_skill_learned", "Practical Skill Learned", "Describe a useful practical", "skill you learned, how you", "practised it, and why it", "still helps you today.", ["practice", "steady", "fluent", "improve", "habit", "patient"]),
    ("p2_crowded_place", "Crowded Place Visited", "Describe a very crowded", "place you visited, what", "you saw there, and how", "the atmosphere felt.", ["crowded", "vibrant", "noise", "patience", "escape", "bustle"]),
    ("p2_historical_site", "Historical Building", "Describe an old building", "you remember clearly, its", "design, and why people", "should preserve it.", ["heritage", "preserve", "century", "facade", "archive", "stone"]),
    ("p2_helpful_advice", "Valuable Advice Received", "Describe useful advice", "someone gave you, when", "it happened, and how it", "changed your decision.", ["mentor", "insight", "clarify", "outcome", "wise", "decide"]),
    ("p2_broken_item", "Broken Device Fixed", "Describe an item that broke,", "how you repaired or replaced", "it, and what lesson that", "experience taught you.", ["repair", "durable", "waste", "thrifty", "solution", "fault"]),
    ("p2_sport_event", "Memorable Match", "Describe an exciting sports", "match you watched, who", "competed, and what made", "the ending unforgettable.", ["tension", "cheer", "teamwork", "clutch", "arena", "victory"]),
    ("p2_creative_person", "Creative Person Admired", "Describe a creative person", "whose work inspires you,", "what they make, and why", "they stand out.", ["flair", "original", "craft", "inspire", "vision", "detail"]),
    ("p2_nature_trip", "Natural Scenery", "Describe an area of natural", "beauty you visited, what", "landscape you saw, and", "why you felt refreshed.", ["scenic", "horizon", "tranquil", "breeze", "valley", "wander"]),
    ("p2_team_project", "Group Project Success", "Describe a project you built", "with a team, your role in", "it, and how you solved", "any disagreements.", ["teamwork", "deadline", "compromise", "delegate", "result", "shared"]),
    ("p2_quiet_cafe", "Favorite Study Spot", "Describe a quiet place you", "like studying or reading,", "how often you go, and", "why it boosts focus.", ["minimal", "clutter", "focus", "calm", "ambient", "routine"]),
    ("p2_childhood_toy", "Childhood Favorite", "Describe something you loved", "playing with as a child,", "who gave it to you, and", "why you kept the memory.", ["nostalgia", "curious", "imaginative", "gift", "simple", "cherish"]),
    ("p2_free_service", "Good Public Service", "Describe a helpful public", "service in your city, who", "uses it most, and how it", "could get even better.", ["efficient", "citizen", "commute", "reliable", "fund", "modern"]),
    ("p2_wait_patiently", "Waiting Patiently", "Describe a time you had to", "wait a long time, how you", "passed those minutes, and", "whether it was worth it.", ["patient", "delay", "schedule", "calm", "queue", "outcome"]),
    ("p2_book_changed", "Influential Book", "Describe a book or article", "that changed your opinion,", "its main idea, and why", "you recommend it.", ["concept", "insight", "evidence", "persuade", "shift", "author"]),
    ("p2_good_law", "Fair Local Rule", "Describe a fair law or rule", "in society, why it exists,", "and how it protects", "ordinary citizens daily.", ["fairness", "protect", "enforce", "order", "prevent", "safety"]),
    ("p2_unusual_meal", "Memorable Meal", "Describe a special meal you", "shared with others, what", "was served, and why the", "conversation flowed well.", ["cuisine", "aroma", "host", "feast", "lively", "memory"]),
    ("p2_long_journey", "Long Journey Taken", "Describe a long journey you", "made, how you travelled,", "what slowed you down, and", "what you noticed en route.", ["route", "scenery", "delay", "endure", "arrive", "journey"]),
    ("p2_photo_proud", "Favorite Photograph", "Describe a photograph you", "like looking at, when it", "was taken, and the story", "behind that moment.", ["frame", "candid", "memory", "lighting", "smile", "moment"]),
    ("p2_app_daily", "Useful App or Tool", "Describe a digital app you", "use daily, what problem it", "solves for you, and why", "it beats alternatives.", ["interface", "efficient", "sync", "track", "streamline", "reliable"]),
    ("p2_music_piece", "Favorite Song or Piece", "Describe a piece of music", "you listen to often, its", "mood, and when it helps", "you focus or unwind.", ["rhythm", "melody", "focus", "uplift", "lyrics", "tempo"]),
    ("p2_kind_stranger", "Kindness from Stranger", "Describe a time a stranger", "helped you unexpectedly,", "what happened, and how", "you felt afterwards.", ["generous", "stranger", "grateful", "gesture", "kindness", "faith"]),
    ("p2_hard_goal", "Difficult Goal Reached", "Describe an ambitious goal", "you set for yourself, what", "obstacles appeared, and", "how you pushed through.", ["persist", "milestone", "discipline", "cope", "setback", "triumph"]),
    ("p2_outdoor_sport", "New Activity Tried", "Describe a physical activity", "you tried recently, what", "was hard at first, and", "whether you will continue.", ["stamina", "balance", "improve", "coach", "active", "reward"]),
    ("p2_festival_crowd", "Cultural Festival", "Describe a cultural event", "in your country, what", "traditions stood out, and", "why visitors enjoy it.", ["heritage", "parade", "vibrant", "costume", "ritual", "pride"]),
    ("p2_save_money", "Saving for Something", "Describe something expensive", "you saved up to buy, how", "long it took, and whether", "it matched expectations.", ["budget", "thrifty", "deduct", "prioritize", "value", "worth"]),
    ("p2_morning_early", "Waking Up Early", "Describe a day you woke up", "unusually early, why you", "had to, and how the quiet", "hours felt different.", ["dawn", "alert", "quiet", "commute", "schedule", "fresh"]),
    ("p2_teacher_best", "Inspiring Teacher", "Describe a teacher who left", "a strong impression, how", "they explained ideas, and", "what habit you kept.", ["mentor", "clarity", "encourage", "curious", "feedback", "respect"]),
    ("p2_park_visit", "City Park Memory", "Describe a park or garden", "you enjoy visiting, what", "features attract locals,", "and its best season.", ["canopy", "fountain", "stroll", "shade", "bench", "serene"]),
    ("p2_lost_way", "Getting Lost Once", "Describe a time you got", "lost in a new area, how", "you found your route back,", "and what you learned.", ["landmark", "orient", "calm", "ask", "detour", "lesson"]),
    ("p2_science_fact", "Science Topic Liked", "Describe a field of science", "that fascinates you, how", "you first heard of it,", "and its daily impact.", ["theory", "evidence", "research", "innovate", "energy", "curious"]),
]

PART3_TOPICS = [
    ("Housing", "Why do housing costs rise", "so rapidly in major cities,", "and how can planners reduce", "urban overcrowding?", ["housing", "density", "afford", "squalor", "suburb", "policy"]),
    ("Automation", "How will AI reshape entry-", "level jobs, and what skills", "remain uniquely human in", "the modern workplace?", ["automate", "empathy", "retrain", "adapt", "demand", "career"]),
    ("Consumerism", "Why do consumers replace", "working gadgets so quickly,", "and should firms guarantee", "easier repairability?", ["consume", "obsolete", "repair", "waste", "regulate", "durable"]),
    ("Public Transit", "Should city centers charge", "private drivers to fund", "cleaner trains and electric", "bus networks?", ["transit", "subsidize", "emission", "commute", "congestion", "shift"]),
    ("Remote Work", "Does working from home", "strengthen work-life", "balance, or weaken team", "mentorship over time?", ["remote", "autonomy", "isolate", "mentor", "flexible", "output"]),
    ("Media Trust", "How can young readers tell", "credible journalism apart", "from sensational clickbait", "on social platforms?", ["credible", "verify", "bias", "source", "clickbait", "critical"]),
    ("Healthcare", "Should governments spend", "more on preventive health", "campaigns than on costly", "hospital treatments?", ["prevent", "budget", "chronic", "clinic", "welfare", "invest"]),
    ("Tourism Impact", "How can historic destinations", "welcome global visitors", "without pricing out local", "residents or harming heritage?", ["tourism", "preserve", "regulate", "local", "quota", "income"]),
    ("Higher Education", "Does a university degree", "still guarantee social", "mobility, or are vocational", "trades undervalued today?", ["degree", "vocation", "mobility", "tuition", "practical", "demand"]),
    ("Renewable Energy", "What slows the shift from", "fossil fuels to solar and", "wind power in fast-growing", "economies?", ["grid", "storage", "subsidy", "carbon", "invest", "transition"]),
    ("Youth & Screen Time", "Do strict school phone", "bans improve teenage focus,", "or should students learn", "self-regulation instead?", ["focus", "habit", "distract", "balance", "enforce", "mature"]),
    ("Space Spending", "Is funding deep-space", "missions justified when", "poverty and climate threats", "persist on Earth?", ["budget", "spinoff", "poverty", "priority", "discover", "ethics"]),
    ("Privacy vs Security", "Where should societies draw", "the line between public", "camera surveillance and", "citizen privacy rights?", ["privacy", "monitor", "consent", "safety", "abuse", "balance"]),
    ("Local Culture", "Does globalization erase", "traditional languages and", "crafts, or give them a", "wider global audience?", ["heritage", "diverse", "preserve", "global", "craft", "adapt"]),
    ("City Architecture", "Should historic districts", "ban glass skyscrapers to", "keep architectural harmony", "and cultural identity?", ["skyline", "heritage", "density", "modern", "contrast", "zoning"]),
    ("Charity & Tax", "Are private charities better", "at tackling inequality, or", "should state welfare carry", "that responsibility?", ["welfare", "charity", "tax", "accountable", "gap", "policy"]),
    ("Elderly Care", "As populations age rapidly,", "who should bear the main", "cost of eldercare: families", "or national pensions?", ["aging", "pension", "burden", "dignity", "support", "demographics"]),
    ("Food Security", "Can vertical urban farming", "meaningfully reduce food", "imports and transport", "emissions in megacities?", ["harvest", "yield", "import", "supply", "local", "sustain"]),
    ("Water Scarcity", "Should heavy agricultural", "and industrial water users", "face strict quotas during", "seasonal droughts?", ["drought", "quota", "irrigate", "scarce", "conserve", "enforce"]),
    ("Crime & Rehab", "Why does vocational training", "for first-time offenders", "lower repeat crime better", "than harsh isolation?", ["rehab", "offend", "vocation", "reintegrate", "deter", "second"]),
    ("Sports Funding", "Should public sports budgets", "prioritize grassroots parks", "for everyone over elite", "Olympic athletes?", ["grassroots", "elite", "health", "inspire", "public", "budget"]),
    ("Fast Fashion", "Why do shoppers still buy", "cheap disposable clothing", "despite knowing its severe", "environmental cost?", ["textile", "landfill", "impulse", "durable", "ethics", "price"]),
    ("Childhood Play", "Do overly scheduled after-", "school classes limit", "creativity compared with", "unstructured outdoor play?", ["creative", "pressure", "autonomy", "play", "social", "stress"]),
    ("Scientific Literacy", "Why do conspiracy theories", "spread faster online than", "peer-reviewed scientific", "findings today?", ["verify", "emotion", "skeptic", "literacy", "share", "trust"]),
    ("Multilingualism", "Should primary schools teach", "coding and a second foreign", "language with equal weight", "in the curriculum?", ["fluent", "logic", "cognitive", "future", "early", "balance"]),
    ("Animal Conservation", "Should cities create green", "wildlife corridors even if", "land could otherwise build", "new roads or apartments?", ["habitat", "corridor", "species", "expand", "coexist", "protect"]),
    ("Advertising Ethics", "Should ads targeting young", "children be strictly banned", "for sugary foods and pricey", "digital games?", ["persuade", "regulate", "immune", "ethics", "parent", "limit"]),
    ("Public Art", "Are sculptures and murals", "a wise use of municipal", "taxes, or an unnecessary", "luxury during tight budgets?", ["aesthetic", "identity", "budget", "tourist", "vital", "critic"]),
    ("Volunteering", "Does mandatory community", "service teach civic duty,", "or lose meaning unless it", "is freely chosen?", ["civic", "empathy", "genuine", "duty", "incentive", "impact"]),
    ("Lifelong Learning", "Why must mid-career workers", "keep updating skills every", "five years in knowledge", "economies?", ["adapt", "obsolete", "upskill", "resilient", "shift", "career"]),
]


def load_deck_words(vocab_path: Path) -> list[str]:
    if not vocab_path.exists():
        return []
    items = json.loads(vocab_path.read_text(encoding="utf-8"))
    words: list[str] = []
    for it in items:
        w = re.sub(r"[^a-z]", "", str(it.get("word", "")).strip().lower())
        if 4 <= len(w) <= 13:
            words.append(w)
    return list(dict.fromkeys(words))


def pick_targets(base: list[str], extra_pool: list[str], needed: int, rng: random.Random) -> list[str]:
    clean: list[str] = []
    for raw in base:
        w = re.sub(r"[^a-z]", "", raw.lower())
        if w and w not in clean:
            clean.append(w)
    while len(clean) < needed and extra_pool:
        cand = rng.choice(extra_pool)
        if cand not in clean:
            clean.append(cand)
    return clean[:needed]


def make_lines(header: str, l1: str, l2: str, l3: str) -> list[str]:
    out = [header[:48], l1[:48], l2[:48], l3[:48]]
    return [x if x else "Speak clearly." for x in out]


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--bank", type=Path, default=DEFAULT_BANK)
    parser.add_argument(
        "--vocab",
        type=Path,
        default=Path(os.environ.get("IELTS_VOCAB_JSON", DEFAULT_VOCAB)),
    )
    args = parser.parse_args(argv)
    bank_path = args.bank if args.bank.is_absolute() else ROOT / args.bank
    vocab_path = args.vocab if args.vocab.is_absolute() else ROOT / args.vocab
    if not bank_path.is_file():
        raise SystemExit(f"Speaking bank not found: {bank_path}")
    data = json.loads(bank_path.read_text(encoding="utf-8"))
    tiers = data["tiers"]
    existing_ids: set[str] = set()
    for t_list in tiers.values():
        for p in t_list:
            existing_ids.add(p["id"])

    deck_words = load_deck_words(vocab_path)
    rng = random.Random(20261214)

    # Helper to add safely if id not present
    def add_prompt(tier: int, pid: str, topic: str, intro: str, rounds: list[dict]) -> None:
        if pid in existing_ids:
            return
        existing_ids.add(pid)
        idx = len(tiers[str(tier)])
        examiner = EXAMINERS[tier][idx % len(EXAMINERS[tier])]
        band_str = {1: "5.5", 2: "6.0", 3: "6.5", 4: "7.0", 5: "7.5"}[tier]
        tiers[str(tier)].append({
            "id": pid,
            "topic": topic,
            "examiner": examiner,
            "intro": intro,
            "passLine": f"Clear flow! Band {band_str} cleared.",
            "failLine": f"Extend ideas more for Band {band_str}.",
            "rounds": rounds,
        })

    # Tier 1: 30 Part 1 prompts (1 round, 4 targets)
    for pid, topic, l1, l2, l3, twords in PART1_TOPICS:
        add_prompt(
            1,
            f"p1x_{pid}",
            topic,
            f"Part 1: let's talk about {topic.lower()}.",
            [{"lines": make_lines(f"Part 1: {topic}.", l1, l2, l3), "targets": pick_targets(twords, deck_words, 4, rng)}],
        )

    # Tier 2: 30 Part 1+ prompts (1 round, 6 targets)
    for idx, (pid, topic, l1, l2, l3, twords) in enumerate(PART1_TOPICS):
        p3_follow = PART3_TOPICS[idx]
        add_prompt(
            2,
            f"p1plus_{pid}",
            f"{topic} + Why",
            f"Part 1+: explain reasons clearly.",
            [{"lines": make_lines(f"Part 1+: {topic}.", l1, l2, p3_follow[4]), "targets": pick_targets(twords + p3_follow[5], deck_words, 6, rng)}],
        )

    # Tier 3: 30 Part 2 Cue Cards (2 rounds: Cue Card + Follow-up, 6 targets each)
    for idx, (pid, topic, l1, l2, l3, l4, twords) in enumerate(PART2_TOPICS):
        p1 = PART1_TOPICS[idx]
        rounds = [
            {"lines": make_lines(f"Cue Card: {topic[:32]}.", f"{l1} {l2}"[:48], l3, l4), "targets": pick_targets(twords, deck_words, 6, rng)},
            {"lines": make_lines("Follow-up Question:", "What lasting effect did this", "experience have on your", "routine or outlook today?"), "targets": pick_targets(p1[5] + ["memory", "habit"], deck_words, 6, rng)},
        ]
        add_prompt(3, pid, topic, f"Part 2 Cue Card: {topic}.", rounds)

    # Tier 4: 30 Part 3 Analytical Debates (2 rounds, 6 targets each)
    for idx, (topic, l1, l2, l3, l4, twords) in enumerate(PART3_TOPICS):
        nxt = PART3_TOPICS[(idx + 7) % len(PART3_TOPICS)]
        rounds = [
            {"lines": make_lines(f"Part 3 ({topic}): {l1[:24]}", l2, l3, l4), "targets": pick_targets(twords, deck_words, 6, rng)},
            {"lines": make_lines(f"Follow-up ({topic}):", "Compare how younger and older", "generations view this issue", "and who should take action?"), "targets": pick_targets(nxt[5], deck_words, 6, rng)},
        ]
        add_prompt(4, f"p3x_{idx+1}_{re.sub(r'[^a-z]+', '', topic.lower())}", topic, f"Part 3: {topic} discussion.", rounds)

    # Tier 5: 30 Part 3 Boss Tests (3 rounds: Part 1 Warmup + Part 2 Monologue + Part 3 Debate, 6 targets each)
    for idx in range(len(PART3_TOPICS)):
        p1 = PART1_TOPICS[(idx * 3) % len(PART1_TOPICS)]
        p2 = PART2_TOPICS[(idx * 5) % len(PART2_TOPICS)]
        p3 = PART3_TOPICS[idx]
        rounds = [
            {"lines": make_lines(f"Boss R1 ({p1[1][:26]}):", p1[2], p1[3], p1[4]), "targets": pick_targets(p1[5], deck_words, 6, rng)},
            {"lines": make_lines(f"Boss R2 ({p2[1][:26]}):", p2[2], p2[3], p2[4] + " " + p2[5][:12]), "targets": pick_targets(p2[6], deck_words, 6, rng)},
            {"lines": make_lines(f"Boss R3 ({p3[0][:26]}):", p3[1] + " " + p3[2][:16], p3[3], p3[4]), "targets": pick_targets(p3[5], deck_words, 6, rng)},
        ]
        add_prompt(5, f"p3boss_{idx+1}_{re.sub(r'[^a-z]+', '', p3[0].lower())}", f"Boss: {p3[0]}", f"Final Exam Boss: {p3[0]}.", rounds)

    bank_path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    counts = {k: len(v) for k, v in tiers.items()}
    print("Speaking bank counts per tier:", counts, "TOTAL=", sum(counts.values()))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
