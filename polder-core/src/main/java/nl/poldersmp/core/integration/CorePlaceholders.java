package nl.poldersmp.core.integration;

import java.util.UUID;
import java.util.function.Function;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.java.JavaPlugin;

/** Add to the existing TAB/LuckTAB format; never replace staff ranks or stored prefixes. */
public final class CorePlaceholders extends PlaceholderExpansion {
  private final JavaPlugin plugin;
  private final Function<UUID, String> king;

  public CorePlaceholders(JavaPlugin plugin, Function<UUID, String> king) {
    this.plugin = plugin;
    this.king = king;
  }

  @Override
  public String getIdentifier() {
    return "poldercore";
  }

  @Override
  public String getAuthor() {
    return "PolderSMP";
  }

  @Override
  public String getVersion() {
    return plugin.getPluginMeta().getVersion();
  }

  @Override
  public boolean persist() {
    return true;
  }

  @Override
  public String onRequest(OfflinePlayer player, String key) {
    if (!key.equalsIgnoreCase("king_prefix")) return null;
    return player == null ? "" : king.apply(player.getUniqueId());
  }
}
