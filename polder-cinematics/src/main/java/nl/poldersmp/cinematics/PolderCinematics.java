package nl.poldersmp.cinematics;

import com.destroystokyo.paper.event.player.PlayerStopSpectatingEntityEvent;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import nl.poldersmp.common.Settings;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class PolderCinematics extends JavaPlugin implements Listener, TabExecutor {
   private IntroStore store;
   private YamlConfiguration config;
   private YamlConfiguration effects;
   private ShowSettings showSettings;
   private VisualAssets assets;
   private ArrivalRenderer renderer;
   private PackManager packs;
   private final Set<UUID> packWaiting = new HashSet<>();
   private int frame;
   private boolean ready;
   private boolean internal;
   private boolean closed;
   private final Map<UUID, PolderCinematics.Plan> active = new HashMap<>();
   private final Set<UUID> waiting = new HashSet<>();
   private final Set<UUID> skipped = new HashSet<>();
   private final Set<UUID> recoveryErrors = new HashSet<>();
   private BukkitTask ticker;

   public void onEnable() {
      try {
         Settings foundation = Settings.load(this.getDataFolder().toPath());
         if (!foundation.enabled()) {
            return;
         }

         if (!foundation.databaseEnabled()) {
            this.getLogger().warning("Cinematic recovery requires database.enabled=true; introductions remain disabled.");
            return;
         }

         if (!new File(this.getDataFolder(), "config.yml").exists()) {
            this.saveResource("config.yml", false);
         }

         this.config = this.read();
         this.effects = this.readEffects();
         this.showSettings = ShowSettings.load(this.effects);
         this.assets = new VisualAssets(this);
         this.packs = new PackManager(this, this::skip);
         this.renderer = new ArrivalRenderer(this.assets, this.showSettings);
         this.store = new IntroStore(this.getDataFolder().toPath().resolve("cinematics.db"));
         this.getCommand("joinintro").setExecutor(this);
         this.getCommand("joinintro").setTabCompleter(this);
         Bukkit.getPluginManager().registerEvents(this, this);
         this.store.migrate().whenComplete((v, ex) -> this.main(() -> {
            if (ex != null) {
               this.getLogger().severe("Intro persistence: " + ex);
               Bukkit.getPluginManager().disablePlugin(this);
            } else {
               this.ready = true;

               for (Player player : Bukkit.getOnlinePlayers()) {
                  if (this.waiting.add(player.getUniqueId())) {
                     this.recover(player);
                  }
               }
            }
         }));
         this.ticker = Bukkit.getScheduler().runTaskTimer(this, this::tick, 1L, 1L);
      } catch (Exception var2) {
         this.getLogger().severe("Intro startup: " + var2);
         Bukkit.getPluginManager().disablePlugin(this);
      }
   }

   private YamlConfiguration read() throws Exception {
      YamlConfiguration y = new YamlConfiguration();
      y.load(new File(this.getDataFolder(), "config.yml"));
      if (!List.of("FIRST_JOIN", "EVERY_JOIN", "NETWORK_SESSION").contains(y.getString("mode"))
         || !List.of("CATMULL_ROM", "LINEAR").contains(y.getString("curve"))
         || !List.of("SMOOTHSTEP", "LINEAR").contains(y.getString("easing"))
         || y.getInt("duration-seconds") < 1
         || y.getInt("duration-seconds") > 120
         || y.getInt("maximum-chunks") < 1
         || y.getInt("maximum-chunks") > 64
         || y.getInt("delay-ticks") < 0
         || y.getInt("delay-ticks") > 200) {
         throw new IllegalArgumentException("Invalid intro timing/curve/chunk limits");
      } else if (y.getMapList("points").size() > 64) {
         throw new IllegalArgumentException("Max 64 waypoints");
      } else {
         return y;
      }
   }

   private YamlConfiguration readEffects() throws Exception {
      File file = new File(this.getDataFolder(), "effects.yml");
      if (!file.exists()) {
         this.saveResource("effects.yml", false);
      }

      YamlConfiguration y = new YamlConfiguration();
      y.load(file);

      try (InputStream input = this.getResource("effects.yml")) {
         if (input == null) {
            throw new IOException("Missing effects defaults");
         }

         y.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(input, StandardCharsets.UTF_8)));
      }

      ShowSettings.load(y);
      return y;
   }

   private void main(Runnable r) {
      if (!this.closed && this.isEnabled()) {
         Bukkit.getScheduler().runTask(this, () -> {
            if (!this.closed) {
               r.run();
            }
         });
      }
   }

   public boolean isPlaying(UUID id) {
      return this.waiting.contains(id) || this.active.containsKey(id);
   }

   public void skip(UUID id) {
      if(packs != null) packs.cancel(id);
      if(packWaiting.remove(id)) { waiting.remove(id); skipped.remove(id); Player pending=Bukkit.getPlayer(id); if(pending!=null)handoff(pending); }
      Player p = Bukkit.getPlayer(id);
      PolderCinematics.Plan plan = this.active.get(id);
      if (plan != null) {
         this.finish(plan, !plan.preview && this.config.getBoolean("skip-marks-seen"));
      } else if (this.waiting.contains(id)) {
         this.skipped.add(id);
         if (p != null && this.recoveryErrors.remove(id)) {
            this.recover(p);
         }
      }
   }

   private Object lobby(String method, Class<?>[] types, Object... args) {
      Plugin p = Bukkit.getPluginManager().getPlugin("PolderLobby");
      if (p != null && p.isEnabled()) {
         try {
            return p.getClass().getMethod(method, types).invoke(p, args);
         } catch (Exception var6) {
            this.getLogger().warning("Lobby coordination unavailable: " + var6.getClass().getSimpleName());
            return null;
         }
      } else {
         return null;
      }
   }

   private boolean lease(Player p) {
      Plugin plugin = Bukkit.getPluginManager().getPlugin("PolderLobby");
      if (plugin != null && plugin.isEnabled()) {
         Object result = this.lobby("acquireActivity", new Class[]{UUID.class, String.class}, p.getUniqueId(), "CINEMATIC");
         return Boolean.TRUE.equals(result);
      } else {
         return true;
      }
   }

   private void handoff(Player p) {
      this.lobby("releaseActivity", new Class[]{UUID.class, String.class}, p.getUniqueId(), "CINEMATIC");
      this.lobby("introFinished", new Class[]{UUID.class}, p.getUniqueId());
   }

   private CompletableFuture<String> session(UUID id) {
      for (Class<?> type : Bukkit.getServicesManager().getKnownServices()) {
         if (type.getName().equals("nl.poldersmp.common.network.NetworkBridge")) {
            try {
               Object s = Bukkit.getServicesManager().getRegistration(type).getProvider();
               if (((Number)type.getMethod("apiVersion").invoke(s)).intValue() == 1 && ((Set)type.getMethod("capabilities").invoke(s)).contains("sessions")) {
                  return ((CompletableFuture)type.getMethod("session", UUID.class).invoke(s, id)).orTimeout(2L, TimeUnit.SECONDS).exceptionally(ex -> "");
               }
            } catch (Exception var5) {
               this.getLogger().warning("Network session unavailable; using first-join policy");
            }
         }
      }

      return CompletableFuture.completedFuture("");
   }

   @EventHandler(priority = EventPriority.LOWEST)
   public void join(PlayerJoinEvent e) {
      Player p = e.getPlayer();
      this.waiting.add(p.getUniqueId());
      Bukkit.getScheduler().runTaskLater(this, () -> this.recover(p), this.config.getInt("delay-ticks"));
   }

   private void recover(Player p) {
      if (!p.isOnline()) {
         this.waiting.remove(p.getUniqueId());
      } else if (!this.ready) {
         Bukkit.getScheduler().runTaskLater(this, () -> this.recover(p), 10L);
      } else {
         this.store.pending(p.getUniqueId()).whenComplete((saved, error) -> this.main(() -> {
            if (error != null) {
               this.recoveryErrors.add(p.getUniqueId());
               p.sendMessage("Introduction recovery unavailable; ask an administrator to check persistence, then /joinintro skip to retry.");
            } else if (saved != null) {
               PolderCinematics.Plan recovery = new PolderCinematics.Plan();
               recovery.player = p;
               recovery.saved = saved;
               recovery.landing = this.landing(saved);
               this.finish(recovery, false);
            } else {
               this.recoveryErrors.remove(p.getUniqueId());
               if (this.waiting.contains(p.getUniqueId())) {
                  if (!this.skipped.remove(p.getUniqueId()) && this.config.getBoolean("enabled") && p.hasPermission("polder.intro.use")) {
                     String selectedMode = this.config.getString("mode");
                     this.session(p.getUniqueId()).whenComplete((token, e) -> {
                        String mode = selectedMode;
                        if (selectedMode.equals("NETWORK_SESSION") && (token == null || token.isBlank())) {
                           mode = "FIRST_JOIN";
                        }

                        this.store.eligible(p.getUniqueId(), mode, token).whenComplete((eligible, f) -> this.main(() -> {
                           if (this.waiting.contains(p.getUniqueId()) && p.isOnline()) {
                              if (!this.skipped.remove(p.getUniqueId()) && f == null && eligible) {
                                 this.start(p, false, token);
                              } else {
                                 this.waiting.remove(p.getUniqueId());
                                 this.handoff(p);
                              }
                           }
                        }));
                     });
                  } else {
                     this.waiting.remove(p.getUniqueId());
                     this.handoff(p);
                  }
               }
            }
         }));
      }
   }

   private Location location(Map<?, ?> m) {
      World w = Bukkit.getWorld(String.valueOf(m.get("world")));
      if (w == null) {
         throw new IllegalArgumentException("Configure a loaded lobby world");
      } else {
         double x = this.num(m, "x");
         double y = this.num(m, "y");
         double z = this.num(m, "z");
         return new Location(w, x, y, z, (float)this.num(m, "yaw"), (float)this.num(m, "pitch"));
      }
   }

   private double num(Map<?, ?> m, String k) {
      if (List.of("x", "y", "z").contains(k) && !(m.get(k) instanceof Number)) {
         throw new IllegalArgumentException("Missing waypoint coordinate: " + k);
      } else {
         double d = m.get(k) instanceof Number v ? v.doubleValue() : 0.0;
         if (!Double.isFinite(d)) {
            throw new IllegalArgumentException("Nonfinite waypoint");
         } else {
            return d;
         }
      }
   }

   private Location configuredSpawn() {
      ConfigurationSection section = this.config.getConfigurationSection("spawn");
      return section == null ? null : this.location(section.getValues(false));
   }

   private boolean safe(Location l) {
      return l != null
         && l.getWorld().isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)
         && l.getWorld().getWorldBorder().isInside(l)
         && l.getY() > l.getWorld().getMinHeight()
         && l.getY() + 1.0 < l.getWorld().getMaxHeight()
         && l.getBlock().isPassable()
         && !l.getBlock().isLiquid()
         && l.clone().add(0.0, 1.0, 0.0).getBlock().isPassable()
         && !l.clone().add(0.0, 1.0, 0.0).getBlock().isLiquid()
         && l.clone().add(0.0, -1.0, 0.0).getBlock().getType().isSolid()
         && !Set.of(Material.MAGMA_BLOCK, Material.CACTUS, Material.CAMPFIRE, Material.SOUL_CAMPFIRE)
            .contains(l.clone().add(0.0, -1.0, 0.0).getBlock().getType());
   }

   private Location landing(IntroStore.Saved s) {
      try {
         Location l = this.configuredSpawn();
         if (l != null && l.getWorld().isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4) && this.safe(l)) {
            return l;
         }
      } catch (Exception var5) {
      }

      World w = Bukkit.getWorld(s.world());
      if (w == null) {
         return null;
      } else {
         Location old = new Location(w, s.x(), s.y(), s.z(), s.yaw(), s.pitch());
         if (this.safe(old)) {
            return old;
         } else {
            Location spawn = w.getSpawnLocation();
            return this.safe(spawn) ? spawn : null;
         }
      }
   }

   private void start(Player p, boolean preview, String token) {
      if(packs==null){startReady(p,preview,token);return;}
      waiting.add(p.getUniqueId());packWaiting.add(p.getUniqueId());
      packs.await(p,()->{if(packWaiting.remove(p.getUniqueId()))startReady(p,preview,token);});
   }
   private void startReady(Player p, boolean preview, String token) {
      if(!p.isOnline())return;
      this.waiting.remove(p.getUniqueId());
      if (!this.active.containsKey(p.getUniqueId())) {
         if (this.active.size() >= this.showSettings.sessions()) {
            this.handoff(p);
            p.sendMessage("Introduction capacity reached; welcome to the lobby.");
         } else {
            PolderCinematics.Plan plan = new PolderCinematics.Plan();
            plan.player = p;
            plan.preview = preview;
            plan.token = token == null ? "" : token;
            plan.show = this.showSettings;
            plan.particles = this.config.getBoolean("particles");
            plan.sounds = this.config.getBoolean("sounds");

            try {
               if (p.isDead()
                  || p.isInsideVehicle()
                  || p.isGliding()
                  || p.isSleeping()
                  || p.isRiptiding()
                  || p.getGameMode() == GameMode.SPECTATOR && p.getSpectatorTarget() != null) {
                  throw new IllegalArgumentException("Leave vehicles and other controlled movement before an intro");
               }

               Location target = this.configuredSpawn();
               if (target == null || !this.safe(target) || !this.safe(p.getLocation())) {
                  throw new IllegalArgumentException("Record a safe spawn; intro origin and landing must be safe");
               }

               if (!p.getWorld().equals(target.getWorld())) {
                  throw new IllegalArgumentException("Introduction only runs in its configured lobby world");
               }

               List<Map<?, ?>> raw = this.config.getMapList("points");
               if (raw.size() < 2) {
                  throw new IllegalArgumentException("Add at least two waypoints");
               }

               List<CameraPath.Point> points = new ArrayList<>();

               for (Map<?, ?> m : raw) {
                  Location l = this.location(m);
                  if (!l.getWorld().equals(target.getWorld())) {
                     throw new IllegalArgumentException("Waypoints must share the spawn world");
                  }

                  points.add(new CameraPath.Point(l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch()));
               }

               for (int i = 1; i < points.size(); i++) {
                  CameraPath.Point a = points.get(i - 1);
                  CameraPath.Point b = points.get(i);
                  if (Math.pow(a.x() - b.x(), 2.0) + Math.pow(a.y() - b.y(), 2.0) + Math.pow(a.z() - b.z(), 2.0) > 262144.0) {
                     throw new IllegalArgumentException("Waypoint segments must be at most 512 blocks");
                  }
               }

               if (!this.lease(p)) {
                  throw new IllegalArgumentException("Another lobby activity is active");
               }

               Location old = p.getLocation();
               plan.saved = new IntroStore.Saved(
                  p.getUniqueId(),
                  UUID.randomUUID().toString(),
                  p.getGameMode().name(),
                  p.getAllowFlight(),
                  p.isFlying(),
                  p.getFlySpeed(),
                  old.getWorld().getName(),
                  old.getX(),
                  old.getY(),
                  old.getZ(),
                  old.getYaw(),
                  old.getPitch()
               );
               plan.hero = plan.show.heroEnabled();
               plan.flightSeconds = plan.show.flightDuration(this.config.getDouble("duration-seconds"));
               if (plan.hero && plan.show.hero().dive()) {
                  plan.sky = new SkyFlight(points.getFirst(), cameraPoint(target));
               }

               if (plan.hero) {
                  points = plan.show.hero().dive() ? HeroMotion.skyApproach(points, cameraPoint(target)) : HeroMotion.approach(points, cameraPoint(target));
               }

               plan.points = List.copyOf(points);
               plan.rail = new CameraRail(points, this.config.getString("curve"), this.config.getString("easing"));
               plan.landing = target;
               Set<Long> chunks = new HashSet<>();

               for (int ix = 0; ix <= 800; ix++) {
                  CameraPath.Point cameraSample = this.validationPoint(plan, ix / 800.0);

                  for (CameraPath.Point point : plan.sky == null ? List.of(cameraSample) : List.of(cameraSample, plan.sky.body(ix / 800.0))) {
                     Location l = new Location(target.getWorld(), point.x(), point.y(), point.z());
                     if (!l.getWorld().getWorldBorder().isInside(l)
                        || p.getWorldBorder() != null && !p.getWorldBorder().isInside(l)
                        || l.getY() < l.getWorld().getMinHeight() + 1
                        || l.getY() >= l.getWorld().getMaxHeight()) {
                        throw new IllegalArgumentException("Camera path outside world/border");
                     }

                     for (double dx : new double[]{-0.8, 0.8}) {
                        for (double dz : new double[]{-0.8, 0.8}) {
                           int cx = (int)Math.floor(l.getX() + dx) >> 4;
                           int cz = (int)Math.floor(l.getZ() + dz) >> 4;
                           chunks.add((long)cx << 32 ^ cz & 4294967295L);
                        }
                     }
                  }
               }

               chunks.add((long)(target.getBlockX() >> 4) << 32 ^ target.getBlockZ() >> 4 & 4294967295L);
               if (plan.hero) {
                  for (double dx : new double[]{-8.0, 0.0, 8.0}) {
                     for (double dz : new double[]{-8.0, 0.0, 8.0}) {
                        int cx = (int)Math.floor(target.getX() + dx) >> 4;
                        int cz = (int)Math.floor(target.getZ() + dz) >> 4;
                        chunks.add((long)cx << 32 ^ cz & 4294967295L);
                     }
                  }
               }

               if (chunks.size() > this.config.getInt("maximum-chunks")) {
                  throw new IllegalArgumentException("Path exceeds chunk budget");
               }

               this.active.put(p.getUniqueId(), plan);
               List<CompletableFuture<?>> futures = new ArrayList<>();

               for (long key : chunks) {
                  futures.add(target.getWorld().getChunkAtAsync((int)(key >> 32), (int)key, true).thenAccept(chunk -> this.main(() -> {
                     if (this.active.get(p.getUniqueId()) == plan) {
                        chunk.addPluginChunkTicket(this);
                        plan.held.add(chunk);
                     }
                  })));
               }

               CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).orTimeout(15L, TimeUnit.SECONDS).whenComplete((v, ex) -> this.main(() -> {
                  if (this.active.get(p.getUniqueId()) == plan) {
                     if (ex == null && p.isOnline()) {
                        this.store.save(plan.saved).whenComplete((x, error) -> this.main(() -> {
                           if (this.active.get(p.getUniqueId()) == plan) {
                              if (error != null) {
                                 this.getLogger().severe("Intro snapshot: " + error);
                                 this.finish(plan, false);
                              } else {
                                 this.internal = true;

                                 try {
                                    this.validateClearPath(plan);
                                    if (plan.show.enabled() && plan.show.hideBorder()) {
                                       plan.previousBorder = p.getWorldBorder();
                                       plan.visualBorder = Bukkit.createWorldBorder();
                                       plan.visualBorder.setCenter(plan.landing.getX(), plan.landing.getZ());
                                       plan.visualBorder.setSize(10000.0);
                                       plan.visualBorder.setWarningDistance(0);
                                       plan.visualBorder.setWarningTime(0);
                                       p.setWorldBorder(plan.visualBorder);
                                    }

                                    p.setGameMode(GameMode.SPECTATOR);
                                    if (p.getGameMode() != GameMode.SPECTATOR) {
                                       throw new IllegalStateException("Spectator change refused");
                                    }

                                    p.closeInventory();
                                    if (plan.show.enabled() && plan.show.camera()) {
                                       CameraPath.Point first = this.flightPoint(plan, 0.0);
                                       Location eye = new Location(plan.landing.getWorld(), first.x(), first.y() + 1.62, first.z(), first.yaw(), first.pitch());
                                       if (!p.teleport(eye.clone().subtract(0.0, 1.62, 0.0), TeleportCause.PLUGIN)) {
                                          throw new IllegalStateException("Initial camera teleport refused");
                                       }

                                       plan.camera = this.assets.create(eye, ItemDisplay.class, p.getUniqueId());
                                       plan.camera.setTeleportDuration(plan.show.interpolation());
                                       plan.camera.setViewRange(1.0F);
                                       plan.camera.setShadowRadius(0.0F);
                                       this.assets.show(p, plan.camera);
                                       p.setSpectatorTarget(plan.camera);
                                       if (p.getSpectatorTarget() != plan.camera) {
                                          throw new IllegalStateException("Camera attachment refused");
                                       }
                                    }

                                    if (plan.sky != null) {
                                       CameraPath.Point firstBody = plan.sky.body(0.0);
                                       plan.diver = this.renderer.createDiver(p, this.asLocation(plan, firstBody), packs.loaded(p));
                                    }

                                    if (plan.sky != null) {
                                       plan.relic = this.renderer.sculpture(p, plan.landing, plan.sky.body(0.32), plan.sounds, packs.loaded(p), packs.customHero());
                                       if(plan.relic!=null && plan.relic.rigged())assets.hide(p,plan.diver);
                                    }

                                    plan.started = System.nanoTime();
                                    plan.running = true;
                                 } catch (Exception var9x) {
                                    this.getLogger().warning("Cinematic start refused: " + var9x);
                                    p.sendMessage("Introduction unavailable: " + var9x.getMessage());
                                    this.finish(plan, false);
                                 } finally {
                                    this.internal = false;
                                 }
                              }
                           }
                        }));
                     } else {
                        this.finish(plan, false);
                     }
                  }
               }));
            } catch (Exception var28) {
               p.sendMessage("Introduction unavailable: " + var28.getMessage());
               if (plan.saved != null) {
                  this.finish(plan, false);
               } else {
                  this.handoff(p);
               }
            }
         }
      }
   }

   private void tick() {
      this.frame++;
      this.renderer.frame(this.active.size());

      for (PolderCinematics.Plan plan : new ArrayList<>(this.active.values())) {
         if (!plan.finishing) {
            if (plan.arrival != null) {
               try {
                  if (!plan.player.isOnline()) {
                     this.finish(plan, false);
                  } else if (plan.arrival.tick()) {
                     this.finish(plan, !plan.preview);
                  }
               } catch (Exception var8) {
                  this.getLogger().warning("Landing interrupted: " + var8);
                  this.finish(plan, false);
               }
            } else if (plan.running) {
               if (plan.player.isOnline()) {
                  double t = (System.nanoTime() - plan.started) / (plan.flightSeconds * 1.0E9);
                  if (!(t >= 1.0)) {
                     try {
                        if (plan.player.getGameMode() != GameMode.SPECTATOR) {
                           throw new IllegalStateException("Camera mode changed");
                        }

                        CameraPath.Point point = this.flightPoint(plan, t);
                        if (plan.sky != null) {
                           CameraPath.Point bodyPoint = plan.sky.body(t);
                           Location bodyAt = this.asLocation(plan, bodyPoint);
                           if (!this.bodySafe(plan, bodyAt)) {
                              throw new IllegalStateException("Elytra flight obstructed");
                           }

                           if (plan.diver == null || !plan.diver.isValid() || !plan.diver.teleport(bodyAt)) {
                              throw new IllegalStateException("Elytra flight interrupted");
                           }

                           plan.diver.setBodyYaw(bodyPoint.yaw());
                           this.renderer.dive(plan.player, bodyAt, this.frame, plan.particles, (System.nanoTime() - plan.started) / 1.0E9);
                        }

                        this.internal = true;
                        if (plan.show.clearPath() && !this.cameraSafe(plan, new Location(plan.landing.getWorld(), point.x(), point.y() + 1.62, point.z()))) {
                           throw new IllegalStateException("Camera path became obstructed");
                        }

                        if (plan.camera != null) {
                           if (!plan.camera.isValid() || plan.player.getSpectatorTarget() != plan.camera) {
                              throw new IllegalStateException("Camera detached");
                           }

                           if (!plan.camera.teleport(new Location(plan.landing.getWorld(), point.x(), point.y() + 1.62, point.z(), point.yaw(), point.pitch()))
                              )
                            {
                              throw new IllegalStateException("Camera movement refused");
                           }
                        } else if (!plan.player
                           .teleport(new Location(plan.landing.getWorld(), point.x(), point.y(), point.z(), point.yaw(), point.pitch()), TeleportCause.PLUGIN)) {
                           throw new IllegalStateException("Camera teleport refused");
                        }

                        this.internal = false;
                        int scene = Math.min(3, (int)(t * 4.0));
                        if (scene != plan.scene) {
                           plan.scene = scene;
                           List<String> lines = this.config.getStringList("scenes");
                           if ((plan.sky == null || scene == 0) && (plan.relic == null || !plan.relic.packed())) {
                              plan.player
                                 .showTitle(
                                    Title.title(
                                       ArrivalRenderer.text(lines.size() > scene ? lines.get(scene) : "PolderSMP", plan.player),
                                       ArrivalRenderer.text(this.config.getString("subtitle", "/joinintro skip"), plan.player)
                                    )
                                 );
                           }

                           this.renderer.scene(plan.player, scene, plan.sounds);
                        }

                        if (plan.sky == null) {
                           this.renderer.flight(plan.player, point, t, this.frame, plan.particles);
                        } else if (scene > 0 && plan.relic == null) {
                           plan.player.clearTitle();
                        }

                        if (plan.relic != null) {
                           plan.relic.flight(plan.sky.body(t), point, (System.nanoTime() - plan.started) / 1.0E9, t);
                        }
                     } catch (Exception var9) {
                        this.internal = false;
                        this.getLogger().warning("Camera interrupted: " + var9);
                        this.finish(plan, false);
                     }
                  } else if (plan.show.enabled() && plan.show.landing()) {
                     this.land(plan);
                  } else {
                     this.finish(plan, !plan.preview);
                  }
               } else {
                  this.finish(plan, false);
               }
            }
         }
      }
   }

   private static CameraPath.Point cameraPoint(Location location) {
      return new CameraPath.Point(location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch());
   }

   private CameraPath.Point flightPoint(PolderCinematics.Plan plan, double progress) {
      return plan.sky != null ? plan.sky.camera(progress) : plan.rail.sample(progress);
   }

   private CameraPath.Point validationPoint(PolderCinematics.Plan plan, double progress) {
      return plan.hero && progress > 0.5
         ? (
            plan.show.hero().dive()
               ? SkyFlight.landingCamera(
                  cameraPoint(plan.landing), (progress - 0.5) * 2.0, plan.show.hero().shake(), (progress - 0.5) * 2.0 * plan.show.hero().duration()
               )
               : HeroMotion.front(
                  cameraPoint(plan.landing), (progress - 0.5) * 2.0, plan.show.hero().shake(), (progress - 0.5) * 2.0 * plan.show.hero().duration()
               )
         )
         : this.flightPoint(plan, plan.hero ? progress * 2.0 : progress);
   }

   private Location asLocation(PolderCinematics.Plan plan, CameraPath.Point point) {
      return new Location(plan.landing.getWorld(), point.x(), point.y(), point.z(), point.yaw(), point.pitch());
   }

   private boolean bodySafe(PolderCinematics.Plan plan, Location feet) {
      for (double dx : new double[]{-0.5, 0.5}) {
         for (double dz : new double[]{-0.5, 0.5}) {
            for (double dy : new double[]{0.2, 1.1}) {
               if (!this.cameraSafe(plan, feet.clone().add(dx, dy, dz))) {
                  return false;
               }
            }
         }
      }

      return true;
   }

   private boolean cameraSafe(PolderCinematics.Plan plan, Location eye) {
      World world = eye.getWorld();
      WorldBorder personal = plan.visualBorder != null ? plan.previousBorder : plan.player.getWorldBorder();
      if (world.getWorldBorder().isInside(eye)
         && (personal == null || personal.isInside(eye))
         && !(eye.getY() < world.getMinHeight() + 1)
         && !(eye.getY() >= world.getMaxHeight())) {
         for (double[] offset : new double[][]{{0.0, 0.0}, {0.25, 0.0}, {-0.25, 0.0}, {0.0, 0.25}, {0.0, -0.25}}) {
            Location check = eye.clone().add(offset[0], 0.0, offset[1]);
            if (!world.isChunkLoaded(check.getBlockX() >> 4, check.getBlockZ() >> 4) || !check.getBlock().isPassable()) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private void validateClearPath(PolderCinematics.Plan plan) {
      int samples = 800;
      if (plan.sky != null) {
         for (int i = 0; i <= 400; i++) {
            if (!this.bodySafe(plan, this.asLocation(plan, plan.sky.body(i / 400.0)))) {
               throw new IllegalArgumentException("Elytra flight path is obstructed; adjust the first waypoint or landing");
            }
         }
      }

      if (plan.show.enabled() && plan.show.clearPath()) {
         for (int ix = 0; ix <= samples; ix++) {
            CameraPath.Point point = this.validationPoint(plan, (double)ix / samples);

            for (double[] offset : new double[][]{{0.0, 0.0}, {0.25, 0.0}, {-0.25, 0.0}, {0.0, 0.25}, {0.0, -0.25}}) {
               Location eye = new Location(plan.landing.getWorld(), point.x() + offset[0], point.y() + 1.62, point.z() + offset[1]);
               if (!eye.getWorld().isChunkLoaded(eye.getBlockX() >> 4, eye.getBlockZ() >> 4) || !eye.getBlock().isPassable()) {
                  throw new IllegalArgumentException(
                     "Camera route clips a building/tree near "
                        + eye.getBlockX()
                        + ", "
                        + eye.getBlockY()
                        + ", "
                        + eye.getBlockZ()
                        + ". Adjust the route in /joinintro editor or setup height in effects.yml"
                  );
               }
            }
         }
      }
   }

   private void restoreBorder(PolderCinematics.Plan plan) {
      if (plan.visualBorder != null) {
         try {
            if (plan.player.getWorldBorder() == plan.visualBorder) {
               WorldBorder old = plan.previousBorder;
               if (old != null && old.getWorld() != null && !old.getWorld().equals(plan.player.getWorld())) {
                  old = null;
               }

               plan.player.setWorldBorder(old);
            }
         } catch (RuntimeException var6) {
            this.getLogger().warning("Cinematic border restoration: " + var6);
         } finally {
            plan.visualBorder = null;
            plan.previousBorder = null;
         }
      }
   }

   private void detach(PolderCinematics.Plan plan) {
      if (plan.camera != null) {
         if (plan.player.getGameMode() == GameMode.SPECTATOR && plan.player.getSpectatorTarget() == plan.camera) {
            plan.player.setSpectatorTarget(null);
         }

         this.assets.remove(plan.camera);
         plan.camera = null;
      }
   }

   private void restoreMode(PolderCinematics.Plan plan) {
      Player p = plan.player;
      if (p.getGameMode() == GameMode.SPECTATOR || p.getGameMode().name().equals(plan.saved.mode())) {
         p.setGameMode(GameMode.valueOf(plan.saved.mode()));
         if (p.getGameMode() != GameMode.valueOf(plan.saved.mode())) {
            throw new IllegalStateException("Original game mode restoration refused");
         }

         p.setAllowFlight(plan.saved.flight());
         p.setFlying(plan.saved.flight() && plan.saved.flying());
         p.setFlySpeed(plan.saved.speed());
      }

      p.setFallDistance(0.0F);
   }

   private void land(PolderCinematics.Plan plan) {
      plan.running = false;

      try {
         this.internal = true;
         if (!this.safe(plan.landing)) {
            throw new IllegalStateException("Safe landing refused");
         }

         if (!plan.hero) {
            this.detach(plan);
            if (!plan.player.teleport(plan.landing, TeleportCause.PLUGIN)) {
               throw new IllegalStateException("Safe landing refused");
            }

            this.restoreMode(plan);
            plan.player.saveData();
         }

         plan.player.clearTitle();
         plan.arrival = this.renderer
            .land(
               plan.player,
               plan.landing,
               plan.particles,
               plan.sounds,
               plan.hero ? plan.camera : null,
               eye -> this.cameraSafe(plan, eye),
               plan.diver,
               plan.relic
            );
         plan.diver = null;
      } catch (Exception var6) {
         this.getLogger().warning("Landing unavailable: " + var6);
         this.finish(plan, false);
      } finally {
         this.internal = false;
      }
   }

   private void finish(PolderCinematics.Plan plan, boolean seen) {
      if (!plan.finishing) {
         Player p = plan.player;
         plan.running = false;
         plan.finishing = true;
         boolean restored = false;
         if (plan.relic != null) {
            plan.relic.close();
            plan.relic = null;
         }

         if (plan.diver != null) {
            this.assets.remove(plan.diver);
            plan.diver = null;
         }

         if (plan.arrival != null) {
            plan.arrival.close();
            plan.arrival = null;
         }

         try {
            Location dest = this.landing(plan.saved);
            this.internal = true;
            this.detach(plan);
            if (dest == null || p.isDead() || !p.teleport(dest, TeleportCause.PLUGIN)) {
               throw new IllegalStateException("Safe landing unavailable or teleport refused; use /joinintro skip after repairing spawn");
            }

            this.restoreMode(plan);
            p.clearTitle();
            p.sendActionBar(Component.empty());
            p.saveData();
            restored = true;
         } catch (Exception var12) {
            this.getLogger().severe("Intro restoration retained for retry: " + var12);
            if (p.isOnline()) {
               p.sendMessage("Intro recovery pending. Ask an administrator to repair the safe spawn, then /joinintro skip.");
            }
         } finally {
            this.restoreBorder(plan);
            this.internal = false;
            if (plan.camera != null) {
               this.assets.remove(plan.camera);
            }

            plan.camera = null;

            for (Chunk chunk : plan.held) {
               chunk.removePluginChunkTicket(this);
            }

            plan.held.clear();
         }

         if (restored) {
            this.active.put(p.getUniqueId(), plan);
            if (this.store != null) {
               this.store.finish(plan.saved, seen, plan.token).whenComplete((v, ex) -> this.main(() -> {
                  plan.finishing = false;
                  if (ex != null) {
                     this.getLogger().severe("Intro cleanup journal: " + ex);
                  } else {
                     if (this.active.remove(p.getUniqueId(), plan)) {
                        this.waiting.remove(p.getUniqueId());
                        if (p.isOnline()) {
                           this.handoff(p);
                        }
                     }
                  }
               }));
            }
         } else if (p.isOnline()) {
            plan.finishing = false;
            this.active.put(p.getUniqueId(), plan);
         } else {
            this.active.remove(p.getUniqueId());
            this.waiting.remove(p.getUniqueId());
         }
      }
   }

   @EventHandler
   public void quit(PlayerQuitEvent e) {
      packWaiting.remove(e.getPlayer().getUniqueId());
      this.waiting.remove(e.getPlayer().getUniqueId());
      this.skipped.remove(e.getPlayer().getUniqueId());
      this.recoveryErrors.remove(e.getPlayer().getUniqueId());
      PolderCinematics.Plan plan = this.active.get(e.getPlayer().getUniqueId());
      if (plan != null) {
         this.finish(plan, false);
      }
   }

   @EventHandler
   public void respawn(PlayerRespawnEvent event) {
      Bukkit.getScheduler().runTaskLater(this, () -> {
         PolderCinematics.Plan plan = this.active.get(event.getPlayer().getUniqueId());
         if (plan != null) {
            this.finish(plan, false);
         }
      }, 2L);
   }

   @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
   public void stopSpectating(PlayerStopSpectatingEntityEvent event) {
      PolderCinematics.Plan plan = this.active.get(event.getPlayer().getUniqueId());
      if (!this.internal && plan != null && event.getSpectatorTarget() == plan.camera) {
         event.setCancelled(true);
      }
   }

   @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
   public void damage(EntityDamageEvent event) {
      if (event.getEntity() instanceof Player p && this.active.containsKey(p.getUniqueId())) {
         event.setCancelled(true);
      }

      if (event instanceof EntityDamageByEntityEvent by && by.getDamager() instanceof Player p && this.active.containsKey(p.getUniqueId())) {
         event.setCancelled(true);
      }
   }

   @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
   public void controlledInteract(PlayerInteractEvent event) {
      if (this.active.containsKey(event.getPlayer().getUniqueId())) {
         event.setCancelled(true);
      }
   }

   @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
   public void controlledDrop(PlayerDropItemEvent event) {
      if (this.active.containsKey(event.getPlayer().getUniqueId())) {
         event.setCancelled(true);
      }
   }

   @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
   public void teleport(PlayerTeleportEvent e) {
      if (!this.internal && this.active.containsKey(e.getPlayer().getUniqueId())) {
         e.setCancelled(true);
      }
   }

   @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
   public void move(PlayerMoveEvent e) {
      if (this.active.containsKey(e.getPlayer().getUniqueId()) && !this.internal && e.hasChangedPosition()) {
         e.setTo(e.getFrom());
      }
   }

   public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
      if (!(s instanceof Player p)) {
         s.sendMessage("Player command");
         return true;
      } else if (this.config != null && this.showSettings != null) {
         String sub = a.length == 0 ? "info" : a[0].toLowerCase(Locale.ROOT);
         if (sub.equals("skip")) {
            this.skip(p.getUniqueId());
            return true;
         } else if (!p.hasPermission("polder.intro.admin")) {
            p.sendMessage("/joinintro skip");
            return true;
         } else {
            try {
               if (!this.active.isEmpty() && !List.of("reload", "info", "pack").contains(sub)) {
                  throw new IllegalArgumentException("Finish active intros before editing");
               }

               switch (sub) {
                  case "pack":
                     if(a.length==2 && a[1].equalsIgnoreCase("offer"))packs.offer(p);
                     else p.sendMessage(packs.describe(p));
                     break;
                  case "preview":
                     if (!this.ready) {
                        throw new IllegalStateException("Introduction persistence is still loading");
                     }

                     this.start(p, true, "");
                     break;
                  case "setup": {
                     for (int i = 1; i < a.length; i++) {
                        if (!Set.of("island", "replace").contains(a[i].toLowerCase(Locale.ROOT))) {
                           throw new IllegalArgumentException("/joinintro setup [island] [replace]");
                        }
                     }

                     this.setup(p, Arrays.stream(a).anyMatch(v -> v.equalsIgnoreCase("replace")), Arrays.stream(a).anyMatch(v -> v.equalsIgnoreCase("island")));
                     break;
                  }
                  case "studio":
                     this.studio(p);
                     break;
                  case "border":
                     if (a.length == 2 && Set.of("hide", "show").contains(a[1].toLowerCase(Locale.ROOT))) {
                        YamlConfiguration candidate = this.readEffects();
                        candidate.set("flight.hide-world-border", a[1].equalsIgnoreCase("hide"));
                        ShowSettings validated = ShowSettings.load(candidate);
                        candidate.save(new File(this.getDataFolder(), "effects.yml"));
                        this.effects = candidate;
                        this.showSettings = validated;
                        this.renderer = new ArrivalRenderer(this.assets, validated);
                        p.sendMessage("Cinematic border visuals: " + a[1]);
                        break;
                     }

                     throw new IllegalArgumentException("/joinintro border <hide|show>");
                  case "route":
                     if (a.length == 2 && Set.of("ISLAND_AVENUE", "ORBITAL").contains(a[1].toUpperCase(Locale.ROOT))) {
                        YamlConfiguration candidate = this.readEffects();
                        candidate.set("setup.profile", a[1].toUpperCase(Locale.ROOT));
                        ShowSettings validated = ShowSettings.load(candidate);
                        candidate.save(new File(this.getDataFolder(), "effects.yml"));
                        this.effects = candidate;
                        this.showSettings = validated;
                        this.renderer = new ArrivalRenderer(this.assets, validated);
                        p.sendMessage("Route preset saved. Stand at landing, face your landmark, then /joinintro setup replace to regenerate with a backup.");
                        break;
                     }

                     throw new IllegalArgumentException("ISLAND_AVENUE or ORBITAL");
                  case "theme":
                  case "density": {
                     if (a.length != 2) {
                        throw new IllegalArgumentException("/joinintro " + sub + " <value>");
                     }

                     String value = a[1].toUpperCase(Locale.ROOT);
                     if (!(sub.equals("theme") ? ShowSettings.THEMES : Set.of("LOW", "MEDIUM", "HIGH")).contains(value)) {
                        throw new IllegalArgumentException("Unknown " + sub);
                     }

                     YamlConfiguration candidate = this.readEffects();
                     candidate.set(sub, value);
                     ShowSettings validated = ShowSettings.load(candidate);
                     candidate.save(new File(this.getDataFolder(), "effects.yml"));
                     this.effects = candidate;
                     this.showSettings = validated;
                     this.renderer = new ArrivalRenderer(this.assets, validated);
                     p.sendMessage("Celestial Arrival " + sub + ": " + value);
                     break;
                  }
                  case "mode":
                     if (a.length == 2 && Set.of("FIRST_JOIN", "EVERY_JOIN", "NETWORK_SESSION").contains(a[1].toUpperCase(Locale.ROOT))) {
                        this.config.set("mode", a[1].toUpperCase(Locale.ROOT));
                        this.config.save(new File(this.getDataFolder(), "config.yml"));
                        p.sendMessage("Introduction mode: " + this.config.getString("mode"));
                        break;
                     }

                     throw new IllegalArgumentException("FIRST_JOIN, EVERY_JOIN or NETWORK_SESSION");
                  case "duration":
                     int seconds = Integer.parseInt(a[1]);
                     if (seconds >= 1 && seconds <= 120) {
                        this.config.set("duration-seconds", seconds);
                        this.config.save(new File(this.getDataFolder(), "config.yml"));
                        if (this.showSettings.hero().enabled()) {
                           YamlConfiguration candidate = this.readEffects();
                           candidate.set("hero.total-seconds", Math.max(10.0, Math.min(120.0, seconds + this.showSettings.hero().duration())));
                           ShowSettings validated = ShowSettings.load(candidate);
                           candidate.save(new File(this.getDataFolder(), "effects.yml"));
                           this.effects = candidate;
                           this.showSettings = validated;
                           this.renderer = new ArrivalRenderer(this.assets, validated);
                        }

                        p.sendMessage(
                           "Flythrough duration: "
                              + this.showSettings.flightDuration(seconds)
                              + " seconds; landing "
                              + this.showSettings.landingDuration()
                              + " seconds"
                        );
                        break;
                     }

                     throw new IllegalArgumentException("Duration 1..120 seconds");
                  case "info":
                     p.sendMessage(
                        "Celestial Arrival • "
                           + this.showSettings.theme()
                           + " • "
                           + this.showSettings.density()
                           + " • camera "
                           + (this.showSettings.camera() ? "SMOOTH" : "DIRECT")
                           + " • active "
                           + this.active.size()
                     );
                     p.sendMessage("Stand at your landing point: /joinintro setup. Customize: /joinintro studio. Test: /joinintro preview.");
                     break;
                  case "setspawn":
                     if (!this.safe(p.getLocation())) {
                        throw new IllegalArgumentException("Stand at a safe landing point");
                     }

                     this.config.createSection("spawn", this.point(p.getLocation()));
                     this.config.save(new File(this.getDataFolder(), "config.yml"));
                     p.sendMessage("Intro spawn saved.");
                     break;
                  case "addpoint": {
                     ArrayList<Map<?, ?>> list = new ArrayList<>(this.config.getMapList("points"));
                     if (list.size() >= 64) {
                        throw new IllegalArgumentException("Max 64 points");
                     }

                     list.add(this.point(p.getLocation()));
                     this.config.set("points", list);
                     this.config.save(new File(this.getDataFolder(), "config.yml"));
                     p.sendMessage("Intro point saved: " + list.size());
                     break;
                  }
                  case "remove": {
                     int i = Integer.parseInt(a[1]) - 1;
                     ArrayList<Map<?, ?>> list = new ArrayList<>(this.config.getMapList("points"));
                     list.remove(i);
                     this.config.set("points", list);
                     this.config.save(new File(this.getDataFolder(), "config.yml"));
                     p.sendMessage("Point removed.");
                     break;
                  }
                  case "reload": {
                     YamlConfiguration candidate = this.read();
                     YamlConfiguration effectCandidate = this.readEffects();
                     ShowSettings settingsCandidate = ShowSettings.load(effectCandidate);
                     this.config = candidate;

                     for (PolderCinematics.Plan plan : new ArrayList<>(this.active.values())) {
                        this.finish(plan, false);
                     }

                     this.packs.reload();
                     this.effects = effectCandidate;
                     this.showSettings = settingsCandidate;
                     this.renderer = new ArrivalRenderer(this.assets, this.showSettings);
                     p.sendMessage("Intro configuration and Celestial Arrival effects reloaded.");
                     break;
                  }
                  case "curve": {
                     String value = a[1].toUpperCase(Locale.ROOT);
                     if (!List.of("CATMULL_ROM", "LINEAR").contains(value)) {
                        throw new IllegalArgumentException("CATMULL_ROM or LINEAR");
                     }

                     this.config.set("curve", value);
                     this.config.save(new File(this.getDataFolder(), "config.yml"));
                     break;
                  }
                  case "easing": {
                     String value = a[1].toUpperCase(Locale.ROOT);
                     if (!List.of("SMOOTHSTEP", "LINEAR").contains(value)) {
                        throw new IllegalArgumentException("SMOOTHSTEP or LINEAR");
                     }

                     this.config.set("easing", value);
                     this.config.save(new File(this.getDataFolder(), "config.yml"));
                     break;
                  }
                  case "editor":
                     this.editor(p, 0);
                     break;
                  default:
                     p.sendMessage(
                        "/joinintro setup [island] [replace] | studio | preview | skip | theme <CELESTIAL|INFERNO|AURORA> | density <LOW|MEDIUM|HIGH> | mode <mode> | duration <seconds> | editor | addpoint | setspawn | remove <index> | pack <status|offer> | reload"
                     );
               }
            } catch (Exception var14) {
               p.sendMessage("Intro action refused: " + var14.getMessage());
            }

            return true;
         }
      } else {
         p.sendMessage("Cinematics is disabled or configuration is unavailable.");
         return true;
      }
   }

   private void setup(Player player, boolean replace, boolean island) throws Exception {
      Location origin = player.getLocation();
      if (island) {
         for (String key : List.of("x", "y", "z", "yaw", "pitch")) {
            String path = "setup.island-anchor." + key;
            double value = this.effects.getDouble(path);
            if (!this.effects.isDouble(path) && !this.effects.isInt(path) || !Double.isFinite(value)) {
               throw new IllegalArgumentException("Invalid island anchor: " + key);
            }
         }

         origin = new Location(
            player.getWorld(),
            this.effects.getDouble("setup.island-anchor.x"),
            this.effects.getDouble("setup.island-anchor.y"),
            this.effects.getDouble("setup.island-anchor.z"),
            (float)this.effects.getDouble("setup.island-anchor.yaw"),
            (float)this.effects.getDouble("setup.island-anchor.pitch")
         );
      }

      if (!this.safe(origin)) {
         throw new IllegalArgumentException("Stand on safe solid ground at the landing point");
      } else if (!this.config.getMapList("points").isEmpty() && !replace) {
         throw new IllegalArgumentException("Your route is preserved. Use /joinintro setup replace to back it up and generate a new route");
      } else {
         List<CameraPath.Point> generated = ArrivalGeometry.route(
            new CameraPath.Point(origin.getX(), origin.getY(), origin.getZ(), origin.getYaw(), origin.getPitch()),
            this.showSettings.routeRadius(),
            this.showSettings.routeHeight(),
            this.showSettings.routeProfile()
         );
         Set<Long> chunks = new HashSet<>();

         for (int i = 0; i <= 600; i++) {
            CameraPath.Point sample = CameraPath.sample(generated, i / 600.0, this.config.getString("curve"), this.config.getString("easing"));
            Location l = new Location(origin.getWorld(), sample.x(), sample.y(), sample.z());
            if (!l.getWorld().getWorldBorder().isInside(l)
               || player.getWorldBorder() != null && !player.getWorldBorder().isInside(l)
               || l.getY() < l.getWorld().getMinHeight() + 1
               || l.getY() + 2.0 >= l.getWorld().getMaxHeight()) {
               throw new IllegalArgumentException("Generated route exceeds the world/border. Reduce setup radius/height in effects.yml");
            }

            chunks.add((long)(l.getBlockX() >> 4) << 32 ^ l.getBlockZ() >> 4 & 4294967295L);
         }

         if (chunks.size() > this.config.getInt("maximum-chunks")) {
            throw new IllegalArgumentException("Generated route exceeds chunk budget");
         } else {
            YamlConfiguration candidate = new YamlConfiguration();
            candidate.loadFromString(this.config.saveToString());
            candidate.createSection("spawn", this.point(origin));
            List<Map<String, Object>> points = new ArrayList<>();

            for (CameraPath.Point point : generated) {
               points.add(this.point(new Location(origin.getWorld(), point.x(), point.y(), point.z(), point.yaw(), point.pitch())));
            }

            candidate.set("points", points);
            Path file = this.getDataFolder().toPath().resolve("config.yml");
            Path backups = this.getDataFolder().toPath().resolve("route-backups");
            Files.createDirectories(backups);
            Files.copy(file, backups.resolve("config-" + System.currentTimeMillis() + "-" + UUID.randomUUID() + ".yml"));
            Path temporary = Files.createTempFile(this.getDataFolder().toPath(), "route-", ".yml");

            try {
               candidate.save(temporary.toFile());

               try {
                  Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
               } catch (AtomicMoveNotSupportedException var16) {
                  Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
               }
            } finally {
               Files.deleteIfExists(temporary);
            }

            this.config = candidate;
            player.sendMessage("Celestial route ready: 6 waypoints, safe landing saved, previous config backed up. /joinintro preview");
         }
      }
   }

   private void studioButton(PolderCinematics.Studio studio, int slot, Material material, String name, List<String> lore, String... command) {
      ItemStack item = new ItemStack(material);
      ItemMeta meta = item.getItemMeta();
      meta.displayName(MiniMessage.miniMessage().deserialize(name));
      meta.lore(lore.stream().map(line -> MiniMessage.miniMessage().deserialize(line)).toList());
      item.setItemMeta(meta);
      studio.inventory.setItem(slot, item);
      if (command.length > 0) {
         studio.commands.put(slot, command);
      }
   }

   private void studio(Player player) {
      PolderCinematics.Studio studio = new PolderCinematics.Studio();
      studio.inventory = Bukkit.createInventory(studio, 54, ArrivalRenderer.text("<gradient:#39efbe:#ffe5a0><bold>CELESTIAL STUDIO</bold></gradient>", player));

      for (int i = 0; i < 54; i++) {
         if (i < 9 || i > 44 || i % 9 == 0 || i % 9 == 8) {
            this.studioButton(studio, i, Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
         }
      }

      this.studioButton(
         studio,
         20,
         Material.TOTEM_OF_UNDYING,
         "<green><bold>CELESTIAL</bold></green>",
         List.of("<gray>Emerald energy • golden totems</gray>", "<gray>Glittering constellations</gray>"),
         "theme",
         "CELESTIAL"
      );
      this.studioButton(
         studio,
         22,
         Material.BLAZE_POWDER,
         "<gold><bold>INFERNO</bold></gold>",
         List.of("<gray>Ember gold • crimson energy</gray>", "<gray>A blazing arrival</gray>"),
         "theme",
         "INFERNO"
      );
      this.studioButton(
         studio,
         24,
         Material.AMETHYST_SHARD,
         "<light_purple><bold>AURORA</bold></light_purple>",
         List.of("<gray>Violet crystals • glacial light</gray>", "<gray>Echoes from the night sky</gray>"),
         "theme",
         "AURORA"
      );
      this.studioButton(
         studio,
         13,
         Material.NETHER_STAR,
         "<aqua>Your cinematic</aqua>",
         List.of(
            "<gray>Theme: " + this.showSettings.theme() + "</gray>",
            "<gray>Particles: " + this.showSettings.density() + "</gray>",
            "<gray>Flythrough: "
               + this.showSettings.flightDuration(this.config.getDouble("duration-seconds"))
               + "s • landing: "
               + this.showSettings.landingDuration()
               + "s</gray>"
         )
      );
      this.studioButton(
         studio, 30, Material.ENDER_EYE, "<yellow>Preview the full sequence</yellow>", List.of("<gray>Stand on safe ground first</gray>"), "preview"
      );
      this.studioButton(
         studio,
         32,
         Material.FIREWORK_STAR,
         "<aqua>Particle density: " + this.showSettings.density() + "</aqua>",
         List.of("<gray>Click to cycle LOW / MEDIUM / HIGH</gray>"),
         "density",
         this.showSettings.density().equals("LOW") ? "MEDIUM" : (this.showSettings.density().equals("MEDIUM") ? "HIGH" : "LOW")
      );
      this.studioButton(
         studio,
         40,
         Material.COMPASS,
         "<green>Generate a route here</green>",
         List.of("<gray>Stand at the safe landing point</gray>", "<gray>Existing routes are preserved</gray>"),
         "setup"
      );
      this.studioButton(studio, 45, Material.PAPER, "<white>Waypoint editor</white>", List.of("<gray>Inspect and fine-tune your path</gray>"), "editor");
      this.studioButton(studio, 49, Material.BARRIER, "<red>Close</red>", List.of());
      player.openInventory(studio.inventory);
   }

   @EventHandler
   public void studioClick(InventoryClickEvent event) {
      if (event.getView().getTopInventory().getHolder() instanceof PolderCinematics.Studio studio) {
         event.setCancelled(true);
         if (event.getWhoClicked() instanceof Player player && player.hasPermission("polder.intro.admin") && event.getClickedInventory() == studio.inventory) {
            if (event.getRawSlot() == 49) {
               player.closeInventory();
            } else {
               String[] command = studio.commands.get(event.getRawSlot());
               if (command != null) {
                  player.closeInventory();
                  this.onCommand(player, this.getCommand("joinintro"), "joinintro", command);
                  if (!command[0].equals("preview") && !command[0].equals("editor")) {
                     this.studio(player);
                  }
               }
            }
         }
      }
   }

   @EventHandler
   public void studioDrag(InventoryDragEvent event) {
      if (event.getView().getTopInventory().getHolder() instanceof PolderCinematics.Studio) {
         event.setCancelled(true);
      }
   }

   private Map<String, Object> point(Location l) {
      return Map.of("world", l.getWorld().getName(), "x", l.getX(), "y", l.getY(), "z", l.getZ(), "yaw", l.getYaw(), "pitch", l.getPitch());
   }

   private void editor(Player p, int page) {
      PolderCinematics.Editor holder = new PolderCinematics.Editor();
      holder.page = page;
      holder.inventory = Bukkit.createInventory(holder, 54, Component.text("Cinematic waypoint editor"));
      List<Map<?, ?>> list = this.config.getMapList("points");

      for (int j = 0; j < 45; j++) {
         int index = page * 45 + j;
         if (index >= list.size()) {
            break;
         }

         ItemStack item = new ItemStack(Material.PAPER);
         ItemMeta meta = item.getItemMeta();
         meta.displayName(Component.text("Waypoint " + (index + 1)));
         meta.lore(List.of(Component.text(list.get(index).toString()), Component.text("/joinintro remove " + (index + 1))));
         item.setItemMeta(meta);
         holder.inventory.setItem(j, item);
      }

      for (int slot : new int[]{45, 48, 49, 53}) {
         ItemStack item = new ItemStack(Material.ARROW);
         ItemMeta meta = item.getItemMeta();
         meta.displayName(
            Component.text(
               slot == 45
                  ? "Previous"
                  : (slot == 53 ? "Next" : (slot == 48 ? "Curve: " + this.config.getString("curve") : "Easing: " + this.config.getString("easing")))
            )
         );
         item.setItemMeta(meta);
         holder.inventory.setItem(slot, item);
      }

      p.openInventory(holder.inventory);
   }

   @EventHandler
   public void editor(InventoryClickEvent e) {
      if (e.getView().getTopInventory().getHolder() instanceof PolderCinematics.Editor holder) {
         e.setCancelled(true);
         if (e.getWhoClicked() instanceof Player p && p.hasPermission("polder.intro.admin") && !this.isPlaying(p.getUniqueId())) {
            int slot = e.getRawSlot();
            if (slot == 45) {
               this.editor(p, Math.max(0, holder.page - 1));
            } else if (slot == 53) {
               this.editor(p, Math.min(1, holder.page + 1));
            } else if (slot == 48 || slot == 49) {
               String key = slot == 48 ? "curve" : "easing";
               this.config
                  .set(
                     key,
                     slot == 48
                        ? (this.config.getString(key).equals("LINEAR") ? "CATMULL_ROM" : "LINEAR")
                        : (this.config.getString(key).equals("LINEAR") ? "SMOOTHSTEP" : "LINEAR")
                  );

               try {
                  this.config.save(new File(this.getDataFolder(), "config.yml"));
                  this.editor(p, holder.page);
               } catch (Exception var7) {
                  p.sendMessage("Could not save editor changes: " + var7.getMessage());
               }
            }
         }
      }
   }

   @EventHandler
   public void editorDrag(InventoryDragEvent e) {
      if (e.getView().getTopInventory().getHolder() instanceof PolderCinematics.Editor) {
         e.setCancelled(true);
      }
   }

   public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
      List<String> values = List.of();
      if (args.length == 1) {
         values = sender.hasPermission("polder.intro.admin")
            ? List.of(
               "setup",
               "studio",
               "preview",
               "pack",
               "skip",
               "theme",
               "density",
               "mode",
               "duration",
               "addpoint",
               "setspawn",
               "editor",
               "remove",
               "curve",
               "easing",
               "reload",
               "info"
            )
            : List.of("skip");
      } else if (args.length == 2 && sender.hasPermission("polder.intro.admin")) {
         String filter = args[0].toLowerCase(Locale.ROOT);

         values = switch (filter) {
            case "pack" -> List.of("status", "offer");
            case "theme" -> List.of("CELESTIAL", "INFERNO", "AURORA");
            case "border" -> List.of("hide", "show");
            case "route" -> List.of("ISLAND_AVENUE", "ORBITAL");
            case "density" -> List.of("LOW", "MEDIUM", "HIGH");
            case "mode" -> List.of("FIRST_JOIN", "EVERY_JOIN", "NETWORK_SESSION");
            case "setup" -> List.of("island", "replace");
            case "curve" -> List.of("CATMULL_ROM", "LINEAR");
            case "easing" -> List.of("SMOOTHSTEP", "LINEAR");
            default -> List.of();
         };
      }

      String filter = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
      return values.stream().filter(v -> v.toLowerCase(Locale.ROOT).startsWith(filter)).toList();
   }

   public void onDisable() {
      for (Player player : Bukkit.getOnlinePlayers()) {
         if (player.getOpenInventory().getTopInventory().getHolder() instanceof PolderCinematics.Editor
            || player.getOpenInventory().getTopInventory().getHolder() instanceof PolderCinematics.Studio) {
            player.closeInventory();
         }
      }

      if (this.ticker != null) {
         this.ticker.cancel();
      }

      Set<UUID> affected = new HashSet<>(this.waiting);
      affected.addAll(this.active.keySet());

      for (PolderCinematics.Plan plan : new ArrayList<>(this.active.values())) {
         this.finish(plan, false);
      }

      this.active.clear();
      this.waiting.clear();

      for (UUID id : affected) {
         this.lobby("releaseActivity", new Class[]{UUID.class, String.class}, id, "CINEMATIC");
         Player playerx = Bukkit.getPlayer(id);
         if (playerx != null && playerx.getGameMode() != GameMode.SPECTATOR && this.safe(playerx.getLocation())) {
            this.lobby("introFinished", new Class[]{UUID.class}, id);
         }
      }

      if(packs!=null)packs.close();
      this.closed = true;
      if (this.assets != null) {
         this.assets.cleanup();
      }

      if (this.store != null) {
         this.store.close();
      }
   }

   private static final class Editor implements InventoryHolder {
      Inventory inventory;
      int page;

      public Inventory getInventory() {
         return this.inventory;
      }
   }

   private static final class Plan {
      Player player;
      IntroStore.Saved saved;
      ItemDisplay camera;
      Mannequin diver;
      RelicScene relic;
      ArrivalRenderer.Landing arrival;
      ShowSettings show;
      boolean particles;
      boolean sounds;
      WorldBorder previousBorder;
      WorldBorder visualBorder;
      List<CameraPath.Point> points;
      CameraRail rail;
      SkyFlight sky;
      boolean hero;
      double flightSeconds;
      Location landing;
      String token = "";
      boolean preview;
      boolean running;
      boolean finishing;
      long started;
      int ticks;
      int scene = -1;
      Set<Chunk> held = new HashSet<>();
   }

   private static final class Studio implements InventoryHolder {
      Inventory inventory;
      final Map<Integer, String[]> commands = new HashMap<>();

      public Inventory getInventory() {
         return this.inventory;
      }
   }
}
