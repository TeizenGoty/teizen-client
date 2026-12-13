package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * GodPvP: gewinnt fast jeden Kampf – ganz ohne OP. Es macht NICHT unsterblich (das bräuchte OP), sondern schaltet
 * mit einem Klick die starken Kampf-Helfer zusammen an: KillAura, Reichweite, Ziel-Hilfe, TriggerBot, Crits und Schutz
 * (AutoTotem, AutoArmor, AutoShield, AntiKnockback, Velocity). Dazu: Streitkolben (MaceSwap, klappt auch beim Fliegen),
 * Schild-Brecher (Axt gegen blockende Gegner) und immer die beste Waffe in der Hand. Beim Ausschalten gehen nur die aus,
 * die GodPvP selbst angemacht hat – was du vorher schon an hattest, bleibt an.
 */
public final class GodPvP extends Module {
    private final Setting killaura = add(Setting.bool("killaura", "Automatisch auf Gegner einschlagen (KillAura)", true));
    private final Setting reach = add(Setting.bool("reichweite", "Größere Reichweite (Reach)", true));
    private final Setting aim = add(Setting.bool("zielhilfe", "Ziel-Hilfe: zielt automatisch auf Gegner (AimAssist)", true));
    private final Setting trigger = add(Setting.bool("triggerbot", "Schlägt sofort zu, wenn du einen Gegner ansiehst (TriggerBot)", true));
    private final Setting crits = add(Setting.bool("crits", "Immer kritische Treffer (Criticals)", true));
    private final Setting mace = add(Setting.bool("mace", "Streitkolben: im Fallen und beim Fliegen kurz zum Mace wechseln (MaceSwap, Mace in der Hotbar)", true));
    private final Setting shield = add(Setting.bool("schildbrecher", "Blockt der Gegner, kurz zur Axt: Schild kaputt (ShieldBreaker, Axt in der Hotbar)", true));
    private final Setting weapon = add(Setting.bool("bestewaffe", "Beim Kampf automatisch die beste Waffe aus der Hotbar nehmen", true));
    private final Setting crystal = add(Setting.bool("crystal", "AutoCrystal dazuschalten (End-Kristall-PvP, braucht Kristalle)", false));
    private final Setting protect = add(Setting.bool("schutz", "Schutz: AutoTotem, AutoArmor, AutoShield, AntiKnockback, Velocity", true));
    private final Setting anticheat = add(Setting.choice("anticheat", "Anti-Cheat-Schutz: auto = erkennt Anti-Cheat selbst und spielt dann vorsichtig (normale Reichweite, kein Packet-Crit, sichtbares Drehen …), damit nichts buggt",
            "auto", "auto", "immer", "aus"));

    /** Name -> Klasse, in der Reihenfolge wie im Menü. */
    private static final Map<String, Class<? extends Module>> PARTS = new LinkedHashMap<>();
    static {
        PARTS.put("killaura", KillAura.class);
        PARTS.put("reichweite", Reach.class);
        PARTS.put("zielhilfe", AimAssist.class);
        PARTS.put("triggerbot", TriggerBot.class);
        PARTS.put("crits", Criticals.class);
    }

    private static final List<Class<? extends Module>> PROTECT = List.of(
            AutoTotem.class, AutoArmor.class, AutoShield.class, AntiKnockback.class, Velocity.class);

    /** Module, die GodPvP selbst eingeschaltet hat (nur die werden wieder ausgeschaltet). */
    private final List<Module> turnedOn = new ArrayList<>();

    public GodPvP() {
        super("GodPvP", Category.KAMPF, "Alle Kampf-Helfer auf einmal: KillAura, Reach, Crits, Mace (auch beim Fliegen), Schild-Brecher, beste Waffe, Schutz.");
    }

    private void turnOn(Class<? extends Module> c) {
        Module m = TeizenClient.modules().get(c);
        if (m != null && !m.isEnabled()) { m.setEnabled(true); turnedOn.add(m); }
    }

    @Override
    protected void onEnable() {
        turnedOn.clear();
        if (killaura.on()) turnOn(KillAura.class);
        if (reach.on()) turnOn(Reach.class);
        if (aim.on()) turnOn(AimAssist.class);
        if (trigger.on()) turnOn(TriggerBot.class);
        if (crits.on()) turnOn(Criticals.class);
        if (mace.on()) turnOn(MaceSwap.class);
        if (shield.on()) turnOn(ShieldBreaker.class);
        if (crystal.on()) turnOn(AutoCrystal.class);
        if (protect.on()) for (Class<? extends Module> c : PROTECT) turnOn(c);
        if (turnedOn.isEmpty()) Chat.info("GodPvP: diese Helfer waren schon alle an.");
        else Chat.ok("§c§lGodPvP an§a – " + turnedOn.size() + " Kampf-Helfer dazugeschaltet (kein OP nötig).");
    }

    @Override
    protected void onDisable() {
        careful(false, "");
        for (Module m : turnedOn) m.setEnabled(false);
        turnedOn.clear();
    }

    // ------------------------------------------------------------ Anti-Cheat-Schutz

    /** Gerade im vorsichtigen Modus? (Selbsttest/Anzeige) */
    public boolean careful;
    public String carefulWhy = "";
    /** Zurücksetzer vom Server (er teleportiert dich zurück) – Zeitpunkte in ms. */
    private static final java.util.ArrayDeque<Long> SETBACKS = new java.util.ArrayDeque<>();
    /** Schläge aus großer Reichweite, die nicht gezählt haben. */
    private int ghostHits, farHits;
    private final java.util.Map<Setting, Object> saved = new java.util.LinkedHashMap<>();
    private boolean critsWereOn;
    private int checkTicks;
    private Object lastCon;

    /** Vom Mixin: der Server hat deine Position zurückgesetzt. */
    public static void onSetback() {
        if (dev.teizen.client.SelfTest.ACTIVE) return; // eigene Test-Teleports sind kein Anti-Cheat
        long now = System.currentTimeMillis();
        synchronized (SETBACKS) { SETBACKS.add(now); while (!SETBACKS.isEmpty() && now - SETBACKS.peekFirst() > 15000) SETBACKS.pollFirst(); }
    }

    private static int recentSetbacks() {
        long now = System.currentTimeMillis();
        synchronized (SETBACKS) { while (!SETBACKS.isEmpty() && now - SETBACKS.peekFirst() > 15000) SETBACKS.pollFirst(); return SETBACKS.size(); }
    }

    /** Server-Software, auf der fast immer Anti-Cheat-Plugins laufen. */
    public static String brand() {
        try {
            var con = mc.getConnection();
            if (con == null) return "";
            for (String n : new String[]{"serverBrand", "getServerBrand"}) {
                try { Object b = con.getClass().getMethod(n).invoke(con); if (b != null) return b.toString(); } catch (NoSuchMethodException ignored) {}
            }
        } catch (Throwable ignored) {}
        return "";
    }

    private String detect() {
        if (anticheat.is("aus")) return null;
        if (anticheat.is("immer")) return "immer an";
        if (mc.getSingleplayerServer() != null) return null; // eigene Welt: kein Anti-Cheat
        String b = brand().toLowerCase(java.util.Locale.ROOT);
        for (String k : new String[]{"paper", "spigot", "bukkit", "purpur", "folia", "pufferfish", "velocity", "bungee", "waterfall", "leaf", "canvas"})
            if (b.contains(k)) return "Server läuft auf " + brand() + " (Plugins/Anti-Cheat üblich)";
        if (recentSetbacks() >= 2) return "Server setzt dich zurück";
        if (ghostHits >= 3) return "Treffer aus großer Reichweite zählen nicht";
        return null;
    }

    /** Vorsichtig an/aus: sichere Werte setzen bzw. deine alten zurück. */
    private void careful(boolean on, String why) {
        if (on == careful) return;
        careful = on;
        carefulWhy = why;
        if (on) {
            saved.clear();
            safe(Reach.class, "kampf", 3.0);
            safe(Reach.class, "bauen", 4.5);
            safe(KillAura.class, "reichweite", 3.0);
            safe(KillAura.class, "drehen", "sichtbar");
            safe(KillAura.class, "cooldown", true);
            safe(TriggerBot.class, "cooldown", true);
            safe(AimAssist.class, "staerke", 2.0);
            safe(AimAssist.class, "reichweite", 4.5);
            safe(Velocity.class, "horizontal", 60.0);
            safe(Velocity.class, "vertikal", 100.0);
            safe(AntiKnockback.class, "staerke", 0.6);
            Criticals c = TeizenClient.modules().get(Criticals.class);
            critsWereOn = c != null && c.isEnabled();
            if (critsWereOn) c.setEnabled(false); // Packet-Crits fallen jedem Anti-Cheat auf
            Chat.info("§eGodPvP: Anti-Cheat erkannt (" + why + ") – spiele vorsichtig: normale Reichweite, sichtbares Drehen, keine Packet-Crits.");
        } else {
            for (var e : saved.entrySet()) {
                Setting s = e.getKey();
                Object v = e.getValue();
                if (v instanceof Double d) s.setNumber(d); else if (v instanceof Boolean b) s.setBool(b); else s.setText((String) v);
            }
            saved.clear();
            Criticals c = TeizenClient.modules().get(Criticals.class);
            if (critsWereOn && c != null && !c.isEnabled() && isEnabled()) c.setEnabled(true);
            critsWereOn = false;
        }
    }

    /** Zahl höchstens (Reichweite, Zielstärke) bzw. mindestens (Rückstoß) auf v; Schalter/Auswahl genau auf v. */
    private void safe(Class<? extends Module> mod, String name, Object v) {
        Module m = TeizenClient.modules().get(mod);
        Setting s = m == null ? null : m.setting(name);
        if (s == null) return;
        boolean atLeast = mod == Velocity.class || mod == AntiKnockback.class;
        switch (s.type) {
            case NUMBER -> {
                saved.put(s, s.num());
                double d = ((Number) v).doubleValue();
                s.setNumber(atLeast ? Math.max(s.num(), d) : Math.min(s.num(), d));
            }
            case BOOL -> { saved.put(s, s.on()); s.setBool((Boolean) v); }
            default -> { saved.put(s, s.str()); s.setText((String) v); }
        }
    }

    /** Für den Selbsttest: einen Zurücksetzer melden lassen bzw. Erkennung sofort prüfen. */
    public void checkNow() { checkTicks = 1000; }

    /** Für Selbsttest/Anzeige: wie oft zur besten Waffe gewechselt wurde. */
    public int weaponPicks;

    /** Wert einer Waffe (Schwert/Axt, besseres Material = mehr). Streitkolben/Speer übernehmen MaceSwap/SpearSwap. */
    static int weaponScore(net.minecraft.world.item.ItemStack st) {
        if (st.isEmpty()) return 0;
        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
        int kind = id.endsWith("_sword") ? 10 : id.endsWith("_axe") ? 9 : 0;
        if (kind == 0) return 0;
        int tier = id.startsWith("netherite") ? 6 : id.startsWith("diamond") ? 5 : id.startsWith("iron") ? 4
                : id.startsWith("copper") ? 3 : id.startsWith("stone") ? 3 : id.startsWith("golden") ? 2 : 1;
        int ench = st.isEnchanted() ? 1 : 0;
        return tier * 100 + kind * 2 + ench;
    }

    @Override
    public void onTick() {
        if (inGame()) {
            // Schläge aus großer Reichweite prüfen: kam beim Gegner ein Treffer an?
            KillAura kaa = TeizenClient.modules().get(KillAura.class);
            if (kaa != null && kaa.lastHit != null && mc.player.tickCount - kaa.lastHitTick == 10) {
                if (kaa.lastHitDist > 3.2) { farHits++; if (kaa.lastHit.hurtTime == 0 && kaa.lastHit.isAlive()) ghostHits++; }
                kaa.lastHit = null;
            }
            // neuer Server: neu einschätzen
            if (mc.getConnection() != lastCon) { lastCon = mc.getConnection(); careful(false, ""); ghostHits = 0; farHits = 0; }
            if (++checkTicks >= 20) {
                checkTicks = 0;
                String why = detect();
                if (why != null) careful(true, why);
                else if (anticheat.is("aus") && careful) careful(false, "");
            }
        }
        if (!weapon.on() || !inGame() || mc.gui.screen() != null || mc.player.isUsingItem()) return;
        KillAura ka = TeizenClient.modules().get(KillAura.class);
        if (ka == null || !ka.isEnabled() || ka.target == null) return;
        var hand = mc.player.getMainHandItem();
        if (dev.teizen.client.util.WeaponSwap.isMace(hand) || dev.teizen.client.util.WeaponSwap.isSpear(hand)) return;
        int best = -1, bestScore = weaponScore(hand);
        for (int i = 0; i < 9; i++) {
            int sc = weaponScore(mc.player.getInventory().getItem(i));
            if (sc > bestScore) { bestScore = sc; best = i; }
        }
        if (best >= 0) { dev.teizen.client.util.Inv.select(best); weaponPicks++; }
    }

    /** Wie viele Helfer GodPvP gerade zusätzlich anhat (Selbsttest / Anzeige). */
    public int activeHelpers() { return turnedOn.size(); }

    @Override
    public String info() { return isEnabled() ? (careful ? "§evorsichtig" : "§a" + turnedOn.size()) : ""; }
}
