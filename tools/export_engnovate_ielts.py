#!/usr/bin/env python3
"""Export clean offline IELTS Reading, Listening, and Writing packs for Minecraft."""

from __future__ import annotations

import argparse
import html as html_lib
import json
import os
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SITE_DIR = Path(
    os.environ.get("ENGNOVATE_SITE_DIR", ROOT / "external/engnovate/site")
)
TRAINER_WRITING = Path(
    os.environ.get(
        "ENGNOVATE_WRITING_JSON",
        ROOT / "external/engnovate/writing_prompts.json",
    )
)
OUT_CONFIG: Path | None = None
OUT_RES = ROOT / "src/main/resources/assets/spelllearn/ielts"

MAX_READING_SECTIONS = 420
MAX_LISTENING_SECTIONS = 320
MAX_QUESTIONS_PER_SECTION = 12


def strip_tags(raw: str) -> str:
    s = re.sub(r"<br\s*/?>", "\n", raw, flags=re.I)
    s = re.sub(r"</?(p|li|div|tr|h[1-6]|td)[^>]*>", "\n", s, flags=re.I)
    s = re.sub(r"<[^>]+>", " ", s)
    s = html_lib.unescape(s).replace("\xa0", " ")
    s = re.sub(r"[ \t\r]+", " ", s)
    lines = [ln.strip() for ln in s.splitlines()]
    return "\n".join(ln for ln in lines if ln)


def sort_key_test(p: Path) -> tuple[int, str]:
    slug = p.parent.name
    m = re.search(r"cambridge-ielts-(\d+)-academic-(reading|listening)-test-(\d+)", slug)
    if m:
        book = int(m.group(1))
        test = int(m.group(3))
        return (0, f"{99 - book:02d}_{test:02d}_{slug}")
    if "cambridge" in slug:
        return (1, slug)
    return (2, slug)


def extract_transcript_parts(container_html: str) -> dict[int, list[str]]:
    parts: dict[int, list[str]] = {}
    # Find each reading transcript div by scanning start positions
    starts = list(
        re.finditer(
            r'<div[^>]*id="ielts-reading-transcript-(\d+)"[^>]*>',
            container_html,
        )
    )
    for idx, m in enumerate(starts):
        part_no = int(m.group(1))
        start = m.end()
        end = starts[idx + 1].start() if idx + 1 < len(starts) else container_html.find(
            'id="ielts-reading-test-form"'
        )
        if end < 0:
            end = len(container_html)
        chunk = container_html[start:end]
        paras = []
        for pm in re.finditer(r"<p[^>]*>(.*?)</p>", chunk, re.S | re.I):
            txt = re.sub(r"<[^>]+>", " ", pm.group(1))
            txt = html_lib.unescape(txt).replace("\xa0", " ")
            txt = re.sub(r"\s+", " ", txt).strip()
            if txt:
                paras.append(txt)
        if not paras:
            raw_txt = strip_tags(chunk)
            paras = [ln for ln in raw_txt.splitlines() if len(ln) > 20]
        if paras:
            parts[part_no] = paras
    return parts


def parse_start_time_sec(html_chunk: str) -> int:
    m = re.search(r'data-start-time="(\d+):(\d+):(\d+)"', html_chunk)
    if not m:
        return 0
    return int(m.group(1)) * 3600 + int(m.group(2)) * 60 + int(m.group(3))


def extract_sections(container_html: str, skill: str) -> list[tuple[int, str, str]]:
    """Return list of (section_idx, instructions, section_html)."""
    pat = rf'<div[^>]*id="ielts-{skill}-question-section-(\d+)"[^>]*>'
    matches = list(re.finditer(pat, container_html))
    sections: list[tuple[int, str, str]] = []
    for i, m in enumerate(matches):
        sec_no = int(m.group(1))
        start = m.end()
        end = matches[i + 1].start() if i + 1 < len(matches) else len(container_html)
        sec_html = container_html[start:end]
        cm = re.search(
            rf'class="ielts-{skill}-question-section-content">(.*?)<div[^>]*class="ielts-{skill}-questions',
            sec_html,
            re.S,
        )
        instr = strip_tags(cm.group(1)) if cm else ""
        instr = re.sub(r"\s+", " ", instr).strip()[:320]
        sections.append((sec_no, instr, sec_html))
    return sections


def extract_question_from_html(
    sec_html: str, skill: str, q_num: int, q_meta: dict
) -> tuple[str, list[str]] | None:
    kind = q_meta.get("kind", "")
    marker = f'id="ielts-{skill}-question-number-{q_num}"'
    pos = sec_html.find(marker)
    if pos < 0:
        return None

    # Take context window around the question
    before = sec_html[max(0, pos - 450) : pos]
    after = sec_html[pos : min(len(sec_html), pos + 1600)]
    # Stop `after` at next question number if present
    next_q = re.search(rf'id="ielts-{skill}-question-number-\d+"', after[len(marker) :])
    if next_q:
        after = after[: len(marker) + next_q.start()]

    if kind == "text":
        # Grab enclosing <p>, <li>, or <tr> around marker
        block_start = max(before.rfind("<li"), before.rfind("<p"), before.rfind("<tr"))
        ctx_before = before[block_start:] if block_start >= 0 else before[-200:]
        block_end = min(
            [idx for idx in (after.find("</li>"), after.find("</p>"), after.find("</tr>")) if idx >= 0]
            or [len(after)]
        )
        ctx = ctx_before + after[:block_end]
        # Replace question items with readable blanks
        ctx = re.sub(
            rf'<strong[^>]*id="ielts-{skill}-question-number-(\d+)"[^>]*>\s*\1\s*</strong>\s*(?:<input[^>]*>)?',
            r"[____]",
            ctx,
            flags=re.S,
        )
        ctx = re.sub(r'<strong[^>]*id="ielts-[^"]+"[^>]*>.*?(?:</strong>|$)', "", ctx, flags=re.S)
        ctx = re.sub(r"<strong[^>]*$", "", ctx)
        prompt = re.sub(r"\s+", " ", strip_tags(ctx)).strip()
        if "[____]" not in prompt:
            prompt = f"Q{q_num}: {prompt} [____]"
        return prompt[:240], []

    if kind in ("radio", "select"):
        # Prompt text right after </strong> inside the question item
        item_m = re.search(rf"{re.escape(marker)}[^>]*>\s*{q_num}\s*</strong>(.*?)(?:<div|<td|<select|$)", after, re.S)
        raw_prompt = item_m.group(1) if item_m else ""
        prompt = re.sub(r"\s+", " ", strip_tags(raw_prompt)).strip()
        if len(prompt) < 4:
            # Try before marker (e.g., table row)
            tr_idx = before.rfind("<tr")
            if tr_idx >= 0:
                prompt = re.sub(r"\s+", " ", strip_tags(before[tr_idx:] + raw_prompt)).strip()
        if not prompt:
            prompt = f"Question {q_num}"

        opts: list[str] = []
        if kind == "radio":
            # Match option divs with letter + text if present
            opt_matches = re.findall(
                r'<div[^>]*class="ielts-(?:reading|listening)-option"[^>]*>(.*?)</div>',
                after,
                re.S,
            )
            for om in opt_matches:
                val_m = re.search(r'value="([^"]+)"', om)
                val = html_lib.unescape(val_m.group(1)).strip() if val_m else ""
                lbl_m = re.search(r"<span>(.*?)</span>", om, re.S)
                lbl = re.sub(r"\s+", " ", strip_tags(lbl_m.group(1))).strip() if lbl_m else val
                if val:
                    if lbl and lbl != val and len(val) <= 3:
                        opts.append(f"{val}: {lbl}")
                    else:
                        opts.append(val)
        if not opts:
            opts = [str(v) for v in (q_meta.get("values") or []) if str(v).strip()]
        if len(opts) < 2:
            return None
        return prompt[:240], opts[:8]

    return None


def build_reading_packs() -> list[dict]:
    files = sorted(SITE_DIR.glob("reading/*/data.json"), key=sort_key_test)
    exams: list[dict] = []
    seen_slugs: set[str] = set()

    for path in files:
        if len(exams) >= MAX_READING_SECTIONS:
            break
        try:
            d = json.loads(path.read_text(encoding="utf-8"))
        except Exception:
            continue
        html = d.get("container_html") or ""
        if not html:
            continue
        passages = extract_transcript_parts(html)
        sections = extract_sections(html, "reading")
        q_meta_by_num = {}
        for qm in d.get("questions") or []:
            nums = qm.get("numbers") or []
            if len(nums) == 1:
                q_meta_by_num[int(nums[0])] = qm
        answers = d.get("answers") or {}
        qpart = d.get("qpart") or {}

        for sec_no, instr, sec_html in sections:
            if len(exams) >= MAX_READING_SECTIONS:
                break
            sec_qs = []
            sec_part = None
            for qn in sorted(q_meta_by_num):
                if f'id="ielts-reading-question-number-{qn}"' not in sec_html:
                    continue
                ans_obj = answers.get(str(qn))
                if not isinstance(ans_obj, dict) or not ans_obj.get("answer"):
                    continue
                part_no = int(ans_obj.get("part") or qpart.get(str(qn)) or 1)
                if sec_part is None:
                    sec_part = part_no
                if part_no not in passages:
                    continue
                parsed = extract_question_from_html(sec_html, "reading", qn, q_meta_by_num[qn])
                if not parsed:
                    continue
                prompt, opts = parsed
                sec_qs.append(
                    {
                        "number": qn,
                        "kind": q_meta_by_num[qn].get("kind"),
                        "prompt": prompt,
                        "options": opts,
                        "answer": str(ans_obj.get("answer", "")).strip(),
                        "evidence": str(ans_obj.get("evidence", "")).strip()[:240],
                        "explanation": str(ans_obj.get("explanation", "")).strip()[:240],
                    }
                )
            if len(sec_qs) >= 5 and sec_part and sum(len(p) for p in passages[sec_part]) >= 600:
                paras = passages[sec_part]
                slug = f"{path.parent.name}-p{sec_part}-s{sec_no}"
                if slug in seen_slugs:
                    continue
                seen_slugs.add(slug)
                exams.append(
                    {
                        "id": slug,
                        "title": f"{str(d.get('title') or path.parent.name)} · Passage {sec_part}",
                        "part": sec_part,
                        "passageTitle": paras[0][:120] if paras else "Reading Passage",
                        "paragraphs": paras,
                        "instructions": instr or f"Questions {sec_qs[0]['number']}-{sec_qs[-1]['number']}",
                        "questions": sec_qs[:MAX_QUESTIONS_PER_SECTION],
                    }
                )
    return exams


def build_listening_packs() -> list[dict]:
    files = sorted(SITE_DIR.glob("listening/*/data.json"), key=sort_key_test)
    # Prioritize tests that have Cloudflare R2 HTTPS audio URLs
    def listen_key(p: Path) -> tuple[int, int, str]:
        base = sort_key_test(p)
        try:
            d = json.loads(p.read_text(encoding="utf-8"))
            aud = d.get("audio") or {}
            has_r2 = 0 if any(isinstance(v, str) and v.startswith("http") for v in aud.values()) else 1
        except Exception:
            has_r2 = 1
        return (has_r2, base[0], base[1])

    files = sorted(files, key=listen_key)
    exams: list[dict] = []
    seen_slugs: set[str] = set()

    for path in files:
        if len(exams) >= MAX_LISTENING_SECTIONS:
            break
        try:
            d = json.loads(path.read_text(encoding="utf-8"))
        except Exception:
            continue
        html = d.get("container_html") or ""
        if not html:
            continue
        sections = extract_sections(html, "listening")
        q_meta_by_num = {}
        for qm in d.get("questions") or []:
            nums = qm.get("numbers") or []
            if len(nums) == 1:
                q_meta_by_num[int(nums[0])] = qm
        answers = d.get("answers") or {}
        qpart = d.get("qpart") or {}
        audio_map = d.get("audio") or {}

        for sec_no, instr, sec_html in sections:
            if len(exams) >= MAX_LISTENING_SECTIONS:
                break
            sec_qs = []
            sec_part = None
            for qn in sorted(q_meta_by_num):
                if f'id="ielts-listening-question-number-{qn}"' not in sec_html:
                    continue
                ans_obj = answers.get(str(qn))
                if not isinstance(ans_obj, dict) or not ans_obj.get("answer"):
                    continue
                part_no = int(ans_obj.get("part") or qpart.get(str(qn)) or 1)
                if sec_part is None:
                    sec_part = part_no
                parsed = extract_question_from_html(sec_html, "listening", qn, q_meta_by_num[qn])
                if not parsed:
                    continue
                prompt, opts = parsed
                sec_qs.append(
                    {
                        "number": qn,
                        "kind": q_meta_by_num[qn].get("kind"),
                        "prompt": prompt,
                        "options": opts,
                        "answer": str(ans_obj.get("answer", "")).strip(),
                        "evidence": str(ans_obj.get("evidence", "")).strip()[:240],
                        "explanation": str(ans_obj.get("explanation", "")).strip()[:240],
                    }
                )
            if len(sec_qs) >= 5 and sec_part:
                r2_url = str(audio_map.get(str(sec_part)) or "").strip()
                mp3 = path.parent / f"part-{sec_part}.mp3"
                if r2_url.startswith("http"):
                    audio_ref = r2_url
                elif mp3.exists():
                    audio_ref = str(mp3)
                else:
                    continue
                start_sec = parse_start_time_sec(sec_html)
                slug = f"{path.parent.name}-p{sec_part}-s{sec_no}"
                if slug in seen_slugs:
                    continue
                seen_slugs.add(slug)
                exams.append(
                    {
                        "id": slug,
                        "title": f"{d.get('title') or path.parent.name} · Part {sec_part}",
                        "part": sec_part,
                        "audioPath": audio_ref,
                        "startTimeSec": start_sec,
                        "instructions": instr or f"Part {sec_part} Questions",
                        "questions": sec_qs[:MAX_QUESTIONS_PER_SECTION],
                    }
                )
    return exams


def main(argv: list[str] | None = None) -> int:
    global SITE_DIR, TRAINER_WRITING, OUT_CONFIG, OUT_RES
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--site-dir", type=Path, default=SITE_DIR)
    parser.add_argument("--trainer-writing", type=Path, default=TRAINER_WRITING)
    parser.add_argument(
        "--out-config",
        type=Path,
        default=Path(os.environ["IELTS_CONFIG_DIR"]) if os.environ.get("IELTS_CONFIG_DIR") else None,
        help="optional launcher config/ielts-offline directory (env IELTS_CONFIG_DIR)",
    )
    parser.add_argument("--out-res", type=Path, default=OUT_RES)
    args = parser.parse_args(argv)
    SITE_DIR = args.site_dir if args.site_dir.is_absolute() else ROOT / args.site_dir
    TRAINER_WRITING = (
        args.trainer_writing
        if args.trainer_writing.is_absolute()
        else ROOT / args.trainer_writing
    )
    OUT_CONFIG = (
        args.out_config
        if args.out_config is None or args.out_config.is_absolute()
        else ROOT / args.out_config
    )
    OUT_RES = args.out_res if args.out_res.is_absolute() else ROOT / args.out_res
    if not SITE_DIR.is_dir():
        raise SystemExit(f"Engnovate site dir not found: {SITE_DIR} (pass --site-dir)")
    if OUT_CONFIG is not None:
        OUT_CONFIG.mkdir(parents=True, exist_ok=True)
    OUT_RES.mkdir(parents=True, exist_ok=True)

    def write_config(name: str, text: str) -> None:
        if OUT_CONFIG is not None:
            (OUT_CONFIG / name).write_text(text, encoding="utf-8")

    reading = build_reading_packs()
    listening = build_listening_packs()
    writing_res = OUT_RES / "writing_fallback.json"
    if writing_res.exists():
        # Preserve enriched Task 1 DATA cards & Sprint targetWords in writing_fallback.json
        write_config("ielts_writing.json", writing_res.read_text(encoding="utf-8"))
        writing = json.loads(writing_res.read_text(encoding="utf-8"))
    else:
        if not TRAINER_WRITING.is_file():
            raise SystemExit(
                f"Writing source not found: {TRAINER_WRITING} (pass --trainer-writing)"
            )
        writing = json.loads(TRAINER_WRITING.read_text(encoding="utf-8"))
        text = json.dumps(writing, ensure_ascii=False, indent=2)
        write_config("ielts_writing.json", text)
        writing_res.write_text(text, encoding="utf-8")

    # Write compact JSON to embedded JAR resources and optional launcher config so host & friends share full banks
    write_config(
        "ielts_reading.json",
        json.dumps(reading, ensure_ascii=False, separators=(",", ":")),
    )
    (OUT_RES / "reading_fallback.json").write_text(
        json.dumps(reading, ensure_ascii=False, separators=(",", ":")), encoding="utf-8"
    )

    write_config(
        "ielts_listening.json",
        json.dumps(listening, ensure_ascii=False, separators=(",", ":")),
    )
    listening_jar = [
        x if str(x.get("audioPath", "")).startswith("http") else {**x, "audioPath": ""}
        for x in listening
    ]
    (OUT_RES / "listening_fallback.json").write_text(
        json.dumps(listening_jar, ensure_ascii=False, separators=(",", ":")), encoding="utf-8"
    )

    # writing_fallback.json & ielts_writing.json handled above to preserve Task 1 DATA cards

    r2_cnt = sum(1 for x in listening_jar if str(x.get("audioPath", "")).startswith("http"))
    print(f"Exported Reading: {len(reading)} sections")
    print(f"Exported Listening: {len(listening)} sections ({r2_cnt} with R2 HTTPS audio)")
    print(f"Exported Writing: {len(writing)} prompts")
    if reading:
        print("\nSample Reading #1:", reading[0]["title"], "| paras:", len(reading[0]["paragraphs"]))
        print("  Q1:", reading[0]["questions"][0])
    if listening:
        print("\nSample Listening #1:", listening[0]["title"], "| audio:", listening[0]["audioPath"], "| start:", listening[0]["startTimeSec"])
        print("  Q1:", listening[0]["questions"][0])
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
