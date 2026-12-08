package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * Chat-Filter + Markierung: Nachrichten mit bestimmten Wörtern ausblenden (z.B. Werbung), Nachrichten mit deinem
 * Namen oder eigenen Wörtern farbig markieren und dabei piepen.
 */
public final class ChatTools extends Module {
    private final Setting filter = add(Setting.text("filter", "Nachrichten mit diesen Wörtern ausblenden (Komma-Liste), z.B. discord.gg,kaufe,shop", ""));
    private final Setting marks = add(Setting.text("markieren", "Nachrichten mit diesen Wörtern markieren (Komma-Liste). Dein Name ist immer dabei", ""));
    private final Setting myName = add(Setting.bool("meinname", "Nachrichten mit deinem Namen markieren", true));
    private final Setting color = add(Setting.choice("farbe", "Farbe der Markierung", "gelb", "gelb", "gold", "gruen", "aqua", "rot", "pink"));
    private final Setting beep = add(Setting.bool("ton", "Bei einer Markierung piepen", true));

    /** Selbsttest. */
    public static int blocked, marked;

    public ChatTools() {
        super("ChatTools", Category.SONSTIGES, "Chat-Filter (Werbung ausblenden) und Markierung mit Ton, wenn jemand deinen Namen schreibt.");
    }

    private static ChatTools on() {
        try { ChatTools c = TeizenClient.modules().get(ChatTools.class); return c != null && c.isEnabled() ? c : null; } catch (Throwable t) { return null; }
    }

    private static boolean contains(String text, String list) {
        String t = text.toLowerCase(Locale.ROOT);
        for (String w : list.toLowerCase(Locale.ROOT).split(",")) { String x = w.trim(); if (!x.isEmpty() && t.contains(x)) return true; }
        return false;
    }

    /** Soll diese Nachricht durch? (false = ausblenden) */
    public static boolean allow(Component msg) {
        ChatTools c = on();
        if (c == null || msg == null || c.filter.str().isBlank()) return true;
        if (contains(msg.getString(), c.filter.str())) { blocked++; return false; }
        return true;
    }

    /** Markieren: Nachricht farbig + Piep. */
    public static Component highlight(Component msg) {
        ChatTools c = on();
        if (c == null || msg == null) return msg;
        String plain = msg.getString();
        if (plain.contains("Teizen »")) return msg; // eigene Meldungen nie
        boolean hit = contains(plain, c.marks.str());
        if (!hit && c.myName.on() && mc.player != null) {
            String n = mc.player.getName().getString();
            // nicht die eigene Nachricht "<Name> …"
            hit = plain.toLowerCase(Locale.ROOT).contains(n.toLowerCase(Locale.ROOT)) && !plain.startsWith("<" + n + ">");
        }
        if (!hit) return msg;
        marked++;
        if (c.beep.on() && mc.player != null) {
            try {
                mc.getSoundManager().play(new net.minecraft.client.resources.sounds.SimpleSoundInstance(
                        net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL.value().location(), net.minecraft.sounds.SoundSource.MASTER, 0.8f, 1.4f,
                        net.minecraft.util.RandomSource.create(), false, 0, net.minecraft.client.resources.sounds.SoundInstance.Attenuation.NONE, 0, 0, 0, true));
            } catch (Throwable ignored) {}
        }
        String col = switch (c.color.str()) { case "gold" -> "§6"; case "gruen" -> "§a"; case "aqua" -> "§b"; case "rot" -> "§c"; case "pink" -> "§d"; default -> "§e"; };
        return Component.literal(col + "▌ ").append(msg.copy().withStyle(st -> st.withColor(net.minecraft.ChatFormatting.getByCode(col.charAt(1)))));
    }

    public static void register() {
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || allow(message));
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, time) -> allow(message));
    }
}
