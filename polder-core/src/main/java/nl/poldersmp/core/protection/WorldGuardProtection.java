package nl.poldersmp.core.protection;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import java.util.Set;
import nl.poldersmp.core.gameplay.AbilityGuard;
import nl.poldersmp.core.loot.VaultProtection;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.util.BoundingBox;

/** Server-thread WorldGuard 7 integration. Unknown/unloaded protection fails closed. */
public final class WorldGuardProtection implements AbilityGuard, VaultProtection {
  @Override
  public Set<String> protectionPlugins() {
    return Set.of("WorldGuard");
  }

  private RegionManager manager(World world) {
    if (!Bukkit.getPluginManager().isPluginEnabled("WorldGuard")) return null;
    return WorldGuard.getInstance()
        .getPlatform()
        .getRegionContainer()
        .get(BukkitAdapter.adapt(world));
  }

  @Override
  public boolean allowMovement(Player player, Location from, Location to) {
    if (from.getWorld() != to.getWorld() || manager(to.getWorld()) == null) return false;
    var query = WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
    var local = WorldGuardPlugin.inst().wrapPlayer(player);
    return query.testState(BukkitAdapter.adapt(from), local, Flags.ENTRY)
        && query.testState(BukkitAdapter.adapt(to), local, Flags.ENTRY);
  }

  @Override
  public boolean allowDamage(Player player, LivingEntity target) {
    if (player.getWorld() != target.getWorld() || manager(target.getWorld()) == null) return false;
    var query = WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
    var local = WorldGuardPlugin.inst().wrapPlayer(player);
    if (target instanceof Player)
      return query.testState(BukkitAdapter.adapt(player.getLocation()), local, Flags.PVP)
          && query.testState(BukkitAdapter.adapt(target.getLocation()), local, Flags.PVP);
    return !(target instanceof Animals)
        || query.testState(BukkitAdapter.adapt(target.getLocation()), local, Flags.DAMAGE_ANIMALS);
  }

  @Override
  public boolean wilderness(World world, BoundingBox footprint) {
    RegionManager manager = manager(world);
    if (manager == null) return false;
    // A global region also counts as protected; an operator must deliberately provide wilderness.
    if (manager.getRegion("__global__") != null) return false;
    var region =
        new ProtectedCuboidRegion(
            "__poldersmp_footprint",
            BlockVector3.at(
                Math.floor(footprint.getMinX()),
                Math.floor(footprint.getMinY()),
                Math.floor(footprint.getMinZ())),
            BlockVector3.at(
                Math.ceil(footprint.getMaxX()),
                Math.ceil(footprint.getMaxY()),
                Math.ceil(footprint.getMaxZ())));
    return manager.getApplicableRegions(region).size() == 0;
  }

  @Override
  public boolean canClaim(Player p, Location location) {
    return wilderness(
        location.getWorld(),
        new BoundingBox(
            location.getBlockX(),
            location.getBlockY(),
            location.getBlockZ(),
            location.getBlockX() + 1,
            location.getBlockY() + 1,
            location.getBlockZ() + 1));
  }
}
