package net.augustus.modules.render;

import java.awt.Color;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.events.listeners.TickListener;
import net.augustus.settings.DoubleValue;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

public class MotionBlur extends Module implements TickListener {
   public final DoubleValue frameMultiplier;

   public MotionBlur() {
       super("MotionBlur", "BewegungsUnschärfe", new Color(50, 168, 151), Categorys.RENDER);
      this.frameMultiplier = new DoubleValue(this, "Frame Multiplier", 50.0, 0.0, 100.0, 1);
   }

   @Override
   public void onEnable() {

   }

   @Override
   public void onDisable() {
      mc.entityRenderer.stopUseShader();
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)40);
   }

   @Override
   public void onTick() {
      try {
         if (mc.entityRenderer.getShaderGroup() == null)
            mc.entityRenderer.loadShader(new ResourceLocation("minecraft", "shaders/post/motion_blur.json"));

         float uniform = (float) (1f - MathHelper.clamp_double(frameMultiplier.getValue() / 100f, 0f, 0.99f));

         mc.entityRenderer.getShaderGroup().getListShaders().get(0).getShaderManager().getShaderUniform("Phosphor").set(uniform, 0f, 0f);
      } catch (Exception ignored) { }
   }
}
