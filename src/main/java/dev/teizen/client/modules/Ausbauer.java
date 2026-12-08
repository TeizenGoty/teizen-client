package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;
import dev.teizen.client.util.SchematicCheck;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.List;

/**
 * Schematic-Ausbauer: gräbt deine Litematica-Schematic mit der Spitzhacke aus (z.B. einen Bunker oder Stash unter
 * der Erde). Was abgebaut wird, stellst du ein:
 * falsch = alle falschen Blöcke (wo laut Schematic etwas anderes hingehört – in Litematica rot),
 * innen = nur die Innenräume (Luft in der Schematic, rundum eingeschlossen), alles = beides.
 * Außerhalb der Schematic wird nichts abgebaut, richtige Blöcke bleiben immer stehen.
 */
public final class Ausbauer extends Module {
    private final Setting what = add(Setting.choice("was", "falsch = falsche Blöcke (Litematica rot) · innen = nur Innenräume · alles = beides", "alles", "falsch", "innen", "alles"));

    /** Innen-Luft der Schematic (je Bereich ein Bit-Feld). */
    private final java.util.List<Object[]> interior = new java.util.ArrayList<>();
    /** Selbsttest. */
    public int planned;

    public Ausbauer() {
        super("Ausbauer", Category.BAUEN, "Gräbt deine Litematica-Schematic aus: falsche Blöcke und/oder Innenräume – nur innerhalb der Schematic.");
    }

    private AutoMine miner() { return TeizenClient.modules().get(AutoMine.class); }

    @Override
    protected void onEnable() {
        if (!inGame()) { setEnabled(false); return; }
        if (!SchematicCheck.available() || !dev.teizen.client.compat.LitematicaCompat.hasSchematic()) {
            Chat.error("Ausbauer: keine Litematica-Schematic geladen."); setEnabled(false); return;
        }
        List<int[]> boxes = dev.teizen.client.compat.LitematicaCompat.regionBoxes();
        if (boxes.isEmpty()) { Chat.error("Ausbauer: die Schematic hat keinen sichtbaren Bereich."); setEnabled(false); return; }
        interior.clear();
        for (int[] b : boxes) interior.add(new Object[]{b, innerAir(b)});
        int[] all = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (int[] b : boxes) for (int i = 0; i < 3; i++) { all[i] = Math.min(all[i], b[i]); all[i + 3] = Math.max(all[i + 3], b[i + 3]); }
        AutoMine m = miner();
        m.startArea(new BlockPos(all[0], all[1], all[2]), new BlockPos(all[3], all[4], all[5]));
        m.areaFilter = this::shouldDig;
        // für den Weg nie richtige Schematic-Blöcke abbauen
        m.pathForbid = p -> dev.teizen.client.compat.LitematicaCompat.schematicState(p) != null && SchematicCheck.check(p) == null;
        planned = 0;
        Chat.ok("Ausbauer: grabe aus (" + what.str() + ").");
    }

    @Override
    protected void onDisable() {
        AutoMine m = miner();
        if (m.isEnabled() && m.areaFilter != null) m.setEnabled(false);
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        AutoMine m = miner();
        if (!m.isEnabled() || !m.areaMode()) { Chat.ok("Ausbauer fertig."); setEnabled(false); return; }
        m.areaFilter = this::shouldDig;
    }

    /** Soll dieser Block weg? */
    public boolean shouldDig(BlockPos p) {
        BlockState want = dev.teizen.client.compat.LitematicaCompat.schematicState(p);
        if (want == null) return false; // außerhalb der Schematic: nie
        BlockState have = mc.level.getBlockState(p);
        if (have.isAir() || have.canBeReplaced()) return false;
        boolean wrong = !want.isAir() && have.getBlock() != want.getBlock();
        boolean inner = want.isAir() && isInterior(p);
        boolean extra = want.isAir();
        return switch (what.str()) {
            case "falsch" -> wrong;
            case "innen" -> inner;
            default -> wrong || extra;
        };
    }

    private boolean isInterior(BlockPos p) {
        for (Object[] o : interior) {
            int[] b = (int[]) o[0];
            if (p.getX() < b[0] || p.getY() < b[1] || p.getZ() < b[2] || p.getX() > b[3] || p.getY() > b[4] || p.getZ() > b[5]) continue;
            BitSet out = (BitSet) o[1];
            if (out == null) return true;
            return !out.get(idx(b, p.getX(), p.getY(), p.getZ()));
        }
        return false;
    }

    private static int idx(int[] b, int x, int y, int z) {
        int sx = b[3] - b[0] + 1, sy = b[4] - b[1] + 1;
        return (x - b[0]) + sx * ((y - b[1]) + sy * (z - b[2]));
    }

    /**
     * Luft in der Schematic, die von außen erreichbar ist (= "draußen"). Alles andere an Schematic-Luft ist innen.
     * @return Bit-Feld "draußen", oder null wenn der Bereich zu groß ist (dann gilt alles als innen)
     */
    private static BitSet innerAir(int[] b) {
        long vol = (long) (b[3] - b[0] + 1) * (b[4] - b[1] + 1) * (b[5] - b[2] + 1);
        if (vol > 4_000_000) return null;
        BitSet outside = new BitSet((int) vol);
        ArrayDeque<int[]> q = new ArrayDeque<>();
        // Start: jede Schematic-Luft am Rand des Bereichs
        for (int x = b[0]; x <= b[3]; x++) for (int y = b[1]; y <= b[4]; y++) for (int z = b[2]; z <= b[5]; z++) {
            boolean edge = x == b[0] || x == b[3] || y == b[1] || y == b[4] || z == b[2] || z == b[5];
            if (!edge) continue;
            if (air(x, y, z)) { int i = idx(b, x, y, z); if (!outside.get(i)) { outside.set(i); q.add(new int[]{x, y, z}); } }
        }
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        while (!q.isEmpty()) {
            int[] c = q.poll();
            for (int[] d : dirs) {
                int x = c[0] + d[0], y = c[1] + d[1], z = c[2] + d[2];
                if (x < b[0] || y < b[1] || z < b[2] || x > b[3] || y > b[4] || z > b[5]) continue;
                int i = idx(b, x, y, z);
                if (outside.get(i) || !air(x, y, z)) continue;
                outside.set(i);
                q.add(new int[]{x, y, z});
            }
        }
        return outside;
    }

    private static boolean air(int x, int y, int z) {
        BlockState s = dev.teizen.client.compat.LitematicaCompat.schematicState(new BlockPos(x, y, z));
        return s == null || s.isAir();
    }
}
