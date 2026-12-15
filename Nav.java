package pl.basefinder;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.*;

/** Chodzenie po sciezce A* z ludzkimi pauzami. */
public final class Nav {
    public enum R { MOVING, ARRIVED, FAILED }

    private static final class Node {
        BlockPos p; Node parent; double g, f;
    }

    private static List<BlockPos> path = List.of();
    private static int idx, replan, stuck, fails, pause;
    private static BlockPos target;
    private static double radius;
    private static Vec3d lastPos = Vec3d.ZERO;

    private Nav() {}

    public static void setGoal(BlockPos t, double r) {
        if (target != null && target.equals(t) && radius == r) return;
        target = t; radius = r; path = List.of(); idx = 0; replan = 0; fails = 0; stuck = 0;
    }

    public static void clear() { target = null; path = List.of(); idx = 0; Util.releaseAll(); }

    private static boolean atGoal(BlockPos p) {
        return p.getSquaredDistance(target) <= radius * radius + 0.01;
    }

    public static R tick() {
        ClientPlayerEntity pl = Util.mc.player;
        ClientWorld w = Util.mc.world;
        if (target == null) return R.FAILED;
        BlockPos feet = pl.getBlockPos();
        if (atGoal(feet)) { Util.releaseAll(); return R.ARRIVED; }

        // losowe, ludzkie pauzy w marszu
        if (Config.humanize) {
            if (pause > 0) { pause--; Util.mc.options.forwardKey.setPressed(false); Util.mc.options.sprintKey.setPressed(false); return R.MOVING; }
            if (Util.rng.nextInt(700) == 0) { pause = 5 + Util.rng.nextInt(20); return R.MOVING; }
        }

        if (--replan <= 0 || idx >= path.size()) {
            List<BlockPos> np = astar(feet);
            replan = 80;
            if (np == null || np.isEmpty()) {
                if (++fails > 6) { Util.releaseAll(); return R.FAILED; }
                path = List.of(); idx = 0;
            } else { path = np; idx = 0; fails = 0; }
        }

        Vec3d goalPoint;
        BlockPos wp = null;
        if (!path.isEmpty() && idx < path.size()) {
            wp = path.get(idx);
            goalPoint = new Vec3d(wp.getX() + 0.5, wp.getY(), wp.getZ() + 0.5);
            Vec3d pp = pl.getPos();
            double hd = Math.hypot(goalPoint.x - pp.x, goalPoint.z - pp.z);
            if (hd < 0.4 && Math.abs(pp.y - wp.getY()) < 1.3) { idx++; return R.MOVING; }
        } else {
            goalPoint = Vec3d.ofCenter(target); // brak sciezki - idziemy "na oko"
        }

        float wob = Config.humanize ? (float) Math.sin(Util.mc.world.getTime() * 0.11) * 0.25f : 0f;
        Look.aim(new Vec3d(goalPoint.x, pl.getEyeY() - 0.3 + wob + (Util.rng.nextFloat() * 0.1), goalPoint.z));

        var o = Util.mc.options;
        boolean facing = Math.abs(net.minecraft.util.math.MathHelper.wrapDegrees(Look.ty - pl.getYaw())) < 35f;
        o.forwardKey.setPressed(facing);
        o.sprintKey.setPressed(facing && pl.getHungerManager().getFoodLevel() > 6);
        boolean needJump = (wp != null && wp.getY() > feet.getY()) || (pl.horizontalCollision && facing);
        o.jumpKey.setPressed(needJump && pl.isOnGround());

        // wykrywanie zablokowania
        Vec3d now = pl.getPos();
        if (now.squaredDistanceTo(lastPos) < 0.0004) { if (++stuck > 30) { replan = 0; stuck = 0; } }
        else stuck = 0;
        lastPos = now;
        return R.MOVING;
    }

    /** Eksploracja bez sciezki: ida w zadanym kierunku. */
    public static void wander(float yaw) {
        ClientPlayerEntity pl = Util.mc.player;
        Look.aimYaw(yaw, 6f);
        var o = Util.mc.options;
        boolean facing = Math.abs(net.minecraft.util.math.MathHelper.wrapDegrees(yaw - pl.getYaw())) < 25f;
        o.forwardKey.setPressed(facing);
        o.sprintKey.setPressed(facing);
        o.jumpKey.setPressed(pl.horizontalCollision && pl.isOnGround());
    }

    // ---------------- A* ----------------
    private static List<BlockPos> astar(BlockPos start) {
        ClientWorld w = Util.mc.world;
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(n -> n.f));
        Map<BlockPos, Double> best = new HashMap<>();
        Node s = new Node(); s.p = start; s.g = 0; s.f = h(start);
        open.add(s); best.put(start, 0.0);
        Node closest = s; double closestH = h(start);
        int iter = 0;
        int[] dys = {0, 1, -1, -2, -3};
        while (!open.isEmpty() && iter++ < 7000) {
            Node c = open.poll();
            if (c.g > best.getOrDefault(c.p, Double.MAX_VALUE)) continue;
            if (atGoal(c.p)) return build(c);
            double hh = h(c.p);
            if (hh < closestH) { closestH = hh; closest = c; }
            for (Direction d : Direction.Type.HORIZONTAL) {
                for (int dy : dys) {
                    BlockPos n = c.p.add(d.getOffsetX(), dy, d.getOffsetZ());
                    if (Math.abs(n.getX() - start.getX()) > 90 || Math.abs(n.getZ() - start.getZ()) > 90) continue;
                    boolean portalCell = Util.mc.world.getBlockState(n).isOf(net.minecraft.block.Blocks.NETHER_PORTAL);
                    if (!portalCell && !Util.canStand(w, n)) continue;
                    if (portalCell && !Util.solidFloor(w, n.down()) && !Util.mc.world.getBlockState(n.down()).isOf(net.minecraft.block.Blocks.NETHER_PORTAL)) continue;
                    if (dy == 1 && !Util.passable(w, c.p.up(2))) continue;
                    if (dy < 0) {
                        boolean ok = true;
                        for (int y = n.getY(); y <= c.p.getY() + 1 && ok; y++)
                            ok = Util.passable(w, new BlockPos(n.getX(), y, n.getZ()));
                        if (!ok) continue;
                    }
                    double cost = 1 + (dy == 1 ? 0.6 : 0) + (dy < 0 ? 0.4 * -dy : 0);
                    double ng = c.g + cost;
                    if (ng >= best.getOrDefault(n, Double.MAX_VALUE)) continue;
                    best.put(n, ng);
                    Node nn = new Node(); nn.p = n; nn.parent = c; nn.g = ng; nn.f = ng + h(n);
                    open.add(nn);
                }
            }
        }
        return closest == s ? null : build(closest); // sciezka czesciowa gdy cel daleko
    }

    private static double h(BlockPos p) {
        return Math.max(0, Math.sqrt(p.getSquaredDistance(target)) - radius);
    }

    private static List<BlockPos> build(Node n) {
        LinkedList<BlockPos> l = new LinkedList<>();
        while (n.parent != null) { l.addFirst(n.p); n = n.parent; }
        return l;
    }
}
