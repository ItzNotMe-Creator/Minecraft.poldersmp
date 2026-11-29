package nl.poldersmp.cinematics;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Ten connected, private armor parts; the player's real inventory is never touched. */
final class HeroRig implements AutoCloseable {
  record Part(String model, Vector3f center, Vector3f size, Quaternionf rotation){}
  private final VisualAssets assets; private final Player player; private final Location anchor;
  private final List<ItemDisplay> parts=new ArrayList<>();
  HeroRig(VisualAssets assets,Player player,Location anchor){this.assets=assets;this.player=player;this.anchor=anchor.clone();}
  static List<Part> pose(double seconds,double progress,boolean flight,double pitch) {
    if(!Double.isFinite(seconds)||seconds<0||!Double.isFinite(progress)||!Double.isFinite(pitch))throw new IllegalArgumentException("Finite rig time required");
    double tuck=HeroMotion.smooth((progress-.86)/.14);
    double crouch=flight?tuck:1-HeroMotion.smooth((seconds-.32)/1.30);
    double air=flight?1-tuck:0;
    Quaternionf base=new Quaternionf().rotateX((float)((Math.PI/2+Math.toRadians(Math.clamp(pitch,-80,80)))*air));
    Vector3f pelvis=new Vector3f(0,(float)(flight?.70+(.46-.70)*tuck:.82+(.46-.82)*crouch),0);
    Quaternionf torso=new Quaternionf(base).rotateX((float)(.85*crouch));
    List<Part> result=new ArrayList<>();
    add(result,"torso",shift(pelvis,torso,0,.32,0),.58f,.64f,.30f,torso);
    Quaternionf head=new Quaternionf(base).rotateX((float)(.08*crouch));
    add(result,"head",shift(shift(pelvis,torso,0,.66,0),head,0,.22,0),.96f,.96f,.96f,head);
    for(int side:new int[]{-1,1}) {
      boolean planted=side==-1;
      Vector3f shoulder=shift(pelvis,torso,side*.40,.57,0);
      float roll=(float)(side*(.06+1.05*air+(planted?0:.25)*crouch));
      Quaternionf upper=new Quaternionf(base).rotateXYZ((float)(-.18*air+(planted?.1:-1.02)*crouch),0,roll);
      Quaternionf lower=new Quaternionf(base).rotateXYZ((float)(-.40*air+(planted?-.15:-1.65)*crouch),0,roll);
      Vector3f elbow=segment(result,"upper_arm",shoulder,upper,.36f,.23f,.26f);
      segment(result,"forearm",elbow,lower,.36f,.23f,.25f);
      Vector3f hip=shift(pelvis,base,side*.155,0,0);
      Quaternionf thigh=new Quaternionf(base).rotateX((float)((planted?.72:-1.05)*crouch+.08*air));
      Quaternionf shin=new Quaternionf(base).rotateX((float)((planted?-1.30:.95)*crouch-.20*air));
      Vector3f knee=segment(result,"thigh",hip,thigh,.41f,.27f,.29f);
      segment(result,"shin",knee,shin,.41f,.25f,.30f);
    }
    return List.copyOf(result);
  }
  static Vector3f shift(Vector3f origin,Quaternionf q,double x,double y,double z){return q.transform(new Vector3f((float)x,(float)y,(float)z)).add(origin);}
  private static void add(List<Part> list,String name,Vector3f center,float x,float y,float z,Quaternionf q){list.add(new Part(name,center,new Vector3f(x,y,z),q));}
  private static Vector3f segment(List<Part> list,String name,Vector3f joint,Quaternionf q,float length,float width,float depth){add(list,name,shift(joint,q,0,-length/2,0),width,length,depth,q);return shift(joint,q,0,-length,0);}
  // Item meshes (including the 26.3 player head) face model north (-Z).
  // Bukkit yaw zero and the reveal camera face the character's local +Z.
  static Quaternionf modelRotation(Quaternionf root,Quaternionf joint) {
    return new Quaternionf(root).mul(joint).rotateY((float)Math.PI);
  }
  void flight(CameraPath.Point p,double sec,double t){draw(pose(sec,t,true,p.pitch()),new Location(anchor.getWorld(),p.x(),p.y(),p.z(),p.yaw(),0));}
  void landing(double sec,double t){draw(pose(sec,t,false,0),anchor);}
  private ItemDisplay create(String model){
    ItemDisplay d=assets.create(anchor,ItemDisplay.class,player.getUniqueId());parts.add(d);
    ItemStack item=new ItemStack(model.equals("head")?Material.PLAYER_HEAD:Material.PAPER);
    if(model.equals("head")){SkullMeta m=(SkullMeta)item.getItemMeta();m.setPlayerProfile(player.getPlayerProfile());item.setItemMeta(m);}
    else {var m=item.getItemMeta();m.setItemModel(new NamespacedKey("poldersmp",model));item.setItemMeta(m);}
    d.setItemStack(item);d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
    d.setTeleportDuration(2);d.setInterpolationDuration(2);d.setBrightness(new Display.Brightness(15,15));return d;
  }
  private void draw(List<Part> model,Location at){
    Quaternionf root=new Quaternionf().rotateY((float)-Math.toRadians(at.getYaw()));
    for(int i=0;i<model.size();i++){
      Part part=model.get(i);if(parts.size()<=i)create(part.model);
      ItemDisplay d=parts.get(i);if(!d.isValid())throw new IllegalStateException("Custom character removed");
      Location loc=at.clone().add(org.bukkit.util.Vector.fromJOML(root.transform(new Vector3f(part.center))));loc.setYaw(0);loc.setPitch(0);
      if(!loc.getWorld().getWorldBorder().isInside(loc)||!loc.getWorld().isChunkLoaded(loc.getBlockX()>>4,loc.getBlockZ()>>4)){assets.hide(player,d);continue;}
      if(!d.teleport(loc))throw new IllegalStateException("Character teleport refused");
      Quaternionf rot=modelRotation(root,part.rotation);
      Vector3f offset=part.model.equals("head")?rot.transform(new Vector3f(0,.25f*part.size.y,0)):new Vector3f();
      d.setInterpolationDelay(0);d.setTransformation(new Transformation(offset,rot,part.size,new Quaternionf()));assets.show(player,d);
    }
  }
  public void close(){parts.forEach(assets::remove);parts.clear();}
}
