#!/usr/bin/env python3
"""Rebuilds the curated 160-word English and German active-recall packs.

The original 52 words per pack are kept verbatim (including order, IDs, examples,
error tags and daily-plan references). 108 level-appropriate B1->B2 / IELTS words
are appended per pack, giving 160 words = eight Anki-style batches of 20.
Spell-activator tags are balanced across the 13 Iron's Spells tag pools.
"""

from __future__ import annotations

import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PACKS = ROOT / "src/main/resources/assets/spelllearn/learning/packs.json"
TAGS = [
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
BATCH_SIZE = 20

EN_NEW = [
    ("abundant", "обильный / в изобилии", "The region has abundant natural resources."),
    ("acquire", "приобретать", "Children acquire language quickly."),
    ("adequate", "достаточный", "The budget is adequate for the project."),
    ("advocate", "защищать / сторонник", "Many experts advocate stricter safety rules."),
    ("allocate", "распределять", "The council will allocate more funds to schools."),
    ("ambiguous", "двусмысленный", "The wording of the question is ambiguous."),
    ("anticipate", "предвидеть / ожидать", "We anticipate a rise in demand next year."),
    ("apparent", "кажущийся / явный", "It soon became apparent that the plan had failed."),
    ("arbitrary", "произвольный", "The rule seemed arbitrary and unfair."),
    ("assess", "оценивать (проверять знания)", "Teachers assess progress through regular tests."),
    ("assumption", "предположение", "The argument rests on a false assumption."),
    ("attain", "добиваться (усилием)", "She worked hard to attain a high score."),
    ("attribute", "приписывать / связывать", "Researchers attribute the decline to poor diet."),
    ("bias", "предвзятость", "A good judge must avoid personal bias."),
    ("capacity", "вместимость / способность", "The stadium has a capacity of fifty thousand people."),
    ("clarify", "прояснять", "Please clarify your main point in the introduction."),
    ("coherent", "связный", "A coherent essay needs clear transitions."),
    ("coincide", "совпадать", "The festival will coincide with the school holidays."),
    ("collaborate", "сотрудничать", "Scientists from several countries collaborate on the project."),
    ("compelling", "убедительный", "The report presents compelling evidence for change."),
    ("compensate", "компенсировать", "The company will compensate customers for the delay."),
    ("competent", "компетентный", "She is a competent and reliable manager."),
    ("complement", "дополнять", "The new library will complement the existing facilities."),
    ("comprehensive", "всеобъемлющий", "The survey provides a comprehensive overview of the issue."),
    ("compromise", "компромисс", "Both sides reached a reasonable compromise."),
    ("conceive", "представлять / задумывать", "It is hard to conceive a world without electricity."),
    ("concurrent", "одновременный", "The study examined concurrent trends in five countries."),
    ("conduct", "проводить", "Researchers will conduct interviews with local residents."),
    ("confine", "ограничивать", "Please confine your answer to the question asked."),
    ("conform", "соответствовать", "All new buildings must conform to safety standards."),
    ("consensus", "консенсус / общее согласие", "There is broad consensus among scientists on this issue."),
    ("considerable", "значительный", "The project requires a considerable amount of time."),
    ("consistent", "последовательный", "His performance has been consistent throughout the season."),
    ("constitute", "составлять", "Women constitute nearly half of the workforce."),
    ("constrain", "сдерживать / ограничивать", "Limited funding may constrain further research."),
    ("consume", "потреблять", "Modern households consume more energy than before."),
    ("contemporary", "современный", "The museum displays both classical and contemporary art."),
    ("contradict", "противоречить", "The new data contradict the earlier findings."),
    ("controversial", "спорный", "The proposal proved highly controversial."),
    ("conventional", "обычный / традиционный", "Conventional farming methods use large amounts of water."),
    ("convert", "превращать / переоборудовать", "They plan to convert the old factory into apartments."),
    ("convey", "передавать", "The graph conveys a clear message about inequality."),
    ("crucial", "ключевой / важнейший", "Early education is crucial for future success."),
    ("cumulative", "совокупный", "The cumulative effect of small savings can be surprising."),
    ("decline", "снижаться / спад", "Sales began to decline after the summer."),
    ("dedicate", "посвящать", "She decided to dedicate her career to medicine."),
    ("deficit", "дефицит", "The country faces a growing trade deficit."),
    ("define", "определять", "It is important to define the terms clearly."),
    ("deliberate", "преднамеренный / обдуманный", "The change was a deliberate attempt to save money."),
    ("demonstrate", "демонстрировать / доказывать", "The results demonstrate the benefits of regular exercise."),
    ("denote", "обозначать", "In this chart, red denotes a decrease."),
    ("derive", "получать / происходить", "Many English words derive from Latin."),
    ("diminish", "уменьшаться", "The importance of print media continues to diminish."),
    ("discriminate", "различать / дискриминировать", "The law forbids employers to discriminate by age."),
    ("dismiss", "отвергать / увольнять", "We should not dismiss the idea without discussion."),
    ("displace", "вытеснять / перемещать", "Automation could displace many low-skilled workers."),
    ("distinct", "отдельный / чёткий", "There are two distinct groups in the survey."),
    ("distort", "искажать", "Poor statistics can distort the true picture."),
    ("diverse", "разнообразный", "The city has a diverse population."),
    ("dominate", "доминировать", "A few large firms dominate the market."),
    ("drastic", "радикальный / резкий", "The government introduced drastic cuts in spending."),
    ("duration", "продолжительность", "Participants were asked about the duration of their commute."),
    ("dynamic", "динамичный", "The city has a dynamic and growing economy."),
    ("efficient", "эффективный", "Public transport is a more efficient way to move people."),
    ("elaborate", "подробно объяснять", "Could you elaborate on your second point?"),
    ("eliminate", "устранять", "The new system will eliminate unnecessary paperwork."),
    ("emerge", "возникать / появляться", "New patterns emerged from the data."),
    ("empirical", "эмпирический", "The theory needs stronger empirical support."),
    ("enable", "давать возможность", "Online tools enable students to study at home."),
    ("encounter", "сталкиваться / встречать", "Travellers may encounter delays during the holiday."),
    ("endorse", "одобрять / поддерживать", "Several experts endorsed the new policy."),
    ("enhance", "улучшать / усиливать", "Planting trees can enhance the quality of city life."),
    ("ensure", "обеспечивать", "Regular checks ensure that the equipment is safe."),
    ("equivalent", "эквивалентный", "A degree is not always equivalent to practical experience."),
    ("establish", "устанавливать / основывать", "The study aims to establish a clear link between the two factors."),
    ("evaluate", "оценивать (эффективность)", "We need to evaluate the policy's long-term effects."),
    ("evident", "очевидный", "It is evident that the policy has helped families."),
    ("evolve", "развиваться / эволюционировать", "Languages evolve over many centuries."),
    ("exaggerate", "преувеличивать", "The media often exaggerate small risks."),
    ("exclude", "исключать", "The survey excluded people under eighteen."),
    ("exhibit", "демонстрировать / выставлять", "The gallery will exhibit works by local artists."),
    ("exploit", "использовать / эксплуатировать", "Companies should not exploit natural resources without limits."),
    ("expose", "подвергать воздействию / разоблачать", "Pollution exposes nearby residents to serious risks."),
    ("facilitate", "облегчать / способствовать", "Better roads will facilitate trade between the regions."),
    ("feasible", "осуществимый", "The plan is feasible if we have enough time."),
    ("finite", "конечный / ограниченный", "Fossil fuels are a finite resource."),
    ("flexible", "гибкий", "The course offers a flexible schedule for working adults."),
    ("fundamental", "фундаментальный", "Access to clean water is a fundamental right."),
    ("generate", "генерировать / производить", "Wind farms generate renewable electricity."),
    ("genuine", "подлинный / искренний", "She showed genuine concern for her neighbours."),
    ("hierarchy", "иерархия", "The company has a strict management hierarchy."),
    ("hypothesis", "гипотеза", "The experiment was designed to test the hypothesis."),
    ("identical", "идентичный", "The two samples were almost identical."),
    ("ideology", "идеология", "Political ideology can shape economic decisions."),
    ("illustrate", "иллюстрировать", "The example illustrates the main advantage of the system."),
    ("imply", "подразумевать", "The results imply that the policy is working."),
    ("impose", "вводить / навязывать", "The government imposed a tax on sugary drinks."),
    ("incorporate", "включать / внедрять", "The report incorporates feedback from local residents."),
    ("indicate", "указывать / показывать", "The figures indicate a steady improvement."),
    ("inevitable", "неизбежный", "Change is inevitable in a rapidly growing city."),
    ("infer", "делать вывод", "From the data we can infer a clear trend."),
    ("infrastructure", "инфраструктура", "Good transport infrastructure supports economic growth."),
    ("inherent", "неотъемлемый / присущий", "Risk is inherent in any investment."),
    ("inhibit", "сдерживать / препятствовать", "High costs can inhibit innovation."),
    ("initiate", "инициировать / запускать", "The school initiated a recycling programme."),
    ("innovate", "внедрять инновации", "Small firms must innovate to stay competitive."),
    ("integrate", "интегрировать", "The new policy aims to integrate migrants into the workforce."),
    ("justify", "оправдывать / обосновывать", "Nothing can justify such careless spending."),
]

DE_NOUNS = [
    ("der Einfluss", "влияние", "Der Einfluss sozialer Medien wächst."),
    ("die Erfahrung", "опыт", "Ich habe viel Erfahrung im Unterrichten."),
    ("die Entscheidung", "решение (выбор)", "Diese Entscheidung war schwierig."),
    ("die Möglichkeit", "возможность", "Es gibt viele Möglichkeiten, Deutsch zu üben."),
    ("die Bedeutung", "значение", "Die Bedeutung des Wortes ist klar."),
    ("die Entwicklung", "развитие", "Die Entwicklung der Stadt ist beeindruckend."),
    ("die Gesellschaft", "общество", "Die Gesellschaft verändert sich schnell."),
    ("die Gesundheit", "здоровье", "Gesundheit ist wichtiger als Geld."),
    ("die Umwelt", "окружающая среда", "Wir müssen die Umwelt schützen."),
    ("die Zukunft", "будущее", "In der Zukunft leben wir vielleicht auf dem Mars."),
    ("die Verantwortung", "ответственность", "Jeder trägt Verantwortung für sein Handeln."),
    ("die Bildung", "образование", "Bildung öffnet neue Türen."),
    ("die Wissenschaft", "наука", "Die Wissenschaft hat viele Fortschritte gemacht."),
    ("die Forschung", "исследование", "Die Forschung braucht viel Geduld."),
    ("die Technik", "техника", "Moderne Technik erleichtert unseren Alltag."),
    ("die Wirtschaft", "экономика", "Die Wirtschaft wächst langsam."),
    ("die Regierung", "правительство", "Die Regierung hat ein neues Gesetz beschlossen."),
    ("die Demokratie", "демократия", "In einer Demokratie kann jeder wählen."),
    ("die Meinung", "мнение", "Meiner Meinung nach ist das richtig."),
    ("die Diskussion", "дискуссия", "Die Diskussion dauerte eine Stunde."),
    ("die Lösung", "решение (выход из ситуации)", "Wir suchen eine Lösung für das Problem."),
    ("die Aufgabe", "задача", "Diese Aufgabe ist nicht leicht."),
    ("die Prüfung", "экзамен", "Ich habe die Prüfung bestanden."),
    ("die Fremdsprache", "иностранный язык", "Ich lerne zwei Fremdsprachen."),
    ("die Kultur", "культура", "Wir besuchen oft kulturelle Veranstaltungen."),
    ("die Tradition", "традиция", "Diese Tradition gibt es seit Jahrhunderten."),
    ("die Gewohnheit", "привычка", "Eine gesunde Gewohnheit braucht Zeit."),
    ("die Erinnerung", "воспоминание", "Ich habe schöne Erinnerungen an meine Kindheit."),
    ("der Vorteil", "преимущество", "Ein Vorteil ist die kurze Entfernung."),
    ("der Nachteil", "недостаток", "Der Nachteil ist der hohe Preis."),
    ("der Grund", "причина / основание", "Nennen Sie mir bitte den Grund dafür."),
    ("die Ursache", "причина (источник)", "Die Ursache des Problems liegt im Verkehr."),
    ("die Folge", "последствие", "Die Folgen des Klimawandels sind sichtbar."),
    ("die Wirkung", "действие / эффект", "Die Medizin hat eine starke Wirkung."),
    ("das Ziel", "цель", "Mein Ziel ist es, B2 zu erreichen."),
    ("der Plan", "план", "Wir haben einen guten Plan."),
    ("die Idee", "идея", "Das ist eine interessante Idee."),
    ("die Chance", "шанс", "Nutze deine Chance!"),
    ("die Gefahr", "опасность", "Rauchen ist eine Gefahr für die Gesundheit."),
    ("das Risiko", "риск", "Jede Investition birgt ein Risiko."),
    ("die Sicherheit", "безопасность", "Die Sicherheit steht an erster Stelle."),
    ("der Respekt", "уважение", "Wir sollten Respekt vor anderen zeigen."),
    ("das Vertrauen", "доверие", "Vertrauen muss man aufbauen."),
    ("die Freundschaft", "дружба", "Eine gute Freundschaft hält lange."),
    ("der Nachbar", "сосед", "Mein Nachbar hilft mir oft."),
    ("die Bewegung", "движение", "Bewegung an der frischen Luft ist gesund."),
    ("die Ernährung", "питание", "Eine gesunde Ernährung ist wichtig."),
    ("die Krankheit", "болезнь", "Die Krankheit dauerte zwei Wochen."),
    ("die Behandlung", "лечение", "Die Behandlung war erfolgreich."),
    ("der Stress", "стресс", "Zu viel Stress schadet dem Körper."),
    ("die Reise", "путешествие", "Die Reise nach Berlin war schön."),
    ("der Urlaub", "отпуск", "Wir fahren im Urlaub an die Ostsee."),
    ("die Unterkunft", "жильё", "Die Unterkunft war sauber und günstig."),
    ("die Landschaft", "пейзаж", "Die Landschaft ist im Herbst besonders schön."),
    ("der Klimawandel", "изменение климата", "Der Klimawandel ist eine globale Herausforderung."),
    ("die Energie", "энергия", "Erneuerbare Energie wird immer wichtiger."),
    ("der Verkehr", "транспорт / движение", "Der Verkehr in der Stadt ist laut."),
    ("die Technologie", "технология", "Neue Technologien verändern die Arbeitswelt."),
    ("die Digitalisierung", "цифровизация", "Die Digitalisierung schreitet schnell voran."),
    ("der Arbeitsplatz", "рабочее место", "Mein Arbeitsplatz ist nah am Zentrum."),
    ("die Bewerbung", "заявление / резюме", "Ich habe meine Bewerbung abgeschickt."),
    ("das Vorstellungsgespräch", "собеседование", "Das Vorstellungsgespräch war erfolgreich."),
    ("der Arbeitgeber", "работодатель", "Der Arbeitgeber bietet flexible Arbeitszeiten."),
    ("die Karriere", "карьера", "Sie macht eine steile Karriere."),
    ("das Gehalt", "зарплата", "Das Gehalt ist angemessen."),
    ("die Stelle", "должность / место", "Er bewirbt sich um eine neue Stelle."),
    ("die Ausbildung", "обучение / профподготовка", "Die Ausbildung dauert drei Jahre."),
    ("das Studium", "учёба в вузе", "Mein Studium beginnt im September."),
    ("die Universität", "университет", "Die Universität ist international bekannt."),
    ("die Fähigkeit", "способность", "Er hat die Fähigkeit, schnell zu lernen."),
]

DE_VERBS = [
    ("beeinflussen", "влиять", "Soziale Medien beeinflussen unsere Meinung."),
    ("entwickeln", "развивать", "Das Unternehmen entwickelt neue Produkte."),
    ("entscheiden", "решать (принимать решение)", "Wir müssen heute entscheiden."),
    ("erlauben", "разрешать", "Meine Eltern erlauben mir die Reise."),
    ("verbieten", "запрещать", "Die Regierung will Plastik verbieten."),
    ("vergleichen", "сравнивать", "Vergleiche die beiden Angebote!"),
    ("beschreiben", "описывать", "Können Sie das Bild beschreiben?"),
    ("erklären", "объяснять", "Der Lehrer erklärt die Grammatik."),
    ("behaupten", "утверждать", "Er behauptet, dass das stimmt."),
    ("bestätigen", "подтверждать", "Bitte bestätigen Sie die Buchung."),
    ("ablehnen", "отклонять", "Sie hat das Angebot abgelehnt."),
    ("unterstützen", "поддерживать", "Freunde unterstützen einander."),
    ("fördern", "поддерживать / продвигать", "Die Regierung fördert erneuerbare Energien."),
    ("verhindern", "предотвращать", "Regeln können Unfälle verhindern."),
    ("verbessern", "улучшать", "Ich möchte mein Deutsch verbessern."),
    ("verändern", "изменять", "Die Digitalisierung verändert die Arbeitswelt."),
    ("lösen", "решать (задачу/проблему)", "Wir müssen das Problem schnell lösen."),
    ("vermeiden", "избегать", "Man sollte Fehler vermeiden."),
]

DE_ADJ = [
    ("nachhaltig", "устойчивый", "Nachhaltige Entwicklung ist unser Ziel."),
    ("umweltfreundlich", "экологичный", "Öffentliche Verkehrsmittel sind umweltfreundlich."),
    ("zuverlässig", "надёжный", "Mein Computer ist sehr zuverlässig."),
    ("pünktlich", "пунктуальный", "Deutsche Züge sind meistens pünktlich."),
    ("fleißig", "трудолюбивый", "Sie ist eine fleißige Studentin."),
    ("ehrlich", "честный", "Sei bitte ehrlich zu mir."),
    ("höflich", "вежливый", "Der Verkäufer war sehr höflich."),
    ("hilfsbereit", "готовый помочь", "Unsere Nachbarn sind hilfsbereit."),
    ("geduldig", "терпеливый", "Lehrer müssen geduldig sein."),
    ("neugierig", "любознательный", "Kinder sind von Natur aus neugierig."),
    ("selbstständig", "самостоятельный", "Sie arbeitet selbstständig."),
    ("verantwortlich", "ответственный", "Wir sind für die Umwelt verantwortlich."),
    ("erfolgreich", "успешный", "Sie hat die Prüfung erfolgreich bestanden."),
    ("deutlich", "ясный / заметный", "Der Unterschied ist deutlich zu sehen."),
    ("ähnlich", "похожий", "Die beiden Ideen sind ähnlich."),
    ("unterschiedlich", "разный", "Die Meinungen sind sehr unterschiedlich."),
    ("wesentlich", "существенный", "Das ist ein wesentlicher Punkt."),
    ("außerdem", "кроме того", "Außerdem ist der Eintritt frei."),
    ("trotzdem", "несмотря на это", "Es war kalt, trotzdem sind wir spazieren gegangen."),
    ("deshalb", "поэтому", "Ich bin müde, deshalb gehe ich früh ins Bett."),
]

assert len(EN_NEW) == 108, len(EN_NEW)
assert len(DE_NOUNS) + len(DE_VERBS) + len(DE_ADJ) == 108, (
    len(DE_NOUNS), len(DE_VERBS), len(DE_ADJ)
)
DE_NEW = DE_NOUNS + DE_VERBS + DE_ADJ


def word_entry(prefix: str, index: int, row: tuple[str, str, str], tag: str) -> dict:
    word, prompt, example = row
    return {
        "id": f"{prefix}-{index:02d}",
        "word": word,
        "prompt": prompt,
        "example": example,
        "spell": tag,
    }


def expand_track(track: dict, new_rows: list[tuple[str, str, str]]) -> None:
    prefix = track["id"]
    existing = list(track["words"])
    base_count = 52
    assert len(existing) >= base_count, (prefix, len(existing))
    words = existing[:base_count]
    assert words[0]["id"] == f"{prefix}-01" and words[-1]["id"] == f"{prefix}-52", prefix
    assert len(new_rows) == 108
    seen_words = {w["word"].strip().lower() for w in words}
    seen_ids = {w["id"] for w in words}
    for offset, row in enumerate(new_rows):
        index = base_count + offset + 1
        tag = TAGS[offset % len(TAGS)]
        entry = word_entry(prefix, index, row, tag)
        key = entry["word"].strip().lower()
        assert key not in seen_words, (prefix, key)
        assert entry["id"] not in seen_ids
        seen_words.add(key)
        seen_ids.add(entry["id"])
        words.append(entry)
    track["words"] = words
    counts = {tag: sum(1 for w in words if w.get("spell") == tag) for tag in TAGS}
    assert max(counts.values()) - min(counts.values()) <= 1, (prefix, counts)
    assert len(words) == 160 and len(words) % BATCH_SIZE == 0, (prefix, len(words))


def main() -> int:
    data = json.loads(PACKS.read_text(encoding="utf-8"))
    by_id = {t["id"]: t for t in data["tracks"]}
    expand_track(by_id["en"], EN_NEW)
    expand_track(by_id["de"], DE_NEW)
    PACKS.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    for track in data["tracks"]:
        counts = {tag: sum(1 for w in track["words"] if w.get("spell") == tag) for tag in TAGS}
        print(track["id"], len(track["words"]), "words; tags", counts)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
