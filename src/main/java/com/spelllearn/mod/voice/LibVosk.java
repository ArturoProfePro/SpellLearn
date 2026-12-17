package com.spelllearn.mod.voice;

import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import java.nio.charset.StandardCharsets;

public final class LibVosk {
  private static boolean registered;

  private LibVosk() {}

  static synchronized void register(NativeLibrary library) {
    if (!registered) {
      Native.register(LibVosk.class, library);
      registered = true;
    }
  }

  public static native void vosk_set_log_level(int var0);

  public static native Pointer vosk_model_new(byte[] var0);

  public static native void vosk_model_free(Pointer var0);

  public static native Pointer vosk_recognizer_new(Pointer var0, float var1);

  public static native Pointer vosk_recognizer_new_grm(Pointer var0, float var1, byte[] var2);

  public static native void vosk_recognizer_set_words(Pointer var0, int var1);

  public static native void vosk_recognizer_set_partial_words(Pointer var0, int var1);

  public static native int vosk_recognizer_accept_waveform(Pointer var0, byte[] var1, int var2);

  public static native Pointer vosk_recognizer_result(Pointer var0);

  public static native Pointer vosk_recognizer_partial_result(Pointer var0);

  public static native Pointer vosk_recognizer_final_result(Pointer var0);

  public static native void vosk_recognizer_free(Pointer var0);

  static String utf8(Pointer p) {
    return p == null ? "" : p.getString(0L, StandardCharsets.UTF_8.name());
  }

  static byte[] cstr(String s) {
    byte[] raw = s.getBytes(StandardCharsets.UTF_8);
    byte[] out = new byte[raw.length + 1];
    System.arraycopy(raw, 0, out, 0, raw.length);
    return out;
  }
}
