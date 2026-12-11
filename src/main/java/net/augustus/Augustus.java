package net.augustus;

import net.augustus.alt.AltUsernameGenerator;
import net.augustus.clickgui.ClickGuiScreen;
import net.augustus.commands.CommandManager;
import net.augustus.config.ConfigManager;
import net.augustus.cosmetics.MoreCosmeticsBootstrap;
import net.augustus.discord.Discord;
import net.augustus.discord.DiscordRpcManager;
import net.augustus.font.FontManager;
import net.augustus.modules.ModuleRegistry;
import net.augustus.modules.misc.helper.EventWarmupDummyModule;
import net.augustus.settings.Setting;
import net.augustus.settings.SettingDescriptionManager;
import net.augustus.settings.SettingManager;
import net.augustus.settings.SettingNameManager;
import net.augustus.ui.account.AccountAuthenticator;
import net.augustus.ui.account.AccountManagerScreen;
import net.augustus.ui.account.SyllableUsernameGenerator;
import net.augustus.ui.menu.ChangeLogLoader;
import net.augustus.ui.menu.ClientTabManager;
import net.augustus.utils.MinotarAvatarCache;
import net.augustus.utils.MouseWheelTracker;
import net.augustus.utils.PlayerRotationHandler;
import net.augustus.utils.ProtectorManager;
import net.augustus.utils.SystemTrayNotifier;
import net.augustus.utils.file.ClientFileUtil;
import net.augustus.utils.file.ClientPaths;
import net.augustus.utils.network.ProxyEntry;
import net.augustus.utils.rotation.RotationController;
import net.augustus.utils.rotation.YawPitchHelper;
import net.augustus.utils.shader.BackgroundShaderManager;
import net.augustus.viaversion.ViaAugustus;
import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;

import net.augustus.modules.ModuleManager;
import net.augustus.utils.TimeHelper;
import net.minecraft.client.Minecraft;

public class Augustus {
   public final boolean devMode;
   public final boolean betaMode;
   private static final Augustus INSTANCE = new Augustus();
   private final String name;
   private final String version;
   private final String authors;
   private int clientColor;
   private final ModuleRegistry moduleRegistry;
   private ModuleManager moduleManager;
   private SettingManager settingManager;
   private CommandManager commandManager;
   private final ClientTabManager clientTabManager;
   private final ChangeLogLoader changeLogLoader;
   private ClickGuiScreen clickGui;
   private ClientPaths clientPaths;
   private BackgroundShaderManager backgroundShaderManager;
   private RotationController rotationController;
   private SettingDescriptionManager settingDescriptionManager;
   private SettingNameManager settingNameManager;
   private ConfigManager configManager;
   private YawPitchHelper yawPitchHelper;
   private ProxyEntry proxy;
   private MouseWheelTracker mouseWheelTracker;
   private final DiscordRpcManager discordRpcManager;
   public boolean firstStart;
   private final TimeHelper timeHelper;
   private final ProtectorManager protectorManager;
   private EventWarmupDummyModule eventWarmupDummyModule;
   private boolean configEditingEnabled;
   private boolean shuttingDown;
   private static boolean initialized = false;
   public boolean starting = false;

   public static Augustus getInstance() {
      return INSTANCE;
   }

   public Augustus() {
      super();
      this.devMode = false;
      this.betaMode = false;
      this.name = "OpenAugustus+";
      this.version = "b4.23.9";
      this.authors = "E-sound, DasNeueUpdate, EnZaXD, Fable-5.2, LouF, hexwhite";
      this.clientColor = new Color(41, 146, 222).getRGB();
      this.proxy = null;
      this.firstStart = true;
      this.configEditingEnabled = true;
      this.shuttingDown = false;
      this.moduleRegistry = new ModuleRegistry();
      this.clientTabManager = new ClientTabManager();
      this.changeLogLoader = new ChangeLogLoader();
      this.discordRpcManager = new DiscordRpcManager();
      this.timeHelper = new TimeHelper();
      this.protectorManager = new ProtectorManager();
   }

   public void preStart() {
   }

   public void start() {
      MoreCosmeticsBootstrap.initialize(1);
      starting = true;

      try {
         this.initializeClient();
      } catch (Throwable e) {
         e.printStackTrace();
      }

      starting = false;
   }

   private void initializeClient() throws IOException, InterruptedException {
      if (initialized) {
         return;
      }
      CompletableFuture.runAsync(() -> {
         Discord.getInstance().init();
      });

      initialized = true;
      Setting.notifyListenersOnConfigLoad = true;
      this.yawPitchHelper = new PlayerRotationHandler();
      this.mouseWheelTracker = new MouseWheelTracker();
      this.shuttingDown = false;
      SystemTrayNotifier.init();
      FontManager.initFonts();
      this.protectorManager.init();
      this.rotationController = new RotationController();
      this.settingManager = new SettingManager();
      this.moduleManager = new ModuleManager();
      this.configManager = new ConfigManager();
      this.moduleManager.initModules();
      this.settingDescriptionManager = new SettingDescriptionManager();
      this.settingNameManager = new SettingNameManager();
      this.moduleManager.autoDisable.initModuleSettings(this.moduleManager);
      this.commandManager = new CommandManager();
      this.changeLogLoader.loadChangelog();
      this.clientPaths = new ClientPaths();
      ClientPaths.init();
      this.backgroundShaderManager = new BackgroundShaderManager();
      ClientManagers.init();
      this.clickGui = new ClickGuiScreen();
      this.settingDescriptionManager.initialize();
      this.settingNameManager.initialize();
      this.clientTabManager.initTabs();
      this.configManager.loadAll();
      MinotarAvatarCache.preloadAccountAvatars();

      try {
         ClientFileUtil.extractResource(
            "assets/augustus/sounds/alarm.ogg",
            ClientPaths.FOLDER_NAME + "/sounds",
            false
         );
      } catch (Exception e) {
         System.err.println("Failed to save sound");
      }

      CompletableFuture.runAsync(() -> {
         try {
            ViaAugustus.initialize();
         } catch (Throwable e2) {
            e2.printStackTrace();
         }

         String str;
         if (ThreadLocalRandom.current().nextBoolean()) {
            str = SyllableUsernameGenerator.generateUsername();
         } else {
            str = AltUsernameGenerator.generateUsername(16);
         }

         AccountAuthenticator.loginCracked(str, false);
      });
   }

   public static byte[] longToBytes(long l, long l2) {
      byte[] bytes = new byte[8];

      for (int i = 7; i >= 0; i--) {
         bytes[i] = (byte)((int)(l & 255L));
         l >>= 8;
      }

      return bytes;
   }

   private void sleepTick() {
      try {
         Thread.sleep(1L);
      } catch (InterruptedException e) {
         throw new RuntimeException(e);
      }
   }

   public synchronized void stop() {
      if (this.shuttingDown) {
         return;
      }

      this.shuttingDown = true;

      // Persist the client data first. Saving used to run after the Discord shutdown,
      // so a single exception there (for example a null JDA when Discord is unreachable)
      // aborted the shutdown hook and nothing was written. Nothing below is allowed to
      // prevent the settings from being saved anymore.
      try {
         if (this.configManager != null) {
            this.configManager.saveAll();
         }
      } catch (Throwable e) {
         System.err.println("[OpenAugustus] Failed to save client data on shutdown");
         e.printStackTrace();
      }

      try {
         if (Minecraft.getMinecraft() != null && Minecraft.getMinecraft().getSession() != null) {
            Minecraft.getMinecraft().getSession().updatePlayTime(false);
         }
      } catch (Throwable e) {
         e.printStackTrace();
      }

      try {
         Discord.getInstance().stop();
      } catch (Throwable e) {
         e.printStackTrace();
      }
   }

   public String getName() {
      return name;
   }

   public String getVersion() {
      return version;
   }

   public String getAuthors() {
      return authors;
   }

   public int getClientColor() {
      return this.clientColor;
   }

   public void setClientColor(int n) {
      this.clientColor = n;
   }

   public ModuleManager getModuleManager() {
      return this.moduleManager;
   }

   public SettingManager getSettingManager() {
      return this.settingManager;
   }

   public CommandManager getCommandManager() {
      return this.commandManager;
   }

   public ClientPaths getClientPaths() {
      return this.clientPaths;
   }

   public BackgroundShaderManager getBackgroundShaderManager() {
      return this.backgroundShaderManager;
   }

   public YawPitchHelper getYawPitchHelper() {
      return this.yawPitchHelper;
   }

   public ModuleRegistry getModuleRegistry() {
      return this.moduleRegistry;
   }

   public ClickGuiScreen getClickGui() {
      return this.clickGui;
   }

   public MouseWheelTracker getMouseWheelTracker() {
      return this.mouseWheelTracker;
   }

   public DiscordRpcManager getDiscordRpcManager() {
      return this.discordRpcManager;
   }

   public RotationController getRotationController() {
      return this.rotationController;
   }

   public void setBackgroundShaderManager(BackgroundShaderManager backgroundShaderManager2) {
      this.backgroundShaderManager = backgroundShaderManager2;
   }

   public void setMouseWheelTracker(MouseWheelTracker mouseWheelTracker2) {
      this.mouseWheelTracker = mouseWheelTracker2;
   }

   public TimeHelper getTimeHelper() {
      return this.timeHelper;
   }

   public ClientTabManager getClientTabManager() {
      return this.clientTabManager;
   }

   public ChangeLogLoader getChangeLogLoader() {
      return this.changeLogLoader;
   }

   public static byte[] readAllBytes(InputStream in, int n, long l) throws IOException {
      int n2 = 2147483639;
      int n4 = n;
      byte[] bytes = new byte[n];
      int n5 = 0;

      while (true) {
         int n6;
         while ((n6 = in.read(bytes, n5, n4 - n5)) > 0) {
            n5 += n6;
         }

         if (n6 < 0 || (n6 = in.read()) < 0) {
            return n4 == n5 ? bytes : Arrays.copyOf(bytes, n5);
         }

         if (n4 <= n2 - n4) {
            n4 = Math.max(n4 << 1, 8192);
         } else {
            if (n4 == n2) {
               throw new OutOfMemoryError("Required array size too large");
            }

            n4 = n2;
         }

         bytes = Arrays.copyOf(bytes, n4);
         bytes[n5++] = (byte)n6;
      }
   }

   public ProtectorManager getProtectorManager() {
      return this.protectorManager;
   }

   public ProxyEntry getProxy() {
      return this.proxy;
   }

   public synchronized void setProxy(ProxyEntry proxyEntry) {
      this.proxy = proxyEntry;
   }

   public void setYawPitchHelper(PlayerRotationHandler playerRotationHandler) {
      this.yawPitchHelper = playerRotationHandler;
   }

   public SettingDescriptionManager getSettingDescriptionManager() {
      return this.settingDescriptionManager;
   }

   public SettingNameManager getSettingNameManager() {
      return this.settingNameManager;
   }

   public ConfigManager getConfigManager() {
      return this.configManager;
   }

   public EventWarmupDummyModule getEventWarmupDummyModule() {
      return this.eventWarmupDummyModule;
   }

   public void setEventWarmupDummyModule(EventWarmupDummyModule event) {
      this.eventWarmupDummyModule = event;
   }

   public boolean isConfigEditingEnabled() {
      return this.configEditingEnabled;
   }

   public void setConfigEditingEnabled(boolean flag) {
      this.configEditingEnabled = flag;
   }
}
