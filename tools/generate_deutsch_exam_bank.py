#!/usr/bin/env python3
"""Generate the ordered, lesson-indexed German exam bank for SpellLearn.

Sources:
  content/Aufnahmetest-Studienkolleg-100-Tests.md  (100 reading/grammar tests, 1071 gaps)
  content/Deutsch-B1-B2-Plan.md                    (course plan -> course_de_b1_b2.json)

Output:
  src/main/resources/assets/spelllearn/deutsch/deutsch_exam_bank.json

Every generated task carries the course lesson id it belongs to.  The server
only selects tasks for lessons that the player has already learned, so the
lesson id is part of the curriculum invariant, not just metadata.
"""
from __future__ import annotations

import json
import random
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TEST_SOURCE = ROOT / "content" / "Aufnahmetest-Studienkolleg-100-Tests.md"
COURSE_JSON = ROOT / "src/main/resources/assets/spelllearn/learning/course_de_b1_b2.json"
OUT_JSON = ROOT / "src/main/resources/assets/spelllearn/deutsch/deutsch_exam_bank.json"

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
    "während", "wegen", "trotz", "statt", "pro", "je", "etwa", "circa", "mehr",
    "viele", "vielen", "alle", "allen", "andere", "anderen", "andererseits",
    "einerseits", "zum", "beispiel", "thema", "text", "frage", "fragen",
}

# Extra topic anchors for assigning Studienkolleg texts to the closest course lesson.
LESSON_KEYWORDS: dict[str, list[str]] = {
    "de-b1-01": ["zeit", "zeitvertreib", "freizeit", "museum", "ausstellung", "pünktlich",
                 "verspätung", "termin", "verabredung", "tagesablauf", "uhr", "samstag",
                 "wochenende", "alltag", "hobby", "kunst", "gemälde", "führung", "besuch"],
    "de-b1-02": ["arbeit", "beruf", "büro", "firma", "chef", "kollege", "kollegen", "bewerbung",
                 "lebenslauf", "vorstellungsgespräch", "vertrag", "gehalt", "stelle", "job",
                 "arbeitsplatz", "feierabend", "meeting", "unterlagen"],
    "de-b1-03": ["medien", "fernsehen", "nachrichten", "zeitung", "internet", "soziale",
                 "social", "medien", "werbung", "sendung", "dokumentation", "podcast",
                 "online", "digital", "presse", "interview", "kommunikation"],
    "de-b1-04": ["werbung", "konsum", "kaufen", "einkaufen", "geschäft", "supermarkt", "ware",
                 "produkt", "preis", "angebot", "rabatt", "reklamation", "verbraucher",
                 "bestellung", "lieferung", "rechnung", "garantie", "paket"],
    "de-b1-05": ["lernen", "kurs", "schule", "studium", "student", "universität", "prüfung",
                 "note", "unterricht", "lehrer", "sprache", "grammatik", "wortschatz",
                 "üben", "aufgabe", "hausaufgabe", "kursbuch", "anmeldung"],
    "de-b1-06": ["verkehr", "mobilität", "zug", "bahn", "bus", "fahrrad", "auto", "reise",
                 "reisen", "flugzeug", "bahnhof", "haltestelle", "fahrplan", "verspätung",
                 "ticket", "fahren", "fahrer", "straße", "umsteigen"],
    "de-b1-07": ["gefühl", "gefühle", "eigenschaft", "charakter", "freund", "freundschaft",
                 "liebe", "angst", "ärger", "stress", "glücklich", "traurig", "hilfe",
                 "konflikt", "geduld", "vertrauen", "ehrlich", "hilfsbereit"],
    "de-b1-08": ["essen", "trinken", "restaurant", "küche", "gericht", "speise", "menü",
                 "bestellen", "kellner", "rezept", "kochen", "lebensmittel", "ernährung",
                 "gesund", "frühstück", "mittagessen", "abendessen", "getränk"],
    "de-b2-09": ["heimat", "integration", "migration", "migrant", "ausländer", "herkunft",
                 "kultur", "kulturen", "zuwanderung", "einwanderung", "flucht", "flüchtling",
                 "sprache", "identität", "wurzeln", "zweisprachig", "gesellschaft"],
    "de-b2-10": ["kommunikation", "gespräch", "sprechen", "smalltalk", "dialog", "diskussion",
                 "meinung", "frage", "antwort", "höflich", "höflichkeit", "missverständnis",
                 "telefon", "telefonat", "kontakt", "beziehung", "konflikt", "streit"],
    "de-b2-11": ["arbeit", "beruf", "karriere", "arbeitsmarkt", "bewerbung", "vorgesetzte",
                 "angestellte", "arbeitszeit", "homeoffice", "team", "teamarbeit", "projekt",
                 "fortbildung", "weiterbildung", "kündigung", "arbeitslos", "rente",
                 "work", "leben"],
    "de-b2-12": ["wohnen", "wohnung", "zusammenleben", "nachbarschaft", "nachbar", "familie",
                 "generation", "demografie", "demografisch", "miete", "mietwohnung",
                 "haus", "stadt", "stadtteil", "gemeinschaft", "café", "begegnung"],
    "de-b2-13": ["wissenschaft", "forschung", "wissen", "studium", "studienabbruch",
                 "bildung", "bildungssystem", "schule", "universität", "bibliothek",
                 "theorie", "methode", "erfindung", "technik", "digitalisierung", "lernen"],
    "de-b2-14": ["gesundheit", "fit", "fitness", "sport", "bewegung", "krank", "krankheit",
                 "arzt", "praxis", "therapie", "prävention", "schlaf", "stress", "unfall",
                 "medizin", "behandlung", "klinik", "körper"],
    "de-b2-15": ["kultur", "kunst", "musik", "literatur", "theater", "film", "fest", "feste",
                 "tradition", "traditionen", "feiertag", "ausstellung", "konzert", "museum",
                 "geschichte", "erbe", "kulturwelt", "brauchtum", "sprache"],
    "de-b2-16": ["geschichte", "historisch", "vergangenheit", "krieg", "mauer", "wende",
                 "wiedervereinigung", "grenze", "erinnerung", "denkmal", "bibliothek",
                 "erfindung", "jahrhundert", "damals", "politisch", "gesellschaft"],
    "de-b2-17": ["gefühl", "musik", "lied", "lieder", "singen", "ohrwurm", "psychologie",
                 "emotion", "stimmung", "freundschaft", "liebe", "einsamkeit", "ängste",
                 "gehirn", "hormon", "glück", "trauer", "beziehung"],
    "de-b2-18": ["zukunft", "technik", "technologie", "roboter", "künstliche", "intelligenz",
                 "digital", "digitalisierung", "innovation", "energie", "klima", "umwelt",
                 "veränderung", "prognose", "entwicklung", "fortschritt", "arbeit"],
    "de-c1-19": ["modern", "modernes", "leben", "alltag", "smartphone", "handy", "digital",
                 "digitalisierung", "internet", "online", "medien", "konsum", "werbung",
                 "verbraucher", "gesundheit", "stress", "gesellschaft", "technik",
                 "kommunikation", "soziale"],
    "de-c1-20": ["finanzen", "geld", "bank", "konto", "überweisung", "sepa", "iban", "bic",
                 "kredit", "zinsen", "sparen", "haushalt", "ausgaben", "einkommen", "steuer",
                 "versicherung", "bezahlen", "rechnung", "finanziell", "wirtschaft"],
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


def tokenize(text: str) -> list[str]:
    if not text:
        return []
    return re.findall(r"[a-zäöüß]+", text.lower())


def content_tokens(text: str) -> set[str]:
    return {t for t in tokenize(text) if len(t) >= 4 and t not in STOPWORDS}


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


# ---------------------------------------------------------------------------
# Lesson mapping for Studienkolleg tests
# ---------------------------------------------------------------------------

def lesson_profile(lesson: dict) -> tuple[set[str], set[str]]:
    """Return (strong_topic_tokens, general_tokens) for a course lesson."""
    chunks: list[str] = [lesson.get("title", ""), lesson.get("overview", "")]
    chunks.extend(lesson.get("goals", []))
    chunks.append(lesson.get("ruTitle", ""))
    for item in lesson.get("vocab", []):
        chunks.append(item.get("de", ""))
        chunks.append(item.get("example", ""))
    for section in lesson.get("sections", []):
        if "Упражн" in section.get("title", "") or "Ключи" in section.get("title", ""):
            continue
        chunks.extend(section.get("lines", []))
    listening = lesson.get("listening") or {}
    chunks.extend(t.get("text", "") for t in listening.get("transcript", []))
    speaking = lesson.get("speaking") or {}
    chunks.extend(t.get("text", "") for t in speaking.get("tasks", []))
    strong = set(LESSON_KEYWORDS.get(lesson["id"], []))
    general = content_tokens(" ".join(chunks))
    return strong, general


def map_tests_to_lessons(tests: list[dict], course: dict) -> dict[str, str]:
    lessons = course["lessons"]
    profiles = {l["id"]: lesson_profile(l) for l in lessons}
    index_of = {l["id"]: i for i, l in enumerate(lessons)}
    out: dict[str, str] = {}

    def allowed(level: str) -> list[dict]:
        if level in ("A2", "B1"):
            return lessons[0:8]
        if level == "B1+":
            return lessons[0:18]
        if level == "B2":
            return lessons[8:18]
        if level == "C1":
            return lessons[11:20]
        return lessons

    for test in tests:
        title_tokens = content_tokens(test["title"])
        body_tokens = content_tokens(test["text"])
        answer_tokens = content_tokens(
            " ".join(q.get("answer", "") + " " + q.get("wrong", "") for q in test["questions"])
        )
        scored: list[tuple[float, int, str]] = []
        for lesson in allowed(test["level"]):
            strong, general = profiles[lesson["id"]]
            score = 0.0
            score += 5.0 * len(title_tokens & strong)
            score += 3.0 * len(title_tokens & general)
            score += 2.0 * len(body_tokens & strong)
            score += 1.0 * len(answer_tokens & strong)
            score += 0.5 * len(body_tokens & general)
            scored.append((score, -index_of[lesson["id"]], lesson["id"]))
        scored.sort(reverse=True)
        best_score, _, best_id = scored[0]
        if best_score <= 0.0:
            # Deterministic fallback to a lesson of the same block.
            pool = allowed(test["level"])
            best_id = pool[(len(out) // 2) % len(pool)]["id"]
        out[test["id"]] = best_id
    return out


# ---------------------------------------------------------------------------
# Reading
# ---------------------------------------------------------------------------

def build_lesson_reading(course: dict) -> tuple[list[dict], int]:
    out: list[dict] = []
    statements_total = 0
    for lesson in course["lessons"]:
        ex = next(s for s in lesson["sections"] if "Упражн" in s["title"])
        key = next(s for s in lesson["sections"] if "Ключи" in s["title"])
        lines = ex["lines"]
        a_start = next(i for i, x in enumerate(lines) if x.strip().startswith("▸ A."))
        a1 = next(i for i, x in enumerate(lines) if i > a_start and re.match(r"\s*A1\.", x))
        b_start = next((i for i, x in enumerate(lines) if i > a1 and x.strip().startswith("▸ B.")), len(lines))
        a2 = next((i for i, x in enumerate(lines) if a1 < i < b_start and re.match(r"\s*A2\.", x)), None)
        # Reading text: drop the generic Russian instruction line and the A1 heading block.
        text_lines = []
        for x in lines[a_start + 1 : a1]:
            s = x.strip()
            if not s:
                continue
            if s.startswith("Прочитайте текст"):
                continue
            text_lines.append(s)
        statements: list[tuple[int, str]] = []
        for x in lines[a1 + 1 : (a2 if a2 is not None else b_start)]:
            m = re.match(r"\s*(\d+)\.\s*(.+)", x)
            if m:
                statements.append((int(m.group(1)), m.group(2).strip()))
        key_lines: list[str] = []
        collecting = False
        for x in key["lines"]:
            s = x.strip()
            if re.match(r"A1\b", s):
                collecting = True
            elif collecting and re.match(r"^(A2|B1|C1|C2|C3|C4|C5|D\.?|E\.?)\b", s):
                collecting = False
            if collecting and s:
                key_lines.append(s)
        key_text = " ".join(key_lines)
        keymap: dict[int, tuple[str, str]] = {}
        for m in re.finditer(r"(\d+)\s+(richtig|falsch)(?:\s*\(([^)]*)\))?", key_text, re.I):
            n = int(m.group(1))
            if n not in keymap:
                keymap[n] = (m.group(2).lower(), (m.group(3) or "").strip())
        if len(statements) < 4 or any(n not in keymap for n, _ in statements):
            raise ValueError(f"lesson {lesson['id']}: could not parse A1 Richtig/Falsch key")
        questions = []
        for n, statement in statements:
            word, detail = keymap[n]
            correct = word == "richtig"
            explanation = "Schlüssel: " + word + ((" — " + detail) if detail else "")
            questions.append(
                {
                    "number": n,
                    "prompt": statement,
                    "answer": "Richtig" if correct else "Falsch",
                    "wrong": "Falsch" if correct else "Richtig",
                    "options": ["Richtig", "Falsch"],
                    "correctIndex": 0 if correct else 1,
                    "explanation": explanation,
                }
            )
        statements_total += len(questions)
        out.append(
            {
                "id": f"de-r-lesson-{lesson['number']:02d}",
                "lessonId": lesson["id"],
                "level": lesson["block"],
                "title": lesson["title"],
                "format": "Leseverstehen (Richtig / Falsch)",
                "instructions": "Lesen Sie den Text und entscheiden Sie bei jeder Aussage: Richtig oder Falsch?",
                "text": "\n\n".join(text_lines),
                "kind": "truefalse",
                "questions": questions,
            }
        )
    return out, statements_total


def option_pool_for_level(level: str, tests: list[dict]) -> list[str]:
    pool: list[str] = []
    seen: set[str] = set()
    for test in tests:
        lvl = test["level"]
        compatible = lvl == level or (level == "B1+" and lvl in ("B1", "B2"))
        if not compatible:
            continue
        for q in test["questions"]:
            word = q["answer"].strip()
            if word and word.lower() not in seen:
                seen.add(word.lower())
                pool.append(word)
    if not pool:
        for test in tests:
            for q in test["questions"]:
                word = q["answer"].strip()
                if word and word.lower() not in seen:
                    seen.add(word.lower())
                    pool.append(word)
    return pool


def make_options(correct: str, candidates: list[str], pool: list[str], rng: random.Random) -> tuple[list[str], int]:
    correct = correct.strip()
    decoys: list[str] = []
    seen = {correct.lower()}
    for cand in candidates:
        cand = (cand or "").strip()
        if cand and cand.lower() not in seen:
            seen.add(cand.lower())
            decoys.append(cand)
            if len(decoys) == 3:
                break
    guard = 0
    while len(decoys) < 3 and pool and guard < len(pool) * 2:
        cand = pool[rng.randrange(len(pool))].strip()
        guard += 1
        if cand and cand.lower() not in seen and len(cand) <= 28:
            seen.add(cand.lower())
            decoys.append(cand)
    # Fallback fillers for tiny/degenerate pools (still unique options).
    fillers = ["nicht", "auch", "sehr", "immer"]
    for cand in fillers:
        if len(decoys) >= 3:
            break
        if cand.lower() not in seen:
            seen.add(cand.lower())
            decoys.append(cand)
    rng.shuffle(decoys)
    pos = rng.randrange(4)
    options = decoys[:pos] + [correct] + decoys[pos:]
    return options, pos


def build_test_reading(tests: list[dict], lesson_for_test: dict[str, str]) -> list[dict]:
    out: list[dict] = []
    pools = {level: option_pool_for_level(level, tests) for level in LEVEL_ORDER}
    for test in tests:
        lesson_id = lesson_for_test[test["id"]]
        rng = random.Random(test["id"])
        same_answers = [q["answer"].strip() for q in test["questions"]]
        same_wrong = [q["wrong"].strip() for q in test["questions"] if q["wrong"].strip()]
        text_lines = test["text"].splitlines()
        questions: list[dict] = []
        for q in test["questions"]:
            correct = q["answer"].strip()
            wrong = q["wrong"].strip()
            others = [
                a for a in same_answers if a.lower() != correct.lower()
            ]
            rng.shuffle(others)
            if test["kind"] == "correction":
                cands = ([wrong] if wrong else []) + same_wrong + others
                prompt = f"Zeile {q['number']}: Wählen Sie das richtige Wort."
                for line in text_lines:
                    if re.match(rf"\s*{q['number']}\.\s+", line):
                        prompt = line.strip()
                        break
            else:
                cands = ([wrong] if wrong else []) + others
                prompt = f"Lücke ({q['number']}): Wählen Sie das passende Wort."
            options, correct_index = make_options(
                correct,
                cands,
                pools.get(test["level"], []),
                rng,
            )
            questions.append(
                {
                    "number": q["number"],
                    "prompt": prompt,
                    "answer": correct,
                    "wrong": wrong,
                    "options": options,
                    "correctIndex": correct_index,
                    "explanation": q["explanation"],
                }
            )
        out.append(
            {
                "id": test["id"],
                "lessonId": lesson_id,
                "level": test["level"],
                "title": test["title"],
                "format": test["format"],
                "instructions": test["instructions"],
                "text": test["text"],
                "kind": test["kind"],
                "questions": questions,
            }
        )
    return out


# ---------------------------------------------------------------------------
# Writing
# ---------------------------------------------------------------------------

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


def test_content_words(test: dict) -> list[str]:
    words: list[str] = []
    seen: set[str] = set()
    for q in test["questions"]:
        for raw in (q.get("answer", ""), q.get("wrong", "")):
            for token in re.findall(r"[A-Za-zÄÖÜäöüß][A-Za-zÄÖÜäöüß-]*", raw):
                key = token.lower()
                if len(token) < 4 or key in STOPWORDS or key in seen:
                    continue
                seen.add(key)
                words.append(token)
    for token in re.findall(r"[A-Za-zÄÖÜäöüß][A-Za-zÄÖÜäöüß-]*", test["title"]):
        key = token.lower()
        if len(token) >= 4 and key not in STOPWORDS and key not in seen:
            seen.add(key)
            words.append(token)
    return words


def build_test_writing(tests: list[dict], lesson_for_test: dict[str, str]) -> list[dict]:
    out: list[dict] = []
    pools: dict[str, list[str]] = {}
    for test in tests:
        lvl = test["level"]
        bucket = pools.setdefault(lvl, [])
        known = {w.lower() for w in bucket}
        for w in test_content_words(test):
            if w.lower() not in known:
                known.add(w.lower())
                bucket.append(w)
    for test in tests:
        level = test["level"]
        templates = WRITING_TEMPLATES[level]
        lesson_id = lesson_for_test[test["id"]]
        required_base = test_content_words(test)
        for word in pools.get(level, []):
            if len(required_base) >= 8:
                break
            if word.lower() not in {w.lower() for w in required_base}:
                required_base.append(word)
        required = required_base[:8]
        for slot, template in enumerate(templates):
            prompt = template.format(title=test["title"])
            if required:
                prompt += (
                    " Verwenden Sie mindestens 5 der folgenden Wörter: "
                    + ", ".join(required)
                    + "."
                )
            out.append(
                {
                    "id": f"de-w-t{test['id'].split('-')[-1]}-{slot + 1}",
                    "lessonId": lesson_id,
                    "level": level,
                    "topic": test["title"],
                    "prompt": prompt,
                    "requiredWords": required,
                    "minWords": MIN_WORDS[level],
                }
            )
    return out


def parse_course_writing_task(lesson: dict) -> tuple[str, int] | None:
    ex = next(s for s in lesson["sections"] if "Упражн" in s["title"])
    lines = ex["lines"]
    start = next((i for i, x in enumerate(lines) if x.strip().startswith("▸ D.")), None)
    if start is None:
        return None
    end = next(
        (i for i, x in enumerate(lines) if i > start and x.strip().startswith("▸ ")),
        len(lines),
    )
    chunk = [x.strip() for x in lines[start + 1 : end] if x.strip()]
    if not chunk:
        return None
    text = " ".join(chunk)
    m = re.search(r"(\d+)\s*[–-]\s*(\d+)\s*слов", text)
    min_words = int(m.group(1)) if m else 80
    min_words = max(40, min(200, min_words))
    return text, min_words


def build_course_writing(course: dict) -> list[dict]:
    out: list[dict] = []
    for lesson in course.get("lessons") or []:
        level = lesson.get("block", "B1")
        templates = WRITING_TEMPLATES.get(level, WRITING_TEMPLATES["B1"])
        topic = lesson.get("title", "").strip()
        words = extract_vocab_words(lesson)
        if not topic or len(words) < 5:
            continue
        base = f"de-w-plan-{lesson['number']:02d}"
        # Two essay / formal text prompts per lesson.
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
                    "id": f"{base}-e{slot + 1}",
                    "lessonId": lesson["id"],
                    "level": level,
                    "topic": topic,
                    "prompt": prompt,
                    "requiredWords": required,
                    "minWords": MIN_WORDS[level],
                }
            )
        # Two sentence-writing tasks per lesson.
        for slot in range(2):
            offset = (slot * 6 + 4) % max(1, len(words) - 6)
            required = words[offset : offset + 6]
            if len(required) < 3:
                required = words[:6]
            if slot == 0:
                prompt = (
                    f"Schreiben Sie 5 Sätze zum Thema „{topic}“. "
                    "Achten Sie auf die richtige Wortstellung und die Verbformen. "
                    "Verwenden Sie mindestens drei dieser Wörter: "
                    + ", ".join(required)
                    + "."
                )
            else:
                prompt = (
                    f"Schreiben Sie 4–5 Sätze über Ihre eigenen Erfahrungen zum Thema „{topic}“. "
                    "Benutzen Sie mindestens drei dieser Wörter: "
                    + ", ".join(required)
                    + "."
                )
            out.append(
                {
                    "id": f"{base}-s{slot + 1}",
                    "lessonId": lesson["id"],
                    "level": level,
                    "topic": topic,
                    "prompt": prompt,
                    "requiredWords": required,
                    "minWords": 25,
                }
            )
        parsed = parse_course_writing_task(lesson)
        if parsed is not None:
            task_text, min_words = parsed
            offset = 12 % max(1, len(words) - 6)
            required = words[offset : offset + 6]
            if len(required) < 3:
                required = words[:6]
            prompt = (
                f"Schreibaufgabe aus dem Kurs „{topic}“: {task_text}"
            )
            out.append(
                {
                    "id": f"{base}-d1",
                    "lessonId": lesson["id"],
                    "level": level,
                    "topic": topic,
                    "prompt": prompt,
                    "requiredWords": required,
                    "minWords": max(40, min_words),
                }
            )
    return out


# ---------------------------------------------------------------------------
# Speaking (free response, no phrase imitation)
# ---------------------------------------------------------------------------

def speaking_keywords(lesson: dict | None, extra: list[str] | None, offset: int = 0, limit: int = 12) -> list[str]:
    out: list[str] = []
    seen: set[str] = set()

    def add(word: str) -> None:
        word = word.strip()
        key = word.lower()
        if len(word) < 3 or key in STOPWORDS or key in seen:
            return
        if not re.fullmatch(r"[A-Za-zÄÖÜäöüß][A-Za-zÄÖÜäöüß-]*", word):
            return
        seen.add(key)
        out.append(word)

    if extra:
        for w in extra:
            add(w)
    if lesson is not None:
        words = extract_vocab_words(lesson)
        if words:
            rotated = words[offset % len(words) :] + words[: offset % len(words)]
            for w in rotated:
                add(w)
    return out[:limit]


def task_kind(title: str, text: str) -> str:
    joined = (title + " " + text).lower()
    if "dialog" in joined or "ролев" in joined or "диалог" in joined:
        return "dialogue"
    if "график" in joined or "grafik" in joined or "таблиц" in joined:
        return "chart"
    if "vortrag" in joined or "монолог" in joined or "презентац" in joined:
        return "monologue"
    return "discussion"


def build_speaking(tests: list[dict], course: dict, lesson_for_test: dict[str, str]) -> list[dict]:
    out: list[dict] = []
    lessons_by_id = {l["id"]: l for l in course["lessons"]}
    for lesson in course["lessons"]:
        level = lesson["block"]
        speaking = lesson.get("speaking") or {}
        tips = [t.strip() for t in speaking.get("tips", []) if t.strip()]
        base_tips = tips + [
            "Sprechen Sie frei und in vollständigen Sätzen; wiederholen Sie keine Musterphrasen.",
            "Nennen Sie Gründe und konkrete Beispiele.",
        ]
        tasks = [t for t in speaking.get("tasks", []) if t.get("title", "").strip() and t.get("text", "").strip()]
        for index, task in enumerate(tasks):
            title = task["title"].strip()
            text = task["text"].strip()
            kws = speaking_keywords(lesson, None, offset=index * 5, limit=12)
            out.append(
                {
                    "id": f"de-s-l{lesson['number']:02d}-{index + 1:02d}",
                    "lessonId": lesson["id"],
                    "level": level,
                    "kind": task_kind(title, text),
                    "title": title,
                    "text": text,
                    "expectedKeywords": kws,
                    "tips": base_tips[:4],
                    "minWords": 15 if task_kind(title, text) == "chart" else 20,
                }
            )
        # Two additional free-speaking tasks per lesson derived from its title/goals.
        topic = lesson["title"]
        for slot, (kind, title, text) in enumerate(
            [
                (
                    "monologue",
                    "Kurzer Vortrag",
                    f"Halten Sie einen kurzen Vortrag zum Thema „{topic}“. "
                    "Erklären Sie die wichtigsten Punkte, nennen Sie ein Beispiel aus Ihrem Alltag "
                    "und sagen Sie am Ende Ihre persönliche Meinung.",
                ),
                (
                    "discussion",
                    "Diskussion",
                    f"Diskutieren Sie mit einem Partner über das Thema „{topic}“. "
                    "Nennen Sie Ihre Meinung, bringen Sie ein Gegenargument und formulieren Sie ein Fazit.",
                ),
            ]
        ):
            out.append(
                {
                    "id": f"de-s-l{lesson['number']:02d}-extra-{slot + 1}",
                    "lessonId": lesson["id"],
                    "level": level,
                    "kind": kind,
                    "title": title,
                    "text": text,
                    "expectedKeywords": speaking_keywords(lesson, None, offset=slot * 6 + 3, limit=12),
                    "tips": base_tips[:4],
                    "minWords": 20,
                }
            )
    for test in tests:
        lesson_id = lesson_for_test[test["id"]]
        lesson = lessons_by_id[lesson_id]
        topic = test["title"]
        extra = test_content_words(test)
        kws = speaking_keywords(lesson, extra, offset=0, limit=12)
        out.append(
            {
                "id": f"de-s-t{test['id'].split('-')[-1]}",
                "lessonId": lesson_id,
                "level": test["level"],
                "kind": "monologue",
                "title": f"Sprechen: {topic}",
                "text": (
                    f"Sprechen Sie 2–3 Minuten über das Thema „{topic}“. "
                    "Gehen Sie auf drei Fragen ein: Was wissen Sie über dieses Thema? "
                    "Welche Erfahrung haben Sie damit gemacht? Was ist Ihre Meinung dazu, "
                    "und welche Folgen sehen Sie für die Gesellschaft?"
                ),
                "expectedKeywords": kws,
                "tips": [
                    "Sprechen Sie frei und in vollständigen Sätzen; wiederholen Sie keine Musterphrasen.",
                    "Geben Sie Beispiele und begründen Sie Ihre Meinung.",
                    "Achten Sie auf Konnektoren und eine klare Schlussfolgerung.",
                ],
                "minWords": 25,
            }
        )
    return out


# ---------------------------------------------------------------------------
# Listening
# ---------------------------------------------------------------------------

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
                "lessonId": lesson["id"],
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
    lesson_for_test = map_tests_to_lessons(tests, course)
    lesson_reading, tf_count = build_lesson_reading(course)
    test_reading = build_test_reading(tests, lesson_for_test)
    writing = build_test_writing(tests, lesson_for_test) + build_course_writing(course)
    speaking = build_speaking(tests, course, lesson_for_test)
    listening = build_listening(course)
    bank = {
        "version": 2,
        "source": (
            "content/Aufnahmetest-Studienkolleg-100-Tests.md + "
            "content/Deutsch-B1-B2-Plan.md (course_de_b1_b2.json)"
        ),
        "reading": lesson_reading + test_reading,
        "writing": writing,
        "speaking": speaking,
        "listening": listening,
    }
    OUT_JSON.parent.mkdir(parents=True, exist_ok=True)
    OUT_JSON.write_text(
        json.dumps(bank, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n"
    )
    gaps = sum(len(t["questions"]) for t in test_reading)
    print(
        f"OK reading_exams={len(bank['reading'])} lesson_tf={tf_count} test_questions={gaps} "
        f"writing={len(writing)} speaking={len(speaking)} listening={len(listening)} "
        f"bytes={OUT_JSON.stat().st_size}"
    )
    # Print mapping summary for review (compact).
    by_lesson: dict[str, list[str]] = {}
    for test in tests:
        by_lesson.setdefault(lesson_for_test[test["id"]], []).append(test["id"].replace("de-r-", ""))
    print("lesson->tests " + " ".join(f"{k}:{len(v)}" for k, v in sorted(by_lesson.items())))
    for test in tests:
        if test["id"] in ("de-r-001", "de-r-021", "de-r-041", "de-r-060", "de-r-086", "de-r-091", "de-r-100"):
            print(f"MAP {test['id']} {test['level']} -> {lesson_for_test[test['id']]} | {test['title']}")


if __name__ == "__main__":
    main()
