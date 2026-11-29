package nl.poldersmp.core.visuals;

import static org.junit.jupiter.api.Assertions.*;

import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class CorePackTest {
  @Test
  void matchingCompletedLoadIsRequiredAndDiscardIsTerminal() {
    var r = new CorePack.Request(100, 15);
    assertFalse(r.status(UUID.randomUUID(), "SUCCESSFULLY_LOADED"));
    assertFalse(r.loaded());
    assertFalse(r.status(r.id, "ACCEPTED"));
    assertFalse(r.status(r.id, "DOWNLOADED"));
    assertFalse(r.loaded());
    assertTrue(r.status(r.id, "SUCCESSFULLY_LOADED"));
    assertTrue(r.loaded());
    assertFalse(r.expire(Long.MAX_VALUE));
    assertTrue(r.status(r.id, "DISCARDED"));
    assertFalse(r.loaded());
    assertTrue(r.failed());
    assertFalse(r.status(r.id, "SUCCESSFULLY_LOADED"));
  }

  @Test
  void timeoutAndDeclineAreTerminal() {
    var r = new CorePack.Request(100, 15);
    assertFalse(r.expire(15_000_000_099L));
    assertTrue(r.expire(15_000_000_100L));
    assertTrue(r.failed());
    assertFalse(r.status(r.id, "SUCCESSFULLY_LOADED"));
    var declined = new CorePack.Request(0, 15);
    assertTrue(declined.status(declined.id, "DECLINED"));
    assertTrue(declined.failed());
  }

  @Test
  void defaultsMatchThePublicPackAndRejectInvalidSettings() throws Exception {
    var y = new YamlConfiguration();
    try (var in = getClass().getResourceAsStream("/config.yml")) {
      y.load(new InputStreamReader(in));
    }
    assertTrue(CorePack.Options.read(y).url().endsWith("/PolderSMP-Relics-26.3.zip"));
    y.set("resource-pack.url", "http://example.com/pack.zip");
    assertThrows(IllegalArgumentException.class, () -> CorePack.Options.read(y));
    y.set("resource-pack.enabled", false);
    y.set("resource-pack.timeout-seconds", 181);
    assertThrows(IllegalArgumentException.class, () -> CorePack.Options.read(y));
  }

  @Test
  void embeddedPackHasAllCanonicalModelsNoVanillaOverridesAndCorrectFormat() throws Exception {
    byte[] bytes;
    try (var in = getClass().getResourceAsStream("/smp-pack.zip")) {
      bytes = in.readAllBytes();
    }
    assertEquals(
        "4dc550dd8d1359697b4de28eb3f9710c5191d0fa",
        HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(bytes)));
    Map<String, byte[]> entries = new HashMap<>();
    try (var z = new ZipInputStream(new ByteArrayInputStream(bytes))) {
      for (ZipEntry e; (e = z.getNextEntry()) != null; ) entries.put(e.getName(), z.readAllBytes());
    }
    assertFalse(
        entries.keySet().stream()
            .anyMatch(n -> n.startsWith("assets/minecraft/") || n.contains("..")));
    var pack =
        com.google.gson.JsonParser.parseString(
                new String(entries.get("pack.mcmeta"), java.nio.charset.StandardCharsets.UTF_8))
            .getAsJsonObject()
            .getAsJsonObject("pack");
    assertEquals("[97,1]", pack.get("min_format").toString());
    assertEquals("[97,1]", pack.get("max_format").toString());
    for (var kind : nl.poldersmp.core.gameplay.Weapons.Kind.values()) {
      String name = kind.name().toLowerCase(Locale.ROOT);
      assertTrue(entries.containsKey("assets/poldersmp_core/items/" + name + ".json"));
      assertTrue(entries.containsKey("assets/poldersmp_core/models/item/" + name + ".json"));
    }
  }
}
