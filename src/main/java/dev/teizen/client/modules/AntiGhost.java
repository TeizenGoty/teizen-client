package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * Anti-Geisterblock: Blöcke, die bei dir schon weg sind, beim Server aber noch da (oder umgekehrt), werden repariert.
 * Dafür fragt der Client beim Server den echten Block nach (der Server schickt ihn dann zurück).
 * Auto: nach jedem Abbauen in der Nähe kurz prüfen. Knopf "jetzt reparieren": alles im Umkreis.
 */
public final class AntiGhost extends Module {
    private final Setting auto = add(Setting.bool("auto", "Automatisch: frisch abgebaute Blöcke in deiner Nähe nach 1 Sekunde beim Server nachfragen", true));
    private final Setting radius = add(Setting.number("radius", "Umkreis in Blöcken", 4, 1, 5));
    { add(Setting.action("jetzt", "Alle leeren Stellen im Umkreis jetzt beim Server nachfragen", "Jetzt reparieren", () -> fixAll())); }

    /** Letzter bekannter Block je Stelle (um frisch abgebaute zu erkennen). */
    private final Map<BlockPos, BlockState> seen = new HashMap<>();
    /** Stelle -> ab welchem Tick nachfragen, und welcher Block vorher da war. */
    private final Map<BlockPos, Object[]> pending = new HashMap<>();
    private int scanCd;
    /** Selbsttest: so oft nachgefragt. */
    public int asked;

    public AntiGhost() {
        super("AntiGhost", Category.SONSTIGES, "Repariert Geisterblöcke (bei dir weg, beim Server noch da) – automatisch nach dem Abbauen oder per Knopf.");
    }

    @Override
    protected void onDisable() { seen.clear(); pending.clear(); }

    /** Bei diesen Blöcken würde Nachfragen etwas öffnen/auslösen – nicht automatisch. */
    private static boolean interactive(BlockState s) {
        if (s.hasBlockEntity()) return true;
        String id = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        for (String k : new String[]{"door", "gate", "button", "lever", "bed", "note_block", "repeater", "comparator", "daylight", "bell", "anvil",
                "crafting", "table", "furnace", "loom", "stonecutter", "grindstone", "cartography", "smithing", "cake", "candle", "composter",
                "respawn_anchor", "lodestone", "redstone_wire", "trapdoor", "jukebox", "beacon", "chest", "barrel", "shulker", "hopper", "dispenser", "dropper"})
            if (id.contains(k)) return true;
        return false;
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        int now = mc.player.tickCount;
        // fällige Stellen nachfragen
        var it = pending.entrySet().iterator();
        int perTick = 3;
        while (it.hasNext() && perTick > 0) {
            var e = it.next();
            if ((int) e.getValue()[0] > now) continue;
            it.remove();
            BlockPos p = e.getKey();
            if (mc.level.getBlockState(p).isAir() && !interactive((BlockState) e.getValue()[1])) { ask(p); perTick--; }
        }
        if (!auto.on() || --scanCd > 0) return;
        scanCd = 5;
        int r = radius.integer();
        BlockPos c = mc.player.blockPosition();
        Map<BlockPos, BlockState> next = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r + 1, r))) {
            BlockState s = mc.level.getBlockState(p);
            BlockPos im = p.immutable();
            next.put(im, s);
            BlockState before = seen.get(im);
            if (before != null && !before.isAir() && s.isAir() && before.getFluidState().isEmpty()) pending.put(im, new Object[]{now + 20, before});
        }
        seen.clear();
        seen.putAll(next);
    }

    /** Beim Server den echten Block an dieser Stelle nachfragen (mit leerer Zweithand: es passiert nichts außer der Antwort). */
    public boolean ask(BlockPos p) {
        if (!mc.player.getOffhandItem().isEmpty()) return false;
        if (mc.player.getEyePosition().distanceTo(Vec3.atCenterOf(p)) > mc.player.blockInteractionRange()) return false;
        try {
            boolean sneak = mc.player.isShiftKeyDown();
            mc.gameMode.useItemOn(mc.player, InteractionHand.OFF_HAND, new BlockHitResult(Vec3.atCenterOf(p), Direction.UP, p, false));
            asked++;
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public int fixAll() {
        if (!inGame()) return 0;
        if (!mc.player.getOffhandItem().isEmpty()) { Chat.error("AntiGhost: dafür muss die Zweithand leer sein."); return 0; }
        int r = radius.integer(), n = 0;
        BlockPos c = mc.player.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r + 1, r)))
            if (mc.level.getBlockState(p).isAir() && ask(p.immutable())) n++;
        Chat.ok("AntiGhost: " + n + " Stellen beim Server nachgefragt.");
        return n;
    }
}
