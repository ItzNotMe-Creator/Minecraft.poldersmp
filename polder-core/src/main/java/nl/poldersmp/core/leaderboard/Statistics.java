package nl.poldersmp.core.leaderboard;

import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import nl.poldersmp.common.Database;
import nl.poldersmp.core.gameplay.Weapons;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;

public final class Statistics implements Listener, TabExecutor, AutoCloseable {
  private final JavaPlugin plugin;
  private final Weapons weapons;
  private final StatisticsStore store;
  private final YamlConfiguration config;
  private final YamlConfiguration messages;
  private final Set<UUID> queued = new HashSet<>();
  private final Map<UUID, Set<String>> seen = new HashMap<>();
  private final Map<UUID, Long> requested = new HashMap<>();
  private boolean ready, closed;

  public Statistics(JavaPlugin plugin, Database db, Weapons weapons, YamlConfiguration config) {
    this.plugin = plugin;
    this.weapons = weapons;
    this.config = config;
    try {
      var file = new java.io.File(plugin.getDataFolder(), "messages.yml");
      if (!file.exists()) plugin.saveResource("messages.yml", false);
      messages = new YamlConfiguration();
      messages.load(file);
      try (var in = plugin.getResource("messages.yml")) {
        var defaults = new YamlConfiguration();
        defaults.load(
            new java.io.InputStreamReader(
                java.util.Objects.requireNonNull(in), java.nio.charset.StandardCharsets.UTF_8));
        messages.setDefaults(defaults);
      }
    } catch (Exception e) {
      throw new IllegalArgumentException("Invalid messages.yml", e);
    }
    this.store = new StatisticsStore(db, plugin.getDataFolder().toPath().resolve("armor.db"));
    for (String cmd : List.of("leaderboard", "stats")) {
      plugin.getCommand(cmd).setExecutor(this);
      plugin.getCommand(cmd).setTabCompleter(this);
    }
    if (!config.getBoolean("statistics.enabled")) return;
    store
        .migrate()
        .whenComplete((v, e) ->
            main(() -> {
              if (e != null) {
                error(e);
                return;
              }
              ready = true;
              Bukkit.getPluginManager().registerEvents(this, plugin);
              for (Player p : Bukkit.getOnlinePlayers()) join(p);
              plugin.getLogger().info("Global statistics ready");
            }));
  }

  private void main(Runnable r) {
    if (!closed && plugin.isEnabled())
      Bukkit.getScheduler()
          .runTask(
              plugin,
              () -> {
                if (!closed) r.run();
              });
  }

  private void error(Throwable e) {
    plugin.getLogger().log(java.util.logging.Level.SEVERE, "Statistics operation failed", e);
  }

  private void join(Player p) {
    store
        .register(p.getUniqueId(), p.getName())
        .exceptionally(e -> {
          error(e);
          return null;
        });
    scan(p);
  }

  @EventHandler
  public void join(PlayerJoinEvent e) {
    join(e.getPlayer());
  }

  @EventHandler
  public void quit(PlayerQuitEvent e) {
    UUID id = e.getPlayer().getUniqueId();
    seen.remove(id);
    queued.remove(id);
    requested.remove(id);
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void death(PlayerDeathEvent e) {
    Player victim = e.getPlayer(), killer = victim.getKiller();
    UUID credited = killer == null ? null : killer.getUniqueId();
    var teams = Bukkit.getServicesManager().load(nl.poldersmp.core.teams.Teams.class);
    if (killer != null
        && (killer.equals(victim)
            || !victim.getWorld().getPVP()
            || killer.getGameMode() == GameMode.CREATIVE
            || killer.getGameMode() == GameMode.SPECTATOR
            || victim.getGameMode() == GameMode.CREATIVE
            || victim.getGameMode() == GameMode.SPECTATOR
            || (teams != null && teams.friendly(credited, victim.getUniqueId())))) credited = null;
    if (killer != null) {
      var team = killer.getScoreboard().getEntryTeam(killer.getName());
      if (team != null && team.hasEntry(victim.getName())) credited = null;
    }
    store
        .death(
            UUID.randomUUID(),
            victim.getUniqueId(),
            credited,
            System.currentTimeMillis(),
            config.getLong("statistics.kill-farming-seconds") * 1000)
        .exceptionally(ex -> {
          error(ex);
          return false;
        });
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void pickup(EntityPickupItemEvent e) {
    if (e.getEntity() instanceof Player p) scan(p);
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void clickScan(InventoryClickEvent e) {
    if (e.getWhoClicked() instanceof Player p) scan(p);
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void dragScan(InventoryDragEvent e) {
    if (e.getWhoClicked() instanceof Player p) scan(p);
  }

  @EventHandler
  public void closeScan(InventoryCloseEvent e) {
    if (e.getPlayer() instanceof Player p) scan(p);
  }

  @EventHandler
  public void held(PlayerItemHeldEvent e) {
    scan(e.getPlayer());
  }

  @EventHandler
  public void swap(PlayerSwapHandItemsEvent e) {
    scan(e.getPlayer());
  }

  @EventHandler
  public void respawn(PlayerRespawnEvent e) {
    scan(e.getPlayer());
  }

  public void scan(Player p) {
    UUID id = p.getUniqueId();
    if (!ready || !queued.add(id)) return;
    main(() -> {
      queued.remove(id);
      if (!p.isOnline()) return;
      Set<String> observed = seen.computeIfAbsent(id, k -> new HashSet<>()),
          fresh = new HashSet<>();
      for (ItemStack item : p.getInventory().getContents()) {
        var k = weapons.identify(item);
        if (k != null && !observed.contains(k.name())) fresh.add(k.name());
      }
      if (fresh.isEmpty()) return;
      observed.addAll(fresh);
      store
          .discover(id, fresh, System.currentTimeMillis())
          .whenComplete((v, e) -> {
            if (e != null) {
              error(e);
              main(() -> observed.removeAll(fresh));
            }
          });
    });
  }

  private static final class Menu implements InventoryHolder {
    Inventory inventory;
    final Map<Integer, Runnable> actions = new HashMap<>();

    public Inventory getInventory() {
      return inventory;
    }
  }

  private ItemStack icon(Material material, String title, String... lore) {
    var item = new ItemStack(material);
    var meta = item.getItemMeta();
    meta.displayName(Component.text(title, NamedTextColor.GOLD));
    meta.lore(Arrays.stream(lore).map(s -> Component.text(s, NamedTextColor.GRAY)).toList());
    item.setItemMeta(meta);
    return item;
  }

  private Menu menu(Player p, String title) {
    Menu m = new Menu();
    var pack = Bukkit.getServicesManager().load(nl.poldersmp.core.visuals.CorePack.class);
    Component heading = Component.text(title);
    if (pack != null && pack.loaded(p))
      heading =
          Component.text("\uf100 ")
              .font(net.kyori.adventure.key.Key.key("poldersmp_core:branding"))
              .append(heading.font(net.kyori.adventure.key.Key.key("minecraft:default")));
    m.inventory = Bukkit.createInventory(m, 54, heading);
    for (int i = 0; i < 54; i++)
      m.inventory.setItem(i, icon(Material.BLACK_STAINED_GLASS_PANE, " "));
    m.inventory.setItem(49, icon(Material.BARRIER, "Close"));
    m.actions.put(49, p::closeInventory);
    p.openInventory(m.inventory);
    return m;
  }

  private boolean current(Player p, Menu m) {
    return p.isOnline() && p.getOpenInventory().getTopInventory().getHolder() == m;
  }

  private void board(Player p, StatisticsStore.Metric metric, int page) {
    Menu m = menu(p, config.getString("statistics.title"));
    int i = 0;
    for (var kind : StatisticsStore.Metric.values()) {
      int slot = i++;
      m.inventory.setItem(
          slot,
          icon(
              kind == metric ? Material.EMERALD : Material.PAPER,
              kind.label,
              "Click to view rankings"));
      m.actions.put(slot, () -> board(p, kind, 0));
    }
    m.inventory.setItem(13, icon(Material.CLOCK, metric.label, "Loading page " + (page + 1) + "…"));
    store
        .top(metric, page, 27)
        .whenComplete((rows, e) ->
            main(() -> {
              if (!current(p, m)) return;
              if (e != null) {
                error(e);
                m.inventory.setItem(
                    13,
                    icon(Material.BARRIER, "Statistics unavailable", "Please try again shortly."));
                return;
              }
              m.inventory.setItem(
                  13,
                  icon(
                      Material.NETHER_STAR,
                      metric.label,
                      "Page " + (page + 1),
                      rows.isEmpty() ? "No records yet" : "Select a player for their profile"));
              for (int n = 0; n < rows.size(); n++) {
                var row = rows.get(n);
                int slot = 18 + n;
                var head =
                    icon(
                        Material.PLAYER_HEAD,
                        "#" + (page * 27 + n + 1) + " • " + row.name(),
                        metric.label + ": " + row.value());
                var meta = (SkullMeta) head.getItemMeta();
                meta.setOwningPlayer(Bukkit.getOfflinePlayer(row.player()));
                head.setItemMeta(meta);
                m.inventory.setItem(slot, head);
                m.actions.put(slot, () -> profile(p, row.player()));
              }
              if (page > 0) {
                m.inventory.setItem(45, icon(Material.ARROW, "Previous page"));
                m.actions.put(45, () -> board(p, metric, page - 1));
              }
              if (rows.size() == 27) {
                m.inventory.setItem(53, icon(Material.ARROW, "Next page"));
                m.actions.put(53, () -> board(p, metric, page + 1));
              }
            }));
  }

  private void profile(CommandSender sender, UUID id) {
    if (sender instanceof Player player) {
      if (!player.isOnline()) return;
      if (!player.getUniqueId().equals(id) && !player.hasPermission("polder.statistics.inspect")) {
        player.sendMessage(messages.getString("statistics-inspect-denied"));
        return;
      }
    }
    Menu m =
        sender instanceof Player p && config.getBoolean("statistics.gui")
            ? menu(p, "PolderSMP • Player statistics")
            : null;
    store
        .profile(id)
        .whenComplete((profile, e) ->
            main(() -> {
              if (sender instanceof Player p && (!p.isOnline() || (m != null && !current(p, m))))
                return;
              if (e != null) {
                error(e);
                sender.sendMessage(messages.getString("statistics-unavailable"));
                return;
              }
              if (m == null) {
                sender.sendMessage("PolderSMP • " + profile.name());
                profile.values().forEach((k, v) -> sender.sendMessage(k.label + ": " + v));
                sender.sendMessage(
                    "Deaths: " + profile.deaths() + " | Current streak: " + profile.streak());
                return;
              }
              Player p = (Player) sender;
              m.inventory.setItem(
                  4,
                  icon(
                      Material.PLAYER_HEAD,
                      profile.name(),
                      "Deaths: " + profile.deaths(),
                      "Current streak: " + profile.streak()));
              int n = 0;
              for (var metric : StatisticsStore.Metric.values()) {
                int slot = 19 + n++;
                m.inventory.setItem(
                    slot,
                    icon(
                        Material.NETHER_STAR,
                        metric.label,
                        Long.toString(profile.values().get(metric)),
                        "Click for the leaderboard"));
                m.actions.put(slot, () -> board(p, metric, 0));
              }
              m.inventory.setItem(45, icon(Material.ARROW, "Back to Hall of Legends"));
              m.actions.put(45, () -> board(p, StatisticsStore.Metric.KILLS, 0));
            }));
  }

  @EventHandler
  public void click(InventoryClickEvent e) {
    if (!(e.getView().getTopInventory().getHolder() instanceof Menu m)) return;
    e.setCancelled(true);
    if (!(e.getWhoClicked() instanceof Player p) || e.getRawSlot() < 0 || e.getRawSlot() >= 54)
      return;
    Runnable action = m.actions.get(e.getRawSlot());
    if (action != null && gate(p)) {
      if (config.getBoolean("statistics.sounds"))
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, .4f, 1.2f);
      action.run();
    }
  }

  @EventHandler
  public void drag(InventoryDragEvent e) {
    if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
  }

  private boolean gate(Player p) {
    long now = System.nanoTime();
    Long last = requested.get(p.getUniqueId());
    if (last != null && now - last < 300_000_000L) return false;
    requested.put(p.getUniqueId(), now);
    return true;
  }

  @Override
  public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
    if (!s.hasPermission("polder.statistics.view")) {
      s.sendMessage(messages.getString("no-permission"));
      return true;
    }
    if (!ready) {
      s.sendMessage(messages.getString("statistics-disabled"));
      return true;
    }
    if (s instanceof Player p && !gate(p)) return true;
    if (cmd.getName().equals("leaderboard")) {
      StatisticsStore.Metric metric = StatisticsStore.Metric.KILLS;
      try {
        if (args.length > 0)
          metric = StatisticsStore.Metric.valueOf(args[0].toUpperCase(Locale.ROOT));
      } catch (IllegalArgumentException e) {
        s.sendMessage("Choose: kills, streak, bounty, events, vaults, king, weapons, armor");
        return true;
      }
      if (s instanceof Player p && config.getBoolean("statistics.gui")) board(p, metric, 0);
      else
        store
            .top(metric, 0, 10)
            .whenComplete((rows, e) ->
                main(() -> {
                  if (e != null) {
                    error(e);
                    s.sendMessage(messages.getString("statistics-unavailable"));
                  } else rows.forEach(row -> s.sendMessage(row.name() + ": " + row.value()));
                }));
      return true;
    }
    if (args.length == 0) {
      if (s instanceof Player p) profile(p, p.getUniqueId());
      else s.sendMessage("Usage: /stats <known player|UUID>");
      return true;
    }
    if (!s.hasPermission("polder.statistics.inspect")) {
      s.sendMessage(messages.getString("statistics-inspect-denied"));
      return true;
    }
    try {
      profile(s, UUID.fromString(args[0]));
      return true;
    } catch (IllegalArgumentException ignored) {
    }
    var online = Bukkit.getPlayerExact(args[0]);
    if (online != null) {
      profile(s, online.getUniqueId());
      return true;
    }
    store
        .resolve(args[0])
        .whenComplete((id, e) ->
            main(() -> {
              if (e != null) {
                error(e);
                s.sendMessage(messages.getString("statistics-unavailable"));
              } else if (id.isPresent()) profile(s, id.get());
              else s.sendMessage(messages.getString("statistics-unknown-player"));
            }));
    return true;
  }

  @Override
  public List<String> onTabComplete(CommandSender s, Command c, String a, String[] args) {
    if (!s.hasPermission("polder.statistics.view") || args.length != 1) return List.of();
    return (c.getName().equals("leaderboard")
            ? Arrays.stream(StatisticsStore.Metric.values())
                .map(v -> v.name().toLowerCase(Locale.ROOT))
            : Bukkit.getOnlinePlayers().stream().map(Player::getName))
        .filter(v -> v.toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT)))
        .toList();
  }

  @Override
  public void close() {
    closed = true;
    HandlerList.unregisterAll(this);
    queued.clear();
    seen.clear();
    requested.clear();
    for (Player p : Bukkit.getOnlinePlayers())
      if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menu) p.closeInventory();
  }
}
