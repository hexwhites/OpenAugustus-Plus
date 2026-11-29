package net.augustus.utils;

public class HolidayDetector {
   private static ClientHoliday detectedHoliday;
   private static boolean checked;

   private static ClientHoliday detectHoliday() {
      for (ClientHoliday clientHoliday : ClientHoliday.values()) {
         if (clientHoliday.active) {
            return clientHoliday;
         }
      }

      return null;
   }

   public static ClientHoliday getCurrentHoliday() {
      return null;
   }

   static {
      detectedHoliday = null;
      checked = false;
   }
}
