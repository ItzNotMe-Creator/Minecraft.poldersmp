package nl.poldersmp.core;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import java.nio.file.*;
import java.util.*;
import nl.poldersmp.core.gameplay.*;
import nl.poldersmp.core.protection.WorldGuardProtection;
import org.bukkit.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;

/**
 * Test-only native API probe; never bundled in a production plugin. No player/world-block changes.
 */
public final class Paper26Probe extends JavaPlugin {
  private static void check(boolean result, String reason) {
    if (!result) throw new AssertionError(reason);
  }

  private static Object field(Object target, String name) throws Exception {
    var f = target.getClass().getDeclaredField(name);
    f.setAccessible(true);
    return f.get(target);
  }

  @Override
  public void onEnable() {
    if (!Files.isRegularFile(Bukkit.getWorldContainer().toPath().resolve(".polder-disposable-test"))
        || !Bukkit.getIp().equals("127.0.0.1")
        || Bukkit.getPort() != 25582)
      throw new IllegalStateException("Requires marked disposable loopback server on port 25582");
    Bukkit.getScheduler()
        .runTaskLater(
            this,
            () -> {
              try {
                verify();
                getLogger().info("PAPER26 NATIVE PROBE PASS");
              } catch (Throwable e) {
                getLogger().log(java.util.logging.Level.SEVERE, "PAPER26 NATIVE PROBE FAIL", e);
              }
            },
            100);
  }

  private void verify() throws Exception {
    for (String name :
        List.of("PolderCinematics", "PolderCore", "PolderLobby", "WorldEdit", "WorldGuard"))
      check(Bukkit.getPluginManager().isPluginEnabled(name), name + " disabled");
    var intro = (JavaPlugin) Bukkit.getPluginManager().getPlugin("PolderCinematics");
    check((boolean) field(intro, "ready"), "Intro persistence not ready");
    var y = (org.bukkit.configuration.file.YamlConfiguration) field(intro, "config");
    check(y.getString("mode").equals("FIRST_JOIN"), "Legacy mode default");
    check(
        !Files.readString(intro.getDataFolder().toPath().resolve("config.yml")).contains("mode:"),
        "Legacy file overwritten");
    var core = (PolderCore) Bukkit.getPluginManager().getPlugin("PolderCore");
    check(field(core, "databaseState").equals("ready"), "Core DB not ready");
    check(
        field(core, "statistics") != null && (boolean) field(field(core, "statistics"), "ready"),
        "Statistics not ready");
    check(field(core, "visuals") != null, "SMP pack manager failed");
    var weapons = (Weapons) field(core, "weapons");
    Set<String> serials = new HashSet<>();
    for (var kind : Weapons.Kind.values()) {
      ItemStack item = weapons.create(kind);
      check(weapons.identify(item) == kind, "Canonical identity");
      var meta = item.getItemMeta();
      String serial =
          meta.getPersistentDataContainer()
              .get(new NamespacedKey(core, "weapon_serial"), PersistentDataType.STRING);
      check(serials.add(serial), "Duplicate serial");
      meta.setItemModel(new NamespacedKey("poldersmp_core", kind.name().toLowerCase(Locale.ROOT)));
      item.setItemMeta(meta);
      ItemStack restored = ItemStack.deserializeBytes(item.serializeAsBytes());
      check(weapons.identify(restored) == kind, "Model changed identity");
      check(
          restored.getItemMeta().getItemModel().equals(meta.getItemModel()), "Model serialization");
      check(
          serial.equals(
              restored
                  .getItemMeta()
                  .getPersistentDataContainer()
                  .get(new NamespacedKey(core, "weapon_serial"), PersistentDataType.STRING)),
          "Model changed serial");
    }
    getLogger()
        .info("Five canonical weapons retain identity/serial through custom-model serialization");
    getLogger()
        .info(
            "Actual Paper26 trims: "
                + Registry.TRIM_PATTERN.stream().map(t -> t.getKey().toString()).sorted().toList());
    World w = Bukkit.getWorlds().getFirst();
    var manager =
        WorldGuard.getInstance().getPlatform().getRegionContainer().get(BukkitAdapter.adapt(w));
    check(manager != null, "WG manager");
    var guard = new WorldGuardProtection();
    String id = "polder_disposable_probe";
    check(manager.getRegion(id) == null, "Preexisting fixture region");
    BoundingBox overlap = new BoundingBox(1000, 60, 1000, 1010, 80, 1010),
        outside = new BoundingBox(1050, 60, 1050, 1060, 80, 1060);
    check(guard.wilderness(w, overlap), "Initial wilderness");
    try {
      manager.addRegion(
          new ProtectedCuboidRegion(
              id, BlockVector3.at(1005, 65, 1005), BlockVector3.at(1015, 75, 1015)));
      check(!guard.wilderness(w, overlap), "Protected footprint overlap accepted");
      check(guard.wilderness(w, outside), "Distant wilderness rejected");
    } finally {
      manager.removeRegion(id);
    }
    check(guard.wilderness(w, overlap), "Region removal not reflected");
    getLogger().info("WorldGuard whole-footprint overlap and live region removal PASS");
  }
}
