package myau.module.modules;

import myau.Myau;
import myau.enums.BlinkModules;
import myau.event.EventTarget;
import myau.event.types.EventType;
import myau.event.types.Priority;
import myau.events.LoadWorldEvent;
import myau.events.TickEvent;
import myau.module.Module;
import myau.property.properties.IntProperty;
import myau.property.properties.ModeProperty;

public class Blink extends Module {
    public final ModeProperty mode = new ModeProperty("mode", 0, new String[]{"DEFAULT", "PULSE"});
    public final IntProperty ticks = new IntProperty("ticks", 20, 0, 1200);

    public Blink() {
        super("Blink", false);
    }

    @EventTarget(Priority.LOWEST)
    public void onTick(TickEvent event) {
        if (!this.isEnabled() || event.getType() != EventType.POST) {
            return;
        }

        BlinkModules current = Myau.blinkManager.getBlinkingModule();
        if (current != BlinkModules.BLINK) {
            // Ownership was lost to another module (AntiVoid/NoFall/KillAura...) or was
            // cleared externally. Only self-disable when this is a genuine handover.
            // If the manager is idle (NONE), re-claim instead of silently dying.
            if (!Myau.blinkManager.isBlinking() && current == BlinkModules.NONE) {
                if (!Myau.blinkManager.setBlinkState(true, BlinkModules.BLINK)) {
                    this.setEnabled(false);
                }
            } else {
                this.setEnabled(false);
            }
            return;
        }

        if (this.ticks.getValue() > 0 && Myau.blinkManager.countMovement() > (long) this.ticks.getValue()) {
            switch (this.mode.getValue()) {
                case 0:
                    this.setEnabled(false);
                    break;
                case 1:
                    Myau.blinkManager.setBlinkState(false, BlinkModules.BLINK);
                    Myau.blinkManager.setBlinkState(true, BlinkModules.BLINK);
                    break;
                default:
                    break;
            }
        }
    }

    @EventTarget
    public void onWorldLoad(LoadWorldEvent event) {
        this.setEnabled(false);
    }

    @Override
    public void onEnabled() {
        Myau.blinkManager.setBlinkState(false, Myau.blinkManager.getBlinkingModule());
        Myau.blinkManager.setBlinkState(true, BlinkModules.BLINK);
    }

    @Override
    public void onDisabled() {
        Myau.blinkManager.setBlinkState(false, BlinkModules.BLINK);
    }
}
