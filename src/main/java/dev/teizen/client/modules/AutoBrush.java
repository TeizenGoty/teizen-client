package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.BlockScanner;
import dev.teizen.client.util.Breaker;
import dev.teizen.client.util.Chat;
import dev.teizen.client.util.Draw;
import dev.teizen.client.util.Inv;
import dev.teizen.client.util.MinePath;
import dev.teizen.client.util.Rot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Auto-Brush: sucht wie der AutoMiner von selbst jeden Suspicious Sand / Gravel in der Nähe, läuft hin und
 * pinselt ihn mit einem Pinsel frei. Zerstört dabei nie einen Block – es wird nur gepinselt, nie gegraben.
 * In der EIGENEN Welt (z.B. Hardcore) kann mit "beute" festgelegt werden, was herauskommt; auf Servern
 * entscheidet das der Server und der Client kann es nicht ändern.
 */
public final class AutoBrush extends Module {
    private final Setting what = add(Setting.multi("was", "Welche Blöcke freipinseln", "sand,gravel", "sand", "gravel"));
    private final Setting radius = add(Setting.number("radius", "Suchradius in Chunks", 3, 1, 8));
    private final Setting nodes = add(Setting.number("suchtiefe", "Wie weit der Weg gesucht wird", 4000, 500, 20000));
    private final Setting walk = add(Setting.bool("hinlaufen", "Von selbst zum nächsten Block laufen (aus = nur pinseln, was in Reichweite ist)", true));
    private final Setting dig = add(Setting.bool("graben", "Blöcke im Weg wegräumen, um ranzukommen (nie einen Suspicious-Block – die bleiben heil)", true));
    private final Setting show = add(Setting.bool("anzeigen", "Gefundene Blöcke mit Rahmen anzeigen", true));
    private final Setting human = add(Setting.bool("menschlich", "Weich drehen wie ein echter Spieler", true));
    private final Setting turnSpeed = add(Setting.number("drehtempo", "Wie schnell gedreht wird (Grad pro Sekunde)", 300, 60, 1500));
    private final Setting loot = add(Setting.text("beute", "NUR in deiner eigenen Welt (z.B. Hardcore): was aus jedem freigepinselten Block kommt, z.B. diamond. Leer = normal. Auf Servern ohne Wirkung – da würfelt der Server.", ""));
    private final Setting lootCount = add(Setting.number("beutemenge", "Wie viele davon herauskommen", 1, 1, 64));

    private final BlockScanner scanner = new BlockScanner(this::wanted, 3, 48).maxResults(4000);
    private BlockPos target;
    private List<MinePath.Step> path;
    private int index, stuck;
    private BlockPos lastFeet;
    /** Blöcke, die wir nicht erreichen (ohne zu graben) – kurze Zeit überspringen. */
    private final Map<BlockPos, Integer> skip = new HashMap<>();
    private int noBrushMsg;
    private String status = "sucht";
    /** Für den Selbsttest. */
    public int brushed;

    public AutoBrush() {
        super("AutoBrush", Category.SONSTIGES, "Sucht Suspicious Sand/Gravel, läuft hin und pinselt sie von selbst frei (zerstört nichts).");
    }

    private boolean wanted(BlockState s) {
        if (s.is(Blocks.SUSPICIOUS_SAND)) return what.isSelected("sand");
        if (s.is(Blocks.SUSPICIOUS_GRAVEL)) return what.isSelected("gravel");
        return false;
    }

    private boolean stillThere(BlockPos p) {
        return p != null && wanted(mc.level.getBlockState(p));
    }

    @Override
    protected void onEnable() {
        scanner.clear();
        scanner.restart();
        target = null;
        path = null;
        skip.clear();
        if (inGame() && Inv.findHotbar(s -> s.is(Items.BRUSH)) < 0 && Inv.findAny(s -> s.is(Items.BRUSH)) < 0)
            Chat.error("AutoBrush: kein Pinsel im Inventar. Nimm einen Pinsel (Brush) mit.");
    }

    @Override
    protected void onDisable() {
        releaseKeys();
        Breaker.stop();
        scanner.clear();
        target = null;
        path = null;
    }

    private void releaseKeys() {
        mc.options.keyUp.setDown(false);
        mc.options.keyJump.setDown(false);
        mc.options.keyUse.setDown(false);
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        scanner.setRadius(radius.integer());
        scanner.tick();
        if (mc.player.tickCount % 10 == 0) scanner.validate();
        skip.entrySet().removeIf(e -> mc.player.tickCount - e.getValue() > 200);
        if (!loot.str().isBlank() && mc.player.tickCount % 4 == 0) forceLoot();

        // Ziel prüfen / neu wählen
        if (!stillThere(target)) {
            if (target != null) brushed++; // war suspicious, ist jetzt frei -> fertig
            target = nearest();
            path = null;
        }
        if (target == null) {
            releaseKeys();
            status = scanner.finishedOnce() ? "nichts in der Nähe" : "sucht";
            return;
        }

        Vec3 center = Vec3.atCenterOf(target);
        double dist = mc.player.getEyePosition().distanceTo(center);
        double reach = mc.player.blockInteractionRange();
        if (dist <= reach + 0.2) {
            BlockPos blockingPos = obstacle(target);
            if (blockingPos == null) {
                // frei sichtbar und in Reichweite -> pinseln
                Breaker.stop();
                releaseKeys();
                brush(center);
            } else if (dig.on() && !wantedPos(blockingPos) && Breaker.canBreak(blockingPos) && MinePath.canClear(mc.level, blockingPos)) {
                // etwas davor -> wegräumen (nie ein Suspicious-Block)
                releaseKeys();
                status = "gräbt frei";
                float[] r = Rot.to(Vec3.atCenterOf(blockingPos));
                aim(r[0], r[1]);
                Breaker.tick(blockingPos, true, true);
            } else {
                skip.put(target, mc.player.tickCount);
                target = null;
                releaseKeys();
            }
        } else if (walk.on() || dig.on()) {
            mc.options.keyUse.setDown(false);
            goTo();
        } else {
            releaseKeys();
            status = "außer Reichweite";
            skip.put(target, mc.player.tickCount);
            target = null;
        }
    }

    /** Block, der zwischen Auge und Ziel im Weg ist (null = freie Sicht auf das Ziel). */
    private BlockPos obstacle(BlockPos p) {
        var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(mc.player.getEyePosition(), Vec3.atCenterOf(p),
                net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS || hit.getBlockPos().equals(p) ? null : hit.getBlockPos();
    }

    /** Nächsten passenden Block wählen, den wir nicht gerade übersprungen haben. */
    private BlockPos nearest() {
        Vec3 eye = mc.player.getEyePosition();
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (BlockPos p : scanner.results()) {
            if (skip.containsKey(p) || !stillThere(p)) continue;
            double d = Vec3.atCenterOf(p).distanceToSqr(eye);
            if (d < bd) { bd = d; best = p; }
        }
        return best;
    }

    // ------------------------------------------------------------ Pinseln

    private void brush(Vec3 center) {
        // Pinsel in die Hand
        if (!Inv.ensureInHand(s -> s.is(Items.BRUSH))) {
            if (mc.player.tickCount - noBrushMsg > 100) { noBrushMsg = mc.player.tickCount; Chat.error("AutoBrush: kein Pinsel im Inventar."); }
            status = "kein Pinsel";
            return;
        }
        status = "pinselt";
        float[] r = Rot.to(center);
        aim(r[0], r[1]);
        // erst pinseln, wenn das Fadenkreuz wirklich den Ziel-Block trifft (sonst nie einen anderen Block anpinseln)
        boolean onTarget = mc.hitResult instanceof BlockHitResult bhr && bhr.getBlockPos().equals(target);
        mc.options.keyUse.setDown(onTarget);
    }

    // ------------------------------------------------------------ Hinlaufen (gräbt sich frei, aber nie einen Suspicious-Block)

    private void goTo() {
        status = dig.on() ? "gräbt sich hin" : "läuft hin";
        BlockPos feet = mc.player.blockPosition();
        if (path == null || index >= path.size()) {
            var old = MinePath.forbid;
            MinePath.forbid = this::wantedPos; // Suspicious-Blöcke nie zum Weg freiräumen
            try {
                path = MinePath.find(feet, target.above(), mc.player.blockInteractionRange(), nodes.integer(), false);
            } finally {
                MinePath.forbid = old;
            }
            index = 0;
            // Leerer Weg = vom Blockmittelpunkt aus in Reichweite, die echte Augenposition am Blockrand reicht evtl. nicht
            // -> erst zur Blockmitte laufen, statt das Ziel zu überspringen
            if (path != null && path.isEmpty() && !Breaker.inReach(target)) {
                Vec3 mid = Vec3.atBottomCenterOf(feet);
                if (mc.player.position().distanceToSqr(mid) > 0.04) {
                    path = new ArrayList<>(List.of(new MinePath.Step(feet, MinePath.Kind.WALK, List.of(feet, feet.above()), null)));
                    follow();
                    return;
                }
            }
            if (path == null || path.isEmpty()) {
                skip.put(target, mc.player.tickCount);
                target = null;
                releaseKeys();
                return;
            }
        }
        follow();
    }

    private boolean wantedPos(BlockPos p) { return wanted(mc.level.getBlockState(p)); }

    private void follow() {
        MinePath.Step step = path.get(index);
        // Blöcke im Weg freigraben – aber nie einen Suspicious-Block (den wollen wir heil pinseln)
        for (BlockPos c : step.clear()) {
            if (MinePath.passable(mc.level, c)) continue;
            if (wantedPos(c) || !dig.on() || !Breaker.canBreak(c) || !MinePath.canClear(mc.level, c)) {
                // nicht freiräumbar -> Ziel überspringen, nichts kaputt machen
                skip.put(target, mc.player.tickCount);
                target = null;
                path = null;
                releaseKeys();
                Breaker.stop();
                return;
            }
            releaseKeys();
            status = "gräbt";
            Breaker.tick(c, true, true);
            stuck = 0;
            return;
        }
        BlockPos dest = step.pos();
        Vec3 c = Vec3.atBottomCenterOf(dest);
        Vec3 me = mc.player.position();
        double dx = c.x - me.x, dz = c.z - me.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        BlockPos feet = mc.player.blockPosition();
        if (feet.equals(dest) && horiz < 0.45) {
            index++;
            stuck = 0;
            mc.options.keyUp.setDown(false);
            return;
        }
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
        aim(yaw, 0f);
        boolean move = horiz > 0.15 && (!human.on() || Math.abs(Mth.wrapDegrees(yaw - mc.player.getYRot())) < 55);
        mc.options.keyUp.setDown(move);
        mc.options.keyJump.setDown(step.kind() == MinePath.Kind.UP && mc.player.onGround() && horiz < 1.3);
        mc.player.setSprinting(false);

        if (lastFeet != null && lastFeet.equals(feet) && mc.player.getDeltaMovement().horizontalDistanceSqr() < 1e-4) {
            if (++stuck > 50) { path = null; stuck = 0; skip.put(target, mc.player.tickCount); target = null; }
        } else stuck = 0;
        lastFeet = feet;
    }

    // ------------------------------------------------------------ weich drehen

    private float wantYaw, wantPitch;
    private boolean hasWant;

    private void aim(float yaw, float pitch) {
        if (!human.on()) { Rot.look(yaw, pitch); return; }
        wantYaw = yaw;
        wantPitch = pitch;
        hasWant = true;
        turnStep();
    }

    private void turnStep() {
        if (!hasWant) return;
        float max = (float) (turnSpeed.num() / 20.0);
        float dy = Mth.wrapDegrees(wantYaw - mc.player.getYRot());
        float dp = wantPitch - mc.player.getXRot();
        mc.player.setYRot(mc.player.getYRot() + dev.teizen.client.compat.Ui.clamp(dy, -max, max));
        mc.player.setXRot(dev.teizen.client.compat.Ui.clamp(mc.player.getXRot() + dev.teizen.client.compat.Ui.clamp(dp, -max, max), -90, 90));
    }

    // ------------------------------------------------------------ Beute festlegen (nur eigene Welt)

    private static java.lang.reflect.Field ITEM_FIELD;
    private int lootWarned = -1000;

    /** In der eigenen Welt: den Inhalt der nahen Suspicious-Blöcke auf das gewählte Item setzen. */
    private void forceLoot() {
        String id = loot.str().trim();
        net.minecraft.client.server.IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) {
            if (mc.player.tickCount - lootWarned > 200) { lootWarned = mc.player.tickCount; Chat.error("AutoBrush: \"beute\" wirkt nur in deiner eigenen Welt (z.B. Hardcore), nicht auf Servern."); }
            return;
        }
        var rl = net.minecraft.resources.Identifier.tryParse(id.contains(":") ? id : "minecraft:" + id);
        if (rl == null || !net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(rl)) {
            if (mc.player.tickCount - lootWarned > 200) { lootWarned = mc.player.tickCount; Chat.error("AutoBrush: das Item \"" + id + "\" gibt es nicht. Beispiel: diamond, emerald, netherite_ingot."); }
            return;
        }
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(rl);
        int count = lootCount.integer();
        var dim = mc.level.dimension();
        List<BlockPos> targets = new ArrayList<>(scanner.results());
        if (targets.isEmpty()) return;
        server.execute(() -> {
            net.minecraft.server.level.ServerLevel sl = server.getLevel(dim);
            if (sl == null) return;
            java.lang.reflect.Field f = itemField();
            if (f == null) return;
            try {
                for (BlockPos p : targets) {
                    var be = sl.getBlockEntity(p);
                    if (be instanceof net.minecraft.world.level.block.entity.BrushableBlockEntity) {
                        f.set(be, new net.minecraft.world.item.ItemStack(item, count));
                        be.setChanged();
                    }
                }
            } catch (Throwable ignored) {}
        });
    }

    private static java.lang.reflect.Field itemField() {
        if (ITEM_FIELD != null) return ITEM_FIELD;
        for (var f : net.minecraft.world.level.block.entity.BrushableBlockEntity.class.getDeclaredFields()) {
            if (f.getType() == net.minecraft.world.item.ItemStack.class) {
                try { f.setAccessible(true); } catch (Throwable ignored) {}
                ITEM_FIELD = f;
                break;
            }
        }
        return ITEM_FIELD;
    }

    // ------------------------------------------------------------ Anzeige / Info

    public List<BlockPos> results() { return scanner.results(); }

    @Override
    public void onHud(GuiGraphicsExtractor g, float partial) {
        if (!inGame() || !show.on()) return;
        List<BlockPos> list = new ArrayList<>(scanner.results());
        BlockPos me = mc.player.blockPosition();
        list.sort(Comparator.comparingDouble(p -> p.distSqr(me)));
        if (list.size() > 400) list = list.subList(0, 400);
        for (int i = list.size() - 1; i >= 0; i--) {
            BlockPos p = list.get(i);
            int col = p.equals(target) ? 0xFF55FF55 : 0xFFE0B050;
            Draw.worldBox(g, new AABB(p), col, p.equals(target));
        }
    }

    @Override
    public String info() {
        int n = scanner.results().size();
        return n == 0 ? status : status + " (" + n + ")";
    }
}
