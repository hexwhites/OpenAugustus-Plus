package net.augustus.ui.config;



import net.augustus.Augustus;
import net.augustus.config.ConfigManager;
import net.augustus.config.ModuleConfigStorage;
public class UserConfigListItem extends AbstractConfigListItem {
   private boolean localFileExists;

   public UserConfigListItem(String str, String str2, String str3, String str4, boolean flag, boolean flag3) {
       super(str, str2, str3, str4, flag3);
      this.localFileExists = flag;
   }

   @Override
   public void loadConfig() {
      Augustus.getInstance().getConfigManager().snapshotAll();
      if (this.localFileExists) {
         Augustus.getInstance().getConfigManager().moduleConfigStorage.loadConfig(this.getConfigName(), "configs");
      } else {
      }
   }

   public boolean isLocalFileExists() {
      return this.localFileExists;
   }

}
