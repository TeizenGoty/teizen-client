package dev.teizen.client.modules;

import dev.teizen.client.TeizenClient;
import dev.teizen.client.core.Module;
import dev.teizen.client.core.Setting;
import net.minecraft.client.CameraType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * FreeLook: umschauen, ohne dass sich deine Figur dreht. Die Kamera kreist mit der Maus um dich herum
 * (Ansicht von außen), du läufst in deine alte Richtung weiter. Ausschalten stellt deine Ansicht wieder her.
 * Nur Anzeige: an den Server geht nichts Zusätzliches.
 */
public final class FreeLook extends Module {
    private final Setting dist = add(Setting.number("abstand", "Wie weit die Kamera von dir weg ist (Blöcke)", 4, 2, 12));

    private CameraType saved;
    private float yaw, pitch;
    private boolean looking;

    public FreeLook() {
        super("FreeLook", Category.SICHT, "Umschauen ohne dich zu drehen: die Kamera kreist um dich. Ausschalten = alte Ansicht.");
    }

    /** FreeLook an und in der Welt? (Freecam hat Vorrang) */
    public static FreeLook active() {
        if (TeizenClient.modules() == null) return null;
        FreeLook f = TeizenClient.modules().get(FreeLook.class);
        if (f == null || !f.isEnabled() || !f.looking) return null;
        Freecam fc = TeizenClient.modules().get(Freecam.class);
        return fc != null && fc.active() ? null : f;
    }

    @Override
    protected void onEnable() {
        if (inGame()) start();
    }

    private void start() {
        saved = mc.options.getCameraType();
        yaw = mc.player.getYRot();
        pitch = mc.player.getXRot();
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        looking = true;
    }

    @Override
    protected void onDisable() {
        if (looking && mc.options != null && saved != null) mc.options.setCameraType(saved);
        looking = false;
        saved = null;
    }

    @Override
    public void onTick() {
        if (!inGame()) return;
        if (!looking) start();
        else if (mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    /** Mausbewegung dreht nur die Kamera (aus dem Entity-Mixin). */
    public void turn(double dx, double dy) {
        yaw = Mth.wrapDegrees(yaw + (float) dx * 0.15f);
        pitch = dev.teizen.client.compat.Ui.clamp(pitch + (float) dy * 0.15f, -90f, 90f);
    }

    public float yaw() { return yaw; }
    public float pitch() { return pitch; }

    /** Kamera-Position hinter dem Blickpunkt; vor Wänden wird sie näher herangeholt. */
    public Vec3 camPos(float pt) {
        Vec3 eye = mc.player.getEyePosition(pt);
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        Vec3 look = new Vec3(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
        double d = dist.num();
        HitResult hit = mc.level.clip(new ClipContext(eye, eye.subtract(look.scale(d)),
                ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() != HitResult.Type.MISS) d = Math.max(0.1, hit.getLocation().distanceTo(eye) - 0.25);
        return eye.subtract(look.scale(d));
    }

    @Override
    public String info() { return dist.integer() + " m"; }
}
