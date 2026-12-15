# Freestyle Learning RPG — микро-пак 1.0.0

Лёгкий RPG-пак для **Minecraft 1.20.1 + Forge 47.4.29**, собранный вокруг learning-мода
`freestyle-1.0.0.jar`: учёба даёт очки навыков, навыки дают реальные статы и доступ к магии,
а исследование мира (данжи, боссы, Better Combat) — мотивацию учиться дальше.

**13 основных модов + 13 обязательных библиотек + наш мод = 27 jar**, без тяжёлой генерации и
лишних механик.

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
| **FTB Quests** | 2001.4.22 | Квест-бук «Learning Path»; квесты закрываются нашими хуками |
| **Better Combat** | 1.9.0+1.20.1 | Приятная лёгкая боёвка |
| **Simply Swords** | 1.70.2-1.20.1 | Оружие и уникальные эффекты под Better Combat |
| **Dungeons and Taverns** | 3.0.3.f+mod | Данжи и таверны в генерации мира |
| **L_Ender's Cataclysm** | 3.31 | Боссы и структуры для высокоуровневого контента |
| **Jade** | 11.13.3+forge | Плашка с информацией о блоке/мобе |
| **Embeddium** | 0.3.31+mc1.20.1 | Оптимизация рендера |
| **FerriteCore** | 6.0.1 | Оптимизация памяти |
| **ModernFix** | 5.28.9+mc1.20.1 | Быстрый запуск и оптимизации |

> В исходном предложении был «Iron's Spellbooks Compat», но отдельного мода с таким названием
> для Forge 1.20.1 на Modrinth нет. Вместо него поставлен реальный совместимый аддон
> **Iron's Spells 'n Spellbooks Dynamic Skill Trees** (плюс зависимость
> **Pufferfish's Unofficial Additions**), который добавляет деревья Iron's Spells прямо в
> Pufferfish's Skills.

Библиотеки (ставятся автоматически): Pufferfish's Unofficial Additions 2.2.4, Architectury API
9.2.14, Iron's Lib 1.20.1-2.4.0, GeckoLib 4.8.6, Curios API 5.14.1, playerAnimator
1.0.2-rc1, Cloth Config 11.1.165, Simply Tooltips 0.1.5, Fzzy Config 0.7.7, Kotlin for Forge
4.13.0, Lionfish API 3.0, FTB Library 2001.2.13, FTB Teams 2001.3.2.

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
| Type recall / quick cast / voice recall | `/learn type`, `R`, `V` |
| Skills Book (выбор стартового спелла) | `/learn skills` |
| Iron's spell wheel / cast spellbook | `B` / `U` |
| Cataclysm chestplate / boots ability | `I` / `M` |
| FTB Quests book | `/ftbquests open_book` |

## Как связана учёба и RPG

Хук наград живёт в `config/freestyle-common.toml` в секции `[learningRewards]`:

```toml
[learningRewards]
onMastery  = ["puffish_skills points add {player} {track} 1", "ftbquests change_progress {player} complete 6100000000000002"]
onTheory   = ["puffish_skills points add {player} {track} 1", "ftbquests change_progress {player} complete 6100000000000003"]
onSkillTest = ["puffish_skills points add {player} {track} 1", "ftbquests change_progress {player} complete 6100000000000004"]
onExam     = ["puffish_skills points add {player} {track} 2", "ftbquests change_progress {player} complete 6100000000000005"]
```

Команды выполняются server-side с повышенными правами, выводятся в лог как
`Learning reward command for <player>: ...`.

Плейсхолдеры: `{player}`, `{uuid}`, `{track}` (`en`/`de`), `{word}`, `{word_text}`,
`{spell}`, `{level}`, `{node}`, `{sessions}`, `{mistakes}`. Можно писать несколько команд через
запятую в списке TOML или через перевод строки в одной строке.

Что происходит в игре:

1. **Mastery слова** (3 правильных ответа подряд) → +1 очко в ветку языка (`en`/`de`) и квест
   «Master a word».
2. **Теория** (`/learn theory`, `C`) → +1 очко в `de` и квест «Complete a theory topic».
3. **Skill test спелла** (`/learn skills` → тест слов-активаторов) → +1 очко и квест
   «Pass a spell skill test».
4. **Новый IELTS-сеанс** (exam/writing/practice, импорт ошибок) → +2 очка в `en` и квест
   «Complete an IELTS session».

Проверено live: завершение темы теории начислило `puffish_skills points add ArturoPro de 1`,
очко появилось в Pufferfish's Skills, нода «Der / Die / Das» открылась и дала `+2 max health`
(атрибут `22.0`), а FTB Quests автоматически закрыла соответствующий квест.

## Деревья Pufferfish's Skills

Лежат в `config/puffish_skills/` (категории `en` и `de`, id `puffish_skills:en` /
`puffish_skills:de`; в командах хватает короткого `en` / `de`):

- **English — IELTS Guild** (ветки Speaking / Writing / Reading, 9 нод):
  скорость спринта, здоровье, spell power, скорость копания, броня, мана, удача, скорость,
  +10% опыта;
- **Deutsch — Lernpfad** (ветки Artikel / Fälle / Verben, 9 нод):
  здоровье, скорость, лечение, броня, урон, прочность брони, скорость копания, cooldown reduction,
  мана.

Точки можно тратить в окне Pufferfish's Skills (клавиша `O`). Дерево `irons_skills`
(Magic I/II, Primary/Secondary School) из Dynamic Skill Trees качается опытом за касты Iron's
Spells; при желании его тоже можно питать от учёбы, добавив в хуки команду с категорией
`irons_skills:magic1` и т.д.

## FTB Quests

Квест-бук «Learning Path» лежит в `config/ftbquests/quests/` (глава `learning.snbt`, 4 квеста
цепочкой). Открыть: `/ftbquests open_book`. Квесты с галками (`checkmark`) закрываются хуками
автоматически; редактирование/перезагрузка: `/ftbquests editing_mode true`,
`/ftbquests reload`.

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
