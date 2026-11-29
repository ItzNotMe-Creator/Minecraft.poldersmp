package nl.poldersmp.cinematics;

import com.destroystokyo.paper.ClientOption;
import com.destroystokyo.paper.SkinParts;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.title.Title;
import net.kyori.adventure.title.Title.Times;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.EntityEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Particle.DustTransition;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Display.Billboard;
import org.bukkit.entity.ItemDisplay.ItemDisplayTransform;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class ArrivalRenderer {
   private final VisualAssets assets;
   private final ShowSettings settings;
   private final EffectBudget budget;
   private int remainingSessions;
   private int sculptures;

   RelicScene sculpture(Player player, Location anchor, CameraPath.Point gate, boolean sounds, boolean packed, boolean customHero) {
      if (this.settings.sculpture().enabled() && this.sculptures < this.settings.sculpture().sessions()) {
         this.sculptures++;
         return new RelicScene(this.assets, this.settings, player, anchor, gate, sounds, packed, customHero, () -> this.sculptures--);
      } else {
         return null;
      }
   }

   ArrivalRenderer(VisualAssets assets, ShowSettings settings) {
      this.assets = assets;
      this.settings = settings;
      this.budget = new EffectBudget(settings.packets(), settings.particles());
   }

   void frame(int sessions) {
      this.budget.reset();
      this.remainingSessions = Math.max(1, sessions);
   }

   static Component text(String value, Player player) {
      return MiniMessage.miniMessage().deserialize(value, Placeholder.unparsed("player", player.getName()));
   }

   void scene(Player player, int scene, boolean sounds) {
      if (sounds && this.settings.enabled()) {
         Sound[] tones = new Sound[]{
            Sound.BLOCK_BEACON_ACTIVATE, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, Sound.UI_TOAST_CHALLENGE_COMPLETE, Sound.ENTITY_ALLAY_AMBIENT_WITH_ITEM
         };
         player.playSound(player.getLocation(), tones[scene], this.settings.volume() * 0.65F, scene == 2 ? 1.35F : 1.1F);
      }
   }

   void flight(Player player, CameraPath.Point point, double progress, int tick, boolean particles) {
      if (this.settings.enabled() && particles && tick % 2 == 0) {
         ArrivalRenderer.Paint paint = new ArrivalRenderer.Paint(List.of(player));
         Location eye = new Location(player.getWorld(), point.x(), point.y() + 1.62, point.z(), point.yaw(), point.pitch());
         Vector forward = eye.getDirection();
         Vector right = new Vector(-forward.getZ(), 0.0, forward.getX());
         if (right.lengthSquared() < 0.001) {
            right = new Vector(1, 0, 0);
         }

         right.normalize();
         Vector up = forward.clone().crossProduct(right).normalize();
         Location center = eye.clone().add(forward.clone().multiply(4.4));
         if (this.settings.flightRings()) {
            int n = this.settings.samples();
            double radius = 1.6 + 0.25 * Math.sin(tick * 0.09);

            for (int i = 0; i < n; i++) {
               double a = (Math.PI * 2) * i / n + tick * 0.025;
               Location at = center.clone().add(right.clone().multiply(Math.cos(a) * radius)).add(up.clone().multiply(Math.sin(a) * radius));
               paint.dust(at, i % 3 == 0 ? this.settings.secondary() : this.settings.primary(), this.settings.accent(), 0.65F);
            }
         }

         if (this.settings.stardust()) {
            paint.particle(Particle.END_ROD, center, 4, 1.8, 0.015);
         }

         if (progress > 0.5 && progress < 0.75 && tick % 8 == 0) {
            paint.particle(Particle.FIREWORK, center, 8, 1.4, 0.015);
         }

         if (tick % 10 == 0) {
            player.sendActionBar(text(this.settings.actionbar(), player));
         }
      }
   }

   Mannequin createDiver(Player player, Location at, boolean packed) {
      Mannequin body = this.assets.create(at, Mannequin.class, player.getUniqueId());

      try {
         body.setProfile(ResolvableProfile.resolvableProfile(player.getPlayerProfile()));
         body.setSkinParts((SkinParts)player.getClientOption(ClientOption.SKIN_PARTS));
         body.setMainHand(player.getMainHand());
         body.setDescription(null);
         body.setImmovable(true);
         body.setAI(false);
         body.setCollidable(false);
         body.setCanPickupItems(false);
         ItemStack wings = new ItemStack(Material.ELYTRA);
         ItemMeta meta = wings.getItemMeta();
         meta.setEnchantmentGlintOverride(true);
         if(packed){var eq=meta.getEquippable();eq.setSlot(org.bukkit.inventory.EquipmentSlot.CHEST);eq.setModel(new org.bukkit.NamespacedKey("poldersmp","wings"));meta.setEquippable(eq);}
         wings.setItemMeta(meta);
         body.getEquipment().setChestplate(wings);
         body.setGlowing(true);
         body.setGliding(true);
         body.setPose(Pose.FALL_FLYING, true);
         this.assets.show(player, body);
         return body;
      } catch (RuntimeException var6) {
         this.assets.remove(body);
         throw var6;
      }
   }

   void dive(Player player, Location at, int frame, boolean particles, double seconds) {
      if (particles && frame % 2 == 0) {
         ArrivalRenderer.Paint paint = new ArrivalRenderer.Paint(List.of(player));
         CameraPath.Point point = new CameraPath.Point(at.getX(), at.getY(), at.getZ(), at.getYaw(), at.getPitch());

         for (ArrivalGeometry.Vec v : FlightEffects.wings(point, seconds, Math.clamp((long)(this.settings.samples() / 2), 8, 20))) {
            paint.dust(new Location(at.getWorld(), v.x(), v.y(), v.z()), this.settings.secondary(), this.settings.primary(), 0.65F);
         }

         paint.particle(Particle.END_ROD, at.clone().add(0.0, 0.6, 0.0), 5, 0.3, 0.025);
         paint.particle(Particle.FIREWORK, at.clone().add(0.0, 0.5, 0.0), 5, 0.45, 0.02);
         paint.particle(Particle.TOTEM_OF_UNDYING, at.clone().add(0.0, 0.5, 0.0), 3, 0.25, 0.02);
      }
   }

   ArrivalRenderer.Landing land(
      Player player, Location at, boolean particles, boolean sounds, ItemDisplay camera, Predicate<Location> safeCamera, Mannequin incoming, RelicScene relic
   ) {
      return new ArrivalRenderer.Landing(player, at.clone(), particles, sounds, camera, safeCamera, incoming, relic);
   }

   final class Landing implements AutoCloseable {
      private final Player player;
      private final Location anchor;
      private final boolean particles;
      private final boolean sounds;
      private final ArrivalTimeline timeline;
      private final ItemDisplay camera;
      private final Predicate<Location> safeCamera;
      private Mannequin body;
      private final RelicScene relic;
      private final List<Display> debris = new ArrayList<>();
      private final Set<Entity> privatePacked = new HashSet<>();
      private final Set<Entity> sigils = new HashSet<>();
      private boolean impacted;
      private final double duration;
      private final long started = System.nanoTime();
      private final List<Entity> entities = new ArrayList<>();
      private final Set<UUID> shown = new HashSet<>();
      private boolean closed;
      private int frame;

      Landing(
         Player player,
         Location anchor,
         boolean particles,
         boolean sounds,
         ItemDisplay camera,
         Predicate<Location> safeCamera,
         Mannequin incoming,
         RelicScene relic
      ) {
         this.relic = relic;
         this.body = incoming;
         this.player = player;
         this.anchor = anchor;
         this.particles = particles;
         this.sounds = sounds;
         this.camera = camera;
         this.safeCamera = safeCamera;
         this.duration = camera != null ? ArrivalRenderer.this.settings.hero().duration() : ArrivalRenderer.this.settings.duration();
         this.timeline = new ArrivalTimeline(this.duration, camera != null);

         try {
            if (camera != null) {
               this.createHero();
            }

            if (ArrivalRenderer.this.settings.enabled() && ArrivalRenderer.this.settings.items()) {
               for (int i = 0; i < 4; i++) {
                  ItemDisplay display = ArrivalRenderer.this.assets.create(anchor.clone().add(0.0, 1.0, 0.0), ItemDisplay.class, player.getUniqueId());
                  this.entities.add(display);
                  if (packed()) {
                     display.setItemStack(packedItem(i % 2 == 0 ? "relic" : "crown"));
                     display.setItemDisplayTransform(ItemDisplayTransform.NONE);
                     display.setBrightness(new Display.Brightness(15, 15));
                     this.privatePacked.add(display);
                  } else {
                     display.setItemStack(new ItemStack(i % 2 == 0 ? Material.TOTEM_OF_UNDYING : ArrivalRenderer.this.settings.crystal()));
                     display.setItemDisplayTransform(ItemDisplayTransform.FIXED);
                  }
                  display.setInterpolationDuration(2);
                  display.setTeleportDuration(2);
                  display.setViewRange(0.5F);
                  display.setShadowRadius(0.0F);
                  display.setGlowing(!packed());
                  display.setGlowColorOverride(i % 2 == 0 ? ArrivalRenderer.this.settings.secondary() : ArrivalRenderer.this.settings.primary());
               }
            }

            if (ArrivalRenderer.this.settings.enabled() && ArrivalRenderer.this.settings.runes()) {
               for (int i = 0; i < 2; i++) {
                  if (packed()) {
                     ItemDisplay rune = ArrivalRenderer.this.assets.create(anchor.clone().add(0, 1, 0), ItemDisplay.class, player.getUniqueId());
                     this.entities.add(rune);
                     this.privatePacked.add(rune);
                     this.sigils.add(rune);
                     rune.setItemStack(packedItem("sigil"));
                     rune.setItemDisplayTransform(ItemDisplayTransform.NONE);
                     rune.setBrightness(new Display.Brightness(15, 15));
                     rune.setInterpolationDuration(2);
                     rune.setTeleportDuration(2);
                     rune.setViewRange(.375f);
                     continue;
                  }
                  TextDisplay rune = ArrivalRenderer.this.assets.create(anchor.clone().add(0.0, 1.0, 0.0), TextDisplay.class, player.getUniqueId());
                  this.entities.add(rune);
                  rune.text(Component.text("✦ ◇ ✦", TextColor.color(ArrivalRenderer.this.settings.accent().asRGB())).decorate(TextDecoration.BOLD));
                  rune.setBillboard(Billboard.CENTER);
                  rune.setDefaultBackground(false);
                  rune.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                  rune.setShadowed(true);
                  rune.setTeleportDuration(2);
                  rune.setViewRange(0.375F);
               }
            }

            this.syncViewers();
         } catch (RuntimeException var12) {
            this.close();
            throw var12;
         }
      }

      private boolean packed() { return this.relic != null && this.relic.packed(); }

      private ItemStack packedItem(String model) {
         ItemStack item = new ItemStack(Material.PAPER);
         ItemMeta meta = item.getItemMeta();
         meta.setItemModel(new NamespacedKey("poldersmp", model));
         item.setItemMeta(meta);
         return item;
      }

      private void createHero() {
         if (this.body == null) {
            this.body = ArrivalRenderer.this.assets.create(this.anchor.clone(), Mannequin.class, this.player.getUniqueId());
         }

         this.body.setGliding(false);
         this.body.setGlowing(false);
         this.body.setPose(Pose.STANDING, true);
         this.body.teleport(this.anchor);
         this.body.setBodyYaw(this.anchor.getYaw());
         this.entities.add(this.body);
         this.body.setProfile(ResolvableProfile.resolvableProfile(this.player.getPlayerProfile()));
         this.body.setSkinParts((SkinParts)this.player.getClientOption(ClientOption.SKIN_PARTS));
         this.body.setMainHand(this.player.getMainHand());
         this.body.setDescription(null);
         this.body.setCustomNameVisible(false);
         this.body.setImmovable(true);
         this.body.setAI(false);
         this.body.setCollidable(false);
         this.body.setCanPickupItems(false);

         for (EquipmentSlot slot : new EquipmentSlot[]{
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND
         }) {
            ItemStack item = this.player.getEquipment().getItem(slot);
            this.body.getEquipment().setItem(slot, item == null ? null : item.clone());
         }

         for (int i = 0; i < ArrivalRenderer.this.settings.hero().fragments(); i++) {
            HeroMotion.Fragment motion = HeroMotion.fragment(i, ArrivalRenderer.this.settings.hero().fragments(), 0.0);
            Location sample = this.anchor.clone().add(motion.x(), -1.0, motion.z());
            if (sample.getWorld().isChunkLoaded(sample.getBlockX() >> 4, sample.getBlockZ() >> 4) && sample.getWorld().getWorldBorder().isInside(sample)) {
               Block block = sample.getBlock();
               if (block.getType().isSolid() && !(block.getState() instanceof TileState)) {
                  Display fragment;
                  if (packed()) {
                     ItemDisplay custom = ArrivalRenderer.this.assets.create(this.anchor.clone(), ItemDisplay.class, this.player.getUniqueId());
                     custom.setItemStack(packedItem("fragment"));
                     custom.setItemDisplayTransform(ItemDisplayTransform.NONE);
                     custom.setBrightness(new Display.Brightness(15, 15));
                     fragment = custom;
                     this.privatePacked.add(fragment);
                  } else {
                     BlockDisplay nativeBlock = ArrivalRenderer.this.assets.create(this.anchor.clone(), BlockDisplay.class, this.player.getUniqueId());
                     nativeBlock.setBlock(block.getBlockData().clone());
                     fragment = nativeBlock;
                  }
                  this.entities.add(fragment);
                  this.debris.add(fragment);
                  fragment.setTeleportDuration(2);
                  fragment.setInterpolationDuration(2);
                  fragment.setShadowRadius(0.0F);
                  fragment.setViewRange(0.5F);
                  this.moveFragment(fragment, motion);
               }
            }
         }
      }

      private void moveFragment(Display fragment, HeroMotion.Fragment motion) {
         fragment.teleport(this.anchor.clone().add(motion.x(), motion.y(), motion.z()));
         float scale = motion.scale();
         fragment.setInterpolationDelay(0);
         fragment.setTransformation(
            new Transformation(
               fragment instanceof ItemDisplay ? new Vector3f() : new Vector3f(-scale / 2.0F, -scale / 2.0F, -scale / 2.0F),
               new Quaternionf().rotateXYZ((float)motion.angle(), (float)motion.angle() * 0.7F, 0.3F),
               new Vector3f(scale),
               new Quaternionf()
            )
         );
      }

      private void hero(double t, double seconds, ArrivalRenderer.Paint paint) {
         if (this.camera != null) {
            if (this.camera.isValid()
               && this.body.isValid()
               && this.player.getGameMode() == GameMode.SPECTATOR
               && this.player.getSpectatorTarget() == this.camera) {
               CameraPath.Point anchorPoint = new CameraPath.Point(
                  this.anchor.getX(), this.anchor.getY(), this.anchor.getZ(), this.anchor.getYaw(), this.anchor.getPitch()
               );
               CameraPath.Point point = ArrivalRenderer.this.settings.hero().dive()
                  ? SkyFlight.landingCamera(anchorPoint, t, ArrivalRenderer.this.settings.hero().shake(), seconds)
                  : HeroMotion.front(anchorPoint, t, ArrivalRenderer.this.settings.hero().shake(), seconds);
               Location eye = new Location(this.anchor.getWorld(), point.x(), point.y() + 1.62, point.z(), point.yaw(), point.pitch());
               if (this.safeCamera.test(eye) && this.camera.teleport(eye)) {
                  if (this.relic != null) {
                     this.relic.landing(point, seconds, t);
                  }

                  this.body.setPose(seconds > 0.05 && seconds < 0.65 ? Pose.SNEAKING : Pose.STANDING, true);
                  this.body.setBodyYaw(this.anchor.getYaw());
                  if (!this.body.teleport(this.anchor.clone())) {
                     throw new IllegalStateException("Hero body movement refused");
                  } else {
                     for (int i = 0; i < this.debris.size(); i++) {
                        if (!this.debris.get(i).isValid()) {
                           throw new IllegalStateException("Hero fragment removed");
                        }

                        this.moveFragment(this.debris.get(i), HeroMotion.fragment(i, this.debris.size(), t));
                     }

                     if (!this.impacted && seconds >= 0.0) {
                        this.impacted = true;
                        if (this.sounds) {
                           this.player.playSound(eye, Sound.ENTITY_GENERIC_EXPLODE, ArrivalRenderer.this.settings.volume() * 0.45F, 0.65F);
                           this.player.playSound(eye, Sound.BLOCK_AMETHYST_BLOCK_CHIME, ArrivalRenderer.this.settings.volume(), 0.8F);
                           this.player.playSound(eye, Sound.BLOCK_DEEPSLATE_BREAK, ArrivalRenderer.this.settings.volume() * 0.7F, 0.6F);
                        }

                        if (this.particles) {
                           paint.particle(Particle.CLOUD, this.anchor.clone().add(0.0, 0.15, 0.0), 40, 0.65, 0.045);
                           paint.particle(Particle.FIREWORK, this.anchor.clone().add(0.0, 0.45, 0.0), 35, 0.6, 0.08);
                           paint.particle(Particle.TOTEM_OF_UNDYING, this.anchor.clone().add(0.0, 0.5, 0.0), 60, 0.65, 0.07);
                        }
                     }
                  }
               } else {
                  throw new IllegalStateException("Hero camera obstructed");
               }
            } else {
               throw new IllegalStateException("Hero camera detached");
            }
         }
      }

      private List<Player> viewers() {
         List<Player> list = new ArrayList<>();
         list.add(this.player);
         if (ArrivalRenderer.this.settings.nearby()) {
            this.anchor
               .getWorld()
               .getNearbyPlayers(this.anchor, ArrivalRenderer.this.settings.viewerRadius())
               .stream()
               .filter(p -> !p.equals(this.player) && p.isOnline() && p.canSee(this.player))
               .sorted(Comparator.comparingDouble(p -> p.getLocation().distanceSquared(this.anchor)))
               .limit(ArrivalRenderer.this.settings.viewers())
               .forEach(list::add);
         }

         return List.copyOf(list);
      }

      private void syncViewers() {
         Set<UUID> now = new HashSet<>();

         for (Player viewer : this.viewers()) {
            now.add(viewer.getUniqueId());
            if (this.shown.add(viewer.getUniqueId())) {
               this.entities.forEach(e -> { if (this.privatePacked.contains(e) && !viewer.equals(this.player)) return; if(e == this.body && viewer.equals(this.player) && this.relic != null && this.relic.rigged()) ArrivalRenderer.this.assets.hide(viewer,e); else ArrivalRenderer.this.assets.show(viewer,e); });
            }
         }

         for (UUID id : new HashSet<>(this.shown)) {
            if (!now.contains(id)) {
               Player old = Bukkit.getPlayer(id);
               if (old != null) {
                  this.entities.forEach(e -> ArrivalRenderer.this.assets.hide(old, e));
               }

               this.shown.remove(id);
            }
         }
      }

      boolean tick() {
         if (this.closed) {
            return true;
         } else {
            this.frame++;
            double seconds = (System.nanoTime() - this.started) / 1.0E9;
            List<ArrivalTimeline.Cue> cues = this.timeline.advance(seconds);
            double t = this.timeline.progress();
            if (this.frame % 5 == 1) {
               this.syncViewers();
            }

            ArrivalRenderer.Paint paint = ArrivalRenderer.this.new Paint(this.viewers());
            this.hero(t, seconds, paint);

            for (ArrivalTimeline.Cue cue : cues) {
               this.cue(cue, paint);
            }

            if (this.camera != null) {
               t = t < 0.82 ? t * 0.58 / 0.82 : 0.58 + (t - 0.82) * 0.42 / 0.18;
            }

            double envelope = t < 0.58 ? 0.8 + t : Math.max(0.0, (1.0 - t) / 0.42);
            int index = 0;

            for (Entity entity : this.entities) {
               if (entity.isValid() && !(entity instanceof Mannequin) && !(entity instanceof BlockDisplay) && !this.debris.contains(entity)) {
                  double angle = seconds * 1.9 + index * Math.PI / 2.0;
                  double radius = entity instanceof TextDisplay || this.sigils.contains(entity) ? 2.1 : 1.4;
                  if (t > 0.38 && t < 0.58) {
                     radius *= 1.0 - (t - 0.38) / 0.2 * 0.7;
                  }

                  if (t >= 0.58) {
                     radius *= 0.5 + (t - 0.58) * 3.0;
                  }

                  double y = entity instanceof TextDisplay || this.sigils.contains(entity) ? 1.35 + Math.sin(seconds * 1.6 + index) * 0.25 : 1.05 + Math.sin(seconds * 2.0 + index) * 0.35;
                  Location pos = this.anchor.clone().add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
                  pos.setYaw((float)(-Math.toDegrees(angle) + 90.0));
                  pos.setPitch(0.0F);
                  entity.teleport(pos);
                  float scale = (float)(Math.min(0.8, envelope * 0.65) * HeroMotion.smooth((seconds - 0.55 - index * 0.09) / 0.45));
                  if (entity instanceof ItemDisplay display) {
                     display.setInterpolationDelay(0);
                     display.setTransformation(
                        new Transformation(
                           new Vector3f(),
                           new Quaternionf().rotateY((float)angle).rotateZ((float)Math.sin(seconds * 1.8) * 0.18F),
                           new Vector3f(scale),
                           new Quaternionf()
                        )
                     );
                  }

                  index++;
               }
            }

            if (this.particles && this.frame % 2 == 0) {
               int n = ArrivalRenderer.this.settings.samples();
               if (this.camera != null && seconds >= 0.0 && seconds < 1.3) {
                  double wave = seconds / 1.3;

                  for (int ring = 0; ring < 2; ring++) {
                     double phase = Math.max(0.0, wave - ring * 0.16);
                     if (!(phase <= 0.0)) {
                        for (ArrivalGeometry.Vec v : ArrivalGeometry.ring(0.4 + phase * 3.2, 0.1 + ring * 0.12, n, seconds * 0.7)) {
                           paint.dust(
                              this.anchor.clone().add(v.x(), v.y(), v.z()),
                              ArrivalRenderer.this.settings.secondary(),
                              ArrivalRenderer.this.settings.accent(),
                              1.1F
                           );
                        }
                     }
                  }
               }

               if (this.camera != null && seconds > 1.25 && this.timeline.progress() < 0.88) {
                  for (int direction : new int[]{-1, 1}) {
                     for (ArrivalGeometry.Vec v : ArrivalGeometry.halo(seconds, Math.max(8, n / 2), direction)) {
                        paint.dust(
                           this.anchor.clone().add(v.x(), v.y(), v.z()),
                           direction > 0 ? ArrivalRenderer.this.settings.secondary() : ArrivalRenderer.this.settings.primary(),
                           ArrivalRenderer.this.settings.accent(),
                           0.8F
                        );
                     }
                  }
               }

               double radiusx = t < 0.58 ? 1.35 + Math.sin(seconds * 1.6) * 0.1 : 0.5 + (t - 0.58) * 6.0;

               for (ArrivalGeometry.Vec v : ArrivalGeometry.ring(radiusx, 0.08, n, seconds * 0.5)) {
                  paint.dust(
                     this.anchor.clone().add(v.x(), v.y(), v.z()), ArrivalRenderer.this.settings.primary(), ArrivalRenderer.this.settings.secondary(), 0.9F
                  );
               }

               for (int strand = 0; strand < 2; strand++) {
                  for (int i = 0; i < Math.max(6, n / 2); i++) {
                     double a = seconds * 2.4 + i * 0.45 + strand * Math.PI;
                     double height = (i * 0.24 + seconds * 0.7) % 3.1;
                     if (!(height > 3.1 * HeroMotion.smooth((seconds - 0.55) / 1.1))) {
                        double r = 1.05 + height * 0.18;
                        paint.dust(
                           this.anchor.clone().add(Math.cos(a) * r, height, Math.sin(a) * r),
                           strand == 0 ? ArrivalRenderer.this.settings.secondary() : ArrivalRenderer.this.settings.primary(),
                           ArrivalRenderer.this.settings.accent(),
                           0.7F
                        );
                     }
                  }
               }

               if (t >= 0.58 && t < 0.9) {
                  for (ArrivalGeometry.Vec v : ArrivalGeometry.ring(0.5 + (t - 0.58) * 8.0, 0.2, Math.max(12, n - 4), -seconds * 0.8)) {
                     paint.dust(
                        this.anchor.clone().add(v.x(), v.y(), v.z()), ArrivalRenderer.this.settings.accent(), ArrivalRenderer.this.settings.primary(), 0.8F
                     );
                  }
               }
            }

            if (this.frame % 10 == 0) {
               this.player.sendActionBar(ArrivalRenderer.text(ArrivalRenderer.this.settings.subtitle(), this.player));
            }

            return this.timeline.complete();
         }
      }

      private void cue(ArrivalTimeline.Cue cue, ArrivalRenderer.Paint paint) {
         switch (cue) {
            case AWAKEN:
               if (this.sounds) {
                  this.player.playSound(this.anchor, Sound.BLOCK_BEACON_ACTIVATE, ArrivalRenderer.this.settings.volume() * 0.7F, 0.7F);
               }

               if (this.particles) {
                  paint.particle(Particle.ENCHANT, this.anchor.clone().add(0.0, 1.0, 0.0), 20, 0.8, 0.08);
               }
               break;
            case ORBIT:
               if (this.sounds) {
                  this.player.playSound(this.anchor, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, ArrivalRenderer.this.settings.volume(), 1.3F);
               }
               break;
            case CONVERGE:
               if (this.sounds) {
                  this.player.playSound(this.anchor, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, ArrivalRenderer.this.settings.volume() * 0.6F, 1.6F);
               }

               if (this.particles) {
                  paint.particle(Particle.ELECTRIC_SPARK, this.anchor.clone().add(0.0, 1.2, 0.0), 24, 0.6, 0.07);
               }
               break;
            case TOTEM:
               if (this.sounds) {
                  this.player.playSound(this.anchor, Sound.BLOCK_CONDUIT_ACTIVATE, ArrivalRenderer.this.settings.volume() * 0.55F, 1.3F);
               }

               if (ArrivalRenderer.this.settings.overlay() && this.sounds && this.particles) {
                  this.player.playEffect(EntityEffect.PROTECTED_FROM_DEATH);
               } else if (this.sounds) {
                  this.player.playSound(this.anchor, Sound.ITEM_TOTEM_USE, ArrivalRenderer.this.settings.volume(), 1.1F);
               }

               if (this.particles && ArrivalRenderer.this.settings.burst() > 0) {
                  paint.particle(Particle.TOTEM_OF_UNDYING, this.anchor.clone().add(0.0, 1.0, 0.0), ArrivalRenderer.this.settings.burst(), 0.75, 0.12);
                  paint.particle(Particle.FIREWORK, this.anchor.clone().add(0.0, 1.0, 0.0), 24, 0.4, 0.1);
                  paint.particle(Particle.END_ROD, this.anchor.clone().add(0.0, 1.0, 0.0), 35, 0.6, 0.12);
                  paint.particle(Particle.ELECTRIC_SPARK, this.anchor.clone().add(0.0, 1.3, 0.0), 36, 0.65, 0.08);
               }

               if(this.relic == null || !this.relic.packed() || !ArrivalRenderer.this.settings.sculpture().banners()) this.player
                  .showTitle(
                     Title.title(
                        ArrivalRenderer.text(ArrivalRenderer.this.settings.title(), this.player),
                        ArrivalRenderer.text(ArrivalRenderer.this.settings.subtitle(), this.player),
                        Times.times(
                           Duration.ofMillis(100L), Duration.ofMillis(Math.max(100L, (long)((this.duration * 0.42 - 0.4) * 1000.0))), Duration.ofMillis(300L)
                        )
                     )
                  );
               break;
            case AFTERGLOW:
               if (this.sounds) {
                  this.player.playSound(this.anchor, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, ArrivalRenderer.this.settings.volume() * 0.6F, 1.4F);
               }

               if (this.particles) {
                  paint.particle(Particle.WAX_ON, this.anchor.clone().add(0.0, 0.8, 0.0), 12, 0.8, 0.01);
               }
         }
      }

      @Override
      public void close() {
         if (!this.closed) {
            this.closed = true;

            for (Entity entity : this.entities) {
               ArrivalRenderer.this.assets.remove(entity);
            }

            this.entities.clear();
            this.debris.clear();
            this.privatePacked.clear();
            this.sigils.clear();
            this.shown.clear();
         }
      }
   }

   private final class Paint {
      final List<Player> viewers;
      int left;

      Paint(List<Player> viewers) {
         this.viewers = viewers;
         this.left = Math.min(
            ArrivalRenderer.this.settings.perSession(),
            Math.max(8, ArrivalRenderer.this.budget.remainingPackets() / Math.max(1, ArrivalRenderer.this.remainingSessions--))
         );
      }

      void particle(Particle type, Location at, int count, double spread, double speed) {
         if (at.getWorld().getWorldBorder().isInside(at)) {
            for (Player viewer : this.viewers) {
               if (this.left > 0 && ArrivalRenderer.this.budget.take(Math.max(1, count))) {
                  this.left--;
                  viewer.spawnParticle(type, at, count, spread, spread, spread, speed);
               }
            }
         }
      }

      void dust(Location at, Color from, Color to, float size) {
         if (at.getWorld().getWorldBorder().isInside(at)) {
            DustTransition data = new DustTransition(from, to, size);

            for (Player viewer : this.viewers) {
               if (this.left > 0 && ArrivalRenderer.this.budget.take(1)) {
                  this.left--;
                  viewer.spawnParticle(Particle.DUST_COLOR_TRANSITION, at, 1, 0.0, 0.0, 0.0, 0.0, data);
               }
            }
         }
      }
   }
}
