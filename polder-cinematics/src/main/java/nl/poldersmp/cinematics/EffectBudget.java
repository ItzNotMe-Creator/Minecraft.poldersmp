package nl.poldersmp.cinematics;

public final class EffectBudget {
   private final int packetLimit;
   private final int particleLimit;
   private int packets;
   private int particles;

   public EffectBudget(int packets, int particles) {
      if (packets >= 1 && particles >= packets) {
         this.packetLimit = packets;
         this.particleLimit = particles;
      } else {
         throw new IllegalArgumentException("Invalid effect budget");
      }
   }

   public void reset() {
      this.packets = 0;
      this.particles = 0;
   }

   public boolean take(int quantity) {
      if (quantity >= 1 && this.packets < this.packetLimit && quantity <= this.particleLimit - this.particles) {
         this.packets++;
         this.particles += quantity;
         return true;
      } else {
         return false;
      }
   }

   public int remainingPackets() {
      return this.packetLimit - this.packets;
   }

   public int particles() {
      return this.particles;
   }
}
