package dev.teizen.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Ausgaben nur im eigenen Chat (wird nicht an den Server gesendet). */
public final class Chat {
    private static final String PREFIX = "§5§lTeizen §8» §7";

    private Chat() {}

    public static void raw(String msg) {
        Minecraft mc = Minecraft.getInstance();
        if (dev.teizen.client.SelfTest.ACTIVE) dev.teizen.client.TeizenClient.LOG.info("CHAT: " + msg.replaceAll("§.", ""));
        if (mc.gui == null || mc.gui.hud == null) return;
        mc.execute(() -> mc.gui.hud.getChat().addClientSystemMessage(Component.literal(msg)));
    }

    /** Teizen-Nachricht: je nach Einstellung "teizenchat" im Chat, als Popup, beides oder gar nicht. */
    private static void teizen(String msg, int color) {
        String mode = "chat";
        try { var d = dev.teizen.client.gui.Design.get(); if (d != null) mode = d.chat.str(); } catch (Throwable ignored) {}
        if (mode.equals("aus")) {
            if (dev.teizen.client.SelfTest.ACTIVE) dev.teizen.client.TeizenClient.LOG.info("CHAT(aus): " + msg.replaceAll("§.", ""));
            return;
        }
        if (mode.equals("popup") || mode.equals("beides")) dev.teizen.client.gui.Popup.show(msg, color);
        if (mode.equals("chat") || mode.equals("beides")) raw(PREFIX + msg);
        else if (dev.teizen.client.SelfTest.ACTIVE) dev.teizen.client.TeizenClient.LOG.info("CHAT(popup): " + msg.replaceAll("§.", ""));
    }

    public static void info(String msg) { teizen(msg, 0xFF8B5CF6); }

    public static void ok(String msg) { teizen("§a" + msg, 0xFF22C55E); }

    public static void error(String msg) { teizen("§c" + msg, 0xFFEF4444); }
}
