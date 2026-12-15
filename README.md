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

Собран лёгкий RPG-микро-пак вокруг learning-мода: **13 основных модов + 15 QoL-модов + 17 библиотек + наш jar = 46 jar**.
Инстанс ElyPrism: `FreestyleRPG` (Minecraft 1.20.1, Forge 47.4.29).

```bash
elyprismlauncher -d ~/.local/share/ElyPrismLauncher --launch FreestyleRPG -a ArturoPro
```

Состав: Pufferfish's Skills + Attributes (свои деревья `English — IELTS Guild` и
`Deutsch — Lernpfad`), Iron's Spells 'n Spellbooks + Dynamic Skill Trees, FTB Quests
(две главы: `Learning Path` и обучающая `Гайд по паку` на 20 квестов), Better Combat +
Simply Swords, Dungeons and Taverns, L_Ender's Cataclysm, Jade, Embeddium, FerriteCore,
ModernFix, а также QoL-набор: JEI + JER/JEP, Mouse Tweaks, AppleSkin, Controlling/Searchables,
Waystones, Nature's/Explorer's Compass, Jade Addons, Carry On, Polymorph, Crafting Tweaks,
Sophisticated Backpacks, Comforts. Точный список, ссылки, клавиши и настройка — в
`micro-pack/README.md`.

Связка учёбы и RPG:

- награды задаются серверными командами в `[learningRewards]` файла `config/freestyle-common.toml`
  (`onMastery`, `onTheory`, `onSkillTest`, `onExam`, `onDailyGoal`; плейсхолдеры `{player}`,
  `{track}`, `{word}`, `{spell}`, `{level}`, `{node}`, `{sessions}`, `{exam_points}`, `{mistakes}`,
  `{streak}`, `{daily_goal}`); награды идемпотентны, теорию нельзя прокликать без guided practice;
- mastery слова (3 верных ответа в разные дни, только когда `nextDay <= day`) / теория /
  skill test / новый IELTS-сеанс / дневная цель → очки `puffish_skills points add` в ветку
  `en`/`de` + автозакрытие квеста FTB Quests (квесты типа `custom`); все награды идут через
  `rewardLedger` и не повторяются после `/learn reset confirm`;
- FTB Quests выдаёт награды штатными `item`-наградами (иконка и название предмета, а не
  `Command: give ...`); вторая глава `Гайд по паку` — 20 обучающих квестов с галочками по всем
  модам и QoL-механикам пака;
- Pufferfish-деревья дают реальные атрибуты (здоровье, скорость, броня, spell power, мана и т.д.);
- прогрессия спеллов: EN — `mastered/3 + IELTS sessions`, DE — `theory + mastered/4`;
  каждый активный спелл закреплён за одним словом (`TrackState.spellBindings`): Dash выбирает
  Easy-слово, Haste — Medium, Prospect — Hard. **Вызов спелла:** нажми `R`, произнеси
  закреплённое слово (подсказка со словами появляется над хотбаром) — сервер проверит слово,
  спишет 1 заряд, поставит кулдаун и применит эффект. Голосовое вспоминание `V` и typed recall
  просто дают +2 заряда и **не кастуют** (никакого старого авто-каста). Слова-привязки
  собираются в первую очередь из ошибок (`wrong > 0`), а после skill test и импорта ошибок
  IELTS все три спелла пересобираются на новые слова; в чат выводится отчёт
  `Spell words changed: Word Dash: old → new [Easy]; ...`. Сложность слова слегка усиливает
  эффект (Dash velocity, Haste длительность, Prospect радиус), Dash даёт 2с Slow Falling;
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
- Добавлены JUnit 5-тесты на текущую декомпилированную логику и learning-модуль (227 тестов).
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

Подробнее про структуру, настройки и первый код: `docs/DEVELOPMENT.md`.
Подключение OpenCode Go и выбор модели для транскрибации: `docs/OPENCODE_GO.md`.

## Learning engine (экспериментально)

Модульный слой не заменяет моб-цикл и IELTS: моб по-прежнему запускает экзамен, а learning-слой
даёт отдельную активную тренировку слов.

- `/learn` — открыть кодекс;
- `/learn en` / `/learn de` — переключить трек;
- `/learn program en|de|both` — назначить программу игроку (какие треки ему доступны и синкаются);
  `/learn program` без аргумента показывает текущую программу;
- `/learn help` — краткая подсказка по клавишам и командам;
- `/learn type` — typed recall;
- `/learn theory` — немецкий theory/quest book: 12 тем с ветками/prerequisites, persisted прогресс,
  у каждой темы своё guided-practice слово (`Practice`/`P` открывает typed recall именно его),
  `C` — отметить/переоткрыть тему; (`↑/↓` — темы);
- `/learn skills` — Skill Book: один бесплатный стартовый спелл, прокачка за progress
  (EN: `mastered/3 + IELTS sessions`; DE: `theory + mastered/4`) и сданный skill test из
  **уже виденных** слов-активаторов; в карточках видны голосовое слово-привязка и его сложность
  (`Easy`/`Medium`/`Hard`), кнопка `Cancel test`, прогресс и дневная серия видны в HUD/Codex;
  тест переживает смену дня/входа; `/learn stats` показывает теорию, сегодняшнюю цель и streak;
  при наличии `ieltsExamDate` в конфиге HUD/Codex показывают `D-N` до экзамена;
- ответы принимают `accept`-альтернативы (`according to`, `for instance`, `ich habe gelernt` и
  т.д.), игнорируют хвостовую пунктуацию/кавычки; немецкие существительные требуют артикль
  (`der Apfel`, `das Haus`, ...);
- `/learn cast` — голосовой каст активного спелла (нажми `R` и произнеси закреплённое слово; в debug — debug cast);
- `/learn sync` — импортировать ошибки IELTS в English word priority (также автоматически при входе);
  импорт session-aware: старые examples не переимпортируются, только новые/повторные mistakes;
  грамматические категории ошибок (`SV_AGREEMENT`, `PASSIVE_MISSING_BE`, `LINKING_COHESION` и др.)
  подтягивают целевые слова через `errorCategories`;
- `/learn mobs` — Mob Codex с ролями и threat-грейдами;
- `/learn stats` — сводка mastery/review по активному треку;
- `/learn reset` — показать предупреждение; `/learn reset confirm` — сбросить learning-прогресс
  (журнал уже выданных наград `rewardLedger` сохраняется, чтобы нельзя было фармить очки);
- `/learn voice` — голосовое вспоминание (Vosk; grammar нормализуется в lowercase, EN/DE;
  не проверяет spelling, только слово/произношение; многословные фразы склеиваются, при низком
  `conf < 0.65` ответ не отправляется и заряд не штрафуется);
- `R` — голосовой каст активного спелла: нажми и произнеси одно из закреплённых слов
  (в debug-режиме — debug cast экипированного спелла);
- `V` — голосовое вспоминание слова (не кастует; просто recall и заряды);
- `K` — открыть Learning Codex (внутри `L` — Skill Book, `T` — теория, `G` — программа);
- `L` в Codex — Skill Book; награды за вехи настраиваются в `config/freestyle-common.toml`;
- `O` — Pufferfish's Skills в микро-паке, `Z` — FTB Quests, `R`/`U`/`A` — JEI
  (рецепт/применение/закладка при курсоре на предмете в интерфейсе); в Theory Book текст
  скроллится колесом мыши, а `C` (Mark done) требует сначала верно отработать guided-слово через `P`.

Контент: `src/main/resources/assets/freestyle/learning/packs.json` (51 английское слово с
grammar-тегами и IELTS Task 1/2 лексикой + 38 немецких слов/фраз с артиклями, падежами,
предлогами, Perfekt и модальными конструкциями).
Заряды: 0..5, успешный recall даёт +2, голосовой каст (`R`) тратит 1. Action-спеллы:
`Word Dash`, `Haste Rune`, `Prospector's Chant` — voice-only и привязаны к словам-ошибкам.
Постоянная HUD-плашка слева сверху убрана; подсказки голоса и каста показываются над хотбаром.
Подробная архитектура и текущий статус — `docs/LEARNING_ENGINE_CONTEXT.md`.

Для отладки есть отдельный dev-клиент и копия мира:

```bash
./tools/setup_debug_world.sh   # run-server/world -> run-debug/saves/LearningDebug
./gradlew runClient -PdebugWorld
```

В игре:

```text
/learn arena       # построить тестовую площадку (нужен оператор)
/learn debug on    # бесплатные касты для проверки эффектов
/learn debug off
/learn theory      # немецкий theory book
/learn skills      # дерево/книга навыков и тесты спеллов
```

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

- Если экзамен закрылся, а игрок остался «бессмертным» и мобы не начинают баттл — это зависшее
  состояние `busy`. Помогает `/ielts reset`; серверный watchdog снимает его автоматически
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
