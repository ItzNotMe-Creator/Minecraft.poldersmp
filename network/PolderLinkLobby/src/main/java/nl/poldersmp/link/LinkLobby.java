package nl.poldersmp.link;

import nl.poldersmp.common.network.NetworkBridge;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import java.io.IOException;

public final class LinkLobby extends JavaPlugin implements NetworkBridge, Listener {
    private static final String CHANNEL = "poldersmp:transfer";
    private final Map<UUID,String> sessions = new ConcurrentHashMap<>();
    private final ScheduledExecutorService io = Executors.newScheduledThreadPool(2);
    private Path shared, database;
    private Driver sqlite;
    @Override public void onEnable() {
        Path root=LocalState.networkRoot(getDataFolder().toPath());
        shared=root.resolve("PolderLink");
        database=root.resolve("SMP/plugins/PolderCore/polder.db");
        try {
            ClassLoader loader=Objects.requireNonNull(Bukkit.getPluginManager().getPlugin("PolderLobby")).getClass().getClassLoader();
            sqlite=(Driver) Class.forName("org.sqlite.JDBC",true,loader).getConstructor().newInstance();
        } catch(ReflectiveOperationException ex) { getLogger().warning("Lobby SQLite driver unavailable; profiles disabled."); }
        getServer().getMessenger().registerOutgoingPluginChannel(this,CHANNEL);
        Bukkit.getPluginManager().registerEvents(this,this);
        Bukkit.getOnlinePlayers().forEach(p -> sessions.put(p.getUniqueId(),UUID.randomUUID().toString()));
        Bukkit.getServicesManager().register(NetworkBridge.class,this,this,ServicePriority.Normal);
    }
    @Override public void onDisable() {
        Bukkit.getServicesManager().unregisterAll(this);
        io.shutdownNow();
        sessions.clear();
    }
    @EventHandler public void join(PlayerJoinEvent e) { sessions.put(e.getPlayer().getUniqueId(),UUID.randomUUID().toString()); }
    @EventHandler public void quit(PlayerQuitEvent e) { sessions.remove(e.getPlayer().getUniqueId()); }
    public int apiVersion() { return 1; }
    public Set<String> capabilities() {
        return sqlite == null ? Set.of("status","sessions","access-checked-transfers")
            : Set.of("status","sessions","profiles","access-checked-transfers");
    }
    public CompletableFuture<String> session(UUID player) { return CompletableFuture.completedFuture(sessions.get(player)); }
    public CompletableFuture<Map<String,Object>> status() {
        return CompletableFuture.supplyAsync(() -> {
            try {
                String[] v=Files.readString(shared.resolve("status")).split(" ");
                if (v.length==4 && LocalState.fresh(Long.parseLong(v[0]),System.currentTimeMillis(),6500)
                        && Set.of("true","false").contains(v[1]) && Set.of("true","false").contains(v[2]))
                    return Map.of("online",Boolean.valueOf(v[1]),"locked",Boolean.valueOf(v[2]),"players",Integer.parseInt(v[3]));
            } catch(IOException | NumberFormatException ignored) {}
            return Map.of();
        },io);
    }
    public CompletableFuture<Map<String,Object>> profile(UUID player) {
        return CompletableFuture.supplyAsync(() -> {
            if (sqlite == null || !Files.isRegularFile(database)) return Map.of();
            try (Connection c=sqlite.connect("jdbc:sqlite:"+database.toUri()+"?mode=ro",new Properties());
                 PreparedStatement q=c.prepareStatement("SELECT kills,deaths,streak,best FROM statistics_players WHERE player=?")) {
                q.setString(1,player.toString());
                try (ResultSet r=q.executeQuery()) {
                    if (r.next()) return Map.of("kills",r.getLong(1),"deaths",r.getLong(2),"streak",r.getLong(3),"best",r.getLong(4));
                }
            } catch(SQLException ex) { getLogger().fine(ex::getMessage); }
            return Map.of();
        },io);
    }
    public CompletableFuture<Boolean> transfer(UUID player,String server) {
        CompletableFuture<Boolean> result=new CompletableFuture<>();
        String session=sessions.get(player);
        if (!"smp".equalsIgnoreCase(server) || session==null) return CompletableFuture.completedFuture(false);
        UUID id=UUID.randomUUID();
        Bukkit.getScheduler().runTask(this, () -> {
            Player p=Bukkit.getPlayer(player);
            if (p==null || !session.equals(sessions.get(player))) { result.complete(false); return; }
            p.sendPluginMessage(this,CHANNEL,id.toString().getBytes(StandardCharsets.US_ASCII));
            awaitReply(shared.resolve("reply-"+id),result,System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(4300));
        });
        return result.completeOnTimeout(false,4700,TimeUnit.MILLISECONDS);
    }
    private void awaitReply(Path file,CompletableFuture<Boolean> result,long deadline) {
        io.schedule(() -> {
            if(result.isDone()) return;
            try {
                if(Files.isRegularFile(file)) { result.complete(Files.readString(file).equals("true")); return; }
            } catch(IOException ignored) {}
            if(System.nanoTime()>=deadline) result.complete(false);
            else awaitReply(file,result,deadline);
        },100,TimeUnit.MILLISECONDS);
    }
}
