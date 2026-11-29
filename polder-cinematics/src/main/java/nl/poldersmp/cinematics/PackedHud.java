package nl.poldersmp.cinematics;

import java.time.Duration;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;

/** Compact transparent framing; no vanilla font, shader or global GUI overrides. */
final class PackedHud {
  private PackedHud() {}

  static int frame(double seconds) {
    if (!Double.isFinite(seconds) || seconds < 0) {
      throw new IllegalArgumentException("Finite nonnegative HUD time required");
    }
    return (int) (seconds * 5 % 4);
  }

  static String label(double seconds, boolean landing) {
    frame(seconds);
    if (landing) return seconds < 1.15 ? "ARRIVAL" : "YOUR LEGEND BEGINS";
    return "POLDERSMP".substring(0, Math.clamp((int) (seconds * 10) + 1, 1, 9));
  }

  static String glyphs(double seconds) {
    int first = 0xe010 + 4 * frame(seconds);
    return new String(new char[] {(char) first, (char) (first + 1), (char) (first + 2), (char) (first + 3)});
  }

  static void draw(Player player, double seconds, boolean landing) {
    double fade = HeroMotion.smooth(seconds / .45);
    int tint = (int) (145 + 110 * fade);
    Component frame = Component.text(glyphs(seconds))
        .font(Key.key("poldersmp:cinematic")).color(TextColor.color(tint, tint, tint));
    String heading = "<gradient:#ffe2a0:#58ecc7>" + label(seconds, landing) + "</gradient>";
    if (landing && seconds > 1.15) heading = "<white><player></white> <dark_gray>/</dark_gray> " + heading;
    player.showTitle(Title.title(frame, ArrivalRenderer.text(heading, player).font(Key.key("poldersmp:caption")),
        Title.Times.times(Duration.ZERO, Duration.ofMillis(350), Duration.ofMillis(250))));
  }
}
