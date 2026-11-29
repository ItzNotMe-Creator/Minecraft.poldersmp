package nl.poldersmp.cinematics;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class CameraRail {
   private final List<CameraPath.Point> points;
   private final double[] distance;
   private final String easing;

   public CameraRail(List<CameraPath.Point> source, String curve, String easing) {
      this.easing = easing;
      int steps = Math.min(4096, Math.max(256, source.size() * 64));
      this.points = new ArrayList<>(steps + 1);
      this.distance = new double[steps + 1];

      for (int i = 0; i <= steps; i++) {
         CameraPath.Point point = CameraPath.sample(source, (double)i / steps, curve, "LINEAR");
         this.points.add(point);
         if (i > 0) {
            CameraPath.Point prev = this.points.get(i - 1);
            this.distance[i] = this.distance[i - 1]
               + Math.sqrt(Math.pow(point.x() - prev.x(), 2.0) + Math.pow(point.y() - prev.y(), 2.0) + Math.pow(point.z() - prev.z(), 2.0));
         }
      }
   }

   public CameraPath.Point sample(double progress) {
      double t = this.easing.equals("SMOOTHSTEP") ? HeroMotion.smooth(progress) : Math.clamp(progress, 0.0, 1.0);
      if (t <= 0.0) {
         return this.points.getFirst();
      } else if (t >= 1.0) {
         return this.points.getLast();
      } else {
         double target = t * this.distance[this.distance.length - 1];
         if (this.distance[this.distance.length - 1] < 1.0E-9) {
            return CameraPath.sample(List.of(this.points.getFirst(), this.points.getLast()), t, "LINEAR", "LINEAR");
         } else {
            int hi = Arrays.binarySearch(this.distance, target);
            if (hi < 0) {
               hi = -hi - 1;
            }

            hi = Math.clamp((long)hi, 1, this.points.size() - 1);
            int lo = hi - 1;
            double span = this.distance[hi] - this.distance[lo];
            return CameraPath.sample(
               List.of(this.points.get(lo), this.points.get(hi)), span < 1.0E-9 ? 0.0 : (target - this.distance[lo]) / span, "LINEAR", "LINEAR"
            );
         }
      }
   }
}
