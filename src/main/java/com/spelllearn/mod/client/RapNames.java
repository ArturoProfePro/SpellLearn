package com.spelllearn.mod.client;

import java.util.List;
import java.util.Random;

public final class RapNames {
  private static final List<String> PREFIX =
      List.of("MC", "Лил", "Биг", "Янг", "Кид", "Сэр", "Царь", "Дон");
  private static final List<String> ROOT =
      List.of(
          "Кирка",
          "Булыжник",
          "Верстак",
          "Факел",
          "Землекоп",
          "Обсидиан",
          "Редстоун",
          "Алмаз",
          "Шахтёр",
          "Крафт",
          "Незерит",
          "Сундук",
          "Лопата",
          "Печка",
          "Гравий",
          "Бедрок",
          "Динамит",
          "Лазурит",
          "Мотыга",
          "Ведро",
          "Портал",
          "Слизень",
          "Тотем",
          "Кремень");
  private static final List<String> SUFFIX = List.of(" 2007", " Бэби", "-Бой", " Младший");
  private static final List<String> PREFIX_EN =
      List.of("MC", "Lil", "Big", "Young", "Kid", "Sir", "King", "Don");
  private static final List<String> ROOT_EN =
      List.of(
          "Pickaxe",
          "Cobblestone",
          "Workbench",
          "Torch",
          "Digger",
          "Obsidian",
          "Redstone",
          "Diamond",
          "Miner",
          "Craft",
          "Netherite",
          "Chest",
          "Shovel",
          "Furnace",
          "Gravel",
          "Bedrock",
          "TNT",
          "Lapis",
          "Hoe",
          "Bucket",
          "Portal",
          "Slime",
          "Totem",
          "Flint");
  private static final List<String> SUFFIX_EN = List.of(" 2007", " Baby", " Boy", " Jr.");

  private RapNames() {}

  public static String random(Random r, String lang) {
    boolean ru = lang.equals("ru");
    List<String> prefix = ru ? PREFIX : PREFIX_EN;
    List<String> root = ru ? ROOT : ROOT_EN;
    List<String> suffix = ru ? SUFFIX : SUFFIX_EN;
    String name = prefix.get(r.nextInt(prefix.size())) + " " + root.get(r.nextInt(root.size()));
    if (r.nextInt(3) == 0) {
      name = name + suffix.get(r.nextInt(suffix.size()));
    }

    return name;
  }
}
