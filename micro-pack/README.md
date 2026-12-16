# Freestyle Learning RPG — микро-пак 1.0.0

Лёгкий RPG-пак для **Minecraft 1.20.1 + Forge 47.4.29**, собранный вокруг learning-мода
`freestyle-1.0.0.jar`: учёба даёт очки единого Path-of-Exile-подобного дерева (~203 узла),
бестиарий (`M`) показывает всех мобов и оставшиеся экзамены до полного mastery, и
привязывает слова к заклинаниям экипированной книги Iron's Spells, а исследование мира (данжи,
боссы, Better Combat) — мотивацию учиться дальше. Интерфейс обучения выполнен в RPG-стиле:
Codex, Spellbook Grimoire, Theory Book, Bestiary и Word Ritual.

**12 основных модов + 16 QoL-модов + 17 обязательных библиотек + наш мод = 46 jar**.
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
| **Freestyle Learning** (наш) | 1.0.0 | Active recall EN/DE, теория, привязка слов к Iron's заклинаниям книги, reward hooks |
| **Pufferfish's Skills** | 0.19.2 | Единое дерево `freestyle` (~203 узла, PoE-подобное); точки/опыт дают учёба и каст Iron's Spells |
| **Pufferfish's Attributes** | 0.8.4 | Статы для узлов дерева (скорость, реген, лечение, опыт и т.д.) |
| **Iron's Spells 'n Spellbooks** | 1.20.1-3.16.4 | Настоящие заклинания, мана, книги, школы магии |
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

> Отдельный аддон **Dynamic Skill Trees** больше не нужен и удалён из пака: его магические
> пассивки (Mana/Precision/Ward, 9 школ) встроены в наше единое дерево `freestyle`. Зависимость
> **Pufferfish's Unofficial Additions** оставлена — она даёт источник опыта `spell_casting`,
> поэтому касты Iron's Spells качают то же самое дерево.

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
| Type recall / voice recall / voice spell cast | `P` в Codex, `V`, `R` (в debug `R` — debug cast) |
| Spellbook Grimoire (заклинания книги Iron's + динамические слова-активаторы; книга в Curios/руке подхватывается сразу) | `L` в Codex |
| Deutsch-режим B1 → B2 (программа Vlad Popov, интегрирован в трек) | раса **Немецкий · B1→B2** при первом входе в мир (навсегда); читалка — `Programm [T]` |
| Hören-тренажёр (аудио + вопросы + транскрипт/ответы) | кнопка `Hören` в программе |
| Sprechen-тренажёр (Vosk-проверка + запись голоса) | кнопка `Sprechen` в программе |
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
onMastery      = ["puffish_skills points add {player} freestyle 1", "ftbquests change_progress {player} complete 6100000000000006"]
onTheory       = ["puffish_skills points add {player} freestyle 1", "ftbquests change_progress {player} complete 6100000000000003"]
onSpellCast    = ["puffish_skills points add {player} freestyle 1", "ftbquests change_progress {player} complete 6100000000000004"]
onExam         = ["puffish_skills points add {player} freestyle {exam_points}", "ftbquests change_progress {player} complete 6100000000000005"]
onDailyGoal    = ["puffish_skills points add {player} freestyle 1", "ftbquests change_progress {player} complete 6100000000000007"]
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
3. **Deutsch-режим**: при первом входе выбери расу **Немецкий · B1→B2** (навсегда; сменить
   программу/расу нельзя); кнопка `Programm [T]` открывает
   20 уроков, план, Hören/Sprechen. Победа в немецком
   моб-экзамене засчитывает урок, даёт +1 очко в `freestyle` и закрывает квест «Завершить тему теории»
   (2× Common Ink). В EN-режиме теория не обязательна.
4. **Mastery слова** = 3 верных ответа в **разные календарные дни** (интервалы 1 → 3 → 6 → 9 → 12 →
   14 дней): +1 очко в единое дерево `freestyle` и квест «Мастерство слова» с
   **Enchanted Spell Book / Diamond Spell Book** (10 слотов, 6 заклинаний).
5. **Первый голосовой каст Iron's заклинания** (экипируй книгу Iron's, нажми `R` в игре и
   произнеси слово-активатор из Grimoire; сервер кастует заклинание книги через API Iron's) →
   +1 очко в `freestyle` и квест «Голосовой каст Iron's заклинания» с **Apprentice's Spell Book /
   Gold Spell Book** (8 слотов, 4 заклинания).
6. **Экзамен-сессия**: в EN-режиме — новый IELTS-сеанс (exam/writing/practice, импорт ошибок),
   в DE-режиме — сданный немецкий экзамен на мобе → +2 очка за новый сеанс и квест
   «Экзамен-сессия» (2× Rare Ink).

### Раса и жёсткая изоляция доменов

- При первом входе в мир открывается обязательный экран выбора расы (Esc не закрывает):
  **English · IELTS** (`en`), **Deutsch · B1→B2** (`de`) или **Полиглот** (`both`).
- Раса фиксируется в `PlayerPersisted.freestyle_learning` навсегда; `SetProgram`/кнопка Mode
  удалены, сервер отклоняет чужой трек/награды. `EnglishDomain` (IELTS-сессии, ошибки, English
  `TrackState`) и `GermanDomain` (уроки, Deutsch `TrackState`) приватны и разделены; при выборе
  расы чужой домен и его записи ledger физически очищаются.
- Интерфейс проверяется вживую при GUI scale 4 (480×270): Codex и Grimoire адаптивные, без
  наложений; перед коммитом `.githooks/pre-commit` запускает policy-check, тесты/lint и
  независимое ИИ-ревью staged diff.

### Голосовой каст Iron's заклинаний и единое дерево

- Кастомных 13 навыков Freestyle и `SpellEffects` больше нет: вся магия — **Iron's Spells**.
- **Книга = источник заклинаний.** Экипируй Iron's spellbook в Curios (`G`) или держи в руке;
  сервер читает заклинания из NBT книги (`irons_spellbooks:spell_container`) и привязывает каждое
  к одному динамическому слову активного трека (`TrackState.spellBindings`: `spellId -> wordId`).
- **Вызов:** нажми `R`, показывается только «Listening...» (слово не подсказывается), произнеси
  закреплённое слово по памяти. Сервер проверяет слово, списывает 1 учебный заряд и вызывает
  заклинание через штатный Iron's API (`attemptInitiateCast` / `CastSource.SPELLBOOK`): мана,
  кулдаун, анимации/события и опыт Iron's работают штатно. Если Iron's отклонил каст (мана,
  кулдаун, уже кастуешь) — заряд не тратится.
- `V` и typed recall просто тренируют слова и дают +2 заряда — они **не кастуют**.
- Привязки слов динамически меняются от ошибок и прогресса (после ошибки, mastery и импорта
  ошибок IELTS); актуальные пары «заклинание книги → слово» всегда в **Grimoire** (`L` в Codex).
- **Единое дерево `freestyle` (~203 узла, PoE-стиль):** ветки English (Speech/Writing/Reading),
  Deutsch (Artikel/Fälle/Verben), Combat (Blade/Volley/Bulwark), Survival (Vitality/Agility/
  Fortune), Iron's Magic Core (Mana/Precision/Ward) и 9 школ (Fire, Ice, Lightning, Holy, Nature,
  Blood, Ender, Evocation, Eldritch). В каждом колесе 6 малых узлов, notable и challenge-keystone.
  Дерево генерируется `tools/generate_rpg_tree.py`.
- **Очки:** учебные действия дают команды `puffish_skills points add {player} freestyle ...`;
  каст Iron's заклинаний дополнительно даёт опыт и уровни этому же дереву через `experience.json`
  (`pufferfish_unofficial_additions:spell_casting`). Все награды идут через `rewardLedger`.
- **Ошибка в recall:** сервер сразу показывает правильный ответ и пример, снимает 1 заряд и
  **меняет слово на другое** (проваленное вернётся по SRS-интервалу позже) — нет фарма зарядов.
- **Ответы:** принимаются `accept`-варианты (`according to`, `for instance`, `ich habe gelernt`),
  хвостовая пунктуация/кавычки игнорируются; немецкие существительные требуют артикль
  (`der Apfel`, `das Haus`); сброс в Codex требует второго клика (`Confirm reset?`), а журнал
  наград `rewardLedger` не стирается. В `config/freestyle-common.toml` можно задать
  `ieltsExamDate = "2026-12-29"` для `D-N` в Codex (уже включено в паке).

Проверено live (тестовый инстанс + production dedicated server): загружается 52 мода
(46 jar + jar-in-jar; e4mc только на клиенте), JEI работает в инвентаре, FTB Quests грузит 2 главы / 26 квестов и
корректно синхронизирует их на клиент; завершение темы теории начислило
`puffish_skills points add ArturoPro freestyle 1`, очко появилось в Pufferfish's Skills, нода
«Der / Die / Das» открылась и дала `+2 max health` (атрибут `22.0`), а FTB Quests
автоматически закрыла соответствующий квест; Spellbook Grimoire показывает заклинания книги и закреплённые слова,
сложность, эффекты и звёзды уровней; Codex/Theory/Bestiary/Ritual оформлены в RPG-стиле;
первый правильный ответ и дневная цель закрывают квесты с Copper/Iron Spell Book; постоянная
HUD-плашка слева сверху убрана.

## Deutsch-режим B1 → B2 (программа Vlad Popov)

Программа `content/Deutsch-B1-B2-Plan.md` (24 недели, 20 уроков по пяти учебникам, вводный
тест A2, пробные экзамены B1/B2, приложения A–F) **интегрирована в немецкий режим**, а не
является отдельной вкладкой поверх мода:

- **Раса Немецкий · B1→B2** (выбор при первом входе, навсегда) — у игрока только
  немецкий трек и `GermanDomain`; ближний удар по мобу запускает **немецкий экзамен** по программе:
  `Sprechen` (Vosk `de` + фразы урока), `Lesen` (вопросы по лексике урока), `Hören` (вшитое
  OGG-аудио урока + вопросы) или `Schreiben` (текст по теме/целям/словарю урока). Английский
  IELTS-экзамен, IELTS-план и импорт IELTS-ошибок этому игроку не показываются.
- **Programm [T]** в Codex — читалка немецкой программы:
  20 уроков, план на 24 недели, словарь (≈450 слов), экзамены, приложения, отметка урока;
  `Hören` и `Sprechen`-тренажёры (кнопки в программе) — для первого
  незавершённого урока. Отдельной кнопки `B1→B2` в Codex больше нет.
- Победа в немецком моб-экзамене засчитывает урок в `LearningProfile.courseDone`, один раз
  запускает `onTheory`-хук (очко `freestyle` в Pufferfish's Skills + квест теории) и `onExam`-хук
  (очко `freestyle` + квест «Экзамен-сессия»); англ. IELTS-аналитика не затрагивается.
- Контент генерируется из `content/Deutsch-B1-B2-Plan.md` скриптом
  `tools/generate_deutsch_course.py` (JSON + `--audio` для OGG).

## Дерево Pufferfish's Skills (единое, PoE-стиль)

Лежит в `config/puffish_skills/categories/freestyle/` (категория `freestyle`); старые `en`/`de`
и аддон Dynamic Skill Trees удалены. Генерируется скриптом `tools/generate_rpg_tree.py`:
`python3 tools/generate_rpg_tree.py` (203 узла, 274 связи, 371 очко суммарной стоимости).

- **English — IELTS Guild**: колёса Speech, Writing, Reading (спринт, здоровье, spell power,
  майнинг, броня, мана, regen/cooldown, удача, движение, опыт).
- **Deutsch — Lernpfad**: Artikel, Fälle, Verben (здоровье, лечение, движение, броня, ranged
  damage, майнинг, мана, regen/cooldown).
- **Combat**: Blade, Volley, Bulwark (melee/ranged damage, attack speed/damage, armor,
  toughness, resistance).
- **Survival**: Vitality, Agility, Fortune (здоровье, healing, regen, скорость, прыжок, luck,
  mining, опыт).
- **Iron's Magic**: Mana, Precision, Ward + 9 школ (Fire, Ice, Lightning, Holy, Nature, Blood,
  Ender, Evocation, Eldritch): max mana, mana regen, cooldown/cast-time reduction, spell power,
  spell resist, school spell power и school magic resist.
- **Валюта:** очки от учебных хуков (`freestyle`) + уровни опыта от каста Iron's Spells
  (`experience.json`, источник `pufferfish_unofficial_additions:spell_casting`).
- **Виды узлов:** малые узлы (cost 1), notable (cost 3, frame goal), challenge-keystone (cost 6);
  корень `hub` стоит 1, `starting_points = 1`.

## FTB Quests

Квест-бук лежит в `config/ftbquests/quests/` и состоит из двух глав:

- **Learning Path** (`learning.snbt`, 6 квестов-вех): первый ответ → Flimsy Journal (Copper
  Spell Book) с Magic Missile и Firebolt, дневная цель → Ironbound Tome (Iron Spell Book) с 3
  заклинаниями, мастерство (3 дня) → Enchanted Spell Book (Diamond Spell Book) с 6 заклинаниями,
  теория/урок Deutsch → 2× Common Ink, первый голосовой каст Iron's заклинания → Apprentice's
  Spell Book (Gold Spell Book) с 4 заклинаниями, экзамен EN IELTS / DE Programm → 2× Rare Ink.
  Квесты `custom` закрываются хуками; награды — штатные `item`-награды (в т.ч. с NBT-заклинаниями для книг).
- **Гайд по паку** (`mod_guide.snbt`, 20 обучающих квестов на русском): три колонки-ветки —
  интерфейс/QoL (JEI, JER/JEP, Jade, Mouse Tweaks/AppleSkin, Crafting Tweaks/Polymorph,
  Controlling/Searchables, Embeddium/FerriteCore/ModernFix), учёба и RPG (Pufferfish's Skills,
  Learning RPG, Iron's Spells, единое дерево навыков, Better Combat/Simply Swords,
  Cataclysm/Dungeons and Taverns) и мир/хранение (Sophisticated Backpacks, Comforts,
  Waystones, Nature's/Explorer's Compass, Carry On). Задания `checkmark`: открой квест, нажми
  галочку в разделе Tasks и забери награду; награды тоже `item` (Bread, Torches, Emeralds,
  Backpack, Sleeping Bag, Warp Stone, компасы, Iron Longsword, Golden Apple и др.).

Всего 2 главы / 26 квестов (id глав `6100000000000001` и `7100000000000001`). Открыть: `Z` или
`/ftbquests open_book`. Живой тест: книга открывается по `Z`, квест-галочка завершается с
тостом `Quest completed!`, награда приходит настоящим предметом (`Reward Collected! Bread`), а
вкладка Rewards показывает иконку/тултип предмета (например, Rare Ink → «Can Craft Rare
Scrolls», Iron's Spells 'n Spellbooks). Квесты Learning Path закрываются хуками (первый верный
ответ, дневная цель, теория, голосовой каст Iron's заклинания, IELTS, mastery). Редактирование:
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
