package pl.basefinder;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Plynne, "ludzkie" sterowanie kamera (z kwantyzacja GCD jak przy prawdziwej myszce). */
public final class Look {
    public static float ty, tp;
    public static boolean active = false;
    private static float maxSpeed = 15f;
    private static int tick = 0;

    private Look() {}

    public static void aim(Vec3d point) {
        ClientPlayerEntity p = Util.mc.player;
        Vec3d d = point.subtract(p.getEyePos());
        double h = Math.sqrt(d.x * d.x + d.z * d.z);
        ty = (float) (Math.toDegrees(MathHelper.atan2(d.z, d.x)) - 90.0);
        tp = (float) -Math.toDegrees(MathHelper.atan2(d.y, h));
        tp = MathHelper.clamp(tp, -90f, 90f);
        active = true;
    }

    public static void aimYaw(float yaw, float pitch) {
        ty = yaw; tp = pitch; active = true;
    }

    public static boolean aligned(float tol) {
        ClientPlayerEntity p = Util.mc.player;
        return Math.abs(MathHelper.wrapDegrees(ty - p.getYaw())) < tol && Math.abs(tp - p.getPitch()) < tol;
    }

    private static float quantize(float d) {
        double f = Util.mc.options.getMouseSensitivity().getValue() * 0.6 + 0.2;
        double g = f * f * f * 8.0 * 0.15;
        return (float) (Math.round(d / g) * g);
    }

    public static void tick() {
        ClientPlayerEntity p = Util.mc.player;
        if (p == null || !active) return;
        tick++;
        float yaw = p.getYaw(), pitch = p.getPitch();
        float dy = MathHelper.wrapDegrees(ty - yaw);
        float dp = tp - pitch;

        if (!Config.humanize) {
            p.setYaw(yaw + dy);
            p.setPitch(MathHelper.clamp(pitch + dp, -90f, 90f));
            return;
        }
        if (tick % 25 == 0) maxSpeed = 7f + Util.rng.nextFloat() * 16f; // zmienna "predkosc reki"
        float k = 0.16f + Util.rng.nextFloat() * 0.1f;
        float sy = MathHelper.clamp(dy * k, -maxSpeed, maxSpeed);
        float sp = MathHelper.clamp(dp * k, -maxSpeed * 0.7f, maxSpeed * 0.7f);
        // drobny szum - reka nigdy nie jest idealnie pewna
        sy += (float) (Util.rng.nextGaussian() * 0.08 * Math.min(1f, Math.abs(dy) / 5f));
        sp += (float) (Util.rng.nextGaussian() * 0.06 * Math.min(1f, Math.abs(dp) / 5f));
        if (Math.abs(dy) < 0.25f) sy = 0;
        if (Math.abs(dp) < 0.25f) sp = 0;
        float qy = quantize(sy), qp = quantize(sp);
        p.setYaw(yaw + qy);
        p.setPitch(MathHelper.clamp(pitch + qp, -90f, 90f));
    }
}
