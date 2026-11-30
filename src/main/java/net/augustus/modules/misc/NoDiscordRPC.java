package net.augustus.modules.misc;

import java.awt.Color;

import net.augustus.modules.Categorys;
import net.augustus.modules.Module;

// Only a flag: DiscordRpcManager.onTick() reads isToggled() every tick.
public class NoDiscordRPC extends Module {

   public NoDiscordRPC() {
      super("NoDiscordRPC", "KeinDiscord", new Color(180, 246, 250), Categorys.MISC);
   }

   @Override
   public void onEnable() {

   }

   @Override
   public void onDisable() {

   }

   @Override
   public void updateEventSubscriptions() {

   }
}
