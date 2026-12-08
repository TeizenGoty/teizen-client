package dev.teizen.client.util;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Windows-Schriften fürs Menü: "teizenclient:font/win/arial.ttf" wird direkt aus C:\Windows\Fonts gelesen
 * (oder aus den für dich installierten Schriften). Die Dateien werden nicht mitgeliefert.
 */
public final class WinFonts {
    private WinFonts() {}

    /** Für den Selbsttest (Linux, keine Windows-Schriften): diese Datei stattdessen nehmen. */
    public static Path testFallback, testFallbackBold;

    public static Path path(String file) {
        String win = System.getenv("WINDIR");
        if (win == null) win = "C:\\Windows";
        Path[] cands = {
                Path.of(win, "Fonts", file),
                System.getenv("LOCALAPPDATA") == null ? null : Path.of(System.getenv("LOCALAPPDATA"), "Microsoft", "Windows", "Fonts", file),
        };
        for (Path p : cands) if (p != null && Files.isRegularFile(p)) return p;
        if (testFallback != null) {
            boolean b = file.matches(".*(bd|b|bold)\\.ttf$");
            Path t = b && testFallbackBold != null ? testFallbackBold : testFallback;
            if (Files.isRegularFile(t)) return t;
        }
        return null;
    }

    /** Ressource -> Datei auf dem PC (nur für unsere Windows-Schriften), sonst null. */
    public static Path forResource(String namespace, String rpath) {
        if (!"teizenclient".equals(namespace) || !rpath.startsWith("font/win/")) return null;
        String f = rpath.substring("font/win/".length());
        if (f.contains("/") || f.contains("\\") || f.contains("..")) return null;
        return path(f);
    }

    /** Gibt es die Schrift auf diesem PC? */
    public static boolean has(String file) { return path(file) != null; }
}
