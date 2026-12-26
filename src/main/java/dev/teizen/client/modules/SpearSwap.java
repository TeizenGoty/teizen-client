package dev.teizen.client.modules;

import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import dev.teizen.client.util.Inv;
import dev.teizen.client.util.WeaponSwap;
import net.minecraft.world.entity.Entity;

/**
 * SpearSwap: ist der Gegner weiter weg als dein Schwert reicht, wird für den Schlag kurz zum Speer gewechselt und
 * zugestochen (der Speer reicht bis 4,5 Blöcke und trifft alle Gegner in einer Linie). Danach ist sofort wieder das
 * Schwert in der Hand. Der Server sticht in Kopf-Richtung: darum wirst du unsichtbar zum Gegner gedreht und der erste
 * Stich kommt 0,2 Sekunden später (danach beim selben Gegner sofort).
 * Du brauchst einen Speer in der Hotbar.
 */
public final class SpearSwap extends Module {
    private final Setting distance = add(Setting.number("abstand", "Ab welcher Entfernung zum Speer gewechselt wird (Blöcke)", 3, 0, 6));
    private final Setting always = add(Setting.bool("immer", "Immer mit dem Speer stechen (auch ganz nah)", false));

    public int swaps;

    public SpearSwap() {
        super("SpearSwap", Category.KAMPF, "Gegner zu weit weg fürs Schwert (auch beim normalen Klicken bis 4,5 Blöcke): kurz zum Speer wechseln und zustechen.");
    }

    public boolean wants(Entity target) {
        if (target == null || mc.player == null) return false;
        return always.on() || Targets.distanceToBox(target) > distance.num();
    }

    private boolean wasDown;
    /** Wie oft beim normalen Klicken mit dem Speer zugestochen wurde (Selbsttest). */
    public int clickStabs;

    @Override
    public void onTick() {
        WeaponSwap.tickSpear();
        if (!inGame()) return;
        // Normales Klicken: das Schwert reicht nur 3 Blöcke, darum trifft der Klick weiter entfernte Gegner nie.
        // Schaut man auf einen Gegner bis 4,5 Blöcke weit, wird beim Klick mit dem Speer zugestochen.
        boolean down = mc.options.keyAttack.isDown();
        boolean click = down && !wasDown;
        wasDown = down;
        if (!click || mc.gui.screen() != null) return;
        if (mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult eh && !wants(eh.getEntity())) return; // nah genug: Schwert
        Entity t = lookTarget(4.5);
        if (t == null || !wants(t)) return;
        if (WeaponSwap.stabNow(t)) { swaps++; clickStabs++; }
    }

    /** Gegner, auf den man schaut (bis range Blöcke, keine Wand dazwischen). */
    private Entity lookTarget(double range) {
        var p = mc.player;
        net.minecraft.world.phys.Vec3 eye = p.getEyePosition(), end = eye.add(p.getViewVector(1f).scale(range));
        var bh = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, end,
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p));
        double max = bh.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? range * range : bh.getLocation().distanceToSqr(eye);
        var eh = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(p, eye, end,
                new net.minecraft.world.phys.AABB(eye, end).inflate(1), en -> en != p && !en.isSpectator() && en.isPickable()
                        && en instanceof net.minecraft.world.entity.LivingEntity && en.isAlive(), max);
        return eh == null ? null : eh.getEntity();
    }

    @Override
    public String info() { return mc.player != null && Inv.findHotbar(WeaponSwap::isSpear) < 0 ? "§ckein Speer" : ""; }
}
