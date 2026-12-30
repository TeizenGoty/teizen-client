package dev.teizen.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.teizen.client.core.Commands;
import dev.teizen.client.core.Config;
import dev.teizen.client.core.Finder;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.ModuleManager;
import dev.teizen.client.gui.ClickGui;
import dev.teizen.client.gui.Hud;
import dev.teizen.client.util.Chat;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import dev.teizen.client.compat.K;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

public final class TeizenClient implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("TeizenClient");
    private static ModuleManager modules;
    /** Taste fürs Menü (Standard: rechte Shift-Taste). */
    public static int menuKey = K.RIGHT_SHIFT;
    /** Build-Kennung (steht oben links im Menü) – so sieht man, welche Jar läuft. */
    public static final String BUILD = "16.12-BS";

    private final Map<Integer, Boolean> wasDown = new HashMap<>();
    private boolean greeted;

    public static ModuleManager modules() { return modules; }

    @Override
    public void onInitializeClient() {
        if (SelfTest.ACTIVE) { // Linux-Testrechner hat keine Windows-Schriften -> DejaVu als Ersatz
            dev.teizen.client.util.WinFonts.testFallback = java.nio.file.Path.of("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf");
            dev.teizen.client.util.WinFonts.testFallbackBold = java.nio.file.Path.of("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf");
        }
        modules = new ModuleManager();
        Config.load();
        // Tasten unter Optionen -> Steuerung (Kategorie "Teizen Client")
        dev.teizen.client.core.KeyBinds.register();

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            handleKeys(mc);
            SelfTest.tick();
            try { dev.teizen.client.gui.TradeScreen.tick(mc); } catch (Throwable t) { LOG.warn("Villager-Handel", t); }
            try { dev.teizen.client.modules.VerlustListe.globalTick(); dev.teizen.client.core.BotStats.tick(); dev.teizen.client.modules.VillagerListe.globalTick(); } catch (Throwable t) { LOG.warn("Verlust/Statistik", t); }
            modules.get(dev.teizen.client.modules.AutoReconnect.class).globalTick(mc);
            if (mc.player == null || mc.level == null) { greeted = false; dev.teizen.client.modules.ShulkerUnpacker.reset(); dev.teizen.client.core.Locator.tick(); return; }
            if (!greeted) {
                greeted = true;
                if (dev.teizen.client.core.Lock.ok()) Chat.info("geladen! §f" + dev.teizen.client.gui.SettingsScreen.keyName(menuKey) + "§7 = Menü, §f///help§7 = Befehle");
                else Chat.error(dev.teizen.client.core.Lock.message());
            }
            modules.tick();
            // Shulker aus dem Inventar ausräumen (///shulker oder nach ChestStealer) – läuft auch, wenn ChestStealer aus ist
            try {
                dev.teizen.client.modules.ShulkerUnpacker.tick();
            } catch (Throwable t) {
                LOG.error("Fehler beim Shulker-Ausräumen", t);
                dev.teizen.client.modules.ShulkerUnpacker.reset();
                Chat.error("Shulker-Ausräumen abgebrochen: " + t);
            }
            dev.teizen.client.core.FarPlayers.tick();
            dev.teizen.client.util.ServerQuery.tick();
            dev.teizen.client.core.Seed.tick();
            dev.teizen.client.core.Restore.tick(mc);
            dev.teizen.client.util.SchematicPaste.tick();
            modules.get(dev.teizen.client.modules.Fly.class).fallGuard();
            Finder.tick();
            dev.teizen.client.core.Locator.tick();
        });

        // ///-Befehle abfangen (Minecraft sieht "///xray" als Befehl "//xray")
        ClientSendMessageEvents.ALLOW_COMMAND.register(command -> !Commands.handle("/" + command));
        ClientSendMessageEvents.ALLOW_CHAT.register(message -> !Commands.handle(message));
        // Vorschläge beim Tippen von "///" (wie bei normalen Befehlen)
        dev.teizen.client.core.CommandSuggestions.register();
        // /locate-Antworten aus dem Chat lesen (StructureFinder, PortalFinder, ///find structure)
        dev.teizen.client.core.Locator.register();
        // Countdown auf dem "Verbindung getrennt"-Bildschirm
        dev.teizen.client.modules.AutoReconnect.register();
        dev.teizen.client.modules.ChatSpammer.register();
        dev.teizen.client.modules.EnchantPreview.register();
        // Villager-Handel: Knopf "Bücher & Preise" / groß öffnen
        dev.teizen.client.gui.TradeScreen.register();
        dev.teizen.client.modules.MuellWeg.register();
        dev.teizen.client.modules.ChatTools.register();
        dev.teizen.client.modules.VillagerListe.register();
        dev.teizen.client.modules.KistenKnoepfe.register();
        // Antworten auf /data-Abfragen (PlayerFinder, Radar, PotionHUD, EnchantPreview) lesen und verstecken
        dev.teizen.client.util.ServerQuery.register();

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("teizenclient", "hud"), new dev.teizen.client.gui.HudEl());

        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
            Config.save();
            // SeedCrackerX lässt beim Beenden Threads offen -> Minecraft hängt und schreibt einen Crash-Report
            dev.teizen.client.core.Seed.stopCracker();
            dev.teizen.client.util.CleanExit.arm();
        });
        LOG.info("Teizen Client geladen ({} Funktionen, Key-Pflicht={}, Key-Mod da={})", modules.all().size(),
                dev.teizen.client.core.Lock.REQUIRED, dev.teizen.client.core.Lock.keyPresent());
    }

    /** Hat irgendeine Funktion diese Taste als Kombi (Strg/Shift/Alt + Taste)? */
    private boolean anyComboOn(int key) {
        for (Module m : modules.all()) if (m.key == key && m.mods != 0) return true;
        return false;
    }

    /** Schaltet die Donut-Makros aus (Notaus). */
    private void stopMacros() {
        boolean any = false;
        for (Class<? extends Module> c : java.util.List.of(dev.teizen.client.modules.AuctionSniper.class, dev.teizen.client.modules.ItemFlip.class,
                dev.teizen.client.modules.AutoSell.class, dev.teizen.client.modules.TotemVerkauf.class, dev.teizen.client.modules.DonutRtp.class, dev.teizen.client.modules.Tunnel.class)) {
            Module m = modules.get(c);
            if (m != null && m.isEnabled()) { m.setEnabled(false); any = true; }
        }
        if (any) dev.teizen.client.util.Chat.ok("Notaus: Kauf-/Verkaufs-Makros sind aus.");
    }

    private boolean pressed(Minecraft mc, int key) {
        boolean down = dev.teizen.client.compat.V.isKeyDown(key);
        Boolean before = wasDown.put(key, down);
        return down && (before == null || !before);
    }

    /** Im letzten Tick war ein Fenster offen, das keine Kiste ist (z.B. Teizen-Menü, Pause-Menü, Chat). */
    private boolean otherScreenLastTick;

    private void handleKeys(Minecraft mc) {
        if (mc.getWindow() == null) return;
        dev.teizen.client.core.KeyBinds.tick(mc);
        boolean noScreen = mc.gui.screen() == null;
        // Notaus: Esc oder die Menü-Taste stoppt die Kauf-/Verkaufs-Makros (auch im Auktionshaus-Fenster)
        boolean menuDown = pressed(mc, menuKey), escDown = pressed(mc, dev.teizen.client.compat.K.ESCAPE);
        // Notaus nur in der Welt oder in Kisten-/AH-Fenstern. NICHT, wenn mit dieser Taste gerade ein anderes Fenster
        // (z.B. das Teizen-Menü) geschlossen wurde – sonst geht ein Makro beim Zumachen des Menüs sofort wieder aus.
        boolean container = mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
        boolean justClosed = noScreen && otherScreenLastTick;
        if ((escDown || menuDown && !noScreen) && mc.player != null && !justClosed && (noScreen || container)) stopMacros();
        otherScreenLastTick = !noScreen && !container;
        if (menuDown && noScreen && mc.player != null) {
            mc.gui.setScreen(dev.teizen.client.core.Lock.menu(ClickGui::new));
        }
        // jede Taste nur einmal abfragen (mehrere Funktionen können dieselbe Taste mit anderen Zusatztasten haben)
        java.util.Map<Integer, Boolean> now = new java.util.HashMap<>();
        int mods = Module.modsDown();
        for (Module m : modules.all()) {
            if (m.key < 0 || m.key == menuKey) continue;
            boolean p = now.computeIfAbsent(m.key, k -> pressed(mc, k));
            // ohne Kombi: geht wie bisher auch mit Shift/Strg – außer es gibt für die Taste auch eine Kombi
            boolean modsOk = m.mods == 0 ? (mods == 0 || !anyComboOn(m.key)) : mods == m.mods;
            if (p && modsOk && noScreen && mc.player != null) {
                m.toggle();
                Config.save();
            }
        }
        // Profil-Tasten (Profil-Menü): Taste = Profil laden
        for (dev.teizen.client.core.Profiles.Profile pr : dev.teizen.client.core.Profiles.all()) {
            if (pr.key < 0 || pr.key == menuKey) continue;
            boolean p = now.computeIfAbsent(pr.key, k -> pressed(mc, k));
            if (p && noScreen && mc.player != null && mods == 0) { dev.teizen.client.core.Profiles.load(pr.name()); break; }
        }
    }
}
