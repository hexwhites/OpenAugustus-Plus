package net.augustus.modules.latency;

import java.awt.Color;
import java.util.ArrayList;
import net.augustus.ClientManagers;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.modules.latency.helper.TimerRangeV4State;
import net.augustus.events.EventGameLoop;
import net.augustus.events.EventMoveInput;
import net.augustus.events.MoveInputStage;
import net.augustus.events.listeners.GameLoopListener;
import net.augustus.settings.BooleanValue;
import net.augustus.settings.DoubleValue;
import net.augustus.settings.StringValue;
import net.augustus.utils.TimeHelper;
import net.augustus.utils.combat.CombatTargetUtil;
import net.augustus.utils.player.PlayerUtil;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

public class TimerRangeV3 extends Module implements GameLoopListener {
   public final DoubleValue maxTicks;
   public final DoubleValue maxTargetHurtTime;
   public final DoubleValue partialTicks;
   public final DoubleValue additionalTicks;
   public final DoubleValue threshold;
   public final DoubleValue tickDelay;
   public final StringValue snapConditions;
   public final BooleanValue debug;
   private final TimeHelper tickDelayTimer;
   private TimerRangeV4State timerRangeV4State;
   private int plannedTeleportTicks;
   private int plannedAdditionalTicks;

   public static boolean teleporting = false;
   public static boolean click = false;
   public static int balance = 0;

   public TimerRangeV3() {
      super("TimerRangeV4", "ZeitDistanzV4", new Color(23, 233, 123), Categorys.LATENCY);
      this.maxTicks = new DoubleValue(this, "MaxTicks", 4.0, 0.0, 20.0, 0);
      this.maxTargetHurtTime = new DoubleValue(this, "MaxTargetHurtTime", 4.0, 0.0, 10.0, 0);
      this.partialTicks = new DoubleValue(this, "PartialTicks", 0.0, 0.0, 2.5, 1);
      this.additionalTicks = new DoubleValue(this, "AdditionalTicks", 1.0, 0.0, 5.0, 0);
      this.threshold = new DoubleValue(this, "Threshold", 50.0, 0.0, 100.0, 0);
      this.tickDelay = new DoubleValue(this, "TickDelay", 0.0, 0.0, 20.0, 0);
      this.snapConditions = new StringValue(this, "SnapConditions", "ToClick", new String[]{"ToClick", "ToTeleport"});
      this.debug = new BooleanValue(this, "Debug", false);
      this.tickDelayTimer = new TimeHelper();
      this.timerRangeV4State = TimerRangeV4State.NOTHING;
      this.plannedTeleportTicks = 0;
      this.plannedAdditionalTicks = 0;
   }

   @Override
   public void onEnable() {
      this.timerRangeV4State = TimerRangeV4State.NOTHING;
      this.plannedTeleportTicks = 0;
      this.plannedAdditionalTicks = 0;
      balance = 0;
      click = false;
      teleporting = false;
   }

   @Override
   public void onDisable() {
      this.timerRangeV4State = TimerRangeV4State.NOTHING;
      this.plannedTeleportTicks = 0;
      this.plannedAdditionalTicks = 0;
      balance = 0;
      click = false;
      teleporting = false;
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte) 16);
   }

   @Override
   public void onGameLoop(EventGameLoop event) {
      EntityLivingBase target = CombatTargetUtil.getActiveTarget();
      event.setAllowSkipRender(false);
      int elapsedTicks = event.getElapsedTicks();

      if (this.timerRangeV4State == TimerRangeV4State.TELEPORT) {
         int planned = Math.max(1, this.plannedTeleportTicks);
         event.setElapsedTicks(planned);
         balance = planned + this.plannedAdditionalTicks;
         click = true;
         teleporting = false;
         this.tickDelayTimer.reset();
         this.timerRangeV4State = TimerRangeV4State.FREEZE;
         if (this.debug.getValue()) {
            this.sendChatMessage2("TeleportTicks " + planned + " Balance " + balance);
         }
      } else if (this.timerRangeV4State == TimerRangeV4State.FREEZE) {
         if (balance > 0) {
            event.setElapsedTicks(0);
            event.setRenderPartialTicks((float)this.partialTicks.getValue());
            event.setSkipRender(true);
            if (target != null && target.hurtTime > 0) {
               target.hurtTime = Math.max(0, target.hurtTime - elapsedTicks);
            }

            balance = Math.max(0, balance - elapsedTicks);
            if (balance == 0) {
               this.timerRangeV4State = TimerRangeV4State.NOTHING;
            }
         } else {
            this.timerRangeV4State = TimerRangeV4State.NOTHING;
         }
      } else if (elapsedTicks >= 1) {
         if (click) {
            if (target != null && mc.objectMouseOver != null && mc.objectMouseOver.entityHit == target) {
               mc.leftClickCounter = 0;
               mc.clickMouse();
            }

            click = false;
         } else {
            this.detectTeleport(target);
         }
      }
   }

   private void detectTeleport(EntityLivingBase target) {
      if (target == null
          || mc.thePlayer.motionX == 0.0 && mc.thePlayer.motionZ == 0.0
          || target.hurtTime > this.maxTargetHurtTime.getValue()
          || !this.tickDelayTimer.reached(this.tickDelay.getValue() * 50.0)) {
         return;
      }

      Vec3 serverDelta = new Vec3(target.realPosX, target.realPosY, target.realPosZ).subtract(target.getPositionVector());
      AxisAlignedBB box = target.getEntityBoundingBox().offset(serverDelta.xCoord, serverDelta.yCoord, serverDelta.zCoord).expand((double) target.getCollisionBorderSize(), (double) target.getCollisionBorderSize(), (double) target.getCollisionBorderSize());
      if (this.getDistanceToBox(box) <= 3.0) {
         return;
      }

      int n = (int) this.maxTicks.getValue();
      ArrayList trajectory = PlayerUtil.predictPlayerTrajectory(
          n,
          mc.thePlayer,
          mc.thePlayer.posX,
          mc.thePlayer.posY,
          mc.thePlayer.posZ,
          new EventMoveInput(
              mc.thePlayer.movementInput.moveStrafe,
              mc.thePlayer.movementInput.moveForward,
              mc.thePlayer.movementInput.jump,
              mc.thePlayer.movementInput.sneak,
              MoveInputStage.PRE
          )
      );
      int teleportTicks = 0;
      double factor = this.threshold.getValue() / 100.0;

      for (int times = 0; times <= n; times++) {
         Vec3 eyes = this.getPredictedEyePosition(times, trajectory);
         double distance = eyes.distanceTo(this.clampVecIntoBox(box, eyes));
         if (distance < 2.0 + factor) {
            break;
         }

         if (distance > 3.0) {
            continue;
         }

         teleportTicks = times;
         break;
      }

      if (teleportTicks == 0) {
         return;
      }

      teleporting = true;
      this.plannedTeleportTicks = teleportTicks;
      this.plannedAdditionalTicks = (int) this.additionalTicks.getValue();
      this.timerRangeV4State = TimerRangeV4State.TELEPORT;
   }

   private Vec3 getPredictedEyePosition(int times, ArrayList trajectory) {
      if (times <= 0) {
         return mc.thePlayer.getPositionEyes(1.0F);
      } else {
         Vec3 vec = (Vec3) trajectory.get(times - 1);
         return new Vec3(vec.xCoord, vec.yCoord + (double) mc.thePlayer.getEyeHeight(), vec.zCoord);
      }
   }

   private Vec3 clampVecIntoBox(AxisAlignedBB box, Vec3 vec) {
      return new Vec3(
          MathHelper.clamp_double(vec.xCoord, box.minX, box.maxX),
          MathHelper.clamp_double(vec.yCoord, box.minY, box.maxY),
          MathHelper.clamp_double(vec.zCoord, box.minZ, box.maxZ)
      );
   }

   private double getDistanceToBox(AxisAlignedBB box) {
      Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
      return eyes.distanceTo(this.clampVecIntoBox(box, eyes));
   }

   public static boolean isWorking() {
      return click || balance > 0 || teleporting;
   }

   public static boolean needSnap() {
      TimerRangeV3 timerRangeV3 = ClientManagers.moduleManager.timerRangeV3;

      if (timerRangeV3.isToggled()) {
         switch (timerRangeV3.snapConditions.getSelectedValue()) {
            case "ToTeleport":
               return teleporting || balance > 0;
            case "ToClick":
               return click;
            default:
               return false;
         }
      }
      return false;
   }
}
