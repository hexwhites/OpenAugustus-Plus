package net.augustus.ui.menu;

import net.augustus.Augustus;
import net.augustus.render.RenderUtil;
import net.augustus.ui.GuiButtonClickHandler;
import net.augustus.utils.render.BlurShadowManager;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiSelectWorld;

public final class SideMainMenuScreen extends AbstractMainMenuScreen {
   private static final int SIDEBAR_WIDTH = 156;
   private static final int SIDEBAR_TINT = 0x80000000;
   private static final int BUTTON_X = 3;
   private static final int BUTTON_WIDTH = 150;
   private static final int BUTTON_HEIGHT = 20;
   private static final int BUTTON_SPACING = 3;

   @Override
   public void initContent() {
      super.initContent();
      int y = this.getCenterY() - 51;
      y = this.addSidebarButton(y, this.singleplayerLabel, button -> this.openScreen(new GuiSelectWorld(this)));
      y = this.addSidebarButton(y, this.multiplayerLabel, button -> this.openScreen(new GuiMultiplayer(this)));
      y = this.addSidebarButton(y, "Client", button -> this.openScreen(new ClientTabContainerScreen(this, 0)));
      y = this.addSidebarButton(y, this.optionsLabel, button -> this.openScreen(new GuiOptions(this, this.mc.gameSettings)));
      this.addSidebarButton(y, this.quitLabel, button -> this.mc.shutdown());
   }

   @Override
   public void drawContent(int mouseX, int mouseY, float partialTicks) {
      BlurShadowManager.enableOneShotPass(true, false);
      BlurShadowManager.submitRenderTask(false, pass -> RenderUtil.drawRect3(0, 0, SIDEBAR_WIDTH, this.height, SIDEBAR_TINT));
      super.drawContent(mouseX, mouseY, partialTicks);
      float titleX = 26.0F + (float)this.getCenterX() / 3.0F;
      float titleY = (float)this.getCenterY() / 3.0F - (float)this.mc.fontRendererObj.FONT_HEIGHT / 2.0F;
      this.drawCenteredScaledString(Augustus.getInstance().getName(), titleX, titleY, 3.0F);
   }

   private int addSidebarButton(int y, String label, GuiButtonClickHandler handler) {
      this.addButton(BUTTON_X, y, BUTTON_WIDTH, BUTTON_HEIGHT, label, handler);
      return y + BUTTON_HEIGHT + BUTTON_SPACING;
   }
}
