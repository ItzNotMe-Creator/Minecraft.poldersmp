package nl.poldersmp.cinematics;

import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import net.kyori.adventure.text.Component;

/** Additive, correlated pack delivery. No world/inventory state is changed while waiting. */
final class PackManager implements Listener, AutoCloseable {
  record Options(boolean enabled, String url, boolean required, int timeout, boolean customHero) {
    static Options read(YamlConfiguration y) {
      for (String key : List.of("enabled","required","custom-hero"))
        if (y.contains(key) && !y.isBoolean(key)) throw new IllegalArgumentException("Boolean required: " + key);
      boolean enabled=y.getBoolean("enabled",true);
      String url=y.getString("url","");
      if(enabled) {
        URI u=URI.create(url);
        if(!"https".equals(u.getScheme()) || u.getHost()==null || u.getUserInfo()!=null || u.getFragment()!=null)
          throw new IllegalArgumentException("Pack requires a direct HTTPS ZIP URL without credentials");
      }
      int timeout=y.getInt("timeout-seconds",90);
      if(timeout<15 || timeout>180)throw new IllegalArgumentException("Pack timeout must be 15..180 seconds");
      return new Options(enabled,url,y.getBoolean("required",true),timeout,y.getBoolean("custom-hero",true));
    }
  }
  static final class Session {
    final UUID request=UUID.randomUUID(); final long deadline; int state;
    Session(long now,int seconds){deadline=now+seconds*1_000_000_000L;}
    boolean accept(UUID id,String status){
      if(!request.equals(id)||state==2)return false;
      if(status.equals("SUCCESSFULLY_LOADED")){state=1;return true;}
      if(Set.of("DECLINED","FAILED_DOWNLOAD","INVALID_URL","FAILED_RELOAD","DISCARDED").contains(status)){state=2;return true;}
      return false;
    }
    boolean expire(long now){if(state==0 && now>=deadline){state=2;return true;}return false;}
  }
  private final JavaPlugin plugin; private final Consumer<UUID> stop;
  private final byte[] hash; private Options options;
  private final Map<UUID,Session> sessions=new HashMap<>();
  private final Map<UUID,Runnable> waiting=new HashMap<>();
  private final BukkitTask ticker;
  PackManager(JavaPlugin plugin,Consumer<UUID> stop)throws Exception {
    this.plugin=plugin;this.stop=stop;
    byte[] pack;
    try(var in=plugin.getResource("cinematic-pack.zip")) {if(in==null)throw new IOException("Missing bundled pack");pack=in.readAllBytes();}
    hash=MessageDigest.getInstance("SHA-1").digest(pack);
    Path dir=plugin.getDataFolder().toPath().resolve("resource-packs");Files.createDirectories(dir);
    Path out=dir.resolve("PolderCinematics-"+HexFormat.of().formatHex(hash)+".zip");
    if(Files.exists(out)) {
      if(!Arrays.equals(Files.readAllBytes(out),pack))throw new IOException("Existing exported pack differs; preserve and move it aside");
    }else {Path tmp=Files.createTempFile(dir,"pack-",".tmp");Files.write(tmp,pack);Files.move(tmp,out);}
    if(!new File(plugin.getDataFolder(),"resource-pack.yml").exists())plugin.saveResource("resource-pack.yml",false);
    options=read();Bukkit.getPluginManager().registerEvents(this,plugin);
    ticker=Bukkit.getScheduler().runTaskTimer(plugin,()->{
      for(var e:List.copyOf(sessions.entrySet()))if(e.getValue().expire(System.nanoTime())) {
        Player p=Bukkit.getPlayer(e.getKey());if(p!=null)failure(p,false);
      }
    },20,20);
  }
  private Options read()throws Exception {
    var y=new YamlConfiguration();y.load(new File(plugin.getDataFolder(),"resource-pack.yml"));
    try(var in=plugin.getResource("resource-pack.yml")) {
      if(in==null)throw new IOException("Missing resource-pack defaults");
      var defaults=new YamlConfiguration();defaults.load(new InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8));
      y.setDefaults(defaults);
      String old=y.getString("url","");
      if(builtInLegacyUrl(old)) {
        y.set("url",defaults.getString("url"));
        plugin.getLogger().info("Using the Minecraft 26.3 pack URL for the previous bundled pack. Your configuration file is preserved.");
      }
    }
    return Options.read(y);
  }
  static boolean builtInLegacyUrl(String url) {
    return Set.of(
      "https://raw.githubusercontent.com/ItzNotMe-Creator/Minecraft.poldersmp/e366e1b464ef4c2f6fc372a36054222006210027/resource-packs/PolderCinematics-1.9.1.zip",
      "https://raw.githubusercontent.com/ItzNotMe-Creator/Minecraft.poldersmp/8b7fb52a45c9afe6d12b4b913fd10e3bd1c79993/resource-packs/PolderCinematics-1.9.2-Paper26.3.zip"
    ).contains(url);
  }
  boolean loaded(Player p){var s=sessions.get(p.getUniqueId());return options.enabled && s!=null && s.state==1;}
  boolean customHero(){return options.customHero;}
  String describe(Player p){var s=sessions.get(p.getUniqueId());return "Pack enabled="+options.enabled+", required="+options.required+", state="+(s==null?"NOT_OFFERED":s.state==0?"WAITING":s.state==1?"LOADED":"FAILED")+", SHA1="+HexFormat.of().formatHex(hash);}
  void cancel(UUID id){waiting.remove(id);}
  void await(Player p,Runnable start){
    if(!p.isOnline())return;
    if(!options.enabled||loaded(p)){start.run();return;}
    if(!sessions.containsKey(p.getUniqueId()))offer(p);
    var s=sessions.get(p.getUniqueId());
    if(s.state==2){if(!options.required)start.run();else failure(p,false);return;}
    waiting.put(p.getUniqueId(),start);p.sendMessage("Loading PolderSMP's cinematic pack. The intro starts when it finishes.");
  }
  void offer(Player p){
    if(!options.enabled||!p.isOnline())return;
    var previous=sessions.remove(p.getUniqueId());
    if(previous!=null){if(previous.state==1)stop.accept(p.getUniqueId());p.removeResourcePack(previous.request);}
    var next=new Session(System.nanoTime(),options.timeout);sessions.put(p.getUniqueId(),next);
    p.addResourcePack(next.request,options.url,hash.clone(),"Load PolderSMP custom wings, character animation, banners and sounds.",options.required);
  }
  @EventHandler public void join(PlayerJoinEvent e){Bukkit.getScheduler().runTaskLater(plugin,()->{
    if(e.getPlayer().isOnline()&&!sessions.containsKey(e.getPlayer().getUniqueId()))offer(e.getPlayer());
  },1);}
  @EventHandler public void quit(PlayerQuitEvent e){sessions.remove(e.getPlayer().getUniqueId());waiting.remove(e.getPlayer().getUniqueId());}
  @EventHandler public void status(PlayerResourcePackStatusEvent e){
    var s=sessions.get(e.getPlayer().getUniqueId());if(s==null)return;
    boolean loaded=s.state==1;
    if(!s.accept(e.getID(),e.getStatus().name()))return;
    if(s.state==1){Runnable r=waiting.remove(e.getPlayer().getUniqueId());if(r!=null)r.run();}
    else failure(e.getPlayer(),loaded);
  }
  private void failure(Player p,boolean loaded){
    Runnable r=waiting.remove(p.getUniqueId());if(loaded)stop.accept(p.getUniqueId());
    if(options.required){stop.accept(p.getUniqueId());p.kick(Component.text("PolderSMP's resource pack could not load. Enable Server Resource Packs and reconnect."));}
    else if(r!=null)r.run();
  }
  void reload()throws Exception {
    Options next=read();if(next.equals(options))return;
    var pending=new HashMap<>(waiting);waiting.clear();
    for(var e:List.copyOf(sessions.entrySet())){Player p=Bukkit.getPlayer(e.getKey());if(p!=null){if(e.getValue().state==1)stop.accept(e.getKey());p.removeResourcePack(e.getValue().request);}}
    sessions.clear();options=next;
    for(Player p:Bukkit.getOnlinePlayers()){offer(p);Runnable r=pending.get(p.getUniqueId());if(r!=null)await(p,r);}
  }
  public void close(){ticker.cancel();waiting.clear();HandlerList.unregisterAll(this);for(var e:sessions.entrySet()){Player p=Bukkit.getPlayer(e.getKey());if(p!=null)p.removeResourcePack(e.getValue().request);}sessions.clear();}
}
