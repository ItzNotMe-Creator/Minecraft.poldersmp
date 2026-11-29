package nl.poldersmp.cinematics;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;

/** Validates upgrades without rewriting an operator's route or configuration. */
final class IntroConfiguration {
  private IntroConfiguration() {}

  static YamlConfiguration editableCopy(YamlConfiguration source)
      throws org.bukkit.configuration.InvalidConfigurationException {
    YamlConfiguration copy = new YamlConfiguration();
    copy.loadFromString(source.saveToString());
    // Saving a partial operator file excludes defaults. Keep them available to
    // the newly generated route immediately, without rewriting them to disk.
    copy.setDefaults(source.getDefaults());
    return copy;
  }

  static YamlConfiguration load(File file, InputStream bundled) throws Exception {
    if (bundled == null) throw new IOException("Missing bundled config.yml");
    YamlConfiguration defaults = new YamlConfiguration();
    try (var reader = new InputStreamReader(bundled, StandardCharsets.UTF_8)) {
      defaults.load(reader);
    }
    YamlConfiguration y = new YamlConfiguration();
    y.load(file);
    y.setDefaults(defaults);
    choice(y, "mode", List.of("FIRST_JOIN", "EVERY_JOIN", "NETWORK_SESSION"));
    choice(y, "curve", List.of("CATMULL_ROM", "LINEAR"));
    choice(y, "easing", List.of("SMOOTHSTEP", "LINEAR"));
    y.set("duration-seconds", durationSeconds(y.get("duration-seconds")));
    integer(y, "maximum-chunks", 1, 64);
    integer(y, "delay-ticks", 0, 200);
    for (String key : List.of("enabled", "sounds", "particles", "skip-marks-seen"))
      if (!y.isBoolean(key)) throw invalid(key, "true or false");
    if (!y.isList("points") || y.getList("points").size() > 64)
      throw invalid("points", "a list with at most 64 waypoints");
    if (!y.isList("scenes") || y.getList("scenes").stream().anyMatch(v -> !(v instanceof String)))
      throw invalid("scenes", "a list of text strings");
    return y;
  }

  private static void choice(YamlConfiguration y, String key, List<String> allowed) {
    Object value = y.get(key);
    if (!(value instanceof String text) || !allowed.contains(text))
      throw invalid(key, String.join(" / ", allowed));
  }

  private static void integer(YamlConfiguration y, String key, int min, int max) {
    String expected = "a whole number from " + min + " to " + max;
    double value = number(y.get(key), key, min, max, expected);
    if (value != Math.rint(value)) throw invalid(key, expected);
    y.set(key, (int) value);
  }

  static double durationSeconds(Object raw) {
    return number(
        raw, "duration-seconds", 1, 120, "a finite number from 1 to 120 (for example, 16 or 16.5)");
  }

  private static double number(Object raw, String key, int min, int max, String expected) {
    double value;
    if (raw instanceof Number n) {
      value = n.doubleValue();
    } else if (raw instanceof String text) {
      try {
        value = Double.parseDouble(text.trim());
      } catch (NumberFormatException e) {
        throw invalid(key, expected);
      }
    } else {
      throw invalid(key, expected);
    }
    if (!Double.isFinite(value) || value < min || value > max) throw invalid(key, expected);
    return value;
  }

  private static IllegalArgumentException invalid(String key, String expected) {
    return new IllegalArgumentException("config.yml: '" + key + "' must be " + expected);
  }
}
