package nl.poldersmp.core.visuals;

import java.net.URI;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import net.kyori.adventure.text.Component;
import nl.poldersmp.core.gameplay.Weapons;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

/** A namespaced, additive pack. Cosmetic updates retain identity, serial and item attributes. */
public final class CorePack implements Listener, AutoCloseable {
  public record Options(
      boolean enabled, boolean required, boolean models, String url, int timeout) {
    public static Options read(YamlConfiguration y) {
      int timeout = y.getInt("resource-pack.timeout-seconds");
      if (!y.isInt("resource-pack.timeout-seconds") || timeout < 15 || timeout > 180)
        throw new IllegalArgumentException("resource-pack.timeout-seconds must be 15..180");
      boolean enabled = y.getBoolean("resource-pack.enabled");
      String url = y.getString("resource-pack.url", "");
      if (enabled) {
        URI uri = URI.create(url);
        if (!"https".equals(uri.getScheme())
            || uri.getHost() == null
            || uri.getUserInfo() != null
            || uri.getFragment() != null)
          throw new IllegalArgumentException("resource-pack.url must be a direct HTTPS ZIP URL");
      }
      return new Options(
          enabled,
          y.getBoolean("resource-pack.required"),
          y.getBoolean("resource-pack.custom-weapon-models"),
          url,
          timeout);
    }
  }

  public static final class Request {
    public final UUID id = UUID.randomUUID();
    final long deadline;
    private int state;

    public Request(long now, int seconds) {
      deadline = now + seconds * 1_000_000_000L;
    }

    public boolean loaded() {
      return state == 1;
    }

    public boolean failed() {
      return state == 2;
    }

    public boolean status(UUID id, String status) {
      if (!this.id.equals(id) || state == 2) return false;
      if (status.equals("SUCCESSFULLY_LOADED")) {
        state = 1;
        return true;
      }
      if (Set.of("DECLINED", "FAILED_DOWNLOAD", "INVALID_URL", "FAILED_RELOAD", "DISCARDED")
          .contains(status)) {
        state = 2;
        return true;
      }
      return false;
    }

    public boolean expire(long now) {
      if (state == 0 && now >= deadline) {
        state = 2;
        return true;
      }
      return false;
    }
  }

  private final JavaPlugin plugin;
  private final Weapons weapons;
  private final Options options;
  private final byte[] hash;
  private final Map<UUID, Request> requests = new HashMap<>();
  private final Set<UUID> scanning = new HashSet<>();
  private final org.bukkit.scheduler.BukkitTask timer;
  private boolean closed;

  public CorePack(JavaPlugin plugin, Weapons weapons, YamlConfiguration config) throws Exception {
    this.plugin = plugin;
    this.weapons = weapons;
    options = Options.read(config);
    byte[] zip;
    try (var in = plugin.getResource("smp-pack.zip")) {
      if (in == null) throw new java.io.IOException("Missing bundled SMP pack");
      zip = in.readAllBytes();
    }
    hash = MessageDigest.getInstance("SHA-1").digest(zip);
    Path dir = plugin.getDataFolder().toPath().resolve("resource-packs");
    Files.createDirectories(dir);
    Path target = dir.resolve("PolderSMP-Relics-" + HexFormat.of().formatHex(hash) + ".zip");
    if (Files.exists(target)) {
      if (!Arrays.equals(Files.readAllBytes(target), zip))
        throw new java.io.IOException(
            "Exported SMP pack differs; preserve and move it aside: " + target);
    } else Files.write(target, zip, StandardOpenOption.CREATE_NEW);
    Bukkit.getPluginManager().registerEvents(this, plugin);
    Bukkit.getServicesManager().register(CorePack.class, this, plugin, ServicePriority.Normal);
    timer =
        Bukkit.getScheduler()
            .runTaskTimer(
                plugin,
                () -> {
                  for (Player p : Bukkit.getOnlinePlayers()) {
                    Request r = requests.get(p.getUniqueId());
                    if (r != null && r.expire(System.nanoTime())) failure(p);
                    refresh(p);
                  }
                },
                20,
                40);
    for (Player p : Bukkit.getOnlinePlayers()) offer(p);
  }

  public boolean loaded(Player p) {
    Request r = requests.get(p.getUniqueId());
    return options.enabled && r != null && r.loaded();
  }

  public void decorate(Player player, ItemStack item) {
    if (item == null || !item.hasItemMeta()) return;
    var kind = weapons.identify(item);
    var meta = item.getItemMeta();
    var old = meta.getItemModel();
    // Preserve other plugins' models and every PDC entry. Only edit this namespace.
    if (old != null && !old.getNamespace().equals("poldersmp_core")) return;
    var desired =
        kind != null && options.models && loaded(player)
            ? new NamespacedKey("poldersmp_core", kind.name().toLowerCase(Locale.ROOT))
            : null;
    if (!Objects.equals(old, desired)) {
      meta.setItemModel(desired);
      item.setItemMeta(meta);
    }
  }

  private void refresh(Player p) {
    for (ItemStack item : p.getInventory().getContents()) decorate(p, item);
  }

  private void later(Player p) {
    if (closed || !scanning.add(p.getUniqueId())) return;
    Bukkit.getScheduler()
        .runTask(
            plugin,
            () -> {
              scanning.remove(p.getUniqueId());
              if (!closed && p.isOnline()) refresh(p);
            });
  }

  private void offer(Player p) {
    refresh(p);
    if (!options.enabled) return;
    Request r = new Request(System.nanoTime(), options.timeout);
    requests.put(p.getUniqueId(), r);
    p.addResourcePack(
        r.id,
        options.url,
        hash.clone(),
        "Load PolderSMP's original legendary weapon models and animated artwork.",
        options.required);
  }

  private void failure(Player p) {
    refresh(p);
    if (options.required)
      p.kick(
          Component.text(
              "PolderSMP's resource pack could not load. Enable Server Resource Packs and"
                  + " reconnect."));
  }

  @EventHandler
  public void join(PlayerJoinEvent e) {
    Bukkit.getScheduler()
        .runTaskLater(
            plugin,
            () -> {
              if (!closed && e.getPlayer().isOnline()) offer(e.getPlayer());
            },
            1);
  }

  @EventHandler
  public void quit(PlayerQuitEvent e) {
    requests.remove(e.getPlayer().getUniqueId());
    scanning.remove(e.getPlayer().getUniqueId());
  }

  @EventHandler
  public void status(PlayerResourcePackStatusEvent e) {
    Request r = requests.get(e.getPlayer().getUniqueId());
    if (r == null || !r.status(e.getID(), e.getStatus().name())) return;
    if (r.failed()) failure(e.getPlayer());
    else refresh(e.getPlayer());
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void pickup(EntityPickupItemEvent e) {
    if (e.getEntity() instanceof Player p) later(p);
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void click(InventoryClickEvent e) {
    if (e.getWhoClicked() instanceof Player p) later(p);
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void drag(InventoryDragEvent e) {
    if (e.getWhoClicked() instanceof Player p) later(p);
  }

  @EventHandler
  public void inventoryClose(InventoryCloseEvent e) {
    if (e.getPlayer() instanceof Player p) later(p);
  }

  @EventHandler
  public void held(PlayerItemHeldEvent e) {
    later(e.getPlayer());
  }

  @Override
  public void close() {
    closed = true;
    timer.cancel();
    HandlerList.unregisterAll(this);
    Bukkit.getServicesManager().unregister(CorePack.class, this);
    var old = Map.copyOf(requests);
    requests.clear();
    scanning.clear();
    for (Player p : Bukkit.getOnlinePlayers()) {
      refresh(p);
      Request r = old.get(p.getUniqueId());
      if (r != null) p.removeResourcePack(r.id);
    }
  }
}
