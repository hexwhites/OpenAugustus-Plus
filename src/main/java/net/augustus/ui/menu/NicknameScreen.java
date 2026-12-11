package net.augustus.ui.menu;

import com.google.common.base.Predicate;
import java.io.IOException;
import net.augustus.Augustus;
import net.augustus.utils.file.NicknameStorage;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.util.ChatAllowedCharacters;
import org.lwjgl.input.Keyboard;

public class NicknameScreen extends GuiScreen {
   private static final int DONE_BUTTON_ID = 0;
   private GuiTextField nameField;
   private GuiButton doneButton;
   private String errorMessage;

   @Override
   public void initGui() {
      Keyboard.enableRepeatEvents(true);
      this.buttonList.clear();

      String previousText = this.nameField != null ? this.nameField.getText() : "";
      int centerX = this.width / 2;
      int centerY = this.height / 2;

      this.nameField = new GuiTextField(1, this.fontRendererObj, centerX - 100, centerY - 20, 200, 20);
      this.nameField.setMaxStringLength(NicknameStorage.MAX_LENGTH);
      this.nameField.setValidator((Predicate<String>) NicknameStorage::containsOnlyAllowedChars);
      this.nameField.setFocused(true);
      this.nameField.setCanLoseFocus(false);
      this.nameField.setText(NicknameStorage.sanitize(previousText));

      this.doneButton = new GuiButton(DONE_BUTTON_ID, centerX - 100, centerY + 12, 200, 20, "Done");
      this.buttonList.add(this.doneButton);
      this.updateDoneButton();
   }

   @Override
   public void onGuiClosed() {
      Keyboard.enableRepeatEvents(false);
   }

   @Override
   public void updateScreen() {
      this.nameField.updateCursorCounter();
   }

   @Override
   public void keyTyped(char typedChar, int keyCode) throws IOException {
      if (keyCode == Keyboard.KEY_ESCAPE) {
         return;
      }

      if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
         this.confirm();
         return;
      }

      if (GuiScreen.isKeyComboCtrlV(keyCode)) {
         this.nameField.writeText(NicknameStorage.sanitize(GuiScreen.getClipboardString()));
         this.onTextChanged();
         return;
      }

      if (ChatAllowedCharacters.isAllowedCharacter(typedChar) && !NicknameStorage.isAllowedChar(typedChar)) {
         return;
      }

      this.nameField.textboxKeyTyped(typedChar, keyCode);
      this.onTextChanged();
   }

   @Override
   public void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
      super.mouseClicked(mouseX, mouseY, mouseButton);
      this.nameField.mouseClicked(mouseX, mouseY, mouseButton);
   }

   @Override
   public void actionPerformed(GuiButton button) throws IOException {
      if (button.id == DONE_BUTTON_ID) {
         this.confirm();
      }
   }

   @Override
   public void drawScreen(int mouseX, int mouseY, float partialTicks) {
      this.drawDefaultBackground();
      int centerX = this.width / 2;
      int centerY = this.height / 2;

      drawCenteredString(this.fontRendererObj, "Choose your IRC-Name", centerX, centerY - 58, 0xFFFFFF);
      drawCenteredString(
         this.fontRendererObj,
         "Letters, digits and _ - = +, " + NicknameStorage.MIN_LENGTH + "-" + NicknameStorage.MAX_LENGTH + " characters",
         centerX,
         centerY - 42,
         0xA0A0A0
      );

      this.nameField.drawTextBox();

      String text = this.nameField.getText();
      if (this.errorMessage != null) {
         drawCenteredString(this.fontRendererObj, this.errorMessage, centerX, centerY + 40, 0xFF5555);
      } else if (!text.isEmpty() && text.length() < NicknameStorage.MIN_LENGTH) {
         drawCenteredString(this.fontRendererObj, "At least " + NicknameStorage.MIN_LENGTH + " characters", centerX, centerY + 40, 0xFF5555);
      }

      super.drawScreen(mouseX, mouseY, partialTicks);
   }

   private void onTextChanged() {
      this.errorMessage = null;
      this.updateDoneButton();
   }

   private void updateDoneButton() {
      if (this.doneButton != null) {
         this.doneButton.enabled = NicknameStorage.isValid(this.nameField.getText());
      }
   }

   private void confirm() {
      String name = this.nameField.getText();
      if (!NicknameStorage.isValid(name)) {
         this.errorMessage = "Invalid nickname";
         return;
      }

      if (!NicknameStorage.save(name)) {
         this.errorMessage = "Failed to save " + NicknameStorage.FILE_NAME;
         return;
      }

      Augustus.getInstance().setUsername(name);
      this.mc.displayGuiScreen(new GuiMainMenu());
   }

   @Override
   public boolean doesGuiPauseGame() {
      return false;
   }
}