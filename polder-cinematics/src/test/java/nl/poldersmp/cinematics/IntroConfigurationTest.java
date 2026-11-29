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
  void routeSetupCopyKeepsDefaultsWithoutAddingThemToTheOperatorFile() throws Exception {
    var original = load("duration-seconds: 16.5\npoints: []\n");
    var edited = IntroConfiguration.editableCopy(original);
    edited.set("spawn.y", 160);
    assertEquals("CATMULL_ROM", edited.getString("curve"));
    assertEquals("SMOOTHSTEP", edited.getString("easing"));
    assertTrue(edited.getBoolean("sounds"));
    assertEquals(16.5, edited.getDouble("duration-seconds"));
    assertFalse(edited.saveToString().contains("curve:"));
    assertFalse(original.contains("spawn.y", true), "Editing must not mutate original route");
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
  void decimalAndQuotedLegacyDurationsRetainTheirExactTiming() throws Exception {
    for (String value : new String[] {"16", "16.0", "16.5", "'16.5'", "\"16\"", "1", "120.0"}) {
      var y = load("duration-seconds: " + value + "\nspawn: {world: lobby, x: 0, y: 65, z: 0}\n");
      double expected = Double.parseDouble(value.replace("'", "").replace("\"", ""));
      assertEquals(expected, y.getDouble("duration-seconds"));
      assertEquals(65, y.getInt("spawn.y"));
    }
  }

  @Test
  void wholeValuedNumericEncodingsWorkForTickAndChunkLimits() throws Exception {
    var y = load("duration-seconds: 16.5\ndelay-ticks: '30.0'\nmaximum-chunks: 32.0\n");
    assertEquals(30, y.getInt("delay-ticks"));
    assertEquals(32, y.getInt("maximum-chunks"));
    assertEquals(16.5, y.getDouble("duration-seconds"));
    for (String text :
        new String[] {
          "delay-ticks: '2.5'",
          "maximum-chunks: 31.5",
          "maximum-chunks: '65.0'",
          "delay-ticks: -1.0"
        }) assertThrows(IllegalArgumentException.class, () -> load(text));
  }

  @Test
  void unsafeAndMalformedDurationsStillFailWithoutTruncatingOrResetting() {
    for (String value :
        new String[] {
          "0",
          "0.9",
          "-16.5",
          "120.1",
          ".nan",
          ".inf",
          "-.inf",
          "'NaN'",
          "'Infinity'",
          "'16 seconds'",
          "true",
          "[]",
          "{}"
        }) {
      var error =
          assertThrows(IllegalArgumentException.class, () -> load("duration-seconds: " + value));
      assertTrue(error.getMessage().contains("duration-seconds"));
      assertTrue(error.getMessage().contains("16.5"), "Error should show a valid example");
    }
  }

  @Test
  void durationCommandValueSurvivesSavingAndRestartLoading() throws Exception {
    var y = load("spawn: {world: lobby, x: 0, y: 65, z: 0}\npoints: [{x: 12, y: 85, z: 9}]\n");
    for (String input : new String[] {"16", "16.5", "120", "1.25"}) {
      y.set("duration-seconds", IntroConfiguration.durationSeconds(input));
      Path file = dir.resolve("config.yml");
      y.save(file.toFile());
      String saved = Files.readString(file);
      var reloaded =
          IntroConfiguration.load(file.toFile(), getClass().getResourceAsStream("/config.yml"));
      assertEquals(Double.parseDouble(input), reloaded.getDouble("duration-seconds"));
      assertEquals(1, reloaded.getMapList("points").size());
      assertEquals(65, reloaded.getInt("spawn.y"));
      assertEquals(saved, Files.readString(file));
    }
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
