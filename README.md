# SpellLearn

[![CI](https://github.com/ArturoProfePro/SpellLearn/actions/workflows/ci.yml/badge.svg)](https://github.com/ArturoProfePro/SpellLearn/actions/workflows/ci.yml)
[![License](https://img.shields.io/badge/license-proprietary-red.svg)](LICENSE.txt)

**Учись через Minecraft.** Универсальный learning-движок для **Minecraft 1.20.1 / Forge 47.4.29**:
английский IELTS и немецкий **Deutsch B1→B2 по программе Vlad Popov**, интеграция с **Iron's Spells
'n Spellbooks**, единое дерево **Pufferfish's Skills**, квесты FTB Quests и микро-пак для друзей.

- Репозиторий: <https://github.com/ArturoProfePro/SpellLearn>
- Готовые сборки: [Releases](https://github.com/ArturoProfePro/SpellLearn/releases)
- Подробная установка: [`micro-pack/INSTALL.md`](micro-pack/INSTALL.md)
- Гайд по сборке для TLauncher: `README-TLauncher.txt` внутри TLauncher-архива

> Исходники открыты для совместной разработки и ревью. Лицензия остаётся проприетарной —
> см. [`LICENSE.txt`](LICENSE.txt) и [`THIRD_PARTY_NOTICES.txt`](THIRD_PARTY_NOTICES.txt).

## Что делает мод

При первом входе в мир игрок **навсегда** выбирает расу (экран `CHOOSE YOUR RACE`):

| Раса | Программа |
|---|---|
| **English · IELTS** (`en`) | Только английский: IELTS Academic Reading/Listening/Writing/Speaking на мобах, английские слова, ветка дерева English |
| **German · B1→B2** (`de`) | Только немецкий: программа Vlad Popov, 20 уроков, план на 24 недели, Deutsch-экзамены (Lesen/Hören/Schreiben/Sprechen), **без IELTS** |
| **Polyglot** (`both`) | Оба трека; активный трек переключается в Codex и задаёт язык боевого экзамена |

Сменить расу/программу в обычной игре нельзя (это инвариант продукта; для тестов есть
operator-only `/learn-debug race reset|set`).

### Основные механики

- **Бой = экзамен.** Ближний удар по мобу запускает экзамен выбранной расы; победа даёт прогресс,
  награды и открывает следующие tier'ы. Лук, заклинания и PvP остаются ванильными; игрок не
  бессмертен (`peacefulCombat = false`); новых мобов нет.
- **Учёба = заклинания.** Экипированная книга Iron's Spells (Curios/рука/инвентарь) даёт заклинания,
  каждое из которых привязано к слову-активатору из активного трека. Нажми `R`, произнеси слово по
  памяти — заклинание кастуется через штатный API Iron's Spells (мана/кулдаун книги учитываются),
  слово на `R` не показывается. `V` и печатный ввод (`P`) только тренируют слова и дают заряды.
- **Active Recall + Anki-батчи.** В English и German треках по **160 слов** (базовые 52 ID
  сохранены + 108 подобранных под IELTS/B1→B2 слов), разбитых на **8 батчей по 20**. Первый
  батч открыт; когда все 20 слов выучены (>=1 верный ответ), словарь обновляется — следующий
  батч из 20 слов становится доступен, а старые слова остаются в повторении. Интервалы Anki по
  дням: 1/3/6/9/12/14 дней (`nextDay`), ошибка возвращает слово на следующий день, due-повторы
  приоритетнее новых слов. Codex показывает `Batch X/8` и активные/всего слов.
- **Grimoire (`L` в Codex).** Показывает заклинания книги, уровни и динамические слова-активаторы;
  обновляется автоматически при экипировке/смене книги и при открытии Codex/Grimoire.
- **Единое дерево (`O`).** Pufferfish's Skills, категория `spelllearn`: 203 узла (English/Deutsch,
  Combat/Survival, Iron's Magic + 9 школ). Очки дают учебные действия и касты Iron's Spells.
- **Bestiary (`M` в Codex).** Все зарегистрированные мобы (ванильные и модовые): роль/threat,
  tier, `wins/required`, `left N`/`DONE`, общий счётчик `EXAMS LEFT` — сколько экзаменов осталось
  до полного mastery каждого вида. Данные только серверные (read-only).
- **Deutsch B1→B2 (Vlad Popov + Studienkolleg).** `Programm [T]`: 20 уроков, план, словарь,
  тренажёры Hören/Sprechen. Ближний удар по мобу ведёт по строгому порядку уроков: сначала
  объяснение следующей темы (экраны `DeutschLessonScreen`, урок становится `taught`), затем тест
  только по изученным урокам Lesen (клик Richtig/Falsch или выбор слова) / Hören (аудио + ответы) /
  Schreiben (предложения или эссе) / Sprechen (свободный ответ, распознавание Vosk `de`, без
  повторения фраз), затем следующий урок; после всех 20 — повторение по изученным темам.
- **Озвучка экзаменатора.** Вопросы IELTS Speaking и разбор ошибок озвучиваются через
  Google TTS (en-GB / ru; MP3 → PCM через `ffmpeg` или `mpg123`), с локальным fallback
  Piper/Flite/Narrator. Kokoro-82M удалён.
- **Экзамены IELTS.** Из офлайн-сайта Engnovate оставлены только полностью текстовые/играбельные
  тесты: Reading — **399 тестов (1197 секций, 15 960 баллов, 15 644 группы вопросов, включая 212
  checkbox-групп)**; Listening — **113 тестов (452 секции, 4520 баллов, 4312 групп, включая 165
  checkbox-групп)**. Исключены 81 Reading-тест с иллюстрациями и 177 Listening-тестов (133 с
  иллюстрациями + 44 без рабочего аудио; 56 пересечение) — в моде нет рендера картинок, поэтому
  все оставшиеся Listening-секции имеют рабочее R2-аудио, а Reading/Listening не содержат
  картинок. Групповые инструкции, таблицы/конспекты/сводки, matching headings, multi-select
  checkbox-вопросы, ответы/evidence и транскрипты сохранены. Writing (359 тем: 32 Task 1 с
  настоящими встроенными PNG-графиками и зумом по клику + 327 Task 2 всех типов), Speaking
  (586 промптов, 984 раунда, 5620 целевых слов; запись голоса, разбор, повторы, статистика
  ошибок). Контент расширен по IELTS Liz Speaking Topics 2026 и 100 Essay Questions, Engnovate
  Academic Writing Forecast Q3/Q2 2026, Writing9 и офлайн-каталогу Engnovate Reading / Listening.
  История экзаменов — `J`.
- **AI Settings (`H` / меню).** Gemini, Groq, OpenCode Go, свой OpenAI-совместимый API, прокси;
  в singleplayer ключ применяется сразу, на сервере задаётся владельцем сервера. Ключи не
  коммитятся и не пишутся в логи. Подробнее: [`docs/OPENCODE_GO.md`](docs/OPENCODE_GO.md).
- **Discord Listening Mode.** На время Listening (IELTS Listening / English, Deutsch Hören и
  тренажёр Hörverstehen) звук Discord и микрофон выключаются, а после окончания возвращается
  прежнее состояние (выключенный микрофон остаётся выключенным). Переключатель — в
  `AI Settings → Discord` (кнопка `Discord` в окне AI Settings рядом с `Премиум`) и прямо на
  экране Listening (кнопка `Discord: ON/OFF`); ключ `discord_listening_mode` в
  `config/spelllearn-client.properties` (по умолчанию включено). На Windows работает сразу; на
  Linux нужна отдельная реализация. Подробнее:
  [`docs/LISTENING_MODE.md`](docs/LISTENING_MODE.md).
- **FTB Quests (`Z`).** Глава `Learning Path` (6 авто-квестов с книгами заклинаний) и `Гайд по
  паку`; награды — нативные `item`-награды, идемпотентные через `rewardLedger`.

### Управление

| Клавиша / команда | Действие |
|---|---|
| `K` | Learning Codex (раса, треки, статистика, переходы) |
| `P` в Codex | SpellCast: печатный ввод слова |
| `V` | Голосовое вспоминание слова |
| `R` | Голосовой каст Iron's-заклинания по слову из Grimoire (слово не подсказывается) |
| `L` в Codex / `T` | Spellbook Grimoire / Theory или Programm (Deutsch) |
| `M` в Codex | Bestiary всех мобов и оставшиеся экзамены |
| `J` / `H` | История экзаменов / AI Settings |
| `O` / `Z` | Дерево Pufferfish's Skills / FTB Quests |
| `G` | Curios: надеть книгу заклинаний в слот Spell Book |
| `B` / `U` | Iron's Spells: колесо заклинаний / каст из книги |
| `/learn` | Единственная игровая команда — открывает Codex (то же, что `K`) |
| `/learn-debug ...` | Operator-only (permission 2) отладка: `race reset|set <en|de|both> [player]`, `debug on|off`, `arena`, `reset`, `charges <0..5>`, `track <en|de>`, `wins set <mob> <n>`, `wins reset`, `bestiary`, `info`, `exam <writing|reading|listening> [task1|task2|<promptId>]` (открыть экран теста для live-проверки) |

Клавиши `B/U` (Iron's Spells), `G` (Curios), `;` (рюкзак) и `'` (Simply Tooltips) проверены на
конфликты в `micro-pack/overrides/options.txt`.

Настройка **Discord Listening Mode** (выключать Discord и микрофон во время Listening) открывается
в `AI Settings → Discord` — кнопка `Discord` в окне AI Settings; на каждом экране Listening есть
также кнопка `Discord: ON/OFF`, переключающая настройку сразу, без выхода из экрана. На Windows
работает сразу, на Linux нужна отдельная реализация.

## Установка

### Prism Launcher / ElyPrismLauncher
Скачай `.mrpack` из [Releases](https://github.com/ArturoProfePro/SpellLearn/releases) и импортируй
его как инстанс (Minecraft 1.20.1 + Forge 47.4.29 + Java 17). Либо собери сам:
`python3 tools/build_micro_pack.py` (установит в Prism-инстанс `SpellLearn`).

### TLauncher
Скачай `SpellLearn-TLauncher-1.0.0.zip` из Releases. В TLauncher выбери Forge 1.20.1 (47.4.x,
лучше 47.4.29), Java 17, 4–6 ГБ RAM. Распакуй `mods/`, `config/`, `options.txt` из архива прямо в
`.minecraft` (Windows `%APPDATA%\.minecraft`, Linux `~/.minecraft`, macOS
`~/Library/Application Support/minecraft`). Не распаковывай во вложенную папку.

### Из исходников

```bash
# Требования: JDK 17, Python 3.11+
export JAVA_HOME=/usr/lib/jvm/java-17-temurin
export PATH="$JAVA_HOME/bin:$PATH"
git config core.hooksPath .githooks   # обязательно для коммитов
./gradlew spotlessApply test lint build
python3 tools/policy_check.py
```

Артефакты:
- `build/libs/spelllearn-1.0.0.jar` — мод (кинуть в `mods` Forge 1.20.1);
- `build/micro-pack/SpellLearn-1.0.0.mrpack` — сборка для Prism/Modrinth;
- `build/micro-pack/SpellLearn-TLauncher-1.0.0.zip` — сборка для TLauncher;
- `build/micro-pack/SHA256SUMS` — контрольные суммы.

`python3 tools/build_micro_pack.py --no-install` собирает pack-артефакты без установки в локальный
Prism. Для разработки клиента: `./gradlew runClient`; сервер: `./gradlew runServer`.

## Структура репозитория

```text
src/main/java/com/spelllearn/mod/
  learning/     универсальный learning-движок (api/core/content/adapter/net/server/client)
  battle/       экзамены IELTS/Deutsch, скоринг, ошибки, контент-хелперы
  client/       экраны и HUD (Codex, Grimoire, Writing/Reading/Listening/Speaking, ...)
  server/       BattleManager, WorldSetup, AI judge, события
  voice/, audio/ Vosk-распознавание, TTS/аудио
src/main/resources/  метаданные, миксины, локализации, банки IELTS/Deutsch, Vosk-бандл
src/test/java/       260+ JUnit 5 тестов (включая boundary и E2E)
tools/               policy_check, AI pre-commit review, генераторы контента, сборка пака
micro-pack/          manifest.json, overrides, README/INSTALL, LOCKFILES
docs/                PROJECT_VISION, LEARNING_ENGINE_CONTEXT, DEVELOPMENT, OPENCODE_GO
content/             исходный план Deutsch B1→B2 (для генератора курса)
```

## Документация

- [`docs/PROJECT_VISION.md`](docs/PROJECT_VISION.md) — видение продукта и жёсткие инварианты.
- [`docs/LEARNING_ENGINE_CONTEXT.md`](docs/LEARNING_ENGINE_CONTEXT.md) — архитектура, протоколы, тесты.
- [`docs/DEVELOPMENT.md`](docs/DEVELOPMENT.md) — практические заметки разработчика.
- [`micro-pack/README.md`](micro-pack/README.md), [`micro-pack/INSTALL.md`](micro-pack/INSTALL.md) — сборка и установка.
- [`AGENTS.md`](AGENTS.md) — **обязательное руководство для ИИ-агентов и контрибьюторов**.
- [`CONTRIBUTING.md`](CONTRIBUTING.md), [`SECURITY.md`](SECURITY.md), [`CHANGELOG.md`](CHANGELOG.md).

## Разработка и качество

Каждый коммит проходит `.githooks/pre-commit`:

1. `python3 tools/policy_check.py` — детерминированные проверки инвариантов (раса/домены,
   команды, debug-auth, UI-правила, микро-пак/дерево/квесты, бестиарий, spellbook-sync, доки);
2. `./gradlew spotlessCheck test lint` — форматирование, JUnit 5, Checkstyle;
3. `python3 tools/ai_precommit_review.py` — независимое AI-ревью staged diff (`VERDICT: APPROVE`).

Обходить хук или policy check запрещено. Любое изменение UI проверяется **вживую скриншотами**
при GUI scale 4 (`480×270`). Для контента держим генератор и сгенерированные JSON синхронно.
CI (`.github/workflows/ci.yml`) запускает policy + spotless/test/lint/build; тег `v*` запускает
`.github/workflows/release.yml`, который собирает jar, `.mrpack`, TLauncher zip и `SHA256SUMS` и
прикрепляет их к GitHub Release.

## Переименование FreestyleRPG → SpellLearn

Проект переименован в **SpellLearn**, включая технический слой: mod id `spelllearn`, Java-пакет
`com.spelllearn.mod`, namespace ресурсов `spelllearn`, конфиги `spelllearn-common.toml` /
`spelllearn-client.properties` / `spelllearn-server.properties`, дерево Pufferfish
`categories/spelllearn` (категория `spelllearn`), ключи игрока `spelllearn_learning`,
`spelllearn_wins` и др.

Миграция старых миров и конфигов автоматическая (`com.spelllearn.mod.migration.LegacyMigration`):

- при первом запуске старые `freestyle-*` конфиги, каталог дерева Pufferfish (`categories/freestyle`)
  и кэш-каталоги (`recordings`, `course-audio`, `voice`) переносятся в новые имена;
- ключи `PlayerPersisted` (`freestyle_learning`, `freestyle_wins`, `freestyle_setup`,
  `freestyle_loyalty`, `freestyle_rhymes`, `freestyle_ielts_daily`, `freestyle_ielts_recent_*`)
  переносятся в `spelllearn_*` при первом обращении;
- сохранённый прогресс Pufferfish's Skills (`puffish_skills:freestyle`) переносится в
  `puffish_skills:spelllearn` при старте сервера;
- старые файлы не удаляются, поэтому остаются резервной копией; существующие новые ключи и файлы
  никогда не перезаписываются.

## Лицензия

Proprietary — © 2026 VKM. См. [`LICENSE.txt`](LICENSE.txt). Сторонние компоненты (Vosk, MinGW
runtime, и т.д.) перечислены в [`THIRD_PARTY_NOTICES.txt`](THIRD_PARTY_NOTICES.txt).
