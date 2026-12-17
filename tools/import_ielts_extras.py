#!/usr/bin/env python3
"""Imports the 2026 IELTS extras from content/ into the mod banks.

Speaking: content/ielts-speaking-topics-2026.json -> prompts_en.json
Writing:  content/ielts-writing-topics-2026.json -> writing_fallback.json

The generated prompt IDs are deterministic (`liz_*`, `t1-q3-*`, `t2-q3-*`,
`t1-q2-*`, `t2-q2-*`, `t2-liz-*`, `t2-w9-*`) so re-running the tool replaces only
those imported entries and keeps the original hand-curated bank intact.
Task 1 chart images are bundled under assets/spelllearn/ielts/charts/*.png.
"""

from __future__ import annotations

import argparse
import json
import re
import shutil
import subprocess
import tempfile
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
IELTS_DIR = ROOT / "src/main/resources/assets/spelllearn/ielts"
SPEAKING_BANK = IELTS_DIR / "prompts_en.json"
WRITING_BANK = IELTS_DIR / "writing_fallback.json"
CHART_DIR = IELTS_DIR / "charts"
SPEAKING_SOURCE = ROOT / "content/ielts-speaking-topics-2026.json"
WRITING_SOURCE = ROOT / "content/ielts-writing-topics-2026.json"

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

TOPIC_WORDS = {
    "Animals": ["animal", "pet", "wildlife", "species", "zoo", "protect", "habitat", "country", "child", "endangered"],
    "Art": ["art", "artist", "painting", "museum", "gallery", "creative", "talent", "picture", "photo", "culture"],
    "Apps": ["app", "phone", "useful", "distract", "download", "online", "develop", "health", "children", "screen"],
    "Books": ["book", "read", "author", "story", "novel", "library", "film", "children", "fiction", "interest"],
    "Broken Promises": ["promise", "keep", "important", "break", "reliable", "trust", "people", "priority", "time", "friend"],
    "Buildings": ["building", "old", "house", "modern", "history", "famous", "city", "visit", "design", "government"],
    "Challenges": ["challenge", "difficult", "try", "school", "comfort", "adventure", "skill", "avoid", "learn", "achieve"],
    "Clothes": ["clothes", "fashion", "wear", "shopping", "style", "traditional", "shoes", "bag", "uniform", "jewellery"],
    "Confidence": ["confident", "child", "build", "nervous", "people", "important", "develop", "social", "decision", "life"],
    "Crime": ["crime", "law", "punish", "prison", "police", "strict", "school", "mistake", "young", "safe"],
    "Education": ["education", "school", "teacher", "subject", "learn", "student", "university", "lesson", "child", "study"],
    "Friends & Family": ["family", "friend", "parent", "child", "relative", "close", "spend", "holiday", "photo", "important"],
    "Food": ["food", "meal", "cook", "restaurant", "dish", "healthy", "diet", "snack", "traditional", "family"],
    "Happiness": ["happy", "happiness", "smile", "laugh", "money", "success", "child", "life", "important", "activity"],
    "Health": ["health", "healthy", "exercise", "sleep", "routine", "doctor", "mental", "diet", "sport", "lifestyle"],
    "Holidays": ["holiday", "travel", "holiday", "trip", "tourist", "hotel", "family", "enjoy", "plan", "beach"],
    "Intelligence": ["intelligence", "intelligent", "person", "learn", "brain", "school", "skill", "important", "think", "achieve"],
    "Media": ["media", "news", "film", "television", "social", "internet", "watch", "cinema", "program", "information"],
    "Names": ["name", "meaning", "parents", "change", "important", "choose", "traditional", "family", "person", "country"],
    "Nature": ["nature", "environment", "tree", "park", "flower", "garden", "outdoor", "protect", "city", "recycle"],
    "Numbers": ["number", "maths", "remember", "date", "calendar", "date", "memory", "lucky", "calculator", "important"],
    "Politeness": ["polite", "politeness", "rude", "manners", "children", "respect", "older", "patient", "people", "important"],
    "Remembering": ["memory", "remember", "forget", "diary", "calendar", "app", "memorise", "children", "past", "important"],
    "Success": ["successful", "success", "achieve", "skill", "work", "important", "leader", "company", "proud", "life"],
    "Sugar": ["sugar", "sweet", "snack", "children", "healthy", "food", "chocolate", "eat", "diet", "problem"],
    "Weather": ["weather", "season", "rain", "sunny", "hot", "cold", "climate", "activity", "country", "change"],
    "Work": ["work", "job", "important", "hardworking", "team", "office", "skill", "employ", "career", "success"],
}

STOPWORDS = {
    "about", "after", "again", "all", "also", "and", "any", "are", "because", "been", "before",
    "being", "both", "but", "can", "could", "did", "does", "doing", "for", "from", "have", "having",
    "how", "into", "its", "more", "most", "much", "not", "now", "often", "one", "only", "other",
    "our", "out", "over", "own", "same", "she", "should", "some", "such", "than", "that", "the",
    "their", "them", "then", "there", "these", "they", "this", "those", "through", "too", "under",
    "very", "was", "were", "what", "when", "where", "which", "while", "who", "why", "will", "with",
    "would", "you", "your", "yours", "yourself", "ever", "every", "many", "think", "people",
    "like", "just", "really", "something", "anything", "everything", "country",
}


def slugify(text: str) -> str:
    s = re.sub(r"[^a-z0-9]+", "_", text.lower()).strip("_")
    return s or "topic"


def wrap_width(text: str, width: int = 48) -> list[str]:
    words = text.split()
    lines: list[str] = []
    cur = ""
    for word in words:
        if len(word) > width:
            word = word[:width]
        if not cur:
            cur = word
        elif len(cur) + 1 + len(word) <= width:
            cur += " " + word
        else:
            lines.append(cur)
            cur = word
    if cur:
        lines.append(cur)
    return lines


def wrap_balanced(text: str, wanted: int, width: int = 48) -> list[str]:
    """Wrap into exactly `wanted` readable lines (when enough words exist), each <= width."""
    words = text.split()
    if wanted <= 1:
        return [" ".join(words)[:width]]
    if len(words) < wanted:
        return []
    lines: list[str] = []
    for w in range(max(len(x) for x in words), width + 1):
        lines = wrap_width(text, w)
        if len(lines) <= wanted:
            break
    if len(lines) > wanted:
        return []
    while len(lines) < wanted:
        candidates = [i for i, ln in enumerate(lines) if len(ln.split()) > 1]
        if not candidates:
            break
        best = max(candidates, key=lambda i: len(lines[i]))
        part = lines[best].split()
        mid = max(1, len(part) // 2)
        lines[best:best + 1] = [" ".join(part[:mid]), " ".join(part[mid:])]
    if len(lines) != wanted:
        return []
    return [ln[:width] for ln in lines if ln]


def make_round(question: str, header: str, targets: list[str]) -> dict:
    q = re.sub(r"\s+", " ", question).strip()
    header_line = re.sub(r"\s+", " ", header).strip() if header else ""
    if header_line and len(header_line) <= 48:
        q3 = wrap_balanced(q, 3)
        if q3 and len(q3) == 3:
            lines = [header_line] + q3
        else:
            lines = wrap_width(q)
    else:
        lines = wrap_width(q)
    if len(lines) > 4:
        lines = wrap_width(q)
    while len(lines) < 4:
        best = -1
        best_score = -1
        for i, line in enumerate(lines):
            words = line.split()
            if len(words) <= 1:
                continue
            score = len(line)
            if score > best_score:
                best_score = score
                best = i
        if best < 0:
            lines.append("Answer fully.")
            continue
        words = lines[best].split()
        mid = max(1, len(words) // 2)
        lines[best:best + 1] = [" ".join(words[:mid]), " ".join(words[mid:])]
    while len(lines) > 4:
        # Compact overlong cue cards without dropping the main task.
        lines = wrap_width(q, width=max(48, len(q) // 4 + 1))
    lines = [line[:48] for line in lines[:4]]
    assert len(lines) == 4 and all(lines), lines
    assert all(len(x) <= 48 for x in lines), lines
    return {"lines": lines, "targets": targets}


def pick_targets(question: str, topic: str, count: int, offset: int) -> list[str]:
    base = [re.sub(r"[^a-z]", "", w.lower()) for w in TOPIC_WORDS.get(topic, [])]
    base = [w for w in base if len(w) >= 3]
    base = list(dict.fromkeys(base))
    if base:
        shift = offset % len(base)
        base = base[shift:] + base[:shift]
    found: list[str] = []
    for w in re.findall(r"[A-Za-z]+", question.lower()):
        w = re.sub(r"[^a-z]", "", w)
        if len(w) >= 4 and w not in STOPWORDS and w not in found:
            found.append(w)
    out: list[str] = []
    for w in base + found + ["answer", "detail", "example", "reason", "opinion", "describe"]:
        if w and w not in out:
            out.append(w)
        if len(out) >= count:
            break
    if len(out) < count:
        out.extend(["answer", "detail", "example", "reason", "opinion", "describe"][: count - len(out)])
    assert len(out) == count
    assert all(re.fullmatch(r"[a-z]+", w) for w in out), out
    return out[:count]


def import_speaking() -> None:
    data = json.loads(SPEAKING_BANK.read_text(encoding="utf-8"))
    tiers: dict[str, list[dict]] = {t: list(v) for t, v in data["tiers"].items()}
    for t in tiers:
        tiers[t] = [p for p in tiers[t] if not str(p.get("id", "")).startswith("liz_")]

    src = json.loads(SPEAKING_SOURCE.read_text(encoding="utf-8"))
    topics = src["topics"]
    added = {str(i): 0 for i in range(1, 6)}
    p1_index = 0
    for topic, parts in topics.items():
        slug = slugify(topic)
        p1s = parts.get("part1", [])
        p2s = parts.get("part2", [])
        p3s = parts.get("part3", [])
        for qi, question in enumerate(p1s):
            tier = 1 if (p1_index % 2 == 0) else 2
            p1_index += 1
            count = 4 if tier == 1 else 6
            header = f"P{tier} {topic}:" if tier == 1 else f"P1+ {topic}:"
            pid = f"liz_p1_{slug}_{qi + 1}"
            prompt = {
                "id": pid,
                "topic": topic,
                "examiner": EXAMINERS[tier][added[str(tier)] % len(EXAMINERS[tier])],
                "intro": f"Part {tier}: let's talk about {topic}.",
                "passLine": f"Clear answer! Band {'5.5' if tier == 1 else '6.0'} cleared.",
                "failLine": f"Add more detail for Band {'5.5' if tier == 1 else '6.0'}.",
                "rounds": [
                    make_round(
                        question,
                        header,
                        pick_targets(question, topic, count, qi),
                    )
                ],
            }
            tiers[str(tier)].append(prompt)
            added[str(tier)] += 1

        followup = p3s[0] if p3s else "Why is this topic important for people today?"
        for qi, cue in enumerate(p2s):
            header = f"Cue Card: {topic}."
            round1 = make_round(cue, header, pick_targets(cue, topic, 6, qi))
            round2 = make_round(followup, f"Follow-up: {topic}.", pick_targets(followup, topic, 6, qi + 3))
            pid = f"liz_p2_{slug}_{qi + 1}"
            prompt = {
                "id": pid,
                "topic": topic,
                "examiner": EXAMINERS[3][added["3"] % len(EXAMINERS[3])],
                "intro": f"Part 2 cue card: {topic}.",
                "passLine": "Good detail! Band 6.5 passed.",
                "failLine": "Develop your answer further for Band 6.5.",
                "rounds": [round1, round2],
            }
            tiers["3"].append(prompt)
            added["3"] += 1

    all_p3: list[tuple[str, str]] = []
    for topic, parts in topics.items():
        for question in parts.get("part3", []):
            all_p3.append((topic, question))

    def add_t4(part4: list[tuple[str, str]]) -> None:
        round_list = []
        for qi, (topic, question) in enumerate(part4):
            header = f"P3 {topic}:"
            round_list.append(
                make_round(question, header, pick_targets(question, topic, 6, added["4"] + qi))
            )
        topic = part4[0][0]
        pid = f"liz_p3_{slugify(topic)}_{added['4'] + 1}_t4"
        prompt = {
            "id": pid,
            "topic": topic,
            "examiner": EXAMINERS[4][added["4"] % len(EXAMINERS[4])],
            "intro": f"Part 3: {topic} discussion.",
            "passLine": "Strong reasoning! Band 7.0 passed.",
            "failLine": "Give fuller reasoning for Band 7.0.",
            "rounds": round_list,
        }
        tiers["4"].append(prompt)
        added["4"] += 1

    def add_t5(part5: list[tuple[str, str]]) -> None:
        round_list = []
        for qi, (topic, question) in enumerate(part5):
            header = f"Boss P3 {qi + 1}/{len(part5)}: {topic}."
            round_list.append(
                make_round(question, header, pick_targets(question, topic, 6, added["5"] + qi))
            )
        topic = part5[0][0]
        pid = f"liz_p3_{slugify(topic)}_{added['5'] + 1}_t5"
        prompt = {
            "id": pid,
            "topic": topic,
            "examiner": EXAMINERS[5][added["5"] % len(EXAMINERS[5])],
            "intro": f"Boss Part 3: {topic} debate.",
            "passLine": "Excellent debate! Band 7.5 passed.",
            "failLine": "Extend the argument further for Band 7.5.",
            "rounds": round_list,
        }
        tiers["5"].append(prompt)
        added["5"] += 1

    pos = 0
    while pos < len(all_p3):
        remain = len(all_p3) - pos
        if remain >= 5:
            add_t4(all_p3[pos:pos + 2])
            add_t5(all_p3[pos + 2:pos + 5])
            pos += 5
        elif remain == 4:
            add_t4(all_p3[pos:pos + 2])
            add_t4(all_p3[pos + 2:pos + 4])
            pos += 4
        elif remain == 3:
            add_t5(all_p3[pos:pos + 3])
            pos += 3
        elif remain == 2:
            add_t4(all_p3[pos:pos + 2])
            pos += 2
        else:
            # Single trailing question: pair it with the previous question in a 2-round tier-4 prompt.
            prev = all_p3[pos - 1]
            add_t4([prev, all_p3[pos]])
            pos += 1

    # Validate generated prompts strictly before writing.
    ids = set()
    expected_rounds = {1: 1, 2: 1, 3: 2, 4: 2, 5: 3}
    for tier_str, prompts in tiers.items():
        tier = int(tier_str)
        for p in prompts:
            assert p["id"] not in ids, f"duplicate prompt id {p['id']}"
            ids.add(p["id"])
            assert len(p["rounds"]) == expected_rounds[tier], (p["id"], len(p["rounds"]))
            for r in p["rounds"]:
                assert len(r["lines"]) == 4 and all(r["lines"]), (p["id"], r)
                assert all(len(line) <= 48 for line in r["lines"]), (p["id"], r)
                assert len(r["targets"]) == (4 if tier == 1 else 6), (p["id"], r["targets"])
                assert all(re.fullmatch(r"[a-z]+", w) for w in r["targets"]), (p["id"], r["targets"])
    data["tiers"] = tiers
    SPEAKING_BANK.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("Speaking tiers:", {k: len(v) for k, v in tiers.items()}, "added:", added)


def fetch_png(url: str, target: Path) -> None:
    target.parent.mkdir(parents=True, exist_ok=True)
    converter = shutil.which("magick") or shutil.which("convert")
    if not converter:
        raise RuntimeError("ImageMagick (magick/convert) is required for --refresh-images")
    safe = urllib.parse.quote(url, safe=":/?&=%+-._~")
    req = urllib.request.Request(safe, headers={"User-Agent": "Mozilla/5.0"})
    with urllib.request.urlopen(req, timeout=60) as resp:
        raw = resp.read()
    ext = ".png" if raw[:8] == b"\x89PNG\r\n\x1a\n" else ".jpg"
    with tempfile.NamedTemporaryFile(suffix=ext, delete=False) as tmp:
        tmp.write(raw)
        tmp_name = tmp.name
    try:
        cmd = [converter, tmp_name, "-background", "white", "-alpha", "remove", "-alpha", "off", "-strip", f"PNG24:{target}"]
        subprocess.run(cmd, check=True, capture_output=True)
    finally:
        Path(tmp_name).unlink(missing_ok=True)


def import_writing(refresh_images: bool) -> None:
    existing = json.loads(WRITING_BANK.read_text(encoding="utf-8"))
    generated_prefixes = ("t1-q3-", "t2-q3-", "t1-q2-", "t2-q2-", "t2-liz-", "t2-w9-")
    base = [x for x in existing if not str(x.get("id", "")).startswith(generated_prefixes)]
    # Normalise existing task1 entries to bundled chart images.
    for x in base:
        if x.get("task") == "task1":
            x["imageResource"] = f"ielts/charts/{x['id']}.png"
    base_keys = {(x.get("task"), re.sub(r"\W+", " ", str(x.get("prompt", "")).lower()).strip()) for x in base}
    existing_by_id = {x.get("id"): x for x in base}

    src = json.loads(WRITING_SOURCE.read_text(encoding="utf-8"))
    counters = {"q3": {"task1": 0, "task2": 0}, "q2": {"task1": 0, "task2": 0}, "liz": 0, "w9": 0}
    new_entries: list[dict] = []
    seen = set(base_keys)
    default_tip = next(
        (x.get("tip", "") for x in base if x.get("task") == "task1" and x.get("tip")),
        "Make explicit comparisons from the chart image. No 'firstly/secondly/moreover'!",
    )
    tips = {
        "Discussion": "4 paragraphs: Intro (both views + YOUR opinion) -> BP1 (View A + example) -> BP2 (View B / your side + example) -> Conclusion.",
        "Opinion (Agree/Disagree)": "Pick ONE clear side (safer for Band 7.0+). State position in Intro, give 2 distinct arguments with 'for instance' in BP1 & BP2.",
        "Opinion (Pos/Neg)": "Take a clear position on whether the trend is positive or negative; support with 2 developed reasons and examples.",
        "Advantages / Disadvantages": "If 'outweigh', make your stronger side clearly more developed (2 points vs 1, or deeper impact) so the conclusion is logical.",
        "Problem & Solution": "4 paragraphs: Intro -> causes (with example) -> solutions (who does what) -> Conclusion.",
        "Double Question": "Answer BOTH questions clearly in the Intro, then devote one body paragraph to each question with examples.",
    }

    for item in src["entries"]:
        task = item["task"]
        prompt = item["prompt"].strip()
        key = (task, re.sub(r"\W+", " ", prompt.lower()).strip())
        if key in seen:
            continue
        seen.add(key)
        source = item.get("source", "")
        if "q3-2026" in source:
            c = counters["q3"]; tag = "q3"
        elif "q2-2026" in source:
            c = counters["q2"]; tag = "q2"
        elif "ieltsliz" in source:
            c = None; tag = "liz"
        else:
            c = None; tag = "w9"
        if task == "task1":
            assert c is not None, item
            c["task1"] += 1
            pid = f"t1-{tag}-{c['task1']:02d}"
        elif tag in ("q3", "q2"):
            c["task2"] += 1
            pid = f"t2-{tag}-{c['task2']:02d}"
        elif tag == "liz":
            counters["liz"] += 1
            pid = f"t2-liz-{counters['liz']:03d}"
        else:
            counters["w9"] += 1
            pid = f"t2-w9-{counters['w9']:02d}"

        if task == "task1":
            record = {
                "id": pid,
                "task": "task1",
                "questionType": item["questionType"],
                "topic": item["topic"],
                "prompt": prompt,
                "imageUrl": item.get("imageUrl", ""),
                "imageResource": f"ielts/charts/{pid}.png",
                "targetWords": "Sprint 75w+ / Full 150w+",
                "minutes": 20,
                "tip": default_tip,
            }
        else:
            qtype = item["questionType"]
            record = {
                "id": pid,
                "task": "task2",
                "questionType": qtype,
                "topic": item["topic"],
                "prompt": prompt,
                "targetWords": "295–315",
                "minutes": 40,
                "tip": tips.get(qtype) or "4 paragraphs: Intro -> 2 developed body paragraphs with examples -> Conclusion.",
            }
        new_entries.append(record)

    final = base + new_entries
    if refresh_images:
        for record in final:
            if record.get("task") != "task1":
                continue
            target = CHART_DIR / f"{record['id']}.png"
            existing_entry = existing_by_id.get(record["id"], record)
            url = existing_entry.get("imageUrl") or record.get("imageUrl") or ""
            if not url:
                raise RuntimeError(f"Task1 entry without imageUrl: {record['id']}")
            if not target.is_file():
                print("Fetching", record["id"], url)
                fetch_png(url, target)
            else:
                print("Have", record["id"], target.name)
    missing = [r["id"] for r in final if r.get("task") == "task1" and not (CHART_DIR / f"{r['id']}.png").is_file()]
    if missing:
        raise SystemExit(f"Missing chart images for {missing}; rerun with --refresh-images")
    referenced = {r["id"] for r in final if r.get("task") == "task1"}
    for png in CHART_DIR.glob("t1-*.png"):
        if png.stem not in referenced:
            print("Removing unreferenced chart", png.name)
            png.unlink()
    WRITING_BANK.write_text(json.dumps(final, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("Writing entries:", len(final), "task1:", sum(1 for x in final if x["task"] == "task1"), "task2:", sum(1 for x in final if x["task"] == "task2"), "added:", len(new_entries))


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--refresh-images", action="store_true", help="Download/convert chart PNGs if missing")
    ap.add_argument("--skip-speaking", action="store_true")
    ap.add_argument("--skip-writing", action="store_true")
    args = ap.parse_args()
    if not args.skip_speaking:
        import_speaking()
    if not args.skip_writing:
        import_writing(refresh_images=args.refresh_images)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
