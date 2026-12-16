package com.spelllearn.mod.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LegacyMigrationTest {

  @Test
  void migratesLegacyPlayerPersistedKeys() {
    CompoundTag persisted = new CompoundTag();
    persisted.putString("freestyle_learning", "{\"version\":2}");
    persisted.putInt("freestyle_loyalty", 42);
    CompoundTag wins = new CompoundTag();
    wins.putInt("minecraft:zombie", 3);
    persisted.put("freestyle_wins", wins);
    ListTag recent = new ListTag();
    recent.add(StringTag.valueOf("prompt-2"));
    persisted.put("freestyle_ielts_recent_2", recent);

    assertTrue(LegacyMigration.migratePlayerPersisted(persisted));

    assertEquals("{\"version\":2}", persisted.getString("spelllearn_learning"));
    assertEquals(42, persisted.getInt("spelllearn_loyalty"));
    assertEquals(3, persisted.getCompound("spelllearn_wins").getInt("minecraft:zombie"));
    assertEquals(1, persisted.getList("spelllearn_ielts_recent_2", 8).size());
    for (String legacy :
        new String[] {
          "freestyle_learning", "freestyle_loyalty", "freestyle_wins", "freestyle_ielts_recent_2"
        }) {
      assertFalse(persisted.contains(legacy), legacy);
    }
    assertFalse(LegacyMigration.migratePlayerPersisted(persisted));
  }

  @Test
  void existingSpellLearnKeyWinsOverLegacyValue() {
    CompoundTag persisted = new CompoundTag();
    persisted.putString("freestyle_learning", "legacy");
    persisted.putString("spelllearn_learning", "current");

    assertTrue(LegacyMigration.migratePlayerPersisted(persisted));

    assertEquals("current", persisted.getString("spelllearn_learning"));
    assertFalse(persisted.contains("freestyle_learning"));
  }

  @Test
  void migratesLegacyConfigWithoutOverwritingNewFile(@TempDir Path temp) throws Exception {
    Path config = temp.resolve("config");
    Files.createDirectories(config);
    Path legacy = config.resolve("freestyle-client.properties");
    Path target = config.resolve("spelllearn-client.properties");
    Files.writeString(legacy, "ai_key=legacy-secret\n");

    assertTrue(LegacyMigration.migrateClientConfig(config, target));
    assertEquals("ai_key=legacy-secret\n", Files.readString(target));

    Files.writeString(legacy, "ai_key=changed-legacy\n");
    assertFalse(LegacyMigration.migrateClientConfig(config, target));
    assertEquals("ai_key=legacy-secret\n", Files.readString(target));
  }

  @Test
  void migratesCommonConfigRewardTreeCommand(@TempDir Path temp) throws Exception {
    Path config = temp.resolve("config");
    Files.createDirectories(config);
    Path legacy = config.resolve("freestyle-common.toml");
    Path target = config.resolve("spelllearn-common.toml");
    Files.writeString(
        legacy,
        "onExam = [\"puffish_skills points add {player} freestyle {exam_points}\"]\n"
            + "onMastery = [\"puffish_skills points add {player} freestyle 1\"]\n");

    assertTrue(LegacyMigration.migrateCommonConfig(config));

    String migrated = Files.readString(target);
    assertTrue(migrated.contains("puffish_skills points add {player} spelllearn {exam_points}"));
    assertTrue(migrated.contains("puffish_skills points add {player} spelllearn 1"));
    assertFalse(migrated.contains(" freestyle "));
  }

  @Test
  void migratesPufferfishTreeConfigDirectory(@TempDir Path temp) throws Exception {
    Path root = temp.resolve("config/puffish_skills");
    Path legacyDir = root.resolve("categories/freestyle");
    Files.createDirectories(legacyDir);
    Files.writeString(root.resolve("config.json"), "{\"categories\": [\"freestyle\"]}\n");
    Files.writeString(
        legacyDir.resolve("category.json"),
        "{\"title\": \"FreestyleRPG — Path of Word & Magic\"}\n");
    Files.writeString(
        legacyDir.resolve("definitions.json"),
        "{\"title\": \"FreestyleRPG — Path of Word & Magic\"}\n");

    assertTrue(LegacyMigration.migratePufferfishConfig(temp.resolve("config")));

    Path currentDir = root.resolve("categories/spelllearn");
    assertTrue(Files.isDirectory(currentDir));
    assertFalse(Files.exists(legacyDir));
    assertTrue(Files.readString(root.resolve("config.json")).contains("\"spelllearn\""));
    assertTrue(Files.readString(currentDir.resolve("category.json")).contains("SpellLearn"));
    assertTrue(Files.readString(currentDir.resolve("definitions.json")).contains("SpellLearn"));
  }

  @Test
  void movesLegacyCacheDirectoryOnlyWhenNewOneIsAbsent(@TempDir Path temp) throws Exception {
    Path config = temp.resolve("config");
    Path legacy = config.resolve("freestyle-recordings");
    Path target = config.resolve("spelllearn-recordings");
    Files.createDirectories(legacy);
    Files.writeString(legacy.resolve("take.wav"), "audio");

    assertTrue(LegacyMigration.migrateDirectory(legacy, target));
    assertFalse(Files.exists(legacy));
    assertEquals("audio", Files.readString(target.resolve("take.wav")));

    Files.createDirectories(legacy);
    Files.writeString(legacy.resolve("other.wav"), "old");
    assertFalse(LegacyMigration.migrateDirectory(legacy, target));
    assertTrue(Files.exists(legacy.resolve("other.wav")));
  }
}
