package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.BlockScanner;
import dev.teizen.client.util.Breaker;
import dev.teizen.client.util.Chat;
import dev.teizen.client.util.Draw;
import dev.teizen.client.util.Ids;
import dev.teizen.client.util.Inv;
import dev.teizen.client.util.MinePath;
import dev.teizen.client.util.Rot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Auto-Miner: sucht Erze, läuft/gräbt selbst dorthin und baut sie ab – ohne dass du etwas machen musst.
 * Befehl: ///mine diamond iron gold   oder   ///mine stop
 * Bereich: ///miner x1 y1 z1 x2 y2 z2 -> baut alles im Bereich ab, Schicht für Schicht von oben, in Reihen (Schlangenlinie).
 */
public final class AutoMine extends Module {
    public final Setting ores = add(Setting.multi("erze", "Welche Erze abgebaut werden: \"alle\" = alle an/aus, dann einzeln wählen",
            "diamond,emerald,gold,iron,redstone,lapis,ancient_debris", XRay.ALL_ORES));
    private final Setting radius = add(Setting.number("radius", "Suchradius in Chunks", 3, 1, 8));
    private final Setting minHealth = add(Setting.number("minleben", "Stoppt bei so wenig Leben", 8, 1, 19));
    private final Setting nodes = add(Setting.number("suchtiefe", "Wie weit der Weg gesucht wird", 6000, 500, 40000));
    private final Setting collect = add(Setting.bool("einsammeln", "Abgebaute Erze einsammeln (nur Erze, nichts anderes)", true));
    private final Setting collectAll = add(Setting.bool("alleerze", "Jedes Erz einsammeln, auch von anderen (nicht nur die ausgewählten)", true));
    private final Setting placeBlocks = add(Setting.bool("bloecke", "Blöcke setzen: Lücken überbrücken und hochbauen (nimmt Cobblestone, Deepslate, Erde, Netherrack …)", true));
    private final Setting tunnel = add(Setting.bool("tunnel", "Keine Erze in der Nähe -> auf dieser Höhe einen Suchtunnel graben statt stehen zu bleiben", true));
    private final Setting eat = add(Setting.bool("essen", "Bei Hunger automatisch essen (wie AutoEat, auch aus dem Inventar)", true));
    private final Setting human = add(Setting.bool("menschlich", "Weich drehen wie ein echter Spieler (nicht ruckartig)", true));
    // Schnell-Schalter: die wichtigsten Helfer direkt hier im AutoMiner an/aus (gehen mit dem AutoMiner an und wieder aus)
    private final Setting hXray = add(Setting.bool("mitxray", "Mit AutoMine zusammen: X-Ray (Erze durch Wände sehen)", false));
    private final Setting hBright = add(Setting.bool("mithell", "Mit AutoMine zusammen: Fullbright (alles hell)", false));
    private final Setting hNoFall = add(Setting.bool("mitnofall", "Mit AutoMine zusammen: NoFall (kein Fallschaden)", false));
    private final Setting hFast = add(Setting.bool("mitschnell", "Mit AutoMine zusammen: FastBreak (schneller abbauen)", false));
    private final Setting hTotem = add(Setting.bool("mittotem", "Mit AutoMine zusammen: AutoTotem (Totem in die Zweithand)", false));
    private final Setting oresim = add(Setting.bool("oresim", "Auch Erze aus OreSim abbauen (aus dem Seed berechnet – findet Erze trotz Anti-XRay)", false));
    private final Setting fast = add(Setting.bool("schnell", "Schneller laufen: auf geraden Strecken sprinten und nicht an jedem Block anhalten", true));
    private final Setting turnSpeed = add(Setting.number("drehtempo", "Wie schnell gedreht wird (Grad pro Sekunde)", 260, 60, 1500));

    private Set<Block> blocks = new HashSet<>();
    private String lastOres = "";
    private final BlockScanner scanner = new BlockScanner(s -> blocks.contains(s.getBlock()), 3, 32);

    private BlockPos target;
    private int dropWait;
    private List<MinePath.Step> path;
    private int index;
    private int stuck;
    private BlockPos lastFeet;
    private final Map<BlockPos, Integer> failed = new HashMap<>();
    private int idleMsg;
    private int lastFailMsg = -1000;
    private String status = "sucht";

    // ------------------------------------------------------------ Schnell-Schalter (Helfer)
    private final java.util.Map<Setting, Class<? extends Module>> helpers = new java.util.LinkedHashMap<>();
    private final java.util.Map<Setting, Boolean> helperLast = new java.util.HashMap<>();
    /** Helfer, die der AutoMiner selbst angemacht hat (nur die macht er beim Ausschalten wieder aus). */
    private final java.util.Set<Module> helpersOn = new java.util.HashSet<>();

    private void initHelpers() {
        if (!helpers.isEmpty()) return;
        helpers.put(hXray, XRay.class);
        helpers.put(hBright, Fullbright.class);
        helpers.put(hNoFall, NoFall.class);
        helpers.put(hFast, FastBreak.class);
        helpers.put(hTotem, AutoTotem.class);
    }

    /** Helfer passend zu den Schaltern an/aus (beim Start und wenn ein Schalter umgelegt wird). */
    private void syncHelpers(boolean force) {
        initHelpers();
        for (var e : helpers.entrySet()) {
            boolean want = e.getKey().on();
            Boolean last = helperLast.put(e.getKey(), want);
            if (!force && last != null && last == want) continue;
            Module m = dev.teizen.client.TeizenClient.modules().get(e.getValue());
            if (m == null) continue;
            if (want && !m.isEnabled()) { m.setEnabled(true); helpersOn.add(m); }
            else if (!want && helpersOn.remove(m) && m.isEnabled()) m.setEnabled(false);
        }
    }

    /** Für Selbsttest: wie viele Helfer der AutoMiner gerade angemacht hat. */
    public int helpersActive() { return helpersOn.size(); }

    // ------------------------------------------------------------ Bereich (Koordinaten)
    private BlockPos areaMin, areaMax;
    private long areaCursor, areaTotal;
    public int areaMined;
    /** Farm-Modus (///farm, ///tree): beliebige Blöcke abbauen, JEDES Drop einsammeln, optional nachpflanzen. */
    public boolean farmMode;
    private boolean replantByUs;
    /** Bereich-Modus aktiv? */
    public boolean areaMode() { return areaMin != null; }

    /** Bereich setzen und starten. */
    public void startArea(BlockPos a, BlockPos b) {
        if (isEnabled()) setEnabled(false);
        areaMin = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()));
        areaMax = new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()));
        areaTotal = (long) (areaMax.getX() - areaMin.getX() + 1) * (areaMax.getY() - areaMin.getY() + 1) * (areaMax.getZ() - areaMin.getZ() + 1);
        areaCursor = 0;
        areaMined = 0;
        setEnabled(true);
    }

    /** Bereich: nur diese Blöcke abbauen (Ausbauer). null = alle. */
    public java.util.function.Predicate<BlockPos> areaFilter;
    /** Diese Blöcke nie für den Weg abbauen (Ausbauer: richtige Schematic-Blöcke). */
    public java.util.function.Predicate<BlockPos> pathForbid;

    /** Nur Ziele, die dieser Filter erlaubt (TreeBot: nur echte Bäume, keine Holzhäuser). null = alle. */
    public java.util.function.Predicate<BlockPos> targetFilter;
    /** Wird bei jedem selbst abgebauten Block im Farm-Modus gerufen (TreeBot: Stamm merken zum Nachpflanzen). */
    public java.util.function.Consumer<BlockPos> onFarmBreak;
    /** Einfach das nächste Ziel nehmen (TreeBot), statt große Adern zu bevorzugen. */
    public boolean nearestFirst;

    /** Farm-Modus: wo zuletzt selbst abgebaut wurde (Position, Tick) – nur dort liegende Drops werden eingesammelt. */
    private final java.util.ArrayDeque<long[]> recentBreaks = new java.util.ArrayDeque<>();

    private void rememberBreak(BlockPos p) {
        if (onFarmBreak != null) onFarmBreak.accept(p);
        recentBreaks.addLast(new long[]{p.asLong(), mc.player.tickCount});
        while (recentBreaks.size() > 64) recentBreaks.removeFirst();
    }

    /** Liegt das Item nah an einer Stelle, die wir in den letzten ~30 s abgebaut haben? */
    private boolean nearOwnBreak(Vec3 at) {
        int now = mc.player.tickCount;
        recentBreaks.removeIf(r -> now - r[1] > 600);
        for (long[] r : recentBreaks) {
            if (Vec3.atCenterOf(BlockPos.of(r[0])).distanceToSqr(at) <= 4.0 * 4.0) return true;
        }
        return false;
    }

    /** Farm/Tree starten: diese Blöcke abbauen, alles einsammeln, optional AutoReplant dazu. */
    public void startFarm(String blocks, boolean replant) {
        if (isEnabled()) setEnabled(false);
        ores.setText(blocks);
        farmMode = true;
        recentBreaks.clear();
        setEnabled(true);
        if (replant) {
            AutoReplant ar = dev.teizen.client.TeizenClient.modules().get(AutoReplant.class);
            if (ar != null && !ar.isEnabled()) { ar.setEnabled(true); replantByUs = true; }
        }
    }

    /** Der i-te Block in Abbau-Reihenfolge: oberste Schicht zuerst, dann Reihen entlang X, Schlangenlinie. */
    private BlockPos areaAt(long i) {
        int sx = areaMax.getX() - areaMin.getX() + 1, sz = areaMax.getZ() - areaMin.getZ() + 1;
        long layer = i / ((long) sx * sz);
        int rest = (int) (i % ((long) sx * sz));
        int row = rest / sx, col = rest % sx;
        if ((row & 1) == 1) col = sx - 1 - col;          // jede 2. Reihe zurück
        if ((layer & 1) == 1) row = sz - 1 - row;         // jede 2. Schicht von der anderen Seite
        return new BlockPos(areaMin.getX() + col, areaMax.getY() - (int) layer, areaMin.getZ() + row);
    }

    /** Soll dieser Block im Bereich abgebaut werden? */
    private boolean areaMinable(BlockPos p) {
        if (!mc.level.hasChunk(p.getX() >> 4, p.getZ() >> 4)) return false;
        BlockState st = mc.level.getBlockState(p);
        if (st.isAir() || !st.getFluidState().isEmpty()) return false;
        if (st.getCollisionShape(mc.level, p).isEmpty() && st.canBeReplaced()) return false; // Gras, Schnee-Schicht ...
        return Breaker.canBreak(p) && MinePath.canClear(mc.level, p) && (areaFilter == null || areaFilter.test(p));
    }

    /** Ist dieser Block gerade ein gültiges Ziel? */
    private boolean isTarget(BlockPos p) {
        if (areaMode()) return areaMinable(p) && failed.getOrDefault(p, 0) < 2;
        return blocks.contains(mc.level.getBlockState(p).getBlock()) || simTarget(p);
    }

    /** Nächster Block im Bereich (fertige/übersprungene werden nur einmal durchgegangen). */
    private BlockPos nextAreaBlock() {
        // Blöcke, die schon weg oder unmöglich sind, hinter uns lassen
        int budget = 20000;
        while (areaCursor < areaTotal && budget-- > 0) {
            BlockPos p = areaAt(areaCursor);
            if (areaMinable(p) && failed.getOrDefault(p, 0) < 2) break;
            areaCursor++;
        }
        if (areaCursor >= areaTotal) return null;
        // in der aktuellen Schicht: den nächsten noch vorhandenen Block in Reihenfolge, aber nicht unter den eigenen Füßen
        BlockPos feet = mc.player.blockPosition();
        long layerSize = (long) (areaMax.getX() - areaMin.getX() + 1) * (areaMax.getZ() - areaMin.getZ() + 1);
        long end = Math.min(areaTotal, (areaCursor / layerSize + 1) * layerSize);
        BlockPos fallback = null;
        for (long i = areaCursor; i < end && i < areaCursor + 4096; i++) {
            BlockPos p = areaAt(i);
            if (!areaMinable(p) || failed.getOrDefault(p, 0) >= 2) continue;
            if (p.equals(feet.below()) && !safeToDig(p)) { if (fallback == null) fallback = p; continue; }
            return p;
        }
        return fallback != null ? fallback : areaAt(areaCursor);
    }

    public AutoMine() {
        super("AutoMine", Category.ABBAU, "Läuft selbst zu Erzen und baut sie ab.");
    }

    private void rebuild() {
        Set<Block> set = new HashSet<>();
        for (String part : ores.str().split("[, ]+")) if (!part.isBlank()) set.addAll(Ids.resolve(part.trim()));
        blocks = set;
        lastOres = ores.str();
        scanner.clear();
    }

    @Override
    protected void onEnable() {
        rebuild();
        reset();
        hasWant = false;
        collected = 0;
        ignoredItems.clear();
        ignoredSince.clear();
        retryLater.clear();
        dropTries.clear();
        tunnelDir = null;
        tunnelling = false;
        failed.clear();
        lastProgress = 0;
        progressSig = null;
        helperLast.clear();
        syncHelpers(true);
        if (walkOnly) { /* nur Hinlaufen für einen anderen Bot */ }
        else if (areaMode()) Chat.info("AutoMine baut Bereich ab: §f" + areaMin.toShortString() + " §7bis §f" + areaMax.toShortString() + " §7(" + areaTotal + " Blöcke)");
        else if (blocks.isEmpty()) Chat.error("Keine gültigen Erze in: " + ores.str());
        else Chat.info("AutoMine sucht: §f" + ores.str());
    }

    @Override
    protected void onDisable() {
        releaseKeys();
        Breaker.stop();
        reset();
        areaMin = areaMax = null;
        farmMode = false;
        walkOnly = false;
        gotoPos = null;
        areaFilter = null;
        pathForbid = null;
        if (replantByUs) {
            AutoReplant ar = dev.teizen.client.TeizenClient.modules().get(AutoReplant.class);
            if (ar != null && ar.isEnabled()) ar.setEnabled(false);
            replantByUs = false;
        }
        for (Module m : helpersOn) if (m.isEnabled()) m.setEnabled(false);
        helpersOn.clear();
        dev.teizen.client.TeizenClient.modules().get(AutoEat.class).stopEating();
    }

    private void reset() {
        pickup = null;
        target = null;
        path = null;
        index = 0;
        stuck = 0;
        lastFeet = null;
    }

    private void releaseKeys() {
        if (mc.options == null) return;
        mc.options.keyUp.setDown(false);
        mc.options.keyJump.setDown(false);
        mc.options.keyShift.setDown(false);
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        if (!ores.str().equals(lastOres)) rebuild();
        if (mc.player.tickCount % 10 == 0) syncHelpers(false); // Schalter im Menü umgelegt -> gleich übernehmen
        if (!areaMode() && !walkOnly) {
            scanner.setRadius(radius.integer());
            scanner.tick();
            if (mc.player.tickCount % 10 == 0) scanner.validate();
        }

        if (mc.player.getHealth() <= minHealth.num()) {
            Chat.error("AutoMine gestoppt – zu wenig Leben!");
            setEnabled(false);
            return;
        }
        if (mc.gui.screen() != null) { releaseKeys(); return; }
        if (watchdog()) return;
        waitedLastTick = false;
        if (walkOnly && gotoPos == null) { releaseKeys(); waitedLastTick = true; status = "wartet"; return; }
        // Hunger? Erst essen (AutoEat eingebaut)
        if (eat.on()) {
            var ae = dev.teizen.client.TeizenClient.modules().get(AutoEat.class);
            if (ae.isEnabled() ? ae.isEating() : ae.eatIfHungry()) {
                releaseKeys();
                Breaker.stop();
                status = "isst";
                waitedLastTick = true;
                return;
            }
        }

        if (walkOnly) { gotoTick(); return; }
        // Ziel prüfen / neues Ziel wählen
        if (target != null && !isTarget(target)) {
            boolean wasMined = mc.level.getBlockState(target).isAir();
            if (farmMode && wasMined) rememberBreak(target);
            Breaker.stop();
            if (areaMode() && wasMined) areaMined++;
            reset();
            if (!areaMode()) dropWait = fast.on() ? 4 : 7; // kurz warten, bis der Drop da ist (sonst läuft er schon zum nächsten Erz)
        }
        // erst die Erze einsammeln, die herumliegen (auch wenn schon das nächste Erz ausgesucht ist)
        if (collectTick()) return;
        if (dropWait > 0) { dropWait--; releaseKeys(); status = "wartet auf Drop"; waitedLastTick = true; return; }
        if (target == null && areaMode()) {
            target = nextAreaBlock();
            path = null;
            if (target == null) {
                Chat.ok("AutoMine: Bereich fertig – " + areaMined + " Blöcke abgebaut.");
                setEnabled(false);
                return;
            }
            status = "Bereich " + (areaTotal == 0 ? 0 : areaCursor * 100 / areaTotal) + "%";
        }
        if (target == null) {
            noTarget = false;
            if (!pickTarget()) {
                noTarget = true;
                if (tunnel.on() && scanner.finishedOnce() && tunnelTick()) return;
                releaseKeys();
                waitedLastTick = true;
                status = scanner.finishedOnce() ? (farmMode ? "nichts in der Nähe" : "keine Erze in der Nähe") : "sucht";
                if (scanner.finishedOnce() && ++idleMsg % 200 == 1) Chat.info(farmMode ? "AutoMine: nichts mehr zum Abbauen in der Nähe – lauf ein Stück weiter." : "AutoMine: keine passenden Erze in der Nähe – lauf ein Stück weiter.");
                return;
            }
        }

        // Erz in Reichweite? -> abbauen (oder die Blöcke davor wegmachen)
        // beim Hochbauen erst fertig bauen: im Sprung ist das Erz kurz "in Reichweite", nach der Landung nicht mehr
        // (vorher hing er so ewig zwischen Abbauen und Hochbauen fest)
        boolean building = path != null && index < path.size() && path.get(index).place() != null
                && MinePath.passable(mc.level, path.get(index).place());
        if (!building && Breaker.inReach(target)) {
            if (canSee(target)) {
                releaseKeys();
                status = "baut ab";
                lookAt(Vec3.atCenterOf(target));
                if (aimed()) dig(target, false, true);
                return;
            }
            BlockPos obs = obstruction(target);
            if (obs != null && safeToDig(obs)) {
                releaseKeys();
                status = "gräbt zum Erz";
                lookAt(Vec3.atCenterOf(obs));
                if (aimed()) dig(obs, false, true);
                return;
            }
            // Block davor wäre gefährlich (Lava/Wasser/tiefer Fall) -> Erz direkt durch die Wand abbauen (Server erlaubt das)
            releaseKeys();
            status = "baut ab (durch Wand)";
            lookAt(Vec3.atCenterOf(target));
            if (aimed()) dig(target, false, true);
            return;
        }

        tunnelling = false;
        if (path == null || index >= path.size()) {
            MinePath.forbid = pathForbid;
            try {
                path = MinePath.find(mc.player.blockPosition(), target, mc.player.blockInteractionRange(), nodes.integer(), canPlace());
            } finally {
                MinePath.forbid = null;
            }
            index = 0;
            // Leerer Weg = vom Blockmittelpunkt aus schon in Reichweite. Steht man am Rand des Blocks, reicht die echte Augenposition
            // aber manchmal nicht (Brücke: 4,5 Blöcke) -> erst zur Blockmitte laufen, statt "kein sicherer Weg" zu melden.
            if (path != null && path.isEmpty() && !Breaker.inReach(target)) {
                BlockPos here = mc.player.blockPosition();
                Vec3 mid = Vec3.atBottomCenterOf(here);
                if (mc.player.position().distanceToSqr(mid) > 0.04) {
                    path = new java.util.ArrayList<>(List.of(new MinePath.Step(here, MinePath.Kind.WALK, List.of(here, here.above()), null)));
                    follow();
                    return;
                }
            }
            if (path == null || path.isEmpty()) {
                // nahes Erz nicht gleich aufgeben (z.B. gerade erst eine Brücke gebaut, Block noch nicht beim Client) -> nochmal probieren
                failed.merge(target, target.distSqr(mc.player.blockPosition()) < 100 ? 1 : 2, Integer::sum);
                if (mc.player.tickCount - lastFailMsg > 100) {
                    lastFailMsg = mc.player.tickCount;
                    Chat.info("AutoMine: kein sicherer Weg zu " + target.toShortString() + " – nächstes Erz.");
                }
                reset();
                return;
            }
        }
        follow();
    }

    /** Abbauen + mitzählen (für den Hängen-Wächter). */
    private int broken;
    private boolean dig(BlockPos p, boolean rotate, boolean tool) {
        boolean r = Breaker.tick(p, rotate, tool);
        if (r) broken++;
        return r;
    }

    // ------------------------------------------------------------ Hängen-Wächter
    private int lastProgress;
    private boolean waitedLastTick;
    private String progressSig;
    public int unstuckCount;

    /**
     * Passiert 8 Sekunden lang gar nichts (kein Schritt, kein Block weg, nichts gesetzt/eingesammelt, Abbau kommt nicht
     * voran), dann aufgeben und etwas anderes probieren statt ewig dazustehen oder herumzuspringen.
     * @return true wenn gerade neu angesetzt wurde
     */
    private boolean watchdog() {
        float prog = 0;
        try { prog = ((dev.teizen.client.mixin.MultiPlayerGameModeAccessor) mc.gameMode).teizen$getDestroyProgress(); } catch (Throwable ignored) {}
        String sig = mc.player.blockPosition().toShortString() + "|" + broken + "|" + placed + "|" + collected + "|" + Math.round(prog * 20);
        int now = mc.player.tickCount;
        boolean waiting = waitedLastTick; // letzter Tick: absichtlich gewartet (isst, keine Erze, wartet auf Drop)
        if (!sig.equals(progressSig) || waiting) { progressSig = sig; lastProgress = now; return false; }
        if (now - lastProgress < 160) return false;
        lastProgress = now;
        unstuckCount++;
        Chat.info("AutoMine: hängt fest (" + status + ") – versuche etwas anderes.");
        Breaker.stop();
        releaseKeys();
        if (target != null) {
            failed.merge(target, 2, Integer::sum);
            // die ganze Ader aufgeben (sonst hing er an jedem Block der Ader nochmal 8 s)
            if (!areaMode()) for (BlockPos p : scanner.results()) if (p.distSqr(target) <= 9) failed.merge(p, 2, Integer::sum);
        }
        if (pickup != null) { ignoredItems.add(pickup.getId()); pickup = null; }
        if (tunnelling && tunnelDir != null) tunnelDir = tunnelDir.getClockWise();
        tunnelling = false;
        placeStep = null;
        reset();
        return true;
    }

    /** Erster Block, der zwischen Augen und Erz im Weg ist (oder null). */
    private BlockPos obstruction(BlockPos p) {
        var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(mc.player.getEyePosition(), Vec3.atCenterOf(p),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return null;
        BlockPos b = hit.getBlockPos();
        return b.equals(p) ? null : b;
    }

    /** Sicher abbaubar? Keine Flüssigkeit daneben, und wenn es der Block unter den Füßen ist: kein tiefer Fall. */
    private boolean safeToDig(BlockPos b) {
        if (!Breaker.canBreak(b) || !MinePath.canClear(mc.level, b)) return false;
        if (b.equals(mc.player.blockPosition().below())) {
            // höchstens 3 Blöcke tief fallen, und unten keine Lava/kein Wasser
            for (int d = 1; d <= 4; d++) {
                BlockPos q = b.below(d);
                if (!mc.level.getFluidState(q).isEmpty()) return false;
                if (MinePath.solidFloor(mc.level, q)) return true;
            }
            return false;
        }
        return true;
    }

    /** Ist ein Block erreichbar ohne dass etwas dazwischen steht? */
    private boolean canSee(BlockPos p) {
        var from = mc.player.getEyePosition();
        var to = Vec3.atCenterOf(p);
        var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(from, to,
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS || hit.getBlockPos().equals(p);
    }

    /** Von OreSim vorhergesagt (gewählte Erze) und noch nicht abgebaut? */
    private boolean simTarget(BlockPos p) {
        if (!oresim.on() || farmMode || areaMode()) return false;
        Block b = dev.teizen.client.util.OreSimEngine.at(p);
        if (b == null || !blocks.contains(b)) return false;
        BlockState s = mc.level.getBlockState(p);
        return !s.isAir() && s.getFluidState().isEmpty() && Breaker.canBreak(p);
    }

    private boolean pickTarget() {
        List<BlockPos> list = new ArrayList<>(scanner.results());
        if (oresim.on() && !farmMode && !areaMode()) {
            OreSim.tickEngine(Math.max(2, radius.integer() / 16 + 1), 2);
            java.util.Set<BlockPos> have = new HashSet<>(list);
            for (BlockPos p : OreSim.nearby(blocks, true, 300))
                if (!have.contains(p) && p.distSqr(mc.player.blockPosition()) <= (double) radius.integer() * radius.integer()) list.add(p);
        }
        if (list.isEmpty()) return false;
        BlockPos me = mc.player.blockPosition();
        list.removeIf(p -> failed.getOrDefault(p, 0) >= 2 || (targetFilter != null && !targetFilter.test(p)));
        if (list.isEmpty()) return false;
        // große Adern zuerst: Weg geteilt durch Adergröße (4er-Ader in 10 m schlägt Einzelblock in 5 m)
        Map<BlockPos, Integer> vein = nearestFirst ? new HashMap<>() : veinSizes(list);
        list.sort(Comparator.comparingDouble(p -> Math.sqrt(p.distSqr(me) + Math.abs(p.getY() - me.getY()) * 6)
                / Math.min(vein.getOrDefault(p, 1), 8)));
        target = list.get(0);
        path = null;
        status = "läuft zu " + Ids.path(mc.level.getBlockState(target).getBlock());
        return true;
    }

    /** Erz-Art ohne Deepslate (deepslate_diamond_ore und diamond_ore = gleiche Ader). */
    private String family(BlockPos p) {
        return Ids.path(mc.level.getBlockState(p).getBlock()).replace("deepslate_", "");
    }

    /** Für jeden Erzblock: wie groß seine Ader ist (zusammenhängende gleiche Erze, auch diagonal). */
    private Map<BlockPos, Integer> veinSizes(List<BlockPos> ores) {
        Set<BlockPos> all = new HashSet<>(ores);
        Map<BlockPos, Integer> out = new HashMap<>();
        for (BlockPos start : ores) {
            if (out.containsKey(start)) continue;
            String fam = family(start);
            List<BlockPos> group = new ArrayList<>();
            java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>();
            todo.add(start);
            Set<BlockPos> seen = new HashSet<>();
            seen.add(start);
            while (!todo.isEmpty() && group.size() < 64) {
                BlockPos c = todo.poll();
                group.add(c);
                for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                    BlockPos n = c.offset(dx, dy, dz);
                    if (all.contains(n) && seen.add(n) && family(n).equals(fam)) todo.add(n);
                }
            }
            for (BlockPos g : group) out.put(g, group.size());
        }
        return out;
    }

    // ------------------------------------------------------------ Blöcke setzen
    private static final Set<String> THROWAWAY = Set.of("cobblestone", "cobbled_deepslate", "dirt", "coarse_dirt", "netherrack",
            "stone", "deepslate", "andesite", "diorite", "granite", "tuff", "blackstone", "basalt", "end_stone", "calcite");
    public int placed;

    private static boolean throwaway(net.minecraft.world.item.ItemStack st) {
        return st.getItem() instanceof net.minecraft.world.item.BlockItem
                && THROWAWAY.contains(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath());
    }

    private boolean canPlace() { return placeBlocks.on() && Inv.findAny(AutoMine::throwaway) >= 0; }

    /** Einen Block für den Weg setzen. @return false wenn es nicht geht (dann neuen Weg suchen) */
    private MinePath.Step placeStep;
    private int placeTicks;
    private double pillarLastY = -1e9;
    private int pillarFails;

    private boolean placeTick(MinePath.Step step) {
        BlockPos at = step.place();
        if (step != placeStep) { placeStep = step; placeTicks = 0; }
        if (++placeTicks > 80) { placeStep = null; mc.options.keyShift.setDown(false); mc.options.keyJump.setDown(false); return false; } // hängt -> neuen Weg
        if (dev.teizen.client.SelfTest.ACTIVE && placeTicks % 10 == 1)
            dev.teizen.client.TeizenClient.LOG.info("AutoMine setzt " + step.kind() + " bei " + at.toShortString() + ": y=" + String.format(java.util.Locale.ROOT, "%.2f", mc.player.getY())
                    + " amBoden=" + mc.player.onGround() + " gezielt=" + aimed() + " Hand=" + mc.player.getMainHandItem().getItem() + " Schritt " + index + "/" + (path == null ? -1 : path.size()));
        if (!Inv.ensureInHand(AutoMine::throwaway)) return false;
        mc.options.keyUp.setDown(false);
        mc.options.keyShift.setDown(true); // schleichen: nicht von der Kante fallen, keine Kisten öffnen
        status = "setzt Block";
        if (step.kind() == MinePath.Kind.PILLAR) {
            // hochbauen: nach unten schauen, springen, oben angekommen unter sich setzen
            Rot.look(mc.player.getYRot(), 90f); // sofort nach unten (weiches Drehen kam hier nie an)
            hasWant = false;
            if (mc.player.onGround() && mc.player.getY() < at.getY() + 0.5) { mc.options.keyJump.setDown(true); return true; }
            mc.options.keyJump.setDown(false);
            // erst setzen, wenn man JETZT und schon im letzten Tick (= was der Server kennt) über dem Platz ist,
            // sonst steht man beim Server noch drin und er lehnt den Block ab
            double y = mc.player.getY(), last = pillarLastY;
            pillarLastY = y;
            if (y < at.getY() + 1.0 || last < at.getY() + 1.0) return true;
            int before = placed;
            boolean r = clickFace(at.below(), net.minecraft.core.Direction.UP, at);
            if (dev.teizen.client.SelfTest.ACTIVE && placed == before && pillarFails++ < 6)
                dev.teizen.client.TeizenClient.LOG.info("AutoMine hochbauen: Klick ging nicht – y=" + String.format(java.util.Locale.ROOT, "%.3f/%.3f", y, last)
                        + " unten=" + mc.level.getBlockState(at.below()) + " Platz=" + mc.level.getBlockState(at) + " Box=" + mc.player.getBoundingBox()
                        + " Hand=" + mc.player.getMainHandItem());
            return r;
        }
        // Brücke: an die Seite eines festen Nachbarn klicken (meist der Block, auf dem man steht)
        for (net.minecraft.core.Direction d : new net.minecraft.core.Direction[]{net.minecraft.core.Direction.DOWN,
                net.minecraft.core.Direction.NORTH, net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.EAST, net.minecraft.core.Direction.WEST}) {
            BlockPos nb = at.relative(d);
            if (!MinePath.solidFloor(mc.level, nb)) continue;
            Vec3 hit = Vec3.atCenterOf(nb).add(-d.getStepX() * 0.5, -d.getStepY() * 0.5, -d.getStepZ() * 0.5);
            float[] r = Rot.to(hit);
            Rot.look(r[0], r[1]); // sofort hinschauen
            hasWant = false;
            return clickFace(nb, d.getOpposite(), at);
        }
        return false;
    }

    private boolean clickFace(BlockPos on, net.minecraft.core.Direction face, BlockPos expect) {
        Vec3 hit = Vec3.atCenterOf(on).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        var res = mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(hit, face, on, false));
        if (dev.teizen.client.SelfTest.ACTIVE && !res.consumesAction() && pillarFails < 6)
            dev.teizen.client.TeizenClient.LOG.info("AutoMine Klick-Ergebnis: " + res + " auf " + on.toShortString() + " " + face);
        if (res.consumesAction()) {
            dev.teizen.client.compat.V.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            placed++;
        }
        mc.options.keyShift.setDown(false);
        return true;
    }

    // ------------------------------------------------------------ Suchtunnel
    private boolean tunnelling;
    private net.minecraft.core.Direction tunnelDir;
    private int tunnelFails;
    public int tunnelSteps;

    /** Keine Erze in Reichweite: auf dieser Höhe geradeaus einen 1x2-Tunnel graben (Scanner findet unterwegs neue Erze). */
    private boolean tunnelTick() {
        if (!tunnelling || path == null || index >= path.size()) {
            if (tunnelDir == null) tunnelDir = mc.player.getDirection();
            BlockPos feet = mc.player.blockPosition();
            // Reichweite 2.5: vom Nachbarblock aus erreichbar (1.5 war von keinem Standplatz aus zu schaffen -> nie ein Weg,
            // der Miner blieb ohne Erze einfach stehen)
            path = straightTunnel(feet, tunnelDir, 12);
            index = 0;
            if (path == null || path.isEmpty()) {
                // da geht's nicht weiter (Lava, Wasser, Grundgestein) -> andere Richtung
                tunnelDir = tunnelDir.getClockWise();
                path = null;
                if (++tunnelFails > 4) { tunnelFails = 0; return false; }
                return true;
            }
            tunnelFails = 0;
            if (!tunnelling) Chat.info("AutoMine: keine Erze in der Nähe – grabe einen Suchtunnel nach §f" + tunnelDir.getName() + "§7.");
            tunnelling = true;
        }
        int before = index;
        status = "Suchtunnel";
        follow();
        if (index > before) tunnelSteps++;
        if (status.equals("gräbt")) status = "gräbt Suchtunnel";
        return true;
    }

    /**
     * Gerader 1x2-Tunnel auf genau dieser Höhe (vorher suchte der Weg-Finder den billigsten Weg und kletterte dabei auf
     * Oberflächen oder lief zurück). Stoppt vor Flüssigkeiten/Grundgestein; Lücken im Boden werden überbrückt (wenn Blöcke da).
     */
    private List<MinePath.Step> straightTunnel(BlockPos feet, net.minecraft.core.Direction dir, int len) {
        List<MinePath.Step> out = new ArrayList<>();
        boolean place = canPlace();
        for (int i = 1; i <= len; i++) {
            BlockPos p = feet.relative(dir, i);
            if (!mc.level.hasChunk(p.getX() >> 4, p.getZ() >> 4)) break;
            if (!MinePath.canClear(mc.level, p) || !MinePath.canClear(mc.level, p.above())) break;
            BlockPos floor = p.below();
            BlockPos put = null;
            if (!MinePath.solidFloor(mc.level, floor)) {
                if (!mc.level.getFluidState(floor).isEmpty() || !place || !mc.level.getBlockState(floor).canBeReplaced()) break;
                put = floor;
            }
            out.add(new MinePath.Step(p, MinePath.Kind.WALK, List.of(p, p.above()), put));
        }
        return out.isEmpty() ? null : out;
    }

    /** Für den Selbsttest: aktuelles Ziel. */
    public BlockPos currentTarget() { return target; }
    // ------------------------------------------------------------ Nur Hinlaufen (für andere Bots: Lager, Materialsucher, Autopilot zu Fuß)
    /** Nur laufen, nichts suchen/abbauen (außer dem Weg, wenn erlaubt). */
    public boolean walkOnly;
    private BlockPos gotoPos;
    private double gotoReach = 4;
    private boolean gotoDig, gotoPlace;
    /** 0 = läuft, 1 = angekommen, -1 = kein Weg. */
    public int gotoState;
    private int gotoFails;

    /** AutoMine als reinen "Hinläufer" starten (falls noch nicht an). */
    public void startWalk() {
        if (isEnabled() && !walkOnly) setEnabled(false);
        walkOnly = true;
        gotoPos = null;
        gotoState = 0;
        if (!isEnabled()) setEnabled(true);
    }

    /** Ziel setzen: hinlaufen, bis {@code pos} in {@code reach} Blöcken und sichtbar ist. */
    public void walkTo(BlockPos pos, double reach, boolean dig, boolean place) {
        boolean same = gotoPos != null && gotoPos.equals(pos);
        if (!same) { path = null; index = 0; gotoFails = 0; gotoState = 0; } // gleiches Ziel: Zustand (angekommen) behalten
        gotoPos = pos == null ? null : pos.immutable();
        gotoReach = reach;
        gotoDig = dig;
        gotoPlace = place;
    }

    public void walkStop() { gotoPos = null; path = null; releaseKeys(); }

    /** Selbst abgebaut (z.B. vom FeldBot über AutoReplant geerntet): Drops dort einsammeln. */
    public void noteBreak(BlockPos p) { if (farmMode) rememberBreak(p); }

    private void gotoTick() {
        var eye = mc.player.getEyePosition();
        boolean close = eye.distanceTo(Vec3.atCenterOf(gotoPos)) <= gotoReach - 0.2;
        if (close && (canSee(gotoPos) || eye.distanceTo(Vec3.atCenterOf(gotoPos)) < 2.5)) { releaseKeys(); path = null; gotoState = 1; status = "angekommen"; waitedLastTick = true; return; }
        if (path == null || index >= path.size()) {
            MinePath.forbid = gotoDig ? null : p -> true;
            try {
                path = MinePath.find(mc.player.blockPosition(), gotoPos, Math.max(1.5, gotoReach - 0.6), nodes.integer(), gotoPlace && canPlace());
            } finally {
                MinePath.forbid = null;
            }
            index = 0;
            if (path == null) { if (++gotoFails >= 2) { gotoState = -1; status = "kein Weg"; } releaseKeys(); waitedLastTick = true; return; }
            if (path.isEmpty()) { gotoState = 1; releaseKeys(); return; }
        }
        gotoState = 0;
        status = "läuft hin";
        follow();
    }

    /** Hat AutoMine diesen Block aufgegeben (kein Weg / hing fest)? */
    public boolean gaveUp(BlockPos p) { return failed.getOrDefault(p, 0) >= 2; }
    /** Letzter Versuch: kein passendes Ziel gefunden (TreeBot: angefangenen Baum loslassen). */
    public boolean noTarget;

    private void follow() {
        MinePath.Step step = path.get(index);
        // 1) Blöcke im Weg abbauen
        for (BlockPos c : step.clear()) {
            BlockState ds = mc.level.getBlockState(c);
            if (MinePath.openable(ds) && ds.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN)) {
                // Tür/Zauntor: aufmachen statt abbauen
                if (!ds.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN) && mc.player.tickCount - lastDoorTick > 10) {
                    lastDoorTick = mc.player.tickCount;
                    releaseKeys();
                    mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(c), net.minecraft.core.Direction.UP, c, false));
                    return;
                }
                if (!ds.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN)) return;
                continue;
            }
            if (!MinePath.passable(mc.level, c)) {
                BlockState s = mc.level.getBlockState(c);
                if (!s.getFluidState().isEmpty()) { path = null; return; }
                releaseKeys();
                status = "gräbt";
                lookAt(Vec3.atCenterOf(c));
                if (aimed()) dig(c, false, true);
                stuck = 0;
                return;
            }
        }
        // 2) Block setzen (Brücke / beim Hochbauen unter sich)
        if (step.place() != null && MinePath.passable(mc.level, step.place())) {
            if (!placeTick(step)) { path = null; }
            return;
        }
        // 3) Hinlaufen
        BlockPos dest = step.pos();
        Vec3 center = Vec3.atBottomCenterOf(dest);
        Vec3 me = mc.player.position();
        double dx = center.x - me.x, dz = center.z - me.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        BlockPos feet = mc.player.blockPosition();

        // gerade Strecke? (nächster Schritt geht in dieselbe Richtung, gleiche Höhe) -> nicht jedes Mal anhalten und zentrieren
        boolean straight = false;
        if (fast.on() && step.kind() == MinePath.Kind.WALK && index + 1 < path.size() && step.place() == null) {
            MinePath.Step nx = path.get(index + 1);
            BlockPos prev = index > 0 ? path.get(index - 1).pos() : feet;
            int ax = dest.getX() - prev.getX(), az = dest.getZ() - prev.getZ(), bx = nx.pos().getX() - dest.getX(), bz = nx.pos().getZ() - dest.getZ();
            straight = nx.kind() == MinePath.Kind.WALK && nx.place() == null && nx.pos().getY() == dest.getY() && ax == bx && az == bz
                    && nx.clear().stream().allMatch(c -> MinePath.passable(mc.level, c));
        }
        if (straight && feet.equals(dest) && horiz < 0.9) { index++; stuck = 0; return; }
        // im Ziel-Block und nah genug an der Mitte (0.3 war zu knapp: er lief drüber hinaus und wieder zurück)
        // Schritt "runter" (Schacht): im Ziel-Block reicht es, er fällt ohnehin; vorher blieb er am Rand stehen und kam nicht zum Drop
        if (feet.equals(dest) && (horiz < 0.45 || (step.kind() == MinePath.Kind.DOWN && horiz < 0.8))) {
            index++;
            stuck = 0;
            releaseKeys();
            return;
        }
        if (step.kind() == MinePath.Kind.DIG_DOWN) {
            // Block unter den Füßen ist schon weg -> fallen lassen und zentrieren
            mc.options.keyJump.setDown(false);
        }
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
        aim(yaw, 25f);
        boolean move = horiz > 0.15 && (!human.on() || Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw - mc.player.getYRot())) < 50);
        // kurz vor der Mitte nur antippen (sonst über das Ziel hinaus -> hin und her)
        if (move && horiz < 0.6 && feet.equals(dest) && (mc.player.tickCount & 1) == 1) move = false;
        mc.options.keyUp.setDown(move);
        mc.options.keyJump.setDown(step.kind() == MinePath.Kind.UP && mc.player.onGround() && horiz < 1.3);
        // sprinten nur auf geraden, freien Stücken (nicht vor Kurven, Kanten, Sprüngen)
        boolean sprint = straight && move && mc.player.onGround() && mc.player.getFoodData().getFoodLevel() > 6 && !mc.player.isInWater()
                && index + 2 < path.size() && path.get(index + 2).kind() == MinePath.Kind.WALK;
        mc.player.setSprinting(sprint);

        if (lastFeet != null && lastFeet.equals(feet) && mc.player.getDeltaMovement().horizontalDistanceSqr() < 1e-4) {
            if (++stuck > 60) {
                Chat.info("AutoMine: festgesteckt – suche neuen Weg.");
                path = null;
                stuck = 0;
                if (target != null) failed.merge(target, 1, Integer::sum);
                else if (tunnelling && tunnelDir != null) { tunnelDir = tunnelDir.getClockWise(); tunnelling = false; }
            }
        } else stuck = 0;
        lastFeet = feet;
    }

    // ------------------------------------------------------------ weich drehen
    private float wantYaw, wantPitch;
    private boolean hasWant;
    private long lastFrame;
    private int lastFrameTick = -100;
    private final java.util.Random rnd = new java.util.Random();
    private float jitterYaw, jitterPitch;

    private void lookAt(Vec3 v) {
        float[] r = Rot.to(v);
        aim(r[0], r[1]);
    }

    private void aim(float yaw, float pitch) {
        if (!human.on()) { Rot.look(yaw, pitch); hasWant = false; return; }
        if (!hasWant || Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw - wantYaw)) > 4 || Math.abs(pitch - wantPitch) > 4) {
            // kleine Ungenauigkeit wie bei einem Menschen
            jitterYaw = (rnd.nextFloat() - 0.5f) * 1.6f;
            jitterPitch = (rnd.nextFloat() - 0.5f) * 1.2f;
        }
        wantYaw = yaw;
        wantPitch = pitch;
        hasWant = true;
        // HUD aus (F1)? Dann im Tick drehen
        if (mc.player.tickCount - lastFrameTick > 1) turnStep(0.05);
    }

    /** Wie weit (Grad) das Fadenkreuz noch vom Ziel weg ist. */
    private double aimError() {
        if (!hasWant || !human.on()) return 0;
        double dy = net.minecraft.util.Mth.wrapDegrees(wantYaw - mc.player.getYRot());
        double dp = wantPitch - mc.player.getXRot();
        return Math.sqrt(dy * dy + dp * dp);
    }

    /** Ein Stück zur Wunsch-Richtung drehen: erst schneller, kurz vor dem Ziel langsamer (wie mit der Maus). */
    private void turnStep(double dt) {
        float yaw = mc.player.getYRot(), pitch = mc.player.getXRot();
        double ty = wantYaw + jitterYaw, tp = wantPitch + jitterPitch;
        double dy = net.minecraft.util.Mth.wrapDegrees(ty - yaw), dp = tp - pitch;
        double dist = Math.sqrt(dy * dy + dp * dp);
        if (dist < 0.05) return;
        double ease = 1.0 - Math.exp(-9.0 * dt);
        double step = Math.min(dist * ease, turnSpeed.num() * dt);
        step = Math.max(step, Math.min(dist, 12 * dt));
        float ny = (float) (yaw + dy / dist * step);
        float np = (float) dev.teizen.client.compat.Ui.clamp(pitch + dp / dist * step, -90, 90);
        mc.player.setYRot(ny);
        mc.player.setXRot(np);
        mc.player.yRotO += ny - yaw;
        mc.player.xRotO += np - pitch;
        mc.player.setYHeadRot(ny);
    }

    /** Darf schon abgebaut werden? (Menschlich: erst wenn man ungefähr hinschaut.) */
    private boolean aimed() { return !human.on() || aimError() < 14; }

    // ------------------------------------------------------------ Erze einsammeln
    private net.minecraft.world.entity.item.ItemEntity pickup;
    private int pickupTicks;
    /** Fortschritts-Wächter: wird der Drop nicht näher, nach kurzer Zeit aufgeben (sonst bleibt der Miner stehen). */
    private double lastDropDist;
    private int noProgress;
    private int lastDoorTick = -100;
    private final java.util.Set<Integer> ignoredItems = new java.util.HashSet<>();
    /** Wann ein Drop aufgegeben wurde (Spieler-Tick), damit er später nochmal probiert wird. */
    private final java.util.Map<Integer, Integer> ignoredSince = new java.util.HashMap<>();
    public int collected;

    private static final java.util.Set<String> ANY_ORE_DROPS = java.util.Set.of(
            "diamond", "emerald", "raw_iron", "raw_gold", "raw_copper", "gold_nugget", "redstone", "lapis_lazuli",
            "coal", "quartz", "ancient_debris", "netherite_scrap", "amethyst_shard", "glowstone_dust");

    /** Jeder Erz-Drop (jedes *_ore und die typischen Erz-Beutestücke), egal welches Erz gerade gesucht wird. */
    public boolean isAnyOreDrop(net.minecraft.world.item.ItemStack st) {
        String p = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
        return p.endsWith("_ore") || ANY_ORE_DROPS.contains(p);
    }

    /** Erz-Drop, das gerade eingesammelt werden soll (je nach Einstellung alle oder nur die gewählten). */
    private boolean wantDrop(net.minecraft.world.item.ItemStack st) {
        if (farmMode) return !st.isEmpty(); // Farm-Modus: alles einsammeln
        return collectAll.on() ? isAnyOreDrop(st) : isOreDrop(st);
    }

    /** Ist das ein Erz-Drop (Diamant, Rohes Eisen, Kohle, ...) von den gewählten Erzen? */
    public boolean isOreDrop(net.minecraft.world.item.ItemStack st) {
        String p = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
        for (String g : ores.selected()) {
            if (p.endsWith("_ore") && p.contains(g)) return true;
            switch (g) {
                case "diamond" -> { if (p.equals("diamond")) return true; }
                case "emerald" -> { if (p.equals("emerald")) return true; }
                case "gold" -> { if (p.equals("raw_gold") || p.equals("gold_nugget")) return true; }
                case "iron" -> { if (p.equals("raw_iron")) return true; }
                case "copper" -> { if (p.equals("raw_copper")) return true; }
                case "redstone" -> { if (p.equals("redstone")) return true; }
                case "lapis" -> { if (p.equals("lapis_lazuli")) return true; }
                case "coal" -> { if (p.equals("coal")) return true; }
                case "quartz" -> { if (p.equals("quartz")) return true; }
                case "ancient_debris" -> { if (p.equals("ancient_debris")) return true; }
                default -> { }
            }
        }
        return false;
    }

    /** Drops, zu denen gerade kein Weg gefunden wurde: Entity-ID -> ab welchem Tick wieder versuchen. */
    private final java.util.Map<Integer, Integer> retryLater = new java.util.HashMap<>();
    /** Läuft gerade ohne Weg direkt auf den Drop zu (dann kürzer probieren). */
    private boolean pickupDirect;

    /** Liegt ein Erz-Drop in der Nähe? Dann hinlaufen. @return true wenn gerade eingesammelt wird */
    private boolean collectTick() {
        if (!collect.on() || areaMode()) return false;
        int now = mc.player.tickCount;
        if (pickup != null && (!pickup.isAlive() || ++pickupTicks > (pickupDirect ? 120 : 300) || noProgress > 60)) {
            if (!pickup.isAlive()) collected++;
            else {
                // kommt gerade nicht ran: später nochmal; erst nach 4 Versuchen liegen lassen
                int tries = dropTries.merge(pickup.getId(), 1, Integer::sum);
                dev.teizen.client.TeizenClient.LOG.info("AutoMine: Drop " + pickup.blockPosition().toShortString() + " nicht erreicht (Versuch " + tries
                        + ", Spieler " + mc.player.blockPosition().toShortString() + ", Ticks " + pickupTicks + ", ohne Fortschritt " + noProgress + ", Weg " + (path == null ? "-" : index + "/" + path.size()) + ")" + dropSurroundings());
                if (tries >= 4) { ignoredItems.add(pickup.getId()); ignoredSince.put(pickup.getId(), now); }
                else retryLater.put(pickup.getId(), now + 40);
            }
            pickup = null;
            path = null;
            noProgress = 0;
            releaseKeys();
        }
        if (pickup == null) {
            retryLater.values().removeIf(t -> t <= now);
            // liegen gelassene Drops nach 30 s nochmal versuchen (Weg kann inzwischen frei sein, z. B. nach dem Abbau drumherum)
            for (var it2 = ignoredSince.entrySet().iterator(); it2.hasNext(); ) {
                var en = it2.next();
                if (now - en.getValue() > 600 || now < en.getValue()) { ignoredItems.remove(en.getKey()); dropTries.remove(en.getKey()); it2.remove(); }
            }
            double best = 12 * 12;
            for (var e : mc.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, mc.player.getBoundingBox().inflate(10, 6, 10))) {
                if (!wantDrop(e.getItem()) || ignoredItems.contains(e.getId()) || retryLater.containsKey(e.getId())) continue;
                if (farmMode && !nearOwnBreak(e.position())) continue; // Farm: nur eigene Drops, keinen fremden Kram
                // Farm: Drop liegt oben auf Blättern -> nicht hinklettern/stehen bleiben, später (fällt runter, wenn die Blätter zerfallen)
                if (farmMode && e.getY() - mc.player.getY() > 2.2 && e.onGround()) { retryLater.put(e.getId(), now + 100); continue; }
                double d = e.distanceToSqr(mc.player);
                if (d < best) { best = d; pickup = e; }
            }
            if (pickup == null) return false;
            pickupTicks = 0;
            pickupDirect = false;
            path = null;
            lastDropDist = Double.MAX_VALUE;
            noProgress = 0;
            if (target != null) Breaker.stop();
        }
        Vec3 me = mc.player.position();
        Vec3 it = pickup.position();
        double dx = it.x - me.x, dz = it.z - me.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        double dist = horiz + Math.abs(it.y - me.y);
        if (dist < lastDropDist - 0.05) { lastDropDist = dist; noProgress = 0; } else noProgress++;
        status = "sammelt " + pickup.getItem().getHoverName().getString();
        if (horiz < 1.6 && Math.abs(it.y - me.y) < 2.2) return digIsProgress(walkToDrop(it, me, dx, dz, horiz));
        if (path == null || index >= path.size()) {
            path = MinePath.find(mc.player.blockPosition(), pickup.blockPosition().above(), 2.2, Math.min(3000, nodes.integer()), canPlace());
            index = 0;
            if (path == null || path.isEmpty()) {
                boolean alreadyThere = path != null;
                path = null;
                // schon ganz nah (Weg leer) oder kein Weg, aber nah dran -> direkt hinlaufen
                if ((alreadyThere || horiz < 3.5) && Math.abs(it.y - me.y) < 3) {
                    pickupDirect = true;
                    return digIsProgress(walkToDrop(it, me, dx, dz, horiz));
                }
                // weiter weg und kein Weg -> erst weiter abbauen, später nochmal versuchen
                retryLater.put(pickup.getId(), now + 100);
                pickup = null;
                return false;
            }
        }
        follow();
        digIsProgress(true);
        return true;
    }

    /** Fehlersuche: Blöcke um den nicht erreichten Drop (Drop, darüber, Spieler-Fuß/Kopf, Block davor), damit klar wird, was im Weg ist. */
    private String dropSurroundings() {
        try {
            BlockPos ib = pickup.blockPosition(), feet = mc.player.blockPosition();
            net.minecraft.core.Direction d = net.minecraft.core.Direction.getApproximateNearest(pickup.getX() - mc.player.getX(), 0, pickup.getZ() - mc.player.getZ());
            return " [Drop-Block=" + Ids.path(mc.level.getBlockState(ib).getBlock()) + " darüber=" + Ids.path(mc.level.getBlockState(ib.above()).getBlock())
                    + " darunter=" + Ids.path(mc.level.getBlockState(ib.below()).getBlock()) + " Fuß-vorn=" + Ids.path(mc.level.getBlockState(feet.relative(d)).getBlock())
                    + " Kopf-vorn=" + Ids.path(mc.level.getBlockState(feet.above().relative(d)).getBlock()) + " Drop-y=" + String.format(java.util.Locale.ROOT, "%.2f", pickup.getY())
                    + " Spieler-y=" + String.format(java.util.Locale.ROOT, "%.2f", mc.player.getY()) + " Drop-auf-Boden=" + pickup.onGround()
                    + dropWallInfo() + " status=" + status + "]";
        } catch (Throwable t) { return ""; }
    }

    /** Fehlersuche: Wand zwischen Spieler und Drop – darf sie abgebaut werden, und warum nicht? */
    private String dropWallInfo() {
        double dx = pickup.getX() - mc.player.getX(), dz = pickup.getZ() - mc.player.getZ();
        BlockPos w = frontBlock(dx, dz);
        if (w == null) return " Wand=keine horiz=" + String.format(java.util.Locale.ROOT, "%.2f", Math.sqrt(dx * dx + dz * dz));
        return " Wand=" + w.toShortString() + " " + Ids.path(mc.level.getBlockState(w).getBlock()) + " abbaubar=" + Breaker.canBreak(w)
                + " räumbar=" + MinePath.canClear(mc.level, w) + " sicher=" + safeToDig(w) + " horiz=" + String.format(java.util.Locale.ROOT, "%.2f", Math.sqrt(dx * dx + dz * dz));
    }

    /** Graben zum Drop ist Fortschritt (vorher: nach 2 s "kommt nicht näher" -> Diamant liegen gelassen). */
    private boolean digIsProgress(boolean r) {
        if (status.startsWith("gräbt")) { noProgress = 0; pickupTicks = Math.max(0, pickupTicks - 1); }
        return r;
    }

    /** Wie oft ein Drop schon nicht erreicht wurde. */
    private final java.util.Map<Integer, Integer> dropTries = new java.util.HashMap<>();

    /** Block direkt vor dem Spieler (in Blickrichtung zum Drop) auf Kopf- bzw. Fußhöhe. */
    private BlockPos frontBlock(double dx, double dz) {
        net.minecraft.core.Direction d = net.minecraft.core.Direction.getApproximateNearest(dx, 0, dz);
        BlockPos feet = mc.player.blockPosition();
        BlockPos f1 = feet.relative(d), f2 = feet.above().relative(d);
        if (!MinePath.passable(mc.level, f2)) return f2;
        if (!MinePath.passable(mc.level, f1)) return f1;
        return null;
    }

    /** Ohne Weg direkt zum Drop laufen; liegt er in einem Loch, den Block darüber wegmachen. */
    private boolean walkToDrop(Vec3 it, Vec3 me, double dx, double dz, double horiz) {
        BlockPos ib = pickup.blockPosition();
        BlockPos above = ib.above();
        if (it.y < me.y - 0.4 && !MinePath.passable(mc.level, above) && Breaker.canBreak(above) && safeToDig(above)) {
            releaseKeys();
            status = "gräbt zum Erz";
            lookAt(Vec3.atCenterOf(above));
            if (aimed()) dig(above, false, true);
            return true;
        }
        // auf ~gleicher Höhe, aber eine Wand dazwischen -> die Wand wegbauen statt stehen zu bleiben
        // Auch bei kleinem Abstand: liegt der Drop in der Nachbarspalte TIEFER (Lücke), muss man dort hinein können – steht im Nachbarfeld
        // auf Fuß- oder Kopfhöhe ein Block (z. B. Erde), passt man nicht hinein und kam bisher nie an den Drop (Log: horiz 0,43-0,46).
        boolean needStepIn = horiz > 0.3 && it.y < me.y - 0.45 && me.y - it.y <= 3.2;
        if ((horiz > 0.8 && Math.abs(it.y - me.y) < 1.2) || needStepIn) {
            BlockPos wall = frontBlock(dx, dz);
            if (wall != null && !MinePath.passable(mc.level, wall) && Breaker.canBreak(wall) && safeToDig(wall)) {
                releaseKeys();
                status = "gräbt zum Erz";
                lookAt(Vec3.atCenterOf(wall));
                if (aimed()) dig(wall, false, true);
                return true;
            }
        }
        // Drop höher als man selbst (auf einer Stufe) -> hochspringen. Nur wenn der Drop liegt (nicht beim Herunterfallen)
        // und vorne wirklich eine Stufe ist – vorher sprang er beim Abbauen über sich ständig herum.
        BlockPos step1 = mc.player.blockPosition().relative(net.minecraft.core.Direction.getApproximateNearest(dx, 0, dz));
        boolean jump = it.y > me.y + 0.6 && it.y < me.y + 1.6 && pickup.onGround() && mc.player.onGround() && horiz > 0.5
                && !MinePath.passable(mc.level, step1) && MinePath.passable(mc.level, step1.above()) && MinePath.passable(mc.level, step1.above(2))
                && MinePath.passable(mc.level, mc.player.blockPosition().above(2));
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
        aim(yaw, 30f);
        // Drop liegt tiefer (z. B. in einer 1-Block-Lücke neben dem Standplatz): Aufnahme-Reichweite nach unten ist nur ~0,5 Blöcke,
        // also bis zur Mitte des Drops weiterlaufen und hinunterfallen (nur kurzer Fall, kein Wasser/Lava dort).
        boolean lowerDrop = it.y < me.y - 0.45 && me.y - it.y <= 3.2 && horiz < 1.2
                && mc.level.getFluidState(ib).isEmpty() && mc.level.getFluidState(ib.below()).isEmpty();
        mc.options.keyUp.setDown(horiz > (lowerDrop ? 0.06 : 0.25));
        mc.options.keyJump.setDown(jump);
        return true;
    }

    @Override
    public void onHud(GuiGraphicsExtractor g, float partial) {
        long now = System.nanoTime();
        double dt = lastFrame == 0 ? 0.016 : Math.min(0.1, (now - lastFrame) / 1e9);
        lastFrame = now;
        lastFrameTick = mc.player.tickCount;
        if (hasWant && human.on() && mc.gui.screen() == null) turnStep(dt);
        if (target != null) Draw.worldBox(g, new AABB(target), 0xFF33EBFF, true);
        if (path != null) {
            for (int i = index; i < path.size() && i < index + 40; i++) {
                BlockPos p = path.get(i).pos();
                Draw.worldBox(g, new AABB(p).deflate(0.35), 0xFFC08CFF, false);
            }
        }
    }

    @Override
    public String info() { return status; }

    /** Zustand für Fehlersuche (Selbsttest-Log). */
    public String debugState() {
        if (!inGame()) return "nicht im Spiel";
        StringBuilder sb = new StringBuilder();
        if (walkOnly) sb.append("LAUFEN goto=").append(gotoPos == null ? "-" : gotoPos.toShortString()).append(" state=").append(gotoState).append(" fails=").append(gotoFails).append(' ');
        sb.append("status=").append(status).append(" pos=").append(mc.player.blockPosition().toShortString())
          .append(" ground=").append(mc.player.onGround());
        sb.append(" ziel=").append(target == null ? "-" : target.toShortString() + "/" + Ids.path(mc.level.getBlockState(target).getBlock()));
        sb.append(" scan=").append(scanner.results().size());
        if (path != null) {
            sb.append(" weg=").append(index).append('/').append(path.size());
            if (index < path.size()) {
                MinePath.Step st = path.get(index);
                sb.append(" schritt=").append(st.kind()).append('@').append(st.pos().toShortString()).append(" frei=[");
                for (BlockPos c : st.clear()) sb.append(Ids.path(mc.level.getBlockState(c).getBlock())).append(MinePath.passable(mc.level, c) ? "+" : "!").append(' ');
                sb.append(']');
            }
        }
        sb.append(" abbau=").append(mc.gameMode.isDestroying());
        try { sb.append(" fortschritt=").append(((dev.teizen.client.mixin.MultiPlayerGameModeAccessor) mc.gameMode).teizen$getDestroyProgress()); } catch (Throwable ignored) {}
        sb.append(" stuck=").append(stuck);
        if (areaMode()) sb.append(" bereich=").append(areaCursor).append('/').append(areaTotal).append(" abgebaut=").append(areaMined);
        return sb.toString();
    }
}
