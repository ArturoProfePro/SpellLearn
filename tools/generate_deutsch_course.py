#!/usr/bin/env python3
"""Converts Vlad Popov's Deutsch B1 -> B2 plan into the mod's structured course JSON.

Usage:
  python3 tools/generate_deutsch_course.py
  python3 tools/generate_deutsch_course.py --audio
"""

from __future__ import annotations

import argparse
import json
import re
import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "content" / "Deutsch-B1-B2-Plan.md"
OUT_JSON = ROOT / "src" / "main" / "resources" / "assets" / "spelllearn" / "learning" / "course_de_b1_b2.json"
AUDIO_DIR = ROOT / "src" / "main" / "resources" / "assets" / "spelllearn" / "learning" / "course" / "audio"
DEFAULT_PIPER_MODEL = Path.home() / ".local/share/piper-voices/de_DE-thorsten-medium.onnx"

# Speaking tasks added by the mod for lessons whose source has no explicit E. Sprechen block.
GENERATED_SPEAKING = {
    8: [
        ("Monolog (2 минуты)", "«Mein Lieblingsgericht» — расскажите, что вы любите готовить и есть, назовите 4–5 ингредиентов, объясните порядок приготовления (императив или пассив) и почему это блюдо важно для вас."),
        ("Диалог в ресторане (2–3 минуты)", "Разыграйте диалог в ресторане: официант принимает заказ, вы просите блюдо без одного ингредиента, затем вежливо сообщаете об ошибке в заказе и договариваетесь о решении."),
    ],
    9: [
        ("Монолог (2 минуты)", "«Meine Heimat» — где вы выросли, что для вас значит родина, какие традиции и места вам дороги. Используйте отрицания nicht/kein и инверсию."),
        ("Дискуссия (3 минуты)", "«Kann man zwei Kulturen gleichzeitig angehören?» — приведите два аргумента «за» и один «против», ответьте на возражение и сделайте вывод."),
    ],
    10: [
        ("Монолог (2 минуты)", "«Ein gutes Gespräch» — что делает общение приятным, как задавать вопросы и реагировать на критику. Используйте сравнения als/wie."),
        ("Ролевая игра (2–3 минуты)", "Друг рассказывает о конфликте в коллективе. Задайте уточняющие вопросы, перескажите его точку зрения и предложите компромисс."),
    ],
    11: [
        ("Монолог (2 минуты)", "«Mein Traumjob» — обязанности, требования, условия работы, плюсы и минусы. Используйте парные союзы einerseits … andererseits, nicht nur … sondern auch."),
        ("Собеседование (3 минуты)", "Разыграйте собеседование: ответьте на вопросы о сильных сторонах и опыте, задайте два вопроса работодателю и вежливо уточните условия."),
    ],
    12: [
        ("Монолог (2 минуты)", "«Zusammen leben» — правила совместной жизни, распределение обязанностей и компромиссы. Используйте относительные придаточные с wer/was."),
        ("Дискуссия (3 минуты)", "«Regeln im Wohnheim: notwendig oder nervig?» — приведите аргументы, сославшись на примеры, и предложите разумные правила."),
    ],
    13: [
        ("Монолог (2 минуты)", "«Eine wichtige Erfindung» — что изменила, как используется сегодня (пассив и его замены), почему важна."),
        ("Дискуссия (3 минуты)", "«Sollte Wissenschaft für alle kostenlos zugänglich sein?» — сформулируйте позицию, два аргумента и вывод."),
    ],
    14: [
        ("Монолог (2 минуты)", "«Fit für den Alltag» — здоровые привычки, спорт, сон и питание. Используйте Zustandspassiv и сравнения als ob."),
        ("Телефонный разговор (2–3 минуты)", "Запишитесь на курс или тренировку по телефону: уточните время, цену, условия отмены и подтвердите договорённость."),
    ],
    15: [
        ("Монолог (2 минуты)", "«Ein kulturelles Ereignis» — представьте книгу, фильм или выставку: о чём это, кому понравится, аргументируйте оценку."),
        ("Дискуссия (3 минуты)", "«Sollte der Staat Kultur fördern?» — приведите аргументы за и против, используйте связки dadurch, dass / indem."),
    ],
    16: [
        ("Монолог (2 минуты)", "«Ein wichtiges historisches Ereignis» — что произошло, причины и последствия; используйте Präteritum, Plusquamperfekt и даты."),
        ("Пересказ (2 минуты)", "Перескажите короткую новость или историческое событие в косвенной речи (Konjunktiv I), сохраняя факты и даты."),
    ],
    17: [
        ("Монолог (2 минуты)", "«Was mich glücklich macht» — три вещи и объяснение, почему они важны. Используйте модальные частицы doch/ja/mal."),
        ("Ролевая игра (2–3 минуты)", "Друг делится проблемой или стрессом. Выразите предположение, задайте вопросы и дайте два совета с Konjunktiv II."),
    ],
    18: [
        ("Монолог (2 минуты)", "«Mein Leben in 20 Jahren» — работа, место, технологии и планы. Используйте Futur I и партиципы как прилагательные."),
        ("Дискуссия (3 минуты)", "«Künstliche Intelligenz: Chance oder Gefahr?» — приведите аргументы, примеры и сформулируйте вывод."),
    ],
    19: [
        ("Презентация (3–4 минуты)", "«Gesellschaftliche Veränderungen in den letzten Jahrzehnten» — выберите 2–3 изменения (Digitalisierung, Familie, Arbeit, Konsum), структурируйте: введение, основная часть, вывод."),
        ("Дискуссия (2–3 минуты)", "«Was bedeutet Glück?» — личная позиция, два примера и вопрос собеседнику. Используйте субъективные модальные глаголы."),
    ],
    20: [
        ("Дискуссия (5–7 минут)", "«Maßnahmen gegen Armut» — сравните повышение минимальной зарплаты, доступное жильё, бесплатные детские сады и прямую помощь: 2 аргумента «за», 1 «против», компромисс."),
        ("Монолог (2 минуты)", "«Bedingungsloses Grundeinkommen» — ваша позиция и два аргумента. Используйте средства причинной связи и номинализации."),
    ],
}


def clean_inline(text: str) -> str:
    s = text.strip()
    s = re.sub(r"\[([^\]]+)\]\([^)]+\)", r"\1", s)
    s = s.replace("**", "").replace("__", "").replace("`", "")
    s = re.sub(r"(?<!\w)\*([^*\n]+)\*", r"\1", s)
    s = s.replace("<br>", " ").replace("<br/>", " ")
    s = s.replace("\u00a0", " ")
    s = re.sub(r"[ \t]+", " ", s)
    return s.strip()


def clean_heading(text: str) -> str:
    s = text.strip().lstrip("#").strip()
    return clean_inline(s)


def parse_table_cells(line: str) -> list[str]:
    raw = line.strip()
    if raw.startswith("|"):
        raw = raw[1:]
    if raw.endswith("|"):
        raw = raw[:-1]
    return [clean_inline(c) for c in raw.split("|")]


def is_table_separator(line: str) -> bool:
    return bool(re.match(r"^\s*\|?[\s:|-]+\|?\s*$", line)) and "-" in line


def convert_lines(raw_lines: list[str]) -> list[str]:
    out: list[str] = []
    for raw in raw_lines:
        line = raw.rstrip("\n")
        stripped = line.strip()
        if not stripped or stripped == "---":
            if out and out[-1] != "":
                out.append("")
            continue
        if stripped.startswith("|"):
            if is_table_separator(stripped):
                continue
            cells = [c for c in parse_table_cells(stripped)]
            if not any(cells):
                continue
            text = " | ".join(cells)
        elif stripped.startswith(">"):
            text = clean_inline(stripped[1:].strip())
        elif re.match(r"^#{4,6}\s+", stripped):
            text = "▸ " + clean_heading(stripped)
        elif re.match(r"^[-*]\s+\[[ xX]\]\s+", stripped):
            checked = bool(re.match(r"^[-*]\s+\[[xX]\]", stripped))
            body = re.sub(r"^[-*]\s+\[[ xX]\]\s+", "", stripped)
            text = ("☑ " if checked else "☐ ") + clean_inline(body)
        elif re.match(r"^[-*]\s+", stripped):
            text = "• " + clean_inline(re.sub(r"^[-*]\s+", "", stripped))
        elif re.match(r"^\d+\.\s+", stripped):
            m = re.match(r"^(\d+\.)\s+(.*)$", stripped)
            text = m.group(1) + " " + clean_inline(m.group(2))
        else:
            text = clean_inline(stripped)
        if text:
            out.append(text)
        elif out and out[-1] != "":
            out.append("")
    while out and out[0] == "":
        out.pop(0)
    while out and out[-1] == "":
        out.pop()
    return out


def parse_sections(raw_lines: list[str], heading_pattern: str) -> list[dict]:
    sections: list[dict] = []
    cur_title = ""
    cur_lines: list[str] = []
    rx = re.compile(heading_pattern)
    for raw in raw_lines:
        if rx.match(raw.strip()):
            if cur_title or any(l.strip() for l in cur_lines):
                lines = convert_lines(cur_lines)
                if cur_title or lines:
                    sections.append({"title": cur_title, "lines": lines})
            cur_title = clean_heading(raw)
            cur_lines = []
        else:
            cur_lines.append(raw)
    lines = convert_lines(cur_lines)
    if cur_title or lines:
        sections.append({"title": cur_title, "lines": lines})
    return [s for s in sections if s["title"] or s["lines"]]


def find_section_raw(chunk: list[str], prefix: str, stop_prefixes: tuple[str, ...]) -> list[str]:
    start = None
    for i, line in enumerate(chunk):
        if line.strip().startswith(prefix):
            start = i + 1
            break
    if start is None:
        return []
    out = []
    for line in chunk[start:]:
        stripped = line.strip()
        if stripped.startswith(stop_prefixes):
            break
        out.append(line)
    return out


def parse_numbered_items(lines: list[str]) -> list[str]:
    items: list[list[str]] = []
    current: list[str] | None = None
    for raw in lines:
        stripped = raw.strip()
        if not stripped or stripped == "---":
            if current is not None and current[1]:
                items.append(current)
                current = None
            continue
        if stripped.startswith("### ") or stripped.startswith("#### "):
            break
        if stripped.startswith("**") and not re.match(r"^\*\*\d", stripped):
            if current is not None and current[1]:
                items.append(current)
                current = None
            if re.match(r"^\*\*B\d", stripped):
                continue
            break
        m = re.match(r"^\s*(\d+)\.\s+(.*)$", stripped)
        if m:
            if current is not None and current[1]:
                items.append(current)
            current = [m.group(1), clean_inline(m.group(2))]
        elif current is not None:
            current[1] = (current[1] + " " + clean_inline(stripped)).strip()
    if current is not None and current[1]:
        items.append(current)
    return [f"{num}. {text}" if False else text for num, text in items]


def parse_numbered_with_nums(lines: list[str]) -> list[tuple[int, str]]:
    items: list[list] = []
    current: list | None = None
    for raw in lines:
        stripped = raw.strip()
        if not stripped or stripped == "---":
            if current is not None:
                items.append(current)
                current = None
            continue
        if stripped.startswith("### ") or stripped.startswith("#### "):
            break
        if stripped.startswith("**"):
            if current is not None:
                items.append(current)
                current = None
            if re.match(r"^\*\*B\d", stripped):
                continue
            break
        m = re.match(r"^\s*(\d+)\.\s+(.*)$", stripped)
        if m:
            if current is not None:
                items.append(current)
            current = [int(m.group(1)), clean_inline(m.group(2))]
        elif current is not None:
            current[1] = (current[1] + " " + clean_inline(stripped)).strip()
    if current is not None:
        items.append(current)
    return [(num, text) for num, text in items if text]


def parse_listening(lesson_raw: list[str]) -> dict | None:
    block = find_section_raw(lesson_raw, "#### B. Hörverstehen", ("#### ", "### "))
    if not block:
        return None
    instructions_lines: list[str] = []
    quote_lines: list[str] = []
    rest: list[str] = []
    in_quote = False
    for raw in block:
        stripped = raw.strip()
        if stripped.startswith(">"):
            in_quote = True
            quote_lines.append(stripped)
        elif in_quote and not stripped:
            continue
        elif not in_quote:
            if stripped:
                instructions_lines.append(clean_inline(stripped))
        else:
            rest.append(raw)
    instructions = " ".join(instructions_lines).strip()
    transcript: list[dict] = []
    title = ""
    # title is the first blockquote line if it is not a dialogue line
    cleaned_quote = []
    for q in quote_lines:
        body = q[1:].strip()
        if not body:
            continue
        cleaned_quote.append(body)
    if cleaned_quote:
        first = cleaned_quote[0]
        speaker_match = re.match(r"^\*\*(.+?):\*\*\s*(.*)$", first)
        if not speaker_match:
            title = clean_inline(first)
            cleaned_quote = cleaned_quote[1:]
    for body in cleaned_quote:
        m = re.match(r"^\*\*(.+?):\*\*\s*(.*)$", body)
        if m:
            speaker = clean_inline(m.group(1)).rstrip(":")
            text = clean_inline(m.group(2))
            transcript.append({"speaker": speaker, "text": text})
        else:
            text = clean_inline(body)
            if text:
                if transcript and not transcript[-1]["speaker"]:
                    transcript[-1]["text"] = (transcript[-1]["text"] + " " + text).strip()
                else:
                    transcript.append({"speaker": "", "text": text})
    # questions after **B1.**
    q_lines: list[str] = []
    found_q = False
    for raw in rest:
        stripped = raw.strip()
        if not found_q:
            if re.match(r"^\*\*B1[.:]", stripped):
                found_q = True
                after = re.sub(r"^\*\*B1[.:]\*?\*?", "", stripped).strip()
                if after:
                    q_lines.append(after)
            continue
        q_lines.append(raw)
        if stripped.startswith("**") and re.match(r"^\*\*[A-Z]", stripped):
            break
    questions = parse_numbered_with_nums(q_lines)
    return {
        "title": title or "Hörverstehen",
        "instructions": instructions,
        "audio": "",
        "transcript": transcript,
        "questions": questions,
    }


def parse_keys_answers(lesson_raw: list[str]) -> list[tuple[int, str]]:
    # keys section starts at ### N.X ... Ключи
    keys_chunk = find_section_raw(lesson_raw, "### ", ("### ",))
    # Actually find the keys header explicitly
    start = None
    for i, line in enumerate(lesson_raw):
        if line.startswith("### ") and ("Ключи" in line or "Keys" in line):
            start = i
            break
    if start is None:
        return []
    chunk = lesson_raw[start:]
    b_lines: list[str] = []
    collecting = False
    for raw in chunk:
        stripped = raw.strip()
        if not collecting:
            if stripped.startswith("**B1"):
                collecting = True
                after = re.sub(r"^\*\*B1[.:]\*?\*?", "", stripped).strip()
                if after:
                    b_lines.append(after)
            continue
        if re.match(r"^\*\*[A-Z]", stripped) and not re.match(r"^\*\*B1", stripped):
            break
        if stripped.startswith("### ") or stripped.startswith("#### "):
            break
        b_lines.append(raw)
    return parse_numbered_with_nums(b_lines)


def parse_vocab(lesson_raw: list[str]) -> list[dict]:
    start = None
    for i, line in enumerate(lesson_raw):
        if line.startswith("### ") and "Активная лексика" in line:
            start = i + 1
            break
    if start is None:
        return []
    rows = []
    for raw in lesson_raw[start:]:
        if raw.startswith("### "):
            break
        stripped = raw.strip()
        if not stripped.startswith("|"):
            continue
        if is_table_separator(stripped):
            continue
        cells = parse_table_cells(stripped)
        if not cells or not cells[0] or cells[0].lower() == "немецкий":
            continue
        while len(cells) < 3:
            cells.append("")
        rows.append({"de": cells[0], "ru": cells[1], "example": cells[2]})
    return rows


def parse_speaking_tasks(lesson_raw: list[str], number: int) -> list[dict]:
    block = find_section_raw(lesson_raw, "#### E. Sprechen", ("### ", "#### "))
    tasks: list[dict] = []
    if block:
        current_title = ""
        current_text = ""
        for raw in block:
            stripped = raw.strip()
            if not stripped or stripped == "---":
                if current_text:
                    tasks.append({"title": current_title or "Sprechen", "text": current_text.strip()})
                current_title = ""
                current_text = ""
                continue
            m = re.match(r"^\*\*(.+?)\*\*\s*(.*)$", stripped)
            if m:
                if current_text:
                    tasks.append({"title": current_title or "Sprechen", "text": current_text.strip()})
                current_title = clean_inline(m.group(1)).rstrip(":")
                current_text = clean_inline(m.group(2))
            else:
                current_text = (current_text + " " + clean_inline(stripped)).strip()
        if current_text:
            tasks.append({"title": current_title or "Sprechen", "text": current_text.strip()})
    if not tasks:
        for title, text in GENERATED_SPEAKING.get(number, []):
            tasks.append({"title": title, "text": text})
    elif number in GENERATED_SPEAKING and len(tasks) < 2:
        for title, text in GENERATED_SPEAKING[number]:
            tasks.append({"title": title, "text": text})
    return tasks


def parse_speaking_phrases(lesson_raw: list[str], vocab: list[dict]) -> list[str]:
    phrases: list[str] = []
    for v in vocab:
        ex = v.get("example", "").strip()
        if len(ex) >= 8 and ex not in phrases:
            phrases.append(ex)
        if len(phrases) >= 7:
            break
    # Optional E sample lines after a bold "E. Образцы фраз" marker.
    for i, raw in enumerate(lesson_raw):
        if "Образцы фраз" in raw:
            for follow in lesson_raw[i + 1 : i + 12]:
                s = follow.strip()
                if not s:
                    if phrases:
                        break
                    continue
                if s.startswith("### ") or s.startswith("**"):
                    break
                if s.startswith("-"):
                    body = clean_inline(re.sub(r"^-\s*", "", s))
                    if len(body) >= 8 and body not in phrases:
                        phrases.append(body)
            break
    return phrases[:10]


def split_title(raw_title: str) -> tuple[str, str]:
    m = re.match(r"^(.+?)\s*\(([^()]*)\)\s*$", raw_title.strip())
    if m:
        return m.group(1).strip(), m.group(2).strip()
    m = re.search(r"\s*\(([^()]*)\)\s*", raw_title)
    if m:
        ru = m.group(1).strip()
        title = (raw_title[: m.start()] + " " + raw_title[m.end() :]).strip()
        title = re.sub(r"\s+", " ", title)
        return title, ru
    return raw_title.strip(), ""


def build_lessons(lines: list[str]) -> tuple[list[dict], dict[int, int]]:
    starts: list[int] = []
    heads: list[str] = []
    for i, line in enumerate(lines):
        if re.match(r"^## Урок \d+\.", line):
            starts.append(i)
            heads.append(line)
    lessons: list[dict] = []
    blocks = {1: "B1", 2: "B1", 3: "B1", 4: "B1", 5: "B1", 6: "B1", 7: "B1", 8: "B1"}
    for n in range(9, 19):
        blocks[n] = "B2"
    blocks[19] = "C1"
    blocks[20] = "C1"
    weeks: dict[int, int] = {}
    for idx, (start, head) in enumerate(zip(starts, heads), 1):
        end = len(lines)
        for j in range(start + 1, len(lines)):
            if re.match(r"^#{1,2} ", lines[j]) and not re.match(r"^### ", lines[j]):
                # stop at next lesson or next top-level block/exam/appendix
                if (
                    re.match(r"^## Урок \d+\.", lines[j])
                    or lines[j].startswith("# Пробный экзамен")
                    or lines[j].startswith("# Блок")
                    or lines[j].startswith("# Приложение")
                ):
                    end = j
                    break
        raw_chunk = lines[start:end]
        m = re.match(r"^## Урок (\d+)\.\s*(.*)$", head)
        number = int(m.group(1))
        title, ru_title = split_title(m.group(2))
        # meta
        book = ""
        overview = ""
        for raw in raw_chunk[:20]:
            s = raw.strip()
            if s.startswith(">") and "Неделя" in s and not book:
                book = clean_inline(s.lstrip(">").strip())
            if s.startswith(">") and "Темы главы" in s and not overview:
                overview = clean_inline(s.lstrip(">").strip())
        section_start = next(
            (i for i, line in enumerate(raw_chunk) if line.startswith("### ")), 0
        )
        sections = parse_sections(raw_chunk[section_start:], r"^### ")
        goals: list[str] = []
        for sec in sections:
            if "Цели урока" in sec["title"]:
                for line in sec["lines"]:
                    if line.startswith("• "):
                        goals.append(line[2:])
                break
        vocab = parse_vocab(raw_chunk)
        listening = parse_listening(raw_chunk)
        answers = parse_keys_answers(raw_chunk)
        questions: list[dict] = []
        if listening:
            qlist = listening["questions"]
            answer_by_num = {num: text for num, text in answers}
            for num, text in qlist:
                questions.append({"prompt": text, "answer": answer_by_num.get(num, "")})
            listening["questions"] = questions
            listening["audio"] = f"course/audio/de-{blocks[number].lower()}-{number:02d}.ogg"
        speaking_tasks = parse_speaking_tasks(raw_chunk, number)
        phrases = parse_speaking_phrases(raw_chunk, vocab)
        lesson_id = f"de-{blocks[number].lower()}-{number:02d}"
        lessons.append(
            {
                "id": lesson_id,
                "block": blocks[number],
                "number": number,
                "week": 0,
                "title": title,
                "ruTitle": ru_title,
                "book": book,
                "overview": overview,
                "goals": goals,
                "sections": sections,
                "vocab": vocab,
                "listening": listening,
                "speaking": {
                    "tasks": speaking_tasks,
                    "phrases": phrases,
                    "tips": (goals[:2] if goals else [])
                    + ["Говорите вслух, запишите ответ и проверьте по чек-листу урока."],
                },
            }
        )
    # plan weeks mapping
    # find rows in section 4 table
    for raw in lines:
        if raw.strip().startswith("|"):
            cells = parse_table_cells(raw.strip())
            if len(cells) >= 4 and cells[0].isdigit():
                week = int(cells[0])
                m = re.search(r"Урок\s+(\d+)", cells[2])
                if m:
                    weeks[int(m.group(1))] = week
    for lesson in lessons:
        lesson["week"] = weeks.get(lesson["number"], 0)
    return lessons, weeks


def build_plan_rows(lines: list[str]) -> list[dict]:
    rows = []
    start = None
    end = len(lines)
    for i, line in enumerate(lines):
        if line.startswith("## 4. План обучения"):
            start = i
        elif start is not None and line.startswith("## 5."):
            end = i
            break
    if start is None:
        return rows
    for raw in lines[start:end]:
        s = raw.strip()
        if not s.startswith("|"):
            continue
        if is_table_separator(s):
            continue
        cells = parse_table_cells(s)
        if len(cells) >= 5 and cells[0].isdigit():
            rows.append(
                {
                    "week": int(cells[0]),
                    "block": cells[1],
                    "content": cells[2],
                    "book": cells[3],
                    "result": cells[4],
                }
            )
    return rows


def extract_chunk(lines: list[str], start_pred, end_pred) -> list[str]:
    start = None
    for i, line in enumerate(lines):
        if start_pred(line):
            start = i
            break
    if start is None:
        return []
    end = len(lines)
    for j in range(start + 1, len(lines)):
        if end_pred(lines[j]):
            end = j
            break
    return lines[start:end]


def build_extras(lines: list[str]) -> list[dict]:
    extras: list[dict] = []

    def add(extra_id: str, title: str, subtitle: str, chunk: list[str], levels: str):
        if not chunk:
            return
        sections = parse_sections(chunk, levels)
        extras.append(
            {"id": extra_id, "title": title, "subtitle": subtitle, "sections": sections}
        )

    top = extract_chunk(
        lines,
        lambda l: True,
        lambda l: l.startswith("# Блок 0."),
    )
    add("plan", "План курса и ресурсы", "24 недели · 5 учебников · как заниматься", top, r"^## ")
    a2 = extract_chunk(
        lines,
        lambda l: l.startswith("# Блок 0."),
        lambda l: l.startswith("# Блок B1."),
    )
    add("a2", "A2: диагностика и повторение", "Недели 1–2 · вводный тест · база", a2, r"^#{1,2} ")
    exam_b1 = extract_chunk(
        lines,
        lambda l: l.startswith("# Пробный экзамен B1"),
        lambda l: l.startswith("# Блок B2."),
    )
    add("exam_b1", "Пробный экзамен B1", "Неделя 11 · Lesen / Hören / Schreiben / Sprechen", exam_b1, r"^## ")
    exam_b2 = extract_chunk(
        lines,
        lambda l: l.startswith("# Пробный экзамен B2"),
        lambda l: l.startswith("# Блок C1-мост"),
    )
    add("exam_b2", "Пробный экзамен B2", "Неделя 22 · Lesen / Hören / Schreiben / Sprechen", exam_b2, r"^## ")
    appendix = extract_chunk(
        lines,
        lambda l: l.startswith("# Приложение A"),
        lambda l: False,
    )
    add("appendices", "Приложения A–F", "Грамматика · глаголы · Redemittel · стратегии", appendix, r"^#{1,2} ")
    return extras


def generate_audio(lessons: list[dict], model_path: Path) -> None:
    config_path = model_path.with_suffix(".onnx.json")
    if not model_path.is_file() or not config_path.is_file():
        raise SystemExit(f"Piper German model not found: {model_path}")
    piper = Path.home() / ".local" / "bin" / "piper"
    if not piper.is_file():
        piper = Path("/usr/bin/piper")
    AUDIO_DIR.mkdir(parents=True, exist_ok=True)
    for lesson in lessons:
        listening = lesson.get("listening")
        if not listening:
            continue
        out = AUDIO_DIR / f"{lesson['id']}.ogg"
        if out.exists() and out.stat().st_size > 1000:
            continue
        lines = [item["text"] for item in listening["transcript"] if item["text"].strip()]
        if not lines:
            continue
        with tempfile.TemporaryDirectory() as td:
            tmp_in = Path(td) / "in.txt"
            tmp_wav = Path(td) / "out.wav"
            tmp_in.write_text("\n".join(lines) + "\n", encoding="utf-8")
            subprocess.run(
                [
                    str(piper),
                    "-m",
                    str(model_path),
                    "-c",
                    str(config_path),
                    "-i",
                    str(tmp_in),
                    "-f",
                    str(tmp_wav),
                    "--length-scale",
                    "1.03",
                    "--sentence-silence",
                    "0.35",
                ],
                check=True,
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
            )
            subprocess.run(
                [
                    "ffmpeg",
                    "-y",
                    "-v",
                    "error",
                    "-i",
                    str(tmp_wav),
                    "-c:a",
                    "libvorbis",
                    "-q:a",
                    "3",
                    str(out),
                ],
                check=True,
            )
        print(f"Audio: {out.name} ({out.stat().st_size // 1024} KB)")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--audio", action="store_true", help="generate German OGG audio")
    parser.add_argument("--piper-model", type=Path, default=DEFAULT_PIPER_MODEL)
    args = parser.parse_args()
    lines = SOURCE.read_text(encoding="utf-8").splitlines()
    lessons, _weeks = build_lessons(lines)
    extras = build_extras(lines)
    plan_rows = build_plan_rows(lines)
    course = {
        "id": "de-b1-b2",
        "title": "Deutsch B1 → B2",
        "subtitle": "Большой учебный план по пяти учебникам · 24 недели · 20 уроков",
        "weeks": 24,
        "plan": plan_rows,
        "lessons": lessons,
        "extras": extras,
    }
    warnings = []
    for lesson in lessons:
        if not lesson["listening"]:
            warnings.append(f"{lesson['id']}: no listening")
        else:
            qs = lesson["listening"]["questions"]
            missing = [q["prompt"] for q in qs if not q["answer"]]
            if missing:
                warnings.append(f"{lesson['id']}: {len(missing)} missing listening answers")
            if not lesson["listening"]["transcript"]:
                warnings.append(f"{lesson['id']}: empty listening transcript")
        if not lesson["vocab"]:
            warnings.append(f"{lesson['id']}: no vocab")
        if not lesson["speaking"]["tasks"]:
            warnings.append(f"{lesson['id']}: no speaking tasks")
        if not lesson["speaking"]["phrases"]:
            warnings.append(f"{lesson['id']}: no speaking phrases")
    OUT_JSON.parent.mkdir(parents=True, exist_ok=True)
    OUT_JSON.write_text(json.dumps(course, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(
        f"Wrote {OUT_JSON}: {len(lessons)} lessons, {len(extras)} extras, "
        f"{len(plan_rows)} plan rows, {OUT_JSON.stat().st_size // 1024} KB"
    )
    for lesson in lessons:
        l = lesson["listening"]
        print(
            f"  {lesson['id']}: week {lesson['week']:2d}, vocab {len(lesson['vocab']):2d}, "
            f"listen q={len(l['questions']) if l else 0}, speak tasks={len(lesson['speaking']['tasks'])}, "
            f"phrases={len(lesson['speaking']['phrases'])}"
        )
    for w in warnings:
        print("WARN:", w)
    if args.audio:
        generate_audio(lessons, args.piper_model)


if __name__ == "__main__":
    main()
