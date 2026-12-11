package net.augustus.utils.file;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.File;

public final class NicknameStorage {
   public static final String FILE_NAME = "name.json";
   public static final String KEY = "username";
   public static final int MIN_LENGTH = 3;
   public static final int MAX_LENGTH = 16;

   private NicknameStorage() {
   }

   public static boolean isAllowedChar(char c) {
      return (c >= 'a' && c <= 'z')
         || (c >= 'A' && c <= 'Z')
         || (c >= '0' && c <= '9')
         || c == '_'
         || c == '-'
         || c == '='
         || c == '+';
   }

   public static boolean containsOnlyAllowedChars(String str) {
      if (str == null) {
         return false;
      }

      for (int i = 0; i < str.length(); i++) {
         if (!isAllowedChar(str.charAt(i))) {
            return false;
         }
      }

      return true;
   }

   public static String sanitize(String str) {
      if (str == null) {
         return "";
      }

      StringBuilder builder = new StringBuilder(str.length());

      for (int i = 0; i < str.length(); i++) {
         char c = str.charAt(i);
         if (isAllowedChar(c)) {
            builder.append(c);
         }
      }

      return builder.toString();
   }

   public static boolean isValid(String str) {
      return str != null && str.length() >= MIN_LENGTH && str.length() <= MAX_LENGTH && containsOnlyAllowedChars(str);
   }

   public static File getFile() {
      return new File(ClientPaths.CLIENT_DIR, FILE_NAME);
   }

   public static String load() {
      try {
         File file = getFile();
         if (!file.isFile()) {
            return null;
         }

         JsonObject json = ClientFileUtil.readJsonObject(file, null);
         if (json == null || !json.has(KEY)) {
            return null;
         }

         JsonElement element = json.get(KEY);
         if (element == null || !element.isJsonPrimitive()) {
            return null;
         }

         String name = element.getAsString().trim();
         return isValid(name) ? name : null;
      } catch (Throwable e) {
         System.err.println("[OpenAugustus] Failed to load " + FILE_NAME);
         e.printStackTrace();
         return null;
      }
   }

   public static boolean save(String name) {
      if (!isValid(name)) {
         return false;
      }

      try {
         JsonObject json = new JsonObject();
         json.addProperty(KEY, name);
         ClientFileUtil.writeJsonObject(ClientPaths.CLIENT_DIR, FILE_NAME, json);
         return getFile().isFile();
      } catch (Throwable e) {
         System.err.println("[OpenAugustus] Failed to save " + FILE_NAME);
         e.printStackTrace();
         return false;
      }
   }
}