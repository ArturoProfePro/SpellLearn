# Freestyle Learning RPG — микро-пак 1.0.0

Лёгкий RPG-пак для **Minecraft 1.20.1 + Forge 47.4.29**, собранный вокруг learning-мода
`freestyle-1.0.0.jar`: учёба даёт очки навыков, 13 активных навыков и книги заклинаний, а
исследование мира (данжи, боссы, Better Combat) — мотивацию учиться дальше. Интерфейс обучения
выполнен в RPG-стиле: Codex, Skill Grimoire, Theory Book, Bestiary и Word Ritual.

**13 основных модов + 16 QoL-модов + 17 обязательных библиотек + наш мод = 47 jar**.
В паке есть JEI с аддонами, набор удобств для инвентаря/крафта/перемещений, **e4mc** для
открытия singleplayer-мира по сети и обучающая глава FTB Quests «Гайд по паку» на 20 квестов.

## Где лежит готовый инстанс

ElyPrism:

```text
~/.local/share/ElyPrismLauncher/instances/FreestyleRPG
```

Запуск:

```bash
elyprismlauncher -d ~/.local/share/ElyPrismLauncher --launch FreestyleRPG -a ArturoPro
```

Инстанс уже содержит все моды, конфиги, два дерева Pufferfish's Skills, квест-бук FTB Quests
и демо-мир `New World` (с читами, для проверки команд). Для чистой игры создай новый мир.

## Основные моды (13)

| Мод | Версия | Зачем |
|---|---|---|
| **Freestyle Learning** (наш) | 1.0.0 | Active recall EN/DE, теория, спеллы, reward hooks |
| **Pufferfish's Skills** | 0.19.2 | Дерево навыков; точки выдаёт наш `LearningService` |
| **Pufferfish's Attributes** | 0.8.4 | Статы для навыков (скорость, реген, лечение, опыт и т.д.) |
| **Iron's Spells 'n Spellbooks** | 1.20.1-3.16.4 | Настоящие заклинания, мана, книги, школы магии |
| **Iron's Spells Dynamic Skill Trees** | 1.1.0 | 4 дерева магии в Pufferfish's Skills (XP за каст Iron's Spells) |
| **FTB Quests** | 2001.4.22 | Квест-бук: «Learning Path» (6 авто-квестов с книгами) + «Гайд по паку» (20 обучающих квестов) |
| **Better Combat** | 1.9.0+1.20.1 | Приятная лёгкая боёвка |
| **Simply Swords** | 1.70.2-1.20.1 | Оружие и уникальные эффекты под Better Combat |
| **Dungeons and Taverns** | 3.0.3.f+mod | Данжи и таверны в генерации мира |
| **L_Ender's Cataclysm** | 3.31 | Боссы и структуры для высокоуровневого контента |
| **Jade** | 11.13.3+forge | Плашка с информацией о блоке/мобе |
| **Embeddium** | 0.3.31+mc1.20.1 | Оптимизация рендера |
| **FerriteCore** | 6.0.1 | Оптимизация памяти |
| **ModernFix** | 5.28.9+mc1.20.1 | Быстрый запуск и оптимизации |

## QoL и удобства (16)

| Мод | Версия | Зачем |
|---|---|---|
| **JEI** | 15.75.0.244 | Все предметы и рецепты: `R` — рецепт, `U` — применение, `A` — закладка |
| **JER** (Just Enough Resources) | 1.4.0.247 | Вкладки JEI с рудами, дропом мобов и сундуков |
| **JEP** (Just Enough Professions) | 3.0.1 | Профессии жителей и их сделки в JEI |
| **Mouse Tweaks** | 1.20.1-2.25.1-forge | Протяжка ЛКМ/ПКМ и колесо мыши для быстрой работы с инвентарём |
| **AppleSkin** | 2.5.1+mc1.20.1 | Показывает насыщение и точную пищевую ценность |
| **Controlling** | 12.0.2 | Поиск и удобный список конфликтов клавиш |
| **Waystones** | 14.1.21+forge-1.20.1 | Активируемые точки телепорта, Warp Scroll/Stone |
| **Nature's Compass** | 1.20.1-1.12.0-forge | Поиск биомов по названию |
| **Explorer's Compass** | 1.20.1-1.4.0-forge | Поиск структур (данжи, храмы, крепости) |
| **Jade Addons** | 5.5.1+forge | Расширенные подсказки Jade для других модов |
| **Carry On** | 2.1.2.7 | Перенос сундуков, печек и верстаков без поломки |
| **Polymorph** | 0.49.11+1.20.1 | Выбор рецепта, если несколько модов дают один предмет |
| **Crafting Tweaks** | 18.2.9+forge-1.20.1 | Кнопки поворота, балансировки и очистки сетки крафта |
| **Sophisticated Backpacks** | 1.20.1-3.26.27.2293 | Рюкзак с апгрейдами (Pickup, Crafting, Feeding и др.) |
| **Comforts** | 6.4.0+1.20.1 | Спальные мешки и гамаки для походного сна |
| **e4mc** | 6.2.3 | Открывает singleplayer-мир в LAN для друзей через интернет: Open to LAN → адрес в чате |

> В исходном предложении был «Iron's Spellbooks Compat», но отдельного мода с таким названием
> для Forge 1.20.1 на Modrinth нет. Вместо него поставлен реальный совместимый аддон
> **Iron's Spells 'n Spellbooks Dynamic Skill Trees** (плюс зависимость
> **Pufferfish's Unofficial Additions**), который добавляет деревья Iron's Spells прямо в
> Pufferfish's Skills.

Библиотеки (ставятся автоматически): Pufferfish's Unofficial Additions 2.2.4, Architectury API
9.2.14, Iron's Lib 1.20.1-2.4.0, GeckoLib 4.8.6, Curios API 5.14.1, playerAnimator
1.0.2-rc1, Cloth Config 11.1.165, Simply Tooltips 0.1.5, Fzzy Config 0.7.7, Kotlin for Forge
4.13.0, Lionfish API 3.0, FTB Library 2001.2.13, FTB Teams 2001.3.2, MezzConfig 0.7.4,
Searchables 1.0.3, Balm 7.3.44, Sophisticated Core 1.20.1-1.5.47.2523.

Почему Forge **47.4.29**: свежий Iron's Spells и FTB Library требуют Forge `47.4.0+` / `47.3+`.
Точные ссылки, версии, SHA1/SHA512 закреплены в `micro-pack/manifest.json`.

## Клавиши

В `micro-pack/overrides/options.txt` конфликты клавиш уже разведены, а VSync выключен
(на XWayland с vsync игра зависает в `glfwSwapBuffers`; на обычном X11 можно включить обратно в
настройках):

| Действие | Клавиша |
|---|---|
| Learning Codex (`freestyle`) | `K` |
| Pufferfish's Skills | `O` |
| Type recall / voice recall / voice spell cast | `/learn type`, `V`, `R` (в debug `R` — debug cast) |
| Grimoire (13 навыков, динамические слова-активаторы, skill test) | `/learn skills` / `/learn grimoire`, `L` в Codex |
| Deutsch-режим B1 → B2 (программа Vlad Popov, интегрирован в трек) | `Mode: DE · B1→B2` (`G` в Codex) / `/learn program de`; читалка — `Programm [T]` или `/learn course` |
| Hören-тренажёр (аудио + вопросы + транскрипт/ответы) | `/learn listening`, кнопка `Hören` в программе |
| Sprechen-тренажёр (Vosk-проверка + запись голоса) | `/learn speaking`, кнопка `Sprechen` в программе |
| Iron's spell wheel / cast spellbook | `B` / `U` (книги из квестов уже с заклинаниями; надеть — `G` Curios или ПКМ в воздухе) |
| Curios (слот книги заклинаний) | `G` |
| Sophisticated Backpacks: открыть рюкзак | `;` (перенесено с `B`, чтобы не конфликтовать с колесом Iron's Spells) |
| Cataclysm chestplate / boots ability | `I` / `M` |
| FTB Quests book | `Z` (или `/ftbquests open_book`) |
| JEI: рецепт / применение / закладка | `R` / `U` / `A` (курсор на предмете в интерфейсе; в мире `R` — голосовой каст заклинания, `U` — каст Iron's Spells) |

## Как связана учёба и RPG

Хук наград живёт в `config/freestyle-common.toml` в секции `[learningRewards]`:

```toml
[learningRewards]
onFirstCorrect = ["ftbquests change_progress {player} complete 6100000000000002"]
onMastery      = ["puffish_skills points add {player} {track} 1", "ftbquests change_progress {player} complete 6100000000000006"]
onTheory       = ["puffish_skills points add {player} {track} 1", "ftbquests change_progress {player} complete 6100000000000003"]
onSkillTest    = ["puffish_skills points add {player} {track} 1", "puffish_skills points add {player} irons_skills:magic1 1", "ftbquests change_progress {player} complete 6100000000000004"]
onExam         = ["puffish_skills points add {player} {track} {exam_points}", "ftbquests change_progress {player} complete 6100000000000005"]
onDailyGoal    = ["puffish_skills points add {player} {track} 1", "ftbquests change_progress {player} complete 6100000000000007"]
```

Команды выполняются server-side с повышенными правами, выводятся в лог как
`Learning reward command for <player>: ...`.

Плейсхолдеры: `{player}`, `{uuid}`, `{track}` (`en`/`de`), `{word}`, `{word_text}`,
`{spell}`, `{level}`, `{node}`, `{sessions}`, `{exam_points}`, `{mistakes}`, `{streak}`,
`{daily_goal}`. Можно писать несколько команд через запятую в списке TOML или через перевод
строки в одной строке.

Что происходит в игре (все награды **идемпотентны** — повторное открытие теории или
переосвоение слова не даёт бесконечных очков):

1. **Первый правильный ответ** (один раз на трек) → квест «Первый правильный ответ» и
   **Flimsy Journal / Copper Spell Book** с готовыми Magic Missile и Firebolt.
2. **Дневная цель**: 8 верных recall для EN или 5 для DE → +1 очко, полное восстановление
   зарядов, рост дневной серии (`streak`) и квест «Дневная цель» с **Ironbound Tome / Iron Spell Book**
   (уже с Magic Missile, Firebolt, Heal).
3. **Deutsch-режим**: выбери `Mode: DE · B1→B2` (`G` в Codex / `/learn program de`); кнопка
   `Programm [T]` / `/learn course` открывает 20 уроков, план, Hören/Sprechen. Победа в немецком
   моб-экзамене засчитывает урок, даёт +1 очко в `de` и закрывает квест «Завершить тему теории»
   (2× Common Ink). В EN-режиме теория не обязательна.
4. **Mastery слова** = 3 верных ответа в **разные календарные дни** (интервалы 1 → 3 → 6 → 9 → 12 →
   14 дней): +1 очко в ветку языка (`en`/`de`) и квест «Мастерство слова» с
   **Enchanted Spell Book / Diamond Spell Book** (10 слотов, 6 заклинаний).
5. **Skill test навыка** (`/learn skills` / Grimoire → тест слов-активаторов) → +1 очко в ветку
   + 1 очко в `irons_skills:magic1` и квест «Пройти skill test» с **Apprentice's Spell Book /
   Gold Spell Book** (8 слотов, 4 заклинания).
6. **Экзамен-сессия**: в EN-режиме — новый IELTS-сеанс (exam/writing/practice, импорт ошибок),
   в DE-режиме — сданный немецкий экзамен на мобе → +2 очка за новый сеанс и квест
   «Экзамен-сессия» (2× Rare Ink).

### Прогрессия 13 навыков (без дедлока EN)

- Навыки: `Word Dash`, `Haste Rune`, `Prospector's Chant`, `Mending Word` (лечение),
  `Aegis Syllable` (щит/поглощение), `Ember Verb` (огненные снаряды), `Frost Lexeme`
  (замедление/заморозка мобов), `Skyward Noun` (прыжок + slow falling), `Thunder Clause`
  (молния по цели), `Veil Phrase` (невидимость), `Lumen Idiom` (ночное зрение),
  `Power Prefix` (сила), `Tide Sentence` (подводное дыхание + дельфинья грация).
- **EN (IELTS, practice-first, без теории):** progress = `mastered_words / 3 + imported IELTS sessions`.
- **DE (Deutsch B1→B2):** progress = `completed_lessons (courseDone) + mastered_words / 4`.
- **Стоимость тестов:** unlock стоит `2 + (unlocked-1)/3` (2–5 progress); ранги Lv2 — 4, Lv3 — 6.
  Skill test требует 2 / 3 / 4 слова-активатора (в каждом паке по 4 слова на навык), слова
  ротируются между попытками; ошибка сбрасывает прогресс теста и переключает на другой
  активатор; тест можно отменить в `/learn skills` или он отменится при смене трека.
- **Voice-only skill words:** у каждого навыка в треке есть одно динамическое слово-активатор
  (`TrackState.spellBindings`), приоритет — слова из твоих ошибок (`wrong > 0`), иначе самые
  слабые/невиденные; у навыков есть предпочитаемые слоты сложности Easy/Medium/Hard. Привязки
  пересобираются после ошибки/mastery, после skill test и импорта ошибок IELTS; полный список
  и изменения смотри в **Grimoire** (`/learn skills` или `L` в Codex).
- **Как вызвать навык:** нажми `R` — показывается только «Listening...», **без подсказки слова**.
  Произнеси закреплённое слово по памяти; сервер проверит произношение, спишет 1 заряд, поставит
  кулдаун и применит эффект с учётом уровня и сложности слова. `V` — обычное голосовое
  вспоминание слова, typed recall — обычный ввод; **оба просто дают +2 заряда и не кастуют**.
  В `/learn debug on` по `R` остаётся debug cast экипированного навыка.
- **Ошибка в recall:** сервер сразу показывает правильный ответ и пример, снимает 1 заряд и
  **меняет слово на другое** (проваленное вернётся по SRS-интервалу позже) — нет фарма зарядов
  копированием ответа с экрана; досрочный бонусный повтор не приближает mastery
  (`streak` растёт только при `nextDay <= day`).
- **Ответы:** принимаются `accept`-варианты (`according to`, `for instance`, `ich habe gelernt`),
  хвостовая пунктуация/кавычки игнорируются; немецкие существительные требуют артикль
  (`der Apfel`, `das Haus`); `/learn reset` требует `confirm`, а журнал наград `rewardLedger`
  не стирается, поэтому фармить Pufferfish-очки ресетом нельзя. Skill test стартует только по
  уже виденным словам-активаторам, переживает полночь/перезаход, а голос с `conf < 0.65`
  переспрашивает без штрафа. В `config/freestyle-common.toml` можно задать
  `ieltsExamDate = "2026-12-29"` для `D-N` в HUD/Codex (уже включено в паке).

Проверено live (тестовый инстанс + production dedicated server): загружается 53 мода
(47 jar + jar-in-jar; e4mc только на клиенте), JEI работает в инвентаре, FTB Quests грузит 2 главы / 26 квестов и
корректно синхронизирует их на клиент; завершение темы теории начислило
`puffish_skills points add ArturoPro de 1`, очко появилось в Pufferfish's Skills, нода
«Der / Die / Das» открылась и дала `+2 max health` (атрибут `22.0`), а FTB Quests
автоматически закрыла соответствующий квест; Skill Grimoire показывает закреплённые слова,
сложность, эффекты и звёзды уровней; Codex/Theory/Bestiary/Ritual оформлены в RPG-стиле;
первый правильный ответ и дневная цель закрывают квесты с Copper/Iron Spell Book; постоянная
HUD-плашка слева сверху убрана.

## Deutsch-режим B1 → B2 (программа Vlad Popov)

Программа `content/Deutsch-B1-B2-Plan.md` (24 недели, 20 уроков по пяти учебникам, вводный
тест A2, пробные экзамены B1/B2, приложения A–F) **интегрирована в немецкий режим**, а не
является отдельной вкладкой поверх мода:

- **Mode: DE · B1→B2** (`/learn program de` или кнопка Mode в Codex) — у игрока только
  немецкий трек; ближний удар по мобу запускает **немецкий экзамен** по программе:
  `Sprechen` (Vosk `de` + фразы урока), `Lesen` (вопросы по лексике урока), `Hören` (вшитое
  OGG-аудио урока + вопросы) или `Schreiben` (текст по теме/целям/словарю урока). Английский
  IELTS-экзамен, IELTS-план и импорт IELTS-ошибок этому игроку не показываются.
- **Programm [T]** в Codex (или `/learn course` / `/learn kurs`) — читалка немецкой программы:
  20 уроков, план на 24 недели, словарь (≈450 слов), экзамены, приложения, отметка урока;
  `Hören` и `Sprechen`-тренажёры (`/learn listening`, `/learn speaking`) — для первого
  незавершённого урока. Отдельной кнопки `B1→B2` в Codex больше нет.
- Победа в немецком моб-экзамене засчитывает урок в `LearningProfile.courseDone`, один раз
  запускает `onTheory`-хук (очко `de` в Pufferfish's Skills + квест теории) и `onExam`-хук
  (очко `de` + квест «Экзамен-сессия»); англ. IELTS-аналитика не затрагивается.
- Контент генерируется из `content/Deutsch-B1-B2-Plan.md` скриптом
  `tools/generate_deutsch_course.py` (JSON + `--audio` для OGG).

## Деревья Pufferfish's Skills

Лежат в `config/puffish_skills/` (категории `en` и `de`, id `puffish_skills:en` /
`puffish_skills:de`; в командах хватает короткого `en` / `de`):

- **English — IELTS Guild** (ветки Speaking / Writing / Reading, 18 нод, стоимость
  1/2/3/5 + 4/6 = 63 очка на дерево): скорость спринта, здоровье, spell power, скорость копания,
  броня, мана, mana regen, cooldown reduction, лечение, удача, скорость, опыт; финальные ноды —
  Voice of Command, IELTS Legend, Arcane Scribe, Grand Archivist, Swift Scholar, Enlightened Mind;
- **Deutsch — Lernpfad** (ветки Artikel / Fälle / Verben, 18 нод, 63 очка):
  здоровье, скорость, лечение, броня, +ranged damage (работает с луками и Iron's Spells),
  прочность брони, скорость копания, cooldown reduction, мана, mana regen; финальные ноды —
  Wortgewalt, Meister der Sprache, Präziser Treffer, Königliche Salve, Tiefe Konzentration,
  Unendlicher Fokus.
- Контент: EN — 52 слова (включая IELTS Task 1/2 лексику: fluctuate, plummet, surge, mitigate,
  detrimental, disparity и др.), DE — 52 слова/фразы (артикли, падежи, предлоги, Perfekt,
  модальные, союзы, Komparativ, отделяемые приставки + новая лексика для 13 навыков).
- В `config/freestyle-common.toml` пака `autoChallenge = false` (мобы сами экзамен не
  навязывают; экзамен запускает твой ближний удар) и `peacefulCombat = false` (мобы наносят
  обычный урон — игрок не неуязвим). Лук, Iron's Spells и голосовые навыки наносят обычный
  урон без запуска экзамена.

Точки можно тратить в окне Pufferfish's Skills (клавиша `O`). Дерево `irons_skills`
(Magic I/II, Primary/Secondary School) из Dynamic Skill Trees качается опытом за касты Iron's
Spells; при желании его тоже можно питать от учёбы, добавив в хуки команду с категорией
`irons_skills:magic1` и т.д.

## FTB Quests

Квест-бук лежит в `config/ftbquests/quests/` и состоит из двух глав:

- **Learning Path** (`learning.snbt`, 6 квестов-вех): первый ответ → Flimsy Journal (Copper
  Spell Book) с Magic Missile и Firebolt, дневная цель → Ironbound Tome (Iron Spell Book) с 3
  заклинаниями, мастерство (3 дня) → Enchanted Spell Book (Diamond Spell Book) с 6 заклинаниями,
  теория/урок Deutsch → 2× Common Ink, skill test → Apprentice's Spell Book (Gold Spell Book)
  с 4 заклинаниями, экзамен EN IELTS / DE Programm → 2× Rare Ink. Квесты `custom` закрываются
  хуками; награды — штатные `item`-награды (в т.ч. с NBT-заклинаниями для книг).
- **Гайд по паку** (`mod_guide.snbt`, 20 обучающих квестов на русском): три колонки-ветки —
  интерфейс/QoL (JEI, JER/JEP, Jade, Mouse Tweaks/AppleSkin, Crafting Tweaks/Polymorph,
  Controlling/Searchables, Embeddium/FerriteCore/ModernFix), учёба и RPG (Pufferfish's Skills,
  Learning RPG, Iron's Spells, Dynamic Skill Trees, Better Combat/Simply Swords,
  Cataclysm/Dungeons and Taverns) и мир/хранение (Sophisticated Backpacks, Comforts,
  Waystones, Nature's/Explorer's Compass, Carry On). Задания `checkmark`: открой квест, нажми
  галочку в разделе Tasks и забери награду; награды тоже `item` (Bread, Torches, Emeralds,
  Backpack, Sleeping Bag, Warp Stone, компасы, Iron Longsword, Golden Apple и др.).

Всего 2 главы / 26 квестов (id глав `6100000000000001` и `7100000000000001`). Открыть: `Z` или
`/ftbquests open_book`. Живой тест: книга открывается по `Z`, квест-галочка завершается с
тостом `Quest completed!`, награда приходит настоящим предметом (`Reward Collected! Bread`), а
вкладка Rewards показывает иконку/тултип предмета (например, Rare Ink → «Can Craft Rare
Scrolls», Iron's Spells 'n Spellbooks). Квесты Learning Path закрываются хуками (первый верный
ответ, дневная цель, теория, skill test, IELTS, mastery). Редактирование:
`/ftbquests editing_mode true`; после изменения файлов квестов надёжнее перезапустить мир.

## Сборка и перенос

Всё воспроизводится из репозитория:

```bash
# 1) собрать наш мод
JAVA_HOME=/usr/lib/jvm/java-17-temurin ./gradlew build

# 2) скачать/проверить моды, обновить инстанс FreestyleRPG и собрать .mrpack
python3 tools/build_micro_pack.py
```

Результат:

- инстанс `~/.local/share/ElyPrismLauncher/instances/FreestyleRPG`;
- `build/micro-pack/FreestyleRPG-1.0.0.mrpack` для импорта в Prism/ElyPrism
  (`elyprismlauncher -d ~/.local/share/ElyPrismLauncher -I build/micro-pack/FreestyleRPG-1.0.0.mrpack`);
- `micro-pack/LOCKFILES.txt` — контрольные SHA-256 установленных jar.

Флаги: `--no-install` (только собрать `.mrpack`), `--no-mrpack` (только обновить инстанс),
`--refresh-local` (перекопировать свежий `freestyle-1.0.0.jar`).

## Контент и конфиги

- `micro-pack/manifest.json` — закреплённые версии/URL/хеши;
- `micro-pack/overrides/config/freestyle-common.toml` — награды-хуки;
- `micro-pack/overrides/config/puffish_skills/` — деревья `en`/`de`;
- `micro-pack/overrides/config/ftbquests/quests/` — квест-бук;
- `micro-pack/overrides/options.txt` — клавиши и `enableVsync:false`;
- `docs/LEARNING_ENGINE_CONTEXT.md` — архитектура learning-слоя.
