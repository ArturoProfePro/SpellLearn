# Разработка

Краткая шпаргалка для работы с проектом, если Java — не основной язык.

## Главные команды

```bash
JAVA_HOME=/usr/lib/jvm/java-17-temurin ./gradlew build   # собрать jar
JAVA_HOME=/usr/lib/jvm/java-17-temurin ./gradlew test    # прогнать тесты
JAVA_HOME=/usr/lib/jvm/java-17-temurin ./gradlew runClient
```

`build` также запускает тесты, Spotless и Checkstyle. Если не хочешь каждый раз проверять всё:

```bash
./gradlew compileJava   # только компиляция
./gradlew test          # только тесты
./gradlew spotlessApply # автоформатирование
```

## Куда что класть

- Новая игровая логика, не зависящая от Minecraft, — в `com.freestyle.mod.battle` или новый
  подпакет. Такие классы проще всего покрывать JUnit-тестами.
- Клиентские экраны и HUD — в `com.freestyle.mod.client`.
- Серверные события и менеджеры — в `com.freestyle.mod.server`.
- Сетевые пакеты — в `com.freestyle.mod.net`.
- Новые миксины — в `com.freestyle.mod.mixin`, затем добавить класс в `freestyle.mixins.json`.
- Тексты и переводы — в `src/main/resources/assets/freestyle/lang/*.json`.
- Контент (куплеты, рифмы, биты) — в `src/main/resources/assets/freestyle/`.

## Как добавить настройку

Настройки мода уже собраны в `Config.java`:

1. Добавь поле `BooleanValue` / `IntValue` / `DoubleValue`.
2. Опиши его в `static { ... }` через `builder.define(...)`.
3. Используй значение в логике через `.get()`.
4. Перезапусти клиент/сервер — Forge создаст `config/freestyle-common.toml`.

## Как добавить тест

1. Создай класс в `src/test/java/com/freestyle/mod/...` с суффиксом `Test`.
2. Поставь `@Test` на метод.
3. Используй `assertEquals`, `assertTrue`, `assertNotNull` из JUnit 5.
4. Запусти `./gradlew test`.

Тесты не должны запускать Minecraft-клиент. Если класс тянет `ResourceLocation`, `Component` и
подобное — часто это работает, но лучше выносить чистую логику в отдельный класс.

## Проверка в игре

- `./gradlew runClient` — dev-клиент, отдельная папка `run/`, не ElyPrism.
- Для ElyPrism: собери jar и положи в `minecraft/mods` инстанса **1.20.1 + Forge 47.x**.
- Логи ElyPrism: `~/.local/share/ElyPrismLauncher/instances/<instance>/minecraft/logs/latest.log`.
- Логи dev-клиента: `run/logs/latest.log`.

### Если ElyPrism не ставит Forge 1.20.1

Ошибка `Processor failed, invalid outputs` для `client-...-slim.jar` / `client-...-extra.jar` —
это не мод. Установщик Forge 1.20.1 сверяет SHA1, и на Java 17 хеши не совпадают. Запусти
установщик Forge на **Java 8** (игра при этом всё равно работает на Java 17), либо используй
уже подготовленный инстанс `FreestyleDev`.

## Языки

Язык баттла берётся из клиента игрока (`Options → Language`): `en`, `de`, `ru`.
Немецкий пак лежит в `assets/freestyle/{lang,rhymes,verses}/de*`, модель Vosk —
`vosk-model-small-de-0.15`. В PvP каждый игрок читает на своём языке. В дуо у каждого
свой трек слов-целей; куплеты моба пока на языке хоста. Если добавляешь новый язык — смотри
`Lang.of`, `Verses.fallback`, `RhymeBank.groups`, `BattleManager.progress`, `Loyalty.pool`,
`Voice.MODELS` и `BattleManager.startDuo` (смешанный трек слов).

## Записи голоса

`save_audio=true` в `config/freestyle-client.properties` сохраняет твой ход в
`config/freestyle-recordings/*.wav`. Если ты хостишь мир — `ServerJudge` сохраняет все
полученные записи в `config/freestyle-recordings/server/*.wav`. На выделенном сервере флаг
берётся из `config/freestyle-server.properties`. По умолчанию выключено. AI-судья всё равно
отправляет аудио в выбранный API.

## Полезные места в текущем коде

- `FreestyleMod` — регистрация конфига, сетевых пакетов, событий.
- `server/BattleManager` — основной цикл баттла.
- `battle/BattlePlan` — план боя (моб, тир, язык, раунды).
- `battle/RhymeBank` — подбор рифмующихся слов.
- `battle/Round` — тайминги, попадания, оценки, очки.
- `battle/Verses`, `battle/Progress` — тексты куплетов и прогрессия.
- `voice/Voice`, `voice/Mic`, `voice/LibVosk` — распознавание речи.
- `client/Session`, `client/ClientBattle` — клиентская сессия боя.
- `server/AiJudge`, `server/PvpJudge` — судейство.

## Банк вопросов IELTS Speaking

- `src/main/resources/assets/freestyle/ielts/prompts_en.json` — 10 промптов на каждый tier
  (всего 50). Формулировки оригинальные, в стиле Part 1 / Part 2 / Part 3.
- `IeltsBank.RECENT_KEEP = 8`: последние 8 ID на каждый tier не повторяются.
- История хранится в NBT игрока (`PlayerPersisted`, ключи `freestyle_ielts_recent_1..5`),
  поэтому перезапуск игры не сбрасывает разнообразие.
- `IeltsBank.hasPromptId()` проверяет, что все `speakingIds` из `daily_plan.json` существуют;
  это покрыто `IeltsBankTest.everyDailyPlanSpeakingPromptExists`.
- Добавить новую пачку вопросов: отредактируй `tools/expand_ielts_speaking_bank.py`, запусти
  `python3 tools/expand_ielts_speaking_bank.py`, затем `./gradlew test`.

## Зависший экзамен и «бессмертие»

Если экран экзамена закрылся, а сервер не получил результат, игрок остаётся в состоянии
`busy`: мобы не могут начать баттл, а входящий урон отменяется. Это выглядит как бессмертие.
Защита теперь трёхуровневая:

1. **Клиент:** `Reading`, `Listening` и `Writing` всегда отправляют `aborted`, если экран
   закрывается до результата. Особенно важно для Writing: раньше закрытие во время
   `awaitingVerdict` не отправляло ничего.
2. **Серверный watchdog:** `ActiveExam` и `BossGauntlet` живут в `ExpiringMap`. Reading/Writing
   истекают через 70 минут, Listening — через 45, босс-экзамен — через 90. Просроченное
   состояние снимается, мобу возвращается AI, игрок освобождается.
3. **Ручной сброс:** `/ielts reset` (или `/ielts unstick`) очищает баттл, экзамен, босс-экзамен
   и PvP-состояние игрока. Также состояние очищается на death/respawn/смене измерения.

Тесты на эту механику: `ExpiringMapTest`, `IeltsExamTimeoutsTest`, `IeltsDailyPlanTest`,
`IeltsSkillTest`.

## Осторожно

- Не переименовывай строки `m_7515_` и `m_7975_` в `client/MobRap.java`: это SRG-имена для
  `ObfuscationReflectionHelper`.
- Не меняй `@Shadow`-поля в миксинах без сверки с официальными именами Minecraft.
- После изменения миксинов обязательно пересобери проект — refmap генерируется автоматически.
- Большие бинарники (`*.ogg`, модели Vosk) не стоит коммитить в обычный git без LFS.
