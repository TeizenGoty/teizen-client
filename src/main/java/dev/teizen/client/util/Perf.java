package dev.teizen.client.util;

import dev.teizen.client.core.Module;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Leistungs-Messer (///perf): misst einige Sekunden, wie viel Zeit der Client pro Bild (HUD/ESP) und pro Tick braucht
 * und welche Module am meisten verbrauchen. Ist die Messung aus, kostet das nichts (nur ein boolean-Check).
 */
public final class Perf {
    private Perf() {}

    public static volatile boolean on;
    private static long startAt, endAt, hudNs, tickNs;
    private static int frames, ticks;
    private static final Map<String, long[]> mods = new HashMap<>(); // [0] Tick-ns, [1] HUD-ns
    /** Letztes Ergebnis (für den Selbsttest). */
    public static String lastReport = "";
    public static double lastFps, lastHudMs, lastTickMs;

    public static void start(int seconds) {
        mods.clear();
        hudNs = tickNs = 0; frames = ticks = 0;
        startAt = System.nanoTime();
        endAt = startAt + seconds * 1_000_000_000L;
        on = true;
        Chat.ok("Messung läuft " + seconds + " Sekunden … spiel normal weiter.");
    }

    public static void tickModule(Module m, long ns) { mods.computeIfAbsent(m.name, k -> new long[2])[0] += ns; }

    public static void hudModule(Module m, long ns) { mods.computeIfAbsent(m.name, k -> new long[2])[1] += ns; }

    public static void tickDone(long ns) { tickNs += ns; ticks++; }

    public static void frameDone(long ns) {
        hudNs += ns; frames++;
        if (System.nanoTime() >= endAt) finish();
    }

    private static void finish() {
        on = false;
        double sec = Math.max(0.001, (System.nanoTime() - startAt) / 1e9);
        lastFps = frames / sec;
        lastHudMs = frames == 0 ? 0 : hudNs / 1e6 / frames;
        lastTickMs = ticks == 0 ? 0 : tickNs / 1e6 / ticks;
        List<Map.Entry<String, long[]>> list = new ArrayList<>(mods.entrySet());
        final int fr = Math.max(1, frames), tk = Math.max(1, ticks);
        list.sort((a, b) -> Double.compare(cost(b.getValue(), fr, tk), cost(a.getValue(), fr, tk)));
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("§5§lMessung §8» §7%.0f FPS · Teizen-Anzeigen %.2f ms/Bild · Teizen-Tick %.2f ms/Tick (von 50)", lastFps, lastHudMs, lastTickMs));
        int shown = 0;
        for (Map.Entry<String, long[]> e : list) {
            if (shown++ >= 8) break;
            sb.append(String.format("%n§8  %d. §f%s §7%.2f ms/Bild, %.2f ms/Tick", shown, e.getKey(), e.getValue()[1] / 1e6 / fr, e.getValue()[0] / 1e6 / tk));
        }
        if (list.isEmpty()) sb.append("\n§7  Kein Modul war an.");
        lastReport = sb.toString();
        for (String line : lastReport.split("\n")) Chat.raw(line);
        dev.teizen.client.TeizenClient.LOG.info("PERF " + lastReport.replace("\n", " | "));
    }

    private static double cost(long[] v, int fr, int tk) { return v[1] / 1e6 / fr + v[0] / 1e6 / tk * 0.05 * 60; }
}
