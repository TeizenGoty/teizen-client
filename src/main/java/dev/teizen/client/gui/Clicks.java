package dev.teizen.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** Klick-Geräusche im Menü: 20 eigene Klänge zur Auswahl (0 = aus). Lautstärke in den Einstellungen. */
public final class Clicks {
    private Clicks() {}

    public static final String[] NAMES = {"aus", "Pop", "Blub", "Tick", "Tock", "Glas", "Holz", "Taste", "Tropfen", "Soft", "Knack",
            "Blase", "Glocke", "Laser", "Münze", "Klack", "Piep", "Bass", "Kristall", "Schnipp", "Retro"};
    /** Gewählter Klang (Index in NAMES). */
    public static int current = 1;
    /** Für den Selbsttest: so oft wurde ein Klick abgespielt. */
    public static int played;

    public static String name() { sync(); return NAMES[Math.floorMod(current, NAMES.length)]; }

    private static String seen;

    /** Mit der Einstellung "klick" (Einstellungen) abgleichen – wer zuletzt geändert hat, gewinnt. */
    public static void sync() {
        Design d = Design.get();
        if (d == null) return;
        String v = d.klick.str();
        if (seen == null) { d.klick.setText(NAMES[Math.floorMod(current, NAMES.length)]); seen = d.klick.str(); return; }
        if (!v.equalsIgnoreCase(seen)) {
            for (int i = 0; i < NAMES.length; i++) if (NAMES[i].equalsIgnoreCase(v)) current = i;
            seen = v;
        }
    }

    private static void pushToSetting() {
        Design d = Design.get();
        if (d == null) return;
        d.klick.setText(NAMES[Math.floorMod(current, NAMES.length)]);
        seen = d.klick.str();
    }

    /** Nächster (d = 1) oder voriger (d = -1) Klang, gleich zum Anhören. */
    public static void cycle(int d) {
        sync();
        current = Math.floorMod(current + d, NAMES.length);
        pushToSetting();
        play(1f);
    }

    /** Name setzen (///klick). @return false wenn es den Namen nicht gibt */
    public static boolean set(String n) {
        for (int i = 0; i < NAMES.length; i++) if (NAMES[i].equalsIgnoreCase(n)) { current = i; pushToSetting(); play(1f); return true; }
        return false;
    }

    public static void play(float pitch) {
        sync();
        if (current <= 0 || current >= NAMES.length) return;
        float vol = 0.7f * Design.volume() / 0.7f;
        if (vol <= 0.001f) return;
        try {
            Identifier id = Identifier.fromNamespaceAndPath("teizenclient", "click_" + current);
            Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(id, SoundSource.MASTER, Math.min(1f, vol), pitch,
                    RandomSource.create(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
            played++;
        } catch (Throwable ignored) {}
    }
}
