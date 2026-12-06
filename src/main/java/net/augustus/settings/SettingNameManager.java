package net.augustus.settings;

import net.augustus.Augustus;
import net.augustus.ClientManagers;
import net.augustus.modules.Module;
import net.augustus.modules.render.ClickGui;
import net.augustus.utils.file.ClientFileUtil;
import net.augustus.utils.file.ClientPaths;
import net.augustus.utils.file.DirectoryWatchService;
import net.augustus.utils.file.DirectoryWatcher;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SettingNameManager {
   public static String SETTINGS_NAMES_DIR = ClientPaths.CLIENT_DIR + File.separator + "settings" + File.separator + "settingsnames" + File.separator;
   private static final String ENGLISH_NEW_RESOURCE = "assets/augustus/English_New.txt";
   private static final String RUSSIAN_RESOURCE = "assets/augustus/Russian.txt";
   private static final Pattern PLACEHOLDER = Pattern.compile("\\{(?:module|id|n|value)?\\}");
   private static final Pattern ID = Pattern.compile("[a-z0-9_]+");
   private static NameTable russianTable;
   private static volatile NameTable shownNames;
   private static volatile int labelGeneration;
   private final ExecutorService reloadExecutor = Executors.newSingleThreadExecutor(runnable -> {
      Thread thread = new Thread(runnable, "Setting name reload");
      thread.setDaemon(true);
      return thread;
   });
   private final AtomicInteger reloadGeneration = new AtomicInteger();

   public void initialize() {
      String str = ClientPaths.FOLDER_NAME + "/settings/settingsnames";
      String str2 = str;
      ClientFileUtil.extractResource("assets/augustus/English_New.txt", str2, true);
      this.loadLanguageFile("English_New");
      this.exportDefaultNames();
      StringValue settingNames = Augustus.getInstance().getModuleManager().clickGui.settingNames;
      settingNames.setOptions(Augustus.getInstance().getSettingNameManager().listLanguageFiles());
      SettingNameManager settingNameManager = Augustus.getInstance().getSettingNameManager();
      str = settingNames.getSelectedValue();
      settingNames.setSelectedValue(settingNameManager.resolveValidLanguage(str, settingNames.getOptions()));
      DirectoryWatcher directoryWatcher = DirectoryWatchService.watch(SETTINGS_NAMES_DIR);
      directoryWatcher = directoryWatcher.onCreate(obj -> onNameFileCreated(settingNames, (Path)obj));
      directoryWatcher = directoryWatcher.onModify(obj2 -> onNameFileModified(settingNames, (Path)obj2));
      directoryWatcher.onDelete(obj3 -> onNameFileDeleted(settingNames, (Path)obj3)).register();
   }

   private static void onNameFileDeleted(StringValue booleansSetting, Path path) {
      booleansSetting.setOptions(Augustus.getInstance().getSettingNameManager().listLanguageFiles());
      booleansSetting.setSelectedValue(Augustus.getInstance().getSettingNameManager().resolveValidLanguage(booleansSetting.getSelectedValue(), booleansSetting.getOptions()));
   }

   private static void onNameFileModified(StringValue booleansSetting, Path path) {
      String name = path.toFile().getName();
      if (name.substring(0, name.lastIndexOf(46)).equals(booleansSetting.getSelectedValue()) && !ClientManagers.moduleManager.clickGui.isRussian()) {
         Augustus.getInstance().getSettingNameManager().requestReload();
      }
   }

   public synchronized void exportDefaultNames() {
      ClientFileUtil.ensureDirectory(SETTINGS_NAMES_DIR);
      String str = ClientPaths.FOLDER_NAME + "/settings/settingsnames";
      ClientFileUtil.extractResource("assets/augustus/English_New.txt", str, false);
      Map<String, String> englishNames = readBundledNames(ENGLISH_NEW_RESOURCE);

      try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(SETTINGS_NAMES_DIR + "English_New.txt"), StandardCharsets.UTF_8))) {
         for (Setting setting : (Iterable<Setting>)(ClientManagers.settingManager.getSettings())) {
            if (!setting.getParentModule().equals(ClientManagers.moduleManager.motionModifier) && !setting.getParentModule().equals(ClientManagers.moduleManager.clientAntiCheat)) {

               for (String str3 : setting.getTranslationKeys()) {
                  String str4 = setting.getParentModule().getCategorys().name().toLowerCase(Locale.ROOT)
                     + "."
                     + setting.getParentModuleName().toLowerCase(Locale.ROOT)
                     + "."
                     + str3.toLowerCase(Locale.ROOT);
                  String name = englishNames.get(str4);
                  writer.write(str4 + "::" + (name != null ? name : "") + ";");
                  writer.newLine();
               }
            }
         }
      } catch (IOException e) {
         e.printStackTrace();
      }
   }

   public synchronized void loadLanguageFile(String str) {
      for (Setting setting : (Iterable<Setting>)(ClientManagers.settingManager.getSettings())) {
         setting.applyTranslation("", "English_Default");
      }

      if (!str.equals("English_Default")) {
         String str3 = SETTINGS_NAMES_DIR + str + ".txt";
         ClientFileUtil.ensureDirectory(SETTINGS_NAMES_DIR);
         if (!new File(str3).exists()) {
            this.exportDefaultNames();
         }

         Map<String, Setting> settingsByKey = new HashMap<>();
         for (Setting setting : (Iterable<Setting>)(ClientManagers.settingManager.getSettings())) {
            Module module = setting.getParentModule();
            if (module != null) {
               String prefix = module.getCategorys().name().toLowerCase(Locale.ROOT) + "." + module.getName().toLowerCase(Locale.ROOT) + ".";
               for (String key : setting.getTranslationKeys()) {
                  settingsByKey.putIfAbsent(prefix + key.toLowerCase(Locale.ROOT), setting);
               }
            }
         }

         try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(str3), StandardCharsets.UTF_8))) {
            String str4;
            while ((str4 = reader.readLine()) != null) {
               String[] strings = str4.split("::");
               if (strings.length > 1) {
                  String fullKey = strings[0];
                  int first = fullKey.indexOf('.');
                  int second = first < 0 ? -1 : fullKey.indexOf('.', first + 1);
                  if (second > 0) {
                     int third = fullKey.indexOf('.', second + 1);
                     String key = third < 0 ? fullKey.substring(second + 1) : fullKey.substring(second + 1, third);
                     Setting setting2 = settingsByKey.get((fullKey.substring(0, second + 1) + key).toLowerCase(Locale.ROOT));
                     if (setting2 != null) {
                        setting2.applyTranslation(key, this.joinTranslationValue(strings));
                     }
                  }
               }
            }
         } catch (IOException e) {
            e.printStackTrace();
         }
      }
   }

   private static void onNameFileCreated(StringValue booleansSetting, Path path) {
      booleansSetting.setOptions(Augustus.getInstance().getSettingNameManager().listLanguageFiles());
      booleansSetting.setSelectedValue(Augustus.getInstance().getSettingNameManager().resolveValidLanguage(booleansSetting.getSelectedValue(), booleansSetting.getOptions()));
   }

   private String joinTranslationValue(String[] strings) {
      StringBuilder sb = new StringBuilder();

      for (int i = 1; i < strings.length; i++) {
         sb.append(strings[i]);
         if (i > 1 && i < strings.length - 1) {
            sb.append("::");
         }
      }

      return sb.deleteCharAt(sb.length() - 1).toString();
   }

   public String[] listLanguageFiles() {
      ArrayList list = new ArrayList();
      File file = new File(SETTINGS_NAMES_DIR);
      ClientFileUtil.ensureDirectory(SETTINGS_NAMES_DIR);
      File[] files = file.listFiles();
      list.add("English_Default");
      if (files != null) {
         for (File file2 : files) {
            String name = file2.getName();
            if (name.endsWith(".txt")) {
               list.add(name.substring(0, Math.max(0, name.length() - 4)));
            }
         }
      }

      return (String[])list.toArray(new String[0]);
   }

   public String resolveValidLanguage(String str, String[] strings) {
      if (strings.length < 1) {
         return "";
      } else {
         for (String str2 : strings) {
            if (str2.equals(str)) {
               return str;
            }
         }

         return strings[0];
      }
   }

   public void requestReload() {
      int generation = this.reloadGeneration.incrementAndGet();
      this.reloadExecutor.execute(() -> {
         if (generation == this.reloadGeneration.get()) {
            try {
               this.reloadSelectedNames();
            } catch (Throwable t) {
               t.printStackTrace();
            }
         }
      });
   }

   private void reloadSelectedNames() {
      ClickGui clickGui = ClientManagers.moduleManager.clickGui;
      if (clickGui.isRussian()) {
         shownNames = getRussianTable();
         this.loadLanguageFile("English_Default");
      } else {
         shownNames = null;
         this.loadLanguageFile(clickGui.settingNames.getSelectedValue());
      }

      labelGeneration++;
   }

   public static int getLabelGeneration() {
      return labelGeneration;
   }

   public static String translate(String text) {
      NameTable names = shownNames;
      return names != null && text != null ? names.translate(text) : text;
   }

   public static String displayOption(Setting setting, String option) {
      NameTable names = shownNames;
      return names != null && option != null && !option.isEmpty() ? names.translateOption(setting, option) : option;
   }

   private static synchronized NameTable getRussianTable() {
      if (russianTable == null) {
         russianTable = readNameTable(RUSSIAN_RESOURCE);
      }

      return russianTable;
   }

   private static NameTable readNameTable(String resource) {
      NameTable table = new NameTable();
      for (Module module : (Iterable<Module>)(ClientManagers.moduleManager.getModules())) {
         table.moduleNames.add(module.getName());
      }

      InputStream stream = SettingNameManager.class.getClassLoader().getResourceAsStream(resource);
      if (stream != null) {
         try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
               if (line.startsWith("@=")) {
                  table.translatedOptions.add(line.substring(2).trim());
               } else if (line.startsWith("@+")) {
                  table.translatedValues.add(line.substring(2).trim());
               } else if (line.startsWith("@")) {
                  table.keptValues.add(line.substring(1).trim());
               }

               int separator = line.indexOf("::");
               if (separator > 0 && !line.startsWith("#")) {
                  String english = line.substring(0, separator);
                  String name = line.substring(separator + 2);
                  if (name.endsWith(";")) {
                     name = name.substring(0, name.length() - 1);
                  }

                  if (PLACEHOLDER.matcher(english).find()) {
                     table.templates.add(new Template(english, name));
                  } else {
                     table.exact.putIfAbsent(english, name);
                     table.normalized.putIfAbsent(normalize(english), name);
                  }
               }
            }
         } catch (IOException e) {
            e.printStackTrace();
         }
      }

      return table;
   }

   private static String normalize(String str) {
      StringBuilder sb = new StringBuilder(str.length());
      for (int i = 0; i < str.length(); i++) {
         char c = str.charAt(i);
         if (!Character.isWhitespace(c)) {
            sb.append(Character.toLowerCase(c));
         }
      }

      return sb.toString();
   }

   private static String lowerFirst(String str) {
      return str.length() > 1 && Character.isUpperCase(str.charAt(0)) && Character.isLowerCase(str.charAt(1)) && Character.UnicodeBlock.of(str.charAt(0)) == Character.UnicodeBlock.CYRILLIC
         ? Character.toLowerCase(str.charAt(0)) + str.substring(1)
         : str;
   }

   private static Map<String, String> readBundledNames(String resource) {
      Map<String, String> names = new HashMap<>();
      InputStream stream = SettingNameManager.class.getClassLoader().getResourceAsStream(resource);
      if (stream == null) {
         return names;
      } else {
         try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
               int separator = line.indexOf("::");
               if (separator > 0 && !line.startsWith("#")) {
                  String name = line.substring(separator + 2);
                  if (name.endsWith(";")) {
                     name = name.substring(0, name.length() - 1);
                  }

                  names.putIfAbsent(line.substring(0, separator).toLowerCase(Locale.ROOT), name);
               }
            }
         } catch (IOException e) {
            e.printStackTrace();
         }

         return names;
      }
   }

   private static final class NameTable {
      private final Map<String, String> exact = new HashMap<>();
      private final Map<String, String> normalized = new HashMap<>();
      private final List<Template> templates = new ArrayList<>();
      private final Set<String> moduleNames = new HashSet<>();
      private final Set<String> keptValues = new HashSet<>();
      private final Set<String> translatedValues = new HashSet<>();
      private final Set<String> translatedOptions = new HashSet<>();
      private final Map<String, String> cache = new ConcurrentHashMap<>();

      private String translateOption(Setting setting, String option) {
         String label = setting.getBaseDisplayName();
         String scoped = setting.getParentModuleName() + "/" + label;
         String own = this.exact.get(scoped + "/" + option);
         if (own != null) {
            return own;
         } else {
            boolean listed = this.translatedValues.contains(scoped) || this.translatedValues.contains(label);
            boolean translated = this.translatedOptions.contains(option)
               || this.translatedOptions.contains(scoped + "/" + option)
               || (Character.isLowerCase(option.charAt(0)) || setting instanceof ModeSetting || setting instanceof MultiModeSetting
                  ? listed
                  : !this.keptValues.contains(scoped) && !this.keptValues.contains(label));
            return translated ? this.translate(option) : option;
         }
      }

      private String translate(String text) {
         String cached = this.cache.get(text);
         if (cached != null) {
            return cached;
         } else {
            String result;
            if (text.indexOf('\n') >= 0) {
               StringBuilder sb = new StringBuilder();
               String[] lines = text.split("\n", -1);
               for (int i = 0; i < lines.length; i++) {
                  if (i > 0) {
                     sb.append('\n');
                  }

                  sb.append(this.translate(lines[i]));
               }

               result = sb.toString();
            } else {
               String name = ID.matcher(text).matches() ? this.exact.get(text) : this.lookup(text, 0);
               result = name == null ? text : text.length() > 1 && text.equals(text.toUpperCase(Locale.ROOT)) && !text.equals(text.toLowerCase(Locale.ROOT)) ? name.toUpperCase(Locale.ROOT) : name;
            }

            if (this.cache.size() > 20000) {
               this.cache.clear();
            }

            this.cache.put(text, result);
            return result;
         }
      }

      private String lookup(String text, int depth) {
         if (text.isEmpty()) {
            return null;
         } else {
            String name = this.exact.get(text);
            if (name == null) {
               name = this.normalized.get(normalize(text));
            }

            if (name == null && depth < 4) {
               for (Template template : this.templates) {
                  name = template.apply(this, text, depth);
                  if (name != null) {
                     break;
                  }
               }
            }

            return name;
         }
      }
   }

   private static final class Template {
      private final Pattern pattern;
      private final List<String> placeholders = new ArrayList<>();
      private final String name;

      private Template(String english, String name) {
         this.name = name;
         StringBuilder regex = new StringBuilder();
         Matcher matcher = PLACEHOLDER.matcher(english);
         int last = 0;

         while (matcher.find()) {
            regex.append(Pattern.quote(english.substring(last, matcher.start())));
            String placeholder = matcher.group();
            switch (placeholder) {
               case "{}":
                  regex.append("(.+?)");
                  break;
               case "{n}":
                  regex.append("(-?\\d+(?:[.,]\\d+)?)");
                  break;
               case "{id}":
                  regex.append("([a-z0-9_]+)");
                  break;
               default:
                  regex.append("(.+)");
            }

            this.placeholders.add(placeholder);
            last = matcher.end();
         }

         regex.append(Pattern.quote(english.substring(last)));
         this.pattern = Pattern.compile(regex.toString());
      }

      private String apply(NameTable table, String text, int depth) {
         Matcher matcher = this.pattern.matcher(text);
         if (!matcher.matches()) {
            return null;
         } else {
            Map<String, String> values = new HashMap<>();
            List<String> numbers = new ArrayList<>();

            for (int i = 0; i < this.placeholders.size(); i++) {
               String placeholder = this.placeholders.get(i);
               String group = matcher.group(i + 1);
               if (placeholder.equals("{}")) {
                  group = table.lookup(group.trim(), depth + 1);
                  if (group == null) {
                     return null;
                  }
               } else if (placeholder.equals("{module}") && !table.moduleNames.contains(group)) {
                  return null;
               }

               if (placeholder.equals("{n}")) {
                  numbers.add(group);
               } else {
                  values.put(placeholder, group);
               }
            }

            StringBuilder sb = new StringBuilder();
            Matcher nameMatcher = PLACEHOLDER.matcher(this.name);
            int last = 0;
            int number = 0;

            while (nameMatcher.find()) {
               sb.append(this.name, last, nameMatcher.start());
               String placeholder = nameMatcher.group();
               String value = placeholder.equals("{n}") ? (number < numbers.size() ? numbers.get(number++) : "") : values.get(placeholder);
               if (value != null) {
                  sb.append(placeholder.equals("{}") && nameMatcher.start() > 0 ? lowerFirst(value) : value);
               }

               last = nameMatcher.end();
            }

            sb.append(this.name.substring(last));
            return sb.toString();
         }
      }
   }
}
