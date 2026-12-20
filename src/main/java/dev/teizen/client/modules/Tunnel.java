package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Breaker;
import dev.teizen.client.util.Chat;
import dev.teizen.client.util.MinePath;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Tunnel: gräbt einen geraden Gang (1 Block breit) in die Richtung, in die du beim Einschalten schaust –
 * läuft von allein vorwärts und baut alles vor dir ab. Stoppt bei Lava/Wasser, Loch im Boden, unzerstörbaren Blöcken
 * oder wenig Leben.
 */
public final class Tunnel extends Module {
    private final Setting height = add(Setting.number("hoehe", "Wie hoch der Gang ist (2 = man kann gerade durchlaufen)", 2, 2, 3));
    private final Setting length = add(Setting.number("laenge", "Wie viele Blöcke weit (0 = bis du ausschaltest)", 0, 0, 5000));
    private final Setting minHealth = add(Setting.number("minleben", "Stoppt bei so wenig Leben", 8, 1, 19));

    private Direction dir = Direction.NORTH;
    private BlockPos start;
    private boolean walking;
    public int mined;

    public Tunnel() {
        super("Tunnel", Category.ABBAU, "Gräbt einen geraden 1-breiten Gang: läuft vorwärts und baut automatisch ab.");
    }

    @Override
    protected void onEnable() {
        mined = 0;
        if (!inGame()) return;
        dir = Direction.fromYRot(mc.player.getYRot());
        start = mc.player.blockPosition();
        Chat.info("Tunnel: gräbt Richtung " + dirName(dir) + ". Zum Stoppen nochmal ausschalten (oder P / Esc).");
    }

    @Override
    protected void onDisable() {
        release();
        Breaker.stop();
    }

    private static String dirName(Direction d) {
        return switch (d) { case NORTH -> "Norden"; case SOUTH -> "Süden"; case EAST -> "Osten"; case WEST -> "Westen"; default -> d.getName(); };
    }

    private void release() {
        if (walking && mc.options != null) mc.options.keyUp.setDown(false);
        walking = false;
    }

    private void fail(String why) {
        Chat.error("Tunnel: " + why);
        setEnabled(false);
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        if (mc.gui.screen() != null) { release(); return; }
        if (mc.player.getHealth() <= minHealth.integer()) { fail("Leben zu niedrig – gestoppt."); return; }
        if (length.integer() > 0 && start != null) {
            BlockPos me = mc.player.blockPosition();
            int dist = Math.abs(me.getX() - start.getX()) + Math.abs(me.getZ() - start.getZ());
            if (dist >= length.integer()) { Chat.ok("Tunnel: fertig (" + dist + " Blöcke)."); setEnabled(false); return; }
        }
        mc.player.setYRot(dir.toYRot());
        BlockPos feet = mc.player.blockPosition();
        BlockPos front = feet.relative(dir);
        // Gefahren: Flüssigkeit im Gang oder direkt dahinter, Loch im Boden
        for (int i = 0; i < height.integer(); i++) {
            if (!mc.level.getFluidState(front.above(i)).isEmpty() || !mc.level.getFluidState(front.relative(dir).above(i)).isEmpty()) {
                fail("Flüssigkeit vor dir – gestoppt."); return;
            }
        }
        if (!MinePath.solidFloor(mc.level, front.below()) && mc.level.getBlockState(front).isAir()) {
            fail("Loch im Boden vor dir – gestoppt."); return;
        }
        // erster Block im Gang, der noch weg muss
        for (int i = 0; i < height.integer(); i++) {
            BlockPos p = front.above(i);
            if (mc.level.getBlockState(p).isAir()) continue;
            if (!Breaker.canBreak(p) || !MinePath.canClear(mc.level, p)) { fail("Block vor dir lässt sich nicht abbauen – gestoppt."); return; }
            release();
            if (Breaker.tick(p, true, true)) mined++;
            return;
        }
        Breaker.stop();
        mc.options.keyUp.setDown(true);
        walking = true;
    }

    @Override
    public String info() { return mined + " Blöcke"; }
}
