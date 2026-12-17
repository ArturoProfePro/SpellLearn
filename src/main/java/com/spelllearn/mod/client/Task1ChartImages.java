package com.spelllearn.mod.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.battle.IeltsOfflineBank;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** Loads real IELTS Task 1 chart PNGs from the mod resources as cached dynamic textures. */
final class Task1ChartImages {
  record Loaded(ResourceLocation texture, int width, int height, boolean available) {}

  private static final Map<String, Loaded> CACHE = new ConcurrentHashMap<>();

  private Task1ChartImages() {}

  static Loaded get(IeltsOfflineBank.WritingExam prompt) {
    if (prompt == null || prompt.imageResource() == null || prompt.imageResource().isBlank()) {
      return null;
    }
    String key = prompt.id() + "|" + prompt.imageResource();
    return CACHE.computeIfAbsent(key, ignored -> load(prompt));
  }

  private static Loaded load(IeltsOfflineBank.WritingExam prompt) {
    String rel = prompt.imageResource().strip();
    while (rel.startsWith("/")) {
      rel = rel.substring(1);
    }
    if (!rel.startsWith("assets/")) {
      rel = "assets/spelllearn/" + rel;
    }
    try (InputStream in = Task1ChartImages.class.getResourceAsStream("/" + rel)) {
      if (in == null) {
        SpellLearnMod.LOGGER.warn("Task 1 chart image missing: {}", rel);
        return new Loaded(null, 0, 0, false);
      }
      NativeImage image = NativeImage.read(in);
      int width = image.getWidth();
      int height = image.getHeight();
      if (width <= 0 || height <= 0) {
        image.close();
        SpellLearnMod.LOGGER.warn("Task 1 chart image empty: {}", rel);
        return new Loaded(null, 0, 0, false);
      }
      DynamicTexture texture = new DynamicTexture(image);
      ResourceLocation location =
          new ResourceLocation(
              "spelllearn", "task1/" + prompt.id().replaceAll("[^a-z0-9/._-]", "_"));
      Minecraft.getInstance().getTextureManager().register(location, texture);
      return new Loaded(location, width, height, true);
    } catch (Exception e) {
      SpellLearnMod.LOGGER.warn("Task 1 chart image failed {}: {}", rel, e.toString());
      return new Loaded(null, 0, 0, false);
    }
  }
}
