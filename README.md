# Freestyle Battle — dev workspace

Рабочая сборка мода **Freestyle Battle** для Minecraft **1.20.1 / Forge 47.x**, восстановленная из
декомпилированного jar и подготовленная к разработке.

Основной мод — IELTS-экзамены. Дополнительно добавлен экспериментальный модульный learning-слой:
английский/немецкий active-recall, action-заклинания и заряд/дневное слово. Подробности и границы
модулей — в `docs/LEARNING_ENGINE_CONTEXT.md`.

## Требования

- JDK 17. В этом окружении: `/usr/lib/jvm/java-17-temurin`
- Интернет при первой сборке: ForgeGradle скачает Minecraft, Forge и зависимости
- ~2 ГБ свободного места под кэш Gradle и сборку

## Быстрый старт

```bash
# собрать мод (jar появится в build/libs/)
./gradlew build

# только тесты
./gradlew test

# форматирование и линтеры
./gradlew spotlessApply   # привести код к единому формату
./gradlew lint            # spotlessCheck + checkstyle
./gradlew check           # тесты + проверки

# запустить dev-клиент / dev-сервер
./gradlew runClient
./gradlew runServer
```

Если `java` в системе не 17-я, задай её явно:

```bash
JAVA_HOME=/usr/lib/jvm/java-17-temurin ./gradlew build
```

Готовый мод: `build/libs/freestyle-1.0.0.jar`.

## Установка в ElyPrism

Мод работает только на **1.20.1 + Forge 47.x**. В текущем ElyPrism есть инстансы `1.21.1` и `26.4` —
они не подходят.

Инстанс **`FreestyleDev`** (Minecraft 1.20.1, Forge 47.2.0) создан, собранный jar лежит в его
`minecraft/mods`. Он уже запускался: мод загружается, Vosk-модель распаковывается.

```bash
elyprismlauncher -d ~/.local/share/ElyPrismLauncher --launch FreestyleDev -a ArturoPro
```

`ArturoPro` — это профиль Ely.by; `PinceConeMC` — client id аккаунта.

Важный нюанс установки Forge: установщик Forge 1.20.1 проверяет SHA1 промежуточных
`client-...-slim.jar` / `client-...-extra.jar`. На Java 17 они не совпадают с ожидаемыми, а на
**Java 8** — совпадают. Поэтому:

- либо запускай установщик Forge на Java 8, а саму игру — на Java 17;
- либо подготовь эти промежуточные jar заранее (в `FreestyleDev` они уже подготовлены).

После этого Forge 47.x в инстансе ставится нормально.

Для чистой установки:

1. Создай в ElyPrism новый инстанс: Minecraft `1.20.1`, Forge `47.4.29` (или другой `47.x`).
2. Положи `build/libs/freestyle-1.0.0.jar` в `minecraft/mods` этого инстанса.
3. Запускай через свой аккаунт Ely.by.

`./gradlew runClient` использует отдельный dev-аккаунт и отдельную папку `run/` — это не тот же
инстанс, что ElyPrism. Для быстрой проверки без ElyPrism используй `./gradlew runClient` или
`./gradlew runServer`.

## Микро-пак FreestyleRPG (Forge 47.4.29)

Собран лёгкий RPG-микро-пак вокруг learning-мода: **12 основных модов + 16 QoL-модов + 17 библиотек + наш jar = 46 jar**.
Инстанс ElyPrism: `FreestyleRPG` (Minecraft 1.20.1, Forge 47.4.29).

```bash
elyprismlauncher -d ~/.local/share/ElyPrismLauncher --launch FreestyleRPG -a ArturoPro
```

Состав: Pufferfish's Skills + Attributes (одно большое Path-of-Exile-подобное дерево `freestyle`
на ~203 узла: English/Deutsch, Combat/Survival и Iron's Magic с 9 школами),
Iron's Spells 'n Spellbooks, FTB Quests
(две главы: `Learning Path` на 6 квестов и обучающая `Гайд по паку` на 20 квестов), Better Combat +
Simply Swords, Dungeons and Taverns, L_Ender's Cataclysm, Jade, Embeddium, FerriteCore,
ModernFix, а также QoL-набор: JEI + JER/JEP, Mouse Tweaks, AppleSkin, Controlling/Searchables,
Waystones, Nature's/Explorer's Compass, Jade Addons, Carry On, Polymorph, Crafting Tweaks,
Sophisticated Backpacks, Comforts, **e4mc** (открыть singleplayer-мир другу по сети через
Open to LAN). Точный список, ссылки, клавиши и настройка — в `micro-pack/README.md`.

Связка учёбы и RPG:

- награды задаются серверными командами в `[learningRewards]` файла `config/freestyle-common.toml`
  (`onFirstCorrect`, `onMastery`, `onTheory`, `onSpellCast`, `onExam`, `onDailyGoal`; плейсхолдеры `{player}`,
  `{track}`, `{word}`, `{spell}`, `{level}`, `{node}`, `{sessions}`, `{exam_points}`, `{mistakes}`,
  `{streak}`, `{daily_goal}`); награды идемпотентны, теорию нельзя прокликать без guided practice;
- mastery слова (3 верных ответа в разные дни, только когда `nextDay <= day`) / теория /
  первый голосовой каст Iron's заклинания / новый IELTS-сеанс / дневная цель → очки
  `puffish_skills points add {player} freestyle 1` в **единое дерево** + автозакрытие квеста
  FTB Quests (квесты типа `custom`); каст Iron's заклинаний также даёт опыт и уровни этому же
  дереву (`experience.json` + `pufferfish_unofficial_additions:spell_casting`); все награды идут
  через `rewardLedger` и не повторяются после сброса прогресса (кнопка Reset в кодексе K, два клика);
- FTB Quests выдаёт награды штатными `item`-наградами (иконка и название предмета, а не
  `Command: give ...`): первый правильный ответ → Flimsy Journal (Copper Spell Book) с готовыми
  Magic Missile и Firebolt, дневная цель → Ironbound Tome (Iron Spell Book) с 3 заклинаниями,
  теория/урок → 2× Common Ink, первый голосовой каст Iron's заклинания → Apprentice's Spell Book
  (Gold Spell Book) с 4 заклинаниями, экзамен-сессия EN/DE → 2× Rare Ink, мастерство слова (3 дня) → Enchanted Spell
  Book (Diamond Spell Book) с 6 заклинаниями; вторая глава `Гайд по паку` — 20 обучающих
  квестов с галочками по всем модам и QoL-механикам пака;
- единое дерево Pufferfish's Skills `freestyle` (~203 узла) совмещает учебные ветки
  English/Deutsch, RPG-ветки Combat/Survival/Fortune и Iron's Magic (Mana/Precision/Ward +
  9 школ) в стиле Path of Exile: колёса из 6 малых узлов, notable-узлы и challenge-keystone;
  генерируется `tools/generate_rpg_tree.py`, даёт реальные атрибуты (здоровье, скорость, броня,
  spell power, мана, лечение, урон, опыт, школы магии и т.д.);
- **Раса обучения выбирается один раз при первом входе в мир** (`RaceSelectScreen`, не
  закрывается по Esc; клавиши 1/2/3): `en` — только английский IELTS-режим (моб-экзамены
  IELTS), `de` — только немецкий режим **Deutsch B1→B2** по программе Vlad Popov (свои
  экзамены Sprechen/Lesen/Hören/Schreiben из уроков, без IELTS), `both` — Полиглот (оба трека,
  активный переключается кликом/стрелками). Раса **фиксируется навсегда**: кнопки/пакеты смены
  программы удалены/отклоняются сервером, а English- и German-домены профиля инкапсулированы
  (`EnglishDomain`/`GermanDomain`): чужой домен и его награды физически очищаются;
- **наши 13 кастомных навыков и `SpellEffects` удалены**: вся магия — это Iron's Spells.
  Заклинания из **экипированной книги Iron's Spells** (Curios `G` или книга в руке) динамически
  привязываются к словам активного трека (`TrackState.spellBindings`); **вызов:** нажми `R` и
  произнеси закреплённое слово по памяти — подсказка не выводится, а сервер запускает это
  заклинание через штатный API Iron's Spells (`attemptInitiateCast`, `CastSource.SPELLBOOK`):
  расход маны, кулдаун книги, опыт/события Iron's работают как при обычном касте. Сервер не
  тратит заряд, если Iron's отклонил каст (нет маны/кулдаун/уже кастуешь).
  Голосовое вспоминание `V` и typed recall просто дают +2 заряда и **не кастуют**.
  Привязки пересобираются из твоих ошибок (`wrong > 0`) и меняются после ошибки, mastery и
  импорта ошибок IELTS; список пар «заклинание книги → слово» смотри в **Grimoire** (`L` в Codex);
- интерфейс в RPG-стиле: Codex (трек-карточки, кристаллы зарядов, дневная цель, прогресс,
  бейдж выбранной расы), Grimoire (4 карточки заклинаний книги на страницу: Iron's название/уровень/
  описание и динамическое слово-активатор), Deutsch Programm (20 уроков B1→B2, план, Hören/Sprechen),
  Bestiary (threat-бейджи) и Word Ritual (панель ответа с кристаллами);
- дневные цели: EN 8 верных recall, DE 5 → бонусное очко, полное восстановление зарядов и
  дневная серия; ошибка показывает ответ и сразу меняет слово (без фарма зарядов);
- пересобрать пак и `.mrpack`: `python3 tools/build_micro_pack.py`
  (`build/micro-pack/FreestyleRPG-1.0.0.mrpack`).

## Структура

```
src/main/java/com/freestyle/mod/
  FreestyleMod.java        — входная точка Forge
  Config.java              — конфиг Forge
  audio/                   — проигрывание битов
  battle/                  — чистая логика: биты, раунды, рифмы, тексты, тиры
  client/                  — клиентский UI, HUD, сессии, экраны
  mixin/                   — 5 миксинов
  net/                     — сетевые пакеты
  server/                  — серверная логика баттлов и судьи
  voice/                   — Vosk: микрофон и распознавание речи

src/main/resources/
  assets/freestyle/        — биты, тексты, локализация, текстуры, звуки
  data/                    — damage types и теги
  freestyle-vosk/          — нативные библиотеки Vosk и языковые модели
  freestyle.mixins.json    — конфиг миксинов
  META-INF/mods.toml       — метаданные мода

src/test/java/             — JUnit 5 тесты текущей логики
config/checkstyle/         — правила Checkstyle
reference/                 — исходный refmap и служебные файлы для сверки
```

## Что уже сделано

- Jar декомпилирован Vineflower 1.12.0.
- Код переведён из SRG-имён в официальные Mojang-имена (SRG → official), иначе он не собирался бы
  в обычном ForgeGradle-проекте.
- Исправлены `@Shadow`-поля в `BattleMouseMixin` (`accumulatedDX` / `accumulatedDY`).
- Настроены ForgeGradle 6, Java 17, Mixin AP и генерация `freestyle.refmap.json`.
- Добавлены JUnit 5-тесты на текущую декомпилированную логику и learning-модуль (260 тестов).
- Добавлены Spotless (google-java-format) и Checkstyle.
- Сборка проверена: `./gradlew build` собирает рабочий reobf-jar.

## Тесты

Покрыта логика, не требующая запуска игры:

- `LangTest` — выбор языка;
- `RoundTest` — тайминги, попадания, промахи, очки, температура;
- `RhymeBankTest` — нормализация слов, веса, генерация раундов;
- `ProgressTest` — прогрессия и загрузка `*_progress.txt`;
- `BeatInfoTest` — BPM, тайминги, загрузка `beats.json`;
- `TierTest` — уровни мобов;
- `VersesTest` — выбор и формат куплетов;
- `JudgeConfigTest`, `GroqTest` — определение OpenCode Go, выбор аудио-режима и двухступенчатое
  судейство (транскрибация MiMo → текстовый судья DeepSeek).

Запуск: `./gradlew test`. Отчёт: `build/reports/tests/test/index.html`.
Перед коммитом `.githooks/pre-commit` (`git config core.hooksPath .githooks`) запускает
`python3 tools/policy_check.py`, `spotlessCheck test lint` и отдельное ИИ-ревью staged diff
(`python3 tools/ai_precommit_review.py`, требуется `VERDICT: APPROVE`).

Подробнее про структуру, настройки и первый код: `docs/DEVELOPMENT.md`.
Подключение OpenCode Go и выбор модели для транскрибации: `docs/OPENCODE_GO.md`.

## Learning engine (экспериментально)

Модульный слой не заменяет моб-цикл и IELTS: моб по-прежнему запускает экзамен, а learning-слой
даёт отдельную активную тренировку слов.

- `/learn` — единственная игровая команда: открывает кодекс обучения (то же, что клавиша `K`);
  остальное управление живёт в кодексе и на клавишах, без подкоманд. Для отладки/тестов у
  оператора (permission 2) есть `/learn-debug race reset|set <en|de|both> [player]`,
  `debug on|off`, `arena`, `reset`, `charges <0..5>`, `track <en|de>`, `wins set <mob> <n>`,
  `wins reset`, `bestiary`, `info`;
- `K` — кодекс: постоянная раса (`Race: EN/DE/BOTH`; для `both` активный трек переключается
  кликом/стрелками), typed recall (`P`), voice recall (`V`), Grimoire (`L`), теория/программа
  (`T`), бестиарий (`M`), статистика (`S`), настройки ИИ (`H`), история экзаменов (`J`),
  сброс прогресса (кнопка `Reset`, два клика);
- кнопка `Programm [T]` для DE-режима открывает встроенную программу **Deutsch B1→B2**: 24-недельный
  план, 20 уроков (8 B1 + 10 B2 + 2 C1-моста), вводный тест A2, пробные экзамены B1/B2,
  приложения A–F, словарь (~450 слов), 20 OGG-аудио, **Hören** и **Sprechen**-тренажёры;
  прогресс уроков хранится в `courseDone` и пополняется также победами в немецких
  моб-экзаменах (Sprechen/Lesen/Hören/Schreiben по уроку);
- **Grimoire** (`L` в кодексе) — заклинания твоей экипированной книги Iron's Spells (книга в
  Curios или в руке подхватывается автоматически, даже если экипировать её при открытом Codex) и их
  **динамические слова-активаторы**; в карточках видны название/уровень/описание Iron's
  заклинания, слово-активатор, сложность (`Easy`/`Medium`/`Hard`) и подсказка «R + слово»;
  привязки меняются после ошибок/мастерства/импорта IELTS; если книга не экипирована, Grimoire
  показывает инструкцию надеть её (`G` Curios) или держать в руке; прогресс и дневная серия
  видны в Codex; при наличии `ieltsExamDate` Codex показывает `D-N` до экзамена (в EN-режиме);
- ответы принимают `accept`-альтернативы (`according to`, `for instance`, `ich habe gelernt` и
  т.д.), игнорируют хвостовую пунктуацию/кавычки; немецкие существительные требуют артикль
  (`der Apfel`, `das Haus`, ...);
- `R` — голосовой каст Iron's заклинания из экипированной книги: нажми и произнеси закреплённое слово по памяти (в debug-профиле — debug cast первого связанного заклинания);
- ошибки IELTS импортируются в English word priority автоматически при входе и раз в минуту
  (сессионно, только новые/повторные mistakes; в DE-режиме импорт IELTS не выполняется);
  грамматические категории ошибок (`SV_AGREEMENT`, `PASSIVE_MISSING_BE`, `LINKING_COHESION` и др.)
  подтягивают целевые слова через `errorCategories`;
- `M` в кодексе — **Bestiary всех мобов** (ванильных и модовых): localized имя, threat/role,
  `wins/required` и **сколько экзаменов осталось** до полного mastery каждого вида, плюс общий
  счётчик `EXAMS LEFT`; прогресс серверный (`freestyle_wins`), read-only;
- `S` в кодексе — сводка mastery/review по активному треку;
- кнопка `Reset` в кодексе (два клика) — сбросить learning-прогресс
  (журнал уже выданных наград `rewardLedger` сохраняется, чтобы нельзя было фармить очки);
- `V` — голосовое вспоминание (Vosk; grammar нормализуется в lowercase, EN/DE;
  не проверяет spelling, только слово/произношение; многословные фразы склеиваются, при низком
  `conf < 0.65` ответ не отправляется и заряд не штрафуется);
- `J` — чистая история экзаменов: реальные IELTS Band / немецкие проценты, PASS/FAIL, навык,
  тема/мобы/дата. Старая система фристайла/баттла (градусы, Loyalty, PIG/Offline) удалена из истории;
- `H` в кодексе (или кнопка `AI Settings` в главном меню, меню паузы, при создании мира и
  Mods → Freestyle → Config) — настройки ИИ-экзаменатора и микрофона;
- `K` — открыть Learning Codex (внутри `L` — Grimoire, `T` — программа/теория);
- **UI**: экраны проверяются вживую при GUI scale 4 (480×270) — Writing/Review адаптивный
  (кнопки без наложений, шапки/футер переносятся), Codex и Grimoire имеют
  компактную раскладку, подписи кнопок и длинные строки масштабируются/обрубаются без наложений;
- **Pre-commit**: `.githooks/pre-commit` запускает `tools/policy_check.py`, `spotlessCheck test
  lint` и отдельное ИИ-ревью staged diff (`tools/ai_precommit_review.py`, `VERDICT: APPROVE`);
  обходить хук нельзя;
- `L` в Codex — Grimoire (книга Iron's + слова-активаторы); награды за вехи настраиваются в `config/freestyle-common.toml`;
- `O` — Pufferfish's Skills в микро-паке, `Z` — FTB Quests, `R`/`U`/`A` — JEI
  (рецепт/применение/закладка при курсоре на предмете в интерфейсе); в Theory Book текст
  скроллится колесом мыши, а `C` (Mark done) требует сначала верно отработать guided-слово через `P`.

Контент: `src/main/resources/assets/freestyle/learning/packs.json` (52 английских слова с
grammar-тегами и IELTS Task 1/2 лексикой + 52 немецких слова/фразы с артиклями, падежами,
предлогами, Perfekt и модальными конструкциями; теги слов помогают подбирать слова к
Fireball/Heal/Haste/Frost/Lightning и другим заклинаниям Iron's, но любое заклинание книги
получает слово из пула). Заряды: 0..5, успешный recall даёт +2, голосовой каст (`R`) тратит 1.
Кастомных 13 навыков и `SpellEffects` больше нет: магия полностью на Iron's Spells, а единое
дерево Pufferfish's Skills генерируется `tools/generate_rpg_tree.py`.
Постоянная HUD-плашка слева сверху убрана; при `R` показывается только «Listening...» без
подсказки слова.
Подробная архитектура и текущий статус — `docs/LEARNING_ENGINE_CONTEXT.md`.

Для отладки есть отдельный dev-клиент и копия мира:

```bash
./tools/setup_debug_world.sh   # run-server/world -> run-debug/saves/LearningDebug
./gradlew runClient -PdebugWorld
```

В игре открой `K` (или введи `/learn` — единственная игровая команда, открывает тот же кодекс; операторам доступен `/learn-debug ...` для отладки/тестов):
`P` — typed recall, `V` — voice recall, `T` — теория/программа, `L` — Grimoire,
`H` — настройки ИИ, `J` — история экзаменов; сброс прогресса — кнопка `Reset` (два клика).

## Записи голоса

По умолчанию аудио никуда не сохраняется. Для угара/отладки включи в
`config/freestyle-client.properties`:

```properties
save_audio=true
```

Тогда:

- твоя собственная запись сохраняется локально в `config/freestyle-recordings/*.wav`;
- если ты хостишь мир, сервер сохраняет **все полученные записи** (твою и друга)
  в `config/freestyle-recordings/server/*.wav`.

На выделенном сервере то же самое включается в `config/freestyle-server.properties`.
Формат: 16 kHz, mono, 16-bit PCM. У друга `save_audio` не обязателен, если хочешь,
чтобы его запись сохранялась у тебя: достаточно флага у хоста.

Важно: если включён AI-судья, аудио всё равно уходит в API (OpenCode/Go, Gemini, Groq).
Локальное сохранение — только твоя копия.

## Языки

Баттл строится по языку **клиента каждого игрока** (`Options → Language`):

- English → `en`
- Deutsch → `de`
- Русский → `ru`

Между игроками действует обычный PvP без рэп-баттла: удар другим игроком наносит
стандартный урон, не запуская испытание.
В дуо можно на разных языках: у каждого свой трек слов-целей; куплеты моба
пока остаются на языке хоста.

Немецкая локализация включает рифмы, дефолтные куплеты, прогрессию, лояльность, UI и
Vosk-модель `vosk-model-small-de-0.15`. Конкретные мобы пока используют немецкие дефолтные
куплеты; полный перевод всех мобов можно добавлять поверх.

## Важные нюансы

- Если экзамен закрылся, а игрок остался «бессмертным» и мобы не начинают экзамен — это зависшее
  состояние `busy`. Серверный watchdog снимает его автоматически; помогает перезаход.
  (Reading/Writing — 70 мин, Listening — 45 мин, босс-экзамен — 90 мин).
- Оригинальный jar и исходный refmap лежат в `reference/` (папка исключена из git).
- Декомпилированный код не идентичен оригинальному: имена локальных переменных потеряны,
  лямбды/синтетика могут выглядеть иначе, форматирование изменено google-java-format.
- Строки `m_7515_`, `m_7975_` в `MobRap` — это намеренные SRG-имена для
  `ObfuscationReflectionHelper`, их нельзя переименовывать.
- В `src/main/resources` лежат большие бинарники (биты, модели Vosk) — это нормально для мода.
- Лицензия мода — проприетарная, см. `LICENSE.txt`. Перед публикацией форка/изменений нужно
  разрешение правообладателя.
- Банк IELTS Speaking расширен до 50 промптов (10 на каждый tier). Последние 8 ID на tier
  не повторяются, история хранится в NBT игрока и не сбрасывается при перезапуске игры.
- Реализация английской обучающей механики намеренно не добавлялась.
