package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Chat;
import dev.teizen.client.util.Inv;
import dev.teizen.client.util.MinePath;
import dev.teizen.client.util.Rot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

/**
 * Tunnel: gräbt einen geraden Gang (1 Block breit) in die Richtung, in die du beim Einschalten schaust.
 * Geht von allein vorwärts und baut ab – wie ein Spieler (Maustaste halten, echter Blick), kein Schnellabbau.
 * Lava/Wasser im Weg: ein Block nach links oder rechts ausweichen. Kein Boden vor dir: Block hinlegen.
 * Keine Decke über dem Gang: Block darüber setzen (damit der Gang zu bleibt / man im 1-Block-Gang kriecht).
 */
public final class Tunnel extends Module {
    private final Setting height = add(Setting.number("hoehe", "Wie hoch der Gang ist (1 = zum Kriechen/Schwimmen, 2 = man kann durchlaufen)", 2, 1, 3));
    private final Setting length = add(Setting.number("laenge", "Wie viele Blöcke weit (0 = bis du ausschaltest)", 0, 0, 5000));
    private final Setting warn = add(Setting.bool("warnton", "Mehrere Töne, wenn Kiste, Trichter oder Shulker in der Nähe ist", true));
    private final Setting warnRadius = add(Setting.number("warnradius", "Ab wie vielen Blöcken Entfernung gewarnt wird", 32, 8, 96));
    private final Setting minHealth = add(Setting.number("minleben", "Stoppt bei so wenig Leben", 8, 1, 19));

    /** Blöcke, die zum Bauen (Boden/Decke) benutzt werden – nur Standard-Vollblöcke ohne Schwerkraft. */
    private static final Set<Block> BUILD = Set.of(Blocks.COBBLESTONE, Blocks.STONE, Blocks.DEEPSLATE, Blocks.COBBLED_DEEPSLATE,
            Blocks.DIRT, Blocks.NETHERRACK, Blocks.ANDESITE, Blocks.DIORITE, Blocks.GRANITE, Blocks.TUFF, Blocks.BLACKSTONE);

    private Direction dir = Direction.NORTH;
    private BlockPos start;
    private BlockPos target;     // Block, der gerade abgebaut wird
    private BlockPos sideTarget; // Zielzelle beim Ausweichen
    private Direction sideDir;
    private int stuck;
    private BlockPos lastPos;
    private boolean walking;
    public int mined;
    private final java.util.Set<BlockPos> warned = new java.util.HashSet<>();
    private int toneStep = -1;
    private boolean firstScan;
    /** Wie oft eine Warnung ausgelöst wurde (Selbsttest). */
    public int warnings;

    public Tunnel() {
        super("Tunnel", Category.ABBAU, "Gräbt einen geraden 1-breiten Gang: läuft vorwärts, baut ab, weicht Lava aus, baut Boden/Decke.");
    }

    @Override
    protected void onEnable() {
        mined = 0; target = null; sideTarget = null; stuck = 0; lastPos = null; warned.clear(); toneStep = -1; warnings = 0; firstScan = true;
        if (!inGame()) return;
        dir = Direction.fromYRot(mc.player.getYRot());
        start = mc.player.blockPosition();
        Chat.info("Tunnel: gräbt Richtung " + dirName(dir) + ". Zum Stoppen nochmal ausschalten (oder P / Esc).");
    }

    @Override
    protected void onDisable() {
        release();
        if (mc.options != null) mc.options.keyAttack.setDown(false);
        target = null; sideTarget = null;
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

    private boolean fluidAt(BlockPos p) { return !mc.level.getFluidState(p).isEmpty(); }

    private boolean airOrFluid(BlockPos p) {
        BlockState s = mc.level.getBlockState(p);
        return s.isAir() || !s.getFluidState().isEmpty();
    }

    private boolean solid(BlockPos p) {
        BlockState s = mc.level.getBlockState(p);
        return !s.isAir() && s.getFluidState().isEmpty() && s.isCollisionShapeFullBlock(mc.level, p);
    }


    /** Sucht Kisten, Trichter und Shulker-Kisten in der Nähe; bei einem neuen Fund kommen mehrere Töne + Chat-Meldung. */
    private void scanStorage() {
        double r = warnRadius.num();
        int rc = (int) Math.ceil(r / 16.0);
        int pcx = mc.player.blockPosition().getX() >> 4, pcz = mc.player.blockPosition().getZ() >> 4;
        Vec3 me = mc.player.position();
        String first = null;
        int fresh = 0;
        for (int dx = -rc; dx <= rc; dx++) {
            for (int dz = -rc; dz <= rc; dz++) {
                if (!mc.level.hasChunk(pcx + dx, pcz + dz)) continue;
                for (var be : mc.level.getChunk(pcx + dx, pcz + dz).getBlockEntities().values()) {
                    String kind = be instanceof net.minecraft.world.level.block.entity.HopperBlockEntity ? "Trichter"
                            : be instanceof net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity ? "Shulker-Kiste"
                            : be instanceof net.minecraft.world.level.block.entity.ChestBlockEntity ? "Kiste" : null;
                    if (kind == null) continue;
                    BlockPos p = be.getBlockPos();
                    if (Vec3.atCenterOf(p).distanceTo(me) > r) continue;
                    if (!warned.add(p.immutable())) continue;
                    fresh++;
                    if (first == null) first = kind + " bei " + p.getX() + " " + p.getY() + " " + p.getZ() + " (" + (int) Vec3.atCenterOf(p).distanceTo(me) + " Blöcke)";
                }
            }
        }
        if (fresh > 0) {
            warnings++;
            toneStep = 0;
            Chat.info("Tunnel: " + first + (fresh > 1 ? " (+" + (fresh - 1) + " weitere)" : ""));
        }
    }

    /** Drei aufsteigende Töne hintereinander. */
    private void playTones() {
        if (toneStep < 0 || mc.player == null) return;
        if (toneStep % 4 == 0) {
            int n = toneStep / 4;
            float[] pitch = {0.9f, 1.2f, 1.6f};
            if (n >= pitch.length) { toneStep = -1; return; }
            mc.player.playSound(dev.teizen.client.compat.Ui.sound("NOTE_BLOCK_PLING"), 1f, pitch[n]);
        }
        toneStep++;
    }

    /** Ist die Zelle (Boden + Gang) sicher zum Reingehen/Graben? */
    private boolean cellSafe(BlockPos cell) {
        for (int i = 0; i < height.integer(); i++) if (fluidAt(cell.above(i))) return false;
        return !fluidAt(cell.below());
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        playTones();
        if (warn.on() && (firstScan || mc.player.tickCount % 10 == 0)) { firstScan = false; scanStorage(); }
        if (mc.gui.screen() != null) { release(); return; }
        if (mc.player.getHealth() <= minHealth.integer()) { fail("Leben zu niedrig – gestoppt."); return; }
        if (length.integer() > 0 && start != null) {
            BlockPos me = mc.player.blockPosition();
            int dist = Math.abs(me.getX() - start.getX()) + Math.abs(me.getZ() - start.getZ());
            if (dist >= length.integer()) { Chat.ok("Tunnel: fertig (" + dist + " Blöcke)."); setEnabled(false); return; }
        }
        // Hängt er fest (will gehen, kommt aber nicht vom Fleck)? Dann ehrlich melden statt ewig zu zappeln.
        BlockPos nowPos = mc.player.blockPosition();
        if (walking && nowPos.equals(lastPos)) { if (++stuck > 60) { fail("Komme nicht weiter (bei 1 Block Höhe muss man schon kriechen – Falltür/Wasser) – gestoppt."); return; } }
        else stuck = 0;
        lastPos = nowPos;

        BlockPos feet = nowPos;
        if (sideTarget != null) { sidestep(feet); return; }

        BlockPos front = feet.relative(dir);
        // Lava/Wasser im Gang oder direkt dahinter -> ausweichen
        for (int i = 0; i < height.integer(); i++) {
            if (fluidAt(front.above(i)) || fluidAt(front.relative(dir).above(i))) { startSidestep(feet); return; }
        }
        // Reihenfolge beim Bauen: ZUERST oben (Decke), DANN unten (Boden), erst danach abbauen/gehen.
        BlockPos ceil = front.above(height.integer());
        if (airOrFluid(ceil) && airOrFluid(front)) {
            Direction face = supportFace(ceil);
            if (face != null && build(ceil, ceil.relative(face), face.getOpposite())) return; // ohne Halt oder nach 6 Versuchen: Decke weglassen
        }
        if (!solid(front.below()) && airOrFluid(front.below()) && airOrFluid(front)) {
            if (!solid(feet.below())) { fail("Unter dir ist auch kein Boden – gestoppt."); return; }
            if (build(front.below(), feet.below(), dir)) return;
            fail("Kann den Boden vor mir nicht bauen – gestoppt."); return;
        }
        // erst alles im Gang abbauen
        if (breakColumn(front)) return;
        // Weg frei: geradeaus gehen
        if (target != null) { target = null; mined++; }
        tries.clear();
        mc.options.keyAttack.setDown(false);
        mc.player.setYRot(dir.toYRot());
        mc.player.setXRot(0);
        mc.options.keyUp.setDown(true);
        walking = true;
    }

    /** Ausweichen: links oder rechts neben mir eine neue Zelle graben, hineingehen, dann weiter geradeaus. */
    private void startSidestep(BlockPos feet) {
        for (Direction s : new Direction[]{dir.getCounterClockWise(), dir.getClockWise()}) {
            BlockPos cell = feet.relative(s);
            boolean ok = cellSafe(cell);
            for (int i = 0; ok && i < height.integer(); i++) if (fluidAt(cell.relative(dir).above(i))) ok = false;
            if (ok && !fluidAt(cell.relative(dir).below())) { sideTarget = cell; sideDir = s; Chat.info("Tunnel: Lava/Wasser vor mir – weiche einen Block aus."); return; }
        }
        fail("Lava/Wasser vor, links und rechts – gestoppt.");
    }

    private void sidestep(BlockPos feet) {
        if (!cellSafe(sideTarget)) { sideTarget = null; startSidestep(feet); return; }
        if (breakColumn(sideTarget)) return;
        if (!solid(sideTarget.below())) {
            if (!solid(feet.below())) { fail("Kein Boden zum Ausweichen – gestoppt."); return; }
            if (build(sideTarget.below(), feet.below(), sideDir)) return;
            fail("Kann den Boden zum Ausweichen nicht bauen – gestoppt."); return;
        }
        if (feet.getX() == sideTarget.getX() && feet.getZ() == sideTarget.getZ()) {
            // angekommen: wieder geradeaus
            release();
            sideTarget = null;
            return;
        }
        mc.options.keyAttack.setDown(false);
        mc.player.setYRot(sideDir.toYRot());
        mc.player.setXRot(0);
        mc.options.keyUp.setDown(true);
        walking = true;
    }

    /** Baut die Zelle (Gang-Höhe) ab. true = noch beschäftigt (oder gestoppt). */
    private boolean breakColumn(BlockPos cell) {
        for (int i = 0; i < height.integer(); i++) {
            BlockPos p = cell.above(i);
            BlockState st = mc.level.getBlockState(p);
            if (st.isAir()) continue;
            if (st.getDestroySpeed(mc.level, p) < 0 || !MinePath.canClear(mc.level, p)) { fail("Block vor dir lässt sich nicht abbauen – gestoppt."); return true; }
            // wie ein Spieler: gehen stoppen, normal hinschauen, linke Maustaste halten
            mc.options.keyUp.setDown(false);
            walking = false;
            if (!p.equals(target)) {
                target = p.immutable();
                int t = Inv.bestToolAnywhere(st);
                if (t >= 0) Inv.select(t);
            }
            if (WerkzeugSchutz.unsafe(mc.player.getMainHandItem()) && mc.player.getMainHandItem().getDestroySpeed(st) > 1.5f) {
                fail("Werkzeug fast kaputt – gestoppt."); return true;
            }
            float[] r = Rot.to(Vec3.atCenterOf(p));
            mc.player.setYRot(r[0]);
            mc.player.setXRot(r[1]);
            mc.options.keyAttack.setDown(true);
            return true;
        }
        return false;
    }

    /** Eine Seite von pos, an der ein fester Block liegt (zum Anlegen eines Blocks). */
    private Direction supportFace(BlockPos pos) {
        for (Direction d : Direction.values()) {
            if (solid(pos.relative(d))) return d;
        }
        return null;
    }

    private static boolean buildable(ItemStack s) {
        return !s.isEmpty() && s.getItem() instanceof BlockItem bi && BUILD.contains(bi.getBlock());
    }


    private final java.util.Map<BlockPos, Integer> tries = new java.util.HashMap<>();

    /**
     * Baut (ruhig, alle 4 Ticks ein Versuch). true = noch dabei (warten/versuchen), false = nach 6 Versuchen aufgegeben.
     * Damit er nicht endlos herumdreht, wenn das Bauen nicht klappt (kein Halt, Server lehnt ab).
     */
    private boolean build(BlockPos tgt, BlockPos neighbor, Direction face) {
        if (solid(tgt)) return true;
        int n = tries.getOrDefault(tgt, 0);
        if (n >= 6) return false;
        mc.options.keyUp.setDown(false);
        mc.options.keyAttack.setDown(false);
        walking = false;
        if (mc.player.tickCount % 4 != 0) return true; // dem Server Zeit geben
        tries.put(tgt.immutable(), n + 1);
        placeBlock(tgt, neighbor, face);
        return true;
    }

    /** Einen Block auf neighbor (Seite face) legen -> entsteht auf target. */
    private void placeBlock(BlockPos target, BlockPos neighbor, Direction face) {
        mc.options.keyUp.setDown(false);
        mc.options.keyAttack.setDown(false);
        walking = false;
        if (!Inv.ensureInHand(Tunnel::buildable)) { fail("Keine Baublöcke (Bruchstein, Stein, Erde …) im Inventar – gestoppt."); return; }
        Vec3 hit = Vec3.atCenterOf(neighbor).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        float[] r = Rot.to(hit);
        mc.player.setYRot(r[0]);
        mc.player.setXRot(r[1]);
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, neighbor, false));
        dev.teizen.client.compat.V.swing(InteractionHand.MAIN_HAND);
    }

    @Override
    public String info() { return mined + " Blöcke"; }
}
