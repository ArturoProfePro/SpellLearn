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

- **52 мода**: Pufferfish's Skills + Attributes, Iron's Spells 'n Spellbooks + Dynamic Skill Trees,
  FTB Quests, Better Combat + Simply Swords, Dungeons and Taverns, L_Ender's Cataclysm,
  JEI + JER/JEP, Mouse Tweaks, AppleSkin, Controlling, Waystones, компасы, Jade, Carry On,
  Polymorph, Crafting Tweaks, Sophisticated Backpacks, Comforts и библиотеки.
- **FTB Quests**: две главы — `Learning Path` (награды за учёбу) и `Гайд по паку`
  (20 обучающих квестов по модам с нормальными item-наградами).
- **Learning RPG**: английский и немецкий, теория, активные спеллы, голосовой ввод.

## 4. Управление

| Клавиша / команда | Что делает |
|---|---|
| `Z` | FTB Quests (квест-бук) |
| `O` | Pufferfish's Skills (дерево навыков) |
| `K` | Learning Codex |
| `/learn skills` | Spell Book: стартовый спелл, skill test, привязки слов спеллов |
| `/learn type` | Active recall: печатать слово |
| `V` / `/learn voice` | Голосовое вспоминание текущего слова |
| `R` | **Голосовой каст спелла**: нажми `R`, произнеси одно из закреплённых слов, показанных над хотбаром (например `Dash: threat · Haste: exacerbate · Prospect: environment`) |
| `/learn theory` | Немецкая теория (12 тем) |
| `B` / `U` | Iron's Spells: колесо заклинаний / каст из книги |
| `I` / `M` | Cataclysm: способности нагрудника / ботинок |
| `R` / `U` / `A` в JEI | Рецепт / применение / закладка (при курсоре на предмете в интерфейсе) |

### Как работают спеллы

- Каждый активный спелл (`Word Dash`, `Haste Rune`, `Prospector's Chant`) закреплён за одним
  словом в активном треке.
- **Каст только голосом:** нажми `R`, произнеси закреплённое слово. Сервер проверит его,
  спишет 1 заряд, поставит кулдаун и применит эффект.
- `V` и обычный typed recall просто тренируют слова и дают заряды — они **не кастуют**.
- После skill test и после экзамена IELTS слова всех трёх спеллов пересобираются из твоих
  ошибок; в чат приходит отчёт `Spell words changed: Word Dash: old → new [Easy]; ...`.
- Сложность слова: `Dash` — Easy, `Haste` — Medium, `Prospect` — Hard; сложность немного
  усиливает эффект.

## 5. Полезные заметки

- Если голосовая модель ещё грузится, подожди пару секунд и нажми `R`/`V` снова.
- Постоянная плашка обучения слева сверху убрана; подсказки теперь появляются над хотбаром.
- Прямой удар по мобу запускает старую систему IELTS-боя; для обычного боя используй
  Iron's Spells и лук.
- Для чистого прохождения создай новый мир; в старом прогрессе часть наград может быть уже
  получена.
