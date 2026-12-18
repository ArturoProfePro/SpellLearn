# Разработка

Практическая шпаргалка для контрибьюторов и ИИ-агентов. Полный свод правил —
[`../AGENTS.md`](../AGENTS.md) и [`PROJECT_VISION.md`](PROJECT_VISION.md).

## Требования и быстрый старт

- JDK **17**, Python 3.11+.
- Один раз после клонирования: `git config core.hooksPath .githooks`.
- Для локального AI-review в pre-commit нужен `opencode` CLI (модель переопределяется
  `PRECOMMIT_AI_MODEL`); без него хук намеренно блокирует коммит.

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-temurin
export PATH="$JAVA_HOME/bin:$PATH"

./gradlew compileJava                  # быстрая компиляция
./gradlew spotlessApply                # форматирование Java/misc
./gradlew spotlessCheck test lint      # формат, JUnit 5, Checkstyle
./gradlew build                        # jar -> build/libs/spelllearn-1.0.0.jar
python3 tools/policy_check.py          # детерминированные проверки инвариантов
python3 tools/build_micro_pack.py --no-install  # mrpack + TLauncher zip + SHA256SUMS
```

## Архитектура

- `com.spelllearn.mod.learning` — универсальный learning-движок:
  - `core`: `LearnerRace` (`en`/`de`/`both`), `LearningProfile` с приватными `EnglishDomain` и
    `GermanDomain`, `WordBindings`, планировщики слов/теории;
  - `content`: каталоги `packs.json`, `theory.json`, `course_de_b1_b2.json`;
  - `adapter/ielts`: импорт ошибок IELTS в словарь;
  - `server`: `LearningService` (синк, награды, экзамены), `IronSpellsBridge` (reflection к
    Iron's Spells/Curios), `BestiaryProgress`, `LearningDebugCommands` (`/learn-debug`);
  - `net`: `LearningNet` (SimpleChannel, `VERSION = 8`, пакеты `Sync`, `SyncRequest` id 24,
    `BestiaryRequest/Response` 22/23, `ChooseRace` 21 и др.);
  - `client`: Codex, Grimoire, SpellCast, Theory/Course, MobGrade, RaceSelect, API screens.
- `com.spelllearn.mod.battle` — логика IELTS/Deutsch: банки, скоринг, ошибки, тайминги, `Verses`/
  `RhymeBank` (исторические хелперы, используемые тестами/старым контентом).
- `com.spelllearn.mod.client` / `server` — Minecraft-экраны и события; `BattleManager` —
  серверный цикл экзаменов/боёв, `WorldSetup` — настройки мира и расовый setup, `AiJudge`/`Groq` —
  AI-судья (fallback `content → reasoning_content → reasoning`).
- `voice/` и `audio/` — Vosk-распознавание с бандлом моделей и TTS/аудио.
- `migration/LegacyMigration` — односторонняя совместимость со старыми данными FreestyleRPG:
  ключи `PlayerPersisted` (`freestyle_*` → `spelllearn_*`), конфиги/каталоги `freestyle-*` →
  `spelllearn-*`, `spelllearn_world` и прогресс Pufferfish
  (`puffish_skills:freestyle` → `puffish_skills:spelllearn`). Покрыто `LegacyMigrationTest`.

Границы модулей закреплены `LearningModuleBoundaryTest`: `learning.api/core/content` не должны
импортировать Minecraft; `learning` не должен импортировать legacy `BattleManager`, а
`BattleManager` не должен импортировать `learning`.

## Как добавить изменение

1. Java-логика: сервер — источник правды; клиент отправляет intent, сервер валидирует, сохраняет
   в `PlayerPersisted.spelllearn_learning` и шлёт `Sync`.
2. Меняешь сетевой пакет — подними `LearningNet.VERSION`, обнови `LearningNetCodecTest` и
   `docs/LEARNING_ENGINE_CONTEXT.md`.
3. Добавляешь поле/API профиля — держи домены приватными и добавь жёсткий JUnit-тест в
   `LearnerRaceTest`/`LearningModuleBoundaryTest`.
4. UI: проверяй скриншотами вживую при GUI scale 4 (`480×270`); компактные отступы, перенос/
   масштабирование текста, кнопки без наложений.
5. Контент:
   - Deutsch: редактируй `content/Deutsch-B1-B2-Plan.md`, затем
     `python3 tools/generate_deutsch_course.py` (не править только JSON вручную);
   - Active recall словари: `packs.json` (160 EN + 160 DE слов, 8 батчей по 20); пересборка
     `python3 tools/expand_vocab_packs.py` (правит `packs.json`, сохраняя базовые 52 слова и ID);
     планировщик `WordPlanner` — Anki-интервалы по дням + батчи по 20;
   - English IELTS banks: источники `content/ielts-speaking-topics-2026.json` и
     `content/ielts-writing-topics-2026.json`; пересборка
     `python3 tools/import_ielts_extras.py [--refresh-images]` (Task 1 PNG-графики кладутся в
     `src/main/resources/assets/spelllearn/ielts/charts/`; синтетический `IeltsChartRenderer`
     удалён и запрещён policy-check);
   - старые хелперы IELTS speaking: `tools/expand_ielts_speaking_bank.py` /
     `expand_speaking_dynamic.py`; Reading/Listening Engnovate: `tools/scrape_engnovate_site.py`
     кеширует все 480 Reading + 290 Listening страниц/ответов в gitignored
     `external/engnovate/site`, затем `tools/export_engnovate_ielts.py` пересобирает
     `reading_fallback.json`/`listening_fallback.json`, отбрасывая тесты с контентными
     картинками и Listening с нерабочим аудио: **399/1197 Reading и 113/452 Listening** секций
     (по 40 баллов на тест; все 452 Listening-секции с R2-аудио);
   - дерево: `tools/generate_rpg_tree.py` → 203 узла / 274 ребра в
     `micro-pack/overrides/config/puffish_skills/`.
6. Квесты: `micro-pack/overrides/config/ftbquests/quests/chapters/*.snbt`; награды только
   нативные `item`, не `command`/`xp`.
7. Обнови доки (`README.md`, `docs/*`, `micro-pack/README.md`/`INSTALL.md`), `policy_check.py`
   и тесты, если меняется инвариант. Прогони полный pre-commit.

## Сборка и релиз

```bash
python3 tools/build_micro_pack.py --no-install
```

Собирает:
- `build/micro-pack/SpellLearn-1.0.0.mrpack` (Prism/Modrinth);
- `build/micro-pack/SpellLearn-TLauncher-1.0.0.zip` (TLauncher);
- `build/micro-pack/SHA256SUMS`;
- обновляет `micro-pack/LOCKFILES.txt`.

Локальная установка: `python3 tools/build_micro_pack.py` (Prism root по умолчанию
`~/.local/share/ElyPrismLauncher` или переменная `PRISM_ROOT`). Для деплоя на сервер копируй jar
и изменённые overrides в каталог сервера, перезапусти и проверь лог (Pufferfish, 26 квестов,
отсутствие ошибок). Пути и профили в документации — через плейсхолдеры, не хардкодь личные
директории.

## Тесты и отладка

- `./gradlew test` — 260+ тестов, включая `LearningModuleBoundaryTest`,
  `SpellbookSyncEndToEndTest`, `IeltsRefineEndToEndTest`, `IeltsWritingPacingTest`,
  `WorldSetupTest`.
- Локальный клиент: `./gradlew runClient` (папка `run/`); сервер: `./gradlew runServer`.
- Отладочные команды (permission 2): `/learn-debug info|race reset|set|debug on|off|arena|reset|charges|track|wins set|reset|bestiary`.
- Зависший экзамен: клиент отправляет abort при закрытии Reading/Listening/Writing, сервер
  снимает `ActiveExam` по таймауту (`ExpiringMap`: 70/45/90 мин), `/learn-debug reset` помогает
  оператору. Подробнее — `docs/LEARNING_ENGINE_CONTEXT.md`.

## Полезные заметки

- Не переименовывай SRG-методы (`m_7515_`, `m_7975_`) в `MobRap.java` и `@Shadow`-поля миксинов
  без сверки с official mappings.
- Большие бинарники (Vosk-модели, `.ogg`) уже в git; не добавляй `dist/`, `build/`, логи,
  скачанные архивы и ключи.
- API-ключи хранятся только в пользовательских `config/spelllearn-client.properties` /
  `spelllearn-server.properties`; никогда не логируй и не коммить их.
