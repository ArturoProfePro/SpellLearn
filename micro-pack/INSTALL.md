# FreestyleRPG 1.0.0 — установка и первый запуск

## 1. Что нужно

- **Prism Launcher** (или ElyPrismLauncher) — https://prismlauncher.org/
- Аккаунт Minecraft (Microsoft или Ely.by), добавленный в лаунчер.
- **Java 17** (лаунчер обычно скачает сам).
- ~1 ГБ свободного места на диске и 4–6 ГБ оперативной памяти для игры.

## 2. Установка сборки

1. Скачай файл **`FreestyleRPG-1.0.0.mrpack`** (около 231 МБ).
2. Открой Prism Launcher.
3. Нажми **Add Instance → Import** (или «Импорт из zip»), выбери `FreestyleRPG-1.0.0.mrpack`.
   - Для ElyPrismLauncher из терминала:
     `elyprismlauncher -d ~/.local/share/ElyPrismLauncher -I FreestyleRPG-1.0.0.mrpack`
4. Лаунчер сам скачает Minecraft **1.20.1**, Forge **47.4.29** и моды.
5. Выбери появившийся инстанс **FreestyleRPG** и запусти.
6. Создай новый мир. Первый запуск может занять 1–2 минуты (загрузка модов и моделей голоса).

## 3. Что внутри

- **53 мода**: Pufferfish's Skills + Attributes (деревья по 18 узлов), Iron's Spells 'n Spellbooks
  + Dynamic Skill Trees, FTB Quests, Better Combat + Simply Swords, Dungeons and Taverns, L_Ender's Cataclysm,
  JEI + JER/JEP, Mouse Tweaks, AppleSkin, Controlling, Waystones, компасы, Jade, Carry On,
  Polymorph, Crafting Tweaks, Sophisticated Backpacks, Comforts, **e4mc** и библиотеки.
- **e4mc**: в singleplayer нажми `Esc → Open to LAN → Start LAN World`; e4mc покажет в чате
  публичный адрес — отправь его другу, и он подключится через `Multiplayer → Direct Connection`
  (у друга должна быть эта же сборка).
- **FTB Quests**: две главы — `Learning Path` (6 авто-квестов; первый правильный ответ даёт
  Copper Spell Book, дневная цель — Iron Spell Book, skill test — Gold Spell Book) и
  `Гайд по паку` (20 обучающих квестов по модам с нормальными item-наградами).
- **Learning RPG**: английский и немецкий, теория, **13 активных навыков**, RPG-интерфейс
  (Codex, Skill Grimoire, Theory Book, Bestiary, Word Ritual), голосовой ввод.

## 4. Управление

| Клавиша / команда | Что делает |
|---|---|
| `Z` | FTB Quests (квест-бук) |
| `O` | Pufferfish's Skills (дерево навыков) |
| `K` | Learning Codex в RPG-стиле: треки, дневная цель, заряды, переходы в Grimoire/теорию/бестиарий |
| `/learn skills` / `/learn grimoire` | Grimoire: 13 навыков, динамические привязки слов, skill test |
| `/learn program de` / Mode в Codex (`G`) | Deutsch-режим B1→B2: моб-экзамены на немецком вместо IELTS |
| `Programm [T]` / `/learn course` | Программа Deutsch B1→B2: 20 уроков, план, экзамены, приложения (встроена в немецкий трек) |
| `/learn listening` | Hören-тренажёр: немецкое аудио, вопросы, транскрипт и ответы |
| `/learn speaking` | Sprechen-тренажёр: задания, фразы, проверка речи через Vosk и запись голоса |
| `/learn type` | Active recall: печатать слово |
| `V` / `/learn voice` | Голосовое вспоминание текущего слова |
| `R` | **Голосовой каст навыка**: нажми `R` и произнеси закреплённое слово по памяти; слово не подсказывается (смотри Grimoire) |
| `/learn theory` | Теория/программа (для DE-режима открывает Deutsch B1→B2) |
| `B` / `U` | Iron's Spells: колесо заклинаний / каст из книги (книги из квестов уже с заклинаниями) |
| `G` | Curios: надеть книгу заклинаний в слот Spell Book (или ПКМ книгой в воздухе) |
| `I` / `M` | Cataclysm: способности нагрудника / ботинок |
| `R` / `U` / `A` в JEI | Рецепт / применение / закладка (при курсоре на предмете в интерфейсе) |

### Как работают навыки

- В Grimoire 13 навыков: `Word Dash`, `Haste Rune`, `Prospector's Chant`, `Mending Word`,
  `Aegis Syllable`, `Ember Verb`, `Frost Lexeme`, `Skyward Noun`, `Thunder Clause`, `Veil Phrase`,
  `Lumen Idiom`, `Power Prefix`, `Tide Sentence`. Каждый открытый навык закреплён за одним
  словом-активатором в активном треке.
- **Каст только голосом:** нажми `R`, произнеси закреплённое слово по памяти — подсказка не
  выводится. Список и изменения привязок смотри в Grimoire. Сервер проверит слово, спишет 1
  заряд, поставит кулдаун и применит эффект с учётом уровня 1–3 и сложности слова.
- `V` и обычный typed recall просто тренируют слова и дают заряды — они **не кастуют**.
- Слова-привязки динамически меняются от твоих ошибок и прогресса (после ошибки, mastery,
  skill test и импорта ошибок IELTS); актуальные привязки всегда в Grimoire.
- Сложность слова (`Easy`/`Medium`/`Hard`) и уровень навыка усиливают эффект; навыки
  открываются и прокачиваются через skill test в `/learn skills`.

## 5. Полезные заметки

- Если голосовая модель ещё грузится, подожди пару секунд и нажми `R`/`V` снова.
- Постоянная плашка обучения слева сверху убрана; по `R` показывается только «Listening...».
- Мобы наносят обычный урон (`peacefulCombat=false`); твой ближний удар по мобу запускает
  экзамен по выбранной программе (EN — IELTS, DE — Deutsch B1→B2). Лук, Iron's Spells и
  голосовые навыки наносят обычный урон без запуска экзамена.
- В Hotbar/рюкзаке: `;` — открыть Sophisticated Backpacks (перенесено с `B`, чтобы `B` открывала
  колесо Iron's Spells).
- Для чистого прохождения создай новый мир; в старом прогрессе часть наград может быть уже
  получена.
