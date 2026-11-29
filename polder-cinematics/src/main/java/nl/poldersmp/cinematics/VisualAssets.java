package nl.poldersmp.cinematics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

final class VisualAssets implements Listener {
   private final JavaPlugin plugin;
   private final NamespacedKey marker;
   private final Map<UUID, Entity> live = new HashMap<>();

   VisualAssets(JavaPlugin plugin) {
      this.plugin = plugin;
      this.marker = new NamespacedKey(plugin, "cinematic_visual");

      for (World world : Bukkit.getWorlds()) {
         for (Entity e : world.getEntities()) {
            if (this.marked(e)) {
               e.remove();
            }
         }
      }

      Bukkit.getPluginManager().registerEvents(this, plugin);
   }

   private boolean marked(Entity e) {
      return e.getPersistentDataContainer().has(this.marker);
   }

   <T extends Entity> T create(Location location, Class<T> type, UUID owner) {
      T entity = (T)location.getWorld().spawn(location, type, e -> {
         e.setPersistent(false);
         e.setInvulnerable(true);
         e.setSilent(true);
         e.setGravity(false);
         e.setVisibleByDefault(false);
         e.getPersistentDataContainer().set(this.marker, PersistentDataType.STRING, owner.toString());
      });
      this.live.put(entity.getUniqueId(), entity);
      return entity;
   }

   void show(Player player, Entity entity) {
      player.showEntity(this.plugin, entity);
   }

   void hide(Player player, Entity entity) {
      player.hideEntity(this.plugin, entity);
   }

   void remove(Entity entity) {
      if (entity != null && this.live.remove(entity.getUniqueId(), entity)) {
         entity.remove();
      }
   }

   void cleanup() {
      for (Entity entity : new ArrayList<>(this.live.values())) {
         this.remove(entity);
      }
   }

   int count() {
      return this.live.size();
   }

   @EventHandler
   public void chunk(ChunkLoadEvent event) {
      for (Entity entity : event.getChunk().getEntities()) {
         if (this.marked(entity) && this.live.get(entity.getUniqueId()) != entity) {
            entity.remove();
         }
      }
   }

   @EventHandler(priority = EventPriority.HIGHEST)
   public void death(EntityDeathEvent event) {
      if (this.marked(event.getEntity())) {
         event.getDrops().clear();
         event.setDroppedExp(0);
      }
   }

   @EventHandler(priority = EventPriority.HIGHEST)
   public void drop(EntityDropItemEvent event) {
      if (this.marked(event.getEntity())) {
         event.setCancelled(true);
      }
   }

   @EventHandler(priority = EventPriority.HIGHEST)
   public void interact(PlayerInteractEntityEvent event) {
      if (this.marked(event.getRightClicked())) {
         event.setCancelled(true);
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void damage(EntityDamageEvent event) {
      if (this.marked(event.getEntity())) {
         event.setCancelled(true);
      }
   }
}
