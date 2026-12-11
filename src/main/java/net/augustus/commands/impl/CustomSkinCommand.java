package net.augustus.commands.impl;

import net.augustus.ClientManagers;
import net.augustus.commands.Command;
import net.augustus.modules.render.CustomSkin;

public class CustomSkinCommand extends Command {

   public CustomSkinCommand() {
      super("customskin");
   }

   public void helpMessage() {
      this.sendChat("\u00a7c" + this.getCommand() + " \u00a77set <name> | file | get | reload (CustomSkin source)");
   }

   public void commandAction(String[] strings, String str) {
      CustomSkin module = ClientManagers.moduleManager.customSkin;
      String action = strings.length > 1 ? strings[1] : "";
      if (strings.length == 3 && (action.equalsIgnoreCase("set") || action.equalsIgnoreCase("name"))) {
         if (!module.useSkinName(strings[2])) {
            this.sendChat("\u00a7cNo valid Minecraft username (3-16 chars: A-Z, 0-9, _)");
         } else {
            this.sendChat("CustomSkin source: \u00a7cName \u00a77(" + strings[2] + ")" + (module.isToggled() ? "" : " \u00a77- enable CustomSkin to apply"));
         }
      } else if (strings.length == 2 && action.equalsIgnoreCase("file")) {
         module.useFileSource();
         this.sendChat("CustomSkin source: \u00a7cFile \u00a77(" + module.skins.getSelectedValue() + ")");
      } else if (strings.length == 2 && action.equalsIgnoreCase("get")) {
         this.sendChat("Source: \u00a7c" + module.source.getSelectedValue()
            + " \u00a77| Name: \u00a7c" + module.getSkinName()
            + " \u00a77| File: \u00a7c" + module.skins.getSelectedValue()
            + " \u00a77| Model: \u00a7c" + module.skinMode.getSelectedValue());
      } else if (strings.length == 2 && action.equalsIgnoreCase("reload")) {
         module.retrySkin();
         this.sendChat("CustomSkin reloaded");
      } else {
         this.helpMessage();
      }
   }

}
