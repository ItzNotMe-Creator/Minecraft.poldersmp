package nl.poldersmp.core.config;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class CoreConfiguration {
  private CoreConfiguration() {}

  public static YamlConfiguration load(JavaPlugin plugin) throws Exception {
    File file = new File(plugin.getDataFolder(), "config.yml");
    if (!file.exists()) plugin.saveResource("config.yml", false);
    try (var in = plugin.getResource("config.yml")) {
      return load(file, in);
    }
  }

  public static YamlConfiguration load(File file, InputStream defaults) throws Exception {
    if (defaults == null) throw new IOException("Missing bundled Core config.yml");
    var y = new YamlConfiguration();
    y.load(file);
    var d = new YamlConfiguration();
    d.load(new InputStreamReader(defaults, StandardCharsets.UTF_8));
    y.setDefaults(d);
    for (String key :
        List.of(
            "statistics.enabled",
            "statistics.gui",
            "statistics.sounds",
            "resource-pack.enabled",
            "resource-pack.required",
            "resource-pack.custom-weapon-models"))
      if (!y.isBoolean(key))
        throw new IllegalArgumentException("config.yml: boolean required for " + key);
    if (!y.isInt("statistics.kill-farming-seconds")
        || y.getInt("statistics.kill-farming-seconds") < 0
        || y.getInt("statistics.kill-farming-seconds") > 86400)
      throw new IllegalArgumentException(
          "config.yml: statistics.kill-farming-seconds must be 0..86400");
    if (!y.isString("statistics.title")
        || y.getString("statistics.title").isBlank()
        || y.getString("statistics.title").length() > 80)
      throw new IllegalArgumentException("config.yml: statistics.title must be 1..80 characters");
    return y;
  }
}
