package com.spelllearn.mod.client;

import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.audio.BeatPlayer;
import java.io.InputStream;
import java.lang.Character.UnicodeBlock;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.registries.ForgeRegistries;

final class MobRap {
  private static final MobRap.Trimmed NONE = new MobRap.Trimmed(new float[0], 0);
  private static final Map<ResourceLocation, MobRap.Trimmed> CLIPS = new HashMap<>();
  private static final String VOWELS = "аеёиоуыэюя";
  private static final String VOWELS_EN = "aeiouy";
  private static final float[] MELODY =
      new float[] {1.0F, 1.12F, 1.25F, 1.12F, 0.95F, 1.05F, 1.2F, 0.9F};
  private static final Map<String, SoundEvent> OVERRIDE =
      Map.ofEntries(
          Map.entry("minecraft:creeper", SoundEvents.CREEPER_PRIMED),
          Map.entry("minecraft:goat", SoundEvents.GOAT_SCREAMING_AMBIENT),
          Map.entry("minecraft:iron_golem", SoundEvents.IRON_GOLEM_HURT),
          Map.entry("minecraft:slime", SoundEvents.SLIME_SQUISH_SMALL),
          Map.entry("minecraft:magma_cube", SoundEvents.MAGMA_CUBE_SQUISH_SMALL),
          Map.entry("minecraft:ender_dragon", SoundEvents.ENDER_DRAGON_GROWL),
          Map.entry("minecraft:warden", SoundEvents.WARDEN_AMBIENT),
          Map.entry("minecraft:shulker", SoundEvents.SHULKER_AMBIENT),
          Map.entry("minecraft:turtle", SoundEvents.TURTLE_AMBIENT_LAND),
          Map.entry("minecraft:silverfish", SoundEvents.SILVERFISH_AMBIENT),
          Map.entry("minecraft:guardian", SoundEvents.GUARDIAN_AMBIENT_LAND),
          Map.entry("minecraft:elder_guardian", SoundEvents.ELDER_GUARDIAN_AMBIENT_LAND),
          Map.entry("minecraft:wither", SoundEvents.WITHER_AMBIENT),
          Map.entry("minecraft:snow_golem", SoundEvents.SNOW_GOLEM_AMBIENT));
  private static Method ambient;
  private static Method hurt;

  private MobRap() {}

  static MobRap.Pattern of(String line, int bpl) {
    String text = line.strip();
    int cut = BattleHud.lastWordStart(text);
    String headText = text.substring(0, cut).strip();
    String[] head = headText.isEmpty() ? new String[0] : headText.split("\\s+");
    String last = text.substring(cut).toLowerCase(Locale.ROOT);
    int cellCount = Math.max(1, bpl - 1);
    List<String> units = new ArrayList<>();
    List<Integer> syl = new ArrayList<>();
    String pending = "";

    for (String w : head) {
      int v = vowels(w.toLowerCase(Locale.ROOT));
      if (v == 0) {
        pending = pending.isEmpty() ? w : pending + " " + w;
      } else {
        units.add(pending.isEmpty() ? w : pending + " " + w);
        syl.add(v);
        pending = "";
      }
    }

    if (!pending.isEmpty()) {
      if (units.isEmpty()) {
        units.add(pending);
        syl.add(0);
      } else {
        units.set(units.size() - 1, units.get(units.size() - 1) + " " + pending);
      }
    }

    int headSyl = 0;

    for (int v : syl) {
      headSyl += v;
    }

    int[] cellOf = split(syl, cellCount);
    String[] cells = new String[cellCount];
    int[] cellSyl = new int[cellCount];
    Arrays.fill(cells, "");

    for (int i = 0; i < units.size(); i++) {
      int c = cellOf[i];
      cells[c] = cells[c].isEmpty() ? units.get(i) : cells[c] + " " + units.get(i);
      cellSyl[c] += syl.get(i);
    }

    int lastSyl = Math.max(1, vowels(last));
    int stress = stressIndex(last, lastSyl);
    int total = headSyl + lastSyl;
    int pre = headSyl + stress;
    int post = lastSyl - stress - 1;
    float target = bpl - 1;
    float[] at = new float[total];
    int k = 0;

    for (int c = 0; c < cellCount; c++) {
      int n = cellSyl[c] + (c == cellCount - 1 ? stress : 0);
      float step = n <= 2 ? 0.5F : (n <= 4 ? 0.25F : 1.0F / n);

      for (int j = 0; j < n; j++) {
        at[k++] = c + step * j;
      }
    }

    at[pre] = target;
    float step = post <= 1 ? 0.5F : Math.min(0.5F, 0.9F / post);

    for (int i = 1; i <= post; i++) {
      at[pre + i] = target + step * i;
    }

    float[] volume = new float[total];
    float[] pitch = new float[total];

    for (int i = 0; i < total; i++) {
      boolean onBeat = Math.abs(at[i] - Math.round(at[i])) < 0.001;
      volume[i] = i == pre ? 1.0F : (onBeat ? 0.85F : 0.6F);
      pitch[i] =
          i == pre ? 1.35F : (i > pre ? 0.95F - 0.05F * (i - pre) : MELODY[i % MELODY.length]);
      pitch[i] = Math.max(0.8F, Math.min(1.4F, pitch[i]));
    }

    return new MobRap.Pattern(at, volume, pitch, cells);
  }

  private static int[] split(List<Integer> syl, int cells) {
    int k = syl.size();
    int[] out = new int[k];
    if (k <= cells) {
      int i = 0;

      while (i < k) {
        out[i] = i++;
      }

      return out;
    } else {
      int[] cuts = new int[cells - 1];
      double[] best = new double[] {1.7976931348623157E308};
      int[] bestCuts = new int[cells - 1];
      double avg = (double) syl.stream().mapToInt(Integer::intValue).sum() / cells;
      searchCuts(syl, cells, cuts, 0, 1, avg, best, bestCuts);
      int c = 0;

      for (int i = 0; i < k; i++) {
        while (c < cells - 1 && i >= bestCuts[c]) {
          c++;
        }

        out[i] = c;
      }

      return out;
    }
  }

  private static void searchCuts(
      List<Integer> syl,
      int cells,
      int[] cuts,
      int depth,
      int from,
      double avg,
      double[] best,
      int[] bestCuts) {
    int k = syl.size();
    if (depth == cells - 1) {
      double cost = 0.0;
      int start = 0;

      for (int c = 0; c < cells; c++) {
        int end = c < cells - 1 ? cuts[c] : k;
        int sum = 0;

        for (int i = start; i < end; i++) {
          sum += syl.get(i);
        }

        cost += (sum - avg) * (sum - avg);
        start = end;
      }

      if (cost < best[0]) {
        best[0] = cost;
        System.arraycopy(cuts, 0, bestCuts, 0, cuts.length);
      }
    } else {
      for (int at = from; at <= k - (cells - 1 - depth); at++) {
        cuts[depth] = at;
        searchCuts(syl, cells, cuts, depth + 1, at + 1, avg, best, bestCuts);
      }
    }
  }

  private static int vowels(String w) {
    int n = 0;
    boolean cyr = false;

    for (char c : w.toCharArray()) {
      if ("аеёиоуыэюя".indexOf(c) >= 0) {
        n++;
      }

      if (UnicodeBlock.of(c) == UnicodeBlock.CYRILLIC) {
        cyr = true;
      }
    }

    return cyr ? n : englishSyllables(w);
  }

  static int englishSyllables(String w) {
    StringBuilder sb = new StringBuilder();

    for (char c : w.toCharArray()) {
      if (c >= 'a' && c <= 'z') {
        sb.append(c);
      }
    }

    String t = sb.toString();
    if (t.isEmpty()) {
      return 0;
    }

    int n = 0;
    boolean prev = false;

    for (int i = 0; i < t.length(); i++) {
      boolean v = "aeiouy".indexOf(t.charAt(i)) >= 0 && (i != 0 || t.charAt(i) != 'y');
      if (v && !prev) {
        n++;
      }

      prev = v;
    }

    int len = t.length();
    if (n > 1
        && t.endsWith("e")
        && "aeiouy".indexOf(t.charAt(len - 2)) < 0
        && (!t.endsWith("le") || len <= 2 || "aeiouy".indexOf(t.charAt(len - 3)) >= 0)) {
      n--;
    }

    return Math.max(1, n);
  }

  private static int stressIndex(String word, int syllables) {
    int idx = 0;

    for (char c : word.toCharArray()) {
      if ("аеёиоуыэюя".indexOf(c) >= 0) {
        if (c == 1105) {
          return idx;
        }

        idx++;
      }
    }

    return syllables >= 2 ? syllables - 2 : 0;
  }

  static SoundEvent sound(Mob mob) {
    ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(mob.getType());
    SoundEvent s = id == null ? null : OVERRIDE.get(id.toString());
    if (s != null) {
      return s;
    }

    try {
      if (ambient == null) {
        ambient = ObfuscationReflectionHelper.findMethod(Mob.class, "m_7515_", new Class[0]);
      }

      s = (SoundEvent) ambient.invoke(mob);
      if (s != null) {
        return s;
      }

      if (hurt == null) {
        hurt =
            ObfuscationReflectionHelper.findMethod(
                LivingEntity.class, "m_7975_", new Class[] {DamageSource.class});
      }

      s = (SoundEvent) hurt.invoke(mob, mob.damageSources().generic());
    } catch (Exception var4) {
    }

    return s != null ? s : (SoundEvent) SoundEvents.NOTE_BLOCK_BIT.value();
  }

  static MobRap.Clip clip(SoundEvent event, RandomSource random) {
    Minecraft mc = Minecraft.getInstance();
    WeighedSoundEvents ev = mc.getSoundManager().getSoundEvent(event.getLocation());
    if (ev == null) {
      return null;
    }

    Sound s = ev.getSound(random);
    MobRap.Trimmed t = CLIPS.computeIfAbsent(s.getLocation(), k -> load(mc, s));
    return t.pcm.length == 0
        ? null
        : new MobRap.Clip(t.pcm, t.rate, s.getVolume().sample(random), s.getPitch().sample(random));
  }

  private static MobRap.Trimmed load(Minecraft mc, Sound s) {
    Optional<Resource> res = mc.getResourceManager().getResource(s.getPath());
    if (res.isEmpty()) {
      return NONE;
    }

    try (InputStream in = res.get().open()) {
      BeatPlayer.Pcm p = BeatPlayer.decode(in.readAllBytes(), s.getPath().toString());
      int ch = p.channels();
      float[] mono = new float[p.data().length / ch];

      for (int i = 0; i < mono.length; i++) {
        float sum = 0.0F;

        for (int c = 0; c < ch; c++) {
          sum += p.data()[i * ch + c];
        }

        mono[i] = sum / ch / 32768.0F;
      }

      if (mono.length < 2) {
        return NONE;
      }

      int start = onset(mono, p.rate());
      float[] out = Arrays.copyOfRange(mono, start, mono.length);
      int fade = Math.min(out.length, p.rate() / 250);

      for (int i = 0; i < fade; i++) {
        out[i] *= (float) i / fade;
      }

      SpellLearnMod.LOGGER.info(
          "MobRap trim {} start={}ms of {}ms",
          new Object[] {s.getLocation(), start * 1000L / p.rate(), mono.length * 1000L / p.rate()});
      return new MobRap.Trimmed(out, p.rate());
    } catch (Exception e) {
      SpellLearnMod.LOGGER.warn("MobRap cannot load {}: {}", s.getPath(), e.toString());
      return NONE;
    }
  }

  static int onset(float[] x, int rate) {
    int w = Math.max(1, rate / 100);
    int h = Math.max(1, rate / 200);
    int frames = x.length <= w ? 1 : (x.length - w) / h + 1;
    double[] env = new double[frames];
    int peak = 0;

    for (int i = 0; i < frames; i++) {
      double sum = 0.0;
      int to = Math.min(i * h + w, x.length);

      for (int j = i * h; j < to; j++) {
        double v = x[j];
        sum += v * v;
      }

      env[i] = Math.sqrt(sum / w);
      if (env[i] > env[peak]) {
        peak = i;
      }
    }

    double threshold = env[peak] * 0.1;
    int on = 0;

    while (on < peak && env[on] < threshold) {
      on++;
    }

    int start = on * h;
    if ((peak - on) * h > rate / 4) {
      start = Math.max(start, peak * h - rate * 3 / 100);
    }

    return start;
  }

  record Clip(float[] pcm, int rate, float volume, float pitch) {}

  record Pattern(float[] at, float[] volume, float[] pitch, String[] cells) {}

  private record Trimmed(float[] pcm, int rate) {}
}
