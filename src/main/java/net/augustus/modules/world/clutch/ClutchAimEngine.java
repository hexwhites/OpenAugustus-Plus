package net.augustus.modules.world.clutch;

import java.util.concurrent.ThreadLocalRandom;
import net.augustus.ClientManagers;
import net.augustus.utils.interfaces.MC;
import net.augustus.utils.math.SimplexNoise;
import net.augustus.utils.rotation.Rotation;
import net.augustus.utils.rotation.RotationUtil;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;

public class ClutchAimEngine implements MC {
   private float startYaw;
   private float startPitch;
   private double velYaw;
   private double velPitch;
   private float lastPlannedTargetYaw;
   private float lastPlannedTargetPitch;
   private BlockPos trackedBlockPos;

   private int elapsedTicks;
   private double plannedDurationTicks;
   private int reactionWaitTicks;

   private float overshootYaw;
   private float overshootPitch;
   private float missOffsetYaw;
   private float missOffsetPitch;
   private int missHoldTicks;

   private final long sessionStartMs;
   private double driftSeedOffset;

   public ClutchAimEngine() {
      this.sessionStartMs = System.currentTimeMillis();
      this.driftSeedOffset = ThreadLocalRandom.current().nextDouble(0.0, 1000.0);
      this.reset();
   }

   public void reset() {
      this.trackedBlockPos = null;
      this.elapsedTicks = 0;
      this.plannedDurationTicks = 2.5;
      this.reactionWaitTicks = 0;
      this.overshootYaw = 0.0F;
      this.overshootPitch = 0.0F;
      this.missOffsetYaw = 0.0F;
      this.missOffsetPitch = 0.0F;
      this.missHoldTicks = 0;
      this.velYaw = 0.0;
      this.velPitch = 0.0;
      this.lastPlannedTargetYaw = 0.0F;
      this.lastPlannedTargetPitch = 0.0F;
   }

   public void syncVelocityFromController() {
      Rotation current = ClientManagers.rotationController.getPreviousRotation();
      Rotation last = ClientManagers.rotationController.getLastTickRotation();
      if (current != null && last != null) {
         this.velYaw = MathHelper.wrapAngleTo180_float(current.yaw - last.yaw);
         this.velPitch = current.pitch - last.pitch;
      } else {
         this.velYaw = 0.0;
         this.velPitch = 0.0;
      }
   }

   public Rotation stepAim(
      BlockPos targetPos,
      float targetYaw,
      float targetPitch,
      double distanceToBlock,
      boolean panicMode,
      boolean urgent,
      boolean overVoid,
      double missChancePercent
   ) {
      Rotation prev = ClientManagers.rotationController.getPreviousRotation();
      float prevYaw = prev.yaw;
      float prevPitch = prev.pitch;

      float totalYawDelta = MathHelper.wrapAngleTo180_float(targetYaw - prevYaw);
      float totalPitchDelta = targetPitch - prevPitch;
      double angularDist = Math.hypot(totalYawDelta, totalPitchDelta);

      boolean firstTarget = this.trackedBlockPos == null;
      boolean blockChanged = !firstTarget && !this.trackedBlockPos.equals(targetPos);
      double shiftDeg = Math.hypot(
         MathHelper.wrapAngleTo180_float(targetYaw - this.lastPlannedTargetYaw),
         targetPitch - this.lastPlannedTargetPitch
      );

      // Не сбрасываем разгон при мелкой смене опорного блока во время флика
      boolean needReplan = firstTarget
         || shiftDeg > (urgent ? 28.0 : 18.0)
         || (blockChanged && (angularDist > 26.0 || (double)this.elapsedTicks >= this.plannedDurationTicks));

      if (needReplan) {
         this.planNewTrajectory(
            targetPos,
            prevYaw,
            prevPitch,
            targetYaw,
            targetPitch,
            angularDist,
            distanceToBlock,
            panicMode,
            urgent,
            overVoid,
            missChancePercent
         );
      } else {
         this.trackedBlockPos = targetPos;
      }

      this.lastPlannedTargetYaw = targetYaw;
      this.lastPlannedTargetPitch = targetPitch;

      if (this.reactionWaitTicks > 0) {
         this.reactionWaitTicks--;
         return RotationUtil.applyGcdFix(prevYaw, prevPitch, prevYaw, prevPitch);
      }

      this.elapsedTicks++;
      double u = Math.min(1.0, (double)this.elapsedTicks / Math.max(1.0, this.plannedDurationTicks));
      double minJerk = u * u * u * (10.0 - 15.0 * u + 6.0 * u * u);

      double oneMinusU = 1.0 - u;
      double inertiaFactor = (double)this.elapsedTicks * oneMinusU * oneMinusU * oneMinusU;

      // В PanicMode или при срочном спасении overshoot строго = 0
      double overshootEnvelope = (!panicMode && !urgent && u < 1.0) ? Math.sin(Math.PI * u) * oneMinusU : 0.0;

      float activeMissYaw = 0.0F;
      float activeMissPitch = 0.0F;
      if (!overVoid && this.missHoldTicks > 0) {
         activeMissYaw = this.missOffsetYaw;
         activeMissPitch = this.missOffsetPitch;
         if (u >= 0.85) {
            this.missHoldTicks--;
         }
      }

      float desiredTargetYaw = targetYaw + activeMissYaw + (float)(this.overshootYaw * overshootEnvelope);
      float desiredTargetPitch = targetPitch + activeMissPitch + (float)(this.overshootPitch * overshootEnvelope);

      float rawYaw;
      float rawPitch;
      if (u < 1.0) {
         float arcYaw = MathHelper.wrapAngleTo180_float(desiredTargetYaw - this.startYaw);
         float arcPitch = desiredTargetPitch - this.startPitch;
         rawYaw = this.startYaw + (float)(arcYaw * minJerk + this.velYaw * inertiaFactor);
         rawPitch = this.startPitch + (float)(arcPitch * minJerk + this.velPitch * inertiaFactor);
      } else {
         double subGain = urgent ? 0.90 : ThreadLocalRandom.current().nextDouble(0.62, 0.84);
         rawYaw = prevYaw + (float)(MathHelper.wrapAngleTo180_float(desiredTargetYaw - prevYaw) * subGain);
         rawPitch = prevPitch + (float)((desiredTargetPitch - prevPitch) * subGain);
      }

      // Предохранитель максимального шага за 1 тик (Polar-safe: исключает 1-тиковые 180-градусные снэпы)
      double maxStepDeg = urgent ? 110.0 : 85.0;
      float stepYaw = MathHelper.wrapAngleTo180_float(rawYaw - prevYaw);
      float stepPitch = rawPitch - prevPitch;
      double stepMag = Math.hypot(stepYaw, stepPitch);
      if (stepMag > maxStepDeg) {
         double scale = maxStepDeg / stepMag;
         rawYaw = prevYaw + (float)(stepYaw * scale);
         rawPitch = prevPitch + (float)(stepPitch * scale);
      }

      // 1–4 Гц 1/f Simplex-дрейф + фактор сессии
      double driftScale = this.computeSessionDriftScale(urgent);
      float t = (float)((mc.thePlayer.ticksExisted + this.driftSeedOffset) * 0.085);
      double driftYaw = (SimplexNoise.noise(t, 1.3F) * 0.65 + SimplexNoise.noise(t * 2.1F, 7.7F) * 0.35) * driftScale;
      double driftPitch = (SimplexNoise.noise(t, 19.1F) * 0.65 + SimplexNoise.noise(t * 2.1F, 31.4F) * 0.35) * driftScale;

      float clampedPitch = MathHelper.clamp_float((float)(rawPitch + driftPitch), -90.0F, 90.0F);
      Rotation fixed = RotationUtil.applyGcdFix((float)(rawYaw + driftYaw), clampedPitch, prevYaw, prevPitch);

      this.velYaw = MathHelper.wrapAngleTo180_float(fixed.yaw - prevYaw);
      this.velPitch = fixed.pitch - prevPitch;
      return fixed;
   }

   public Rotation stepReturn(float realYaw, float realPitch, boolean startReturn) {
      Rotation prev = ClientManagers.rotationController.getPreviousRotation();
      if (startReturn) {
         this.syncVelocityFromController();
         this.startYaw = prev.yaw;
         this.startPitch = prev.pitch;
         this.elapsedTicks = 0;

         double dist = Math.hypot(MathHelper.wrapAngleTo180_float(realYaw - prev.yaw), realPitch - prev.pitch);
         this.plannedDurationTicks = MathHelper.clamp_double(2.0 + 1.4 * Math.log(1.0 + dist / 15.0) / Math.log(2.0), 3.0, 9.0);
         this.overshootYaw = 0.0F;
         this.overshootPitch = 0.0F;
      }

      this.elapsedTicks++;
      double u = Math.min(1.0, (double)this.elapsedTicks / Math.max(1.0, this.plannedDurationTicks));
      double minJerk = u * u * u * (10.0 - 15.0 * u + 6.0 * u * u);
      double oneMinusU = 1.0 - u;
      double inertiaFactor = (double)this.elapsedTicks * oneMinusU * oneMinusU * oneMinusU;

      float arcYaw = MathHelper.wrapAngleTo180_float(realYaw - this.startYaw);
      float arcPitch = realPitch - this.startPitch;

      float rawYaw = this.startYaw + (float)(arcYaw * minJerk + this.velYaw * inertiaFactor);
      float rawPitch = this.startPitch + (float)(arcPitch * minJerk + this.velPitch * inertiaFactor);

      float t = (float)((mc.thePlayer.ticksExisted + this.driftSeedOffset) * 0.075);
      double fade = oneMinusU * 0.45;
      rawYaw += SimplexNoise.noise(t, 4.2F) * (float)fade;
      rawPitch += SimplexNoise.noise(t, 11.8F) * (float)fade;

      Rotation fixed = RotationUtil.applyGcdFix(rawYaw, MathHelper.clamp_float(rawPitch, -90.0F, 90.0F), prev.yaw, prev.pitch);
      this.velYaw = MathHelper.wrapAngleTo180_float(fixed.yaw - prev.yaw);
      this.velPitch = fixed.pitch - prev.pitch;
      return fixed;
   }

   private void planNewTrajectory(
      BlockPos targetPos,
      float curYaw,
      float curPitch,
      float targetYaw,
      float targetPitch,
      double angularDist,
      double distanceToBlock,
      boolean panicMode,
      boolean urgent,
      boolean overVoid,
      double missChancePercent
   ) {
      this.syncVelocityFromController();
      this.trackedBlockPos = targetPos;
      this.startYaw = curYaw;
      this.startPitch = curPitch;
      this.elapsedTicks = 0;

      // Закон Фиттса: T = a + b * log2(1 + 2D / W)
      double blockAngularWidth = Math.max(6.0, Math.toDegrees(Math.atan2(0.7, Math.max(0.8, distanceToBlock))));
      double id = Math.log(1.0 + (2.0 * angularDist) / blockAngularWidth) / Math.log(2.0);
      double fittsMs = 65.0 + 48.0 * id;

      double sessionMin = (System.currentTimeMillis() - this.sessionStartMs) / 60000.0;
      double speedMult = sessionMin < 5.0 ? 0.92 : (sessionMin > 35.0 ? 0.94 : 1.0);
      fittsMs /= speedMult;

      if (panicMode || urgent || overVoid) {
         fittsMs = Math.min(fittsMs, urgent ? 95.0 : 145.0);
         this.reactionWaitTicks = 0;
      } else {
         fittsMs = Math.max(95.0, Math.min(240.0, fittsMs));
         this.reactionWaitTicks = 0;
      }

      // Для крупных фликов (> 35°) минимум ~2 тика на Minimum Jerk, чтобы не палиться по 1-тиковым поворотам
      double minDuration = angularDist > 35.0 ? (urgent ? 1.8 : 2.2) : 1.0;
      this.plannedDurationTicks = Math.max(minDuration, fittsMs / 50.0);

      if (!panicMode && !urgent && angularDist > 45.0) {
         double signYaw = Math.signum(MathHelper.wrapAngleTo180_float(targetYaw - curYaw));
         double signPitch = Math.signum(targetPitch - curPitch);
         double ratio = ThreadLocalRandom.current().nextDouble(0.03, 0.07);
         this.overshootYaw = (float)(signYaw * angularDist * ratio);
         this.overshootPitch = (float)(signPitch * Math.abs(targetPitch - curPitch) * ratio);
      } else {
         this.overshootYaw = 0.0F;
         this.overshootPitch = 0.0F;
      }

      if (!overVoid && !urgent && missChancePercent > 0.0 && ThreadLocalRandom.current().nextDouble(0.0, 100.0) < missChancePercent) {
         double sideSign = ThreadLocalRandom.current().nextBoolean() ? 1.0 : -1.0;
         this.missOffsetYaw = (float)(sideSign * ThreadLocalRandom.current().nextDouble(2.2, 4.8));
         this.missOffsetPitch = (float)ThreadLocalRandom.current().nextDouble(-2.2, 2.2);
         this.missHoldTicks = ThreadLocalRandom.current().nextInt(1, 3);
      } else {
         this.missOffsetYaw = 0.0F;
         this.missOffsetPitch = 0.0F;
         this.missHoldTicks = 0;
      }
   }

   private double computeSessionDriftScale(boolean urgent) {
      if (urgent) {
         return 0.14;
      }
      double sessionMin = (System.currentTimeMillis() - this.sessionStartMs) / 60000.0;
      if (sessionMin < 5.0) {
         return 0.45;
      }
      if (sessionMin > 35.0) {
         return 0.55;
      }
      return 0.30;
   }
}