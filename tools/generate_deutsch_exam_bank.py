#!/usr/bin/env python3
"""Generate the German exam bank for SpellLearn from both source programs.

Sources:
  content/Aufnahmetest-Studienkolleg-100-Tests.md  (100 reading/grammar tests, 1071 gaps)
  content/Deutsch-B1-B2-Plan.md                    (course plan -> course_de_b1_b2.json)

Output:
  src/main/resources/assets/spelllearn/deutsch/deutsch_exam_bank.json
"""
from __future__ import annotations

import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TEST_SOURCE = ROOT / "content" / "Aufnahmetest-Studienkolleg-100-Tests.md"
COURSE_JSON = (
    ROOT / "src/main/resources/assets/spelllearn/learning/course_de_b1_b2.json"
)
OUT_JSON = (
    ROOT / "src/main/resources/assets/spelllearn/deutsch/deutsch_exam_bank.json"
)

LEVEL_ORDER = {"A2": 0, "B1": 1, "B1+": 2, "B2": 3, "C1": 4}
MIN_WORDS = {"A2": 60, "B1": 80, "B1+": 100, "B2": 120, "C1": 160}

STOPWORDS = {
    "der", "die", "das", "den", "dem", "des", "ein", "eine", "einen", "einem",
    "einer", "eines", "und", "oder", "aber", "ist", "sind", "war", "waren",
    "hat", "haben", "hatte", "hatten", "in", "im", "am", "an", "auf", "zu",
    "zum", "zur", "von", "vom", "mit", "für", "fuer", "bei", "nach", "aus",
    "als", "auch", "nicht", "kein", "keine", "keinen", "sich", "es", "er",
    "sie", "wir", "ich", "du", "man", "dass", "weil", "wenn", "dann", "noch",
    "nur", "schon", "sehr", "wie", "wo", "was", "wer", "wann", "warum",
    "diese", "dieser", "dieses", "diesen", "diesem", "sein", "seine", "seinen",
    "ihre", "ihren", "ihrem", "mein", "meine", "meinen", "meinem", "dein",
    "deine", "deinen", "wird", "werden", "wurde", "wurden", "kann", "können",
    "muss", "müssen", "soll", "sollen", "will", "wollen", "darf", "dürfen",
    "mag", "mögen", "hier", "dort", "da", "so", "um", "bis", "über", "unter",
    "vor", "hinter", "neben", "zwischen", "durch", "gegen", "ohne", "seit",
    "während", "wegen", "trotz", "statt", "pro", "je", "etwa", "circa",
}

WRITING_TEMPLATES = {
    "A2": [
        "Schreiben Sie eine E-Mail an einen Freund oder eine Freundin zum Thema „{title}“. "
        "Erzählen Sie in 5–7 Sätzen, was passiert ist, wie es war und was Sie jetzt machen.",
        "Schreiben Sie einen kurzen Forumsbeitrag zum Thema „{title}“. "
        "Beschreiben Sie Ihre Erfahrung, nennen Sie ein Beispiel und stellen Sie eine Frage an die anderen.",
    ],
    "B1": [
        "Schreiben Sie einen Blogbeitrag zum Thema „{title}“. "
        "Berichten Sie von Ihren Erfahrungen, nennen Sie zwei Beispiele und schreiben Sie Ihre Meinung.",
        "Schreiben Sie eine E-Mail an eine Freundin oder einen Freund zum Thema „{title}“. "
        "Erzählen Sie, was passiert ist, und geben Sie einen Rat.",
    ],
    "B1+": [
        "Schreiben Sie einen zusammenhängenden Text zum Thema „{title}“. "
        "Gehen Sie auf zwei Aspekte ein, nennen Sie ein Beispiel und begründen Sie Ihre Meinung.",
        "Schreiben Sie einen formellen Brief zum Thema „{title}“. "
        "Beschreiben Sie Ihr Anliegen, begründen Sie es und bitten Sie um eine Antwort.",
    ],
    "B2": [
        "Verfassen Sie einen argumentativen Text zum Thema „{title}“. "
        "Führen Sie zwei Argumente an, gehen Sie auf ein Gegenargument ein und formulieren Sie ein Fazit.",
        "Schreiben Sie einen formellen Brief an eine Organisation zum Thema „{title}“. "
        "Stellen Sie das Problem dar, schlagen Sie eine Lösung vor und bitten Sie um eine Stellungnahme.",
    ],
    "C1": [
        "Verfassen Sie einen Essay zum Thema „{title}“. "
        "Analysieren Sie Ursachen und Folgen, wägen Sie zwei Positionen ab und formulieren Sie ein begründetes Fazit.",
        "Schreiben Sie eine Stellungnahme für eine Podiumsdiskussion zum Thema „{title}“. "
        "Argumentieren Sie differenziert, nehmen Sie Bezug auf ein Gegenargument und schließen Sie mit einem Appell.",
    ],
}

SPEAKING_PHRASE_SETS = [
    [
        "Ich möchte zunächst sagen, dass dieses Thema für mich sehr wichtig ist.",
        "Eine wichtige Rolle spielt dabei die Frage, wie wir im Alltag damit umgehen.",
        "Aus meiner Erfahrung kann ich sagen, dass es oft auf die konkrete Situation ankommt.",
        "Ein Beispiel dafür ist eine Situation, die ich selbst erlebt habe.",
        "Zusammenfassend lässt sich sagen, dass wir mehr miteinander sprechen sollten.",
    ],
    [
        "Meiner Meinung nach hat dieses Thema zwei Seiten.",
        "Einerseits bringt es viele Vorteile, andererseits gibt es auch Risiken.",
        "Ich habe die Erfahrung gemacht, dass man am besten offen darüber spricht.",
        "Zum Beispiel könnte man gemeinsam Regeln vereinbaren.",
        "Deshalb finde ich, dass wir eine gute Lösung für alle Beteiligten brauchen.",
    ],
    [
        "Ich möchte mit einer kurzen persönlichen Erfahrung beginnen.",
        "Dabei ist mir aufgefallen, wie unterschiedlich Menschen dieses Thema sehen.",
        "Ein wichtiger Punkt ist für mich die Frage nach der Verantwortung.",
        "Auf der anderen Seite sollte man die Bedürfnisse der Betroffenen nicht vergessen.",
        "Am Ende bleibt die Frage, was jeder von uns selbst ändern kann.",
    ],
    [
        "Das Thema betrifft viele Menschen in Deutschland und in anderen Ländern.",
        "Ich denke, dass Bildung und Aufklärung hier eine zentrale Rolle spielen.",
        "Ein konkretes Beispiel aus meinem Alltag zeigt, wie schnell man betroffen sein kann.",
        "Natürlich gibt es auch Gegenargumente, die man ernst nehmen muss.",
        "Insgesamt bin ich jedoch überzeugt, dass sich die Situation verbessern lässt.",
    ],
    [
        "Ich finde das Thema spannend, weil es jeden von uns betrifft.",
        "Zunächst einmal sollte man die wichtigsten Fakten kennen.",
        "Danach kann man überlegen, welche Lösungen realistisch sind.",
        "Ein Beispiel aus meiner Umgebung macht das besonders deutlich.",
        "Abschließend möchte ich betonen, dass kleine Schritte oft am meisten bewirken.",
    ],
]

EXTRA_LISTENING = {
    "de-b1-01": [
        ("Was möchte Herr Berger Frau Yilmaz anbieten?", "Ein Glas Wasser."),
        ("An welcher Station ist Frau Yilmaz zu Fuß gegangen?", "An der Station „Marktplatz“."),
    ],
    "de-b1-02": [
        ("Welche Uhrzeit hat Herr Krause zuerst vorgeschlagen?", "14 Uhr."),
        ("Was soll Frau Neumann an Frau Dr. Wolf schicken?", "Die Unterlagen."),
    ],
    "de-b1-03": [
        ("Was läuft auf dem zweiten Programm?", "Eine Dokumentation über die Alpen."),
        ("Was machen die beiden nach der Dokumentation?", "Sie machen das Fernsehen aus."),
    ],
    "de-b1-04": [
        ("Was ist an dem Toaster defekt?", "Er wird nicht heiß."),
        ("Wie viel kostet das neue Modell im Angebot?", "39 Euro."),
        ("Wie lange ist die Garantie für das neue Modell?", "Drei Jahre."),
    ],
    "de-b1-05": [
        ("Wie lange dauert der Intensivkurs?", "Acht Wochen."),
        ("Wie viel kostet der Kurs?", "480 Euro."),
        ("Welche Unterlagen braucht der Anrufer für die Anmeldung?", "Ein Foto und eine Kopie des Ausweises."),
    ],
    "de-b1-06": [
        ("Von welchem Gleis fährt der ICE heute ab?", "Von Gleis 9."),
        ("Wann kommt der Zug voraussichtlich in Hannover an?", "Um 15:45 Uhr."),
        ("Wo müssen Reisende nach Bremen umsteigen?", "In Hannover."),
    ],
    "de-b1-07": [
        ("Warum hat Tom diese Woche so viel zu tun?", "Sein Chef hat ihm eine neue Aufgabe gegeben."),
        ("Was empfiehlt Anna gegen Stress?", "Einen Spaziergang, Musik oder Sport."),
        ("Was macht Anna jeden Morgen?", "Sie schreibt eine Liste mit den drei wichtigsten Aufgaben."),
    ],
    "de-b1-08": [
        ("Was bestellt der Gast als Vorspeise?", "Eine Tagessuppe."),
        ("Welche Beilage hat die Frau bekommen?", "Pommes statt Kartoffelsalat."),
        ("Wie viel kostet das Essen zusammen?", "42 Euro 50."),
    ],
    "de-b2-09": [
        ("Wie lange begleitet Frau Yildiz schon zugewanderte Familien?", "Seit zehn Jahren."),
        ("Was hilft laut Frau Yildiz am meisten bei der Integration?", "Arbeit und Kontakte."),
    ],
    "de-b2-10": [
        ("Welche Themen eignen sich für Smalltalk?", "Das Wetter, den Weg, das Wochenende oder den Kaffee."),
        ("Welche Fragen sollte man beim ersten Treffen in Deutschland vermeiden?", "Fragen nach dem Gehalt oder dem Alter."),
    ],
    "de-b2-11": [
        ("Wo arbeitet Herr Karim seit drei Jahren?", "In einem Supermarkt."),
        ("Wann beginnt die neue Stelle?", "Am 1. Juli."),
        ("Wie lange dauert die Einarbeitung?", "Zwei Wochen."),
    ],
    "de-b2-12": [
        ("Wann spricht man laut Frau Dr. Reuter von einer Onlinesucht?", "Wenn Jugendliche die Kontrolle verlieren."),
        ("Wie viele Jugendliche sind schätzungsweise gefährdet?", "Etwa fünf bis zehn Prozent."),
    ],
    "de-b2-13": [
        ("Warum lügen Menschen laut Dr. Brandt meistens?", "Um niemanden zu verletzen, höflich zu sein oder einen Vorteil zu erreichen."),
        ("Was verlieren Menschen langfristig durch häufiges Lügen?", "Das Vertrauen ihrer Mitmenschen."),
    ],
    "de-b2-14": [
        ("Was ist mit der Kommode passiert?", "Sie ist beschädigt beim Versand zurückgekommen."),
        ("Wann soll die neue Kommode ankommen?", "Am Donnerstag."),
        ("Wer ruft den Kunden einen Tag vorher an?", "Die Spedition."),
    ],
    "de-b2-15": [
        ("Wie viel Prozent der Sprachen gelten als bedroht?", "Etwa 40 Prozent."),
        ("Warum geben Eltern ihre Sprache oft nicht mehr weiter?", "Weil sie glauben, die Kinder hätten mit der großen Sprache bessere Chancen."),
        ("Wie viele Frauen sprechen in dem Dorf in Sibirien noch die ursprüngliche Sprache?", "Fünf alte Frauen."),
    ],
    "de-b2-16": [
        ("Wann fand die Pressekonferenz statt?", "Am Abend des 9. November 1989."),
        ("Wer sagte den Satz „Das tritt nach meiner Kenntnis … ist das sofort, unverzüglich“?", "Günter Schabowski."),
        ("Wann wurde der erste Grenzübergang geöffnet?", "Gegen 23 Uhr an der Bornholmer Straße."),
    ],
    "de-b2-17": [
        ("Welcher Botenstoff wird beim Musikhören ausgeschüttet?", "Dopamin."),
        ("Wie nennt man ein Lied, das man tagelang im Kopf hat?", "Ohrwurm."),
        ("Wann kann Musik schaden?", "Bei zu lauter Musik oder wenn man ständig traurige Musik hört."),
    ],
    "de-b2-18": [
        ("In welchen Bereichen arbeiten Roboter heute schon?", "In der Industrie, in Privathaushalten, auf Teststrecken und in einigen Kliniken."),
        ("Was sind die drei Risiken, die Frau Dr. Weber nennt?", "Arbeitsplatzverlust, Datenschutz und fehlende menschliche Nähe."),
        ("Was empfiehlt sie der Politik?", "Weiterbildung, klare Regeln für Datenschutz und Sicherheit und eine offene Debatte."),
    ],
    "de-c1-19": [
        ("Wie viel Zeit verbringen Menschen in Deutschland durchschnittlich am Smartphone?", "Etwa drei bis vier Stunden pro Tag."),
        ("Welche Folgen hat die intensive Handynutzung?", "Schlafmangel, Konzentrationsprobleme und erhöhten Druck bei Jugendlichen."),
        ("Was hilft laut Frau Dr. Sommer?", "Handyfreie Zonen und Zeiten, Benachrichtigungen abschalten und Alternativen."),
    ],
    "de-c1-20": [
        ("Wofür steht SEPA?", "Single Euro Payments Area."),
        ("Welche Angaben braucht man heute für Überweisungen ins Ausland?", "IBAN und BIC."),
        ("Was kritisieren Verbraucherschützer?", "Dass Lastschriften missbraucht werden können und nicht alle Gebühren transparent sind."),
    ],
}


def unescape_md(text: str) -> str:
    s = text.strip()
    s = s.replace("\\_", "_").replace("\\*", "*").replace("\\`", "`")
    s = s.replace("\\[", "[").replace("\\]", "]")
    s = re.sub(r"\*\*(.+?)\*\*", r"\1", s)
    s = re.sub(r"\[([^\]]+)\]\([^)]+\)", r"\1", s)
    s = s.replace("\u00a0", " ")
    s = re.sub(r"[ \t]+", " ", s)
    return s.strip()


def split_table_row(line: str) -> list[str]:
    raw = line.strip()
    if raw.startswith("|"):
        raw = raw[1:]
    if raw.endswith("|"):
        raw = raw[:-1]
    return [unescape_md(cell) for cell in raw.split("|")]


def parse_tests(markdown: str) -> list[dict]:
    parts = re.split(r'<a id="t(\d+)"></a>', markdown)
    tests: list[dict] = []
    for i in range(1, len(parts), 2):
        number = int(parts[i])
        chunk = parts[i + 1]
        title_match = re.search(r"###\s+Тест\s+\d+\s+—\s+(.+)", chunk)
        if not title_match:
            continue
        title = unescape_md(title_match.group(1))
        meta = re.search(
            r"^\|\s*\*\*(A2|B1\+?|B2|C1)\*\*\s*\|\s*([^|]+?)\s*\|\s*([^|]+?)\s*\|\s*(\d+)\s*\|",
            chunk,
            re.M,
        )
        if not meta:
            raise ValueError(f"metadata missing for test {number}")
        level, fmt, length, gaps = meta.group(1), meta.group(2).strip(), meta.group(3).strip(), int(meta.group(4))
        instr_match = re.search(r"\*\*Задание\.\*\*\s*(.+)", chunk)
        instructions = unescape_md(instr_match.group(1)) if instr_match else ""
        answers_match = re.search(
            r"\*\*Ответы и объяснения к (?:вставкам|исправлениям)\*\*", chunk
        )
        if not answers_match:
            raise ValueError(f"answers section missing for test {number}")
        body = chunk[: answers_match.start()]
        # Drop the title, metadata table and instructions from the body.
        body = body[title_match.end() :]
        body = re.sub(
            r"^\s*\|\s*Уровень.*?\n\|\s*[-:| ]+\n\|\s*.*?\n",
            "",
            body,
            count=1,
            flags=re.S,
        )
        body = re.sub(r"^\s*\*\*Задание\.\*\*.*?\n", "", body, count=1, flags=re.S)
        text = body.strip()
        text = re.sub(r"\n{3,}", "\n\n", text)
        text = unescape_md(text)
        table = chunk[answers_match.end() :]
        rows: list[dict] = []
        for line in table.splitlines():
            if not line.strip().startswith("|"):
                continue
            cells = split_table_row(line)
            if not cells or not cells[0].isdigit():
                continue
            if len(cells) >= 4:
                rows.append(
                    {
                        "number": int(cells[0]),
                        "wrong": cells[1],
                        "answer": cells[2],
                        "explanation": cells[3],
                    }
                )
            elif len(cells) >= 3:
                rows.append(
                    {
                        "number": int(cells[0]),
                        "wrong": "",
                        "answer": cells[1],
                        "explanation": cells[2],
                    }
                )
        if len(rows) != gaps:
            raise ValueError(
                f"test {number}: parsed {len(rows)} answers, metadata says {gaps}"
            )
        tests.append(
            {
                "id": f"de-r-{number:03d}",
                "level": level,
                "title": title,
                "format": fmt,
                "length": length,
                "instructions": instructions,
                "text": text,
                "kind": "correction" if "Mixed Bag" in fmt else "gap",
                "questions": rows,
            }
        )
    if len(tests) != 100:
        raise ValueError(f"expected 100 tests, got {len(tests)}")
    return tests


def content_words(tests: list[dict]) -> dict[str, list[str]]:
    by_level: dict[str, list[str]] = {}
    seen: dict[str, set[str]] = {}
    for test in tests:
        level = test["level"]
        bucket = by_level.setdefault(level, [])
        known = seen.setdefault(level, set())
        for q in test["questions"]:
            word = q["answer"].strip()
            if (
                len(word) < 4
                or word.lower() in STOPWORDS
                or not re.fullmatch(r"[A-Za-zÄÖÜäöüß][A-Za-zÄÖÜäöüß-]*", word)
            ):
                continue
            key = word.lower()
            if key not in known:
                known.add(key)
                bucket.append(word)
    return by_level


def build_writing(tests: list[dict]) -> list[dict]:
    pool = content_words(tests)
    out: list[dict] = []
    for idx, test in enumerate(tests):
        level = test["level"]
        templates = WRITING_TEMPLATES[level]
        prompt = templates[idx % len(templates)].format(title=test["title"])
        required: list[str] = []
        for q in test["questions"]:
            word = q["answer"].strip()
            if (
                len(word) >= 4
                and word.lower() not in STOPWORDS
                and re.fullmatch(r"[A-Za-zÄÖÜäöüß][A-Za-zÄÖÜäöüß-]*", word)
                and word.lower() not in {w.lower() for w in required}
            ):
                required.append(word)
            if len(required) >= 8:
                break
        for word in pool.get(level, []):
            if len(required) >= 8:
                break
            if word.lower() not in {w.lower() for w in required}:
                required.append(word)
        if required:
            prompt += (
                " Verwenden Sie mindestens 5 der folgenden Wörter: "
                + ", ".join(required[:8])
                + "."
            )
        out.append(
            {
                "id": f"de-w-{idx + 1:03d}",
                "level": level,
                "topic": test["title"],
                "prompt": prompt,
                "requiredWords": required[:8],
                "minWords": MIN_WORDS[level],
            }
        )
    return out


def extract_vocab_words(lesson: dict) -> list[str]:
    """Extract unique German practice words from a course lesson's vocabulary table."""
    ignored = STOPWORDS | {"akk", "dat", "gen", "pl", "bzw", "usw", "ca"}
    words: list[str] = []
    seen: set[str] = set()
    for item in lesson.get("vocab") or []:
        raw = item.get("de", "")
        for token in re.findall(r"[A-Za-zÄÖÜäöüß][A-Za-zÄÖÜäöüß-]*", raw):
            key = token.lower()
            if len(token) < 4 or key in ignored or key in seen:
                continue
            seen.add(key)
            words.append(token)
    return words


def build_course_writing(course: dict) -> list[dict]:
    """Build extra writing prompts directly from the Deutsch-B1-B2-Plan lessons."""
    out: list[dict] = []
    for lesson in course.get("lessons") or []:
        level = lesson.get("block", "B1")
        templates = WRITING_TEMPLATES[level]
        topic = lesson.get("title", "").strip()
        words = extract_vocab_words(lesson)
        if not topic or len(words) < 5:
            continue
        for slot, template in enumerate(templates):
            offset = slot * 8
            if offset + 8 > len(words):
                offset = 0
            required = words[offset : offset + 8]
            prompt = template.format(title=topic)
            prompt += (
                " Verwenden Sie mindestens 5 der folgenden Wörter: "
                + ", ".join(required)
                + "."
            )
            out.append(
                {
                    "id": f"de-w-plan-{lesson['number']:02d}-{slot + 1}",
                    "level": level,
                    "topic": topic,
                    "prompt": prompt,
                    "requiredWords": required,
                    "minWords": MIN_WORDS[level],
                }
            )
    return out


def build_speaking(tests: list[dict], course: dict) -> list[dict]:
    out: list[dict] = []
    for lesson in course["lessons"]:
        level = lesson["block"]
        speaking = lesson.get("speaking") or {}
        phrases = [p for p in speaking.get("phrases", []) if p.strip()]
        tips = [t for t in speaking.get("tips", []) if t.strip()]
        for task in speaking.get("tasks", []):
            title = task.get("title", "").strip()
            text = task.get("text", "").strip()
            if not title or not text or not phrases:
                continue
            out.append(
                {
                    "id": f"de-s-l{lesson['number']:02d}-{len(out) + 1:03d}",
                    "level": level,
                    "title": title,
                    "text": text,
                    "phrases": phrases[:7],
                    "tips": tips,
                }
            )
    for idx, test in enumerate(tests):
        level = test["level"]
        phrases = SPEAKING_PHRASE_SETS[idx % len(SPEAKING_PHRASE_SETS)]
        out.append(
            {
                "id": f"de-s-t{idx + 1:03d}",
                "level": level,
                "title": f"Sprechen: {test['title']}",
                "text": (
                    "Sprechen Sie 2–3 Minuten über das Thema „"
                    + test["title"]
                    + "“. Beantworten Sie dabei drei Fragen: Was ist Ihnen an diesem Thema wichtig? "
                    "Welche Erfahrungen haben Sie damit gemacht? Was sollte sich Ihrer Meinung nach ändern?"
                ),
                "phrases": list(phrases),
                "tips": [
                    "Sprechen Sie in vollständigen Sätzen.",
                    "Benutzen Sie Konnektoren und konkrete Beispiele.",
                    "Achten Sie auf die Aussprache der Endungen.",
                ],
            }
        )
    return out


def build_listening(course: dict) -> list[dict]:
    out: list[dict] = []
    for lesson in course["lessons"]:
        listening = lesson.get("listening") or {}
        questions = [
            {"prompt": q.get("prompt", ""), "answer": q.get("answer", "")}
            for q in listening.get("questions", [])
        ]
        for prompt, answer in EXTRA_LISTENING.get(lesson["id"], []):
            questions.append({"prompt": prompt, "answer": answer})
        if not questions:
            continue
        out.append(
            {
                "id": f"de-l-{lesson['number']:02d}",
                "level": lesson["block"],
                "title": listening.get("title", lesson["title"]),
                "instructions": listening.get("instructions", ""),
                "audio": listening.get("audio", ""),
                "questions": questions[:8],
            }
        )
    return out


def main() -> None:
    markdown = TEST_SOURCE.read_text(encoding="utf-8")
    course = json.loads(COURSE_JSON.read_text(encoding="utf-8"))
    tests = parse_tests(markdown)
    bank = {
        "version": 1,
        "source": (
            "content/Aufnahmetest-Studienkolleg-100-Tests.md + "
            "content/Deutsch-B1-B2-Plan.md (course_de_b1_b2.json)"
        ),
        "reading": tests,
        "writing": build_writing(tests) + build_course_writing(course),
        "speaking": build_speaking(tests, course),
        "listening": build_listening(course),
    }
    OUT_JSON.parent.mkdir(parents=True, exist_ok=True)
    OUT_JSON.write_text(
        json.dumps(bank, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n"
    )
    total_gaps = sum(len(t["questions"]) for t in tests)
    print(
        f"OK reading={len(tests)} gaps={total_gaps} writing={len(bank['writing'])} "
        f"speaking={len(bank['speaking'])} listening={len(bank['listening'])} "
        f"bytes={OUT_JSON.stat().st_size}"
    )


if __name__ == "__main__":
    main()
