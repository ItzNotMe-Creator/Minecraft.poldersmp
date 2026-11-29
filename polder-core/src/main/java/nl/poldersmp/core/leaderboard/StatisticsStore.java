package nl.poldersmp.core.leaderboard;

import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import nl.poldersmp.common.Database;

/** Reads existing reward records; never replays or changes an economy operation. */
public final class StatisticsStore {
  public enum Metric {
    KILLS(
        "Player kills", "statistics_players", "SELECT player,kills value FROM statistics_players"),
    STREAK(
        "Best kill streak",
        "statistics_players",
        "SELECT player,best value FROM statistics_players"),
    BOUNTY(
        "Active bounty",
        "bounty_contributions",
        "SELECT target player,SUM(remaining) value FROM bounty_contributions GROUP BY target"),
    EVENTS(
        "Event wins",
        "world_events",
        "SELECT claimed_by player,COUNT(*) value FROM world_events WHERE claimed_by IS NOT NULL AND"
            + " status IN ('CLEANUP','FINISHED') GROUP BY claimed_by"),
    VAULTS(
        "Vault discoveries",
        "loot_vaults",
        "SELECT claimed_by player,COUNT(*) value FROM loot_vaults WHERE claimed_by IS NOT NULL"
            + " GROUP BY claimed_by"),
    KING(
        "King victories",
        "king_victories",
        "SELECT player,COUNT(*) value FROM king_victories GROUP BY player"),
    WEAPONS(
        "Weapon collection",
        "statistics_weapons",
        "SELECT player,COUNT(*) value FROM statistics_weapons GROUP BY player"),
    ARMOR(
        "Armor trim collection",
        "discoveries",
        "SELECT player,COUNT(*) value FROM armor_data.discoveries GROUP BY player");
    public final String label;
    final String table, query;

    Metric(String label, String table, String query) {
      this.label = label;
      this.table = table;
      this.query = query;
    }
  }

  public record Row(UUID player, String name, long value) {}

  public record Profile(
      UUID player, String name, Map<Metric, Long> values, long deaths, long streak) {}

  private final Database db;
  private final Path armor;

  public StatisticsStore(Database db, Path armor) {
    this.db = db;
    this.armor = armor;
  }

  static int update(Connection c, String sql, Object... args) throws SQLException {
    try (var p = c.prepareStatement(sql)) {
      bind(p, args);
      return p.executeUpdate();
    }
  }

  static void bind(PreparedStatement p, Object... args) throws SQLException {
    for (int i = 0; i < args.length; i++)
      p.setObject(i + 1, args[i] instanceof UUID ? args[i].toString() : args[i]);
  }

  private static boolean table(Connection c, String schema, String name) throws SQLException {
    try (var p =
        c.prepareStatement(
            "SELECT 1 FROM " + schema + ".sqlite_master WHERE type='table' AND name=?")) {
      p.setString(1, name);
      try (var r = p.executeQuery()) {
        return r.next();
      }
    }
  }

  public CompletableFuture<Void> migrate() {
    return db.submit(c -> {
      c.setAutoCommit(false);
      try {
        if (table(c, "main", "statistics_schema")) {
          try (var s = c.createStatement();
              var r = s.executeQuery("SELECT MAX(version) FROM statistics_schema")) {
            if (!r.next() || r.getInt(1) != 1)
              throw new SQLException("Unsupported statistics schema");
          }
        } else
          try (var in = getClass().getResourceAsStream("/db/statistics/V1__statistics.sql")) {
            if (in == null) throw new SQLException("Missing statistics migration");
            for (String sql :
                new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split(";"))
              if (!sql.isBlank()) update(c, sql);
          }
        c.commit();
        return null;
      } catch (Exception e) {
        c.rollback();
        throw e;
      }
    });
  }

  public CompletableFuture<Void> register(UUID id, String name) {
    return db.submit(c -> {
      update(
          c,
          "INSERT INTO statistics_players(player,name) VALUES(?,?) ON CONFLICT(player) DO UPDATE"
              + " SET name=excluded.name",
          id,
          name);
      return null;
    });
  }

  public CompletableFuture<Boolean> death(
      UUID operation, UUID victim, UUID killer, long now, long farmingMillis) {
    if (farmingMillis < 0) throw new IllegalArgumentException("Negative farming window");
    return db.submit(c -> {
      c.setAutoCommit(false);
      try {
        boolean count = killer != null && !killer.equals(victim);
        if (count)
          try (var p =
              c.prepareStatement(
                  "SELECT 1 FROM statistics_deaths WHERE killer=? AND victim=? AND created>=? AND"
                      + " counted=1 LIMIT 1")) {
            bind(p, killer, victim, now - farmingMillis);
            try (var r = p.executeQuery()) {
              if (r.next()) count = false;
            }
          }
        if (update(
                c,
                "INSERT OR IGNORE INTO statistics_deaths VALUES(?,?,?,?,?)",
                operation,
                victim,
                killer,
                now,
                count ? 1 : 0)
            == 0) {
          c.rollback();
          return false;
        }
        update(
            c,
            "INSERT OR IGNORE INTO statistics_players(player,name) VALUES(?,?)",
            victim,
            victim.toString());
        update(c, "UPDATE statistics_players SET deaths=deaths+1,streak=0 WHERE player=?", victim);
        if (count) {
          update(
              c,
              "INSERT OR IGNORE INTO statistics_players(player,name) VALUES(?,?)",
              killer,
              killer.toString());
          update(
              c,
              "UPDATE statistics_players SET kills=kills+1,streak=streak+1,best=MAX(best,streak+1)"
                  + " WHERE player=?",
              killer);
        }
        c.commit();
        return count;
      } catch (Exception e) {
        c.rollback();
        throw e;
      }
    });
  }

  public CompletableFuture<Void> discover(UUID player, Set<String> kinds, long now) {
    Set<String> snapshot = Set.copyOf(kinds);
    return db.submit(c -> {
      c.setAutoCommit(false);
      try {
        for (String kind : snapshot) {
          nl.poldersmp.core.gameplay.Weapons.Kind.valueOf(kind);
          update(c, "INSERT OR IGNORE INTO statistics_weapons VALUES(?,?,?)", player, kind, now);
        }
        c.commit();
        return null;
      } catch (Exception e) {
        c.rollback();
        throw e;
      }
    });
  }

  private boolean available(Connection c, Metric metric) throws SQLException {
    if (metric != Metric.ARMOR) return table(c, "main", metric.table);
    if (!Files.isRegularFile(armor)) return false;
    boolean attached = false;
    try (var s = c.createStatement();
        var r = s.executeQuery("PRAGMA database_list")) {
      while (r.next()) if (r.getString("name").equals("armor_data")) attached = true;
    }
    if (!attached)
      try (var p = c.prepareStatement("ATTACH DATABASE ? AS armor_data")) {
        p.setString(1, armor.toAbsolutePath().toUri() + "?mode=ro");
        p.execute();
      }
    return table(c, "armor_data", "discoveries");
  }

  public CompletableFuture<List<Row>> top(Metric metric, int page, int size) {
    if (page < 0 || page > 100000 || size < 1 || size > 100)
      throw new IllegalArgumentException("Invalid page");
    return db.submit(c -> {
      if (!available(c, metric)) return List.of();
      var out = new ArrayList<Row>();
      try (var p =
          c.prepareStatement(
              "SELECT q.player,COALESCE(n.name,q.player),q.value FROM ("
                  + metric.query
                  + ") q LEFT JOIN statistics_players n ON n.player=q.player WHERE q.value>0 ORDER"
                  + " BY q.value DESC,q.player LIMIT ? OFFSET ?")) {
        bind(p, size, page * size);
        try (var r = p.executeQuery()) {
          while (r.next())
            out.add(new Row(UUID.fromString(r.getString(1)), r.getString(2), r.getLong(3)));
        }
      }
      return List.copyOf(out);
    });
  }

  public CompletableFuture<Profile> profile(UUID id) {
    return db.submit(c -> {
      String name = id.toString();
      long deaths = 0, streak = 0;
      try (var p =
          c.prepareStatement("SELECT name,deaths,streak FROM statistics_players WHERE player=?")) {
        bind(p, id);
        try (var r = p.executeQuery()) {
          if (r.next()) {
            name = r.getString(1);
            deaths = r.getLong(2);
            streak = r.getLong(3);
          }
        }
      }
      Map<Metric, Long> values = new EnumMap<>(Metric.class);
      for (Metric m : Metric.values()) {
        long value = 0;
        if (available(c, m))
          try (var p = c.prepareStatement("SELECT value FROM (" + m.query + ") WHERE player=?")) {
            bind(p, id);
            try (var r = p.executeQuery()) {
              if (r.next()) value = r.getLong(1);
            }
          }
        values.put(m, value);
      }
      return new Profile(id, name, Map.copyOf(values), deaths, streak);
    });
  }

  public CompletableFuture<Optional<UUID>> resolve(String name) {
    return db.submit(c -> {
      try (var p =
          c.prepareStatement(
              "SELECT player FROM statistics_players WHERE name=? COLLATE NOCASE LIMIT 2")) {
        bind(p, name);
        try (var r = p.executeQuery()) {
          if (!r.next()) return Optional.empty();
          UUID id = UUID.fromString(r.getString(1));
          return r.next() ? Optional.empty() : Optional.of(id);
        }
      }
    });
  }
}
