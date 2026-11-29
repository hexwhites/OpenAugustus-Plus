package net.optifine;

import net.minecraft.crash.CrashReport;
import net.minecraft.crash.CrashReportCategory;
import net.optifine.config.Config;
import net.optifine.shaders.Shaders;

public class CrashReporter {

   public static void extendCrashReport(CrashReportCategory crashReportCategory) {
      crashReportCategory.addCrashSection("OptiFine Version", Config.getVersion());
      crashReportCategory.addCrashSection("OptiFine Build", Config.getBuild());
      if (Config.getGameSettings() != null) {
         crashReportCategory.addCrashSection("Render Distance Chunks", "" + Config.getChunkViewDistance());
         crashReportCategory.addCrashSection("Mipmaps", "" + Config.getMipmapLevels());
         crashReportCategory.addCrashSection("Anisotropic Filtering", "" + Config.getAnisotropicFilterLevel());
         crashReportCategory.addCrashSection("Antialiasing", "" + Config.getAntialiasingLevel());
         crashReportCategory.addCrashSection("Multitexture", "" + Config.isMultiTexture());
      }

      crashReportCategory.addCrashSection("Shaders", "" + Shaders.getShaderPackName());
      crashReportCategory.addCrashSection("OpenGlVersion", "" + Config.openGlVersion);
      crashReportCategory.addCrashSection("OpenGlRenderer", "" + Config.openGlRenderer);
      crashReportCategory.addCrashSection("OpenGlVendor", "" + Config.openGlVendor);
      crashReportCategory.addCrashSection("CpuCount", "" + Config.getAvailableProcessors());
   }

   public static void onCrashReport(CrashReport crashReport, CrashReportCategory crashReportCategory) {
      if (crashReport.getCrashCause() != null) {
         extendCrashReport(crashReportCategory);
      }
   }
}
