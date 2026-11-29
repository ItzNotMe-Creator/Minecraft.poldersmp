package nl.poldersmp.cinematics;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class IntroConfigurationTest {
  @TempDir Path dir;

  private org.bukkit.configuration.file.YamlConfiguration load(String text) throws Exception {
    Path file = dir.resolve("config.yml");
    Files.writeString(file, text);
    var y = IntroConfiguration.load(file.toFile(), getClass().getResourceAsStream("/config.yml"));
    assertEquals(text, Files.readString(file), "Loading must preserve the operator's file");
    return y;
  }

  @Test
  void emptyLegacyFileUsesBundledDefaultsWithoutNullPointer() throws Exception {
    var y = load("");
    assertEquals("FIRST_JOIN", y.getString("mode"));
    assertEquals("CATMULL_ROM", y.getString("curve"));
    assertEquals(16, y.getInt("duration-seconds"));
  }

  @Test
  void partialLegacyFilePreservesRouteAndOperatorPreferences() throws Exception {
    var y =
        load(
            "mode: EVERY_JOIN\n"
                + "sounds: false\n"
                + "duration-seconds: 24\n"
                + "spawn: {world: lobby, x: 0, y: 65, z: 0}\n"
                + "points: [{x: 12, y: 85, z: 9}]\n");
    assertEquals("EVERY_JOIN", y.getString("mode"));
    assertFalse(y.getBoolean("sounds"));
    assertEquals(24, y.getInt("duration-seconds"));
    assertEquals(65, y.getInt("spawn.y"));
    assertEquals(1, y.getMapList("points").size());
  }

  @Test
  void invalidExplicitSettingsFailWithActionableFieldNames() {
    for (String text :
        new String[] {
          "mode: WRONG",
          "curve: false",
          "delay-ticks: 2.5",
          "duration-seconds: 0",
          "maximum-chunks: 65",
          "particles: yesplease",
          "points: wrong",
          "scenes: [12]"
        }) {
      var error = assertThrows(IllegalArgumentException.class, () -> load(text));
      assertTrue(error.getMessage().contains("'" + text.split(":")[0] + "'"));
    }
  }

  @Test
  void onlyExactPreviousBuiltinPackUrlIsUpgraded() {
    assertTrue(
        PackManager.builtInLegacyUrl(
            "https://raw.githubusercontent.com/ItzNotMe-Creator/Minecraft.poldersmp/e366e1b464ef4c2f6fc372a36054222006210027/resource-packs/PolderCinematics-1.9.1.zip"));
    assertFalse(PackManager.builtInLegacyUrl("https://example.com/my-custom-pack.zip"));
  }

  @Test
  void malformedYamlDoesNotSilentlyResetToDefaults() {
    assertThrows(
        org.bukkit.configuration.InvalidConfigurationException.class, () -> load("points: ["));
  }
}
