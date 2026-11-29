package nl.poldersmp.core.leaderboard;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.*;
import java.util.*;
import nl.poldersmp.common.Database;
import nl.poldersmp.core.config.CoreConfiguration;
import nl.poldersmp.core.gameplay.Discoveries;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StatisticsTest {
  @TempDir Path dir;

  private StatisticsStore open(Database db) {
    var s = new StatisticsStore(db, dir.resolve("armor.db"));
    s.migrate().join();
    return s;
  }

  @Test
  void profileMenuChecksInspectPermissionBeforeLoadingAnotherPlayersData() throws Exception {
    var statistics =
        org.mockito.Mockito.mock(Statistics.class, org.mockito.Mockito.CALLS_REAL_METHODS);
    var player = org.mockito.Mockito.mock(org.bukkit.entity.Player.class);
    org.mockito.Mockito.when(player.isOnline()).thenReturn(true);
    org.mockito.Mockito.when(player.getUniqueId()).thenReturn(UUID.randomUUID());
    org.mockito.Mockito.when(player.hasPermission("polder.statistics.inspect")).thenReturn(false);
    var messages = new org.bukkit.configuration.file.YamlConfiguration();
    messages.set("statistics-inspect-denied", "Profile access denied");
    var field = Statistics.class.getDeclaredField("messages");
    field.setAccessible(true);
    field.set(statistics, messages);
    var profile =
        Statistics.class.getDeclaredMethod(
            "profile", org.bukkit.command.CommandSender.class, UUID.class);
    profile.setAccessible(true);
    profile.invoke(statistics, player, UUID.randomUUID());
    org.mockito.Mockito.verify(player).sendMessage("Profile access denied");
    org.mockito.Mockito.verify(player, org.mockito.Mockito.never())
        .openInventory(org.mockito.ArgumentMatchers.any(org.bukkit.inventory.Inventory.class));
  }

  @Test
  void replayedKillAndRepeatedVictimCannotFarmStreakAndDeathResetsIt() {
    UUID killer = UUID.randomUUID(),
        victim = UUID.randomUUID(),
        other = UUID.randomUUID(),
        operation = UUID.randomUUID();
    try (var db = new Database(dir.resolve("polder.db"))) {
      var s = open(db);
      s.register(killer, "Hero").join();
      assertTrue(s.death(operation, victim, killer, 10_000, 5000).join());
      assertFalse(s.death(operation, victim, killer, 10_000, 5000).join());
      assertFalse(s.death(UUID.randomUUID(), victim, killer, 11_000, 5000).join());
      assertTrue(s.death(UUID.randomUUID(), other, killer, 12_000, 5000).join());
      assertEquals(2, s.profile(killer).join().streak());
      assertEquals(2, s.profile(victim).join().deaths());
      s.death(UUID.randomUUID(), killer, null, 13_000, 5000).join();
      assertEquals(0, s.profile(killer).join().streak());
      assertEquals(2, s.profile(killer).join().values().get(StatisticsStore.Metric.STREAK));
      assertFalse(s.death(UUID.randomUUID(), killer, killer, 14_000, 5000).join());
      assertEquals(2, s.profile(killer).join().values().get(StatisticsStore.Metric.KILLS));
    }
    try (var db = new Database(dir.resolve("polder.db"))) {
      var s = open(db);
      assertEquals("Hero", s.profile(killer).join().name());
      assertEquals(Optional.of(killer), s.resolve("hero").join());
    }
  }

  @Test
  void collectionCountsUniqueTypesAndReadsExistingArmorWithoutReplacingData() {
    UUID p = UUID.randomUUID();
    try (var db = new Database(dir.resolve("polder.db"));
        var armor = new Discoveries(dir.resolve("armor.db"))) {
      armor.initialize().join();
      armor.discover(p, "snout").join();
      armor.discover(p, "wild").join();
      var s = open(db);
      s.discover(p, Set.of("LIGHTNING_BLADE", "TITAN_HAMMER"), 10).join();
      s.discover(p, Set.of("LIGHTNING_BLADE"), 20).join();
      assertEquals(2, s.profile(p).join().values().get(StatisticsStore.Metric.WEAPONS));
      assertEquals(2, s.profile(p).join().values().get(StatisticsStore.Metric.ARMOR));
      assertEquals(Set.of("snout", "wild"), armor.collection(p).join());
      assertEquals(2, s.top(StatisticsStore.Metric.ARMOR, 0, 10).join().getFirst().value());
    }
  }

  @Test
  void disabledModulesDoNotBreakProfilesOrCreateArmorDatabase() {
    try (var db = new Database(dir.resolve("polder.db"))) {
      var s = open(db);
      assertTrue(
          s.profile(UUID.randomUUID()).join().values().values().stream().allMatch(v -> v == 0));
      for (var m : StatisticsStore.Metric.values()) assertTrue(s.top(m, 0, 10).join().isEmpty());
      assertFalse(Files.exists(dir.resolve("armor.db")));
    }
  }

  @Test
  void existingRewardRecordsFeedRankingsWithoutReplayingAwards() {
    UUID a = UUID.randomUUID(), b = UUID.randomUUID();
    try (var db = new Database(dir.resolve("polder.db"))) {
      var s = open(db);
      s.register(a, "Alpha").join();
      s.register(b, "Beta").join();
      db.submit(
              c -> {
                StatisticsStore.update(
                    c, "CREATE TABLE bounty_contributions(target TEXT,remaining INTEGER)");
                StatisticsStore.update(
                    c, "INSERT INTO bounty_contributions VALUES(?,300),(?,200),(?,50)", a, a, b);
                StatisticsStore.update(c, "CREATE TABLE world_events(claimed_by TEXT,status TEXT)");
                StatisticsStore.update(
                    c,
                    "INSERT INTO world_events VALUES(?,'CLEANUP'),(?,'FINISHED'),(?,'ACTIVE')",
                    a,
                    a,
                    a);
                StatisticsStore.update(c, "CREATE TABLE loot_vaults(claimed_by TEXT)");
                StatisticsStore.update(c, "INSERT INTO loot_vaults VALUES(?),(NULL)", a);
                StatisticsStore.update(c, "CREATE TABLE king_victories(player TEXT)");
                StatisticsStore.update(c, "INSERT INTO king_victories VALUES(?)", a);
                return null;
              })
          .join();
      assertEquals(500, s.profile(a).join().values().get(StatisticsStore.Metric.BOUNTY));
      assertEquals(2, s.profile(a).join().values().get(StatisticsStore.Metric.EVENTS));
      assertEquals(1, s.profile(a).join().values().get(StatisticsStore.Metric.VAULTS));
      assertEquals(1, s.profile(a).join().values().get(StatisticsStore.Metric.KING));
      assertEquals(b, s.top(StatisticsStore.Metric.BOUNTY, 1, 1).join().getFirst().player());
      assertTrue(s.top(StatisticsStore.Metric.BOUNTY, 2, 1).join().isEmpty());
    }
  }

  @Test
  void futureSchemaIsRejected() {
    try (var db = new Database(dir.resolve("polder.db"))) {
      open(db);
      db.submit(
              c -> {
                StatisticsStore.update(c, "INSERT INTO statistics_schema VALUES(2)");
                return null;
              })
          .join();
      assertThrows(Exception.class, () -> open(db));
    }
  }

  @Test
  void configurationDefaultsPreserveExistingSettingsAndRejectMalformedValues() throws Exception {
    Path f = dir.resolve("config.yml");
    String original = "statistics:\n  sounds: false\n";
    Files.writeString(f, original);
    try (var in = getClass().getResourceAsStream("/config.yml")) {
      var y = CoreConfiguration.load(f.toFile(), in);
      assertTrue(y.getBoolean("statistics.enabled"));
      assertFalse(y.getBoolean("statistics.sounds"));
    }
    assertEquals(original, Files.readString(f));
    Files.writeString(f, "statistics: {kill-farming-seconds: -1}");
    try (var in = getClass().getResourceAsStream("/config.yml")) {
      assertThrows(IllegalArgumentException.class, () -> CoreConfiguration.load(f.toFile(), in));
    }
  }
}
