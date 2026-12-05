package nl.poldersmp.link;

import com.google.inject.Inject;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.player.ServerPreConnectEvent;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.player.PlayerClientBrandEvent;
import com.velocitypowered.api.event.player.ServerPostConnectEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.*;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.*;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.slf4j.Logger;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@Plugin(id="polderlinkproxy", name="PolderLinkProxy", version="1.0.0")
public final class LinkProxy {
    private final ProxyServer proxy;
    private final Logger log;
    private final Path shared, gate, fallbackGate;
    private boolean ownGate;
    private final AtomicBoolean polling = new AtomicBoolean();
    private final Map<Player,String> lastNotice = Collections.synchronizedMap(new WeakHashMap<>());
    private final Set<UUID> transferring = ConcurrentHashMap.newKeySet();
    private final MinecraftChannelIdentifier channel = MinecraftChannelIdentifier.from("poldersmp:transfer");
    @Inject public LinkProxy(ProxyServer proxy, Logger log, @DataDirectory Path data) {
        this.proxy = proxy;
        this.log = log;
        Path root = LocalState.networkRoot(data);
        shared = root.resolve("PolderLink");
        fallbackGate = data.toAbsolutePath().resolve("gate.yml");
        gate = root.resolve("Lobby/plugins/PolderGlobe/config.yml");
    }
    @Subscribe public void init(ProxyInitializeEvent event) {
        ownGate = !proxy.getPluginManager().isLoaded("polderjoingate") && !Files.exists(gate);
        if (ownGate) {
            if (Files.notExists(fallbackGate)) {
                try { LocalState.put(fallbackGate,"locked: true"); }
                catch(IOException ex) { log.error("Cannot initialize SMP lock",ex); }
            }
            SimpleCommand command = inv -> {
                if (!inv.source().hasPermission("polderlink.gate.manage")) return;
                String operation = inv.arguments().length==0 ? "lock" : inv.arguments()[0];
                if (!Set.of("lock","unlock","status").contains(operation)) {
                    inv.source().sendMessage(Component.text("/smplock lock|unlock|status")); return;
                }
                try {
                    if (!operation.equals("status")) LocalState.put(fallbackGate,"locked: "+operation.equals("lock"));
                    inv.source().sendMessage(Component.text(isLocked() ? "SMP locked" : "SMP open"));
                } catch(IOException ex) { inv.source().sendMessage(Component.text("Could not save lock")); }
            };
            var commands = proxy.getCommandManager();
            commands.register(commands.metaBuilder("smplock").plugin(this).build(),command);
        }
        proxy.getChannelRegistrar().register(channel);
        proxy.getScheduler().buildTask(this, this::poll).repeat(2, TimeUnit.SECONDS).schedule();
    }
    private boolean isLocked() { return LocalState.locked(ownGate ? fallbackGate : gate); }
    @Subscribe public void enforce(ServerPreConnectEvent event) {
        if (!ownGate || !event.getOriginalServer().getServerInfo().getName().equalsIgnoreCase("smp")) return;
        if (isLocked() && !event.getPlayer().hasPermission("polderlink.gate.bypass")) {
            event.setResult(ServerPreConnectEvent.ServerResult.denied());
            event.getPlayer().sendMessage(Component.text("The SMP is locked.",NamedTextColor.RED));
        }
    }
    private void poll() {
        if (!polling.compareAndSet(false,true)) return;
        var target = proxy.getServer("smp");
        if (target.isEmpty()) { publish(false,0); polling.set(false); return; }
        RegisteredServer smp = target.get();
        smp.ping().orTimeout(1500, TimeUnit.MILLISECONDS).whenComplete((ping,error) -> {
            try { publish(error == null, smp.getPlayersConnected().size()); }
            finally { polling.set(false); }
        });
    }
    private void publish(boolean online,int count) {
        try {
            LocalState.put(shared.resolve("status"), System.currentTimeMillis()+" "+online+" "+isLocked()+" "+count);
        } catch(IOException e) { log.warn("Cannot publish network status: {}",e.toString()); }
    }
    @Subscribe public void message(PluginMessageEvent event) {
        if (!event.getIdentifier().equals(channel)) return;
        event.setResult(PluginMessageEvent.ForwardResult.handled());
        if (!(event.getSource() instanceof ServerConnection connection)
            || !connection.getServerInfo().getName().equalsIgnoreCase("lobby")
            || event.getData().length != 36) return;
        Player player = connection.getPlayer();
        if (player.getCurrentServer().orElse(null) != connection) return;
        UUID request;
        try { request = UUID.fromString(new String(event.getData(), StandardCharsets.US_ASCII)); }
        catch(IllegalArgumentException ex) { return; }
        var target = proxy.getServer("smp");
        if (target.isEmpty() || isLocked() || !transferring.add(player.getUniqueId())) {
            reply(request,false); return;
        }
        player.createConnectionRequest(target.get()).connect().orTimeout(4,TimeUnit.SECONDS)
            .whenComplete((result,error) -> {
                transferring.remove(player.getUniqueId());
                reply(request,error == null && result.isSuccessful());
            });
    }
    private void reply(UUID id,boolean ok) {
        Path path = shared.resolve("reply-"+id);
        try {
            LocalState.put(path,Boolean.toString(ok));
            proxy.getScheduler().buildTask(this, () -> {
                try { Files.deleteIfExists(path); } catch(IOException ignored) {}
            }).delay(15,TimeUnit.SECONDS).schedule();
        } catch(IOException ex) { log.warn("Cannot record transfer result: {}",ex.toString()); }
    }
    @Subscribe public void joined(ServerPostConnectEvent event) {
        Player player = event.getPlayer();
        proxy.getScheduler().buildTask(this, () -> {
            if (player.isActive()) report(player, player.getClientBrand());
        }).delay(750,TimeUnit.MILLISECONDS).schedule();
    }
    @Subscribe public void brand(PlayerClientBrandEvent event) {
        // Most clients report their brand just after login. The delayed join notice covers that case.
        if (event.getPlayer().getCurrentServer().isPresent())
            report(event.getPlayer(),event.getBrand());
    }
    private void report(Player p,String brand) {
        String server = p.getCurrentServer().map(c -> c.getServerInfo().getName()).orElse("proxy");
        String label = brand == null ? "Unknown" : brand.replaceAll("[^a-zA-Z0-9 ._+/:-]","").trim();
        if (label.isEmpty()) label = "Unknown";
        label=label.substring(0,Math.min(64,label.length()));
        String fingerprint=server+"|"+label;
        if (fingerprint.equals(lastNotice.put(p,fingerprint))) return;
        Component msg=Component.text("◆ ",NamedTextColor.AQUA).append(Component.text(p.getUsername(),NamedTextColor.GOLD))
            .append(Component.text("  "+server+"  •  Brand: "+label+"  •  Launcher: Unknown",NamedTextColor.GRAY));
        proxy.getAllPlayers().stream().filter(v->v.hasPermission("polderlink.staff")).forEach(v->v.sendMessage(msg));
    }
}
