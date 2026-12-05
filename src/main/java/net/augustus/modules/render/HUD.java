package net.augustus.modules.render;

import java.awt.Color;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.utils.render.ShaderRenderPass;
import net.augustus.font.DynamicFontUtil;
import net.augustus.events.listeners.RenderListener;
import net.augustus.settings.BlurShadowSettings;
import net.augustus.font.CustomFontUtil;
import net.augustus.render.RenderPassTask;
import net.augustus.ClientManagers;
import net.augustus.settings.ColorSetting;
import net.augustus.font.FontManager;
import net.augustus.render.RenderUtil;
import net.augustus.utils.render.ColorUtil;
import net.augustus.utils.render.BlurShadowManager;
import net.augustus.Augustus;
import net.augustus.ui.GuiIngameHook;
import net.augustus.settings.SettingVisibilityCondition;
import net.augustus.settings.BooleanValue;
import net.augustus.settings.StringValue;
import net.augustus.settings.DoubleValue;
import net.augustus.settings.MultiOptionSetting;
import net.augustus.settings.options.HudElementOption;
import net.augustus.utils.render.GlStateSaver;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.augustus.utils.network.ServerPingUtil;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

public class HUD extends Module implements RenderListener {
   public final StringValue mode;
   public final StringValue side;
   public final StringValue casing;
   private final DoubleValue xPos;
   private final DoubleValue yPos;
   private final DoubleValue scale;
   public final DoubleValue size;
   private final DoubleValue newFontSize;
   private final MultiOptionSetting elements;
   private final StringValue font;
   private final ColorSetting color2;
   private final ColorSetting infoColor;
   private final BooleanValue backGround;
   private final BooleanValue roundedBackGround;
   private final DoubleValue roundFactor;
   private final DoubleValue pillRoundFactor;
   private final ColorSetting backgroundColor;
   private final BlurShadowSettings hud;
   private final String upperCaseClientName;
   private final String lowerCaseClientName;
   private final ResourceLocation augustusTexture;
   private final ResourceLocation augustusTexture2;
   private final ResourceLocation augustusTexture3;
   private final ResourceLocation augustusTexture4;
   private int lastSimpleFontSize;
   private static final String OPEN_AUGUSTUS_PLUS = "OpenAugustus+";
   // Measurements of Gothaj's "Modern" watermark, in its GUI units.
   private static final float PILL_HEIGHT = 12.0F;
   private static final float PILL_GAP = 4.0F;
   private static final float PILL_PADDING = 3.0F;
   private static final float PILL_TITLE_GAP = 2.0F;
   private static final float PILL_TITLE_FONT = 16.0F;
   private static final float PILL_TEXT_FONT = 14.0F;
   private static final int HEAD_ARC_SEGMENTS = 8;
   private static final float[] HEAD_ARC_COS = new float[HEAD_ARC_SEGMENTS + 1];
   private static final float[] HEAD_ARC_SIN = new float[HEAD_ARC_SEGMENTS + 1];
   private final Pill[] pills = new Pill[6];
   private final float[] headOutline = new float[8 * (HEAD_ARC_SEGMENTS + 3)];
   private final Map<String, DynamicFontUtil[]> pillFonts = new HashMap<>();
   private final GlStateSaver glStateSaver = GlStateSaver.create();
   private String pillFontName;
   private DynamicFontUtil pillTitleFont;
   private DynamicFontUtil pillTextFont;

   static {
      for (int k = 0; k <= HEAD_ARC_SEGMENTS; k++) {
         double angle = Math.PI / 2.0 * (double)k / (double)HEAD_ARC_SEGMENTS;
         HEAD_ARC_COS[k] = (float)Math.cos(angle);
         HEAD_ARC_SIN[k] = (float)Math.sin(angle);
      }
   }

   public HUD() {
       super("HUD", "ÜberlagerungsElemente", new Color(75, 166, 91), Categorys.RENDER);
      this.mode = new StringValue(
         this, "Mode", "Basic", new String[]{"None", "Basic", "Other", "Simple", "Ausustus", "Xave", "Augustus", "Amogus", "Logo", "Fanart", OPEN_AUGUSTUS_PLUS}
      );
      this.side = (StringValue)new StringValue(this, "Side", "Left", new String[]{"Left", "Right"}).withVisibility(() -> this.isSideVisible());
      StringValue booleansSetting2 = new StringValue(this, "Casing", "Default", new String[]{"Default", "UpperCase", "LowerCase"});
      SettingVisibilityCondition condition2 = () -> {
         return this.mode.getSelectedValue().equals("Simple");
      };
      this.casing = (StringValue)booleansSetting2.withVisibility(condition2);
      this.xPos = new DoubleValue(this, "X-Pos", 0.0, 0.0, 100.0, 2).visibleWhen(() -> this.isPosXVisible());
      this.yPos = new DoubleValue(this, "Y-Pos", 0.0, 0.0, 100.0, 2).visibleWhen(() -> this.isPosYVisible());
      this.scale = new DoubleValue(this, "Scale", 2.0, 1.0, 4.0, 2).visibleWhen(() -> this.isScaleVisible());
      this.size = new DoubleValue(this, "Size", 0.6, 0.01, 2.0, 2).visibleWhen(() -> this.isImageLogoMode());
      DoubleValue stringValue6 = new DoubleValue(this, "NewFontSize", 33.0, 16.0, 80.0, 0).named("Size");
      SettingVisibilityCondition condition7 = () -> {
         return this.mode.getSelectedValue().equals("Simple");
      };
      this.newFontSize = stringValue6.visibleWhen(condition7);
      this.elements = new MultiOptionSetting(this, "Elements", HudElementOption.values()).visibleWhen(() -> this.isOpenAugustusPlusMode());
      this.font = (StringValue)new StringValue(this, "Font", "Rubik", FontManager.getFontOptions()).withVisibility(() -> this.isOpenAugustusPlusMode());
      this.color2 = (ColorSetting)new ColorSetting(this, "Color", Color.white).withVisibility(() -> this.isTextColorVisible());
      this.infoColor = (ColorSetting)new ColorSetting(this, "InfoColor", new Color(190, 190, 190)).withVisibility(() -> this.isOpenAugustusPlusMode());
      BooleanValue booleanValue = new BooleanValue(this, "BackGround", true);
      SettingVisibilityCondition condition9 = () -> {
         return this.mode.getSelectedValue().equals("Ausustus")
            || this.mode.getSelectedValue().equals("Other")
            || this.mode.getSelectedValue().equals("Basic")
            || this.mode.getSelectedValue().equals("Simple")
            || this.isOpenAugustusPlusMode();
      };
      this.backGround = (BooleanValue)booleanValue.withVisibility(condition9);
      this.roundedBackGround = (BooleanValue)new BooleanValue(this, "RoundedBackGround", false).withVisibility(() -> this.isRoundedBackgroundVisible());
      this.roundFactor = new DoubleValue(this, "RoundFactor", 2.0, 1.0, 10.0, 0).visibleWhen(() -> this.isRoundFactorVisible());
      this.pillRoundFactor = new DoubleValue(this, "PillRoundFactor", 4.0, 0.0, 6.0, 0)
         .named("RoundFactor")
         .visibleWhen(() -> this.isOpenAugustusPlusMode());
      this.backgroundColor = (ColorSetting)new ColorSetting(this, "BackGroundColor", new Color(0, 0, 0, 100)).withVisibility(() -> this.isBackgroundColorVisible());
      BlurShadowSettings blurShadowSettings2 = new BlurShadowSettings(this, "Hud").withCustomShadowColor(Color.black);
      SettingVisibilityCondition condition13 = () -> {
         return !this.mode.getSelectedValue().equals("None");
      };
      this.hud = (BlurShadowSettings)blurShadowSettings2.withVisibility(condition13);
      this.upperCaseClientName = Augustus.getInstance().getName().toUpperCase(Locale.ROOT);
      this.lowerCaseClientName = Augustus.getInstance().getName().toLowerCase(Locale.ROOT);
      this.augustusTexture = new ResourceLocation("augustus", "pictures/augustus.png");
      this.augustusTexture2 = new ResourceLocation("augustus", "pictures/amogus.png");
      this.augustusTexture3 = new ResourceLocation("augustus", "pictures/logo.png");
      this.augustusTexture4 = new ResourceLocation("augustus", "pictures/fanart.png");
      this.lastSimpleFontSize = 0;

      for (int i = 0; i < this.pills.length; i++) {
         this.pills[i] = new Pill();
      }
   }

   @Override
   public void onEnable() {
      FontManager.reloadCustomFonts();
      this.font.setOptions(FontManager.getFontOptions());
   }

   @Override
   public void onDisable() {
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)32);
   }

   @Override
   public void onRender2(float f, ScaledResolution sr) {
      if (this.isImageLogoMode() && this.hud.isBlurActive()) {
         GL11.glPushMatrix();
         GL11.glScaled((double)(1.0F / (float)sr.getScaleFactor()), (double)(1.0F / (float)sr.getScaleFactor()), 1.0);
         GL11.glTranslated(this.xPos.getValue() / 100.0 * (double)mc.displayWidth, this.yPos.getValue() / 100.0 * (double)mc.displayHeight, 0.0);
         boolean flag = this.side.getSelectedValue().equals("Left");
         double value = this.size.getValue();
         GL11.glScaled(value, value, 1.0);
         ScaledResolution sr2 = new ScaledResolution((double)mc.displayWidth * (1.0 / value), (double)mc.displayHeight * (1.0 / value), (int)value);
         GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
         int n = !this.mode.getSelectedValue().equals("Amogus") && !this.mode.getSelectedValue().equals("Logo") ? 210 : 256;
         int n2 = flag ? -20 : sr2.getScaledWidth() - n;
         mc.getTextureManager()
            .bindTexture(this.mode.getSelectedValue().equals("Augustus") ? this.augustusTexture : (this.mode.getSelectedValue().equals("Logo") ? this.augustusTexture3 : this.augustusTexture2), false);
         mc.ingameGUI.drawTexturedModalRect(n2, -3, 0, 0, n, 256);
         BlurShadowManager.enableBlurOnce();
         BlurShadowManager.disableNormalPass();
         BlurShadowManager.submitRenderTask(false, shaderRenderPass -> mc.ingameGUI.drawTexturedModalRect(n2, -3, 0, 0, n, 256));
         GL11.glScaled(value, value, 1.0);
         GL11.glPopMatrix();
      }
   }

   @Override
   public void onRender(float f, ScaledResolution sr) {
      if (!mc.gameSettings.showDebugInfo) {
         GL11.glPushMatrix();
         GL11.glScaled((double)(1.0F / (float)sr.getScaleFactor()), (double)(1.0F / (float)sr.getScaleFactor()), 1.0);
         GL11.glTranslated(this.xPos.getValue() / 100.0 * (double)mc.displayWidth, this.yPos.getValue() / 100.0 * (double)mc.displayHeight, 0.0);
         boolean isImageLogoMode = this.isImageLogoMode();
         boolean flag = this.side.getSelectedValue().equals("Left");
         double d = isImageLogoMode ? this.size.getValue() : this.scale.getValue();
         if (!this.mode.getSelectedValue().equals("Simple") && !this.isOpenAugustusPlusMode()) {
            GL11.glScaled(d, d, 1.0);
         }

         GlStateManager.disableBlend();
         ScaledResolution sr2 = new ScaledResolution((double)mc.displayWidth * (1.0 / d), (double)mc.displayHeight * (1.0 / d), (int)d);
         FontRenderer fontRendererObj = mc.fontRendererObj;
         switch (this.mode.getSelectedValue()) {
            case "Augustus":
            case "Logo":
            case "Fanart":
            case "Amogus":
               GlStateManager.enableAlpha();
               GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
               int n = this.mode.getSelectedValue().equals("Augustus") ? 210 : 256;
               int n2 = flag ? -20 : sr2.getScaledWidth() - n;
               mc.getTextureManager()
                  .bindTexture(
                     this.mode.getSelectedValue().equals("Augustus")
                        ? this.augustusTexture
                        : (this.mode.getSelectedValue().equals("Logo") ? this.augustusTexture3 : (this.mode.getSelectedValue().equals("Amogus") ? this.augustusTexture2 : this.augustusTexture4))
                  );
               if (this.hud.isShadowActive()) {
                  BlurShadowManager.enableShadowOnce();
               }

               if (!this.hud.isBlurActive()) {
                  BlurShadowManager.enableNormalPassOnce();
               }

               BlurShadowManager.submitRenderTask(true, shaderRenderPass -> mc.ingameGUI.drawTexturedModalRect(n2, -3, 0, 0, n, 256));
               this.updateArrayListOffset((double)((float)(256.0 * d) + 1.0F), 1.0);
               break;
            case "Other":
               GL11.glPushMatrix();
               GL11.glScaled(1.5, 1.5, 1.0);
               this.updateArrayListOffset((double)((int)((double)((float)fontRendererObj.FONT_HEIGHT * 1.75F + 5.0F) * 1.5)), d);
               int stringWidth = fontRendererObj.getStringWidth("A");
               int stringWidth2 = fontRendererObj.getStringWidth("ugustus");
               int colorInt = this.color2.getColorInt((byte)0);
               int colorInt2 = this.backgroundColor.getColorInt((byte)0);
               if (this.backGround.getValue()) {
                  BlurShadowManager.enableOneShotPass(this.hud.isBlurActive(), this.hud.isShadowActive());
               }

               if (flag) {
                  if (this.backGround.getValue()) {
                     BlurShadowManager.submitRenderTask(false, shaderRenderPass2 -> this.renderOtherLeftBackground(colorInt2, stringWidth, stringWidth2, fontRendererObj, shaderRenderPass2));
                  }

                  GL11.glPushMatrix();
                  GL11.glScaled(1.75, 1.75, 1.0);
                  fontRendererObj.drawStringWithShadowOffset("A", 1.0F, 1.0F, colorInt, true, 0.5F);
                  GL11.glPopMatrix();
                  fontRendererObj.drawStringWithShadowOffset("ugustus", (float)stringWidth * 1.75F + 2.0F, (float)(2 + fontRendererObj.FONT_HEIGHT) - 4.0F, colorInt, true, 0.5F);
                  Augustus.getInstance().getClass();
               } else {
                  if (this.backGround.getValue()) {
                     BlurShadowManager.submitRenderTask(false, shaderRenderPass3 -> this.renderOtherRightBackground(colorInt2, sr2, stringWidth, stringWidth2, fontRendererObj, shaderRenderPass3));
                  }

                  GL11.glPushMatrix();
                  GL11.glScaled(1.75, 1.75, 1.0);
                  fontRendererObj.drawStringWithShadowOffset("A", (float)sr2.getScaledWidth() / 1.5F / 1.75F - (float)stringWidth - (float)stringWidth2 / 1.75F - 0.25F, 1.0F, colorInt, true, 0.5F);
                  GL11.glPopMatrix();
                  fontRendererObj.drawStringWithShadowOffset(
                     "ugustus",
                     (float)sr2.getScaledWidth() / 1.5F - 1.75F - (float)stringWidth * 1.5F * 1.75F - (float)stringWidth2 / 1.5F + 4.0F,
                     (float)(2 + fontRendererObj.FONT_HEIGHT) - 4.0F,
                     colorInt,
                     true,
                     0.5F
                  );
               }

               GL11.glPopMatrix();
               break;
            case "Basic":
            case "Ausustus":
               GregorianCalendar instance = (GregorianCalendar)GregorianCalendar.getInstance();
               instance.setTime(new Date());
               int n3 = ClientManagers.moduleManager.protector.isToggled() && ClientManagers.moduleManager.protector.time.getValue() ? ClientManagers.moduleManager.protector.getFakeHour() : instance.get(10);
               String str = instance.get(12) <= 9 ? "0" + instance.get(12) : String.valueOf(instance.get(12));
               str = ClientManagers.moduleManager.protector.isToggled() && ClientManagers.moduleManager.protector.time.getValue() ? String.valueOf(ClientManagers.moduleManager.protector.getFakeMinute()) : str;
               String str2;
               if (instance.get(9) == 0) {
                  str2 = n3 < 9 ? " (0" + n3 + ":" + str + " AM)" : " (" + n3 + ":" + str + " AM)";
               } else {
                  str2 = n3 < 9 ? " (0" + n3 + ":" + str + " PM)" : " (" + n3 + ":" + str + " PM)";
               }

               StringBuilder sb = new StringBuilder();
               String str3;
               if (this.mode.getSelectedValue().equals("Basic")) {
                  str3 = Augustus.getInstance().getName();
               } else {
                  short s = 32427;
                  str3 = "Ausustus";
               }

               String str4 = sb.append(str3).append(" ").append(Augustus.getInstance().getVersion()).toString();
               float stringWidth3 = (float)fontRendererObj.getStringWidth(str4);
               float stringWidth4 = (float)fontRendererObj.getStringWidth(str2);
               this.updateArrayListOffset((double)(fontRendererObj.FONT_HEIGHT + 1), d);
               int rgb = new Color(182, 186, 189).getRGB();
               int colorInt3 = this.color2.getColorInt((byte)0);
               int colorInt4 = this.backgroundColor.getColorInt((byte)0);
               if (this.backGround.getValue()) {
                  BlurShadowManager.enableOneShotPass(this.hud.isBlurActive(), this.hud.isShadowActive());
               }

               boolean value = this.backGround.getValue();
               boolean value2 = this.roundedBackGround.getValue();
               float f2 = value2 && value ? (float)this.roundFactor.getValue() - 1.0F : 0.0F;
               if (flag) {
                  if (value) {
                     BlurShadowManager.submitRenderTask(
                        false,
                        shaderRenderPass4 -> {
                           int n5 = this.hud.resolvePassColor(shaderRenderPass4, ColorUtil.resolvePassColor(shaderRenderPass4, colorInt4));
                           if (value2) {
                              RenderUtil.drawRoundedRect(
                                 0.0F,
                                 0.0F,
                                 stringWidth4 + 1.0F + stringWidth3 + f2 * 2.0F,
                                 (float)(fontRendererObj.FONT_HEIGHT + 1),
                                 (float)this.roundFactor.getValue(),
                                 1,
                                 n5
                              );
                           } else {
                              RenderUtil.drawRect2(0.0F, 0.0F, stringWidth4 + 1.0F + stringWidth3, (float)(fontRendererObj.FONT_HEIGHT + 1), n5);
                           }
                        }
                     );
                  }

                  fontRendererObj.drawStringWithShadowOffset(str4, 0.0F + f2, 1.0F, colorInt3, true, 0.5F);
                  fontRendererObj.drawStringWithShadowOffset(str2, 0.0F + f2 + stringWidth3, 1.0F, rgb, true, 0.5F);
               } else {
                  if (value) {
                     BlurShadowManager.submitRenderTask(
                        false,
                        shaderRenderPass5 -> {
                           int n7 = this.hud.resolvePassColor(shaderRenderPass5, ColorUtil.resolvePassColor(shaderRenderPass5, colorInt4));
                           if (value2) {
                              RenderUtil.drawRoundedRect(
                                 (float)sr2.getScaledWidth() - stringWidth4 - 3.0F - stringWidth3,
                                 0.0F,
                                 (float)sr2.getScaledWidth(),
                                 (float)(fontRendererObj.FONT_HEIGHT + 1),
                                 (float)this.roundFactor.getValue(),
                                 1,
                                 n7
                              );
                           } else {
                              RenderUtil.drawRect2(
                                 (float)sr2.getScaledWidth() - stringWidth4 - 3.0F - stringWidth3,
                                 0.0F,
                                 (float)sr2.getScaledWidth(),
                                 (float)(fontRendererObj.FONT_HEIGHT + 1),
                                 n7
                              );
                           }
                        }
                     );
                  }

                  fontRendererObj.drawStringWithShadowOffset(str4, (float)sr2.getScaledWidth() - stringWidth3 - stringWidth4 - 1.0F - f2, 1.0F, colorInt3, true, 0.5F);
                  fontRendererObj.drawStringWithShadowOffset(str2, (float)sr2.getScaledWidth() - stringWidth4 - 1.0F - f2, 1.0F, rgb, true, 0.5F);
               }
               break;
            case OPEN_AUGUSTUS_PLUS:
               this.renderOpenAugustusPlus(flag, d);
               break;
            case "Xave":
               int colorInt5 = this.color2.getColorInt((byte)0);
               BlurShadowManager.enableOneShotPass(false, this.hud.isShadowActive());
               if (flag) {
                  BlurShadowManager.submitRenderTask(false, shaderRenderPass6 -> {
                     CustomFontUtil esp60 = FontManager.esp60;
                     String upperCaseClientName2 = this.upperCaseClientName;
                     int n9 = this.hud.resolvePassColor(shaderRenderPass6, colorInt5);
                     double d7 = 2.0;
                     esp60.drawStringWithShadow(upperCaseClientName2, 2.0, d7, n9);
                  });
               } else {
                  BlurShadowManager.submitRenderTask(false, shaderRenderPass7 -> this.renderXaveRightText(sr2, colorInt5, shaderRenderPass7));
               }

               GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
               this.updateArrayListOffset((double)FontManager.esp60.getFontHeight() * d + (double)FontManager.esp16.getFontHeight() / 1.25, 1.0);
               break;
            case "Simple":
               int n11 = MathHelper.clamp_int((int)this.newFontSize.getValue(), 1, 300);
               if (this.lastSimpleFontSize != n11) {
                  FontManager.rubikBoldHud.setFontSize(n11);
               }

               String str6;
               if (this.casing.getSelectedValue().equals("UpperCase")) {
                  str6 = this.upperCaseClientName;
               } else if (this.casing.getSelectedValue().equals("LowerCase")) {
                  str6 = this.lowerCaseClientName;
               } else {
                  str6 = Augustus.getInstance().getName();
               }

               this.lastSimpleFontSize = n11;
               int colorInt6 = this.color2.getColorInt((byte)0);
               BlurShadowManager.enableOneShotPass(this.hud.isBlurActive(), this.hud.isShadowActive());
               float stringWidth5 = FontManager.rubikBoldHud.getStringWidth(str6);
               float f3 = FontManager.rubikBoldHud.getStringHeight(str6) * 1.12F;
               if (flag) {
                  if (this.backGround.getValue()) {
                     int colorInt7 = this.backgroundColor.getColorInt((byte)0);
                     float f4 = f3;
                     float f5 = stringWidth5;
                     BlurShadowManager.submitRenderTask(false, shaderRenderPass8 -> {
                        int n14 = this.hud.resolvePassColor(shaderRenderPass8, ColorUtil.resolvePassColor(shaderRenderPass8, colorInt7));
                        if (this.roundedBackGround.getValue()) {
                           RenderUtil.drawRoundedRect(0.0F, 0.0F, f5 + 6.0F, f4, (float)this.roundFactor.getValue(), 1, n14);
                        } else {
                           RenderUtil.drawRect2(0.0F, 0.0F, f5 + 6.0F, f4, n14);
                        }
                     });
                  }

                  BlurShadowManager.enableOneShotPass(false, this.hud.isShadowActive() && !this.backGround.getValue());
                  String str7 = str6;
                  BlurShadowManager.submitRenderTask(false, shaderRenderPass9 -> this.renderSimpleLeftText(str7, colorInt6, shaderRenderPass9));
               } else {
                  if (this.backGround.getValue()) {
                     int colorInt8 = this.backgroundColor.getColorInt((byte)0);
                     BlurShadowManager.submitRenderTask(false, shaderRenderPass10 -> this.renderSimpleRightBackground(colorInt8, stringWidth5, f3, shaderRenderPass10));
                  }

                  BlurShadowManager.enableOneShotPass(false, this.hud.isShadowActive() && !this.backGround.getValue());
                  String str8 = str6;
                  BlurShadowManager.submitRenderTask(false, shaderRenderPass11 -> {
                     DynamicFontUtil rubikBoldHud = FontManager.rubikBoldHud;
                     double d12 = (double)((float)mc.displayWidth - stringWidth5 - 3.0F);
                     int n17 = this.hud.resolvePassColor(shaderRenderPass11, colorInt6);
                     rubikBoldHud.drawString(str8, d12, 0.0, n17);
                  });
               }

               this.updateArrayListOffset((double)f3 + (double)f3 / 1.25, 1.0);
               break;
            default:
               double d18 = 1.0;
               this.updateArrayListOffset(0.0, d18);
         }

         GL11.glPopMatrix();
      } else {
         double d20 = 1.0;
         this.updateArrayListOffset(0.0, d20);
      }

      RenderUtil.resetGlColorState();
   }

   // Port of Gothaj's "Modern" watermark: client name, ping and FPS pills above the head, nickname and time. One Gothaj
   // GUI unit is Scale pixels, so Scale 2 matches Gothaj at GUI scale 2. Everything is placed on whole pixels, which
   // keeps the edges crisp and the fonts at the size they were rasterized for.
   private void renderOpenAugustusPlus(boolean left, double scale) {
      // X-Pos and Y-Pos are percentages, so the offset onRender applied is rarely a whole pixel; snap it so the glyphs
      // stay on the pixel grid.
      double offsetX = this.xPos.getValue() / 100.0 * (double)mc.displayWidth;
      double offsetY = this.yPos.getValue() / 100.0 * (double)mc.displayHeight;
      GL11.glTranslated((double)Math.round(offsetX) - offsetX, (double)Math.round(offsetY) - offsetY, 0.0);
      float unit = (float)scale;
      float height = (float)Math.round(PILL_HEIGHT * unit);
      float gap = (float)Math.round(PILL_GAP * unit);
      this.updatePillFonts(unit);
      float y = gap;
      int count = 0;
      boolean showName = HudElementOption.NAME.isSelected();
      boolean showVersion = HudElementOption.VERSION.isSelected();
      if (showName || showVersion) {
         count = this.addPill(count, showName ? Augustus.getInstance().getName() : null, showVersion ? Augustus.getInstance().getVersion() : null, false, unit);
      }

      if (HudElementOption.PING.isSelected()) {
         count = this.addPill(count, null, ServerPingUtil.getDisplayedPing() + " ms", false, unit);
      }

      if (HudElementOption.FPS.isSelected()) {
         count = this.addPill(count, null, Minecraft.getDebugFPS() + " fps", false, unit);
      }

      int topRowEnd = count;
      if (topRowEnd > 0) {
         this.alignPillRow(0, topRowEnd, y, gap, left);
         y += height + gap;
      }

      if (HudElementOption.HEAD.isSelected()) {
         Pill head = this.pills[count++];
         head.head = true;
         head.width = height;
      }

      if (HudElementOption.NICKNAME.isSelected()) {
         count = this.addPill(count, null, mc.thePlayer != null ? mc.thePlayer.getName() : mc.getSession().getUsername(), true, unit);
      }

      if (HudElementOption.TIME.isSelected()) {
         count = this.addPill(count, null, this.getClockText(), false, unit);
      }

      if (count > topRowEnd) {
         this.alignPillRow(topRowEnd, count, y, gap, left);
         y += height + gap;
      }

      if (count == 0) {
         this.updateArrayListOffset(0.0, 1.0);
         return;
      }

      int pillCount = count;
      boolean background = this.backGround.getValue();
      float radius = Math.min((float)this.pillRoundFactor.getValue() * unit, height / 2.0F);
      int backgroundColor = this.backgroundColor.getColorInt(0);
      int accent = this.color2.getColorInt(0);
      int info = this.infoColor.getColorInt(0);
      BlurShadowManager.enableOneShotPass(this.hud.isBlurActive(), this.hud.isShadowActive());
      BlurShadowManager.submitRenderTask(false, pass -> this.renderPills(pass, pillCount, height, radius, unit, background, backgroundColor, accent, info));
      this.updateArrayListOffset((double)y, 1.0);
   }

   private int addPill(int count, String title, String text, boolean accentText, float unit) {
      Pill pill = this.pills[count];
      pill.head = false;
      pill.title = title;
      pill.text = text;
      pill.accentText = accentText;
      pill.titleWidth = title != null ? this.pillTextWidth(title, true, unit) : 0.0F;
      float width = PILL_PADDING * unit * 2.0F + pill.titleWidth;
      if (text != null) {
         width += this.pillTextWidth(text, false, unit) + (title != null ? PILL_TITLE_GAP * unit : 0.0F);
      }

      pill.width = (float)Math.round(width);
      return count + 1;
   }

   private void alignPillRow(int from, int to, float y, float gap, boolean left) {
      float rowWidth = gap * (float)(to - from - 1);

      for (int i = from; i < to; i++) {
         rowWidth += this.pills[i].width;
      }

      float x = left ? gap : (float)mc.displayWidth - gap - rowWidth;

      for (int i = from; i < to; i++) {
         Pill pill = this.pills[i];
         pill.x = x;
         pill.y = y;
         x += pill.width + gap;
      }
   }

   private void renderPills(ShaderRenderPass pass, int count, float height, float radius, float unit, boolean background, int backgroundColor, int accent, int info) {
      boolean normalPass = pass == ShaderRenderPass.NONE;
      // Blur and glow belong to the rects. Like ArrayList, the text only casts the glow when there are no rects.
      boolean drawText = normalPass || pass == ShaderRenderPass.SHADOW && !background;
      int rectColor = this.hud.resolvePassColor(pass, ColorUtil.resolvePassColor(pass, backgroundColor));

      for (int i = 0; i < count; i++) {
         Pill pill = this.pills[i];
         if (pill.head) {
            if (normalPass) {
               this.drawOwnHead(pill.x, pill.y, height, radius);
            } else if (pass == ShaderRenderPass.SHADOW) {
               this.drawPillRect(pill.x, pill.y, height, height, radius, this.hud.resolvePassColor(pass, -16777216));
            }

            continue;
         }

         if (background) {
            this.drawPillRect(pill.x, pill.y, pill.width, height, radius, rectColor);
         }

         if (drawText) {
            float textX = pill.x + PILL_PADDING * unit;
            if (pill.title != null) {
               float titleY = pill.y + (height - this.pillLineHeight(true, unit)) / 2.0F;
               this.drawPillText(pill.title, textX, titleY, this.hud.resolvePassColor(pass, accent), true, unit);
               textX += pill.titleWidth + PILL_TITLE_GAP * unit;
            }

            if (pill.text != null) {
               float textY = pill.y + (height - this.pillLineHeight(false, unit)) / 2.0F;
               this.drawPillText(pill.text, textX, textY, this.hud.resolvePassColor(pass, pill.accentText ? accent : info), false, unit);
            }
         }
      }
   }

   private void drawPillRect(float x, float y, float width, float height, float radius, int color) {
      if (radius >= 0.5F) {
         RenderUtil.drawRoundedRect(x, y, x + width, y + height, radius, 1, color);
      } else {
         RenderUtil.drawRect2(x, y, x + width, y + height, color);
      }
   }

   private void updatePillFonts(float unit) {
      int titleSize = Math.round(PILL_TITLE_FONT * unit);
      int textSize = Math.round(PILL_TEXT_FONT * unit);
      String fontName = this.font.getSelectedValue();
      if (!fontName.equals(this.pillFontName)) {
         DynamicFontUtil[] fonts = this.pillFonts.get(fontName);
         if (fonts == null) {
            DynamicFontUtil source = FontManager.getDynamicFont(fontName);
            if (source != null) {
               // Own copies: ArrayList sizes the shared instances for itself.
               fonts = new DynamicFontUtil[]{source.copy(titleSize), source.copy(textSize)};
               this.pillFonts.put(fontName, fonts);
            }
         }

         this.pillFontName = fontName;
         this.pillTitleFont = fonts != null ? fonts[0] : null;
         this.pillTextFont = fonts != null ? fonts[1] : null;
      }

      if (this.pillTitleFont != null) {
         this.pillTitleFont.setFontSize(titleSize);
         this.pillTextFont.setFontSize(textSize);
      }
   }

   // The pill fonts are null while the Minecraft font is selected.
   private float pillTextWidth(String text, boolean title, float unit) {
      DynamicFontUtil pillFont = title ? this.pillTitleFont : this.pillTextFont;
      return pillFont != null ? pillFont.getStringWidth(text) : (float)mc.fontRendererObj.getStringWidth(text) * unit;
   }

   private float pillLineHeight(boolean title, float unit) {
      DynamicFontUtil pillFont = title ? this.pillTitleFont : this.pillTextFont;
      return pillFont != null ? pillFont.getFontHeight() : 8.0F * unit;
   }

   private void drawPillText(String text, float x, float y, int color, boolean title, float unit) {
      DynamicFontUtil pillFont = title ? this.pillTitleFont : this.pillTextFont;
      // The HUD is drawn into its own buffer and composited afterwards, so alpha has to accumulate. The rect helpers
      // can leave a blend func that replaces it instead, and a glyph quad drawn that way wipes the rect's alpha in a
      // box around every letter.
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
      if (pillFont != null) {
         pillFont.drawString(text, (double)Math.round(x), (double)Math.round(y), color);
      } else {
         GL11.glPushMatrix();
         GL11.glTranslatef((float)Math.round(x), (float)Math.round(y), 0.0F);
         GL11.glScalef(unit, unit, 1.0F);
         this.glStateSaver.setBlend(true);
         GlStateManager.enableTexture2D();
         mc.fontRendererObj.drawString(text, 0.0F, 0.0F, color, false);
         this.glStateSaver.restoreBlend();
         GL11.glPopMatrix();
      }
   }

   // Own skin face with its hat layer, as a rounded square. The corners are geometry with a one-pixel alpha ramp: the
   // stencil clip the target HUDs use is binary and leaves a head this small visibly jagged.
   private void drawOwnHead(float x, float y, float size, float radius) {
      ResourceLocation skin = mc.thePlayer != null ? mc.thePlayer.getLocationSkin() : DefaultPlayerSkin.getDefaultSkinLegacy();
      this.glStateSaver.setTexture2D(true);
      this.glStateSaver.setBlend(true);
      this.glStateSaver.setAlpha(false);
      this.glStateSaver.setCull(false);
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
      GlStateManager.shadeModel(7425);
      mc.getTextureManager().bindTexture(skin);
      this.drawRoundedSkinLayer(x, y, size, radius, 8.0F);
      this.drawRoundedSkinLayer(x, y, size, radius, 40.0F);
      GlStateManager.shadeModel(7424);
      this.glStateSaver.restoreCull();
      this.glStateSaver.restoreAlpha();
      this.glStateSaver.restoreBlend();
      this.glStateSaver.restoreTexture2D();
      GlStateManager.resetColor();
   }

   private void drawRoundedSkinLayer(float x, float y, float size, float radius, float textureX) {
      float[] outline = this.headOutline;
      float inner = Math.max(0.0F, radius - 0.5F);
      float outer = radius + 0.5F;
      int length = 0;

      for (int corner = 0; corner < 4; corner++) {
         float cornerX = corner == 0 || corner == 3 ? x + radius : x + size - radius;
         float cornerY = corner < 2 ? y + radius : y + size - radius;
         if (radius <= 0.0F) {
            outline[length++] = cornerX;
            outline[length++] = cornerY;
         } else {
            // The fill stops half a pixel inside the curve, where the ramp takes over, but keeps the exact points
            // where the arc meets the straight edges.
            outline[length++] = cornerX + headArcX(corner, 0) * radius;
            outline[length++] = cornerY + headArcY(corner, 0) * radius;

            for (int k = 0; k <= HEAD_ARC_SEGMENTS; k++) {
               outline[length++] = cornerX + headArcX(corner, k) * inner;
               outline[length++] = cornerY + headArcY(corner, k) * inner;
            }

            outline[length++] = cornerX + headArcX(corner, HEAD_ARC_SEGMENTS) * radius;
            outline[length++] = cornerY + headArcY(corner, HEAD_ARC_SEGMENTS) * radius;
         }
      }

      Tessellator tessellator = Tessellator.getInstance();
      WorldRenderer buffer = tessellator.getWorldRenderer();
      buffer.begin(4, DefaultVertexFormats.POSITION_TEX_COLOR);
      float centerX = x + size / 2.0F;
      float centerY = y + size / 2.0F;
      int points = length / 2;

      for (int i = 0; i < points; i++) {
         int next = (i + 1) % points * 2;
         skinVertex(buffer, centerX, centerY, x, y, size, textureX, 1.0F);
         skinVertex(buffer, outline[i * 2], outline[i * 2 + 1], x, y, size, textureX, 1.0F);
         skinVertex(buffer, outline[next], outline[next + 1], x, y, size, textureX, 1.0F);
      }

      if (radius > 0.0F) {
         for (int corner = 0; corner < 4; corner++) {
            float cornerX = corner == 0 || corner == 3 ? x + radius : x + size - radius;
            float cornerY = corner < 2 ? y + radius : y + size - radius;

            for (int k = 0; k < HEAD_ARC_SEGMENTS; k++) {
               float innerX0 = cornerX + headArcX(corner, k) * inner;
               float innerY0 = cornerY + headArcY(corner, k) * inner;
               float innerX1 = cornerX + headArcX(corner, k + 1) * inner;
               float innerY1 = cornerY + headArcY(corner, k + 1) * inner;
               float outerX0 = cornerX + headArcX(corner, k) * outer;
               float outerY0 = cornerY + headArcY(corner, k) * outer;
               float outerX1 = cornerX + headArcX(corner, k + 1) * outer;
               float outerY1 = cornerY + headArcY(corner, k + 1) * outer;
               skinVertex(buffer, innerX0, innerY0, x, y, size, textureX, 1.0F);
               skinVertex(buffer, outerX0, outerY0, x, y, size, textureX, 0.0F);
               skinVertex(buffer, outerX1, outerY1, x, y, size, textureX, 0.0F);
               skinVertex(buffer, innerX0, innerY0, x, y, size, textureX, 1.0F);
               skinVertex(buffer, outerX1, outerY1, x, y, size, textureX, 0.0F);
               skinVertex(buffer, innerX1, innerY1, x, y, size, textureX, 1.0F);
            }
         }
      }

      tessellator.draw();
   }

   // Maps a point of the head square onto the 8x8 face at (textureX, 8) of the 64x64 skin. Clamped so the ramp, which
   // reaches half a pixel outside the square, samples the face's own border texels.
   private static void skinVertex(WorldRenderer buffer, float pointX, float pointY, float x, float y, float size, float textureX, float alpha) {
      float u = MathHelper.clamp_float((pointX - x) / size, 0.001F, 0.999F);
      float v = MathHelper.clamp_float((pointY - y) / size, 0.001F, 0.999F);
      buffer.pos((double)pointX, (double)pointY, 0.0)
         .tex((double)((textureX + u * 8.0F) / 64.0F), (double)((8.0F + v * 8.0F) / 64.0F))
         .color(1.0F, 1.0F, 1.0F, alpha)
         .endVertex();
   }

   // Corners run clockwise from top-left; k = 0 lies on the edge coming from the previous corner.
   private static float headArcX(int corner, int k) {
      return corner == 0 ? -HEAD_ARC_COS[k] : (corner == 1 ? HEAD_ARC_SIN[k] : (corner == 2 ? HEAD_ARC_COS[k] : -HEAD_ARC_SIN[k]));
   }

   private static float headArcY(int corner, int k) {
      return corner == 0 ? -HEAD_ARC_SIN[k] : (corner == 1 ? -HEAD_ARC_COS[k] : (corner == 2 ? HEAD_ARC_SIN[k] : HEAD_ARC_COS[k]));
   }

   private String getClockText() {
      Protector protector = ClientManagers.moduleManager.protector;
      boolean fakeTime = protector.isToggled() && protector.time.getValue();
      Calendar calendar = Calendar.getInstance();
      int hour = fakeTime ? protector.getFakeHour() : calendar.get(Calendar.HOUR_OF_DAY);
      int minute = fakeTime ? protector.getFakeMinute() : calendar.get(Calendar.MINUTE);
      return (hour < 10 ? "0" : "") + hour + ":" + (minute < 10 ? "0" : "") + minute;
   }

   private boolean isOpenAugustusPlusMode() {
      return this.mode.getSelectedValue().equals(OPEN_AUGUSTUS_PLUS);
   }

   private static final class Pill {
      float x;
      float y;
      float width;
      boolean head;
      String title;
      float titleWidth;
      String text;
      boolean accentText;
   }

   private boolean isImageLogoMode() {
      return this.mode.getSelectedValue().equals("Augustus")
         || this.mode.getSelectedValue().equals("Amogus")
         || this.mode.getSelectedValue().equals("Logo")
         || this.mode.getSelectedValue().equals("Fanart");
   }

   private void updateArrayListOffset(double d, double d2) {
      if (!this.side.getSelectedValue().equals(ClientManagers.moduleManager.arrayList.side.getSelectedValue())) {
         d = 0.0;
      }

      GuiIngameHook.hudTopOffsetY = (float)((int)((float)(d * d2)) + (d != 0.0 ? 1 : 0));
   }

   private void renderSimpleRightBackground(int n, float f, float f2, ShaderRenderPass shaderRenderPass) {
      int n3 = this.hud.resolvePassColor(shaderRenderPass, ColorUtil.resolvePassColor(shaderRenderPass, n));
      if (this.roundedBackGround.getValue()) {
         RenderUtil.drawRoundedRect(
            (float)mc.displayWidth - f - 6.0F, 0.0F, (float)mc.displayWidth, f2, (float)this.roundFactor.getValue(), 1, n3
         );
      } else {
         RenderUtil.drawRect2((float)mc.displayWidth - f - 6.0F, 0.0F, (float)mc.displayWidth, f2, n3);
      }
   }

   private void renderSimpleLeftText(String str, int n, ShaderRenderPass shaderRenderPass) {
      DynamicFontUtil rubikBoldHud = FontManager.rubikBoldHud;
      double d = (double)(-1.0F * ((float)this.lastSimpleFontSize / 80.0F));
      int n2 = this.hud.resolvePassColor(shaderRenderPass, n);
      rubikBoldHud.drawString(str, 3.0, d, n2);
   }

   private void renderXaveRightText(ScaledResolution sr, int n, ShaderRenderPass shaderRenderPass) {
      CustomFontUtil esp60 = FontManager.esp60;
      String upperCaseClientName2 = this.upperCaseClientName;
      float scaledWidth = (float)sr.getScaledWidth();
      String upperCaseClientName3 = this.upperCaseClientName;
      double d = (double)(scaledWidth - FontManager.esp60.getStringWidth(upperCaseClientName3));
      int n2 = this.hud.resolvePassColor(shaderRenderPass, n);
      esp60.drawStringWithShadow(upperCaseClientName2, d, 4.0, n2);
   }

   private void renderOtherRightBackground(int n, ScaledResolution sr, int n2, int n3, FontRenderer fontRenderer, ShaderRenderPass shaderRenderPass) {
      int n5 = this.hud.resolvePassColor(shaderRenderPass, ColorUtil.resolvePassColor(shaderRenderPass, n));
      if (this.roundedBackGround.getValue()) {
         RenderUtil.drawRoundedRect(
            (float)((int)((float)sr.getScaledWidth() / 1.5F - (float)((int)((float)n2 * 1.75F + (float)n3 + 4.0F)))),
            0.0F,
            (float)((int)((float)sr.getScaledWidth() / 1.5F) + 1),
            (float)((int)((float)fontRenderer.FONT_HEIGHT * 1.75F + 3.0F)),
            (float)this.roundFactor.getValue(),
            1,
            n5
         );
      } else {
         RenderUtil.drawRect3(
            (int)((float)sr.getScaledWidth() / 1.5F - (float)((int)((float)n2 * 1.75F + (float)n3 + 4.0F))),
            0,
            (int)((float)sr.getScaledWidth() / 1.5F) + 1,
            (int)((float)fontRenderer.FONT_HEIGHT * 1.75F + 3.0F),
            n5
         );
      }
   }

   private void renderOtherLeftBackground(int n, int n2, int n3, FontRenderer fontRenderer, ShaderRenderPass shaderRenderPass) {
      int n5 = this.hud.resolvePassColor(shaderRenderPass, ColorUtil.resolvePassColor(shaderRenderPass, n));
      if (this.roundedBackGround.getValue()) {
         float value = (float)this.roundFactor.getValue();
         RenderUtil.drawRoundedRect(
            0.0F,
            0.0F,
            (float)((int)((float)n2 * 1.75F + (float)n3 + 4.0F)),
            (float)((int)((float)fontRenderer.FONT_HEIGHT * 1.75F + 3.0F)),
            value,
            1,
            n5
         );
      } else {
         RenderUtil.drawRect3(0, 0, (int)((float)n2 * 1.75F + (float)n3 + 4.0F), (int)((float)fontRenderer.FONT_HEIGHT * 1.75F + 3.0F), n5);
      }
   }

   private boolean isBackgroundColorVisible() {
      return this.backGround.getValue() && this.backGround.isVisible();
   }

   private boolean isRoundFactorVisible() {
      return this.backGround.getValue() && this.backGround.isVisible() && this.roundedBackGround.getValue() && !this.isOpenAugustusPlusMode();
   }

   private boolean isRoundedBackgroundVisible() {
      return this.backGround.getValue() && this.backGround.isVisible() && !this.isOpenAugustusPlusMode();
   }

   private boolean isTextColorVisible() {
      return this.mode.getSelectedValue().equals("Ausustus")
         || this.mode.getSelectedValue().equals("Other")
         || this.mode.getSelectedValue().equals("Basic")
         || this.mode.getSelectedValue().equals("Simple")
         || this.mode.getSelectedValue().equals("Xave")
         || this.isOpenAugustusPlusMode();
   }

   private boolean isScaleVisible() {
      return !this.mode.getSelectedValue().equals("Augustus")
         && !this.isImageLogoMode()
         && !this.mode.getSelectedValue().equals("None")
         && !this.mode.getSelectedValue().equals("Simple");
   }

   private boolean isPosYVisible() {
      return !this.mode.getSelectedValue().equals("None");
   }

   private boolean isPosXVisible() {
      return !this.mode.getSelectedValue().equals("None");
   }

   private boolean isSideVisible() {
      return !this.mode.getSelectedValue().equals("None");
   }

}
