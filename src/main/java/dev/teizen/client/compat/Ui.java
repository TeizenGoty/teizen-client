package dev.teizen.client.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Versions-Weiche für Fenster/Eingaben: 26.4 hat Maus-Position und Teil-Ticks im GuiGraphicsExtractor statt als
 * Parameter, KeyEvent hat einen Wert mehr, die Befehlsliste liegt woanders. Alles per Reflection, damit dieselbe
 * Jar auf 26.2, 26.3 und 26.4 läuft.
 */
public final class Ui {
    private Ui() {}

    /** true ab 26.4: Screen.extractRenderState(GuiGraphicsExtractor) ohne Maus-Werte. */
    public static final boolean NEW_RENDER = has(net.minecraft.client.gui.screens.Screen.class, "extractRenderState", GuiGraphicsExtractor.class);

    private static boolean has(Class<?> c, String name, Class<?>... p) {
        try { c.getMethod(name, p); return true; } catch (Throwable t) { return false; }
    }

    private static Method m(Class<?> c, String name, Class<?>... p) {
        try { return c.getMethod(name, p); } catch (Throwable t) { return null; }
    }

    private static final Method MX = m(GuiGraphicsExtractor.class, "mouseX"), MY = m(GuiGraphicsExtractor.class, "mouseY"),
            PT = m(GuiGraphicsExtractor.class, "partialTicks"), DT = m(GuiGraphicsExtractor.class, "deltaTracker");

    public static int mouseX(GuiGraphicsExtractor g) {
        try { if (MX != null) return (int) MX.invoke(g); } catch (Throwable ignored) {}
        var mc = Minecraft.getInstance();
        return (int) (mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / Math.max(1, mc.getWindow().getScreenWidth()));
    }

    public static int mouseY(GuiGraphicsExtractor g) {
        try { if (MY != null) return (int) MY.invoke(g); } catch (Throwable ignored) {}
        var mc = Minecraft.getInstance();
        return (int) (mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / Math.max(1, mc.getWindow().getScreenHeight()));
    }

    public static float partial(GuiGraphicsExtractor g) {
        try { if (PT != null) return (float) PT.invoke(g); } catch (Throwable ignored) {}
        return 1f;
    }

    public static net.minecraft.client.DeltaTracker delta(GuiGraphicsExtractor g) {
        try { if (DT != null) return (net.minecraft.client.DeltaTracker) DT.invoke(g); } catch (Throwable ignored) {}
        return Minecraft.getInstance().getDeltaTracker();
    }

    // ------------------------------------------------------------ KeyEvent (26.4: + repeat)

    private static java.lang.reflect.Constructor<?> keyCtor;

    public static net.minecraft.client.input.KeyEvent key(int key, int scancode, int mods) {
        try {
            if (keyCtor == null) {
                for (var c : net.minecraft.client.input.KeyEvent.class.getConstructors()) if (c.getParameterCount() >= 3) { keyCtor = c; if (c.getParameterCount() == 3) break; }
            }
            Object[] a = keyCtor.getParameterCount() == 3 ? new Object[]{key, scancode, mods} : new Object[]{key, scancode, mods, false};
            return (net.minecraft.client.input.KeyEvent) keyCtor.newInstance(a);
        } catch (Throwable t) {
            throw new RuntimeException("KeyEvent", t);
        }
    }

    // ------------------------------------------------------------ Zahlen

    public static float clamp(float v, float lo, float hi) { return v < lo ? lo : v > hi ? hi : v; }
    public static double clamp(double v, double lo, double hi) { return v < lo ? lo : v > hi ? hi : v; }

    // ------------------------------------------------------------ Befehle vom Server

    /** CommandDispatcher des Servers (26.2/26.3: getCommands(), 26.4: Feld irgendwo im Listener). */
    @SuppressWarnings({"rawtypes"})
    public static com.mojang.brigadier.CommandDispatcher commands(Object con) {
        if (con == null) return null;
        long now = System.currentTimeMillis();
        if (con == cacheCon && now - cacheAt < 1000) return cacheD;
        cacheD = commandsNow(con);
        cacheCon = con;
        cacheAt = now;
        return cacheD;
    }

    private static Object cacheCon;
    private static long cacheAt;
    @SuppressWarnings("rawtypes")
    private static com.mojang.brigadier.CommandDispatcher cacheD;

    @SuppressWarnings({"rawtypes"})
    private static com.mojang.brigadier.CommandDispatcher commandsNow(Object con) {
        try {
            Method gm = m(con.getClass(), "getCommands");
            if (gm != null) return (com.mojang.brigadier.CommandDispatcher) gm.invoke(con);
        } catch (Throwable ignored) {}
        var d = findDispatcher(con);
        if (d != null) return d;
        try {
            Method sp = m(con.getClass(), "getSuggestionsProvider");
            if (sp != null) return findDispatcher(sp.invoke(con));
        } catch (Throwable ignored) {}
        return null;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static com.mojang.brigadier.CommandDispatcher findDispatcher(Object o) {
        Object hit = search(o, 0, java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));
        if (hit instanceof com.mojang.brigadier.CommandDispatcher d) return d;
        if (hit instanceof com.mojang.brigadier.tree.RootCommandNode r) return new com.mojang.brigadier.CommandDispatcher(r);
        return null;
    }

    /** Sucht in Feldern (bis 3 Ebenen tief, nur Minecraft-Objekte) nach CommandDispatcher oder dem Befehlsbaum. */
    private static Object search(Object o, int depth, java.util.Set<Object> seen) {
        if (o == null || depth > 3 || !seen.add(o)) return null;
        Object root = null;
        for (Class<?> c = o.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                Object v;
                try { f.setAccessible(true); v = f.get(o); } catch (Throwable t) { continue; }
                if (v instanceof com.mojang.brigadier.CommandDispatcher) return v;
                if (v instanceof com.mojang.brigadier.tree.RootCommandNode && root == null) root = v;
            }
        }
        if (root != null) return root;
        for (Class<?> c = o.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                Object v;
                try { f.setAccessible(true); v = f.get(o); } catch (Throwable t) { continue; }
                if (v == null || !v.getClass().getName().startsWith("net.minecraft")) continue;
                Object r = search(v, depth + 1, seen);
                if (r != null) return r;
            }
        }
        return null;
    }

    /** Quelle für Befehls-Vorschläge (Rückgabetyp ist in 26.4 anders). */
    public static Object suggestionSource(Object con) {
        try { return con.getClass().getMethod("getSuggestionsProvider").invoke(con); } catch (Throwable t) { return null; }
    }

    // ------------------------------------------------------------ Farben

    /** Textfarbe einer Farbstoff-Farbe (Name in 26.4 anders). */
    public static int dyeColor(net.minecraft.world.item.DyeColor c) {
        for (String n : new String[]{"getTextColor", "getTextureDiffuseColor", "getFireworkColor"}) {
            try { return (int) net.minecraft.world.item.DyeColor.class.getMethod(n).invoke(c); } catch (Throwable ignored) {}
        }
        return 0xFFFFFF;
    }

    // ------------------------------------------------------------ Sounds

    /** Sound aus SoundEvents per Name (26.4: Feldtyp ist kein Holder.Reference mehr). */
    public static net.minecraft.sounds.SoundEvent sound(String field) {
        for (String f : new String[]{field, "UI_BUTTON_CLICK", "EXPERIENCE_ORB_PICKUP"}) {
            try {
                Object o = net.minecraft.sounds.SoundEvents.class.getField(f).get(null);
                if (o instanceof net.minecraft.core.Holder<?> h) o = h.value();
                if (o instanceof net.minecraft.sounds.SoundEvent e) return e;
            } catch (Throwable ignored) {}
        }
        // letzter Ausweg: Sound direkt über seinen Namen
        String id = "block.note_block." + field.replace("NOTE_BLOCK_", "").toLowerCase(java.util.Locale.ROOT);
        return net.minecraft.sounds.SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.withDefaultNamespace(id));
    }
}
