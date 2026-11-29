package nl.poldersmp.cinematics;

import java.util.ArrayList;
import java.util.List;

public final class FlightEffects {
   private FlightEffects() {
   }

   public static List<ArrivalGeometry.Vec> wings(CameraPath.Point body, double seconds, int pointsPerWing) {
      if (body != null
         && Double.isFinite(body.x())
         && Double.isFinite(body.y())
         && Double.isFinite(body.z())
         && Float.isFinite(body.yaw())
         && Float.isFinite(body.pitch())
         && Double.isFinite(seconds)
         && pointsPerWing >= 8
         && pointsPerWing <= 20) {
         double yaw = Math.toRadians(body.yaw());
         double pitch = Math.toRadians(body.pitch());
         double sy = Math.sin(yaw);
         double cy = Math.cos(yaw);
         double sp = Math.sin(pitch);
         double cp = Math.cos(pitch);
         double rx = cy;
         double rz = sy;
         double ux = -sy * sp;
         double uy = cp;
         double uz = cy * sp;
         double fx = -sy * cp;
         double fy = -sp;
         double fz = cy * cp;
         double phase = Math.IEEEremainder(seconds, Math.PI * 2) * 2.0;
         List<ArrivalGeometry.Vec> result = new ArrayList<>(pointsPerWing * 2);

         for (int side : new int[]{-1, 1}) {
            for (int i = 0; i < pointsPerWing; i++) {
               double t = (double)i / (pointsPerWing - 1);
               double span = side * (0.28 + 1.72 * t);
               double sweep = 0.12 + 0.85 * t * t + 0.1 * Math.sin(t * Math.PI * 6.0) * Math.sin(t * Math.PI);
               double lift = 0.58 + 0.18 * Math.sin(t * Math.PI) + 0.06 * t * Math.sin(phase - t * 1.2);
               result.add(
                  new ArrivalGeometry.Vec(
                     body.x() + rx * span + ux * lift - fx * sweep, body.y() + uy * lift - fy * sweep, body.z() + rz * span + uz * lift - fz * sweep
                  )
               );
            }
         }

         return List.copyOf(result);
      } else {
         throw new IllegalArgumentException("Invalid wing geometry");
      }
   }
}
