package nl.poldersmp.cinematics;

import java.nio.file.Files;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

/** Test-only observer for a real client preview. Never included in the production JAR. */
public final class PackVisualProbe extends JavaPlugin {
  private JavaPlugin intro;

  @Override public void onEnable() {
    if (!Files.isRegularFile(Bukkit.getWorldContainer().toPath().resolve(".polder-disposable-test"))
        || !Bukkit.getIp().equals("127.0.0.1") || Bukkit.getPort() != 25582)
      throw new IllegalStateException("Marked disposable loopback server required");
    intro = (JavaPlugin) Bukkit.getPluginManager().getPlugin("PolderCinematics");
  }

  @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!(sender instanceof Player p) || !p.isOp()) return true;
    ItemStack[] inventory = Arrays.stream(p.getInventory().getContents()).map(i -> i == null ? null : i.clone()).toArray(ItemStack[]::new);
    GameMode mode = p.getGameMode(); double health = p.getHealth();
    NamespacedKey marker = new NamespacedKey(intro, "cinematic_visual");
    p.performCommand("joinintro preview");
    new BukkitRunnable() {
      boolean seen; int ticks, maximum; Set<String> models = new HashSet<>();
      public void run() {
        try {
          if (++ticks > 1000 || !p.isOnline()) throw new AssertionError("Preview timeout/disconnect");
          boolean active = (boolean) intro.getClass().getMethod("isPlaying", UUID.class).invoke(intro, p.getUniqueId());
          List<Entity> owned = p.getWorld().getEntities().stream().filter(e -> p.getUniqueId().toString().equals(e.getPersistentDataContainer().get(marker, PersistentDataType.STRING))).toList();
          maximum = Math.max(maximum, owned.size());
          for (Entity entity : owned) if (entity instanceof ItemDisplay display) {
            var meta = display.getItemStack().getItemMeta();
            if (meta != null && meta.hasItemModel()) models.add(meta.getItemModel().toString());
          }
          seen |= active;
          if (seen && !active) {
            if (!owned.isEmpty() || p.getGameMode() != mode || (p.getGameMode() == GameMode.SPECTATOR && p.getSpectatorTarget() != null)
                || p.getHealth() != health || !Arrays.equals(inventory, p.getInventory().getContents()))
              throw new AssertionError("State/inventory/visual cleanup mismatch");
            for (String name : List.of("wing","gate","crown","fan","ring","torso","upper_arm","forearm","thigh","shin","relic","fragment","sigil"))
              if (!models.contains("poldersmp:" + name)) throw new AssertionError("Missing runtime model " + name);
            if (maximum > 74) throw new AssertionError("Display cap exceeded: " + maximum);
            getLogger().info("PACK VISUAL LIFECYCLE PASS: 13 models, max=" + maximum + ", zero leftovers, inventory/health/gamemode restored");
            cancel();
          }
        } catch (Throwable error) {
          getLogger().log(java.util.logging.Level.SEVERE, "PACK VISUAL LIFECYCLE FAIL", error); cancel();
        }
      }
    }.runTaskTimer(this, 1, 1);
    return true;
  }
}
