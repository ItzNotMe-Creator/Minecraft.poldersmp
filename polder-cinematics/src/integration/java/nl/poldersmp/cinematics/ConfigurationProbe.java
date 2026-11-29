package nl.poldersmp.cinematics;

import java.nio.file.*;
import java.util.Arrays;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Native legacy-number regression probe. Source only; never shipped in the plugin JAR. */
public final class ConfigurationProbe extends JavaPlugin {
  private Path configuration;
  private byte[] original;

  @Override
  public void onLoad() {
    Path root = Bukkit.getWorldContainer().toPath();
    if (!Files.isRegularFile(root.resolve(".polder-disposable-test"))
        || !Bukkit.getIp().equals("127.0.0.1")
        || Bukkit.getPort() != 25582)
      throw new IllegalStateException("Marked disposable loopback server on port 25582 required");
    configuration = root.resolve("plugins/PolderCinematics/config.yml");
    try {
      original = Files.readAllBytes(configuration);
    } catch (Exception error) {
      throw new IllegalStateException(error);
    }
  }

  @Override
  public void onEnable() {
    Bukkit.getScheduler()
        .runTaskLater(
            this,
            () -> {
              try {
                var intro = (JavaPlugin) Bukkit.getPluginManager().getPlugin("PolderCinematics");
                check(intro != null && intro.isEnabled(), "Cinematics disabled");
                var ready = intro.getClass().getDeclaredField("ready");
                ready.setAccessible(true);
                check((boolean) ready.get(intro), "Persistence not ready");
                var field = intro.getClass().getDeclaredField("config");
                field.setAccessible(true);
                assertSettings((YamlConfiguration) field.get(intro));
                var reload = intro.getClass().getDeclaredMethod("read");
                reload.setAccessible(true);
                assertSettings((YamlConfiguration) reload.invoke(intro));
                check(
                    Arrays.equals(original, Files.readAllBytes(configuration)),
                    "Existing route file rewritten");
                getLogger()
                    .info(
                        "CINEMATIC DECIMAL CONFIG PASS: startup, reload, 16.5 seconds, whole-valued"
                            + " tick/chunk limits, unchanged route file");
              } catch (Throwable error) {
                getLogger()
                    .log(java.util.logging.Level.SEVERE, "CINEMATIC DECIMAL CONFIG FAIL", error);
              }
            },
            100);
  }

  private static void assertSettings(YamlConfiguration y) {
    check(y.getDouble("duration-seconds") == 16.5, "Duration truncated");
    check(y.getInt("delay-ticks") == 30, "Quoted whole-valued ticks");
    check(y.getInt("maximum-chunks") == 32, "Whole-valued chunks");
    check(y.getMapList("points").size() == 2, "Waypoints lost");
    check(y.getDouble("spawn.y") == 65 && y.getDouble("spawn.yaw") == 90, "Spawn changed");
  }

  private static void check(boolean result, String reason) {
    if (!result) throw new AssertionError(reason);
  }
}
