package nl.poldersmp.cinematics;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PackedHudTest {
  @Test void playerHeadAndChestFaceTheFrontCameraAtEverySpawnYaw() {
    for (int yaw : new int[] {0,90,180,270}) {
      var root = new org.joml.Quaternionf().rotateY((float)-Math.toRadians(yaw));
      var facing = HeroRig.modelRotation(root,new org.joml.Quaternionf()).transform(new org.joml.Vector3f(0,0,-1));
      var camera = new org.joml.Vector3f((float)-Math.sin(Math.toRadians(yaw)),0,(float)Math.cos(Math.toRadians(yaw)));
      assertEquals(1, facing.dot(camera), 0.00001);
    }
  }
  @Test void animationWrapsAndRejectsInvalidTime() {
    assertEquals(0, PackedHud.frame(0));
    assertEquals(1, PackedHud.frame(.2));
    assertEquals(3, PackedHud.frame(.6));
    assertEquals(0, PackedHud.frame(.8));
    assertEquals("\ue010\ue011\ue012\ue013", PackedHud.glyphs(0));
    assertEquals("\ue01c\ue01d\ue01e\ue01f", PackedHud.glyphs(.6));
    assertThrows(IllegalArgumentException.class, () -> PackedHud.frame(Double.NaN));
    assertThrows(IllegalArgumentException.class, () -> PackedHud.frame(-1));
  }

  @Test void revealUsesPolderBrandAndLandingCue() {
    assertEquals("P", PackedHud.label(0, false));
    assertEquals("POLDERSMP", PackedHud.label(20, false));
    assertEquals("ARRIVAL", PackedHud.label(0, true));
    assertEquals("YOUR LEGEND BEGINS", PackedHud.label(2, true));
  }

  @Test void previousProductionPackMigratesButCustomHostDoesNot() {
    assertTrue(PackManager.builtInLegacyUrl(
        "https://raw.githubusercontent.com/ItzNotMe-Creator/Minecraft.poldersmp/8b7fb52a45c9afe6d12b4b913fd10e3bd1c79993/resource-packs/PolderCinematics-1.9.2-Paper26.3.zip"));
    assertFalse(PackManager.builtInLegacyUrl("https://example.org/private-pack.zip"));
  }
}
