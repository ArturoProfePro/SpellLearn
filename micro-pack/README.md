# Freestyle Learning RPG — микро-пак 1.0.0

Лёгкий RPG-пак для **Minecraft 1.20.1 + Forge 47.4.29**, собранный вокруг learning-мода
`freestyle-1.0.0.jar`: учёба даёт очки навыков, навыки дают реальные статы и доступ к магии,
а исследование мира (данжи, боссы, Better Combat) — мотивацию учиться дальше.

**13 основных модов + 15 QoL-модов + 17 обязательных библиотек + наш мод = 46 jar**.
В паке есть JEI с аддонами, набор удобств для инвентаря/крафта/перемещений и обучающая глава
FTB Quests «Гайд по паку» на 20 квестов.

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
| **FTB Quests** | 2001.4.22 | Квест-бук: «Learning Path» (авто-квесты) + «Гайд по паку» (20 обучающих квестов) |
| **Better Combat** | 1.9.0+1.20.1 | Приятная лёгкая боёвка |
| **Simply Swords** | 1.70.2-1.20.1 | Оружие и уникальные эффекты под Better Combat |
| **Dungeons and Taverns** | 3.0.3.f+mod | Данжи и таверны в генерации мира |
| **L_Ender's Cataclysm** | 3.31 | Боссы и структуры для высокоуровневого контента |
| **Jade** | 11.13.3+forge | Плашка с информацией о блоке/мобе |
| **Embeddium** | 0.3.31+mc1.20.1 | Оптимизация рендера |
| **FerriteCore** | 6.0.1 | Оптимизация памяти |
| **ModernFix** | 5.28.9+mc1.20.1 | Быстрый запуск и оптимизации |

## QoL и удобства (15)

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
| Skills Book (выбор стартового спелла) | `/learn skills` |
| Iron's spell wheel / cast spellbook | `B` / `U` |
| Cataclysm chestplate / boots ability | `I` / `M` |
| FTB Quests book | `Z` (или `/ftbquests open_book`) |
| JEI: рецепт / применение / закладка | `R` / `U` / `A` (курсор на предмете в интерфейсе; в мире `R` — голосовой каст заклинания, `U` — каст Iron's Spells) |

## Как связана учёба и RPG

Хук наград живёт в `config/freestyle-common.toml` в секции `[learningRewards]`:

```toml
[learningRewards]
onMastery    = ["puffish_skills points add {player} {track} 1", "ftbquests change_progress {player} complete 6100000000000002"]
onTheory     = ["puffish_skills points add {player} {track} 1", "ftbquests change_progress {player} complete 6100000000000003"]
onSkillTest  = ["puffish_skills points add {player} {track} 1", "puffish_skills points add {player} irons_skills:magic1 1", "ftbquests change_progress {player} complete 6100000000000004"]
onExam       = ["puffish_skills points add {player} {track} {exam_points}", "ftbquests change_progress {player} complete 6100000000000005"]
onDailyGoal  = ["puffish_skills points add {player} {track} 1"]
```

Команды выполняются server-side с повышенными правами, выводятся в лог как
`Learning reward command for <player>: ...`.

Плейсхолдеры: `{player}`, `{uuid}`, `{track}` (`en`/`de`), `{word}`, `{word_text}`,
`{spell}`, `{level}`, `{node}`, `{sessions}`, `{exam_points}`, `{mistakes}`, `{streak}`,
`{daily_goal}`. Можно писать несколько команд через запятую в списке TOML или через перевод
строки в одной строке.

Что происходит в игре (все награды **идемпотентны** — повторное открытие теории или
переосвоение слова не даёт бесконечных очков):

1. **Mastery слова** = 3 верных ответа в **разные календарные дни** (интервалы 1 → 3 → 6 → 9 → 12 →
   14 дней). Первое mastery → +1 очко в ветку языка (`en`/`de`) и квест «Master a word».
2. **Теория** (`/learn theory`): сначала отработай guided-слово клавишей `P`, затем `C` →
   +1 очко в `de` и квест «Complete a theory topic».
3. **Skill test спелла** (`/learn skills` → тест слов-активаторов) → +1 очко в ветку + 1 очко в
   `irons_skills:magic1` (дерево магии Iron's Spells) и квест «Pass a spell skill test».
4. **Новый IELTS-сеанс** (exam/writing/practice, импорт ошибок) → +2 очка за каждый новый сеанс
   (`{exam_points}` = `sessions × 2`) и квест «Complete an IELTS session».
5. **Дневная цель**: 8 верных recall для EN или 5 для DE → +1 очко, полное восстановление
   зарядов и рост дневной серии (`streak`).

### Прогрессия спеллов (без дедлока EN)

- **EN (IELTS, practice-first, без теории):** progress = `mastered_words / 3 + imported IELTS sessions`.
  Уже 1 сессия + 3 освоенных слова открывают второй спелл; 2 сессии + 6 слов — третий;
  Lv2 нужен progress 6, Lv3 — 10.
- **DE (ACQUIRE, теория + слова):** progress = `completed_theory_nodes + mastered_words / 4`.
- **Стоимость тестов:** первый locked-спелл — 2 progress, второй — 4; Lv2 — 6; Lv3 — 10.
  Skill test требует 2 / 3 / 4 слова-активатора, слова ротируются между попытками; ошибка
  сбрасывает прогресс теста и переключает на другой активатор; тест можно отменить в
  `/learn skills` или он отменится при смене трека.
- **Voice-only spell words:** у каждого спелла в треке есть одно закреплённое слово
  (`TrackState.spellBindings`). `Word Dash` берёт слово сложности Easy, `Haste Rune` — Medium,
  `Prospector's Chant` — Hard. Слова выбираются в первую очередь из твоих ошибок (`wrong > 0`),
  а если ошибок в пуле спелла ещё нет — из самых слабых/невиденных слов. После успешного
  skill test (или отмены теста) и после импорта ошибок IELTS все три привязки пересобираются
  заново и стараются не повторять прошлое слово; в чат приходит отчёт вида
  `Spell words changed: Word Dash: threat → separate [Easy]; Haste Rune: ...`.
- **Как вызвать спелл:** нажми `R` — над хотбаром появится список закреплённых слов
  (`Dash: threat · Haste: exacerbate · Prospect: environment`), произнеси нужное слово. Сервер
  сам проверит произношение, спишет 1 заряд, поставит кулдаун и применит эффект с учётом
  сложности слова. `R` больше не открывает Spell Book: книга открывается через
  `/learn skills` (или Codex → Skills). `V` — обычное голосовое вспоминание текущего слова,
  а typed recall — обычный ввод; **оба просто дают +2 заряда и не кастуют** (старого авто-каста
  больше нет). В `/learn debug on` по `R` остаётся debug cast экипированного спелла.
  Сложность слова слегка усиливает эффект: Dash velocity, длительность Haste и радиус Prospect;
  Dash даёт 2с Slow Falling. Постоянная плашка HUD слева сверху убрана — подсказки показываются
  над хотбаром и в чате.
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

Проверено live (тестовый инстанс + production dedicated server): загружается 52 мода
(46 jar + jar-in-jar), JEI работает в инвентаре, FTB Quests грузит 2 главы / 24 квеста и
корректно синхронизирует их на клиент; завершение темы теории начислило
`puffish_skills points add ArturoPro de 1`, очко появилось в Pufferfish's Skills, нода
«Der / Die / Das» открылась и дала `+2 max health` (атрибут `22.0`), а FTB Quests
автоматически закрыла соответствующий квест; Spell Book показывает закреплённое слово и
сложность, а `R` запускает голосовой каст (live: Dash → threat [Easy], Haste → exacerbate
[Medium], Prospect → environment [Hard]); постоянная HUD-плашка слева сверху убрана.

## Деревья Pufferfish's Skills

Лежат в `config/puffish_skills/` (категории `en` и `de`, id `puffish_skills:en` /
`puffish_skills:de`; в командах хватает короткого `en` / `de`):

- **English — IELTS Guild** (ветки Speaking / Writing / Reading, 12 нод, стоимость 1/2/3/5 =
  33 очка на дерево): скорость спринта, здоровье, spell power, скорость копания, броня, мана,
  удача, скорость, +10% опыта; финальные ноды — Golden Tongue (+10% sprint & +1 luck),
  Master Scribe (+20 mana & +5% cooldown reduction), Scholar's Insight (+8% XP & +1 armor);
- **Deutsch — Lernpfad** (ветки Artikel / Fälle / Verben, 12 нод, 33 очка):
  здоровье, скорость, лечение, броня, +10% ranged damage (Fälle, работает с луками и Iron's
  Spells, т.к. legacy-баттл перехватывает ближний удар по мобу), прочность брони, скорость
  копания, cooldown reduction, мана; финальные ноды — Genus-Profi (+8% healing & +2 max health),
  Kasus-Meister (+15% ranged damage & +1 armor), Verb-Meister (+20 mana & +0.05 mana regen).
- Контент: EN — 51 слово (включая IELTS Task 1/2 лексику: fluctuate, plummet, surge, mitigate,
  detrimental, disparity и др.), DE — 38 слов/фраз (артикли, падежи, предлоги, Perfekt, модальные,
  союзы, Komparativ, отделяемые приставки).
- В `config/freestyle-common.toml` пака `autoChallenge = false`: мобы рядом не навязывают
  английский IELTS-экзамен, особенно важно для немецкого трека; `peacefulCombat = true` можно
  переключить в `false` для более опасных данжей (но помни: прямой удар по мобу всё равно
  запускает legacy-баттл Freestyle, для боя используй Iron's Spells и лук).

Точки можно тратить в окне Pufferfish's Skills (клавиша `O`). Дерево `irons_skills`
(Magic I/II, Primary/Secondary School) из Dynamic Skill Trees качается опытом за касты Iron's
Spells; при желании его тоже можно питать от учёбы, добавив в хуки команду с категорией
`irons_skills:magic1` и т.д.

## FTB Quests

Квест-бук лежит в `config/ftbquests/quests/` и состоит из двух глав:

- **Learning Path** (`learning.snbt`, 4 квеста-вехи): Mastery → Spell test / IELTS session и
  независимая ветка German theory. Квесты имеют тип `custom` (галочку нельзя поставить вручную)
  и закрываются хуками `ftbquests change_progress`. Награды — штатные `item`-награды FTB Quests
  (иконка + название предмета вместо сырого `Command: give ...`, автовыдача
  `default_autoclaim_rewards: "enabled"`): Master a word → Copper Spell Book, Theory topic →
  2× Common Ink, Skill test → Gold Spell Book, IELTS session → 2× Rare Ink.
- **Гайд по паку** (`mod_guide.snbt`, 20 обучающих квестов на русском): три колонки-ветки —
  интерфейс/QoL (JEI, JER/JEP, Jade, Mouse Tweaks/AppleSkin, Crafting Tweaks/Polymorph,
  Controlling/Searchables, Embeddium/FerriteCore/ModernFix), учёба и RPG (Pufferfish's Skills,
  Learning RPG, Iron's Spells, Dynamic Skill Trees, Better Combat/Simply Swords,
  Cataclysm/Dungeons and Taverns) и мир/хранение (Sophisticated Backpacks, Comforts,
  Waystones, Nature's/Explorer's Compass, Carry On). Задания `checkmark`: открой квест, нажми
  галочку в разделе Tasks и забери награду; награды тоже `item` (Bread, Torches, Emeralds,
  Backpack, Sleeping Bag, Warp Stone, компасы, Iron Longsword, Golden Apple и др.).

Всего 2 главы / 24 квеста (id глав `6100000000000001` и `7100000000000001`). Открыть: `Z` или
`/ftbquests open_book`. Живой тест: клиент прочитал `14221 bytes, 69 objects`, книга открывается
по `Z`, квест-галочка завершилась с тостом `Quest completed!`, награда пришла настоящим
предметом (`Reward Collected! Bread`), а вкладка Rewards показывает иконку/тултип предмета
(например, Rare Ink → «Can Craft Rare Scrolls», Iron's Spells 'n Spellbooks). Редактирование:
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
