#!/usr/bin/env python3
"""Add original IELTS Speaking prompts to the mod bank.

The questions are written in the style of public IELTS Speaking topic lists
(Engnovate/Cambridge-style Part 1/2/3 themes), but the wording and target
vocabulary are original so the mod does not ship a copied test paper.
"""

from __future__ import annotations

import json
from pathlib import Path

BANK = Path(__file__).resolve().parents[1] / "src/main/resources/assets/spelllearn/ielts/prompts_en.json"

EXAMINERS = {
    1: [
        "Examiner Cloud [P1 · 5.5]",
        "Examiner Sparrow [P1 · 5.5]",
        "Examiner Fox [P1 · 5.5]",
        "Examiner Owl [P1 · 5.5]",
        "Examiner Rabbit [P1 · 5.5]",
    ],
    2: [
        "Examiner Bones [P1+ · 6.0]",
        "Examiner Trader [P1+ · 6.0]",
        "Examiner Witch [P1+ · 6.0]",
        "Examiner Villager [P1+ · 6.0]",
        "Examiner Piglin [P1+ · 6.0]",
    ],
    3: [
        "Examiner Kaboom [P2 · 6.5]",
        "Examiner Piglin [P2 · 6.5]",
        "Examiner Warden [P2 · 6.5]",
        "Examiner Golem [P2 · 6.5]",
        "Examiner Phantom [P2 · 6.5]",
    ],
    4: [
        "Examiner Ender [P3 · 7.0]",
        "Examiner Warden [P3 · 7.0]",
        "Examiner Phantom [P3 · 7.0]",
        "Examiner Blaze [P3 · 7.0]",
        "Examiner Wither [P3 · 7.0]",
    ],
    5: [
        "Chief Warden [P3 · 7.5]",
        "Final Examiner [P3 · 7.5]",
        "Examiner Void [P3 · 7.5]",
        "Examiner Dragon [P3 · 7.5]",
        "Examiner Titan [P3 · 7.5]",
    ],
}


def prompt(
    tier: int,
    pid: str,
    topic: str,
    intro: str,
    passed: str,
    failed: str,
    rounds: list[tuple[list[str], list[str]]],
) -> dict:
    return {
        "tier": tier,
        "id": pid,
        "topic": topic,
        "examiner": EXAMINERS[tier][0],  # replaced with a rotating name below
        "intro": intro,
        "passLine": passed,
        "failLine": failed,
        "rounds": [
            {"lines": lines, "targets": [t.strip().lower() for t in targets]}
            for lines, targets in rounds
        ],
    }


NEW: list[dict] = []

# ---------------------------------------------------------------- Part 1 (5.5)
NEW += [
    prompt(
        1,
        "p1_weather",
        "Weather & Seasons",
        "Part 1: let's talk about weather.",
        "Clear answer! Band 5.5 cleared.",
        "More detail needed for Band 5.5.",
        [
            (
                [
                    "Part 1: Weather.",
                    "What is the weather like",
                    "in your hometown, and",
                    "which season do you prefer?",
                ],
                ["weather", "season", "forecast", "mood"],
            )
        ],
    ),
    prompt(
        1,
        "p1_transport",
        "Transport & Commute",
        "Part 1: let's talk about getting around.",
        "Clear answer! Band 5.5 cleared.",
        "More detail needed for Band 5.5.",
        [
            (
                [
                    "Part 1: Transport.",
                    "How do you usually travel",
                    "around your city, and",
                    "what is your commute like?",
                ],
                ["commute", "traffic", "prefer", "convenient"],
            )
        ],
    ),
    prompt(
        1,
        "p1_movies",
        "Films & TV",
        "Part 1: let's talk about films and series.",
        "Clear answer! Band 5.5 cleared.",
        "More detail needed for Band 5.5.",
        [
            (
                [
                    "Part 1: Films.",
                    "How often do you watch",
                    "films or series, and",
                    "do you prefer cinema or streaming?",
                ],
                ["cinema", "streaming", "genre", "prefer"],
            )
        ],
    ),
    prompt(
        1,
        "p1_reading",
        "Books & Reading",
        "Part 1: let's talk about reading.",
        "Clear answer! Band 5.5 cleared.",
        "More detail needed for Band 5.5.",
        [
            (
                [
                    "Part 1: Reading.",
                    "Do you read in your",
                    "free time, and do you",
                    "prefer paper books or e-books?",
                ],
                ["novel", "digital", "habit", "useful"],
            )
        ],
    ),
    prompt(
        1,
        "p1_sport",
        "Sport & Exercise",
        "Part 1: let's talk about sport.",
        "Clear answer! Band 5.5 cleared.",
        "More detail needed for Band 5.5.",
        [
            (
                [
                    "Part 1: Sport.",
                    "Do you play any sports,",
                    "how often do you exercise,",
                    "and what would you like to try?",
                ],
                ["exercise", "fitness", "popular", "try"],
            )
        ],
    ),
]

# --------------------------------------------------------------- Part 1+ (6.0)
NEW += [
    prompt(
        2,
        "p1_travel",
        "Travel & Holidays",
        "Part 1+: a deeper look at travel.",
        "Good detail! Band 6.0 passed.",
        "Push your answer further for Band 6.0.",
        [
            (
                [
                    "Part 1+: Travel.",
                    "What kind of holidays",
                    "do you enjoy, and do you",
                    "plan trips or go spontaneously?",
                ],
                ["destination", "itinerary", "spontaneous", "culture", "however", "overall"],
            )
        ],
    ),
    prompt(
        2,
        "p1_environment",
        "Environment & Recycling",
        "Part 1+: let's discuss the environment.",
        "Good detail! Band 6.0 passed.",
        "Push your answer further for Band 6.0.",
        [
            (
                [
                    "Part 1+: Environment.",
                    "What do you do to reduce",
                    "waste, and is recycling",
                    "common where you live?",
                ],
                ["recycle", "waste", "climate", "concern", "sustainable", "moreover"],
            )
        ],
    ),
    prompt(
        2,
        "p1_advertising",
        "Advertising & Shopping",
        "Part 1+: let's talk about advertising.",
        "Good detail! Band 6.0 passed.",
        "Push your answer further for Band 6.0.",
        [
            (
                [
                    "Part 1+: Advertising.",
                    "Do adverts influence what",
                    "you buy, and do you trust",
                    "online reviews?",
                ],
                ["advert", "influence", "review", "trust", "limit", "however"],
            )
        ],
    ),
    prompt(
        2,
        "p1_online_learning",
        "Online Learning",
        "Part 1+: let's discuss online learning.",
        "Good detail! Band 6.0 passed.",
        "Push your answer further for Band 6.0.",
        [
            (
                [
                    "Part 1+: Online Learning.",
                    "Have you taken an online",
                    "course, and what makes",
                    "online lessons difficult?",
                ],
                ["online", "course", "advantage", "difficult", "recommend", "overall"],
            )
        ],
    ),
    prompt(
        2,
        "p1_festivals",
        "Festivals & Culture",
        "Part 1+: let's talk about festivals.",
        "Good detail! Band 6.0 passed.",
        "Push your answer further for Band 6.0.",
        [
            (
                [
                    "Part 1+: Festivals.",
                    "What festival matters most",
                    "in your country, and do",
                    "young people still care?",
                ],
                ["festival", "tradition", "celebrate", "commercial", "culture", "moreover"],
            )
        ],
    ),
]

# ---------------------------------------------------------------- Part 2 (6.5)
NEW += [
    prompt(
        3,
        "p2_journey",
        "A Memorable Journey",
        "Part 2 Cue Card: tell me about a journey.",
        "Strong story! Band 6.5 cleared.",
        "Develop the cue card for Band 6.5.",
        [
            (
                [
                    "Cue Card: A Journey.",
                    "- Where you went",
                    "- Who was with you",
                    "- What happened and why it mattered",
                ],
                ["journey", "destination", "companion", "memorable", "unexpected", "overall"],
            ),
            (
                [
                    "Part 2 Follow-up:",
                    "- Do people travel more now?",
                    "- What makes a trip stressful?",
                    "- Alone or with others?",
                ],
                ["stressful", "alone", "flexible", "however", "experience", "recommend"],
            ),
        ],
    ),
    prompt(
        3,
        "p2_decision",
        "An Important Decision",
        "Part 2 Cue Card: describe a big decision.",
        "Strong story! Band 6.5 cleared.",
        "Develop the cue card for Band 6.5.",
        [
            (
                [
                    "Cue Card: A Decision.",
                    "- What you decided",
                    "- Why it was difficult",
                    "- What happened afterwards",
                ],
                ["decision", "consequence", "advice", "hesitate", "regret", "eventually"],
            ),
            (
                [
                    "Part 2 Follow-up:",
                    "- Do young people decide too fast?",
                    "- Should parents guide choices?",
                    "- How can people decide better?",
                ],
                ["independent", "guidance", "choice", "however", "mature", "outcome"],
            ),
        ],
    ),
    prompt(
        3,
        "p2_memory",
        "A Childhood Memory",
        "Part 2 Cue Card: share a childhood memory.",
        "Strong story! Band 6.5 cleared.",
        "Develop the cue card for Band 6.5.",
        [
            (
                [
                    "Cue Card: A Memory.",
                    "- When it happened",
                    "- Where you were",
                    "- Who was there and why you remember",
                ],
                ["childhood", "vivid", "remember", "joyful", "incident", "overall"],
            ),
            (
                [
                    "Part 2 Follow-up:",
                    "- Why do memories stay vivid?",
                    "- Do photos help us remember?",
                    "- Is childhood the happiest time?",
                ],
                ["memory", "photograph", "nostalgia", "however", "accurate", "past"],
            ),
        ],
    ),
    prompt(
        3,
        "p2_app",
        "A Useful App",
        "Part 2 Cue Card: describe an app you use.",
        "Strong story! Band 6.5 cleared.",
        "Develop the cue card for Band 6.5.",
        [
            (
                [
                    "Cue Card: An App.",
                    "- What it does",
                    "- When you started using it",
                    "- How it helps and what to improve",
                ],
                ["app", "feature", "convenient", "rely", "improve", "daily"],
            ),
            (
                [
                    "Part 2 Follow-up:",
                    "- Are we too dependent on apps?",
                    "- Should apps collect personal data?",
                    "- What app would you invent?",
                ],
                ["dependent", "data", "privacy", "however", "invent", "useful"],
            ),
        ],
    ),
    prompt(
        3,
        "p2_outdoor",
        "An Outdoor Activity",
        "Part 2 Cue Card: describe an outdoor activity.",
        "Strong story! Band 6.5 cleared.",
        "Develop the cue card for Band 6.5.",
        [
            (
                [
                    "Cue Card: Outdoors.",
                    "- What the activity is",
                    "- Where you do it",
                    "- Who you do it with and why",
                ],
                ["outdoor", "activity", "fresh", "scenery", "relax", "overall"],
            ),
            (
                [
                    "Part 2 Follow-up:",
                    "- Why do children stay indoors?",
                    "- Are outdoor sports safer?",
                    "- How can cities encourage activity?",
                ],
                ["screen", "safety", "encourage", "however", "public", "health"],
            ),
        ],
    ),
]

# ---------------------------------------------------------------- Part 3 (7.0)
NEW += [
    prompt(
        4,
        "p3_climate_growth",
        "Climate vs Growth",
        "Part 3 Discussion: climate and growth.",
        "Balanced analysis! Band 7.0 granted.",
        "More precision needed for Band 7.0.",
        [
            (
                [
                    "Part 3: Climate & Growth.",
                    "Can developing countries",
                    "grow without raising",
                    "emissions, and who should pay?",
                ],
                ["emission", "develop", "damage", "realistic", "individual", "however"],
            ),
            (
                [
                    "Part 3 Follow-up:",
                    "Should rich nations fund",
                    "climate adaptation, and is",
                    "individual action enough?",
                ],
                ["fund", "adaptation", "rich", "individual", "action", "moreover"],
            ),
        ],
    ),
    prompt(
        4,
        "p3_privacy_safety",
        "Privacy vs Safety",
        "Part 3 Discussion: privacy and safety.",
        "Balanced analysis! Band 7.0 granted.",
        "More precision needed for Band 7.0.",
        [
            (
                [
                    "Part 3: Privacy & Safety.",
                    "How much surveillance",
                    "is acceptable in public,",
                    "and do people trade privacy?",
                ],
                ["surveillance", "privacy", "convenience", "data", "acceptable", "moreover"],
            ),
            (
                [
                    "Part 3 Follow-up:",
                    "Should companies sell",
                    "personal data, and can",
                    "safety exist without surveillance?",
                ],
                ["company", "personal", "sell", "safety", "exist", "overall"],
            ),
        ],
    ),
    prompt(
        4,
        "p3_education_access",
        "Education Access",
        "Part 3 Discussion: access to education.",
        "Balanced analysis! Band 7.0 granted.",
        "More precision needed for Band 7.0.",
        [
            (
                [
                    "Part 3: Education Access.",
                    "Should university be free,",
                    "and what barriers do",
                    "poorer students still face?",
                ],
                ["tuition", "barrier", "access", "online", "privilege", "however"],
            ),
            (
                [
                    "Part 3 Follow-up:",
                    "Are online courses closing",
                    "the gap, and is education",
                    "a right or a privilege?",
                ],
                ["online", "gap", "right", "privilege", "equal", "moreover"],
            ),
        ],
    ),
    prompt(
        4,
        "p3_remote_work",
        "Remote Work",
        "Part 3 Discussion: remote work.",
        "Balanced analysis! Band 7.0 granted.",
        "More precision needed for Band 7.0.",
        [
            (
                [
                    "Part 3: Remote Work.",
                    "Is remote work good for",
                    "productivity, and should",
                    "companies force a return?",
                ],
                ["remote", "productivity", "office", "flexibility", "benefit", "overall"],
            ),
            (
                [
                    "Part 3 Follow-up:",
                    "How does remote work",
                    "affect cities, and who",
                    "benefits most?",
                ],
                ["city", "benefit", "worker", "flexibility", "office", "overall"],
            ),
        ],
    ),
    prompt(
        4,
        "p3_consumerism",
        "Consumerism",
        "Part 3 Discussion: consumerism.",
        "Balanced analysis! Band 7.0 granted.",
        "More precision needed for Band 7.0.",
        [
            (
                [
                    "Part 3: Consumerism.",
                    "Why do people buy more",
                    "than they need, and can",
                    "minimalism solve overconsumption?",
                ],
                ["consumer", "advertising", "need", "minimalism", "fashion", "however"],
            ),
            (
                [
                    "Part 3 Follow-up:",
                    "Does advertising create",
                    "false needs, and should",
                    "fast fashion be limited?",
                ],
                ["false", "need", "fashion", "limit", "government", "however"],
            ),
        ],
    ),
]

# ---------------------------------------------------------------- Boss (7.5)
NEW += [
    prompt(
        5,
        "p3_ai_ethics",
        "AI Ethics",
        "Boss Exam Part 3: AI ethics.",
        "Exceptional argument! Band 7.5.",
        "Warden denies Band 7.5. Precision needed.",
        [
            (
                [
                    "Boss P3 (1/3): AI Ethics.",
                    "Who is responsible when",
                    "an AI system causes harm,",
                    "and can firms self-regulate?",
                ],
                ["responsible", "harm", "regulate", "system", "trust", "however"],
            ),
            (
                [
                    "Boss P3 (2/3): Decisions.",
                    "Should AI make medical",
                    "decisions, and how do we",
                    "protect jobs without stalling?",
                ],
                ["medical", "decision", "protect", "progress", "oversight", "moreover"],
            ),
            (
                [
                    "Boss P3 (3/3): Control.",
                    "Is human oversight possible",
                    "at scale, and what principle",
                    "should guide AI development?",
                ],
                ["oversight", "scale", "principle", "guide", "development", "overall"],
            ),
        ],
    ),
    prompt(
        5,
        "p3_gene_editing",
        "Gene Editing",
        "Boss Exam Part 3: gene editing.",
        "Exceptional argument! Band 7.5.",
        "Warden denies Band 7.5. Precision needed.",
        [
            (
                [
                    "Boss P3 (1/3): Genes.",
                    "Should parents edit their",
                    "children's genes, and where",
                    "is therapy vs enhancement?",
                ],
                ["gene", "parent", "therapy", "enhancement", "boundary", "however"],
            ),
            (
                [
                    "Boss P3 (2/3): Access.",
                    "Who will afford gene",
                    "therapy, and can regulation",
                    "keep pace with science?",
                ],
                ["afford", "therapy", "regulation", "science", "access", "moreover"],
            ),
            (
                [
                    "Boss P3 (3/3): Society.",
                    "What are the long-term",
                    "risks, and should there",
                    "be a global ban?",
                ],
                ["future", "risk", "global", "ban", "society", "overall"],
            ),
        ],
    ),
    prompt(
        5,
        "p3_surveillance",
        "Surveillance & Freedom",
        "Boss Exam Part 3: surveillance and freedom.",
        "Exceptional argument! Band 7.5.",
        "Warden denies Band 7.5. Precision needed.",
        [
            (
                [
                    "Boss P3 (1/3): Surveillance.",
                    "Is mass surveillance ever",
                    "justified, and how much",
                    "freedom should people trade?",
                ],
                ["surveillance", "justified", "freedom", "trade", "security", "however"],
            ),
            (
                [
                    "Boss P3 (2/3): Encryption.",
                    "Should encryption be",
                    "weakened for investigations,",
                    "and can agencies be trusted?",
                ],
                ["encryption", "investigation", "agency", "trust", "weaken", "moreover"],
            ),
            (
                [
                    "Boss P3 (3/3): Safeguards.",
                    "What safeguards prevent",
                    "abuse, and is privacy",
                    "a luxury or a right?",
                ],
                ["safeguard", "abuse", "privacy", "luxury", "right", "overall"],
            ),
        ],
    ),
    prompt(
        5,
        "p3_nuclear",
        "Nuclear Energy",
        "Boss Exam Part 3: nuclear energy.",
        "Exceptional argument! Band 7.5.",
        "Warden denies Band 7.5. Precision needed.",
        [
            (
                [
                    "Boss P3 (1/3): Nuclear.",
                    "Can nuclear power solve",
                    "the climate crisis, and",
                    "how should waste be handled?",
                ],
                ["nuclear", "climate", "crisis", "waste", "handle", "however"],
            ),
            (
                [
                    "Boss P3 (2/3): Fear.",
                    "Is public fear of nuclear",
                    "rational, and should",
                    "private firms build reactors?",
                ],
                ["public", "fear", "rational", "private", "reactor", "moreover"],
            ),
            (
                [
                    "Boss P3 (3/3): Future.",
                    "What role should nuclear",
                    "play by 2050, and how",
                    "can safety be guaranteed?",
                ],
                ["role", "future", "safety", "guarantee", "energy", "overall"],
            ),
        ],
    ),
    prompt(
        5,
        "p3_space_colony",
        "Space Colonisation",
        "Boss Exam Part 3: space colonisation.",
        "Exceptional argument! Band 7.5.",
        "Warden denies Band 7.5. Precision needed.",
        [
            (
                [
                    "Boss P3 (1/3): Space.",
                    "Should humanity invest",
                    "in colonising Mars, and",
                    "what ethical issues arise?",
                ],
                ["invest", "colonise", "ethical", "issue", "humanity", "however"],
            ),
            (
                [
                    "Boss P3 (2/3): Governance.",
                    "Who should govern space",
                    "colonies, and can space",
                    "tourism be sustainable?",
                ],
                ["govern", "colony", "tourism", "sustainable", "rule", "moreover"],
            ),
            (
                [
                    "Boss P3 (3/3): Resources.",
                    "How should space resources",
                    "be shared, and is exploration",
                    "a distraction from Earth?",
                ],
                ["resource", "share", "exploration", "distraction", "earth", "overall"],
            ),
        ],
    ),
]


def validate(bank: dict) -> None:
    ids: set[str] = set()
    for tier_name, prompts in bank["tiers"].items():
        tier = int(tier_name)
        for p in prompts:
            pid = p["id"]
            assert pid not in ids, f"duplicate prompt id: {pid}"
            ids.add(pid)
            assert p["topic"].strip(), pid
            assert p["examiner"].strip(), pid
            assert p["intro"].strip(), pid
            assert p["passLine"].strip(), pid
            assert p["failLine"].strip(), pid
            rounds = p["rounds"]
            assert 1 <= len(rounds) <= 3, f"{pid}: rounds={len(rounds)}"
            for r in rounds:
                assert 3 <= len(r["lines"]) <= 4, f"{pid}: lines={len(r['lines'])}"
                assert 4 <= len(r["targets"]) <= 6, f"{pid}: targets={len(r['targets'])}"
                assert all(x.strip() for x in r["lines"]), f"{pid}: blank line"
                assert all(x.strip() for x in r["targets"]), f"{pid}: blank target"


def main() -> None:
    bank = json.loads(BANK.read_text(encoding="utf-8"))
    existing = {p["id"] for prompts in bank["tiers"].values() for p in prompts}
    next_examiner = {tier: 0 for tier in range(1, 6)}
    added = 0

    for item in NEW:
        tier = int(item["tier"])
        if item["id"] in existing:
            continue
        item["examiner"] = EXAMINERS[tier][next_examiner[tier] % len(EXAMINERS[tier])]
        next_examiner[tier] += 1
        clean = dict(item)
        clean.pop("tier", None)
        bank["tiers"][str(tier)].append(clean)
        existing.add(item["id"])
        added += 1

    validate(bank)
    BANK.write_text(json.dumps(bank, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    for tier_name in sorted(bank["tiers"], key=int):
        print(f"tier {tier_name}: {len(bank['tiers'][tier_name])} prompts")
    print(f"added: {added}")


if __name__ == "__main__":
    main()
