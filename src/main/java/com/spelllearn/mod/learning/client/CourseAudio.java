package com.spelllearn.mod.learning.client;

import com.spelllearn.mod.SpellLearnMod;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraftforge.fml.loading.FMLPaths;

/** Extracts bundled course audio resources to the game config folder for ffmpeg playback. */
final class CourseAudio {
  private static final String RESOURCE_PREFIX = "/assets/spelllearn/learning/";

  private CourseAudio() {}

  static Path extract(String relativeResource) {
    if (relativeResource == null || relativeResource.isBlank()) {
      return null;
    }
    String rel = relativeResource.strip();
    while (rel.startsWith("/")) {
      rel = rel.substring(1);
    }
    try {
      Path config = FMLPaths.CONFIGDIR.get();
      if (config == null) {
        return null;
      }
      Path target = config.resolve("spelllearn-course-audio").resolve(Path.of(rel).getFileName());
      Files.createDirectories(target.getParent());
      try (InputStream in = CourseAudio.class.getResourceAsStream(RESOURCE_PREFIX + rel)) {
        if (in == null) {
          SpellLearnMod.LOGGER.warn("Course audio resource missing: {}", rel);
          return null;
        }
        byte[] bytes = in.readAllBytes();
        if (!Files.isRegularFile(target) || Files.size(target) != bytes.length) {
          Files.write(target, bytes);
        }
      }
      return target;
    } catch (IOException e) {
      SpellLearnMod.LOGGER.warn("Course audio extract failed {}: {}", rel, e.toString());
      return null;
    }
  }
}
