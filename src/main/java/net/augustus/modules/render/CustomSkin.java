package net.augustus.modules.render;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.utils.ChatUtil;
import net.augustus.utils.file.DirectoryWatchService;
import net.augustus.utils.file.ClientFileUtil;
import net.augustus.utils.file.DirectoryWatcher;
import net.augustus.utils.file.ClientPaths;
import net.augustus.settings.ActionSetting;
import net.augustus.settings.StringValue;
import net.augustus.settings.TextInputSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;

public class CustomSkin extends Module {
   public static final String SOURCE_FILE = "File";
   public static final String SOURCE_NAME = "Name";
   private static final Pattern VALID_NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
   private static final Pattern VALID_UUID = Pattern.compile("[0-9a-fA-F]{32}");
   private static final ExecutorService NAME_LOADER = Executors.newSingleThreadExecutor(runnable -> {
      Thread thread = new Thread(runnable, "CustomSkin-NameLoader");
      thread.setDaemon(true);
      return thread;
   });

   private final String customSkinsDir;
   public final StringValue source;
   public final StringValue skinMode;
   public final StringValue skins;
   public final ActionSetting openFolder;
   public final TextInputSetting skinName;
   public final ActionSetting applyName;
   public final HashMap skinTextures;
   // Name mode: lower-case nick -> downloaded Mojang skin, plus lookup state.
   private final Map<String, ResourceLocation> nameSkins = new ConcurrentHashMap<>();
   private final Set<String> pendingNames = ConcurrentHashMap.newKeySet();
   private final Set<String> failedNames = ConcurrentHashMap.newKeySet();

   public CustomSkin() {
       super("CustomSkin", "KundenspezifischeHaut", new Color(67, 209, 174), Categorys.RENDER);
      this.customSkinsDir = ClientPaths.CLIENT_DIR + File.separator + "customskins";
      this.source = (StringValue)new StringValue(this, "Source", SOURCE_FILE, new String[]{SOURCE_FILE, SOURCE_NAME}).withChangeListener(() -> this.reloadPlayerTextures());
      this.skinMode = new StringValue(this, "SkinMode", "default", new String[]{"default", "slim"});
      this.skins = (StringValue)new StringValue(this, "Skins", "", new String[0]).withChangeListener(() -> this.reloadPlayerTextures());
      this.skins.withVisibility(() -> this.isFileSource());
      this.openFolder = new ActionSetting(this, "OpenFolder", () -> this.openCustomSkinsFolder());
      this.openFolder.withVisibility(() -> this.isFileSource());
      this.skinName = new TextInputSetting(this, "SkinName", "Notch");
      this.skinName.withVisibility(() -> !this.isFileSource());
      this.applyName = new ActionSetting(this, "ApplyName", () -> this.applySkinName());
      this.applyName.withVisibility(() -> !this.isFileSource());
      this.skinTextures = new HashMap();
      ClientFileUtil.ensureDirectory(this.customSkinsDir);
      this.loadCustomSkins();
      DirectoryWatcher directoryWatcher = DirectoryWatchService.watch(this.customSkinsDir);
      directoryWatcher = directoryWatcher.onCreate(obj -> this.onSkinFileCreated((Path)obj));
      directoryWatcher = directoryWatcher.onModify(obj2 -> this.onSkinFileModified((Path)obj2));
      directoryWatcher.onDelete(obj3 -> this.onSkinFileDeleted((Path)obj3)).register();
   }

   @Override
   public void onEnable() {
      this.failedNames.clear();
      this.reloadPlayerTextures();
   }

   @Override
   public void onDisable() {
      if (mc.thePlayer != null && mc.thePlayer.getPlayerInfo() != null) {
         mc.thePlayer.getPlayerInfo().playerTexturesLoaded = false;
         mc.thePlayer.getPlayerInfo().loadPlayerTextures();
      }
   }

   @Override
   public void updateEventSubscriptions() {
   }

   private void reloadPlayerTextures() {
      if (mc.thePlayer != null && mc.thePlayer.getPlayerInfo() != null) {
         mc.thePlayer.getPlayerInfo().playerTexturesLoaded = false;
         mc.thePlayer.getPlayerInfo().loadPlayerTextures();
      }
   }

   public void loadCustomSkins() {
      this.skinTextures.clear();
      File[] files = new File(this.customSkinsDir).listFiles();
      if (files != null) {
         for (File file2 : files) {
            this.loadSkinFile(file2);
         }
      }

      this.updateSkinOptions();
   }

   private void loadSkinFile(File file) {
      String name2 = file.getName();
      if (name2.endsWith(".png")) {
         String str = name2.substring(0, name2.length() - 4);
         if (!str.isEmpty()) {
            try {
               BufferedImage image = ImageIO.read(file.getAbsoluteFile());
               if (image != null && image.getWidth() == 64 && (image.getHeight() == 64 || image.getHeight() == 32)) {
                  ResourceLocation location = new ResourceLocation("customskins/" + str);
                  DynamicTexture dynamicTexture = new DynamicTexture(image);
                  Minecraft.getMinecraft().getTextureManager().loadTexture(location, dynamicTexture);
                  this.skinTextures.put(str, location);
               }
            } catch (IOException e) {
               e.printStackTrace();
            }
         }
      }
   }

   private void updateSkinOptions() {
      if (!this.skinTextures.keySet().stream().anyMatch(obj -> this.isSelectedSkin((String)obj)) && !this.skinTextures.isEmpty()) {
         this.skins.setSelectedValue((String)this.skinTextures.keySet().iterator().next());
      }

      StringValue skins3 = this.skins;
      String[] strings = ((Map<String, ?>)this.skinTextures).keySet().stream().sorted(Comparator.comparing(String::toLowerCase)).toArray(String[]::new);
      skins3.setOptions(strings);
   }

   /** Called by NetworkPlayerInfo for the local player. Null means "keep the real skin for now". */
   public ResourceLocation getSelectedSkinTexture() {
      if (this.isFileSource()) {
         return (ResourceLocation)this.skinTextures.get(this.skins.getSelectedValue());
      }

      return this.getNameSkinTexture(this.getSkinName());
   }

   public String getSkinModelType() {
      return this.skinMode.getSelectedValue();
   }

   public boolean isFileSource() {
      return !SOURCE_NAME.equalsIgnoreCase(this.source.getSelectedValue());
   }

   public String getSkinName() {
      String value = this.skinName.getValue();
      return value == null ? "" : value.trim();
   }

   public static boolean isValidSkinName(String name) {
      return name != null && VALID_NAME.matcher(name).matches();
   }

   /** Switches to Name mode with the given nick (used by .customskin set). */
   public boolean useSkinName(String name) {
      if (!isValidSkinName(name)) {
         return false;
      }

      this.skinName.setValue(name);
      this.failedNames.remove(name.toLowerCase(Locale.ROOT));
      this.source.setSelectedValue(SOURCE_NAME);
      this.reloadPlayerTextures();
      return true;
   }

   public void useFileSource() {
      this.source.setSelectedValue(SOURCE_FILE);
      this.reloadPlayerTextures();
   }

   /** Forgets failed lookups and re-applies the current source. */
   public void retrySkin() {
      this.failedNames.clear();
      this.reloadPlayerTextures();
   }

   private void applySkinName() {
      String name = this.getSkinName();
      if (!isValidSkinName(name)) {
         sendMessage("\u00a7cCustomSkin: invalid Minecraft name \"" + name + "\"");
         return;
      }

      this.failedNames.remove(name.toLowerCase(Locale.ROOT));
      this.reloadPlayerTextures();
      if (!this.isToggled()) {
         sendMessage("\u00a77CustomSkin: name saved, enable the module to apply it");
      }
   }

   private ResourceLocation getNameSkinTexture(String name) {
      if (!isValidSkinName(name)) {
         return null;
      }

      String key = name.toLowerCase(Locale.ROOT);
      ResourceLocation location = this.nameSkins.get(key);
      if (location != null || this.failedNames.contains(key)) {
         return location;
      }

      if (this.pendingNames.add(key)) {
         NAME_LOADER.execute(() -> this.downloadNameSkin(name, key));
      }

      return null;
   }

   // Runs on the loader thread: network only. Texture work goes back to the game thread.
   private void downloadNameSkin(String name, String key) {
      String skinUrl = null;
      String error = "player not found or has no skin";

      try {
         skinUrl = fetchSkinUrl(name);
      } catch (Exception e) {
         error = e.getClass().getSimpleName() + (e.getMessage() != null ? ": " + e.getMessage() : "");
      }

      final String url = skinUrl;
      final String reason = error;
      mc.addScheduledTask((Runnable)() -> {
         this.pendingNames.remove(key);
         if (url == null) {
            this.failedNames.add(key);
            sendMessage("\u00a7cCustomSkin: can't load skin of " + name + " (" + reason + ")");
            return;
         }

         ResourceLocation location = mc.getSkinManager().loadSkin(new MinecraftProfileTexture(url, null), MinecraftProfileTexture.Type.SKIN);
         this.nameSkins.put(key, location);
         if (this.isToggled() && !this.isFileSource() && key.equals(this.getSkinName().toLowerCase(Locale.ROOT))) {
            this.reloadPlayerTextures();
         }
      });
   }

   private static String fetchSkinUrl(String name) throws IOException {
      String profile = httpGet("https://api.mojang.com/users/profiles/minecraft/" + name);
      if (profile == null) {
         return null;
      }

      String id = new JsonParser().parse(profile).getAsJsonObject().get("id").getAsString();
      if (!VALID_UUID.matcher(id).matches()) {
         throw new IOException("unexpected profile id");
      }

      String session = httpGet("https://sessionserver.mojang.com/session/minecraft/profile/" + id);
      if (session == null) {
         return null;
      }

      for (JsonElement element : new JsonParser().parse(session).getAsJsonObject().getAsJsonArray("properties")) {
         JsonObject property = element.getAsJsonObject();
         if ("textures".equals(property.get("name").getAsString())) {
            String decoded = new String(Base64.getDecoder().decode(property.get("value").getAsString()), StandardCharsets.UTF_8);
            JsonObject textures = new JsonParser().parse(decoded).getAsJsonObject().getAsJsonObject("textures");
            if (textures == null || !textures.has("SKIN")) {
               return null;
            }

            String url = textures.getAsJsonObject("SKIN").get("url").getAsString();
            if (url.startsWith("http://textures.minecraft.net/texture/") || url.startsWith("https://textures.minecraft.net/texture/")) {
               return url;
            }

            throw new IOException("unexpected texture host");
         }
      }

      return null;
   }

   /** GET with timeouts; returns null for "no such player" (204/404). */
   private static String httpGet(String address) throws IOException {
      HttpURLConnection connection = (HttpURLConnection)new URL(address).openConnection();

      try {
         connection.setConnectTimeout(5000);
         connection.setReadTimeout(8000);
         connection.setRequestProperty("User-Agent", "Mozilla/5.0");
         int code = connection.getResponseCode();
         if (code == 204 || code == 404) {
            return null;
         }

         if (code != 200) {
            throw new IOException("HTTP " + code + (code == 429 ? " (rate limited, try again later)" : ""));
         }

         try (InputStream input = connection.getInputStream()) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
               output.write(buffer, 0, read);
               if (output.size() > 65536) {
                  throw new IOException("response too large");
               }
            }

            return new String(output.toByteArray(), StandardCharsets.UTF_8);
         }
      } finally {
         connection.disconnect();
      }
   }

   private static void sendMessage(String message) {
      if (Minecraft.getMinecraft().thePlayer != null) {
         ChatUtil.sendChat3(message);
      }
   }

   private boolean isSelectedSkin(String str) {
      return this.skins.getSelectedValue().equals(str);
   }

   private void onSkinFileDeleted(Path path) {
      String name2 = path.toFile().getName();
      if (name2.endsWith(".png")) {
         String str = name2.substring(0, name2.length() - 4);
         this.skinTextures.remove(str);
         this.updateSkinOptions();
      }
   }

   private void onSkinFileModified(Path path) {
      this.loadSkinFile(path.toFile());
      this.updateSkinOptions();
   }

   private void onSkinFileCreated(Path path) {
      this.loadSkinFile(path.toFile());
      this.updateSkinOptions();
   }

   private void openCustomSkinsFolder() {
      ClientFileUtil.openFolder(this.customSkinsDir);
   }

}
