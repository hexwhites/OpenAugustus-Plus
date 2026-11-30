package net.augustus.modules.world;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.augustus.Augustus;
import net.augustus.ClientManagers;
import net.augustus.events.EventClick;
import net.augustus.events.EventMove;
import net.augustus.events.EventMoveInput;
import net.augustus.events.EventUpdate;
import net.augustus.events.listeners.ClickListener;
import net.augustus.events.listeners.MoveInputListener;
import net.augustus.events.listeners.MoveListener;
import net.augustus.events.listeners.RayCastListener;
import net.augustus.events.listeners.SilentSlotListener;
import net.augustus.events.listeners.TickListener;
import net.augustus.events.listeners.UpdateListener;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.modules.combat.KillAura;
import net.augustus.modules.world.clutch.ClutchAimEngine;
import net.augustus.modules.world.scaffold.BlockPlacementData;
import net.augustus.settings.BooleanValue;
import net.augustus.settings.DoubleValue;
import net.augustus.settings.RangeSetting;
import net.augustus.settings.StringValue;
import net.augustus.utils.MoveUtil;
import net.augustus.utils.player.PlayerUtil;
import net.augustus.utils.player.SilentSlotManager;
import net.augustus.utils.rotation.MoveFixMode;
import net.augustus.utils.rotation.RayCastUtil;
import net.augustus.utils.rotation.Rotation;
import net.augustus.utils.world.BlockUtil;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockFalling;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockSlime;
import net.minecraft.block.BlockTNT;
import net.minecraft.block.BlockWeb;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemEnderPearl;
import net.minecraft.item.ItemFireball;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

public class Clutch extends Module
   implements TickListener,
   UpdateListener,
   RayCastListener,
   ClickListener,
   SilentSlotListener,
   MoveInputListener,
   MoveListener {

   private enum State {
      IDLE,
      CLUTCHING,
      BACK_AIM
   }

   private static final int ROTATION_PRIORITY = -5;
   private static final int SLOT_PRIORITY = -5;
   private static final double SAFE_REACH = 4.38;
   private static final int SIM_DEFAULT_TICKS = 22;
   private static final int SIM_HIGH_SPEED_TICKS = 36;

   public final DoubleValue onBlock;
   public final BooleanValue backAim;
   public final DoubleValue missChance;
   public final RangeSetting slotReturnDelay;
   public final StringValue moveFix;
   public final BooleanValue preventInstantReverse;
   public final BooleanValue panicMode;
   public final BooleanValue safeSneak;
   public final BooleanValue jump;
   public final DoubleValue maxSaveBlocks;

   private final ClutchAimEngine aimEngine;
   private State state;
   private boolean overVoid;
   private boolean urgentFall;
   private int activeBlockSlot;
   private long slotHoldUntilMs;
   private long lastThrowItemMs;
   private long fireballGraceUntilMs;
   private int placedBlocksThisSave;
   private boolean maxBlocksReached;
   private int groundExitTicks;
   private int safeAirTicks;
   private int safeSneakTicksRemaining;
   private boolean autoJumpPending;
   private int backAimTicks;
   private boolean startReturnNextTick;
   private BlockPlacementData targetPlacement;
   private BlockPos lastPlacedBlockPos;
   private Rotation desiredRotation;

   public Clutch() {
      super("Clutch", "Retter", new Color(72, 186, 134), Categorys.WORLD);
      this.onBlock = new DoubleValue(this, "OnBlock", 3.0, 1.0, 15.0, 1);
      this.backAim = new BooleanValue(this, "BackAim", true);
      this.missChance = new DoubleValue(this, "MissChance", 2.0, 0.0, 50.0, 1);
      this.slotReturnDelay = new RangeSetting(this, "SlotReturnDelay", 130.0, 230.0, 0.0, 1000.0, 0);
      this.moveFix = (StringValue)new StringValue(this, "ClutchMoveFix", "Advanced", new String[]{"None", "Default", "Advanced"}).withDisplayName("MoveFix");
      this.preventInstantReverse = (BooleanValue)((BooleanValue)new BooleanValue(this, "ClutchPreventInstantReverse", true)
            .withDisplayName("PreventInstantReverse"))
         .withVisibility(() -> !this.moveFix.getSelectedValue().equals("None"));
      this.panicMode = (BooleanValue)new BooleanValue(this, "ClutchPanicMode", true).withDisplayName("PanicMode");
      this.safeSneak = (BooleanValue)new BooleanValue(this, "ClutchSafeSneak", true).withDisplayName("SafeSneak");
      this.jump = (BooleanValue)new BooleanValue(this, "ClutchJump", false).withDisplayName("Jump");
      this.maxSaveBlocks = new DoubleValue(this, "ClutchMaxSaveBlocks", 5.0, 1.0, 16.0, 0).named("MaxSaveBlocks");

      this.aimEngine = new ClutchAimEngine();
      this.resetAllState();
   }

   @Override
   public void onEnable() {
      this.resetAllState();
   }

   @Override
   public void onDisable() {
      if (SilentSlotManager.isOwnedBy(this)) {
         SilentSlotManager.resetSlot(SilentSlotManager.realHotbarSlot);
      }
      this.resetAllState();
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)40);
      this.toggleEventSubscription((byte)43);
      this.toggleEventSubscription((byte)29);
      this.toggleEventSubscription((byte)7);
      this.toggleEventSubscription((byte)34);
      this.toggleEventSubscription((byte)21, (byte)5);
      this.toggleEventSubscription((byte)28);
   }

   public boolean isActivelyClutching() {
      return this.isToggled() && this.state == State.CLUTCHING;
   }

   private void resetAllState() {
      this.state = State.IDLE;
      this.overVoid = false;
      this.urgentFall = false;
      this.activeBlockSlot = -1;
      this.slotHoldUntilMs = 0L;
      this.lastThrowItemMs = 0L;
      this.fireballGraceUntilMs = 0L;
      this.placedBlocksThisSave = 0;
      this.maxBlocksReached = false;
      this.groundExitTicks = 0;
      this.safeAirTicks = 0;
      this.safeSneakTicksRemaining = 0;
      this.autoJumpPending = false;
      this.backAimTicks = 0;
      this.startReturnNextTick = false;
      this.targetPlacement = null;
      this.lastPlacedBlockPos = null;
      this.desiredRotation = null;
      this.aimEngine.reset();
   }

   @Override
   public void onTick() {
      if (mc.thePlayer == null || mc.theWorld == null) {
         return;
      }

      if (!mc.playerController.gameIsSurvivalOrAdventure()
         || mc.currentScreen != null
         || mc.thePlayer.capabilities.isFlying
         || mc.thePlayer.isOnLadder()
         || mc.thePlayer.isInWater()
         || mc.thePlayer.isInLava()) {
         this.releaseSlotIfExpired(true);
         if (this.state != State.IDLE) {
            this.finishToIdle();
         }
         return;
      }

      // Не срываем фаербол-прыжки и бросок пёрла игрока
      long now = System.currentTimeMillis();
      int realSlot = SilentSlotManager.realHotbarSlot;
      ItemStack realHeld = (realSlot >= 0 && realSlot < 9) ? mc.thePlayer.inventory.mainInventory[realSlot] : mc.thePlayer.inventory.getCurrentItem();
      boolean holdingThrowUtility = realHeld != null && (realHeld.getItem() instanceof ItemFireball || realHeld.getItem() instanceof ItemEnderPearl);
      if (holdingThrowUtility) {
         this.lastThrowItemMs = now;
         if (mc.gameSettings.keyBindUseItem.isKeyDown()) {
            this.fireballGraceUntilMs = Math.max(this.fireballGraceUntilMs, now + 1800L);
         }
      }
      if (mc.thePlayer.motionY > 0.46 && (holdingThrowUtility || now - this.lastThrowItemMs <= 1800L)) {
         this.fireballGraceUntilMs = Math.max(this.fireballGraceUntilMs, now + 1500L);
      }

      boolean fireballGrace = (holdingThrowUtility || now < this.fireballGraceUntilMs)
         && mc.thePlayer.motionY > -0.30
         && mc.thePlayer.fallDistance < 2.2F;

      if (fireballGrace) {
         this.releaseSlotIfExpired(true);
         if (this.state == State.CLUTCHING) {
            this.transitionToBackAim();
         }
         this.updateSuffixText();
         return;
      }

      this.updateSuffixText();
      this.activeBlockSlot = this.findBestBlockSlot();

      TrajectoryAssessment traj = this.assessTrajectoryDanger();
      boolean voidDanger = traj.voidDanger;
      double expectedFall = traj.expectedFall;
      boolean fallDanger = traj.fallDanger;

      this.overVoid = voidDanger;
      double horizSpeed = Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ);
      this.urgentFall = voidDanger
         || mc.thePlayer.motionY < -0.40
         || (fallDanger && horizSpeed > 0.21)
         || (mc.thePlayer.fallDistance > 1.6F && expectedFall >= this.onBlock.getValue());

      if (this.state == State.IDLE) {
         this.releaseSlotIfExpired(false);
         if (fallDanger && this.activeBlockSlot >= 0) {
            this.enterClutchState();
         } else {
            return;
         }
      }

      if (this.state == State.CLUTCHING) {
         if (this.activeBlockSlot < 0) {
            this.transitionToBackAim();
            return;
         }

         boolean movingInput = Math.abs(mc.thePlayer.movementInput.rawMoveForward) > 0.05F
            || Math.abs(mc.thePlayer.movementInput.rawMoveStrafe) > 0.05F;
         boolean shouldWallJump = this.jump.getValue()
            && this.placedBlocksThisSave > 0
            && this.placedBlocksThisSave < (int)this.maxSaveBlocks.getValue()
            && movingInput
            && this.isExposedOverDanger();

         if (mc.thePlayer.onGround && mc.thePlayer.motionY >= -0.08) {
            if (shouldWallJump) {
               this.autoJumpPending = true;
               this.groundExitTicks = 0;
               this.safeAirTicks = 0;
               this.targetPlacement = null;
               return;
            }
            this.autoJumpPending = false;
            this.groundExitTicks++;
            if (this.isSafelyGrounded() || this.groundExitTicks >= 2) {
               this.transitionToBackAim();
               return;
            }
         } else {
            this.groundExitTicks = 0;
            this.autoJumpPending = false;
         }

         // Если мы уже долетели/выровнялись и падение больше не опасно — сразу прекращаем ставить блоки
         if (!fallDanger && !voidDanger) {
            this.safeAirTicks++;
            this.targetPlacement = null;
            if (this.safeAirTicks >= 2 && !shouldWallJump) {
               this.transitionToBackAim();
            }
            return;
         } else {
            this.safeAirTicks = 0;
         }

         // Если мы уже поставили блок и по реальной дуге приземляемся на опору — не спамим блоками сверху
         boolean caughtSafelyInAir = traj.landed && this.placedBlocksThisSave > 0 && traj.ticksToLand <= 8 && !voidDanger && !shouldWallJump;
         if (caughtSafelyInAir) {
            this.targetPlacement = null;
            if (this.safeSneak.getValue() && MoveUtil.isNearEdge(0L) && mc.thePlayer.motionY <= 0.05) {
               this.safeSneakTicksRemaining = Math.max(this.safeSneakTicksRemaining, 2);
            }
            return;
         }

         if (!voidDanger && this.placedBlocksThisSave >= (int)this.maxSaveBlocks.getValue()) {
            this.maxBlocksReached = true;
         }

         if (this.maxBlocksReached && !voidDanger) {
            return;
         }

         this.targetPlacement = this.findBestPlacementData();
         if (this.targetPlacement != null) {
            float[] aimAngles = this.calculateAnglesToVec(this.targetPlacement.getHitVec());
            double distToTarget = mc.thePlayer.getPositionEyes(1.0F).distanceTo(this.targetPlacement.getHitVec());
            Rotation nextRot = this.aimEngine.stepAim(
               this.targetPlacement.getBlockPos(),
               aimAngles[0],
               aimAngles[1],
               distToTarget,
               this.panicMode.getValue(),
               this.urgentFall,
               this.overVoid,
               this.missChance.getValue()
            );
            this.desiredRotation = nextRot;
            ClientManagers.rotationController.requestRotation(nextRot, ROTATION_PRIORITY, this);

            if (this.safeSneak.getValue()
               && !this.jump.getValue()
               && this.placedBlocksThisSave > 0
               && MoveUtil.isNearEdge(0L)
               && mc.thePlayer.motionY <= 0.05) {
               this.safeSneakTicksRemaining = Math.max(this.safeSneakTicksRemaining, 2);
            }
         }
         return;
      }

      if (this.state == State.BACK_AIM) {
         if (fallDanger && this.activeBlockSlot >= 0) {
            this.enterClutchState();
            return;
         }

         if (this.hasKillAuraTarget()) {
            this.finishToIdle();
            return;
         }

         if (!this.backAim.getValue()) {
            this.finishToIdle();
            return;
         }

         float realYaw = Augustus.getInstance().getYawPitchHelper().realYaw;
         float realPitch = Augustus.getInstance().getYawPitchHelper().realPitch;
         Rotation retRot = this.aimEngine.stepReturn(realYaw, realPitch, this.startReturnNextTick);
         this.startReturnNextTick = false;
         this.backAimTicks++;
         this.desiredRotation = retRot;
         ClientManagers.rotationController.requestRotation(retRot, ROTATION_PRIORITY, this);

         double remainingAngle = Math.hypot(MathHelper.wrapAngleTo180_float(realYaw - retRot.yaw), realPitch - retRot.pitch);
         if (remainingAngle < 2.2 || this.backAimTicks >= 12) {
            this.finishToIdle();
         }
      }
   }

   @Override
   public void onUpdate(EventUpdate event) {
      if (this.state == State.IDLE) {
         this.releaseSlotIfExpired(false);
      }
   }

   @Override
   public void onSilentSlot() {
      if (mc.thePlayer == null || mc.theWorld == null) {
         return;
      }

      boolean needSlot = (this.state == State.CLUTCHING && this.activeBlockSlot >= 0)
         || (System.currentTimeMillis() < this.slotHoldUntilMs && this.activeBlockSlot >= 0);

      if (needSlot) {
         if (SilentSlotManager.isOwnedBy(this) && SilentSlotManager.getServerSlot() != this.activeBlockSlot) {
            SilentSlotManager.resetSlot(SilentSlotManager.realHotbarSlot);
         }
         SilentSlotManager.requestSlot(this, SLOT_PRIORITY, this.activeBlockSlot, true);
      } else {
         this.releaseSlotIfExpired(false);
      }
   }

   @Override
   public void onRayCast() {
      // Никаких подмен mc.objectMouseOver — проверка идёт строго по реальному серверному лучу.
   }

   @Override
   public void onClick(EventClick event) {
      if (mc.thePlayer == null || mc.theWorld == null || this.state != State.CLUTCHING || this.targetPlacement == null) {
         return;
      }

      // Если игрок уже стоит ногами на опоре — лишние блоки не ставим
      if (mc.thePlayer.onGround) {
         return;
      }

      if (this.maxBlocksReached && !this.overVoid) {
         return;
      }

      if (!ClientManagers.rotationController.isOwnedBy(this)) {
         return;
      }

      if (this.activeBlockSlot < 0
         || !SilentSlotManager.isOwnedBy(this)
         || SilentSlotManager.getServerSlot() != this.activeBlockSlot
         || SilentSlotManager.getLastResolvedSlot() != this.activeBlockSlot) {
         return;
      }

      ItemStack currentItem = mc.thePlayer.inventory.getCurrentItem();
      if (!isValidClutchBlock(currentItem)) {
         return;
      }

      MovingObjectPosition hit = mc.objectMouseOver;
      if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK || hit.getBlockPos() == null || hit.sideHit == null || hit.hitVec == null) {
         return;
      }

      double reach = Math.min(SAFE_REACH, mc.playerController.getBlockReachDistance());
      if (mc.thePlayer.getPositionEyes(1.0F).distanceTo(hit.hitVec) > reach) {
         return;
      }

      BlockPos supportPos = hit.getBlockPos();
      EnumFacing side = hit.sideHit;
      BlockPos placePos = supportPos.offset(side);

      if (!this.isUsefulRescuePlacement(placePos)) {
         return;
      }

      if (!PlayerUtil.canPlaceBlockAt(currentItem, supportPos, side, hit.hitVec)) {
         return;
      }

      if (!this.panicMode.getValue()) {
         Rotation cur = ClientManagers.rotationController.getCurrentRotation();
         Rotation prev = ClientManagers.rotationController.getPreviousRotation();
         double stepDeg = Math.hypot(MathHelper.wrapAngleTo180_float(cur.yaw - prev.yaw), cur.pitch - prev.pitch);
         if (stepDeg > 22.0) {
            return;
         }
      }

      event.cancel();
      event.setBlockAllClicks(true);

      int oldSize = currentItem.stackSize;
      if (mc.playerController.onPlayerRightClick(mc.thePlayer, mc.theWorld, currentItem, supportPos, side, hit.hitVec)) {
         mc.thePlayer.swingItem();
         this.placedBlocksThisSave++;
         this.lastPlacedBlockPos = placePos;
         this.scheduleSlotReturnTimer();

         if (currentItem.stackSize == 0) {
            mc.thePlayer.inventory.mainInventory[mc.thePlayer.inventory.currentItem] = null;
         } else if (currentItem.stackSize != oldSize || mc.playerController.isInCreativeMode()) {
            mc.entityRenderer.itemRenderer.resetEquippedProgress();
         }
      }
   }

   @Override
   public void onMoveInput3(EventMoveInput event) {
      if (mc.thePlayer == null) {
         return;
      }

      if (this.autoJumpPending && this.state == State.CLUTCHING && mc.thePlayer.onGround) {
         event.setJump(true);
         this.autoJumpPending = false;
      }

      if (this.safeSneak.getValue()
         && !event.isJump()
         && !this.autoJumpPending
         && this.safeSneakTicksRemaining > 0
         && this.state == State.CLUTCHING) {
         event.setSneak(true);
         this.safeSneakTicksRemaining--;
      }

      if ((this.state == State.CLUTCHING || this.state == State.BACK_AIM)
         && ClientManagers.rotationController.isOwnedBy(this)
         && !this.moveFix.getSelectedValue().equals("None")) {
         if (this.moveFix.getSelectedValue().equals("Advanced")) {
            event.setMoveFixMode(MoveFixMode.ADVANCED);
         } else {
            event.setMoveFixMode(MoveFixMode.DEFAULT);
         }

         if (this.preventInstantReverse.getValue()) {
            event.setPreventInstantReverse(true);
         }
      }
   }

   @Override
   public void onMove(EventMove event) {
      if ((this.state == State.CLUTCHING || this.state == State.BACK_AIM)
         && ClientManagers.rotationController.isOwnedBy(this)
         && this.moveFix.getSelectedValue().equals("None")) {
         event.setYaw(Augustus.getInstance().getYawPitchHelper().realYaw);
      }
   }

   @Override
   public void onMove2(EventMove event) {
      if ((this.state == State.CLUTCHING || this.state == State.BACK_AIM)
         && ClientManagers.rotationController.isOwnedBy(this)
         && this.moveFix.getSelectedValue().equals("None")) {
         event.setYaw(Augustus.getInstance().getYawPitchHelper().realYaw);
      }
   }

   private void enterClutchState() {
      this.state = State.CLUTCHING;
      this.placedBlocksThisSave = 0;
      this.maxBlocksReached = false;
      this.groundExitTicks = 0;
      this.safeAirTicks = 0;
      this.autoJumpPending = false;
      this.backAimTicks = 0;
      this.startReturnNextTick = false;
      this.aimEngine.reset();
      this.scheduleSlotReturnTimer();
   }

   private void transitionToBackAim() {
      this.scheduleSlotReturnTimer();
      this.targetPlacement = null;
      this.safeSneakTicksRemaining = 0;
      this.autoJumpPending = false;
      this.groundExitTicks = 0;
      this.safeAirTicks = 0;

      if (this.hasKillAuraTarget() || !this.backAim.getValue()) {
         this.finishToIdle();
      } else {
         this.state = State.BACK_AIM;
         this.backAimTicks = 0;
         this.startReturnNextTick = true;
      }
   }

   private void finishToIdle() {
      this.state = State.IDLE;
      this.placedBlocksThisSave = 0;
      this.maxBlocksReached = false;
      this.groundExitTicks = 0;
      this.safeAirTicks = 0;
      this.safeSneakTicksRemaining = 0;
      this.autoJumpPending = false;
      this.backAimTicks = 0;
      this.targetPlacement = null;
      this.aimEngine.reset();
   }

   private void scheduleSlotReturnTimer() {
      double minMs = Math.min(this.slotReturnDelay.getMinValue(), this.slotReturnDelay.getMaxValue());
      double maxMs = Math.max(this.slotReturnDelay.getMinValue(), this.slotReturnDelay.getMaxValue());
      long delay = (long)(minMs >= maxMs ? minMs : ThreadLocalRandom.current().nextDouble(minMs, maxMs));
      this.slotHoldUntilMs = System.currentTimeMillis() + Math.max(0L, delay);
   }

   private void releaseSlotIfExpired(boolean force) {
      if ((force || System.currentTimeMillis() >= this.slotHoldUntilMs) && SilentSlotManager.isOwnedBy(this)) {
         SilentSlotManager.resetSlot(SilentSlotManager.realHotbarSlot);
      }
   }

   private boolean hasKillAuraTarget() {
      KillAura killAura = ClientManagers.moduleManager.killAura;
      return killAura != null && killAura.isToggled() && killAura.target != null;
   }

   private void updateSuffixText() {
      if (this.state == State.CLUTCHING) {
         this.setSuffix(this.overVoid ? "Void" : "Fall");
      } else if (this.state == State.BACK_AIM) {
         this.setSuffix("Return");
      } else {
         this.setSuffix(String.valueOf(this.onBlock.getValue()));
      }
   }

   private boolean isExposedOverDanger() {
      double px = mc.thePlayer.posX;
      double py = mc.thePlayer.posY;
      double pz = mc.thePlayer.posZ;
      double[][] offsets = new double[][]{{0.9, 0.0}, {-0.9, 0.0}, {0.0, 0.9}, {0.0, -0.9}};
      int exposed = 0;
      for (double[] off : offsets) {
         double sx = px + off[0];
         double sz = pz + off[1];
         if (this.isOverVoidColumnAt(sx, py, sz) || this.estimateDropAt(sx, py, sz) >= this.onBlock.getValue()) {
            exposed++;
         }
      }
      return exposed >= 2;
   }

   private static class TrajectoryAssessment {
      final boolean voidDanger;
      final boolean fallDanger;
      final double expectedFall;
      final boolean landed;
      final double landedY;
      final int ticksToLand;

      TrajectoryAssessment(boolean voidDanger, boolean fallDanger, double expectedFall, boolean landed, double landedY, int ticksToLand) {
         this.voidDanger = voidDanger;
         this.fallDanger = fallDanger;
         this.expectedFall = expectedFall;
         this.landed = landed;
         this.landedY = landedY;
         this.ticksToLand = ticksToLand;
      }
   }

   private TrajectoryAssessment assessTrajectoryDanger() {
      boolean curVoid = this.isOverVoidColumnAt(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ);
      double curDrop = curVoid ? 999.0 : this.estimateDropAt(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ);

      if (mc.thePlayer.onGround) {
         return new TrajectoryAssessment(curVoid, false, curDrop, true, mc.thePlayer.posY, 0);
      }

      double vx = mc.thePlayer.motionX;
      double vy = mc.thePlayer.motionY;
      double vz = mc.thePlayer.motionZ;
      AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox();

      double horizSpeed = Math.hypot(vx, vz);
      int maxSimTicks = horizSpeed > 0.42 ? SIM_HIGH_SPEED_TICKS : SIM_DEFAULT_TICKS;

      float realYaw = Augustus.getInstance().getYawPitchHelper().realYaw;
      float rawStrafe = mc.thePlayer.movementInput.rawMoveStrafe * 0.98F;
      float rawForward = mc.thePlayer.movementInput.rawMoveForward * 0.98F;
      if (mc.thePlayer.isUsingItem() && !mc.thePlayer.isRiding()) {
         rawStrafe *= 0.2F;
         rawForward *= 0.2F;
      }

      float airAccel = mc.thePlayer.isSprinting() ? 0.026F : 0.02F;
      float yawRad = realYaw * (float)Math.PI / 180.0F;
      float sinYaw = MathHelper.sin(yawRad);
      float cosYaw = MathHelper.cos(yawRad);

      boolean landed = false;
      double landedY = box.minY;
      int ticksToLand = maxSimTicks;

      for (int tick = 1; tick <= maxSimTicks; tick++) {
         if (Math.abs(vx) < 0.005) vx = 0.0;
         if (Math.abs(vy) < 0.005) vy = 0.0;
         if (Math.abs(vz) < 0.005) vz = 0.0;

         float inputDist = rawStrafe * rawStrafe + rawForward * rawForward;
         if (inputDist >= 1.0E-4F) {
            inputDist = MathHelper.sqrt_float(inputDist);
            if (inputDist < 1.0F) {
               inputDist = 1.0F;
            }
            float gain = airAccel / inputDist;
            float s = rawStrafe * gain;
            float f = rawForward * gain;
            vx += (double)(s * cosYaw - f * sinYaw);
            vz += (double)(f * cosYaw + s * sinYaw);
         }

         double dx = vx;
         double dy = vy;
         double dz = vz;
         List boxes = mc.theWorld.getCollidingBoundingBoxesCapped(mc.thePlayer, box.addCoord(dx, dy, dz));
         for (Object obj : boxes) {
            dy = ((AxisAlignedBB)obj).calculateYOffset(box, dy);
         }
         box = box.offset(0.0, dy, 0.0);
         boolean hitGround = vy < 0.0 && dy != vy;

         for (Object obj : boxes) {
            dx = ((AxisAlignedBB)obj).calculateXOffset(box, dx);
         }
         box = box.offset(dx, 0.0, 0.0);

         for (Object obj : boxes) {
            dz = ((AxisAlignedBB)obj).calculateZOffset(box, dz);
         }
         box = box.offset(0.0, 0.0, dz);

         if (hitGround) {
            landed = true;
            landedY = box.minY;
            ticksToLand = tick;
            break;
         }

         if (dx != vx) vx = 0.0;
         if (dz != vz) vz = 0.0;
         if (dy != vy) vy = 0.0;

         vy = (vy - 0.08) * 0.9800000190734863;
         vx *= 0.9100000262260437;
         vz *= 0.9100000262260437;
      }

      if (landed) {
         double netDrop = Math.max(0.0, mc.thePlayer.posY - landedY) + (double)mc.thePlayer.fallDistance;
         boolean fallDanger = netDrop >= this.onBlock.getValue();
         return new TrajectoryAssessment(false, fallDanger, netDrop, true, landedY, ticksToLand);
      }

      double endX = (box.minX + box.maxX) * 0.5;
      double endY = box.minY;
      double endZ = (box.minZ + box.maxZ) * 0.5;
      boolean endVoid = this.isOverVoidColumnAt(endX, endY, endZ);
      double totalDrop = endVoid
         ? 999.0
         : (Math.max(0.0, mc.thePlayer.posY - endY) + this.estimateDropAt(endX, endY, endZ));
      boolean fallDanger = endVoid || totalDrop >= this.onBlock.getValue();
      return new TrajectoryAssessment(endVoid, fallDanger, totalDrop, false, endY, maxSimTicks);
   }

   private boolean isSafelyGrounded() {
      if (!mc.thePlayer.onGround || mc.thePlayer.fallDistance > 0.0F) {
         return false;
      }
      AxisAlignedBB footCheck = mc.thePlayer.getEntityBoundingBox().expand(-0.12, 0.0, -0.12).offset(0.0, -0.5, 0.0);
      List boxes = mc.theWorld.getCollidingBoundingBoxesCapped(mc.thePlayer, footCheck);
      return boxes != null && !boxes.isEmpty();
   }

   private boolean isOverVoidColumnAt(double centerX, double posY, double centerZ) {
      double halfW = 0.25;
      double[] sampleX = new double[]{centerX, centerX - halfW, centerX + halfW};
      double[] sampleZ = new double[]{centerZ, centerZ - halfW, centerZ + halfW};
      int startY = Math.min(255, MathHelper.floor_double(posY));

      for (int i = 0; i < sampleX.length; i++) {
         int bx = MathHelper.floor_double(sampleX[i]);
         int bz = MathHelper.floor_double(sampleZ[i]);
         for (int y = startY; y >= 0; y--) {
            BlockPos pos = new BlockPos(bx, y, bz);
            if (BlockUtil.hasCollisionBox(pos)) {
               return false;
            }
         }
      }
      return true;
   }

   private double estimateDropAt(double centerX, double posY, double centerZ) {
      int startY = MathHelper.floor_double(posY);
      double highestFloor = -1.0;
      double halfW = 0.25;

      double[] xs = new double[]{centerX - halfW, centerX, centerX + halfW};
      double[] zs = new double[]{centerZ - halfW, centerZ, centerZ + halfW};

      for (double x : xs) {
         for (double z : zs) {
            int bx = MathHelper.floor_double(x);
            int bz = MathHelper.floor_double(z);
            for (int y = startY; y >= Math.max(0, startY - 40); y--) {
               BlockPos pos = new BlockPos(bx, y, bz);
               if (BlockUtil.hasCollisionBox(pos)) {
                  double topY = (double)(y + 1);
                  if (topY > highestFloor) {
                     highestFloor = topY;
                  }
                  break;
               }
            }
         }
      }

      if (highestFloor < 0.0) {
         return 999.0;
      }
      double remainingDrop = Math.max(0.0, posY - highestFloor);
      return (double)mc.thePlayer.fallDistance + remainingDrop;
   }

   private boolean isUsefulRescuePlacement(BlockPos placePos) {
      double dy = (double)placePos.getY() - mc.thePlayer.posY;
      if (dy > 0.35 || dy < -4.2) {
         return false;
      }
      double dx = (double)placePos.getX() + 0.5 - mc.thePlayer.posX;
      double dz = (double)placePos.getZ() + 0.5 - mc.thePlayer.posZ;
      return Math.hypot(dx, dz) <= 3.9;
   }

   private BlockPlacementData findBestPlacementData() {
      double targetFootX = mc.thePlayer.posX + mc.thePlayer.motionX * 1.5;
      double targetFootY = mc.thePlayer.posY + mc.thePlayer.motionY * 1.5;
      double targetFootZ = mc.thePlayer.posZ + mc.thePlayer.motionZ * 1.5;

      int baseX = MathHelper.floor_double(targetFootX);
      int baseY = MathHelper.floor_double(targetFootY - 0.6);
      int baseZ = MathHelper.floor_double(targetFootZ);

      double reach = Math.min(SAFE_REACH, mc.playerController.getBlockReachDistance());
      Vec3 eyePos = mc.thePlayer.getPositionEyes(1.0F);
      Rotation prevRot = ClientManagers.rotationController.getPreviousRotation();

      ArrayList<BlockPlacementData> candidates = new ArrayList<>();
      AxisAlignedBB playerBox = mc.thePlayer.getEntityBoundingBox();

      for (int dy = 0; dy >= -3; dy--) {
         for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
               BlockPos airPos = new BlockPos(baseX + dx, baseY + dy, baseZ + dz);
               if (!mc.theWorld.isBlockLoaded(airPos)) {
                  continue;
               }
               Block airBlock = mc.theWorld.getBlockState(airPos).getBlock();
               if (!airBlock.getMaterial().isReplaceable()) {
                  continue;
               }

               AxisAlignedBB blockBox = new AxisAlignedBB(
                  (double)airPos.getX(),
                  (double)airPos.getY(),
                  (double)airPos.getZ(),
                  (double)(airPos.getX() + 1),
                  (double)(airPos.getY() + 1),
                  (double)(airPos.getZ() + 1)
               );
               if (playerBox.intersectsWith(blockBox)) {
                  continue;
               }

               for (EnumFacing dirToNeighbor : EnumFacing.values()) {
                  BlockPos supportPos = airPos.offset(dirToNeighbor);
                  if (!BlockUtil.isSolidBlock(supportPos) || !BlockUtil.hasCollisionBox(supportPos)) {
                     continue;
                  }

                  EnumFacing hitFace = dirToNeighbor.getOpposite();
                  Vec3 hitVec = this.findBestVisibleHitVec(supportPos, hitFace, targetFootX, targetFootZ, eyePos, reach);
                  if (hitVec == null) {
                     continue;
                  }

                  float[] ang = this.calculateAnglesToVec(hitVec);
                  MovingObjectPosition ray = RayCastUtil.rayCast(1.0F, ang[0], ang[1]);
                  boolean directRayHit = ray != null
                     && ray.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
                     && ray.getBlockPos() != null
                     && ray.getBlockPos().equals(supportPos)
                     && ray.sideHit == hitFace;

                  double footDist = Math.hypot((double)airPos.getX() + 0.5 - targetFootX, (double)airPos.getZ() + 0.5 - targetFootZ);
                  double heightPenalty = Math.abs((double)airPos.getY() - (targetFootY - 1.0)) * 1.4;
                  double angleCost = Math.hypot(MathHelper.wrapAngleTo180_float(ang[0] - prevRot.yaw), ang[1] - prevRot.pitch) * 0.012;
                  double rayPenalty = directRayHit ? 0.0 : 4.5;
                  double hysteresisBonus = (this.targetPlacement != null && this.targetPlacement.getBlockPos().equals(supportPos)) ? -0.45 : 0.0;

                  double lastPlaceAdjust = 0.0;
                  if (this.lastPlacedBlockPos != null && supportPos.equals(this.lastPlacedBlockPos)) {
                     lastPlaceAdjust = (hitFace == EnumFacing.UP) ? 3.5 : -0.35;
                  }

                  double score = footDist + heightPenalty + angleCost + rayPenalty + hysteresisBonus + lastPlaceAdjust;
                  candidates.add(new BlockPlacementData(supportPos, hitFace, hitVec, score));
               }
            }
         }
      }

      if (candidates.isEmpty()) {
         return null;
      }
      candidates.sort(Comparator.comparingDouble(BlockPlacementData::getScore));
      return candidates.get(0);
   }

   private Vec3 findBestVisibleHitVec(
      BlockPos supportPos,
      EnumFacing face,
      double targetX,
      double targetZ,
      Vec3 eyePos,
      double reach
   ) {
      Vec3 preferred = this.computeAimHitVec(supportPos, face, targetX, targetZ);
      if (eyePos.distanceTo(preferred) <= reach && this.isFaceRaycastHit(supportPos, face, preferred)) {
         return preferred;
      }

      double[] offsets = new double[]{0.5, 0.25, 0.75};
      Vec3 fallback = eyePos.distanceTo(preferred) <= reach ? preferred : null;

      for (double a : offsets) {
         for (double b : offsets) {
            Vec3 candidate = this.buildPointOnFace(supportPos, face, a, b);
            if (eyePos.distanceTo(candidate) > reach) {
               continue;
            }
            if (this.isFaceRaycastHit(supportPos, face, candidate)) {
               return candidate;
            }
            if (fallback == null) {
               fallback = candidate;
            }
         }
      }
      return fallback;
   }

   private boolean isFaceRaycastHit(BlockPos supportPos, EnumFacing face, Vec3 point) {
      float[] ang = this.calculateAnglesToVec(point);
      MovingObjectPosition ray = RayCastUtil.rayCast(1.0F, ang[0], ang[1]);
      return ray != null
         && ray.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
         && ray.getBlockPos() != null
         && ray.getBlockPos().equals(supportPos)
         && ray.sideHit == face;
   }

   private Vec3 buildPointOnFace(BlockPos pos, EnumFacing face, double u, double v) {
      double fx = face.getFrontOffsetX();
      double fy = face.getFrontOffsetY();
      double fz = face.getFrontOffsetZ();

      double x = (double)pos.getX() + (fx != 0.0 ? (fx > 0.0 ? 1.0 : 0.0) : u);
      double y = (double)pos.getY() + (fy != 0.0 ? (fy > 0.0 ? 1.0 : 0.0) : v);
      double z = (double)pos.getZ() + (fz != 0.0 ? (fz > 0.0 ? 1.0 : 0.0) : (fx != 0.0 ? u : v));
      return new Vec3(x, y, z);
   }

   private Vec3 computeAimHitVec(BlockPos supportPos, EnumFacing face, double targetX, double targetZ) {
      double cx = (double)supportPos.getX() + 0.5 + (double)face.getFrontOffsetX() * 0.5;
      double cy = (double)supportPos.getY() + 0.5 + (double)face.getFrontOffsetY() * 0.5;
      double cz = (double)supportPos.getZ() + 0.5 + (double)face.getFrontOffsetZ() * 0.5;

      if (face.getFrontOffsetX() == 0) {
         double ox = MathHelper.clamp_double(targetX - ((double)supportPos.getX() + 0.5), -0.26, 0.26);
         cx += ox;
      }
      if (face.getFrontOffsetZ() == 0) {
         double oz = MathHelper.clamp_double(targetZ - ((double)supportPos.getZ() + 0.5), -0.26, 0.26);
         cz += oz;
      }
      if (face.getFrontOffsetY() == 0) {
         cy += 0.12;
      }
      return new Vec3(cx, cy, cz);
   }

   private float[] calculateAnglesToVec(Vec3 vec) {
      double dx = vec.xCoord - mc.thePlayer.posX;
      double dy = vec.yCoord - (mc.thePlayer.posY + (double)mc.thePlayer.getEyeHeight());
      double dz = vec.zCoord - mc.thePlayer.posZ;
      double horiz = MathHelper.sqrt_double(dx * dx + dz * dz);
      float yaw = (float)(MathHelper.atan2(dz, dx) * 180.0 / Math.PI - 90.0);
      float pitch = (float)(-(MathHelper.atan2(dy, horiz) * 180.0 / Math.PI));
      return new float[]{yaw, MathHelper.clamp_float(pitch, -90.0F, 90.0F)};
   }

   private int findBestBlockSlot() {
      int currentSlot = mc.thePlayer.inventory.currentItem;
      if (currentSlot >= 0 && currentSlot < 9 && isValidClutchBlock(mc.thePlayer.inventory.mainInventory[currentSlot])) {
         return currentSlot;
      }

      int bestSlot = -1;
      int bestCount = -1;
      for (int i = 0; i < 9; i++) {
         ItemStack stack = mc.thePlayer.inventoryContainer.getSlot(i + 36).getStack();
         if (isValidClutchBlock(stack) && stack.stackSize > bestCount) {
            bestCount = stack.stackSize;
            bestSlot = i;
         }
      }
      return bestSlot;
   }

   public static boolean isValidClutchBlock(ItemStack stack) {
      if (stack == null || stack.stackSize <= 0 || !(stack.getItem() instanceof ItemBlock)) {
         return false;
      }
      if (!BlockUtil.isValidScaffoldBlock(stack)) {
         return false;
      }
      Block block = ((ItemBlock)stack.getItem()).getBlock();
      if (block == null || !block.isFullBlock()) {
         return false;
      }
      return !(block instanceof BlockFalling)
         && !(block instanceof BlockTNT)
         && !(block instanceof BlockWeb)
         && !(block instanceof BlockContainer)
         && !(block instanceof BlockLiquid)
         && !(block instanceof BlockSlime);
   }
}