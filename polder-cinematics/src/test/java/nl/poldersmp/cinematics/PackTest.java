package nl.poldersmp.cinematics;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.bukkit.configuration.file.YamlConfiguration;
import java.util.*;
import java.util.zip.*;
import java.io.*;
import java.security.*;
class PackTest {
 @Test void correlatedSuccessOnly(){var s=new PackManager.Session(0,15);assertFalse(s.accept(UUID.randomUUID(),"SUCCESSFULLY_LOADED"));assertFalse(s.accept(s.request,"ACCEPTED"));assertFalse(s.accept(s.request,"DOWNLOADED"));assertEquals(0,s.state);assertTrue(s.accept(s.request,"SUCCESSFULLY_LOADED"));assertEquals(1,s.state);assertFalse(s.expire(Long.MAX_VALUE));assertTrue(s.accept(s.request,"DISCARDED"));assertFalse(s.accept(s.request,"SUCCESSFULLY_LOADED"));}
 @Test void timeoutAndFailures(){for(String f:List.of("DECLINED","FAILED_DOWNLOAD","INVALID_URL","FAILED_RELOAD")){var s=new PackManager.Session(0,15);assertTrue(s.accept(s.request,f));assertEquals(2,s.state);}var s=new PackManager.Session(0,15);assertFalse(s.expire(14999999999L));assertTrue(s.expire(15000000000L));assertFalse(s.expire(15000000001L));}
 @Test void validatedSettings(){var y=new YamlConfiguration();y.set("url","https://example.org/pack.zip");assertTrue(PackManager.Options.read(y).required());y.set("url","http://example.org/a.zip");assertThrows(IllegalArgumentException.class,()->PackManager.Options.read(y));y.set("enabled",false);assertFalse(PackManager.Options.read(y).enabled());y.set("timeout-seconds",0);assertThrows(IllegalArgumentException.class,()->PackManager.Options.read(y));}
 @Test void rigContinuousAndFinite(){var a=HeroRig.pose(5,1,true,80);var b=HeroRig.pose(0,0,false,0);assertEquals(a,b);for(int i=0;i<=100;i++){for(var p:HeroRig.pose(i/10.,i/100.,true,i/2.)){assertTrue(p.center().isFinite());assertTrue(p.center().length()<3);assertTrue(p.size().isFinite());}assertEquals(10,HeroRig.pose(i/10.,i/100.,false,0).size());}assertThrows(IllegalArgumentException.class,()->HeroRig.pose(Double.NaN,0,true,0));}
 @Test void embeddedAssets()throws Exception{byte[] bytes=getClass().getResourceAsStream("/cinematic-pack.zip").readAllBytes();assertEquals("27f5447df6c586fbac342c2e6723e84fbd1f0486",HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(bytes)));Set<String> names=new HashSet<>();try(var zip=new ZipInputStream(new ByteArrayInputStream(bytes))){for(ZipEntry e;(e=zip.getNextEntry())!=null;)names.add(e.getName());}assertTrue(names.contains("pack.mcmeta"));for(String n:List.of("wing","gate","crown","fan","ring","torso","upper_arm","forearm","thigh","shin","relic","fragment","sigil"))assertTrue(names.contains("assets/poldersmp/items/"+n+".json"));assertFalse(names.stream().anyMatch(n->n.startsWith("assets/minecraft/")));}
}
