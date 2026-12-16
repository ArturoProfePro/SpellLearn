package com.spelllearn.mod.migration;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One-way compatibility migration from the former FreestyleRPG mod id and data keys to SpellLearn.
 * Migrations only run when the new key/file is absent, so regular play never overwrites SpellLearn
 * data with stale legacy state.
 */
public final class LegacyMigration {
  private static final Logger LOGGER = LoggerFactory.getLogger("SpellLearn-Migration");

  public static final String LEGACY_WORLD_DATA = "freestyle_world";
  public static final String LEGACY_PLAYER_PERSISTED = "PlayerPersisted";

  private static final String[][] PLAYER_KEYS = {
    {"freestyle_learning", "spelllearn_learning"},
    {"freestyle_wins", "spelllearn_wins"},
    {"freestyle_rhymes", "spelllearn_rhymes"},
    {"freestyle_setup", "spelllearn_setup"},
    {"freestyle_loyalty", "spelllearn_loyalty"},
    {"freestyle_ielts_daily", "spelllearn_ielts_daily"},
    {"freestyle_exam_booth", "spelllearn_exam_booth"},
  };
  private static final String LEGACY_IELTS_RECENT_PREFIX = "freestyle_ielts_recent_";
  private static final String IELTS_RECENT_PREFIX = "spelllearn_ielts_recent_";
  private static final Pattern LEGACY_TREE_COMMAND =
      Pattern.compile("(?m)(puffish_skills\\s+points\\s+(?:add|set)\\s+\\S+\\s+)freestyle\\b");

  private LegacyMigration() {}

  /** Runs all file-based migrations early during mod construction. */
  public static void migrateStartup(Path configDir, Path gameDir) {
    if (configDir != null) {
      migrateCommonConfig(configDir);
      migratePufferfishConfig(configDir);
      migrateClientConfig(configDir, configDir.resolve("spelllearn-client.properties"));
      migrateServerConfig(configDir, configDir.resolve("spelllearn-server.properties"));
      migrateDirectory(
          configDir.resolve("freestyle-course-audio"),
          configDir.resolve("spelllearn-course-audio"));
      migrateDirectory(
          configDir.resolve("freestyle-recordings"), configDir.resolve("spelllearn-recordings"));
    }
    if (gameDir != null) {
      migrateDirectory(gameDir.resolve("freestyle-voice"), gameDir.resolve("spelllearn-voice"));
    }
  }

  public static boolean migrateClientConfig(Path configDir, Path target) {
    return migrateFile(configDir.resolve("freestyle-client.properties"), target);
  }

  public static boolean migrateServerConfig(Path configDir, Path target) {
    return migrateFile(configDir.resolve("freestyle-server.properties"), target);
  }

  /** Moves legacy player keys to their SpellLearn names. Existing new keys win. */
  public static boolean migratePlayerPersisted(CompoundTag persisted) {
    if (persisted == null) {
      return false;
    }
    boolean changed = false;
    for (String[] pair : PLAYER_KEYS) {
      changed |= move(persisted, pair[0], pair[1]);
    }
    for (int tier = 1; tier <= 5; tier++) {
      changed |= move(persisted, LEGACY_IELTS_RECENT_PREFIX + tier, IELTS_RECENT_PREFIX + tier);
    }
    return changed;
  }

  /** Migrates the player's Forge persisted data before any gameplay code reads it. */
  public static boolean migratePlayer(Player player) {
    if (player == null) {
      return false;
    }
    CompoundTag data = player.getPersistentData();
    CompoundTag persisted = data.getCompound(LEGACY_PLAYER_PERSISTED);
    if (!migratePlayerPersisted(persisted)) {
      return false;
    }
    data.put(LEGACY_PLAYER_PERSISTED, persisted);
    return true;
  }

  /** Moves legacy mob flags stored directly in an entity's persistent data. */
  public static boolean migrateMob(Entity entity) {
    return entity != null
        && move(entity.getPersistentData(), "freestyle_had_no_ai", "spelllearn_had_no_ai");
  }

  /** Moves the legacy exam booth marker tag on old entities. */
  public static boolean migrateExamBooth(Entity entity) {
    return entity != null
        && move(entity.getPersistentData(), "freestyle_exam_booth", "spelllearn_exam_booth");
  }

  /** Moves the old Pufferfish Skills tree folder/config to the spelllearn category. */
  public static boolean migratePufferfishConfig(Path configDir) {
    if (configDir == null) {
      return false;
    }
    Path root = configDir.resolve("puffish_skills");
    Path legacyCategories = root.resolve("categories");
    Path legacyDir = legacyCategories.resolve("freestyle");
    Path currentDir = legacyCategories.resolve("spelllearn");
    if (!Files.isDirectory(legacyDir) || Files.exists(currentDir)) {
      return false;
    }
    try {
      Files.move(legacyDir, currentDir);
      Path configJson = root.resolve("config.json");
      if (Files.isRegularFile(configJson)) {
        String text = Files.readString(configJson, StandardCharsets.UTF_8);
        Files.writeString(
            configJson, text.replace("\"freestyle\"", "\"spelllearn\""), StandardCharsets.UTF_8);
      }
      Path categoryJson = currentDir.resolve("category.json");
      if (Files.isRegularFile(categoryJson)) {
        String text = Files.readString(categoryJson, StandardCharsets.UTF_8);
        Files.writeString(
            categoryJson,
            text.replace("FreestyleRPG", "SpellLearn").replace("freestyle", "spelllearn"),
            StandardCharsets.UTF_8);
      }
      Path definitionsJson = currentDir.resolve("definitions.json");
      if (Files.isRegularFile(definitionsJson)) {
        String text = Files.readString(definitionsJson, StandardCharsets.UTF_8);
        Files.writeString(
            definitionsJson,
            text.replace("FreestyleRPG", "SpellLearn").replace("freestyle", "spelllearn"),
            StandardCharsets.UTF_8);
      }
      LOGGER.info("Migrated Pufferfish tree config freestyle -> spelllearn");
      return true;
    } catch (IOException e) {
      LOGGER.warn("Pufferfish config migration failed: {}", e.toString());
      return false;
    }
  }

  /** Copies a legacy properties/config file to its new name when the new file is missing. */
  public static boolean migrateFile(Path legacy, Path current) {
    if (legacy == null || current == null) {
      return false;
    }
    try {
      if (!Files.isRegularFile(legacy) || Files.exists(current)) {
        return false;
      }
      if (current.getParent() != null) {
        Files.createDirectories(current.getParent());
      }
      Files.copy(legacy, current, StandardCopyOption.COPY_ATTRIBUTES);
      LOGGER.info("Migrated legacy file {} -> {}", legacy.getFileName(), current.getFileName());
      return true;
    } catch (IOException e) {
      LOGGER.warn("Legacy file migration failed {}: {}", legacy, e.toString());
      return false;
    }
  }

  /** Migrates the old common config, rewriting reward-tree ids to spelllearn. */
  public static boolean migrateCommonConfig(Path configDir) {
    if (configDir == null) {
      return false;
    }
    Path legacy = configDir.resolve("freestyle-common.toml");
    Path current = configDir.resolve("spelllearn-common.toml");
    if (!Files.isRegularFile(legacy) || Files.exists(current)) {
      return false;
    }
    try {
      String text = Files.readString(legacy, StandardCharsets.UTF_8);
      String migrated = LEGACY_TREE_COMMAND.matcher(text).replaceAll("$1spelllearn");
      Files.createDirectories(current.getParent());
      Files.writeString(current, migrated, StandardCharsets.UTF_8);
      LOGGER.info("Migrated legacy config {} -> {}", legacy.getFileName(), current.getFileName());
      return true;
    } catch (IOException e) {
      LOGGER.warn("Legacy config migration failed {}: {}", legacy, e.toString());
      return false;
    }
  }

  /** Moves an old cache/recording directory to its new name when the new one is absent. */
  public static boolean migrateDirectory(Path legacy, Path current) {
    if (legacy == null || current == null) {
      return false;
    }
    try {
      if (!Files.isDirectory(legacy) || Files.exists(current)) {
        return false;
      }
      if (current.getParent() != null) {
        Files.createDirectories(current.getParent());
      }
      Files.move(legacy, current);
      LOGGER.info(
          "Migrated legacy directory {} -> {}", legacy.getFileName(), current.getFileName());
      return true;
    } catch (IOException e) {
      LOGGER.warn("Legacy directory migration failed {}: {}", legacy, e.toString());
      return false;
    }
  }

  /**
   * Pufferfish Skills stores per-player category progress in world SavedData. Move the old {@code
   * puffish_skills:freestyle} bucket to {@code puffish_skills:spelllearn} when Pufferfish is
   * installed. Reflection keeps this mod optional and absent from compile dependencies.
   */
  public static boolean migratePufferfishSkills(MinecraftServer server) {
    if (server == null) {
      return false;
    }
    try {
      Class<?> serverDataClass = Class.forName("net.puffish.skillsmod.server.data.ServerData");
      Method getOrCreate = serverDataClass.getMethod("getOrCreate", MinecraftServer.class);
      Object serverData = getOrCreate.invoke(null, server);
      Field playersField = serverDataClass.getDeclaredField("players");
      playersField.setAccessible(true);
      Object playersObject = playersField.get(serverData);
      if (!(playersObject instanceof Map<?, ?> players) || players.isEmpty()) {
        return false;
      }
      ResourceLocation oldId = new ResourceLocation("puffish_skills", "freestyle");
      ResourceLocation newId = new ResourceLocation("puffish_skills", "spelllearn");
      boolean changed = false;
      for (Object playerData : players.values()) {
        if (playerData == null) {
          continue;
        }
        Field categoriesField = playerData.getClass().getDeclaredField("categories");
        categoriesField.setAccessible(true);
        Object categoriesObject = categoriesField.get(playerData);
        if (!(categoriesObject instanceof Map<?, ?> raw)) {
          continue;
        }
        @SuppressWarnings("unchecked")
        Map<ResourceLocation, Object> categories = (Map<ResourceLocation, Object>) raw;
        if (categories.containsKey(oldId) && !categories.containsKey(newId)) {
          Object value = categories.remove(oldId);
          if (value != null) {
            categories.put(newId, value);
            changed = true;
          }
        }
      }
      if (changed) {
        if (serverData instanceof SavedData saved) {
          saved.setDirty();
        }
        LOGGER.info("Migrated Pufferfish Skills progress {} -> {}", oldId, newId);
      }
      return changed;
    } catch (ClassNotFoundException e) {
      return false;
    } catch (ReflectiveOperationException | RuntimeException e) {
      LOGGER.warn("Pufferfish Skills migration skipped: {}", e.toString());
      return false;
    }
  }

  private static boolean move(CompoundTag tag, String oldKey, String newKey) {
    if (!tag.contains(oldKey)) {
      return false;
    }
    if (!tag.contains(newKey)) {
      Tag value = tag.get(oldKey);
      if (value != null) {
        tag.put(newKey, value.copy());
      }
    }
    tag.remove(oldKey);
    return true;
  }
}
