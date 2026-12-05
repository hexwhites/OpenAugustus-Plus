package net.augustus.settings.options;

import net.augustus.settings.SelectableOption;

public enum HudElementOption implements SelectableOption {
   NAME("Name"),
   VERSION("Version"),
   PING("Ping"),
   FPS("FPS"),
   HEAD("Head"),
   NICKNAME("Nickname"),
   TIME("Time");

   private final String name;
   private boolean selected = true;

   private HudElementOption(String name) {
      this.name = name;
   }

   @Override
   public String getName() {
      return this.name;
   }

   @Override
   public boolean isSelected() {
      return this.selected;
   }

   @Override
   public void setSelected(boolean selected) {
      this.selected = selected;
   }
}
