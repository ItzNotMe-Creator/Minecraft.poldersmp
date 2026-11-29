package nl.poldersmp.cinematics;

import java.util.List;

public final class CameraPath {
   private CameraPath() {
   }

   public static double ease(double t, String easing) {
      t = Math.clamp(t, 0.0, 1.0);
      return easing.equals("SMOOTHSTEP") ? t * t * (3.0 - 2.0 * t) : t;
   }

   public static float angle(float a, float b, double t) {
      double d = Math.floorMod(Math.round((b - a) * 1000000.0F) + 180000000L, 360000000L) / 1000000.0 - 180.0;
      return (float)(a + d * t);
   }

   private static double cubic(double a, double b, double c, double d, double t) {
      return 0.5 * (2.0 * b + (-a + c) * t + (2.0 * a - 5.0 * b + 4.0 * c - d) * t * t + (-a + 3.0 * b - 3.0 * c + d) * t * t * t);
   }

   public static CameraPath.Point sample(List<CameraPath.Point> points, double t, String curve, String easing) {
      if (points.size() < 2) {
         throw new IllegalArgumentException("At least two points");
      } else {
         double progress = ease(t, easing) * (points.size() - 1);
         int i = Math.min(points.size() - 2, (int)progress);
         double local = progress - i;
         CameraPath.Point a = points.get(Math.max(0, i - 1));
         CameraPath.Point b = points.get(i);
         CameraPath.Point c = points.get(i + 1);
         CameraPath.Point d = points.get(Math.min(points.size() - 1, i + 2));
         return new CameraPath.Point(
            curve.equals("CATMULL_ROM") ? cubic(a.x, b.x, c.x, d.x, local) : b.x + (c.x - b.x) * local,
            curve.equals("CATMULL_ROM") ? cubic(a.y, b.y, c.y, d.y, local) : b.y + (c.y - b.y) * local,
            curve.equals("CATMULL_ROM") ? cubic(a.z, b.z, c.z, d.z, local) : b.z + (c.z - b.z) * local,
            angle(b.yaw, c.yaw, curve.equals("CATMULL_ROM") ? HeroMotion.smooth(local) : local),
            (float)(b.pitch + (c.pitch - b.pitch) * (curve.equals("CATMULL_ROM") ? HeroMotion.smooth(local) : local))
         );
      }
   }

   public record Point(double x, double y, double z, float yaw, float pitch) {
   }
}
