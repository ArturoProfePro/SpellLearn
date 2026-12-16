package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Compile-time boundaries for the pure learning modules. */
class LearningModuleBoundaryTest {
  private static final Path SOURCE = Path.of("src/main/java/com/spelllearn/mod/learning");

  @Test
  void apiCoreAndContentDoNotImportMinecraft() throws IOException {
    for (String module : List.of("api", "core", "content")) {
      for (Path file : javaFiles(SOURCE.resolve(module))) {
        String source = Files.readString(file, StandardCharsets.UTF_8);
        assertFalse(
            source.contains("import net.minecraft.")
                || source.contains("import net.minecraftforge."),
            module + " has a Minecraft import: " + file);
      }
    }
  }

  @Test
  void apiDoesNotDependOnCoreOrContent() throws IOException {
    for (Path file : javaFiles(SOURCE.resolve("api"))) {
      String source = Files.readString(file, StandardCharsets.UTF_8);
      assertFalse(source.contains("import com.spelllearn.mod.learning.core."), file.toString());
      assertFalse(source.contains("import com.spelllearn.mod.learning.content."), file.toString());
      assertFalse(source.contains("import com.spelllearn.mod.learning.server."), file.toString());
      assertFalse(source.contains("import com.spelllearn.mod.learning.client."), file.toString());
    }
  }

  @Test
  void coreDoesNotDependOnServerClientOrNet() throws IOException {
    for (Path file : javaFiles(SOURCE.resolve("core"))) {
      String source = Files.readString(file, StandardCharsets.UTF_8);
      assertFalse(source.contains("import com.spelllearn.mod.learning.server."), file.toString());
      assertFalse(source.contains("import com.spelllearn.mod.learning.client."), file.toString());
      assertFalse(source.contains("import com.spelllearn.mod.learning.net."), file.toString());
    }
  }

  @Test
  void learningCodeDoesNotDependOnLegacyBattleManager() throws IOException {
    for (String module : List.of("api", "core", "content", "server", "client", "net")) {
      for (Path file : javaFiles(SOURCE.resolve(module))) {
        String source = Files.readString(file, StandardCharsets.UTF_8);
        assertFalse(
            source.contains("import com.spelllearn.mod.server.BattleManager"),
            "legacy BattleManager leaked into " + module + ": " + file);
      }
    }
  }

  @Test
  void legacyBattleManagerDoesNotDependOnLearningCode() throws IOException {
    Path battle = Path.of("src/main/java/com/spelllearn/mod/server/BattleManager.java");
    String source = Files.readString(battle, StandardCharsets.UTF_8);
    assertFalse(source.contains("import com.spelllearn.mod.learning"), battle.toString());
  }

  @Test
  void contentDependsOnlyOnApiAndLibraries() throws IOException {
    for (Path file : javaFiles(SOURCE.resolve("content"))) {
      String source = Files.readString(file, StandardCharsets.UTF_8);
      assertFalse(source.contains("import com.spelllearn.mod.learning.server."), file.toString());
      assertFalse(source.contains("import com.spelllearn.mod.learning.client."), file.toString());
      assertFalse(source.contains("import com.spelllearn.mod.learning.net."), file.toString());
      assertFalse(source.contains("import com.spelllearn.mod.learning.core."), file.toString());
    }
  }

  private static List<Path> javaFiles(Path dir) throws IOException {
    assertTrue(Files.isDirectory(dir), "missing module source directory: " + dir);
    try (Stream<Path> stream = Files.walk(dir)) {
      return stream.filter(p -> p.toString().endsWith(".java")).toList();
    }
  }
}
