# SpellLearn — идея проекта и инварианты

> Этот файл — главный источник смысла проекта. Читать перед любыми изменениями кода,
> контента, квестов, UI и документации. При сбросе/сжатии контекста сначала прочитать
> этот файл и `docs/LEARNING_ENGINE_CONTEXT.md`, затем `AGENTS.md`/skill `spelllearn-project`.

## Суть проекта

**Универсальный движок обучения через Minecraft.** Не «мод с IELTS и отдельный курс»,
а один движок, в который подключается учебная программа игрока:

- при первом входе в мир игрок обязан выбрать **расу обучения** (`LearnerRace`), которая
  определяет его программу навсегда: `en` — IELTS English, `de` — Deutsch B1→B2 по программе
  Vlad Popov, `both` — Полиглот (обе программы с переключением активной кликом/стрелками);
- **выбор расы = отдельный режим игры**, а не просто фильтр вкладок; после выбора раса
  **жёстко зафиксирована**, кнопки/пакеты смены программы отклоняются сервером:
  - `en`: мобы при ближнем ударе запускают IELTS-экзамен (Speaking/Reading/Listening/Writing),
    прогресс и награды идут только в English-домен;
  - `de`: мобы при ближнем ударе ведут по **строгому порядку уроков программы Deutsch B1→B2**
    (Vlad Popov + Studienkolleg): сначала объяснение следующей темы (`stage=lesson`), затем тест
    только по уже изученным урокам (`stage=test`, Lesen/Hören/Schreiben/Sprechen из
    lesson-indexed банка), затем следующий урок; после всех 20 — повторение по изученным темам.
    Английский IELTS этому игроку не показывается и не навязывается;
  - `both`: доступны оба трека, режим боя следует активному треку.
- **Домены инкапсулированы жёстко.** `LearningProfile` хранит `LearnerRace`, приватные
  `EnglishDomain` (IELTS-сессии, счётчики ошибок, English `TrackState`) и `GermanDomain`
  (изученные `taught`, сданные `courseDone`, Deutsch `TrackState`). При выборе расы всё чужое физически удаляется и
  становится недоступным (`allowsTrack=false`, `track()=null`, `english()/german()=null`);
  ledger наград скоупится по треку. Старые профили без расы при входе получают экран выбора
  расы; их данные сохраняются только для выбранной расы. Сферы обучения не влияют на чужой
  прогресс/награды.
- **Бой с мобами заменён тестом/упражнением на основе программы.** Ближний удар по мобу —
  это запуск экзамена/упражнения; победа = моб побеждён, провал = урон/штраф. Обычные
  выстрелы/магия/скиллы без ближнего удара наносят обычный урон. Игрок **не должен быть
  неуязвимым**: мобы наносят обычный урон, если игрок не в экзамене и не выбрал бой-экзамен.
- **Способности — пассивно-активное запоминание слова и его использование через Iron's
  Spells.** Кастомных 13 навыков и `SpellEffects` нет: заклинания берутся из **экипированной
  книги Iron's Spells** и привязываются к словам активного трека; слова **динамически меняются**
  под обучение и ошибки. Вызов — только голосом (`R` + произнесённое слово) без показа
  правильного ответа; сервер запускает заклинание через штатный API Iron's Spells
  (`attemptInitiateCast`, `CastSource.SPELLBOOK`), расходуя ману/кулдаун книги и не тратя
  учебный заряд при отказе Iron's. Список пар «заклинание → слово» живёт в **Grimoire**.
- **Программа обучения интегрируется в игровой цикл**, а не живёт отдельной вкладкой «курс
  поверх мода»: выбранная раса задаёт экзамены, теорию/уроки, прогресс, награды и
  адаптацию способностей.
- **Онбординг расы**: при первом входе в мир открывается обязательный экран выбора расы
  (`RaceSelectScreen`, не закрывается по Esc); выбор фиксируется в профиле навсегда.
- **Интерфейс проверяется вживую по скриншотам** при реальном GUI scale (включая GUI scale 4 →
  480×270 логических пикселей): нет наложений, обрезаний и вылезаний текста/кнопок/статов;
  длинные строки масштабируются/обрубаются, компактные ветки раскладки обязательны.
- **Pre-commit шлюз**: `.githooks/pre-commit` запускает `tools/policy_check.py` (детерминированные
  инварианты), `spotlessCheck test lint` и отдельного read-only ИИ-ревьюера
  `tools/ai_precommit_review.py` (`opencode run --standalone`, модель по умолчанию `google/antigravity-gemini-4-hydrogen-medium` / override `PRECOMMIT_AI_MODEL`), который обязан выдать
  `VERDICT: APPROVE`; обходить хук запрещено.

## Что уже есть (кратко)

- Forge 1.20.1 мод `SpellLearn` + микро-пак `SpellLearn` (46 jar).
- Legacy `BattleManager`/IELTS-цикл: моб-экзамены, босс-гаунтлеты, награды/штрафы.
- Модульный learning-слой: `PlayerPersisted.spelllearn_learning`, server-authoritative,
  EN/DE active recall (160 + 160 слов), Anki-батчи по 20 слов, SRS по дням, заряды 0..5, дневные цели, голосовой каст Iron's заклинаний из
  экипированной книги (R + слово), единое Path-of-Exile-подобное дерево Pufferfish's Skills
  `spelllearn` (~203 узла: English/Deutsch, Combat/Survival, Iron's Magic + 9 школ),
  FTB Quests Learning Path + гайд по паку.
- Deutsch B1→B2 контент Vlad Popov: 24-недельный план, 20 уроков (B1/B2/C1-мост),
  словарь, конспекты, упражнения, 20 listening OGG, speaking-задания, extras (exam_b1,
  exam_b2, plan, a2, appendices). Этот контент — основа немецкого режима, а не отдельная
  «вкладка курса».
- PvP между игроками — только ванильный (рэп-баттл в PvP удалён).
- **Система рэп-баттла вычеркнута из игрового цикла.** English-режим всегда использует
  IELTS-экзамены, немецкий — Deutsch-экзамены; старые градусы `-20°/-60°`, PIG, OFFLINE-полоса,
  Loyalty и куплеты-«баттлы» не показываются. История экзаменов (`J`) показывает реальные
  результаты: IELTS Band / немецкий процент, PASS/FAIL, навык, тему/заметку, моба/экзаменатора и дату.
- UI в RPG-стиле: Codex, Grimoire (Spellbook Grimoire), Theory/Programm, Bestiary, Word Ritual, чистая
  история экзаменов, настройки ИИ.

## Инварианты (не ломать)

1. **Server-authoritative**: профиль обучения и прогресс языка/программы хранятся в
   `PlayerPersisted.spelllearn_learning`; клиент не выставляет себе ответы/награды.
2. **Никаких новых мобов/энкаунтеров**; не переписывать legacy `BattleManager` целиком без
   необходимости; IELTS-цикл для English-режима сохраняется.
3. **PvP только ванильный**; никакого IELTS/рэп-баттла между игроками.
4. **Способности — voice-only на `R` через Iron's Spells**: typed recall и `V` дают заряды,
   но не кастуют. `R` не показывает слово-триггер; слова-триггеры видны в Гримуаре и меняются
   от ошибок/прогресса. Источник заклинаний — только экипированная книга Iron's Spells; свои
   `SpellEffects`/13 навыков не возвращать.
5. **Награды**: FTB Quests используют native `item` rewards, не command rewards; reward
   ledger идемпотентен и переживает сброс прогресса (кнопка `Reset` в кодексе, подтверждение вторым кликом).
6. **Немецкий режим**: программа Deutsch B1→B2 — полноценная замена IELTS-экзамена для
   немецкого игрока (свои задания на немецком, свой прогресс/награды); не показывать ему
   IELTS-экзамены/план/импорт ошибок как обязательные. Задания на мобе строго идут по темам:
   урок-объяснение → тест только по изученным темам → следующий урок; чтение — клик
   Richtig/Falsch или выбор слова, письмо — предложения/эссе, аудирование — аудио+вопросы,
   говорение — свободный ответ с распознаванием Vosk (без повторения фраз). Английский IELTS
   остаётся для English-программы.
7. **Мобы не должны делать игрока неуязвимым**: `peacefulCombat` не должен silently
   отключать весь урон мобов по умолчанию в паке; урон от обычных атак/выстрелов или
   экзамен/штраф — не бессмертие.
8. **Учебный контент** (EN 160 words, DE 160 words, теория DE, курс DE, English IELTS banks)
   проверяется тестами; при изменении контента обновлять тесты и документацию. English IELTS:
   586 speaking промптов / 984 раунда / 5620 целевых слов (IELTS Liz Speaking 2026), 399
   текстовых Reading-тестов Engnovate (1197 секций, 15 960 баллов) и 113 полностью играбельных
   Listening-тестов (452 секции, 4520 баллов, все с R2-аудио), 359 Writing (32 Task 1 + 327 Task 2
   из Engnovate Q3/Q2 2026, IELTS Liz 100 Essay Questions и Writing9). Тесты с иллюстрациями
   (81 Reading + 133 Listening) и Listening-тесты без рабочего аудио (ещё 44 без пересечения)
   намеренно исключены фильтром `tools/export_engnovate_ielts.py`, потому что мод не рендерит
   картинки, а битые аудио-URL неиграбельны; каждый оставшийся тест сохраняет 40 баллов. В
   Reading/Listening сохраняются групповые инструкции, таблицы/конспекты/сводки, matching
   headings, multi-select checkbox-группы (`numbers`/`marks`), ответы/evidence/explanation и
   транскрипты Listening; generic-текст вопросов не должен терять контекст или превращаться в
   обрывки. Active recall: EN 160 + DE 160 слов, 8 батчей по 20, Anki-интервалы
   по дням (1/3/6/9/12/14), due-повторы важнее новых; следующий батч открывается после 20
   выученных слов (`WordPlanner.BATCH_SIZE`), `LearningNet` VERSION 8 передаёт `packWords/batch/batchCount`;
   пересборка словарей — `tools/expand_vocab_packs.py`. Task 1 показывает **только настоящие встроенные PNG-графики**
   из `assets/spelllearn/ielts/charts/` (клик — зум); синтетический `IeltsChartRenderer` и
   рисованные chart-spec не возвращать. Источники и генератор: `content/ielts-*-2026.json`,
   `tools/import_ielts_extras.py`.
9. **Микро-пак лёгкий и воспроизводимый**: `micro-pack/manifest.json` + `tools/build_micro_pack.py`;
   не тащить лишние моды; после изменений пересобрать `.mrpack`, обновить LOCKFILES и
   синхронизировать инстансы/сервер.
10. **Не забывать про контекст**: после крупных изменений обновлять этот файл,
    `docs/LEARNING_ENGINE_CONTEXT.md`, `micro-pack/README.md`, `micro-pack/INSTALL.md`,
    `README.md` и квесты FTB.
11. **Минимум команд — всё в меню `K`**: единственная **игровая** команда `/learn` открывает
    кодекс обучения; `/fri`, `/ielts`, `/voice` и подкоманды `/learn ...` удалены. Для отладки
    и тестов есть **operator-only** дерево `/learn-debug ...` (permission level 2):
    `race reset|set <en|de|both> [player]`, `debug on|off [player]`, `arena`, `reset [player]`,
    `charges <0..5> [player]`, `track <en|de> [player]`, `wins set <mob> <n> [player]`,
    `wins reset [player]`, `bestiary [player]`, `info [player]`,
    `exam <writing|reading|listening> [task1|task2|<promptId>] [player]`. Обычным игрокам оно недоступно.
12. **Единое дерево и Iron's Magic**: Pufferfish's Skills содержит одну категорию `spelllearn`
    (~203 узла, генерируется `tools/generate_rpg_tree.py`), объединяющую English/Deutsch,
    Combat/Survival и Iron's Magic (Mana/Precision/Ward + 9 школ). Отдельный аддон Dynamic
    Skill Trees не используется; его магические пассивки и опыт каста встроены в `spelllearn`.
13. **Раса навсегда и домены изолированы**: `LearnerRace` — единственный источник правды о
    допустимых треках; `EnglishDomain`/`GermanDomain` приватны, запрещённые удаляются при
    выборе расы, чужие награды/треки/пакеты отклоняются сервером; `SetProgram` всегда
    отклоняется, `Mode [G]` больше не переключает программы. Старые профили без расы получают
    обязательный выбор при входе. Покрыто жёсткими JUnit-тестами (`LearnerRaceTest`,
    `LearningCoreTest`, `LearningNetCodecTest`).
14. **UI проверяется вживую**: после любых изменений интерфейса проверять скриншоты всех
    затронутых экранов при GUI scale 4 (480×270) и обычном масштабе; никаких наложений,
    обрезаний и вылезаний текста/кнопок/статов/подсказок. Правило зафиксировано в `AGENTS.md`.
15. **Pre-commit контроль**: хук `.githooks/pre-commit` (`core.hooksPath=.githooks`) выполняет
    `tools/policy_check.py`, `spotlessCheck test lint` и отдельное ИИ-ревью staged diff
    (`tools/ai_precommit_review.py`); при `VERDICT: BLOCK` коммит запрещён. Важные нюансы
    (раса/домены, правила мобов/магии, UI, квесты/доки, утечки ключей) должны быть в чек-листе.
16. **ИИ настраивается до/вне мира**: кнопка `AI Settings` есть в главном меню, меню паузы,
    экране создания мира, кодексе (`H`) и Mods → SpellLearn → Config; экран настроек сохраняет
    ключи/модель/прокси/микрофон и перезагружает конфиг судьи сразу (в singleplayer — без
    необходимости создавать мир).

## Техническая карта

- `src/main/java/com/spelllearn/mod/learning/` — learning engine:
  - `core/` — `LearnerRace` (постоянная раса/программа), `LearningProfile` (persisted, приватные
    `EnglishDomain`/`GermanDomain`, race-scoped reward ledger), `LearningProfileCodec` (v2 +
    миграция v1), `LearningProgram` (legacy-хелперы режима), `WordBindings`, `WordPlanner`
    (Anki-батчи по 20 и выбор по дням), `LearningRules` (дневные nextDay-интервалы), `SpeechMatch`.
  - `core/EnglishDomain` — только English/IELTS поля и `TrackState en`; `core/GermanDomain` —
    только Deutsch `taught`, `courseDone`, `learned()` и `TrackState de`.
  - `content/` — `LearningCatalog` (packs.json), `TheoryCatalog` (theory.json), `CourseCatalog`
    (course_de_b1_b2.json + audio).
  - `server/LearningService` — server-логика, награды, синк, экзамены/курс.
  - `server/LearningDebugCommands` — operator-only `/learn-debug ...` (permission level 2):
    сброс/установка расы, debug-режим, арена, сброс прогресса, заряды, трек, победы бестиария,
    повторный синк бестиария и `info`.
  - `server/IronSpellsBridge` — reflection-мост к Iron's Spells (NBT книги, Curios/инвентарь,
    `attemptInitiateCast` с `CastSource.SPELLBOOK`, безопасный fallback).
  - `battle/IeltsMistakeTracker` — история экзаменов с `program` (`en`/`de`), серверная запись
    IELTS и Deutsch результатов.
  - `client/` — `RaceSelectScreen` (обязательный выбор расы при первом входе), `LearningScreen`
    (Codex, адаптивная раскладка 480×270), `GrimoireScreen` (Spellbook Grimoire), `TheoryScreen`,
    `CourseScreen`/listening/speaking, `SpellCastScreen`, `MobGradeScreen` (Bestiary всех
    зарегистрированных мобов с прогрессом экзаменов), `Course*`.
  - `net/LearningNet` — отдельный Forge SimpleChannel VERSION 8 (Sync с `race`, `ChooseRace` id 21,
    `BestiaryRequest`/`BestiaryResponse` id 22/23, `SyncRequest` id 24 для обновления книги,
    feedback/attempt/voice cast/exam history/...).
  - `client/ExamHistoryScreen` — чистая история экзаменов (`J`) из серверного
    `IeltsMistakeTracker.recentHistory` (IELTS band и Deutsch percent, без старых очков);
    старый `BattleLog`/`TabletScreen` удалены.
  - `client/ApiScreen` — настройки ИИ/микрофона (доступны из меню, создания мира, `H` в кодексе
    и Forge Mods Config).
- Legacy IELTS/бой:
  - `server/BattleManager` — мобы, `ActiveExam`, IELTS screen exams, босс-гаунтлеты,
    `AttackEntityEvent` (melee -> экзамен), `LivingAttackEvent` (урон/условия).
  - `battle/IeltsBank` (Speaking prompts), `battle/IeltsOfflineBank`
    (Reading/Listening/Writing banks + `WritingExam.imageResource` + санитизация текста),
    `IeltsSkill`, `IeltsGrader`.
  - `client/ClientIelts`, `Ielts*Screen` — клиентские экраны IELTS; `client/Task1ChartImages`
    декодирует встроенные PNG Task 1 в динамические текстуры для превью и зума.
- Deutsch-режим:
  - `DeutschExamBank` (ordered `nextTask` + lesson-scoped reading/writing/speaking/listening pools
    из `deutsch_exam_bank.json` — Studienkolleg + `course_de_b1_b2.json`), `DeutschLessonScreen`
    (объяснение темы) и `DeutschReading/Listening/Writing/SpeakingScreen` (тесты только по
    изученным урокам; Speaking — свободный ответ через полный Vosk `de`), `BattleManager` routing
    по программе игрока, `Net.IeltsOpenExam` (VERSION 14) с
    `program`/`lessonId`/`stage`/`practicePrompt`, награды/прогресс через
    `LearningService` (`taught`/`courseDone`/`learned()`).
- Конфиг/пак/контроль:
  - `tools/policy_check.py`, `tools/ai_precommit_review.py`, `.githooks/pre-commit` — жёсткий
    pre-commit шлюз (детерминированные инварианты + тесты/lint + независимое ИИ-ревью).
  - `server/Groq.completionText` — извлечение ответа ИИ с fallback на `reasoning_content`/
    `reasoning` для OpenCode Go.
  - `tools/generate_rpg_tree.py` — генератор единого дерева `config/puffish_skills/categories/spelllearn`.
  - `micro-pack/overrides/config/spelllearn-common.toml` — `peacefulCombat`, `autoChallenge`,
    `ieltsMode`, `[learningRewards]`.
  - `micro-pack/overrides/options.txt` — клавиши (R/V/K voice, B/U Iron's Spells, G Curios,
    O Pufferfish, Z FTB Quests; следить за конфликтами с backpack/Chat/etc).
  - `micro-pack/overrides/config/ftbquests/quests/chapters/{learning,mod_guide}.snbt`.
  - `micro-pack/overrides/config/puffish_skills/categories/spelllearn/`.
- Документация:
  - `README.md` — обзор, команды, тесты.
  - `docs/LEARNING_ENGINE_CONTEXT.md` — подробная архитектура и текущее состояние.
  - `docs/PROJECT_VISION.md` — этот файл (смысл проекта).
  - `micro-pack/README.md`, `micro-pack/INSTALL.md` — состав пака, управление, установка.

## Что делать после сброса контекста

1. Прочитать `docs/PROJECT_VISION.md` и `docs/LEARNING_ENGINE_CONTEXT.md`.
2. Проверить `git status`/`git log -5`, запущенные сервер/клиент, последние логи.
3. Сверить запрос пользователя с инвариантами выше; не скатываться в «отдельная вкладка
   курса поверх IELTS» и не оставлять игрока неуязвимым.
4. После изменений: `JAVA_HOME=/usr/lib/jvm/java-17-temurin PATH=... ./gradlew spotlessApply test lint build`,
   `python3 tools/build_micro_pack.py`, синхронизировать инстансы/сервер и проверить live
   (включая скриншоты UI при GUI scale 4).
5. Обновить контекст/доки/квесты, прогнать `tools/policy_check.py` и закоммитить через
   `.githooks/pre-commit` (он запустит тесты и отдельное ИИ-ревью).
