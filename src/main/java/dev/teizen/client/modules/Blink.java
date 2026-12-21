package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.compat.V;
import dev.teizen.client.util.Chat;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Blink: hält deine Bewegungs-Pakete zurück, solange das Modul an ist. Für den Server stehst du still.
 * Beim Ausschalten werden alle Pakete der Reihe nach auf einmal geschickt (du "springst" dann zu deiner echten Stelle).
 * Nur 26.2: ab 26.3 bleibt Blink aus (Server erlaubt nur 1 Positions-Paket pro Tick).
 * Aus Sicherheit schaltet sich Blink nach der eingestellten Zeit selbst aus. Andere Pakete (Keep-Alive, Chat) gehen normal durch.
 */
public final class Blink extends Module {
    private final Setting maxSec = add(Setting.number("sekunden", "Nach so vielen Sekunden schaltet sich Blink selbst aus und schickt alles", 10, 1, 30));

    private static final Deque<Object[]> held = new ArrayDeque<>();
    private static Connection heldConn;
    private static boolean releasing;
    private static volatile boolean active;
    private long startMs;
    /** Zähler (Anzeige + Selbsttest). */
    public static int heldCount, releasedCount;

    public Blink() {
        super("Blink", Category.BEWEGUNG, "Hält deine Bewegung zurück (nur 26.2 – ab 26.3 würde der Server dich rauswerfen).");
    }

    @Override
    protected void onEnable() {
        // Ab 26.3 erlaubt der Server nur 1 Positions-Paket pro Tick: alles auf einmal nachschicken = Rauswurf
        if (!V.MULTI_MOVE_PACKETS) {
            Chat.error("Blink geht ab 26.3 nicht: der Server würde dich beim Ausschalten rauswerfen (Invalid move player packet).");
            setEnabled(false);
            return;
        }
        startMs = System.currentTimeMillis();
        heldCount = 0;
        releasedCount = 0;
        active = true;
    }

    @Override
    protected void onDisable() {
        active = false;
        releaseAll();
    }

    /** Aus dem Connection-Mixin: Paket festhalten? */
    public static boolean hold(Connection conn, Packet<?> packet, ChannelFutureListener listener, boolean flush) {
        if (!active || releasing || !(packet instanceof ServerboundMovePlayerPacket)) return false;
        Minecraft mc = Minecraft.getInstance();
        var cl = mc.getConnection();
        if (cl == null || cl.getConnection() != conn || mc.player == null) return false;
        synchronized (held) {
            if (heldConn != conn) { held.clear(); heldConn = conn; }
            held.add(new Object[]{packet, listener, flush});
            heldCount++;
        }
        return true;
    }

    public static void releaseAll() {
        synchronized (held) {
            releasing = true;
            try {
                while (!held.isEmpty()) {
                    Object[] h = held.poll();
                    try {
                        @SuppressWarnings("unchecked") Packet<?> p = (Packet<?>) h[0];
                        heldConn.send(p, (ChannelFutureListener) h[1], (Boolean) h[2]);
                        releasedCount++;
                    } catch (Throwable t) {
                        TeizenClient.LOG.warn("Blink: Paket konnte nicht gesendet werden", t);
                    }
                }
            } finally {
                releasing = false;
            }
        }
    }

    @Override
    public void onTick() {
        if (!inGame()) {
            // Verbindung weg: nichts mehr schicken, nur aufräumen und ausschalten
            synchronized (held) { held.clear(); }
            setEnabled(false);
            return;
        }
        if (System.currentTimeMillis() - startMs >= maxSec.integer() * 1000L) setEnabled(false);
    }

    @Override
    public String info() {
        synchronized (held) { return held.isEmpty() ? "" : String.valueOf(held.size()); }
    }
}
