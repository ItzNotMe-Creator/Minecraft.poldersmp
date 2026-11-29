package nl.poldersmp.cinematics;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

public final class ArrivalTimeline {
   private final double duration;
   private final boolean hero;
   private final EnumSet<ArrivalTimeline.Cue> played = EnumSet.noneOf(ArrivalTimeline.Cue.class);
   private double elapsed;

   public ArrivalTimeline(double duration) {
      this(duration, false);
   }

   public ArrivalTimeline(double duration, boolean hero) {
      this.hero = hero;
      if (Double.isFinite(duration) && !(duration < 2.0) && !(duration > 10.0)) {
         this.duration = duration;
      } else {
         throw new IllegalArgumentException("Landing duration must be 2..10 seconds");
      }
   }

   public List<ArrivalTimeline.Cue> advance(double seconds) {
      if (!Double.isFinite(seconds)) {
         throw new IllegalArgumentException("Finite time required");
      } else {
         this.elapsed = Math.max(this.elapsed, Math.max(0.0, seconds));
         List<ArrivalTimeline.Cue> cues = new ArrayList<>();
         double[] at = this.hero ? new double[]{0.0, 0.16, 0.67, 0.82, 0.94} : new double[]{0.0, 0.16, 0.38, 0.58, 0.79};

         for (ArrivalTimeline.Cue cue : ArrivalTimeline.Cue.values()) {
            if (this.elapsed >= this.duration * at[cue.ordinal()] && this.played.add(cue)) {
               cues.add(cue);
            }
         }

         return List.copyOf(cues);
      }
   }

   public double progress() {
      return Math.clamp(this.elapsed / this.duration, 0.0, 1.0);
   }

   public boolean complete() {
      return this.elapsed >= this.duration;
   }

   public static enum Cue {
      AWAKEN,
      ORBIT,
      CONVERGE,
      TOTEM,
      AFTERGLOW;
   }
}
