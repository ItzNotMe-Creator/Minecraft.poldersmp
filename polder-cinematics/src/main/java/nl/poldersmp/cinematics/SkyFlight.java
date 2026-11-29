package nl.poldersmp.cinematics;

public final class SkyFlight {
   private static final double JOIN = 0.55;
   private final CameraPath.Point anchor;
   private final SkyFlight.Vec start;
   private final SkyFlight.Vec crest;
   private final SkyFlight.Vec finish;
   private final SkyFlight.Vec initialVelocity;
   private final SkyFlight.Vec crestVelocity;
   private final SkyFlight.Vec impactVelocity;
   private final double fx;
   private final double fz;

   public SkyFlight(CameraPath.Point recordedStart, CameraPath.Point anchor) {
      check(recordedStart);
      check(anchor);
      this.anchor = anchor;
      double angle = Math.toRadians(anchor.yaw());
      this.fx = -Math.sin(angle);
      this.fz = Math.cos(angle);
      this.start = new SkyFlight.Vec(recordedStart.x() + this.fx * 5.8, anchor.y() + 18.65, recordedStart.z() + this.fz * 5.8);
      this.crest = new SkyFlight.Vec(anchor.x() - this.fx * 6.0, anchor.y() + 17.65, anchor.z() - this.fz * 6.0);
      this.finish = new SkyFlight.Vec(anchor.x(), anchor.y(), anchor.z());
      SkyFlight.Vec horizontal = this.crest.minus(this.start).scale(1.8181818181818181);
      this.initialVelocity = new SkyFlight.Vec(horizontal.x, -0.4, horizontal.z);
      this.crestVelocity = new SkyFlight.Vec(this.fx * 8.0, -4.0, this.fz * 8.0);
      this.impactVelocity = new SkyFlight.Vec(this.fx * 3.0, -24.0, this.fz * 3.0);
   }

   private static void check(CameraPath.Point p) {
      if (p == null || !Double.isFinite(p.x()) || !Double.isFinite(p.y()) || !Double.isFinite(p.z()) || !Float.isFinite(p.yaw()) || !Float.isFinite(p.pitch())) {
         throw new IllegalArgumentException("Finite flight coordinates required");
      }
   }

   private static double progress(double t) {
      if (!Double.isFinite(t)) {
         throw new IllegalArgumentException("Finite flight progress required");
      } else {
         return Math.clamp(t, 0.0, 1.0);
      }
   }

   private SkyFlight.Vec sample(double t, boolean derivative) {
      double span = t <= 0.55 ? 0.55 : 0.44999999999999996;
      double u = t <= 0.55 ? t / span : (t - 0.55) / span;
      SkyFlight.Vec a = t <= 0.55 ? this.start : this.crest;
      SkyFlight.Vec b = t <= 0.55 ? this.crest : this.finish;
      SkyFlight.Vec va = t <= 0.55 ? this.initialVelocity : this.crestVelocity;
      SkyFlight.Vec vb = t <= 0.55 ? this.crestVelocity : this.impactVelocity;
      double u2 = u * u;
      double u3 = u2 * u;
      return derivative
         ? a.scale((6.0 * u2 - 6.0 * u) / span)
            .plus(va.scale(3.0 * u2 - 4.0 * u + 1.0))
            .plus(b.scale((-6.0 * u2 + 6.0 * u) / span))
            .plus(vb.scale(3.0 * u2 - 2.0 * u))
         : a.scale(2.0 * u3 - 3.0 * u2 + 1.0).plus(va.scale((u3 - 2.0 * u2 + u) * span)).plus(b.scale(-2.0 * u3 + 3.0 * u2)).plus(vb.scale((u3 - u2) * span));
   }

   public CameraPath.Point body(double progress) {
      double t = progress(progress);
      SkyFlight.Vec at = this.sample(t, false);
      SkyFlight.Vec velocity = this.sample(t, true);
      double wave = 7.0 * Math.pow(Math.sin(Math.PI * t), 2.0) * Math.sin((Math.PI * 2) * t);
      double slope = 7.0
         * (
            (Math.PI * 2) * Math.sin(Math.PI * t) * Math.cos(Math.PI * t) * Math.sin((Math.PI * 2) * t)
               + (Math.PI * 2) * Math.pow(Math.sin(Math.PI * t), 2.0) * Math.cos((Math.PI * 2) * t)
         );
      at = at.plus(new SkyFlight.Vec(this.fz * wave, 0.0, -this.fx * wave));
      velocity = velocity.plus(new SkyFlight.Vec(this.fz * slope, 0.0, -this.fx * slope));
      double speed = Math.hypot(velocity.x, velocity.z);
      float yaw = speed < 1.0E-7 ? this.anchor.yaw() : (float)Math.toDegrees(Math.atan2(-velocity.x, velocity.z));
      double pitch = Math.clamp(Math.toDegrees(Math.atan2(-velocity.y, speed)), 8.0, 72.0);
      pitch += (25.0 - pitch) * HeroMotion.smooth((t - 0.88) / 0.12);
      return new CameraPath.Point(at.x, at.y, at.z, yaw, (float)pitch);
   }

   public CameraPath.Point camera(double progress) {
      double t = progress(progress);
      CameraPath.Point body = this.body(t);
      if (t >= 0.886) {
         return low(this.anchor, body);
      } else {
         CameraPath.Point chase = look(body.x() - this.fx * 5.8, body.y() + 1.0, body.z() - this.fz * 5.8, body.x(), body.y() + 0.7, body.z());
         if (t >= 0.4) {
            return chase;
         } else {
            double blend = HeroMotion.smooth((t - 0.27) / 0.13);
            double u = HeroMotion.smooth(t / 0.4);
            double x = this.anchor.x() - this.fx * (32.0 - 8.0 * u) + this.fz * (24.0 - 10.0 * u);
            double z = this.anchor.z() - this.fz * (32.0 - 8.0 * u) - this.fx * (24.0 - 10.0 * u);
            return look(
               x + (chase.x() - x) * blend,
               this.anchor.y() + 30.0 - 6.0 * u + (chase.y() - this.anchor.y() - 30.0 + 6.0 * u) * blend,
               z + (chase.z() - z) * blend,
               this.anchor.x() + (body.x() - this.anchor.x()) * blend,
               this.anchor.y() + 3.0 + (body.y() + 0.7 - this.anchor.y() - 3.0) * blend,
               this.anchor.z() + (body.z() - this.anchor.z()) * blend
            );
         }
      }
   }

   public static CameraPath.Point landingCamera(CameraPath.Point anchor, double progress, double shake, double seconds) {
      check(anchor);
      double t = progress(progress);
      if (Double.isFinite(seconds) && Double.isFinite(shake) && !(shake < 0.0) && !(shake > 0.2)) {
         double elapsed = Math.max(0.0, seconds);
         double turn = HeroMotion.smooth((elapsed - 0.3) / 1.3);
         double angle = Math.toRadians(anchor.yaw()) + Math.atan2(3.3, 5.8) * (1.0 - turn);
         double r0 = Math.hypot(5.8, 3.3);
         double radius = r0 + (5.8 - r0) * turn - 3.0 * HeroMotion.smooth(t);
         double amplitude = elapsed < 0.6 ? shake * Math.pow(1.0 - elapsed / 0.6, 2.0) : 0.0;
         double lateral = amplitude * Math.sin(elapsed * 72.0);
         double vertical = amplitude * Math.sin(elapsed * 91.0);
         return look(
            anchor.x() - Math.sin(angle) * radius + Math.cos(angle) * lateral,
            anchor.y() - 0.57 + 0.75 * turn + vertical,
            anchor.z() + Math.cos(angle) * radius + Math.sin(angle) * lateral,
            anchor.x(),
            anchor.y() + 0.7 + 0.4 * turn,
            anchor.z()
         );
      } else {
         throw new IllegalArgumentException("Invalid landing motion");
      }
   }

   private static CameraPath.Point low(CameraPath.Point anchor, CameraPath.Point body) {
      double a = Math.toRadians(anchor.yaw());
      return look(
         anchor.x() - Math.sin(a) * 5.8 - Math.cos(a) * 3.3,
         anchor.y() - 0.57,
         anchor.z() + Math.cos(a) * 5.8 - Math.sin(a) * 3.3,
         body.x(),
         body.y() + 0.7,
         body.z()
      );
   }

   private static CameraPath.Point look(double x, double y, double z, double tx, double ty, double tz) {
      double dx = tx - x;
      double dz = tz - z;
      double dy = ty - (y + 1.62);
      return new CameraPath.Point(x, y, z, (float)Math.toDegrees(Math.atan2(-dx, dz)), (float)(-Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)))));
   }

   private record Vec(double x, double y, double z) {
      SkyFlight.Vec plus(SkyFlight.Vec b) {
         return new SkyFlight.Vec(this.x + b.x, this.y + b.y, this.z + b.z);
      }

      SkyFlight.Vec minus(SkyFlight.Vec b) {
         return new SkyFlight.Vec(this.x - b.x, this.y - b.y, this.z - b.z);
      }

      SkyFlight.Vec scale(double s) {
         return new SkyFlight.Vec(this.x * s, this.y * s, this.z * s);
      }
   }
}
