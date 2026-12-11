package net.augustus.config;

import net.augustus.settings.Setting;
import net.augustus.utils.file.ClientPaths;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class ConfigManager {
   public static final ArrayList<JsonConfigFile> CONFIG_FILES = new ArrayList<>();
   public static final String ONLINE_CONFIGS_DIRECTORY = ClientPaths.CLIENT_DIR + File.separator + "onlineConfigs";
   private static final String ONLINE_CONFIGS_URL = "https://raw.githubusercontent.com/hexwhites/OpenAugustus-Plus-Configs/main/";
   public final ModuleSettingsConfigSection moduleSettingsConfig;
   public final AccountConfigStorage accountConfig;
   public final ProxyConfigStorage proxyConfig;
   public final ClientSettingsConfigFile clientSettingsConfig;
   public final ModuleConfigStorage moduleConfigStorage;
   private static Setting[] cachedSettings;

   static {
      setCachedSettings(new Setting[1]);
   }

   public ConfigManager() {
      super();
      this.moduleSettingsConfig = new ModuleSettingsConfigSection();
      this.moduleConfigStorage = new ModuleConfigStorage();
      this.proxyConfig = new ProxyConfigStorage();
      this.accountConfig = new AccountConfigStorage();
      this.clientSettingsConfig = new ClientSettingsConfigFile();
   }

   public void loadAll() {
      CONFIG_FILES.forEach((JsonConfigFile jsonConfigFile) -> {
         if (jsonConfigFile.isAutoManaged()) {
            jsonConfigFile.load();
         }
      });
   }

   public void saveAll() {
      for (JsonConfigFile jsonConfigFile : CONFIG_FILES) {
         try {
            saveConfigFile(jsonConfigFile);
         } catch (Throwable e) {
            System.err.println("[OpenAugustus] Failed to save " + jsonConfigFile.getName());
            e.printStackTrace();
         }
      }
   }

   private static void saveConfigFile(JsonConfigFile jsonConfigFile) {
      if (jsonConfigFile.isAutoManaged()) {
         jsonConfigFile.save();
      }
   }

   public void snapshotAll() {
      CONFIG_FILES.forEach(ConfigManager::snapshotConfigFile);
   }

   private static void snapshotConfigFile(JsonConfigFile jsonConfigFile) {
      if (jsonConfigFile.isAutoManaged()) {
         jsonConfigFile.captureSnapshot();
      }
   }

   public static void setCachedSettings(Setting[] settings) {
      cachedSettings = settings;
   }

   public static Setting[] getCachedSettings() {
      return cachedSettings;
   }

   public static boolean downloadOnlineConfigs() {
      File directory = new File(ONLINE_CONFIGS_DIRECTORY);
      directory.mkdirs();
      try {
         List<String> names;
         try (BufferedReader reader = new BufferedReader(new InputStreamReader(openOnline("Configs.txt"), StandardCharsets.UTF_8))) {
            names = reader.lines().collect(Collectors.toList());
         }

         File[] oldFiles = directory.listFiles();
         if (oldFiles != null) {
            for (File oldFile : oldFiles) {
               oldFile.delete();
            }
         }

         for (String name : names) {
            try (InputStream in = openOnline("Configs/" + URLEncoder.encode(name, "UTF-8").replace("+", "%20") + ".json")) {
               Files.copy(in, new File(directory, name + ".json").toPath());
            }
         }

         return true;
      } catch (IOException e) {
         System.err.println("Failed to download online configs");
         return false;
      }
   }

   private static InputStream openOnline(String path) throws IOException {
      URLConnection connection = new URL(ONLINE_CONFIGS_URL + path).openConnection();
      connection.setConnectTimeout(20000);
      return connection.getInputStream();
   }
}
