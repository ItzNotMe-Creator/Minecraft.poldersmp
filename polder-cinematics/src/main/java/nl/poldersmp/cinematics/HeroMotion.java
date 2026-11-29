package nl.poldersmp.cinematics;

import java.util.ArrayList;
import java.util.List;

public final class HeroMotion {
   private HeroMotion() {
   }

   public static double smooth(double t) {
      t = Math.clamp(t, 0.0, 1.0);
      return Math.clamp(t * t * t * (t * (t * 6.0 - 15.0) + 10.0), 0.0, 1.0);
   }

   public static CameraPath.Point front(CameraPath.Point anchor, double progress, double shake) {
      return front(anchor, progress, shake, Math.clamp(progress, 0.0, 1.0) * 6.0);
   }

   public static CameraPath.Point front(CameraPath.Point anchor, double progress, double shake, double seconds) {
      double t = Math.clamp(progress, 0.0, 1.0);
      double distance = 5.8 - 3.0 * smooth(t);
      double yaw = Math.toRadians(anchor.yaw());
      double impact = !(seconds < 0.35) && !(seconds > 0.95) ? shake * Math.pow(1.0 - (seconds - 0.35) / 0.6, 2.0) : 0.0;
      double dx = impact * Math.sin((seconds - 0.35) * 72.0);
      double dy = impact * Math.sin((seconds - 0.35) * 91.0);
      return look(
         anchor.x() - Math.sin(yaw) * distance + Math.cos(yaw) * dx,
         anchor.y() + 0.18 + dy,
         anchor.z() + Math.cos(yaw) * distance + Math.sin(yaw) * dx,
         anchor.x(),
         anchor.y() + 1.1,
         anchor.z()
      );
   }

   private static CameraPath.Point look(double x, double feetY, double z, double tx, double ty, double tz) {
      double dx = tx - x;
      double dz = tz - z;
      double dy = ty - (feetY + 1.62);
      return new CameraPath.Point(x, feetY, z, (float)Math.toDegrees(Math.atan2(-dx, dz)), (float)(-Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)))));
   }

   public static List<CameraPath.Point> approach(List<CameraPath.Point> recorded, CameraPath.Point anchor) {
      List<CameraPath.Point> route = new ArrayList<>(recorded.subList(0, Math.max(1, recorded.size() - 2)));
      CameraPath.Point end = front(anchor, 0.0, 0.0);
      route.add(look(end.x(), anchor.y() + 6.0, end.z(), anchor.x(), anchor.y() + 1.1, anchor.z()));
      route.add(end);
      return List.copyOf(route);
   }

   public static double diveHeight(double progress) {
      return 0.65 + 18.0 * (1.0 - smooth(progress));
   }

   public static CameraPath.Point diveBody(CameraPath.Point anchor, double progress) {
      double t = Math.clamp(progress, 0.0, 1.0);
      double advance = smooth(t);
      double yaw = Math.toRadians(anchor.yaw());
      return new CameraPath.Point(
         anchor.x() + Math.sin(yaw) * 6.0 * (1.0 - advance),
         anchor.y() + diveHeight(t),
         anchor.z() - Math.cos(yaw) * 6.0 * (1.0 - advance),
         anchor.yaw(),
         (float)(65.0 - 40.0 * smooth((t - 0.8) / 0.2))
      );
   }

   public static CameraPath.Point diveCamera(CameraPath.Point anchor, double progress) {
      CameraPath.Point body = diveBody(anchor, progress);
      double yaw = Math.toRadians(anchor.yaw());
      return look(body.x() + Math.sin(yaw) * 5.8, body.y() + 1.0, body.z() - Math.cos(yaw) * 5.8, body.x(), body.y() + 0.4, body.z());
   }

   public static CameraPath.Point landingCamera(CameraPath.Point anchor, double progress, double shake, double seconds) {
      if (seconds >= 1.6) {
         return front(anchor, progress, shake, seconds);
      } else {
         CameraPath.Point target = front(anchor, progress, shake, seconds);
         double turn = smooth(Math.max(0.0, seconds - 0.35) / 1.25);
         double radius = Math.hypot(target.x() - anchor.x(), target.z() - anchor.z());
         double angle = Math.toRadians(anchor.yaw()) + Math.PI * (1.0 - turn);
         double height = (1.0 - smooth(seconds / 1.6)) * 1.47;
         return look(
            anchor.x() - Math.sin(angle) * radius, target.y() + height, anchor.z() + Math.cos(angle) * radius, anchor.x(), anchor.y() + 1.1, anchor.z()
         );
      }
   }

   public static List<CameraPath.Point> skyApproach(List<CameraPath.Point> recorded, CameraPath.Point anchor) {
      CameraPath.Point start = recorded.getFirst();
      CameraPath.Point end = diveCamera(anchor, 0.0);
      CameraPath.Point first = new CameraPath.Point(start.x(), end.y(), start.z(), start.yaw(), start.pitch());
      CameraPath.Point mid = new CameraPath.Point(
         (start.x() + end.x()) / 2.0, end.y(), (start.z() + end.z()) / 2.0, CameraPath.angle(start.yaw(), end.yaw(), 0.5), (start.pitch() + end.pitch()) / 2.0F
      );
      List<CameraPath.Point> out = new ArrayList<>(List.of(first, mid, end));
      return List.copyOf(out);
   }

   public static double bodyHeight(double seconds) {
      return 0.65 * (1.0 - smooth(seconds / 0.35));
   }

   public static HeroMotion.Fragment fragment(int index, int count, double progress) {
      double t = Math.clamp(progress, 0.0, 1.0);
      double lift = smooth((t - 0.055) / 0.15);
      double fade = 1.0 - smooth((t - 0.78) / 0.22);
      double angle = (Math.PI * 2) * index / count + 4.4 * smooth(t);
      double radius = 1.85 + index % 3 * 0.21;
      double height = 0.05 + lift * (0.38 + index % 4 * 0.19 + 0.12 * Math.sin(t * 10.0 + index));
      return new HeroMotion.Fragment(Math.cos(angle) * radius, height, Math.sin(angle) * radius, (float)((0.24 + index % 3 * 0.07) * fade), angle);
   }

   public record Fragment(double x, double y, double z, float scale, double angle) {
   }
}
