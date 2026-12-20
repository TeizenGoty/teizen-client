package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Inv;
import dev.teizen.client.util.Rot;
import net.minecraft.world.phys.Vec3;
import dev.teizen.client.util.Chat;
import dev.teizen.client.util.MinePath;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Tunnel: gräbt einen geraden Gang (1 Block breit) in die Richtung, in die du beim Einschalten schaust –
 * läuft von allein vorwärts und baut alles vor dir ab. Stoppt bei Lava/Wasser, Loch im Boden, unzerstörbaren Blöcken
 * oder wenig Leben. Abbauen wie ein Spieler (Maustaste halten, echter Blick) – kein Schnellabbau, keine versteckten Pakete.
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
        if (mc.options != null) mc.options.keyAttack.setDown(false);
        target = null;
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
            var st = mc.level.getBlockState(p);
            if (st.isAir()) continue;
            if (st.getDestroySpeed(mc.level, p) < 0 || !MinePath.canClear(mc.level, p)) { fail("Block vor dir lässt sich nicht abbauen – gestoppt."); return; }
            // wie ein Spieler: gehen stoppen, normal hinschauen, linke Maustaste halten (ganz normales Abbauen, kein Schnellabbau)
            mc.options.keyUp.setDown(false);
            walking = false;
            if (!p.equals(target)) {
                target = p.immutable();
                int t = Inv.bestToolAnywhere(st);
                if (t >= 0) Inv.select(t);
            }
            if (WerkzeugSchutz.unsafe(mc.player.getMainHandItem()) && mc.player.getMainHandItem().getDestroySpeed(st) > 1.5f) {
                fail("Werkzeug fast kaputt – gestoppt."); return;
            }
            float[] r = Rot.to(Vec3.atCenterOf(p));
            mc.player.setYRot(r[0]);
            mc.player.setXRot(r[1]);
            mc.options.keyAttack.setDown(true);
            return;
        }
        // Weg frei: geradeaus gehen
        if (target != null) { target = null; mined++; }
        mc.options.keyAttack.setDown(false);
        mc.player.setYRot(dir.toYRot());
        mc.player.setXRot(0);
        mc.options.keyUp.setDown(true);
        walking = true;
    }

    private BlockPos target;

    @Override
    public String info() { return mined + " Blöcke"; }
}
