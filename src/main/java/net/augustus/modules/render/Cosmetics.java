package net.augustus.modules.render;

import java.awt.Color;
import java.util.Collection;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.cosmetics.model.CosmeticModel;
import net.augustus.cosmetics.MoreCosmeticsCore;
import net.augustus.settings.ColorSetting;
import net.augustus.cosmetics.CosmeticSettingEntry;
import net.augustus.events.listeners.TickListener;
import net.augustus.cosmetics.CosmeticDataManager;
import net.augustus.settings.SettingVisibilityCondition;
import net.augustus.settings.BooleanValue;
import net.augustus.settings.SettingGroup;
import net.augustus.settings.DoubleValue;
import net.labymod.ModelData;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.entity.EntityPlayerSP;

public class Cosmetics extends Module implements TickListener {
   private final java.util.ArrayList localCosmeticEntries;
   public final BooleanValue hideCosmeticsOfOtherUsers;
   public final BooleanValue hintMessageThatRenderingOfCosmeticsCanBeDisabled;

   public Cosmetics() {
       super("Cosmetics", "Kosmetische Gegenstände", new Color(0, 244, 231, 255), Categorys.RENDER);
      this.localCosmeticEntries = new java.util.ArrayList();
      MoreCosmeticsCore.getInstance().getModelLoader().getModelsByName().forEach((obj, obj2) -> this.registerLocalCosmeticSetting((String)obj, (CosmeticModel)obj2));
      this.hideCosmeticsOfOtherUsers = new BooleanValue(this, "Hide cosmetics of other users", false);
      this.hintMessageThatRenderingOfCosmeticsCanBeDisabled = (BooleanValue)new BooleanValue(this, "Hint message that rendering of cosmetics can be disabled", true).withVisibility(() -> this.isCosmeticsHintVisible());
   }

   public void onEnable() {
   }

   public void onDisable() {
      this.clearLocalPlayerCosmetics();
   }

   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)40);
   }

   public void onTick5() {
   }

   public void applyPlayerCosmetics(AbstractClientPlayer clientPlayer) {
      if (clientPlayer instanceof EntityPlayerSP) {
         this.applyLocalPlayerCosmetics(clientPlayer);
      }
   }

   public void applyLocalPlayerCosmetics(AbstractClientPlayer clientPlayer) {
      if (this.isToggled()) {
         this.applyCosmeticEntries(this.localCosmeticEntries, clientPlayer);
      }
   }

   private void applyCosmeticEntries(Collection items, AbstractClientPlayer clientPlayer) {
      this.updateCosmeticEntries(items, clientPlayer, false);
   }

   private void updateCosmeticEntries(Collection items, AbstractClientPlayer clientPlayer, boolean flag) {
      if (clientPlayer != null && items != null) {
         for (CosmeticSettingEntry cosmeticSettingEntry : (Iterable<CosmeticSettingEntry>)(items)) {
            MoreCosmeticsCore.getInstance().getCosmeticDataManager().applyCosmeticToPlayer(!flag && cosmeticSettingEntry.getEnabledSetting().getValue(), cosmeticSettingEntry.getModel(), clientPlayer, (float)cosmeticSettingEntry.getScale(), (float)cosmeticSettingEntry.getHeight(), cosmeticSettingEntry.getColorSettings());
         }
      }
   }

   public void initLocalPlayerModelData() {

      for (CosmeticSettingEntry cosmeticSettingEntry : (Iterable<CosmeticSettingEntry>)(this.localCosmeticEntries)) {
         CosmeticModel model = cosmeticSettingEntry.getModel();
         ModelData orCreateModelData = MoreCosmeticsCore.getInstance().getCosmeticDataManager().getOrCreateModelData(cosmeticSettingEntry.getModel(), true);
         mc.thePlayer.getCosmetics().putIfAbsent(model.getId(), orCreateModelData.clone_m1());
      }
   }

   public void clearLocalPlayerCosmetics() {
      EntityPlayerSP thePlayer = mc.thePlayer;
      this.updateCosmeticEntries(this.localCosmeticEntries, (AbstractClientPlayer)thePlayer, true);
   }

   private boolean isCosmeticsHintVisible() {
      return !this.hideCosmeticsOfOtherUsers.getValue();
   }

   private void registerLocalCosmeticSetting(String str, CosmeticModel cosmeticModel) {
      SettingGroup doubleValue = (SettingGroup)(new SettingGroup(this, "Group" + str, true)).withDisplayName(str);
      BooleanValue booleanValue = new BooleanValue(this, str, false, doubleValue);
      DoubleValue stringValue = new DoubleValue(this, str + "Scale", 1.0, 0.5, 2.0, 2, doubleValue);
      DoubleValue stringValue2 = stringValue.visibleWhen(() -> booleanValue.getValue());
      stringValue = new DoubleValue(this, str + "Height", 0.0, -2.0, 2.0, 2, doubleValue);
      DoubleValue stringValue3 = stringValue.visibleWhen(() -> booleanValue.getValue());
      ModelData orCreateModelData = MoreCosmeticsCore.getInstance().getCosmeticDataManager().getOrCreateModelData(cosmeticModel, true);
      int length = orCreateModelData.model.length;
      ColorSetting[] colorSettings = new ColorSetting[length];

      for (int i = 0; i < length; i++) {
         String str2 = str + "Color" + i;
         Color color2 = new Color(orCreateModelData.model[i].color);
         colorSettings[i] = (ColorSetting)new ColorSetting(this, str2, color2, doubleValue).withVisibility(() -> booleanValue.getValue());
      }

      this.localCosmeticEntries.add(new CosmeticSettingEntry(cosmeticModel, booleanValue, stringValue2, stringValue3, colorSettings, null));
   }


}
