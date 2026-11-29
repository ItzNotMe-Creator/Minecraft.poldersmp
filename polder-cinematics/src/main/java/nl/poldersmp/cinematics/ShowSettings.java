package nl.poldersmp.cinematics;

import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;

public record ShowSettings(
   boolean enabled,
   String theme,
   String density,
   boolean camera,
   int interpolation,
   double routeRadius,
   double routeHeight,
   String routeProfile,
   boolean hideBorder,
   boolean clearPath,
   boolean landing,
   double duration,
   boolean overlay,
   int burst,
   boolean items,
   boolean runes,
   boolean nearby,
   double viewerRadius,
   int viewers,
   String title,
   String subtitle,
   float volume,
   boolean flightRings,
   boolean stardust,
   String actionbar,
   int sessions,
   int packets,
   int particles,
   int perSession,
   Color primary,
   Color secondary,
   Color accent,
   Material crystal,
   ShowSettings.Sculpture sculpture,
   ShowSettings.Hero hero
) {
   public static final Set<String> THEMES = Set.of("CELESTIAL", "INFERNO", "AURORA");

   private static int integer(YamlConfiguration y, String key, int min, int max) {
      int n = y.getInt(key);
      if (y.isInt(key) && n >= min && n <= max) {
         return n;
      } else {
         throw new IllegalArgumentException(key + " must be " + min + ".." + max);
      }
   }

   private static double number(YamlConfiguration y, String key, double min, double max) {
      double n = y.getDouble(key);
      if ((y.isDouble(key) || y.isInt(key)) && Double.isFinite(n) && !(n < min) && !(n > max)) {
         return n;
      } else {
         throw new IllegalArgumentException(key + " must be " + min + ".." + max);
      }
   }

   private static boolean bool(YamlConfiguration y, String key) {
      if (!y.isBoolean(key)) {
         throw new IllegalArgumentException("Boolean required: " + key);
      } else {
         return y.getBoolean(key);
      }
   }

   private static String text(YamlConfiguration y, String key) {
      String s = y.getString(key);
      if (s != null && s.length() <= 300) {
         MiniMessage.miniMessage().deserialize(s, Placeholder.unparsed("player", "Player"));
         return s;
      } else {
         throw new IllegalArgumentException("Invalid text: " + key);
      }
   }

   private static Color color(YamlConfiguration y, String key) {
      String value = Objects.requireNonNullElse(y.getString(key), "");
      if (!value.matches("#[0-9a-fA-F]{6}")) {
         throw new IllegalArgumentException("Expected #RRGGBB: " + key);
      } else {
         return Color.fromRGB(Integer.parseInt(value.substring(1), 16));
      }
   }

   public static ShowSettings load(YamlConfiguration y) {
      return load(y, Material::isItem);
   }

   static ShowSettings load(YamlConfiguration y, Predicate<Material> isItem) {
      String theme = Objects.requireNonNullElse(y.getString("theme"), "").toUpperCase(Locale.ROOT);
      String density = Objects.requireNonNullElse(y.getString("density"), "").toUpperCase(Locale.ROOT);
      if (THEMES.contains(theme) && Set.of("LOW", "MEDIUM", "HIGH").contains(density)) {
         String profile = Objects.requireNonNullElse(y.getString("setup.profile"), "").toUpperCase(Locale.ROOT);
         if (!Set.of("ISLAND_AVENUE", "ORBITAL").contains(profile)) {
            throw new IllegalArgumentException("Unknown route profile");
         } else {
            String base = "themes." + theme + ".";
            Material crystal = Material.matchMaterial(Objects.requireNonNullElse(y.getString(base + "crystal"), ""));
            if (crystal != null && isItem.test(crystal) && crystal != Material.AIR && crystal != Material.CAVE_AIR && crystal != Material.VOID_AIR) {
               int packets = integer(y, "performance.maximum-packets-per-tick", 100, 3000);
               int particles = integer(y, "performance.maximum-particles-per-tick", 100, 16000);
               if (particles < packets) {
                  throw new IllegalArgumentException("Particle budget must cover packet budget");
               } else {
                  return new ShowSettings(
                     bool(y, "enabled"),
                     theme,
                     density,
                     bool(y, "smooth-camera.enabled"),
                     integer(y, "smooth-camera.interpolation-ticks", 1, 5),
                     number(y, "setup.radius", 6.0, 32.0),
                     number(y, "setup.height", 6.0, 48.0),
                     profile,
                     bool(y, "flight.hide-world-border"),
                     bool(y, "flight.require-clear-path"),
                     bool(y, "landing.enabled"),
                     number(y, "landing.duration-seconds", 2.0, 10.0),
                     bool(y, "landing.totem-overlay"),
                     integer(y, "landing.burst-particles", 0, 300),
                     bool(y, "landing.orbit-items"),
                     bool(y, "landing.floating-runes"),
                     bool(y, "landing.nearby-viewers"),
                     number(y, "landing.viewer-radius", 8.0, 32.0),
                     integer(y, "landing.maximum-nearby-viewers", 0, 8),
                     text(y, "landing.title"),
                     text(y, "landing.subtitle"),
                     (float)number(y, "landing.sound-volume", 0.0, 1.0),
                     bool(y, "flight.portal-rings"),
                     bool(y, "flight.stardust"),
                     text(y, "flight.actionbar"),
                     integer(y, "performance.maximum-sessions", 1, 32),
                     packets,
                     particles,
                     integer(y, "performance.maximum-packets-per-session", 40, 1000),
                     color(y, base + "primary"),
                     color(y, base + "secondary"),
                     color(y, base + "accent"),
                     crystal,
                     new ShowSettings.Sculpture(
                        bool(y, "sculpture.enabled"),
                        bool(y, "sculpture.banners"),
                        integer(y, "sculpture.maximum-sessions", 1, 4),
                        integer(y, "sculpture.update-ticks", 2, 5),
                        text(y, "sculpture.top"),
                        text(y, "sculpture.bottom")
                     ),
                     new ShowSettings.Hero(
                        bool(y, "hero.enabled"),
                        number(y, "hero.total-seconds", 10.0, 120.0),
                        number(y, "hero.landing-seconds", 4.0, 8.0),
                        number(y, "hero.shake-strength", 0.0, 0.2),
                        integer(y, "hero.fragments", 0, 20),
                        bool(y, "hero.dive-enabled")
                     )
                  );
               }
            } else {
               throw new IllegalArgumentException("Invalid crystal material");
            }
         }
      } else {
         throw new IllegalArgumentException("Unknown theme/density");
      }
   }

   public boolean heroEnabled() {
      return this.enabled && this.camera && this.landing && this.hero.enabled();
   }

   public double landingDuration() {
      return this.heroEnabled() ? this.hero.duration() : this.duration;
   }

   public double flightDuration(double legacy) {
      return this.heroEnabled() ? this.hero.total() - this.hero.duration() : legacy;
   }

   public int samples() {
      String var1 = this.density;

      return switch (var1) {
         case "LOW" -> 12;
         case "MEDIUM" -> 20;
         default -> 28;
      };
   }

   public record Hero(boolean enabled, double total, double duration, double shake, int fragments, boolean dive) {
   }

   public record Sculpture(boolean enabled, boolean banners, int sessions, int updateTicks, String top, String bottom) {
   }
}
