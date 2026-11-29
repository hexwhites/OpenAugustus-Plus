package net.minecraft.client.gui;

import net.augustus.Augustus;
import net.augustus.ClientManagers;
import net.augustus.modules.Module;
import net.augustus.modules.misc.ClientSettings;
import net.augustus.modules.render.CustomClientColor;
import net.augustus.render.RenderUtil;
import net.augustus.utils.animation.AnimationUtil;
import net.augustus.utils.animation.EasingType;
import net.augustus.utils.render.RenderSystemAssetLoader;
import net.augustus.utils.shader.ShaderProgram;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Mouse;

public class GuiButton extends Gui {
   public static final ResourceLocation buttonTextures;
   private static final int SLIDER_KNOB = 0xA4A4A4;
   private static final int TEXT = 0xEEEEEE;
   private static final int TEXT_HOVER = 0xFFFFFF;
   private static final int TEXT_DISABLED = 0x757575;
   private static final float REFERENCE_HEIGHT = 36.0F;
   private static final float SHADOW_MARGIN = 14.0F;
   private static ShaderProgram buttonShader;
   public int width;
   public int height;
   public int xPosition;
   public int yPosition;
   public String displayString;
   public int id;
   public boolean enabled;
   public boolean visible;
   public boolean hovered;
   public boolean forceVanillaStyle;
   private final AnimationUtil hoverAnimation = new AnimationUtil(0.0F, 0.0F, 0.0F, 0.0F);

   public int getButtonWidth() {
      return this.width;
   }

   public void drawButton(Minecraft mc, int n, int n2) {
      if (this.visible) {
         if (!((Module)ClientManagers.moduleManager.invisMode).isToggled() && !this.forceVanillaStyle) {
            FontRenderer fontRendererObj = mc.fontRendererObj;
            boolean wasHovered = this.hovered;
            this.hovered = n >= this.xPosition && n2 >= this.yPosition && n < this.xPosition + this.width && n2 < this.yPosition + this.height;
            if (wasHovered != this.hovered) {
               this.hoverAnimation.start(150, EasingType.easeOutQuad, this.hovered ? 1 : 0, false);
            }

            float hover = this.enabled ? (float)this.hoverAnimation.getEasedProgress() : 0.0F;
            boolean pressed = this.enabled && this.hovered && Mouse.isButtonDown(0);
            GlStateManager.pushMatrix();
            if (pressed) {
               GlStateManager.translate(0.0F, 0.5F * (float)this.height / REFERENCE_HEIGHT, 0.0F);
            }

            this.drawSurface(this.faceColor(hover));
            mc.getTextureManager().bindTexture(buttonTextures);
            this.mouseDragged(mc, n, n2);
            fontRendererObj.drawString(
               this.displayString,
               this.xPosition + (this.width - fontRendererObj.getStringWidth(this.displayString)) / 2,
               this.yPosition + (this.height - 8) / 2,
               this.enabled ? mixColor(TEXT, TEXT_HOVER, hover) : TEXT_DISABLED
            );
            GlStateManager.popMatrix();
         } else {
            FontRenderer fontRendererObj2 = mc.fontRendererObj;
            mc.getTextureManager().bindTexture(buttonTextures);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            this.hovered = n >= this.xPosition && n2 >= this.yPosition && n < this.xPosition + this.width && n2 < this.yPosition + this.height;
            int hoverState = this.getHoverState(this.hovered);
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            GlStateManager.blendFunc(770, 771);
            this.drawTexturedModalRect(this.xPosition, this.yPosition, 0, 46 + hoverState * 20, this.width / 2, this.height);
            this.drawTexturedModalRect(this.xPosition + this.width / 2, this.yPosition, 200 - this.width / 2, 46 + hoverState * 20, this.width / 2, this.height);
            this.mouseDragged(mc, n, n2);
            int n4 = 14737632;
            if (!this.enabled) {
               n4 = 10526880;
            } else if (this.hovered) {
               n4 = 16777120;
            }

            drawCenteredString(fontRendererObj2, this.displayString, this.xPosition + this.width / 2, this.yPosition + (this.height - 8) / 2, n4);
         }
      }
   }

   private int faceColor(float hover) {
      int face = buttonColor();
      if (!this.enabled) {
         return scaleColor(face, 0.75F);
      }

      return mixColor(face, scaleColor(face, 1.1F), hover);
   }

   private static int buttonColor() {
      int color = customColorEnabled() ? ClientManagers.moduleManager.customClientColor.buttonColor.getColorInt(0) : CustomClientColor.DEFAULT_BUTTON_COLOR.getRGB();
      return color & 0xFFFFFF;
   }

   protected static int sliderKnobColor() {
      return customColorEnabled() ? RenderUtil.adjustColorBrightness(Augustus.getInstance().getClientColor(), -0.3) : 0xFF000000 | SLIDER_KNOB;
   }

   private static boolean customColorEnabled() {
      return ClientManagers.moduleManager.customClientColor.isToggled();
   }

   private void drawSurface(int face) {
      float unit = (float)this.height / REFERENCE_HEIGHT;
      float halfWidth = (float)this.width / 2.0F;
      float halfHeight = (float)this.height / 2.0F;
      ClientSettings settings = ClientManagers.moduleManager.clientSettings;
      float radius = settings.roundedButtons.getValue() ? Math.min((float)settings.roundFactor.getValue(), halfHeight) : 0.0F;
      float centerX = (float)this.xPosition + halfWidth;
      float centerY = (float)this.yPosition + halfHeight;
      float extentX = halfWidth + SHADOW_MARGIN * unit;
      float extentY = halfHeight + SHADOW_MARGIN * unit;
      boolean blend = GlStateManager.isBlendEnabled();
      boolean alpha = GlStateManager.isAlphaEnabled();
      boolean texture = GlStateManager.isTexture2DEnabled();
      GlStateManager.enableBlend();
      GlStateManager.disableAlpha();
      GlStateManager.disableTexture2D();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
      ShaderProgram shader = buttonShader();
      shader.bind();
      shader.setUniform2f("halfSize", halfWidth, halfHeight);
      shader.setUniform1f("radius", radius);
      shader.setUniform1f("unit", unit);
      shader.setUniform4f("face", (float)(face >> 16 & 0xFF) / 255.0F, (float)(face >> 8 & 0xFF) / 255.0F, (float)(face & 0xFF) / 255.0F, 1.0F);
      WorldRenderer renderer = Tessellator.getInstance().getWorldRenderer();
      renderer.begin(7, DefaultVertexFormats.POSITION_TEX);
      renderer.pos((double)(centerX - extentX), (double)(centerY + extentY), 0.0).tex((double)(-extentX), (double)extentY).endVertex();
      renderer.pos((double)(centerX + extentX), (double)(centerY + extentY), 0.0).tex((double)extentX, (double)extentY).endVertex();
      renderer.pos((double)(centerX + extentX), (double)(centerY - extentY), 0.0).tex((double)extentX, (double)(-extentY)).endVertex();
      renderer.pos((double)(centerX - extentX), (double)(centerY - extentY), 0.0).tex((double)(-extentX), (double)(-extentY)).endVertex();
      Tessellator.getInstance().draw();
      shader.unbind();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      if (texture) {
         GlStateManager.enableTexture2D();
      }

      if (alpha) {
         GlStateManager.enableAlpha();
      }

      if (!blend) {
         GlStateManager.disableBlend();
      }

      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
   }

   private static ShaderProgram buttonShader() {
      if (buttonShader == null) {
         buttonShader = new ShaderProgram(RenderSystemAssetLoader.loadAssetString("roundrect.vert"), RenderSystemAssetLoader.loadAssetString("button.frag"));
      }

      return buttonShader;
   }

   private static int scaleColor(int color, float factor) {
      int r = Math.min(255, Math.round((float)(color >> 16 & 0xFF) * factor));
      int g = Math.min(255, Math.round((float)(color >> 8 & 0xFF) * factor));
      int b = Math.min(255, Math.round((float)(color & 0xFF) * factor));
      return r << 16 | g << 8 | b;
   }

   private static int mixColor(int from, int to, float progress) {
      int r = Math.round((float)(from >> 16 & 0xFF) + (float)((to >> 16 & 0xFF) - (from >> 16 & 0xFF)) * progress);
      int g = Math.round((float)(from >> 8 & 0xFF) + (float)((to >> 8 & 0xFF) - (from >> 8 & 0xFF)) * progress);
      int b = Math.round((float)(from & 0xFF) + (float)((to & 0xFF) - (from & 0xFF)) * progress);
      return r << 16 | g << 8 | b;
   }

   public GuiButton(int n, int n2, int n3, String str) {
      this(n, n2, n3, 200, 20, str, false);
   }

   public void drawButtonForegroundLayer(int n, int n2) {
   }

   static {
      String str = "textures/gui/widgets.png";
      buttonTextures = new ResourceLocation(str);
   }

   public boolean isMouseOver() {
      return this.hovered;
   }

   public GuiButton(int n, int n2, int n3, int n4, int n5, String str, boolean flag) {
      this.width = 200;
      this.height = 20;
      this.enabled = true;
      this.visible = true;
      this.id = n;
      this.xPosition = n2;
      this.yPosition = n3;
      this.width = n4;
      this.height = n5;
      this.displayString = str;
      this.forceVanillaStyle = flag;
   }

   public void playPressSound(SoundHandler soundHandler) {
      ClientSettings.playButtonClickSound();
   }

   public int getHeight() {
      return this.height;
   }

   public GuiButton(int n, int n2, int n3, int n4, int n5, String str) {
      this(n, n2, n3, n4, n5, str, false);
   }

   public void mouseDragged(Minecraft mc, int n, int n2) {
   }

   public void setHeight(int n) {
      this.height = n;
   }

   public boolean mousePressed(Minecraft mc, int n, int n2) {
      return this.enabled && this.visible && n >= this.xPosition && n2 >= this.yPosition && n < this.xPosition + this.width && n2 < this.yPosition + this.height;
   }

   public void setWidth(int n) {
      this.width = n;
   }

   public void mouseReleased(int n, int n2) {
   }

   public int getHoverState(boolean flag) {
      byte b = 1;
      if (!this.enabled) {
         b = 0;
      } else if (flag) {
         b = 2;
      }

      return b;
   }
}
