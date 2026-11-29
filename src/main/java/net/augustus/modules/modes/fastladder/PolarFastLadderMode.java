package net.augustus.modules.modes.fastladder;

import de.florianmichael.dietrichevents2.StateTypes;
import net.augustus.events.EventMotion;
import net.augustus.events.listeners.MotionListener;
import net.augustus.modules.movement.FastLadder;
import net.augustus.settings.DoubleValue;
import net.augustus.settings.SettingGroup;

public class PolarFastLadderMode extends FastLadderMode implements MotionListener {

    public final DoubleValue polarMotionY;

    public PolarFastLadderMode(FastLadder fastLadder, SettingGroup doubleValue) {
        super(fastLadder, doubleValue, "Polar");
        DoubleValue stringValue = new DoubleValue(this.parentModule, "PolarMotionY", 0.4, 0.2, 0.6, 3, this.modeSetting);
        stringValue = stringValue.named("PolarY");
        this.polarMotionY = stringValue.visibleWhen(() -> this.isSelected());
    }

    @Override
    public void onMotion(EventMotion event) {
        if (event.getState() == StateTypes.PRE) {
            if (!((FastLadder) this.parentModule).isClimbing()) return;
            event.setOnGround(true);
            mc.thePlayer.motionY = polarMotionY.getValue();
        }
    }

    @Override
    public void updateEventSubscriptions() {
        this.toggleEventSubscription((byte)18);
    }

    @Override
    public void onDisable() {

    }

    @Override
    public void onEnable() {

    }
}
