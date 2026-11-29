package nl.poldersmp.cinematics;

import java.util.ArrayList;
import java.util.List;

public final class RelicGeometry {
   private RelicGeometry() {
   }

   private static RelicGeometry.Part part(int m, double x, double y, double z, double sx, double sy, double sz, double p, double a, double r) {
      return new RelicGeometry.Part(m, x, y, z, (float)sx, (float)sy, (float)sz, (float)p, (float)a, (float)r);
   }

   private static void check(double seconds, double progress) {
      if (!Double.isFinite(seconds) || seconds < 0.0 || !Double.isFinite(progress)) {
         throw new IllegalArgumentException("Finite choreography required");
      }
   }

   public static List<RelicGeometry.Part> wings(double seconds, double progress) {
      check(seconds, progress);
      double deploy = HeroMotion.smooth(seconds / 0.65);
      List<RelicGeometry.Part> parts = new ArrayList<>();

      for (int side : new int[]{-1, 1}) {
         for (int j = 0; j < 6; j++) {
            double a = side * (0.22 + 0.09 * Math.sin(seconds * 2.0 - j * 0.45));
            parts.add(
               part(
                  j % 2,
                  side * (0.45 + j * 0.28),
                  0.65 - j * 0.08,
                  -0.15 - j * 0.1,
                  0.26 * deploy,
                  (0.78 - j * 0.055) * deploy,
                  0.1 * deploy,
                  0.1 * Math.sin(seconds * 2.0 - j * 0.4),
                  0.0,
                  a
               )
            );
            parts.add(part(2, side * (0.45 + j * 0.28), 0.21 - j * 0.05, -0.15 - j * 0.1, 0.27 * deploy, 0.065 * deploy, 0.13 * deploy, 0.0, 0.0, a));
         }
      }

      return List.copyOf(parts);
   }

   public static List<RelicGeometry.Part> gate(double progress) {
      check(0.0, progress);
      double open = HeroMotion.smooth(progress / 0.1);
      double split = HeroMotion.smooth((progress - 0.34) / 0.12);
      double scale = open * (1.0 - split);
      List<RelicGeometry.Part> parts = new ArrayList<>();

      for (int i = 0; i < 12; i++) {
         double a = i * Math.PI / 6.0 + progress * 0.7;
         double r = 2.8 * open + split * 2.0;
         parts.add(
            part(
               i % 3 == 0 ? 2 : 0,
               Math.cos(a) * r,
               Math.sin(a) * r,
               split * (i % 2 == 0 ? 1 : -1),
               0.9 * scale,
               0.22 * scale,
               0.3 * scale,
               split * 0.5,
               0.0,
               a - (Math.PI / 2)
            )
         );
      }

      return List.copyOf(parts);
   }

   public static List<RelicGeometry.Part> landing(double seconds, double progress) {
      check(seconds, progress);
      double release = HeroMotion.smooth((progress - 0.86) / 0.14);
      List<RelicGeometry.Part> parts = new ArrayList<>();

      for (int side : new int[]{-1, 1}) {
         for (int i = 0; i < 6; i++) {
            double build = HeroMotion.smooth((seconds - 0.65 - i * 0.075) / 0.7) * (1.0 - release);
            double x = side * (0.75 + build * (0.25 + i * 0.32));
            double y = 0.05 + build * (0.1 + i * 0.28);
            double z = 0.65 + i * 0.07;
            parts.add(part(0, x, y + 0.4, z, 0.16 * build, 0.8 * build, 0.22 * build, 0.0, 0.0, side * (-0.15 + build * (0.32 + i * 0.09))));
            parts.add(part(2, x, y + 0.85, z, 0.17 * build, 0.12 * build, 0.24 * build, 0.0, 0.0, side * (-0.15 + build * (0.32 + i * 0.09))));
         }
      }

      double assembly = HeroMotion.smooth((seconds - 0.65) / 1.15) * (1.0 - release);

      for (int i = 0; i < 8; i++) {
         double a = i * Math.PI / 4.0 - seconds * 0.5;
         double r = 1.0 + release * 1.8;
         parts.add(
            part(
               1,
               Math.cos(a) * r,
               2.7 + Math.sin(a * 2.0 + seconds) * 0.1,
               Math.sin(a) * r,
               0.18 * assembly,
               0.43 * assembly,
               0.18 * assembly,
               0.0,
               -a,
               Math.PI / 4
            )
         );
      }

      for (int i = 0; i < 12; i++) {
         double rise = HeroMotion.smooth((seconds - 0.18 - i * 0.015) / 0.8) * (1.0 - release);
         double a = i * Math.PI / 6.0 + seconds * 0.24;
         double r = 2.3 + release * 1.3;
         parts.add(
            part(i % 3 == 0 ? 2 : 0, Math.cos(a) * r, 0.06 + rise * 0.16, Math.sin(a) * r, 0.64 * rise, 0.1 * rise, 0.22 * rise, 0.0, -a - (Math.PI / 2), 0.0)
         );
      }

      return List.copyOf(parts);
   }

   public record Part(int material, double x, double y, double z, float sx, float sy, float sz, float pitch, float yaw, float roll) {
   }
}
