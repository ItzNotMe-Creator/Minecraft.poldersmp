package nl.poldersmp.cinematics;

import java.time.Duration;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.NamespacedKey;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.key.Key;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.title.Title;
import net.kyori.adventure.title.Title.Times;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Display.Billboard;
import org.bukkit.entity.Display.Brightness;
import org.bukkit.entity.TextDisplay.TextAlignment;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class RelicScene implements AutoCloseable {
   private final VisualAssets assets;
   private final ShowSettings settings;
   private final Player player;
   private final Location anchor;
   private final Location gate;
   private final Runnable release;
   private final boolean sounds;
   private final boolean packed;
   private final HeroRig rig;
   private boolean launchCue, impactCue, revealCue;
   boolean packed(){return packed;}
   boolean rigged(){return rig!=null;}
   private final List<Display> pieces = new ArrayList<>();
   private final List<TextDisplay> banners = new ArrayList<>();
   private boolean landed;
   private boolean closed;
   private boolean gateSound;
   private int frames;
   private int lastFlap = -1;
   private int lastChime = -1;

   RelicScene(VisualAssets assets, ShowSettings settings, Player player, Location anchor, CameraPath.Point gate, boolean sounds, boolean packed, boolean customHero, Runnable release) {
      this.assets = assets;
      this.settings = settings;
      this.player = player;
      this.anchor = anchor.clone();
      this.sounds = sounds;
      this.packed=packed;this.rig=packed&&customHero?new HeroRig(assets,player,anchor):null;
      this.release = release;
      this.gate = new Location(anchor.getWorld(), gate.x(), gate.y() + 0.7, gate.z(), gate.yaw(), gate.pitch());
   }

   private Display block(String name) {
      Display d;
      if(packed){ItemDisplay item=assets.create(anchor,ItemDisplay.class,player.getUniqueId());
        ItemStack stack=new ItemStack(Material.PAPER);var meta=stack.getItemMeta();meta.setItemModel(new NamespacedKey("poldersmp",name));stack.setItemMeta(meta);
        item.setItemStack(stack);item.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);d=item;
      } else d=assets.create(anchor,BlockDisplay.class,player.getUniqueId());
      this.pieces.add(d);
      d.setTeleportDuration(this.settings.sculpture().updateTicks());
      d.setInterpolationDuration(this.settings.sculpture().updateTicks());
      d.setBrightness(new Brightness(15, 15));
      d.setShadowRadius(0.0F);
      d.setViewRange(1.0F);
      return d;
   }

   private void draw(List<RelicGeometry.Part> model, Location origin, int offset, boolean pitched, String name) {
      double yaw = Math.toRadians(origin.getYaw());
      double pitch = pitched ? Math.toRadians(origin.getPitch()) : 0.0;
      Quaternionf base = new Quaternionf().rotateY((float)(-yaw)).rotateX((float)pitch);

      for (int i = 0; i < model.size(); i++) {
         while (this.pieces.size() <= offset + i) {
            this.block(name.equals("landing")?(i<24?"fan":i<32?"crown":"ring"):name);
         }

         RelicGeometry.Part part = model.get(i);
         Display display = this.pieces.get(offset + i);
         if (!display.isValid()) {
            throw new IllegalStateException("Relic display removed");
         }

         Vector3f pos = base.transform(new Vector3f((float)part.x(), (float)part.y(), (float)part.z()));
         Location at = origin.clone().add(pos.x, pos.y, pos.z());
         at.setYaw(0.0F);
         at.setPitch(0.0F);
         if (at.getWorld().getWorldBorder().isInside(at) && at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) {
            Material material = switch (part.material()) {
               case 1 -> Material.AMETHYST_BLOCK;
               case 2 -> Material.GOLD_BLOCK;
               default -> Material.DARK_PRISMARINE;
            };
            if (display instanceof BlockDisplay b && b.getBlock().getMaterial() != material) {
               b.setBlock(material.createBlockData());
            }

            if (!display.teleport(at)) {
               throw new IllegalStateException("Relic teleport refused");
            }

            Quaternionf rotation = new Quaternionf(base).rotateXYZ(part.pitch(), part.yaw(), part.roll());
            Vector3f scale = new Vector3f(Math.max(0.001F, part.sx()), Math.max(0.001F, part.sy()), Math.max(0.001F, part.sz()));
            Vector3f center = packed?new Vector3f():rotation.transform(new Vector3f(scale).mul(-0.5F));
            display.setInterpolationDelay(0);
            display.setTransformation(new Transformation(center, rotation, scale, new Quaternionf()));
            this.assets.show(this.player, display);
         } else {
            this.assets.hide(this.player, display);
         }
      }
   }

   private void clearPieces() {
      this.pieces.forEach(this.assets::remove);
      this.pieces.clear();
   }

   void flight(CameraPath.Point body, CameraPath.Point eye, double seconds, double progress) {
      if (!this.closed && this.frames++ % this.settings.sculpture().updateTicks() == 0) {
         Location at = new Location(this.anchor.getWorld(), body.x(), body.y(), body.z(), body.yaw(), body.pitch());
         if(rig!=null){rig.flight(body,seconds,progress);double tuck=HeroMotion.smooth((progress-.86)/.14);at.add(0,.70+(.46-.70)*tuck,0);at.setPitch((float)((90+Math.clamp(body.pitch(),-80,80))*(1-tuck)));}
         if(!launchCue){launchCue=true;cue("launch");}
         this.draw(RelicGeometry.wings(seconds, progress), at, 0, true, "wing");
         this.draw(RelicGeometry.gate(progress), this.gate, 24, true, "gate");
         this.hud(eye, seconds, false);
         int flap = (int)(seconds / 1.2);
         if (this.sounds && flap != this.lastFlap) {
            this.lastFlap = flap;
            this.player.playSound(this.player.getLocation(), Sound.ENTITY_PHANTOM_FLAP, this.settings.volume() * 0.32F, 0.8F);
         }

         if (this.sounds && !this.gateSound && progress >= 0.34) {
            this.gateSound = true;cue("gate");
            this.player.playSound(this.player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_BREAK, this.settings.volume() * 0.65F, 0.7F);
         }
      }
   }

   void landing(CameraPath.Point eye, double seconds, double progress) {
      if (!this.closed) {
         if (!this.landed) {
            this.landed = true;
            this.clearPieces();
         }

         if (this.frames++ % this.settings.sculpture().updateTicks() == 0) {
            if(rig!=null)rig.landing(seconds,progress);
            if(!impactCue){impactCue=true;cue("impact");}
            if(!revealCue&&seconds>=2.15){revealCue=true;cue("reveal");}
            Location origin = this.anchor.clone();
            origin.setYaw(this.anchor.getYaw() + 180.0F);
            origin.setPitch(0.0F);
            this.draw(RelicGeometry.landing(seconds, progress), origin, 0, false, "landing");
            this.hud(eye, seconds, true);
            int chime = (int)(seconds * 4.0);
            if (this.sounds && seconds > 0.7 && seconds < 2.2 && chime != this.lastChime) {
               this.lastChime = chime;
               this.player.playSound(this.player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, this.settings.volume() * 0.4F, 1.0F + chime % 4 * 0.18F);
            }
         }
      }
   }

   private void hud(CameraPath.Point camera, double seconds, boolean landing) {
      if (this.settings.sculpture().banners()) {
         if(packed) {
           String word="POLDERSMP".substring(0,Math.clamp((int)(seconds*13)+1,1,9));
           Component line=landing&&seconds>2.15?Component.text("\uE001").font(Key.key("poldersmp:cinematic")):
             ArrivalRenderer.text(landing?"<gold><player></gold> <white>• YOUR LEGEND BEGINS</white>":"<gradient:#ffd166:#39efbe><bold>"+word+"</bold></gradient>",player);
           player.showTitle(Title.title(Component.text("\uE004").font(Key.key("poldersmp:cinematic")),line,Times.times(Duration.ZERO,Duration.ofMillis(300),Duration.ofMillis(150))));
           return;
         }
         Location eye = new Location(this.anchor.getWorld(), camera.x(), camera.y() + 1.62, camera.z(), camera.yaw(), camera.pitch());
         Vector forward = eye.getDirection();
         Vector right = new Vector(-forward.getZ(), 0.0, forward.getX()).normalize();
         Vector up = forward.clone().crossProduct(right).normalize();

         for (int i = 0; i < 2; i++) {
            while (this.banners.size() <= i) {
               TextDisplay d = this.assets.create(this.anchor, TextDisplay.class, this.player.getUniqueId());
               this.banners.add(d);
               d.setBillboard(Billboard.CENTER);
               d.setAlignment(TextAlignment.CENTER);
               d.setLineWidth(1200);
               d.setDefaultBackground(false);
               d.setBackgroundColor(Color.fromARGB(235, 8, 12, 16));
               d.setBrightness(new Brightness(15, 15));
               d.setShadowed(true);
               d.setTeleportDuration(1);
               d.setViewRange(1.0F);
               this.assets.show(this.player, d);
            }

            TextDisplay d = this.banners.get(i);
            double entrance = HeroMotion.smooth(seconds / 0.45);
            Location at = eye.clone().add(forward.clone().multiply(2.7)).add(up.clone().multiply((i == 0 ? 1.08 : -1.18) * (1.4 - 0.4 * entrance)));
            if (at.getWorld().getWorldBorder().isInside(at) && at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) {
               this.assets.show(this.player, d);
               d.teleport(at);
            } else {
               this.assets.hide(this.player, d);
            }

            d.text(ArrivalRenderer.text(i == 0 ? this.settings.sculpture().top() : this.settings.sculpture().bottom(), this.player));
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.58F), new Quaternionf()));
         }

         if (!landing && seconds < 1.7 || landing && seconds > 2.15 && seconds < 3.3) {
            double elapsed = landing ? seconds - 2.15 : seconds;
            String name = "POLDERSMP".substring(0, Math.clamp((long)((int)(elapsed * 13.0) + 1), 1, 9));
            this.player
               .showTitle(
                  Title.title(
                     ArrivalRenderer.text("<gradient:#ffd166:#39efbe><bold>" + name + "</bold></gradient>", this.player),
                     ArrivalRenderer.text(landing ? "<white><player></white> <gray>• Your legend begins</gray>" : "<gold>WELCOME TO</gold>", this.player),
                     Times.times(Duration.ZERO, Duration.ofMillis(220L), Duration.ofMillis(100L))
                  )
               );
         }
      }
   }

   private void cue(String name){if(packed&&sounds)player.playSound(player.getLocation(),"poldersmp:cinematic."+name,org.bukkit.SoundCategory.MASTER,settings.volume()*.8f,1);}
   @Override
   public void close() {
      if (!this.closed) {
         this.closed = true;
         if(rig!=null)rig.close();
         if(packed)for(String cue:List.of("launch","gate","impact","reveal"))player.stopSound("poldersmp:cinematic."+cue,org.bukkit.SoundCategory.MASTER);
         this.clearPieces();
         this.banners.forEach(this.assets::remove);
         this.banners.clear();
         this.release.run();
      }
   }
}
