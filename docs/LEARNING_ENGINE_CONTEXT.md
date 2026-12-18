# Learning Engine — контекст, модульная архитектура и текущее состояние

> Рабочая память для продолжения после сброса контекста.
> Ветка: `feat/modular-learning-core`
> Дата обновления: 2026-12-16
> Статус: универсальный learning-движок + режимы EN IELTS / DE Deutsch B1→B2, динамический
> Grimoire, интегрированные моб-экзамены, reward hooks и микро-пак SpellLearn (Forge 47.4.29).
> **Сначала читай `docs/PROJECT_VISION.md`** — это главный источник смысла проекта.


## 0E. Актуальное состояние (2026-12-18, фикс AI-таймаутов OpenCode Go + Google TTS)

- **Почему AI в мире падал в offline-fallback (диагностика по логу):** в `Groq.call` таймаут
  (`HttpTimeoutException`) превращался в `IllegalStateException`, поэтому `chatWithTransientRetry`
  не распознавал его как transient и не делал повтор. У OpenCode Go аудио-судья Speaking делил
  общий бюджет 55 с: этапу распознавания `mimo-v2.6-flash` доставалось 33 с — на реальной
  записи 38 с он честно истёк (`timeout 33.0s`), после чего срабатывал offline pacing fallback.
  Текстовый Writing-судья `deepseek-v4.1-flash` при этом успел за 52.8 с и вернул вердикт.
- **Фикс AI:** таймаут теперь бросает `Groq.Fail(-1, ...)` и считается transient; `unwrap`
  разворачивает `CompletionException`/`ExecutionException`, повтор выполняется один раз (+25 с).
  Для OpenCode Go: аудио-судья — минимум **150 с** общего бюджета (60% распознавание, остаток
  тексту), Writing — минимум **120 с**, проверка ключа — минимум **55 с**. `ClientConfig` дефолты
  таймаутов выровнены на 55/75 с. Тесты `GroqTest`: локальный HTTP-сервер проверяет повтор
  таймаута, отсутствие повтора на 4xx и бюджеты; `docs/OPENCODE_GO.md` обновлён.
- **Google TTS вместо Kokoro:** `IeltsTtsPlayer` больше не запускает `kokoro-tts` daemon
  (`Kokoro-82M`/`kokoro-v1.0.int8.onnx` удалены из кода и прогрева `ClientEvents`). Вопросы
  Speaking и разбор ошибок синтезируются через Google `translate_tts`
  (`https://translate.google.<tld>/translate_tts`, `client=tw-ob`; en → `co.uk`, ru → `ru`),
  текст режется на фрагменты ≤180 символов (`splitGoogleTextChunks`), результат кешируется,
  MP3 декодируется в PCM 24 кГц через `ffmpeg` (или `mpg123`). Локальные Piper/Flite/Narrator
  остаются fallback при недоступности сети/декодера. `ShowHud` пишет `Preparing Examiner Voice
  (Google TTS)...`; тесты `IeltsTtsPlayerTest` покрывают нарезку текста и URI голосов.
  Итого **289 JUnit-тестов**.

## 0F. Актуальное состояние (2026-12-18, консистентный AI Speaking judge + E2E)

- **Причина таймаутов в старом jar:** в логах 20:49–21:06 все длинные Speaking-записи (28–51 с)
  падали в offline pacing fallback: `mimo-v2.6-flash` не успевал за 33 с (старый бюджет 55 с),
  а после успешной транскрипции `deepseek-v4.1-flash` не успевал за 43.5 с. В новом jar бюджет
  уже был поднят до 150 с, но второй этап всё ещё занимал ~40 с.
- **Ускорение и консистентность:** текстовый судья OpenCode Go теперь
  `deepseek-v4.1-flash-fast` (живой замер на IELTS-промпте: ~4–5 с вместо ~40 с), с
  автоматическим fallback на `deepseek-v4.1-flash` при 404/5xx/таймауте. Транскрибация получает
  70% бюджета (до ~105 с), после неё текстовому этапу гарантируется минимум 30 с; повтор после
  таймаута получает +45 с. Клиент больше не отменяет ожидание через 100 с: `Session.AI_WAIT_NANOS`
  = 300 с, что покрывает серверный бюджет + retry/fallback.
- **E2E на длинных записях:** `SpeakingJudgeE2ETest` содержит офлайн-тест полного двухэтапного
  `AiJudge.judge` на 45-секундном WAV через mock OpenCode API и опциональный live-тест
  (`SPELLLEARN_E2E_AUDIO` / `SPELLLEARN_E2E_CONFIG`), который прогнали на 6 длинных WAV
  (41–59 с): все прошли без offline fallback, 22–36 с на запись. В локальном конфиге
  Prism включён `save_audio=true`, чтобы следующие записи сохранялись для повторного E2E.
- **Kokoro окончательно удалён:** код/ресурсы мода без Kokoro, policy-check запрещает его
  возвращение; удалён и локальный кэш `~/.local/share/kokoro-tts` (`kokoro_daemon.py`,
  `kokoro-v1.0.int8.onnx`). Озвучка экзаменатора — Google TTS (en-GB `co.uk` / ru `ru`) с
  Piper/Flite/Narrator fallback.

## 0D. Актуальное состояние (2026-12-18, Active Recall 160+160 слов, Anki-батчи по 20)

- **Словари:** English и German `packs.json` — по **160 слов** (8 батчей × 20). Базовые 52 ID/слова
  сохранены без изменений, добавлено по 108 слов уровня IELTS Academic / Deutsch B1→B2:
  English — abundant, acquire, allocate, assess, comprehensive, demonstrate, evaluate,
  hypothesis, infrastructure, justify и др.; German — der Einfluss, die Entwicklung, die
  Verantwortung, der Klimawandel, die Bewerbung, das Vorstellungsgespräch, beeinflussen,
  entwickeln, vergleichen, verbessern, nachhaltig, außerdem, trotzdem и др. 13 spell-тегов
  сбалансированы (12/13 активаторов на пул). Пересборка —
  `python3 tools/expand_vocab_packs.py`.
- **Anki-батчи и дни:** `WordPlanner.BATCH_SIZE = 20`; `availableWords` отдаёт первый батч (20
  слов), следующий открывается после >=1 верного ответа на каждое слово предыдущего батча
  (legacy-прогресс не скрывает уже затронутые батчи); `currentBatch/batchCount` — для UI.
  `WordPlanner.choose` работает только по доступным словам (locked не попадают в планировщик и
  `WordBindings`), due-повторы важнее fresh; `LearningRules.recordEvidenceCorrect/Wrong` хранит
  дневные интервалы `nextDay` 1/3/6/9/12/14 (ошибка → следующий день). При открытии нового
  батча сервер пишет `[Learning] Dictionary updated: batch X/8 unlocked (...)`, а в Codex
  показывается `Anki ... · Batch X/8` / `Due: ... · Batch X/8 (active/pack words)`.
- **Протокол/контроль:** `LearningNet.VERSION = 8`; `TrackView` расширен
  `packWords/batch/batchCount`, codec round-trip обновлён (`LearningNetCodecTest`);
  `AnkiBatchTest` покрывает старт с 20 слов, разблокировку на 20/40, ошибки, дневные
  интервалы и legacy-прогресс; `LearningContentInvariantsTest` проверяет 160 слов, баланс
  тегов и сохранность базовых ID; `tools/policy_check.py` (`check_vocab_anki_batches`)
  проверяет packs/WordPlanner/сеть/UI/доки. Всего 289 JUnit-тестов.
- **Live UI (2026-12-18, GUI scale 4 → 480×270):** Codex с обоими треками (`race=both`,
  active `de`) показывает `Anki 0/20 · Due 0 · Batch 1/8 · Programm 0/20` в карточках и
  `Due: 0 · Batch 1/8 · 20/160w` в Today's Trial без обрезаний/наложений; скриншот
  `/tmp/ui_codex_batch2.png`. В English-треке legacy-прогресс поднял `Batch 2/8` и
  `40/160 words` (скриншот `/tmp/ui_codex_batch.png`); длинная строка Due была сокращена после
  live-проверки.

## 0C. Актуальное состояние (2026-12-17, расширение English IELTS + реальные PNG Task 1)

- **English IELTS banks расширены и воспроизводимы.** Speaking: **586 промптов, 984 раунда,
  5620 целевых слов** (было 200/360/2080), распределение по тирам `142/142/111/95/96` промптов
  и `142/142/222/190/288` раундов; все 553 вопроса IELTS Liz Speaking Topics 2026 (204 Part 1,
  71 cue card Part 2, 278 Part 3) покрыты без изменения старых `p1_*/p2_*/p3_*` ID и daily plan.
  Reading/Listening: **399 Reading-тестов (1197 секций, 15 960 баллов, 15 644 группы вопросов,
  212 checkbox-групп) и 113 Listening-тестов (452 секции, 4520 баллов, 4312 групп, 165
  checkbox-групп; все 452 секции с рабочим R2-аудио)**. Тесты с контентными картинками (81
  Reading + 133 Listening) и Listening без рабочего аудио (ещё 44) отфильтрованы; в банке нет
  неиграбельных секций. Групповые инструкции (`ExamQuestion.instructions`), `numbers`/`marks`
  для multi-select, таблицы/конспекты/сводки, matching headings, evidence/explanation и
  `ListeningExam.transcript` сохранены; парсеры `tools/scrape_engnovate_site.py` +
  `tools/export_engnovate_ielts.py`.
  Writing: **359 тем** — 32
  Task 1 (реальные PNG-графики) + 327 Task 2: Opinion (Agree/Disagree) 128, Discussion 75,
  Double Question 56, Advantages/Disadvantages 43, Problem & Solution 19, Opinion (Pos/Neg) 7.
  Источники: `ieltsliz.com/ielts-speaking-topics-2026/`,
  `ieltsliz.com/100-ielts-essay-questions/`, `engnovate.com` Academic Writing Forecast Q3/Q2
  2026, `writing9.com/ielts-writing-task-2-topics`. Исходники — `content/ielts-speaking-topics-2026.json`
  и `content/ielts-writing-topics-2026.json`; пересборка —
  `python3 tools/import_ielts_extras.py [--refresh-images]` (детерминированные ID `liz_*`,
  `t1-q3-*`, `t2-q2-*`, `t2-liz-*`, `t2-w9-*`, дедупликация и чистка устаревших PNG).
- **Task 1 показывает настоящие графики.** 32 PNG лежат в
  `src/main/resources/assets/spelllearn/ielts/charts/` (32 уникальных `imageResource` в
  `writing_fallback.json`), `IeltsOfflineBank.WritingExam` получил поле `imageResource`.
  `client/Task1ChartImages` читает PNG из ресурсов через `NativeImage.read` и кеширует
  `DynamicTexture`; `IeltsWritingScreen` рисует вопрос (скрытый `DATA`-блок режется
  `IeltsTask1Chart.stripDataBlock`) и картинку в прокручиваемой панели (scissor), клик по
  графику открывает зум по размеру экрана (клик/Esc закрывают). Синтетические
  `IeltsChartRenderer` и chart-spec удалены; `IeltsTask1Chart` оставлен только для
  `stripDataBlock`. Старые 18 Task 1 сохраняют скрытый `DATA` для текстового AI-судьи.
- **Чистка Writing-банка.** Убраны дубли старых Task 2 (`t2-07..11`, `t2-19..24`) и дубли
  источников (телефонный Task 1, повторы Writing9), поправлены опечатки/пунктуация; ID из
  `daily_plan.json` (`t2-04`, `t2-33`, `t2-maria-prison`, `t1-01` и др.) сохранены.
- **Контроль.** 289 JUnit-тестов: `IeltsTask1ChartTest` декодирует каждый PNG через `ImageIO`
  (размер/сигнатура/уникальность), `IeltsOfflineBankTest` проверяет пороги банков/уникальность
  ID и промптов, `IeltsBankTest` — пороги Speaking и наличие `liz_*`, `NetExamCodecTest` —
  `practicePrompt`; `tools/policy_check.py` проверяет счётчики банков, `imageResource`,
  PNG-файлы, отсутствие `IeltsChartRenderer` и источники в доках.
- **Live UI (GUI scale 4, окно 1920×1080 → 480×270):** `/learn-debug exam writing t1-q3-01`
  открыл Writing Task 1 с реальным графиком (прокрутка слева, scissor, футер `Click chart to
  zoom`), клик по графику открыл полноэкранный зум PNG; `t1-01` (legacy DATA) показывает
  только вопрос + реальную PNG-картинку без DATA-блока. Скриншоты:
  `/tmp/ui_task1_scrolled.png`, `/tmp/ui_task1_zoom.png`, `/tmp/ui_task1_base_scrolled.png`.
  Кнопка `Cancel` у practice-экрана закрывает экзамен без штрафа (`[IELTS] Practice exam cancelled`).

## 0C-II. Актуальное состояние (2026-12-18, полный Engnovate Reading/Listening)

- **Банки Reading/Listening пересобраны с офлайн-сайта (с фильтром неиграбельных тестов).**
  Закешированы 770 страниц и answer API (`external/engnovate/site`, gitignored;
  `tools/scrape_engnovate_site.py`). Экспорт (`tools/export_engnovate_ielts.py`) исключает
  целые тесты с контентными `<img>` (81 Reading и 133 Listening) и Listening-тесты без рабочего
  HTTP-аудио (ещё 44 без пересечения; всего исключено 81 Reading и 177 Listening). Остаётся
  **399 Reading-тестов = 1197 секций / 15 960 баллов / 15 644 группы** и **113 Listening-тестов
  = 452 секции / 4520 баллов / 4312 групп, все 452 секции с R2-аудио**. 40 баллов на тест
  восстанавливаются по `numbers` (у multi-select один объект покрывает 2–5 номеров); все `id`
  и номера 1–40 без пропусков проверяются `IeltsEngnovateBankTest` и
  `IeltsOfflineBankTest`.
- **Сохранённость контента.** Per-question `instructions` (group heading + инструкции/легенды),
  таблицы/конспекты/сводки, matching headings (включая legend в опциях), checkbox-группы
  (`kind="multi"`), ответы/evidence/explanation и Listening `transcript` (452/452) сохранены.
  `IeltsReadingScreen`/`IeltsListeningScreen` показывают групповые инструкции, checkbox-
  мультивыбор с частичным зачётом (`IeltsGrader.scoreQuestion`) и оборачивают длинные
  ответы/заголовки на 480×270.
- **Аудио/картинки.** В банке больше нет неиграбельных секций: все оставшиеся 452 Listening-
  секции имеют рабочие R2 MP3 (проверены HTTP 206 `audio/mpeg`), а тесты с картами, планами,
  диаграммами и picture-choice удалены целиком, поскольку UI пока не рендерит изображения.
  `rawListeningExams()` и `listeningExams()` теперь совпадают по размеру (452).
- **Проверка против сайта и live UI (2026-12-18).** Playwright MCP открыл 5 репрезентативных
  страниц офлайн-сайта (Reading test 1/2, Cambridge 10 GT test 2, Listening test 1/2) и подтвердил
  `h1`, 3/4 секции, 40 номеров, транскрипты, checkbox-группы и тексты вопросов (до фильтрации
  image/audio тестов; live-скриншоты ниже относятся к тому же UI). Live-клиент на
  GUI scale 4 (1920×1080 → 480×270) проверил Reading (multi-select, word-list summary,
  matching headings, partial 1/3 и review), Listening (таблица, notes, plan labels, transcript
  review, кнопки/заголовки без наложений); скриншоты:
  `/tmp/ui_engnovate_reading_multi_480x270_scale4.png`,
  `/tmp/ui_engnovate_reading_review_480x270_scale4.png`,
  `/tmp/ui_engnovate_listening_table_480x270_scale4.png`,
  `/tmp/ui_engnovate_listening_review_480x270_scale4.png`.

## 0B. Актуальное состояние (2026-12-16, раса/домены, UI 480×270, AI fallback, pre-commit)

- **Раса обучения выбирается один раз при первом входе в мир.** `LearnerRace` (`en`, `de`, `both`)
  — единственный источник правды о допустимых треках; `RaceSelectScreen` обязателен и не
  закрывается по Esc (выбор также клавишами `1/2/3`). Сервер принимает `LearningNet.ChooseRace`
  (id 21, `VERSION = 8`), `LearningService.onChooseRace` фиксирует расу в `LearningProfile.race`;
  повторный выбор и `SetProgram` всегда отклоняются (`Race is locked`). `SetTrack` разрешён
  только для `both` (Полиглот); `en`/`de` жёстко привязаны к своему треку.
- **Домены инкапсулированы.** `LearningProfile` (VERSION 2) хранит приватные `EnglishDomain`
  (`TrackState en`, `lastIeltsSessions`, `ieltsSessionsEarned`, `ieltsExampleCounts`,
  `ieltsCategoryCounts`) и `GermanDomain` (`TrackState de`, `courseDone`, `taught`), приватный
  `activeTrack` и race-scoped `rewardLedger` с API `chooseRace/raceChosen/allowsTrack/
  activeTrack/setActiveTrack/english()/german()/track/grantReward/hasReward/rewards()/resetProgress`.
  При выборе расы запрещённый домен обнуляется (`null`) и его награды вычищаются из ledger;
  `grantReward` отклоняет чужие треки. Легаси-JSON v1 мигрирует в v2 с `race=""` (сохраняя
  оба домена до выбора); после выбора остаётся только домен расы. `resetProgress` чистит только
  разрешённые домены, сохраняя расу, активный трек и ledger.
- **UI исправлен под GUI scale 4 (480×270):** `LearningScreen` получил компактную раскладку
  (`compact`), динамическую высоту карточек треков, адаптивные отступы статистики/подсказок,
  однострочные кнопки действий с авто-масштабом подписей; `GrimoireScreen` — компактную шапку,
  динамическую высоту карточек и центрированный scaled-текст; `LearningUi.RpgButton` сам
  масштабирует/скрывает иконку и подпись. Codex больше не показывает переключатель Mode:
  слева внизу статический бейдж `Race: ...`, `G` сообщает о неизменности расы.
- **`IeltsWritingScreen` адаптивный (480×270):** компактные отступы/колонки и высота панелей,
  кнопки раскладываются `layoutButtons()` без наложений (в review скрываются Mode/Next/Forfeit,
  остаются `View: Diff` и `Finish Review & Resolve`), футер и заголовок `ANNOTATED ESSAY`
  переносятся/масштабируются, длинные строки статистики и «Clean run» оборачиваются, у обеих
  панелей есть scrollbar. Live-проверено на 480×270: Writing edit, timeout/offline, review с
  ошибками и аннотациями.
- **AI-проверка (OpenCode Go):** апстрим иногда отдаёт `choices[0].message.content = null`, а
  текст в `reasoning_content`/`reasoning` при `finish_reason=stop` — раньше это давало
  `no text: stop` и «ИИ не подключён». `Groq.completionText` теперь берёт `content`, затем
  `reasoning_content`, затем `reasoning`; `GroqTest.completionTextFallsBackToReasoningFieldsFromOpenCode`
  покрывает оба формата. Ключ OpenCode в `config/spelllearn-client.properties` должен быть
  `oc_sk_...`, модель — `mimo-v2.6-flash` (регистр важен; `MiMo-V2.6-Flash` отклоняется HTTP 400).
- **Бестиарий всех мобов (`M`):** `LearningNet.BestiaryRequest` (id 22) → сервер
  `LearningService.onBestiaryRequest` перебирает `ForgeRegistries.ENTITY_TYPES`, создаёт
  одноразовый server-side instance `type.create(level)` и берёт все типы `instanceof Mob`
  (включая villagers/golems и модовых; `EntityType.getBaseClass()` всегда возвращает `Entity`),
  кэширует список и отдаёт `BestiaryResponse` (id 23) со списком `BestiaryEntry(mobId, tier, wins,
  required, hostile)`; `required = Progress.maxWins(tier, Config.PROGRESSION_WINS)`, `wins` из
  `BattleManager.winsFor` (`spelllearn_wins`), `remaining = max(0, required-wins)`. UI
  `MobGradeScreen` показывает локализованное имя, registry id, threat/role (fallback-грейд по
  tier для неизвестных модовых мобов), `wins/required`, `left N`/`DONE`, общий счётчик
  `EXAMS LEFT` в шапке и футере. Read-only; новых мобов/поведения нет. Протокол `VERSION = 8`.
- **Синхронизация экипированной книги Iron's:** `LearningService` раз в 5 тиков сверяет
  сигнатуру экипированной книги (`IronSpellsBridge.equippedSignature`: Curios → рука →
  инвентарь, современный `irons_spellbooks:spell_container` и legacy `ISB_Spells`) и при
  изменении сам шлёт `Sync`; дополнительно `SyncRequest` (id 24, `PLAY_TO_SERVER`) открывает
  свежий синк при входе в Codex/Grimoire (`LearningClient.requestSync`). Поэтому
  `Grimoire`/`R` сразу видят книгу после экипировки в Curios или взятия в руку.
  E2E-тест `SpellbookSyncEndToEndTest` проверяет NBT книги → сигнатуру → spellLevels/bindings →
  `Sync` пакет.
- **Operator-only debug/test команды:** `/learn-debug` (permission level 2, server-side
  `LearningDebugCommands`): `race reset [player]`, `race set <en|de|both> [player]`,
  `debug on|off [player]`, `arena`, `reset [player]`, `charges <0..5> [player]`,
  `track <en|de> [player]` (только раса `both`), `wins set <mob> <n> [player]`,
  `wins reset [player]`, `bestiary [player]`, `info [player]`, `exam <writing|reading|listening>
  [task1|task2|<promptId>]` (открывает practice-экран для live-проверки). `race reset` очищает домены и
  возвращает экран выбора расы; `race set` принудительно фиксирует расу для теста; `wins set`
  пишет `spelllearn_wins` через `BestiaryProgress` и обновляет бестиарий. Игровая команда остаётся
  одна — `/learn`.
- **Pre-commit шлюз:** `.githooks/pre-commit` (`core.hooksPath=.githooks`) запускает
  `tools/policy_check.py` (удалённые классы/команды, API расы/инкапсуляция, UI/AGENTS, микро-пак,
  квесты, peacefulCombat, доки), `./gradlew spotlessCheck test lint` и
  `tools/ai_precommit_review.py` (отдельный `opencode run --standalone` с `VERDICT: APPROVE/BLOCK`
  по staged diff и инвариантам). Обходить хук запрещено; новые инварианты добавлять в скрипт,
  тесты и `AGENTS.md`.
- **Тесты:** `LearnerRaceTest`, обновлённые `LearningCoreTest` (раса/домены/миграция/ledger),
  `LearningNetCodecTest` (race + ChooseRace), `GroqTest` (reasoning fallback), `RpgTreeConfigTest`.
  UI-правило закреплено в `AGENTS.md` (проверка скриншотами при GUI scale 4 для каждого
  затронутого экрана).

---

## 0. Актуальное состояние (2026-12-15, после фидбэка: без старой рэп-системы, команд и AI-настройки)

- **Старая система рэп-баттла вычеркнута из игры.** English-программа всегда идёт через
  IELTS (`WorldSetup.ielts()` = true), немецкая — через Deutsch-программу. Старые `BattleLog`,
  `TabletScreen`, градусы `-20°/-60°`, PIG, OFFLINE-полоса, Loyalty и куплеты-«баттлы» больше
  не показываются и не пишутся. Клавиша `J` открывает новый `ExamHistoryScreen`: серверный
  `LearningService.onExamHistory` отдаёт `IeltsMistakeTracker.recentHistory` (IELTS Band и
  Deutsch percent, PASS/FAIL, навык, тема/заметка, моб/экзаменатор, дата). `ExamRecord` +
  `ExamHistoryRequest/Response` добавлены в `LearningNet` (version 3). Deutsch-результаты тоже
  пишутся в историю с `program=de`; старые записи без поля читаются как `en`.
- **Команды сведены к одной.** Удалены `FriCommands` (`/fri`, `/ielts`, `/voice`) и всё дерево
  подкоманд `/learn ...`; `LearningCommands` регистрирует только `/learn`, который открывает
  Codex (то же, что `K`). Все действия — кнопками/клавишами: Type `P`, Voice `V`,
  Grimoire `L`, Theory/Programm `T`, Mobs `M`, Stats `S`, AI `H`, история `J`, Reset (два клика).
  Раса выбирается один раз при первом входе; `G` больше не переключает программы.
- **AI настраивается до/вне мира.** `ApiScreen` открывается кнопкой `AI Settings` в главном
  меню (`TitleScreen`), меню паузы (`PauseScreen`), при создании мира (`CreateWorldScreen`)
  через `ScreenEvent.Init.Post`, а также из Codex по `H` и Mods → SpellLearn → Config. В
  `ApiScreen` есть кнопка микрофона; сохранение вызывает `JudgeConfig.load()` сразу, даже когда
  мир ещё не создан, поэтому «Проверить» работает из меню/создания мира.
- **Раса = постоянный режим игры (см. раздел 0B).** При первом входе выбирается `LearnerRace`:
  - `en` (EN · IELTS): моб-экзамены IELTS как раньше; English-домен.
  - `de` (DE · B1→B2): немецкий режим; ближний удар по мобу запускает строгую
    последовательность по 20 урокам `CourseCatalog`. `GermanDomain` хранит `taught` (урок
    объяснён/изучен) и `courseDone` (тест сдан); `learned() = taught ∪ courseDone`, старые
    `courseDone` считаются изученными. Детерминированный `DeutschExamBank.nextTask(...)`:
    (1) первый изученный, но не сданный урок → `stage=test`; (2) иначе первый неизученный урок →
    `stage=lesson`; (3) после всех 20 — повторительный `test` по изученным урокам (ротация по seed).
    Никакой тест никогда не выбирает неизученный урок. IELTS-экзамены, IELTS-план, IELTS-setup и
    импорт IELTS-ошибок этому игроку не показываются. `stage=lesson` открывает
    `DeutschLessonScreen` (объяснение, словарь, транскрипт, советы), завершение урока помечает
    `taught` и выдаёт `onTheory` хук (`course:de:<id>`); `stage=test` открывает экран навыка,
    победа помечает `courseDone` (только для `learned()` урока) и выдаёт `onExam` хук.
  - `both` (Полиглот): доступны оба encapsulated-домена, режим экзамена определяет активный трек
    (переключение кликом/стрелками).
  - Раса фиксируется навсегда; `Mode`/`SetProgram` отклоняются.
  - `BattleManager` роутит DE до `WorldSetup.done`/IELTS; `ActiveExam` хранит `program`,
    `lessonId`, `stage`; `Net.IeltsOpenExam` (VERSION 14) передаёт `program`/`lessonId`/`stage`/
    `practicePrompt` клиенту; `ClientIelts` открывает `DeutschLessonScreen` для `lesson`, а для
    `test` — `DeutschReadingScreen` / `DeutschListeningScreen` / `DeutschWritingScreen` /
    `DeutschSpeakingScreen` из `learning/client/`; для English debug practice `practicePrompt`
    (`task1|task2|<promptId>`) выбирает Writing-промпт.
  - `DeutschExamBank` (pure content) загружает lesson-indexed банк
    (`reading`/`writing`/`speaking`/`listening`), выбирает задачу только из пула нужного урока
    (seed = examId) с fallback на lesson-задания. Reading — кликабельные Richtig/Falsch или
    4 варианта слова; Writing — предложения или эссе; Listening — OGG-аудио + ответы; Speaking —
    свободный ответ по теме, полный Vosk `de` (`vosk_recognizer_new` без грамматики), оценка по
    ожидаемым ключевым идеям и объёму речи; считает writing/speaking score, percent и grading
    аудирования.
- **Deutsch-программа интегрирована, а не отдельная вкладка.** В Codex нет кнопки `B1→B2`;
  German-трек показывает `Programm [T]` (`CourseScreen`) и прогресс `Programm X/20`;
  `Theory/Programm [T]` для DE открывает программу.
- **R без подсказки слова.** `LearningClient.startSpellVoiceCast` не выводит список слов;
  только `Listening...`. Привязки слов живут в Grimoire (`GrimoireScreen`, `L` в Codex) и динамически пересобираются после ошибок, mastery
  и импорта IELTS-ошибок (`LearningService.onAttempt` вызывает `rotateSpellWordsReport`); заклинания берутся из экипированной книги Iron's Spells.
- **Мобы не делают игрока неуязвимым.** В паке `peacefulCombat = false`, `autoChallenge = false`:
  мобы наносят обычный урон; ближний удар игрока по мобу запускает экзамен/тест; лук, магия и
  голосовые навыки наносят обычный урон без запуска ближнего экзамена.
- **Iron's Spells starter books.** Награды Learning Path (Copper/Iron/Gold/Diamond книги)
  выдаются `item`-наградами FTB с NBT-контейнером заклинаний (`magic_missile`, `firebolt`,
  `heal`, `fireball`, `shield`, `lightning_bolt` по тиру), поэтому `B` (колесо) и `U` (каст)
  работают сразу после экипировки (`G` Curios или ПКМ в воздухе). Конфликт `B` с рюкзаком убран:
  `sophisticatedbackpacks.open_backpack` перенесён на `;`, `simplytooltips.cycle_tab` — на `'`.
- **IELTS offline bank очищен.** `IeltsTextSanitizer` убирает битые HTML/XML-фрагменты
  (`ielts_listening_answer_...`, `spellcheck=`, `type="text"`), дублированные инструкции и
  сущности; `IeltsOfflineBank` санитизирует данные при загрузке и отфильтровывает listening-экзамены
  без `audioPath` (раньше был экран «Audio file missing (offline mode)»). Тест:
  `IeltsTextSanitizerTest`.
- **Контекст проекта:** `docs/PROJECT_VISION.md`, репозиторный `AGENTS.md`, skill
  `spelllearn-project` (`~/.config/opencode/skills/spelllearn-project/SKILL.md` и
  `.opencode/skills/spelllearn-project/SKILL.md`).


## 0A. Актуальное состояние (2026-12-15, Iron's spellbook voice-cast + единое дерево)

- **Кастомные 13 навыков и `SpellEffects` удалены.** Вся магия — Iron's Spells. Добавлен
  `learning/server/IronSpellsBridge` (reflection): читает экипированную книгу Iron's из Curios
  (reflection) / руки / инвентаря, парсит NBT `irons_spellbooks:spell_container` (список
  `data`: `id`, `level`, `locked`, `index`) и кастует через `AbstractSpell.attemptInitiateCast`
  с `CastSource.SPELLBOOK` (мана, кулдаун, события Iron's; при отказе Iron's учебный заряд не
  тратится). Имена/описания заклинаний в UI берутся из lang-ключей Iron's
  (`spell.irons_spellbooks.<id>` / `.guide`), клиент не зависит от классов Iron's.
- **`WordBindings` (core) вместо `SpellProgression`.** Для каждого заклинания текущей книги
  выбирается одно уникальное слово активного трека (`spellBindings: spellId -> wordId`) с
  приоритетом слов из ошибок, ротацией от прошлой привязки и предпочтением старых тегов
  (`heal`, `fireball`, `dash`, ...). `V`/typed recall дают заряды, `R` + слово кастует
  заклинание книги. `LearningProfile` очищен от `starterSpell/equippedSpell/spellLevels/trial*`;
  `LearningNet.Sync` теперь несёт `spellLevels` книги, `spellBindings`, `progressPoints`,
  `courseDone` (VERSION 4); пакеты ChooseSpell/EquipSpell/StartSkillTest/CancelSkillTest удалены.
- **Grimoire** (`GrimoireScreen`, `L` в Codex) показывает заклинания экипированной книги,
  их уровень/описание Iron's и динамическое слово-активатор; если книги нет — инструкция
  надеть её в Curios (`G`) или держать в руке. `SkillBookScreen` удалён.
- **Единое дерево Pufferfish `spelllearn` (~203 узла, 274 связи, PoE-стиль)** генерируется
  `tools/generate_rpg_tree.py`: ветки English (Speech/Writing/Reading), Deutsch
  (Artikel/Fälle/Verben), Combat (Blade/Volley/Bulwark), Survival (Vitality/Agility/Fortune),
  Iron's Magic Core (Mana/Precision/Ward) и 9 школ (Fire/Ice/Lightning/Holy/Nature/Blood/Ender/
  Evocation/Eldritch). В каждом колесе 6 малых узлов + notable (cost 3) + keystone (cost 6);
  корень `hub` (cost 1, `starting_points = 1`). Учебные хуки дают очки в `spelllearn`
  (`onMastery/onTheory/onSpellCast/onExam/onDailyGoal`), а `experience.json` с источником
  `pufferfish_unofficial_additions:spell_casting` даёт уровни/очки за каст Iron's заклинаний.
- **Аддон `irons_spells_dynamic_skilltree` удалён из манифеста** (46 jar / 52 мод-контейнера);
  его магические атрибуты перенесены в `spelllearn`, `pufferfish_unofficial_additions` оставлен.
  Старые `config/puffish_skills/categories/en` и `de` удалены; `config.json` содержит
  `["spelllearn"]`. Тест `RpgTreeConfigTest` проверяет атрибуты/связность/размер дерева.
- **Квесты/доки:** quest «Пройти skill test» переименован в голосовой каст Iron's заклинания
  (хук `onSpellCast`, reward hook `REWARD_SPELL_CAST_COMMANDS`); все очки идут в `spelllearn`.
- **Тесты:** `WordBindingsTest`, `RpgTreeConfigTest`, обновлённые codec/core/content тесты;
  всего 260 тестов (см. актуальный прогон ниже).

---

## 1. Рамка проекта

Цель — **не переписать IELTS-мод целиком за один заход**, а выделить новый модульный
learning/RPG слой, который:

- поддерживает несколько языков/предметов;
- даёт каждому игроку свои слова и прогресс;
- связывает активное вспоминание слов с action-спеллами;
- не ломает существующий моб-цикл IELTS.

Текущие приоритеты:

- **IELTS**: экзамен 29.12.2026, нужна практика и исправление ошибок. Скрижали/теория-гейты не нужны.
- **Немецкий**: для друга, экзамен не скоро, нужен future ACQUIRE-режим с теорией/ветками.
- **Моб-цикл**: ближний удар по мобу = экзамен/тест выбранной программы (EN IELTS / DE Deutsch). `BattleManager` сохранён и расширен роутингом программ.
- **Новые мобы/encounter-обёртки не добавлять.**
- **Заклинания:** action-спеллы (13 voice-only навыков) + Iron's Spells для боевой магии.
- **Никаких notes/loot/cases/website/SQLite** на этом этапе.

---

## 2. Модульная структура

Пакеты:

```text
com.spelllearn.mod.learning
  api/       контракты и records: ExerciseType, SpellCatalog, MobGrades,
             LearningPack/WordEntry; ноль Minecraft imports
  core/      профиль, правила, планировщик слов, нормализация, LearningStore
  content/   загрузка JSON-паков; зависит только от api
  adapter/   мосты к legacy: ielts/IeltsWordBridge (единственное место, где learning
             видит старый IELTS-код)
  net/       отдельный Forge SimpleChannel
  server/    Minecraft-адаптер: ServerPlayer, NBT, эффекты
  client/    экраны, HUD, Vosk/voice, key handling
  debug      run-debug world (отладка через кодекс)
```

Правило зависимостей:

```text
content -> api
core    -> api
server  -> api + core + content + net
client  -> api + core + content + net + Minecraft client
net     -> api/core records + Forge networking
```

`api`/`core`/`content` не импортируют Minecraft. Minecraft-классы находятся только в
`server`/`client`/`net`.

### 2.1 API

- `ExerciseType<P,A>` — контракт типа упражнения;
- `Exercise<P,A>` — инстанс с server-side answer key;
- `Evaluation` — результат;
- `ExerciseTypeRegistry` — регистрация типов с защитой от дублей;
- - `MobRole` / `ThreatGrade` / `MobGrade` / `MobGradeService`;
- `DefaultMobGrades` + `MobGradeCatalog` — таблица ролей/силы и read-only Mob Codex
  (dragon/warden/wither/elder guardian/iron golem/blaze/enderman/...);
- `LearningStore` + `InMemoryLearningStore` — граница хранения (в core, не в api).

### 2.2 Core

- `LearningProfile` / `TrackState` / `WordStat` (`ieltsExampleCounts` — fingerprint counts
  импортированных IELTS-примеров для session-aware delta);
- `LearningProfileCodec` — JSON-кодек профиля;
- `AnswerNormalizer` — NFC/lower/trim/whitespace;
- `WordPlanner` — ежедневный Anki-выбор слова: батчи по 20 (`BATCH_SIZE`), первый батч открыт,
  следующий открывается после >=1 верного ответа на каждое слово батча; due-повторы важнее
  fresh-слов; `availableWords/currentBatch/batchCount`;
- `LearningRules` — инварианты зарядов/кулдауна/статистики и дневные Anki-интервалы
  (`nextDay`: 1/3/6/9/12/14 дней, ошибка → следующий день);
- `LearningProgram` — назначение программы игрока: пустой Set = оба трека (default), иначе
  только `en`/`de`; parse/describe/resolveActive (fallback на назначенный трек);
- `WordBindings` — динамическая привязка `spellId -> wordId` для заклинаний экипированной книги
  Iron's (уникальные слова, приоритет ошибкам `wrong > 0`, ротация от прошлой привязки, старые
  теги слов как предпочтение); `WordDifficulty` оценивает слово по длине/числу слов и слот
  сложности; `SpellProgression`/`SpellDefinition`/`SpellCatalog` удалены;
- `LearningRewards` — pure-логика хука наград: подстановка плейсхолдеров
  `{player}`, `{uuid}`, `{track}`, `{word}`, `{word_text}`, `{spell}`, `{level}`, `{node}`,
  `{sessions}`, `{exam_points}`, `{mistakes}`, `{streak}`, `{daily_goal}`, разбиение
  многострочных шаблонов, игнор пустых строк и `#`.

### 2.3 Content

- `LearningCatalog` — загрузка `/assets/spelllearn/learning/packs.json` с сохранением порядка
  треков из JSON (`en`, `de`) для стабильного Codex/sync/fallback;
- `LearningPack` и `WordEntry`.

### 2.4 Server

- `Stats` в кодексе: если planner изменил дневное слово/день, состояние сохраняется и sync-ится;
  при активном cooldown строка показывает `· cooldown Ns` (live: `charges 2 · cooldown 5s`);
- дневной rollover: раз в 1200 тиков сервер проверяет `LearningRules.needsDailyRefresh` для
  назначенных треков и делает sync, если `TrackState.day` устарел (HUD/Codex получают новое
  слово без relog); покрыто тестом;
- `LearningService` — login/sync/attempt/cast/set-track/set-program/theory-progress; профиль в
  `PlayerPersisted.spelllearn_learning` (JSON), кэш по UUID; logout пишет NBT через `persist`
  и реально удаляет профиль из cache (раньше `save` возвращал его обратно); onStopping
  persist-ит онлайн-профили перед `cache.clear()`; sync отдаёт только домены выбранной расы;
  SetTrack/Attempt/Cast/Practice/TheoryProgress для чужого трека отклоняются server-side;
  IELTS auto-import/sync пропускается, если раса не включает `en`;
- `TheoryProgress` в core — prerequisites/unlock/completed count/каскадное переоткрытие
  (без Minecraft imports, не гейтит practice);
- `IronSpellsBridge` — reflection-мост: читает NBT книги Iron's (`spell_container`), ищет книгу
  в Curios/руке/инвентаре, кастует через `attemptInitiateCast(..., CastSource.SPELLBOOK)`;
  собственных эффектов больше нет (`SpellEffects` удалён);
- `progressPoints(track)` = `mastered/3 + ieltsSessionsEarned` для EN (без теории,
  practice-first) и `completedTheory + mastered/4` для DE (используется как метрика прогресса
  в Codex); кастомных навыков/skill test больше нет;
- Voice-only spells: в `TrackState.spellBindings` у каждого трека привязки
  `spellId -> wordId` для заклинаний **экипированной книги Iron's Spells**. **Вызов:** `R`
  (`quickCast` → `startSpellVoiceCast`) слушает микрофон с грамматикой из слов, привязанных к
  заклинаниям книги; слово не показывается; распознанный текст уходит пакетом `VoiceCast`
  (id 17). Сервер (`onVoiceCast`) матчит его через `AnswerNormalizer.matchesAnySpoken` с
  привязанным словом, проверяет lock/charges/cooldown, списывает 1 заряд через `beginCast`,
  применяет Iron's-заклинание через `IronSpellsBridge.cast` (мана/кулдаун книги, события
  Iron's). `V` и
  typed recall — обычное вспоминание: +2 заряда, **без авто-каста**. `ensureSpellBindings`
  инициализирует/валидирует все 13 привязок в `sync`/`onAttempt`/`onVoiceCast`/
  `onStartSkillTest`; `rotateSpellWordsReport` пересобирает все 13 привязок после успешного
  импорта IELTS-ошибок и возвращает отчёт
  `Spell words changed: ...` в чат. В debug (`Cast`) по `R` остаётся debug cast экипированного
  навыка; постоянная HUD-плашка слева сверху удалена (`ClientEvents` больше не регистрирует
  `learning_hud`, подсказки — actionbar/чат);
- SRS/мастерство (Anki-батчи): `WordPlanner` делит словарь на батчи по 20; стартует первый
  батч (20 слов), следующий открывается, когда каждое слово текущего батча получило >=1
  верный ответ (legacy-прогресс сохраняет уже затронутые батчи); при открытии нового батча
  сервер шлёт `[Learning] Dictionary updated: batch X/8 unlocked`; `WordPlanner` учитывает
  `nextDay` (не повторяет future-слова в тот же день),
  приоритет: due ошибки > due повторение > due mastered > fresh; при ошибке слово сразу меняется
  на другое (`chooseExcluding`), чтобы нельзя было скопировать ответ; `streak` растёт не чаще
  раза в календарный день (`lastStreakDay`), интервалы `1/3/6/9/12/14` дней; mastery = streak 3;
- дневные цели: EN 8 верных recall/день, DE 5; при достижении — полное восстановление зарядов,
  рост `dayStreak` и хук `onDailyGoal`;
- reward hooks: `Config.REWARD_*_COMMANDS` (списки строк `[learningRewards]`) выполняются
  server-side с permission 4 на `onFirstCorrect` (один раз на трек, ledger `recall:<track>`),
  `onMastery` (только один раз на слово, `masteryRewarded`), `onTheory` (только один раз на
  ноду, `theoryRewarded`, плюс требуется верный guided-practice ответ на `practiceWordId`),
  `onSpellCast` (первый голосовой каст Iron's заклинания), `onExam` (`{exam_points} = sessions*2`),
  `onDailyGoal`; команды логируются,
  ошибки не ломают learning-flow; `BattleManager` не тронут;
- баттлы/IELTS не изменяются.

### 2.5 Net

Отдельный канал `spelllearn:learning`, version `3` (добавлены exam history packets):

- S2C `Sync` / `Feedback`;
- C2S `Attempt` / `Cast` (debug) / `VoiceCast` (id 17, track + распознанное слово) / `SetTrack` /
  `SetProgram` / `TheoryProgress` / `Stats` / `Reset` / `ChooseSpell` (id 13) /
  `StartSkillTest` (id 14) / `Practice` / `Arena` / `SetDebug` etc.;
- `Sync` несёт `spellLevels`, `starterSpell`, `equippedSpell`, `progressPoints`, `trialTrack`,
  `trialSpell`, `trialSuccesses`, `trialRequired`, `spellBindings` (активный трек: spell -> word);
  `TrackView` также содержит `totalWords`, `mastered`, `due`, `dailyCorrect`, `dailyGoal`,
  `dayStreak`; есть 3-арг и 11-арг compat-конструкторы; пакеты `CancelSkillTest` (id 15) и
  `EquipSpell` (id 16) проходят codec-тесты.

`TrackView` не содержит правильное слово: только `wordId`, `prompt`, `spell`, `charges`,
`theoryDone` (ids завершённых theory-нод для quest book), `cooldownRemainingMs` (клиент считает
локальный deadline и показывает таймер в HUD/SpellCastScreen).

### 2.6 Client

- `/learn` — единственная игровая команда: открывает Codex (`K`); подкоманд нет. Серверное
  operator-only дерево `/learn-debug ...` (permission 2) предназначено только для отладки/тестов;
- `Race: ...` в Codex — постоянная раса (не переключается); `both` переключает активный трек кликом/стрелками;
- `Stats [S]`, `Mobs [M]`, `AI [H]`, `Type [P]`, `Voice [V]`, `Grimoire [L]`,
  `Theory/Programm [T]`, `J` — история экзаменов; кнопка `Reset` требует второго клика
  (`Confirm reset?`) и сохраняет `rewardLedger`;
- новые IELTS-сессии импортируются автоматически при входе и раз в минуту (в DE-режиме импорт
  IELTS отключён);
- `ieltsExamDate` в конфиге (`YYYY-MM-DD`) включает `D-N`-обратный отсчёт в Codex (EN);
- `R` = голосовой каст заклинания (в debug-профиле — debug cast); `V` = voice recall (не кастует);
  `K` = Learning Codex, `L` = Spellbook Grimoire;
- RPG-интерфейс: общий `LearningUi` (тёмные панели с бронзовой рамкой, орнаменты, бейджи,
  прогресс-бары, кристаллы зарядов, иконки предметов, `RpgButton`) + `LearningUi.RpgButton`;
- `LearningScreen` (Codex): рамка-заголовок с D-N, левая панель треков-карточек (заряды,
  дневная цель, mastered/due/streak/theory), правая панель «Today's Trial» с крупным prompt,
  кристаллами, барами, skill progress, trial-бейджем и 4 RPG-кнопками (Type/Voice/Skill/Theory);
  footer: Program, Stats, Mobs, Close; авто-обновление после Sync;
- `GrimoireScreen` (Spellbook Grimoire): заклинания экипированной книги Iron's, по 4 карточки
  на страницу (2×2), название/уровень/описание из lang Iron's, слово-активатор; листание
  кнопками/колесом/стрелками; карточка содержит иконку-рамку, имя, звёзды уровня, описание,
  эффект с учётом уровня/сложности, слово-активатор, требование прогресса, прогресс-бар и
  кнопку `Choose starter` / `Unlock test` / `Test LvN` / `Progress X/Y` / `MAX`; в шапке —
  переключение трека, счётчик открытых навыков и trial-бейдж; `Cancel test` в футере;
- `TheoryScreen`: RPG-книга с левой колонкой глав-медальонов (номер, ✓/▶/·/×, статус),
  правой панелью текста со статус-бейджем, guided-практикой, скроллом и thumb-полосой;
  кнопки Practice/Mark done/Close; `MobGradeScreen`: RPG-бестиарий с threat-бейджами,
  полосами прокрутки, чередующимися строками и подсветкой боссов; `SpellCastScreen`:
  центральная панель «Word Ritual / Skill Trial» с иконкой, крупным prompt, кристаллами,
  cooldown/trial-бейджами, полем ввода и кнопками Ritual/Close;
- `SpellCastScreen.onSync` обновляет prompt/charges после server Sync, не только после
  `onFeedback` (иначе после успешного recall экран показывал старое слово до переоткрытия);
- immediate feedback показывает `message` (без дублирования expected, если оно уже в message)
  и `Example: ...` под кнопками; для voice/hotkey (вне SpellCastScreen) пример добавляется
  отдельным Notice `Example: ...`; обычный Backspace удаляет один символ, Ctrl+Backspace очищает
  поле (live: `enviromentx` → Backspace → `Not quite`, Ctrl+Backspace → `environment` → `Correct`);
- `TheoryScreen`: ветки с prerequisites, `↑/↓` — темы, `C` — Mark done/Reopen (server-authoritative),
  `P`/кнопка Practice — guided typed recall конкретного `practiceWordId` темы через C2S `Practice`
  (сервер пиннит `state.wordId` на сегодня и синкает prompt; после верного ответа обычный planner
  продолжает); closed/locked тема показывает, что закончить первым, Practice не блокируется теорией;
  длинный title и guided line переносятся по ширине панели; в заголовке `THEORY BOOK · DE · X/12`;
  при открытии книги авто-выбирается первая доступная незавершённая тема
  (`TheoryProgress.recommendedIndex`), если все завершены — первая; live-проверено: заголовок
  `0/12`, 12 кнопок без наложений (включая `Вопросы: W-слова...` и `Сравнение: Komparativ...`),
  title-wrap `Падежи` на 2 строки, `STATUS: LOCKED`, guided practice `друг (der)`; ранее проверены
  Adjektiv (`de-artikel, de-faelle`, guided `быстрый`) и guided practice `друг (der)`;
- `LearningClient` voice/actionbar; постоянная HUD-плашка слева сверху удалена; `startVoice` (V)
  показывает над хотбаром `Say EN: <prompt>`, `startSpellVoiceCast` (R) — `Voice cast — say:
  Dash: ... · Haste: ... · Prospect: ...`; низкая уверенность/тишина показываются в actionbar
  без штрафа; серверный feedback остаётся в Notices;
- typed recall: server-authoritative, immediate feedback; SpellCastScreen показывает
  `IELTS focus: ARTICLE_A_AN` (и др. `errorCategories` текущего слова), live-скриншот;
  live-проверено: неверный `enviroment`
  → `Not quite. Correct answer: environment` (charges 3→2), затем Backspace и верный
  `environment` → `Correct: environment. +2 charges · Prospector's Chant cast` (charges 2→4);
  цепочка `environment → receive → necessary → business` прошла, `receive` дал `Haste Rune cast`,
  `necessary` — `action on cooldown`, `business` — `Prospector's Chant cast`; следующий prompt
  `отдельный` = `Word Dash`, HUD 5 charges / DEBUG;
- voice recall: existing Vosk, grammar = lowercase-нормализованные слова текущего пакета
  (`Voice.normalizeGrammar`, иначе немецкие `Apfel`/`Haus` игнорируются словарём Vosk);
  `Voice.joinWords` склеивает токены многословных фраз (`mit dem bus`), цикл слушает до 3.5с,
  но после первого final ждёт ещё 450мс (успевает продолжить фразу и отвечает ~1.2–1.5с);
  unit-тест на joinWords (finals + partial fallback); после ошибки загрузки модели следующий
  `V` (voice recall) повторяет `loadAsync` (без restart); `logout()` прерывает активный voice-thread,
  callback проверяет player/connection (нет attempt/notice после выхода из мира); live voice
  recall EN ранее проходил; live-проверен выход из мира во время LISTENING без attempt;
  Codex показывает `Race: BOTH`;
- voice не оценивает spelling — это отдельное правило; `matchesSpoken` покрыт тестами
  (`uben`≈`üben`, `strasse`≈`Straße`), live EN voice recall после изменения работает;

---

### 2.7 Deutsch B1 → B2 course (Vlad Popov program)

- `content/Deutsch-B1-B2-Plan.md` — исходная программа (24 недели, 20 уроков, 2 пробных
  экзамена, приложения A–F); `tools/generate_deutsch_course.py` парсит её в
  `src/main/resources/assets/spelllearn/learning/course_de_b1_b2.json` (20 lessons, 5 extras,
  24 plan rows, ~450 vocab items, listening questions/answers pairs, speaking tasks/phrases)
  и при `--audio` генерирует немецкие OGG через Piper (`de_DE-thorsten-medium`, 20 файлов в
  `assets/spelllearn/learning/course/audio/`, ~5.7 МБ).
- `content/Aufnahmetest-Studienkolleg-100-Tests.md` — исходник 100 тестов (уровни A2–C1,
  1071 пропуск, ответы и объяснения). `tools/generate_deutsch_exam_bank.py` объединяет его с
  планом и `course_de_b1_b2.json` в `src/main/resources/assets/spelllearn/deutsch/deutsch_exam_bank.json`:
  каждый элемент помечен `lessonId` урока курса: 120 reading-экзаменов (20 уроков Richtig/Falsch,
  97 утверждений + 100 тестов Studienkolleg с 1071 вопросом и 4 вариантами ответа), 300
  writing-заданий (предложения и эссе по тестам/плану), 189 speaking-заданий (свободные темы,
  монологи/диалоги/графики с `expectedKeywords`) и 20 listening-экзаменов (аудио/вопросы уроков +
  доп. вопросы).
- `CourseCatalog` (content) загружает JSON без Minecraft-зависимостей; `CourseCatalogTest`
  проверяет 20 уроков (8 B1 + 10 B2 + 2 C1), 24 строки плана, 5 extras, непустые listening
  вопросы/ответы/транскрипты, наличие OGG-ресурсов, speaking tasks/phrases и словарь.
- На мобе `DeutschExamBank.nextTask(catalog, taught, courseDone, seed)` задаёт stage/урок;
  `readingExamForLesson` / `writingTaskForLesson` / `speakingPromptForLesson` /
  `listeningExerciseForLesson` выбирают задачу строго из пула этого урока (seed = examId), при
  отсутствии банка экраны откатываются к lesson-заданиям (`readingQuestions`, `writingTask`,
  `speakingPrompt` из speaking tasks/лексики, `lesson.listening()`). `DeutschReadingScreen`
  показывает текст и кликабельные варианты (Richtig/Falsch или 4 слова) с разбором после `Abgeben`;
  `DeutschSpeakingScreen` пишет свободную речь до 25 с, распознаёт полным Vosk `de` без грамматики
  и оценивает покрытие ключевых идей + объём, без повтора фраз.
- `GermanDomain.taught` (объяснённые уроки) и `courseDone` (сданные тесты) сохраняются в
  JSON-профиле (Gson, legacy `courseDone` тоже считается изученным). `Sync.courseDone` несёт
  `learned()` для UI курса; C2S `CourseProgress` (id 18) через
  `LearningService.onCourseProgress` помечает урок как `taught` (или сбрасывает `taught` и
  `courseDone`); завершение урока один раз запускает `onTheory`-хук (`rewardLedger` ключ
  `course:de:<id>`). `LearningService.onDeutschExamResult` принимает stage: `lesson` → `taught`,
  `test` → `courseDone` только для изученного урока.
- Клиент: `CourseScreen` (RPG-читалка: 20 уроков + 5 extras, конспект и словарь, отметка урока),
  `CourseListeningScreen` (`IeltsAudioPlayer` + извлечённый из jar OGG через `CourseAudio`,
  вопросы/транскрипт/ответы, Play/Pause/-10s/Restart), `CourseSpeakingScreen` (задания, фразы,
  Vosk `de` проверка через `SpeechMatch`, запись до 60 c через `Mic` и воспроизведение через
  `IeltsSpeechPlayback`); вход из Codex — `Programm [T]`, кнопки `Hören`/`Sprechen` в программе.

## 3. Текущий контент

`src/main/resources/assets/spelllearn/learning/packs.json`:

- `en` — **160** английских слов (52 базовых/IELTS + 108 новых B2/C1 Academic: abundant, advocate,
  coherent, comprehensive, demonstrate, evaluate, hypothesis, infrastructure, justify и др.;
  включая IELTS Task 1/2: fluctuate,
  plummet, surge, plateau, proportion, respectively, exceed, mitigate, exacerbate, detrimental,
  ubiquitous, disparity, viable, incentive); у неоднозначных есть `accept` (`according to`,
  `for instance`, `though`, `happened`, `rise`, `soar`, `plunge`);
- `de` — **160** немецких слов/фраз (52 базовых + 108 новых B1→B2: Einfluss, Entwicklung,
  Verantwortung, Nachhaltigkeit, Bewerbung, Vorstellungsgespräch, beeinflussen, entwickeln,
  vergleichen, verbessern, außerdem, trotzdem и др.); существительные требуют артикль (`der Apfel`, `das Haus`, ...),
  у фраз есть `accept` с `ich ...`/`zur Schule` и т.п.; `AnswerNormalizer` снимает хвостовую
  пунктуацию и кавычки;
- каждое слово: `id`, `word`, `prompt`, `example`, `spell`;
- опционально `errorCategories` — нормализованные IELTS-категории для grammar-pattern adapter:
  `ARTICLE_A_AN`, `WORD_CHOICE`, `LINKING_COHESION`, `GERUND_INFINITIVE`, `PASSIVE_MISSING_BE`,
  `SV_AGREEMENT`, `TENSE_ASPECT`, `PRONUNCIATION`, `TASK_ACHIEVEMENT`; `SPELLING` намеренно не
  используется как blanket-тег: spelling-ошибки маппятся точечно через text/fix matching
  (`sociaty`→society, `rehabilitaion`→rehabilitation и т.д.);
- `spell` — legacy-тег пула слов (`dash`, `haste`, `prospect`, `heal`, `shield`, `fireball`,
  `frost`, `leap`, `lightning`, `veil`, `lumen`, `strength`, `tide`) — по 4 слова на тег; теперь
  используется как предпочтение при привязке слов к Iron's-заклинаниям книги;
- новые английские слова закрывают грамматические ошибки и legacy typos: `society`, `although`,
  `however`, `therefore`, `invest`, `punish`, `student`, `reduce`, `increase`, `overview`,
  `rehabilitation`, `according`, `addition`, `instance`, `among`, `threat`, `educate`.

Дополнительно `theory.json` содержит 12 немецких theory-нод с ветками:
артикли → падежи → предлоги и артикли → порядок слов → глаголы → модальные глаголы/Perfekt,
плюс союзы после порядка слов, Adjektivdeklination (после артиклей/падежей), отделяемые/
неотделяемые приставки (после глаголов), W-вопросы (после порядка слов) и Komparativ/Superlativ
(после Adjektiv). У нод есть `prerequisites` и `practiceWordId`
(связанное слово из `de` пака); progress хранится в `TrackState.theoryDone` и профиле. Это
quest-book/ACQUIRE-слой; английский theory не навязывает, а теория не гейтит practice/спеллы.

### Микро-пак SpellLearn

- `micro-pack/manifest.json` — закреплённые 12 основных модов + 16 QoL-модов + 17 библиотек +
  локальный `spelllearn-1.0.0.jar` (46 jar / 52 mod-контейнера с jar-in-jar; e4mc 6.2.3 —
  singleplayer-only, env client required / server unsupported); Forge `47.4.29`,
  Minecraft `1.20.1`; Modrinth CDN + FTB maven. QoL: JEI, JER, JEP, Mouse Tweaks, AppleSkin,
  Controlling, Waystones, Nature's/Explorer's Compass, Jade Addons, Carry On, Polymorph,
  Crafting Tweaks, Sophisticated Backpacks, Comforts, e4mc.
- `micro-pack/overrides/config/spelllearn-common.toml` — reward hooks: `onFirstCorrect` (квест
  610...2), mastery/theory/onSpellCast → +1 очко `puffish_skills points add {player} spelllearn 1`,
  exam → `{exam_points}` = sessions×2,
  daily goal → +1 очко и квест 610...7; плюс `ftbquests change_progress {player} complete
  <questId>`; `autoChallenge = false`, `peacefulCombat = true`.
- `micro-pack/overrides/config/puffish_skills/` — свои деревья `en` (Speaking/Writing/Reading)
  и `de` (Artikel/Fälle/Verben) по 18 нод (стоимость 1/2/3/5/4/6 = 63 очка на дерево) с
  Pufferfish Attributes/Iron's атрибутами; конфиг версии 3.
- `micro-pack/overrides/config/ftbquests/quests/` — две главы:
  - `Learning Path` (`learning.snbt`, 6 `custom`-квестов): первый правильный ответ → Copper
    Spell Book (610...2), дневная цель → Iron Spell Book (610...7), mastery (3 дня) → Diamond
    Spell Book (610...6), теория → 2× Common Ink (610...3), голосовой каст Iron's → Gold Spell Book
    (610...4), IELTS-сессия → 2× Rare Ink (610...5); `type: "item"`,
    `default_autoclaim_rewards: enabled`; id `6100000000000002..7`;
  - `Гайд по паку` (`mod_guide.snbt`, 20 квестов на русском) с `checkmark`-заданиями и
    `item`-наградами; id `7100000000000100..0113`; всего 2 главы / 26 квестов;
  - live: production server и тестовый клиент — `Loaded 1 chapter groups, 2 chapters, 26
    quests`, книга открывается по `Z`, галочка завершает квест (`Quest completed!`),
    item-награда приходит предметом (`Reward Collected! Bread`), вкладка Rewards показывает
    иконку/тултип (Rare Ink); хуки `ftbquests change_progress` закрывают Learning Path.
- `micro-pack/overrides/config/puffish_skills/categories/de/definitions.json` — `de_faelle_2`
  даёт `+10% ranged damage` вместо бесполезного melee attack damage; `en/category.json`
  синхронизирован с реальными наградами.
- `micro-pack/overrides/options.txt` — разведены конфликты клавиш (Pufferfish `O`, Iron's wheel
  `B`, spellbook cast `U`, Cataclysm chest/boots `I`/`M`, FTB Quests `Z`), `enableVsync:false`
  (на XWayland иначе зависает `glfwSwapBuffers`), `onboardAccessibility:false`; JEI `R`/`U`/`A`
  работают в контексте GUI_HOVER и не мешают `R`/`U` в мире.
- `tools/build_micro_pack.py` — скачивает/проверяет хеши, ставит инстанс ElyPrism
  `SpellLearn`, собирает `build/micro-pack/SpellLearn-1.0.0.mrpack`, пишет `LOCKFILES.txt`.
- Live-проверено (обновление QoL): 52 мода загружено (46 jar + jar-in-jar), JEI работает в
  инвентаре, FTB Quests синхронизирует обе главы (2 chapters / 26 quests) и
  выдаёт item-награды; production dedicated server с 46 jar стартует без ошибок.
  Ранее live-проверено в `SpellLearn`: 31 мод загружен, мир создаётся, `K` открывает наш Codex,
  `O` — Pufferfish's Skills, теория начислила очко `de`, нода «Der / Die / Das» открылась
  (`+2 max health`, атрибут `22.0`, `Points left: 1→0`), FTB-квест закрылся хуком
  (`Progress has been changed!`), FTB-книга открывается (`/ftbquests open_book`).
  После design-итерации live: обновлённый HUD (`LEARN · DE · 3 charges · today 0/5`),
  SkillBook с `Equip`/progress-порогами и без спойлера активаторов, выбор Word Dash экипировал
  его; неверный ответ `x` на «Haus» показал `Not quite. Correct answer: Haus` + пример и сменил
  слово на «находить»; FTB Quests загрузил 4 `custom`-квеста без ошибок.

---

## 4. Инварианты, закреплённые тестами

- пакеты `en`/`de` загружаются, id/words уникальны;
- каждый `spell` существует в `SpellCatalog`;
- `TrackView` не содержит ответа (`word`/`answer`/`answerKey`);
- начальные заряды = 3, максимум = 5, минимум = 0;
- успех добавляет 2 заряда, но не выше 5;
- ошибка снимает заряд, но не ниже 0, сбрасывает streak и ставит review на следующий день;
- mastery определяется `streak >= 3`, а не `wrong == 0`: слова с прошлыми ошибками (включая
  IELTS-импорт) становятся mastered после трёх верных подряд; сброс streak снимает mastery;
  `WordPlanner` даёт mastered-бонус по `streak >= 3`;
- `LearningStats` включает `inProgress` (не mastered, nextDay в будущем): инвариант
  `total = fresh + due + mastered + inProgress`; `compact()` показывает `in-progress N` только
  если N>0; live-проверено: импорт `punish` → correct → stats `new 29 · due 0 · mastered 0 ·
  in-progress 1` → ещё 2 correct → `new 29 · due 0 · mastered 1` без `in-progress`, current
  переключился на свежее слово;
- кулдаун истекает ровно в `cooldownUntilMs` (inclusive);
- `LearningRules.beginCast` атомарно списывает заряд и ставит кулдаун; в обычном flow его
  вызывает `onVoiceCast` после проверки совпадения закреплённого слова/charges/cooldown;
  применяет эффект с учётом сложности слова; `onCast` в normal возвращает подсказку voice-only,
  в debug кастует equipped; `cooldownRemainingMs` clamped ≥0 и проходит в `TrackView`;
- feedback каста пишет `Spell LvN [Difficulty] cast. -1 charge · cooldown Ns`; после ротации
  приходит чат-отчёт `Spell words changed: Word Dash: old → new [Easy]; ...`;
- debug-режим: HUD показывает `[R] debug cast`, клиент не блокирует каст при 0 зарядах и не
  показывает cooldown; live-проверено: 3 платных каста (charges 3→0) → debug-профиль →
  `Debug cast: Prospector's Chant` (без списывания заряда);
- Vosk grammar нормализуется в lowercase и дедуплицируется (`Voice.normalizeGrammar`);
- `WordPlanner` стабилен в пределах дня, предпочитает слово с ошибками, уважает `nextDay`
  (future-слова не повторяются в тот же день), bonus-практика начинается с least-practiced
  (`min correct`) и не зацикливается благодаря `chooseExcluding` после каждого верного ответа;
  daily goal засчитывает только первое верное слово за день (`lastCorrectDay`), поэтому один
  `Apfel` через Practice не закрывает 5/5;
- миграция старых профилей: `ensure()` идемпотентно добавляет `theoryDone` в `theoryRewarded`
  и помечает `masteryRewarded=true` для слов со `streak >= 3` (закрыт повторный фарм наград);
  `onSetProgram` сбрасывает привязки слов при смене трека; `IeltsWordBridge` берёт не более 2 категорийных слов на
  категорию за сессию, выбирая слова с меньшим streak (text-матчи сохраняются все);
- `LearningProfileCodec` делает round-trip;
- `AnswerNormalizer.matchesSpoken` vs `matches`: только voice игнорирует потерянные умлауты/ß,
  typed spelling остаётся строгим;
- `InMemoryLearningStore` изолирует игроков;
- `DefaultMobGrades` разделяет роль и силу: blaze/enderman — key, warden/wither/elder guardian — boss,
  iron golem — strong, chicken — ambient;
- `MobGradeCatalog` содержит ровно 10 известных записей и не создаёт новых сущностей;
- `ExerciseTypeRegistry` запрещает дубли и делегирует evaluate;
- **boundary test**: `api`/`core`/`content` не импортируют Minecraft; `api` не зависит от core/content;
  `core` не зависит от server/client/net; `content` зависит только от api;
- `LearningNet.TrackView`/`Feedback`/`TheoryProgress` проходят round-trip через `FriendlyByteBuf`;
- German theory загружается (12 нод), prerequisites существуют, граф ацикличен, ветки есть;
  Adjektiv/Präfixe/Fragen/Komparativ имеют корректные prerequisites и guided-practice words;
- `TheoryProgress`: нода открывается только после всех prerequisites, completed count игнорирует
  stale ids, переоткрытие каскадно снимает зависимые ноды; English theory пустая (не навязываем);
- профиль сохраняет `theoryDone`, старый JSON без этого поля мигрирует в пустой Set;
- SRS/anti-exploit инварианты: future-слова не повторяются в тот же день; due-ошибки приоритетнее
  due-повторения, due-mastered и fresh; `streak` растёт максимум раз в день и только когда
  `nextDay <= day` (досрочный fallback-повтор не приближает mastery); ошибка исключает текущее
  слово из следующего промпта; mastery/theory/spellcast/daily-goal награды одноразовые через
  `rewardLedger`, который Reset в Codex не очищает (`masteryRewarded`/`theoryRewarded`
  мигрируют в ledger идемпотентно); IELTS-результаты пишутся в историю даже при 0 ошибок;
  voice threshold `avg(conf) >= 0.65`; `accept` проверяется через
  `AnswerNormalizer.matchesAny`/`matchesAnySpoken`;
  `IELTS`-импорт не сбрасывает streak уже mastered слов; daily goal срабатывает один раз в день
  и строит `dayStreak`;
- `WordBindings`: `chooseBindings` (одно уникальное слово на заклинание книги Iron's,
  приоритет ошибкам, слоты сложности Easy/Medium/Hard, ротация от предыдущего слова,
  предпочтение старым spell-тегам), `boundSpellForWord`, `boundWord`, `WordDifficulty`;
  `Sync.spellBindings`/`Sync.spellLevels` codec round-trip; `VoiceCast`/`Cast` codec round-trip;
- `RpgTreeConfigTest`: единая категория `spelllearn`, 203 узла, 274 связи, все атрибуты Iron's/
  Pufferfish валидны, граф связный от корня `hub`, `experience.json` использует
  `pufferfish_unofficial_additions:spell_casting`;
- контент: EN **160** слов, DE **160** слов/фраз, 8 батчей по 20 (52 базовых сохранены,
  +108 подобраны под B1→B2/IELTS); 13 spell-тегов сбалансированы (12/13 активаторов на пул);
  все 12 DE theory
  `practiceWordId` существуют; English theory пустая (practice-first, без теории-гейта);
- `LearningCatalog.packs()` сохраняет порядок `en`, `de` (не зависит от hash-порядка Map.copyOf);
- `LearnerRace`/`LearningProfile`: раса выбирается один раз (`chooseRace`), чужие домены
  обнуляются, `SetProgram` отклоняется, `SetTrack` разрешён только `both`; награды скоупятся
  по треку; легаси-v1 мигрирует с обязательным выбором расы;
- `SetProgram` и `Practice` пакеты делают round-trip через `FriendlyByteBuf`;
- German theory: у всех 12 нод `practiceWordId` существует в `de` паке; pinned guided word
  переопределяет planner на текущий день (`WordPlanner.choose` возвращает `state.wordId`);
- `TheoryProgress.recommendedIndex`: первая незавершённая разблокированная нода, иначе первая
  незавершённая, иначе 0/-1 для пустого списка;
- `ieltsCategoryCounts`: категория с 12 одинаковыми examples и `totalCount` 12→13 даёт delta 1
  даже когда fingerprint-counts не меняются; первый импорт без истории категорий не дублирует
  examples; неизменный total не синтезирует лишних; поле сохраняется/мигрирует в профиле;
- integration-тест `IeltsRefineEndToEndTest`: реальный `IeltsMistake.detectOfflineWritingMistakes` →
  `IeltsMistakeTracker.recordSession` (файлы на диске) → `IeltsMistakeImport` delta →
  `IeltsWordBridge` → целевые English words; вторая реальная сессия импортирует только 1 новый
  mistake и не возвращает старые;
- `IeltsWordBridge` находит `enviroment` → `environment`, `sociaty` → `society`,
  `rehabilitaion` → `rehabilitation`, `accoding` → `according`, `amon` → `among`, `tret` → `threat`,
  `in addiction` → `addition`, `fot instance` → `instance` и импортирует IELTS-ошибки в word priority;
  live-проверено после расширения: `EN · total 37 · new 37`;
- `IeltsMistakeImport` строит fingerprint counts по immutable полям example (category/date/skill/
  quote/fix/reason) и отдаёт только unseen delta; повторный пример из той же сессии отличается
  count-ом, старые examples при новой сессии не переимпортируются; `ieltsCategoryCounts` хранит
  lifetime `CategoryStat.totalCount` и ловит повтор, когда recentExamples уже насыщены лимитом 12
  (`unseenForSnapshot` синтезирует newest example категории, если total вырос сильнее, чем видны
  новые fingerprints);
- grammar-паттерны: категория ошибки (`PASSIVE_MISSING_BE`, `SV_AGREEMENT`, `LINKING_COHESION`,
  `GERUND_INFINITIVE`, `WORD_CHOICE`, `TASK_ACHIEVEMENT` и др.) маппится на слова с
  `errorCategories`, результат дедуплицируется с text-матчами; алиасы вроде `SV` нормализуются;
- теги `errorCategories` в контенте канонические (UPPER_SNAKE) и только из известного набора;
- `SPELLING`-категория не импортирует слова blanket-ом: `fromCategory(SPELLING)` пуст, а
  конкретные опечатки (`sociaty`, `rehabilitaion`) дают свои слова через text matcher;
- импорт IELTS-ошибок использует только adapter, не тянет `BattleManager` в core;
- повторный login/тик не дублирует импорт: `lastIeltsSessions` + `ieltsExampleCounts` хранятся в
  профиле; тик проверяет новые сессии раз в 1200 тиков, а `IeltsImportPolicy` покрыт тестом;
  live-проверено: analytics-файл создан после входа, на tick 1200 пришло
  `[Learning] IELTS mistakes imported: 1 word(s).`;
- после Reset counts текущего snapshot сохраняются, поэтому старые examples не
  импортируются заново, а новые mistakes следующей сессии импортируются только как delta.

---

## 5. Проверка

На текущем состоянии:

```bash
JAVA_HOME=/usr/lib/jvm/java-17-temurin ./gradlew spotlessApply test lint
```

Результат: `BUILD SUCCESSFUL`.
Тесты: **260/260 passed, 0 failed**.
Lint: Spotless + Checkstyle прошли.

Полный `./gradlew build` прошёл; jar: `build/libs/spelllearn-1.0.0.jar` (~231 MB),
внутри есть `assets/spelllearn/learning/packs.json`, `theory.json` (12 нод) и все learning-классы
(`LearningProgram`, `TheoryProgress`, `LearningService`, `WordBindings`, `LearningRewards`,
`GrimoireScreen`, `SpellCastScreen` и т.д.).

Dedicated server smoke test: `timeout 90s ./gradlew runServer` после всех learning-изменений
дошёл до `Done (3.437s)! For help, type "help"` без ошибок learning-слоя; процесс убит
таймаутом (exit 124 — ожидаемо).

---

## 6. Что НЕ сделано / следующие шаги

1. **IELTS Refine adapter**: авто-импорт при входе/раз в минуту импортирует ошибки
   в English words; text-матчи, grammar-категории и session-aware delta работают (live-проверено
   в debug-мире); edge-case saturated recentExamples (12 одинаковых) закрыт через lifetime
   `CategoryStat.totalCount` и покрыт тестами; реальный legacy Writing practice exam live-проверен:
   письменный экзамен (Writing в Codex/на мобе) → Task 1 Table → Submit Essay → offline judge → `IeltsMistakeTracker`
   (6 mistakes, 5 категорий: SV_AGREEMENT×2, GERUND_INFINITIVE, ARTICLE_A_AN, PASSIVE_MISSING_BE,
   SPELLING) → импорт обработал 8 words, stats `EN · total 30 · new 22 · due 8`.
   Осталось: аналогичный live-прогон Speaking с голосом/судьёй.
2. **German theory/quest book**: 12 theory-нод, ветки/prerequisites, persisted progress, guided
   practice word на каждую тему (live-проверено `Падежи → друг (der) → Freund → Correct`) и Practice
   уже есть; дальше — калибровка контента под ученика/программу и больше guided practice.
3. **Permanent race per player**: `RaceSelectScreen` при первом входе; `LearnerRace`
   (`en|de|both`) фиксируется навсегда, `SetProgram` отклоняется, чужие треки/награды/поля
   изолированы (`LearnerRaceTest`), `both` переключает активный трек кликом/стрелками.
4. **Bestiary integration**: read-only `MobGradeScreen` показывает **всех** зарегистрированных
   `Mob`-типов через серверный `BestiaryResponse`, с `wins/required/remaining` из
   `BattleManager`/`Progress.maxWins`; `DefaultMobGrades` даёт fallback-грейд по tier для
   неизвестных модовых мобов. Новые обёртки/encounters запрещены.
5. **Voice reliability**: Vosk grammar и задержка; тестировать en/de в живой игре.
6. **Полный Gradle multi-module split** не делался; сейчас модульность через пакеты/контракты
   и boundary-тест. Выносить в `:learning-api`, `:learning-core` и т.д. — после стабилизации.
   Legacy `BattleManager`/IELTS-экраны пока остаются в старом пакете и не переписаны на модули.
7. **Live UI runClient** проверен: Codex/Stats/Theory Book/Practice/SPELL RECALL,
   ветки Theory (`STATUS LOCKED/AVAILABLE/DONE`, `C` Mark done → sync/Reopen, client-block на locked),
   `S` (stats) с `theory 1/8` после отметки темы; IELTS auto-import на login,
   delta (1 новый word вместо reimport старых), clean session без новых mistakes и stats
   `EN · total 30 · new 28 · due 2`; Reset сбрасывает заряды (2→3), cooldown и theory
   (1/8→0/8); quick cast реально кастует (`Prospector's Chant cast. -1 charge`); voice EN/DE
   загружает модель, слушает ~3.5s и завершается `I did not hear a word.` без зависания,
   German grammar больше не даёт Vosk warnings; реальный voice recall проверен end-to-end через
   PipeWire loopback (`learn_sink.monitor` + piper TTS «environment»): Vosk распознал слово,
   сервер ответил `Correct: environment. +2 charges · Prospector's Chant cast`, HUD показал 5 charges
   и Notice `Example: We must protect the environment.`; typed recall показывает `Example: I receive
   a letter every week.` под кнопками после неверного `recieve` (live-скриншот),
   и следующее слово; live-проверены все action-спеллы: `Prospector's Chant` (recall),
   `Haste Rune` (DE quick cast и EN recall), `Word Dash` (debug cast), плюс `Mob Codex` (all registered mobs,
   role/threat/power, кнопка Close) и Codex Program button (`both/en/de`). Для повторного прогона voice:
   `pactl load-module module-null-sink sink_name=learn_sink`,
   `pactl set-default-source learn_sink.monitor`, затем во время `V` проиграть WAV через
   `paplay --device=learn_sink`. Live-проверена NBT-персистентность после полного Save & Quit →
   повторного входа: сохранились `Mode: DE`, `charges 2`, `theory 1/10`; переключение на `en` отклонено,
   Codex показывает только Deutsch с `Program: de`. Live реальный Writing exam: экран
   `IELTS WRITING · vs Practice Mode`, Task 1 Table, Submit Essay → `Saved essay copy:
   config/ielts-essays/...` → analytics JSON session=1, mistakes=6 → авто-импорт:
   `[Learning] IELTS mistakes imported: 8 word(s).` и
   `EN · total 30 · new 22 · due 8 · charges 3`.
8. **Program UI**: в Learning Codex есть кнопка-цикл `Program: both|en|de`; live-проверено
   `Program: both → en → de → both`, список треков и active track обновляются после sync.
9. **Notes/loot/cases/website/SQLite** — отложено.

---

## 7. Важные архитектурные решения

- **Server authority**: ответы, заряды, прогресс, касты — сервер.
- **Клиент — view/input/cache**, не источник правды.
- **Immediate feedback** для typed/voice recall; сервер отвечает сразу.
- **Spelling только typed input**, не STT: voice attempt (`source=1`) сравнивается через
  `AnswerNormalizer.matchesSpoken` (fold umlauts `ü→u`, `ß→ss`), typed остаётся строгим
  `AnswerNormalizer.matches`;
- **Voice-only Iron's spells**: у каждого заклинания экипированной книги одно закреплённое
  слово; `R` слушает голос и при совпадении слова тратит 1 заряд и кастует заклинание через
  Iron's API (мана/кулдаун книги); `V`/typed recall не кастуют. Слова пересобираются из ошибок
  после ошибки / IELTS-импорта, различаются по сложности, а в чат выводится отчёт об изменении
  привязок. Кастомных 13 навыков и `SpellEffects` нет.
- **Кулдаун**: learning-cooldown сброшен, Iron's кулдаун/мана — штатные.
- **Не трогать `BattleManager`** и IELTS-экраны без отдельного решения.
- **No new mobs/encounters**.
- **Content in JSON**, profile in NBT; external DB — через `LearningStore`.

---

## 8. Отдельный debug-клиент и мир

```bash
./tools/setup_debug_world.sh   # копирует run-server/world в run-debug/saves/LearningDebug
./gradlew runClient -PdebugWorld       # рабочая папка run-debug, quickPlaySingleplayer LearningDebug
```

Команды для визуальной проверки:

```text
K — Codex (трек, Mode, Type P, Voice V, Theory T, Grimoire L, Stats S, Mobs M, AI H, History J)
/learn — открыть тот же Codex
```

`run-debug/` добавлен в `.gitignore`; сам мир не коммитится.
`-PdebugWorld` переключает workingDirectory на `run-debug` и quickPlay в `LearningDebug`;
обычный `./gradlew runClient` остаётся на `run/`.

Визуальная проверка в этой сессии: клиент запускался в `:1`, HUD показывал
`LEARN · English — Active Recall · 3 charges / Say: окружающая среда`; debug-арена
в singleplayer после фикса доступа тоже доступен.

## 9. Команды

```bash
JAVA_HOME=/usr/lib/jvm/java-17-temurin ./gradlew compileJava
JAVA_HOME=/usr/lib/jvm/java-17-temurin ./gradlew test
JAVA_HOME=/usr/lib/jvm/java-17-temurin ./gradlew spotlessApply
JAVA_HOME=/usr/lib/jvm/java-17-temurin ./gradlew lint
JAVA_HOME=/usr/lib/jvm/java-17-temurin ./gradlew build
JAVA_HOME=/usr/lib/jvm/java-17-temurin ./gradlew runClient
```

Ветка:

```bash
git checkout feat/modular-learning-core
```

Последние commits: `62223b1` (engine), `03c4562` (module boundary test),
`ee8a093` (README + test count), `a1cde6d` (IELTS focus tags),
`669f26e` (spell skill-tree progression + Skill Book).

---

## 9. Как продолжать после сброса контекста

1. Прочитать этот файл.
2. Проверить `git status`, последние коммиты.
3. Запустить `./gradlew test` и `./gradlew lint`.
4. Не переписывать `BattleManager` без явной миграционной задачи.
5. Следующий правильный шаг — IELTS adapter и/или German theory, а не новые мобы.
