package nl.poldersmp.cinematics;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class ArrivalGeometry {
   private ArrivalGeometry() {
   }

   public static List<ArrivalGeometry.Vec> ring(double radius, double height, int points, double angle) {
      if (Double.isFinite(radius) && !(radius < 0.0) && !(radius > 12.0) && Double.isFinite(height) && Double.isFinite(angle) && points >= 3 && points <= 96) {
         List<ArrivalGeometry.Vec> out = new ArrayList<>();

         for (int i = 0; i < points; i++) {
            double a = angle + i * Math.PI * 2.0 / points;
            out.add(new ArrivalGeometry.Vec(Math.cos(a) * radius, height, Math.sin(a) * radius));
         }

         return List.copyOf(out);
      } else {
         throw new IllegalArgumentException("Invalid ring");
      }
   }

   public static List<ArrivalGeometry.Vec> halo(double time, int points, int direction) {
      if (Double.isFinite(time) && points >= 3 && points <= 96 && Math.abs(direction) == 1) {
         List<ArrivalGeometry.Vec> out = new ArrayList<>();
         double spin = time * 0.8 * direction;

         for (int i = 0; i < points; i++) {
            double a = spin + (Math.PI * 2) * i / points;
            out.add(new ArrivalGeometry.Vec(Math.cos(a) * 1.65, 2.55 + Math.sin(a * 2.0 + spin) * 0.28 * direction, Math.sin(a) * 1.65));
         }

         return List.copyOf(out);
      } else {
         throw new IllegalArgumentException("Invalid halo");
      }
   }

   public static List<CameraPath.Point> route(CameraPath.Point spawn, double radius, double height) {
      return route(spawn, radius, height, "ORBITAL");
   }

   public static List<CameraPath.Point> route(CameraPath.Point spawn, double radius, double height, String profile) {
      if (!Set.of("ISLAND_AVENUE", "ORBITAL").contains(profile)) {
         throw new IllegalArgumentException("Unknown route profile");
      } else {
         boolean avenue = profile.equals("ISLAND_AVENUE");
         if (Double.isFinite(radius) && Double.isFinite(height) && !(radius < 6.0) && !(radius > 32.0) && !(height < 6.0) && !(height > 48.0)) {
            double yaw = Math.toRadians(spawn.yaw());
            double fx = -Math.sin(yaw);
            double fz = Math.cos(yaw);
            double rx = Math.cos(yaw);
            double rz = Math.sin(yaw);
            double[][] offsets = avenue
               ? new double[][]{{-1.5, -0.35, 1.0}, {-1.0, -0.2, 0.8}, {-0.55, 0.25, 0.55}, {-0.3, 0.1, 0.3}, {-0.1, 0.0, 0.11}}
               : new double[][]{{-0.9, 0.5, 1.0}, {0.2, 1.0, 0.8}, {0.8, -0.6, 0.6}, {-0.4, -0.4, 0.35}, {-0.18, 0.0, 0.13}};
            List<CameraPath.Point> out = new ArrayList<>();
            int index = 0;

            for (double[] o : offsets) {
               double focus = avenue ? 1.0 - index++ / 5.0 : 0.0;
               double lookForward = 3.0 + focus * 7.0;
               double x = spawn.x() + radius * (fx * o[0] + rx * o[1]);
               double y = spawn.y() + height * o[2];
               double z = spawn.z() + radius * (fz * o[0] + rz * o[1]);
               double dx = spawn.x() + fx * lookForward - x;
               double dz = spawn.z() + fz * lookForward - z;
               double dy = spawn.y() + (avenue ? new double[]{18.0, 16.0, 12.0, 6.0, 1.8}[index - 1] * height / 24.0 : 0.0) - y;
               float lookYaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
               float pitch = (float)(-Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
               out.add(new CameraPath.Point(x, y, z, lookYaw, pitch));
            }

            out.add(spawn);
            return List.copyOf(out);
         } else {
            throw new IllegalArgumentException("Route radius 6..32 and height 6..48");
         }
      }
   }

   public record Vec(double x, double y, double z) {
   }
}
