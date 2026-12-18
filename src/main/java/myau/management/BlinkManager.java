package myau.management;

import myau.enums.BlinkModules;
import myau.event.EventTarget;
import myau.event.types.EventType;
import myau.events.PacketEvent;
import myau.events.TickEvent;
import myau.util.PacketUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Packet;
import net.minecraft.network.handshake.client.C00Handshake;
import net.minecraft.network.login.client.C00PacketLoginStart;
import net.minecraft.network.login.client.C01PacketEncryptionResponse;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.client.C01PacketChatMessage;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import net.minecraft.network.status.client.C00PacketServerQuery;
import net.minecraft.network.status.client.C01PacketPing;

import java.util.Deque;
import java.util.concurrent.ConcurrentLinkedDeque;

public class BlinkManager {
    public static Minecraft mc = Minecraft.getMinecraft();
    public BlinkModules blinkModule = BlinkModules.NONE;
    public boolean blinking = false;
    public Deque<Packet<?>> blinkedPackets = new ConcurrentLinkedDeque<>();

    public boolean offerPacket(Packet<?> packet) {
        if (!this.blinking || this.blinkModule == BlinkModules.NONE) {
            return false;
        }
        if (packet instanceof C00PacketKeepAlive || packet instanceof C01PacketChatMessage) {
            return false;
        }
        if (this.blinkedPackets.isEmpty() && packet instanceof C0FPacketConfirmTransaction) {
            return false;
        }
        this.blinkedPackets.offer(packet);
        return true;
    }

    public boolean setBlinkState(boolean state, BlinkModules module) {
        if (module == BlinkModules.NONE) {
            return false;
        }
        if (state) {
            // Taking ownership. If a different module is already blinking we let the
            // caller decide (it must release first) instead of silently double-owning.
            this.blinkModule = module;
            this.blinking = true;
            return true;
        }
        // Releasing. Only the current owner may release, but also allow release when
        // the manager is already idle so callers cannot get stuck returning false.
        if (this.blinkModule != module) {
            return this.blinkModule == BlinkModules.NONE;
        }

        // Detach ownership BEFORE flushing so re-entrant packets sent by the flush
        // (sendPacketNoEvent -> NetworkManager) are not re-captured into the queue.
        this.blinking = false;
        this.blinkModule = BlinkModules.NONE;

        if (Minecraft.getMinecraft().getNetHandler() == null || this.blinkedPackets.isEmpty()) {
            this.blinkedPackets.clear();
            return true;
        }

        Packet<?> blinkedPacket;
        java.util.List<Packet<?>> pending = new java.util.ArrayList<>(this.blinkedPackets);
        this.blinkedPackets.clear();
        for (int i = 0; i < pending.size(); i++) {
            blinkedPacket = pending.get(i);
            PacketUtil.sendPacketNoEvent(blinkedPacket);
        }
        return true;
    }

    public BlinkModules getBlinkingModule() {
        return this.blinkModule;
    }

    public long countMovement() {
        return this.blinkedPackets.stream().filter(packet -> packet instanceof C03PacketPlayer).count();
    }

    public boolean isBlinking() {
        return blinking;
    }

    @EventTarget
    public void onPacket(PacketEvent event) {
        if (event.getPacket() instanceof C00Handshake
                || event.getPacket() instanceof C00PacketLoginStart
                || event.getPacket() instanceof C00PacketServerQuery
                || event.getPacket() instanceof C01PacketPing
                || event.getPacket() instanceof C01PacketEncryptionResponse) {
            this.setBlinkState(false, this.blinkModule);
        }
    }

    @EventTarget
    public void onTick(TickEvent event) {
        if (event.getType() == EventType.POST) {
            if (mc.thePlayer == null || mc.thePlayer.isDead) {
                this.setBlinkState(false, this.blinkModule);
            }
        }
    }
}
