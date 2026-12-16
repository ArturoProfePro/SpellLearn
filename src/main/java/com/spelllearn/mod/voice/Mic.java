package com.spelllearn.mod.voice;

import java.util.ArrayList;
import java.util.List;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine.Info;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.TargetDataLine;

public final class Mic {
  public static final AudioFormat FORMAT = new AudioFormat(16000.0F, 16, 1, true, false);

  private Mic() {}

  public static List<String> devices() {
    List<String> names = new ArrayList<>();
    Info want = new Info(TargetDataLine.class, FORMAT);

    for (javax.sound.sampled.Mixer.Info info : AudioSystem.getMixerInfo()) {
      try {
        Mixer mixer = AudioSystem.getMixer(info);
        if (mixer.isLineSupported(want)) {
          names.add(info.getName());
        }
      } catch (Exception var7) {
      }
    }

    return names;
  }

  public static TargetDataLine open(String name) throws Exception {
    Info want = new Info(TargetDataLine.class, FORMAT);
    if (name != null && !name.isEmpty()) {
      for (javax.sound.sampled.Mixer.Info info : AudioSystem.getMixerInfo()) {
        if (info.getName().equals(name)) {
          Mixer mixer = AudioSystem.getMixer(info);
          if (mixer.isLineSupported(want)) {
            TargetDataLine line = (TargetDataLine) mixer.getLine(want);
            line.open(FORMAT, 3200);
            return line;
          }
        }
      }
    }

    TargetDataLine line = (TargetDataLine) AudioSystem.getLine(want);
    line.open(FORMAT, 3200);
    return line;
  }
}
