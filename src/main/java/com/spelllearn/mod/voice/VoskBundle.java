package com.spelllearn.mod.voice;

import com.sun.jna.NativeLibrary;
import com.sun.jna.Platform;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class VoskBundle {
  private static final Logger LOGGER = LoggerFactory.getLogger("SpellLearn-Voice");
  private static final String RESOURCE_ROOT = "/spelllearn-vosk/";
  private static final String NATIVES_VERSION = "vosk-0.3.45";
  private static final String DONE_MARKER = ".extracted";
  private static boolean nativesLoaded = false;

  private VoskBundle() {}

  public static synchronized void loadNatives(Path baseDir) throws IOException {
    if (!nativesLoaded) {
      String platform;
      String[] files;
      if (Platform.isWindows() && Platform.is64Bit() && !Platform.isARM()) {
        platform = "win32-x86-64";
        files =
            new String[] {
              "libwinpthread-1.dll", "libgcc_s_seh-1.dll", "libstdc++-6.dll", "libvosk.dll"
            };
      } else if (Platform.isLinux() && Platform.is64Bit() && !Platform.isARM()) {
        platform = "linux-x86-64";
        files = new String[] {"libvosk.so"};
      } else {
        if (!Platform.isMac()) {
          throw new IOException(
              "Unsupported platform: "
                  + System.getProperty("os.name")
                  + " "
                  + System.getProperty("os.arch"));
        }

        platform = "darwin";
        files = new String[] {"libvosk.dylib"};
      }

      Path dir = baseDir.resolve("natives").resolve("vosk-0.3.45").resolve(platform);
      Files.createDirectories(dir);

      for (String name : files) {
        Path target = dir.resolve(name);
        if (!Files.exists(target)) {
          String resource = "/spelllearn-vosk/natives/" + platform + "/" + name;

          try (InputStream in = VoskBundle.class.getResourceAsStream(resource)) {
            if (in == null) {
              throw new IOException("Missing resource in jar: " + resource);
            }

            copyAtomically(in, target);
          }
        }
      }

      for (int i = 0; i < files.length - 1; i++) {
        System.load(dir.resolve(files[i]).toAbsolutePath().toString());
      }

      NativeLibrary library =
          NativeLibrary.getInstance(
              dir.resolve(files[files.length - 1]).toAbsolutePath().toString());
      LibVosk.register(library);
      LibVosk.vosk_set_log_level(-1);
      nativesLoaded = true;
    }
  }

  public static synchronized Path extractModel(Path baseDir, String modelName) throws IOException {
    Path modelsDir = baseDir.toAbsolutePath().normalize().resolve("model");
    Path modelDir = modelsDir.resolve(modelName);
    if (Files.exists(modelDir.resolve(".extracted"))) {
      return modelDir;
    }

    LOGGER.info("First launch - extracting speech model {}...", modelName);
    Files.createDirectories(modelsDir);
    Path tmpDir = modelsDir.resolve(modelName + ".tmp");
    deleteRecursively(tmpDir);
    Files.createDirectories(tmpDir);
    String resource = "/spelllearn-vosk/" + modelName + ".zip";

    try (InputStream raw = VoskBundle.class.getResourceAsStream(resource)) {
      if (raw == null) {
        throw new IOException("Missing resource in jar: " + resource);
      }

      try (ZipInputStream zip = new ZipInputStream(raw)) {
        String prefix = modelName + "/";

        ZipEntry entry;
        while ((entry = zip.getNextEntry()) != null) {
          String name = entry.getName();
          if (name.startsWith(prefix)) {
            name = name.substring(prefix.length());
          }

          if (!name.isEmpty()) {
            Path out = tmpDir.resolve(name).normalize();
            if (out.startsWith(tmpDir)) {
              if (entry.isDirectory()) {
                Files.createDirectories(out);
              } else {
                Files.createDirectories(out.getParent());
                Files.copy(zip, out, StandardCopyOption.REPLACE_EXISTING);
              }
            }
          }
        }
      }
    }

    Files.writeString(tmpDir.resolve(".extracted"), modelName);
    deleteRecursively(modelDir);
    Files.move(tmpDir, modelDir, StandardCopyOption.ATOMIC_MOVE);
    LOGGER.info("Model extracted: {}", modelDir.toAbsolutePath());
    return modelDir;
  }

  private static void copyAtomically(InputStream in, Path target) throws IOException {
    Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
    Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);

    try {
      Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    } catch (IOException e) {
      Files.deleteIfExists(tmp);
      if (!Files.exists(target)) {
        throw e;
      }
    }
  }

  private static void deleteRecursively(Path path) throws IOException {
    if (Files.exists(path)) {
      File[] children = path.toFile().listFiles();
      if (children != null) {
        for (File child : children) {
          deleteRecursively(child.toPath());
        }
      }

      Files.delete(path);
    }
  }
}
