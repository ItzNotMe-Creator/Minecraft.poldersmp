package nl.poldersmp.cinematics;

import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import nl.poldersmp.common.Database;

public final class IntroStore implements AutoCloseable {
   private final Database db;

   public IntroStore(Path p) {
      this.db = new Database(p);
   }

   public CompletableFuture<Void> migrate() {
      return this.db
         .submit(
            c -> {
               c.setAutoCommit(false);

               try {
                  try (Statement s = c.createStatement()) {
                     s.execute("CREATE TABLE IF NOT EXISTS intro_schema(version INTEGER PRIMARY KEY)");

                     try (ResultSet r = s.executeQuery("SELECT COALESCE(MAX(version),0) FROM intro_schema")) {
                        if (r.getInt(1) > 1) {
                           throw new SQLException("Newer intro schema");
                        }
                     }

                     s.execute("CREATE TABLE IF NOT EXISTS intro_seen(player TEXT PRIMARY KEY,first_seen INTEGER NOT NULL,last_session TEXT NOT NULL)");
                     s.execute(
                        "CREATE TABLE IF NOT EXISTS intro_pending(player TEXT PRIMARY KEY,operation TEXT NOT NULL,mode TEXT NOT NULL,flight INTEGER NOT NULL,flying INTEGER NOT NULL,speed REAL NOT NULL,world TEXT NOT NULL,x REAL NOT NULL,y REAL NOT NULL,z REAL NOT NULL,yaw REAL NOT NULL,pitch REAL NOT NULL)"
                     );
                     s.execute("INSERT OR IGNORE INTO intro_schema VALUES(1)");
                     c.commit();
                  }

                  return null;
               } catch (Exception var9) {
                  c.rollback();
                  throw var9;
               }
            }
         );
   }

   public CompletableFuture<Boolean> eligible(UUID p, String mode, String session) {
      return this.db.submit(c -> {
         Boolean var12;
         try (PreparedStatement q = c.prepareStatement("SELECT first_seen,last_session FROM intro_seen WHERE player=?")) {
            q.setString(1, p.toString());

            try (ResultSet r = q.executeQuery()) {
               if (!r.next()) {
                  return true;
               }
               var12 = switch (mode) {
                  case "EVERY_JOIN" -> true;
                  case "NETWORK_SESSION" -> session != null && !session.isBlank() ? !session.equals(r.getString(2)) : false;
                  default -> false;
               };
            }
         }

         return var12;
      });
   }

   public CompletableFuture<Void> save(IntroStore.Saved s) {
      return this.db
         .submit(
            c -> {
               try (PreparedStatement q = c.prepareStatement("INSERT INTO intro_pending VALUES(?,?,?,?,?,?,?,?,?,?,?,?)")) {
                  Object[] v = new Object[]{
                     s.player.toString(), s.operation, s.mode, s.flight ? 1 : 0, s.flying ? 1 : 0, s.speed, s.world, s.x, s.y, s.z, s.yaw, s.pitch
                  };

                  for (int i = 0; i < v.length; i++) {
                     q.setObject(i + 1, v[i]);
                  }

                  q.executeUpdate();
               }

               return null;
            }
         );
   }

   public CompletableFuture<IntroStore.Saved> pending(UUID p) {
      return this.db
         .submit(
            c -> {
               IntroStore.Saved var4;
               try (PreparedStatement q = c.prepareStatement("SELECT * FROM intro_pending WHERE player=?")) {
                  q.setString(1, p.toString());

                  try (ResultSet r = q.executeQuery()) {
                     var4 = !r.next()
                        ? null
                        : new IntroStore.Saved(
                           p,
                           r.getString("operation"),
                           r.getString("mode"),
                           r.getBoolean("flight"),
                           r.getBoolean("flying"),
                           r.getFloat("speed"),
                           r.getString("world"),
                           r.getDouble("x"),
                           r.getDouble("y"),
                           r.getDouble("z"),
                           r.getFloat("yaw"),
                           r.getFloat("pitch")
                        );
                  }
               }

               return var4;
            }
         );
   }

   public CompletableFuture<Void> finish(IntroStore.Saved s, boolean seen, String session) {
      return this.db
         .submit(
            c -> {
               c.setAutoCommit(false);

               try {
                  int removed;
                  try (PreparedStatement q = c.prepareStatement("DELETE FROM intro_pending WHERE player=? AND operation=?")) {
                     q.setString(1, s.player.toString());
                     q.setString(2, s.operation);
                     removed = q.executeUpdate();
                  }

                  if (seen && removed == 1) {
                     try (PreparedStatement q = c.prepareStatement(
                           "INSERT INTO intro_seen VALUES(?,1,?) ON CONFLICT(player) DO UPDATE SET first_seen=1,last_session=excluded.last_session"
                        )) {
                        q.setString(1, s.player.toString());
                        q.setString(2, session == null ? "" : session);
                        q.executeUpdate();
                     }
                  }

                  c.commit();
                  return null;
               } catch (Exception var12) {
                  c.rollback();
                  throw var12;
               }
            }
         );
   }

   @Override
   public void close() {
      this.db.close();
   }

   public record Saved(
      UUID player,
      String operation,
      String mode,
      boolean flight,
      boolean flying,
      float speed,
      String world,
      double x,
      double y,
      double z,
      float yaw,
      float pitch
   ) {
   }
}
