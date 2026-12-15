package pl.basefinder;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FallingBlock;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.*;

/** Kopanie schodkow w dol ("inteligentny" wybor kierunku + stawianie blokow na lawe/wode). */
public final class Digger {
    private enum Ph { CHOOSE, CLEAR, MOVE }

    private static Ph ph = Ph.CHOOSE;
    private static Direction heading, last;
    private static final List<BlockPos> cells = new ArrayList<>();
    private static BlockPos dest;
    private static int phaseTicks, delay, workTicks;
    private static final Map<Direction, Integer> banned = new EnumMap<>(Direction.class);
    private static final Map<Long, Integer> visited = new HashMap<>();

    private Digger() {}

    public static void reset() {
        ph = Ph.CHOOSE; heading = null; last = null; cells.clear(); banned.clear(); visited.clear();
        delay = 0; phaseTicks = 0; workTicks = 0;
    }

    public static void tick() {
        ClientPlayerEntity p = Util.mc.player;
        banned.replaceAll((k, v) -> v - 1);
        banned.values().removeIf(v -> v <= 0);
        if (delay > 0) { delay--; Util.releaseAll(); return; }
        if (!p.isOnGround() && ph != Ph.MOVE) { Util.releaseAll(); return; }
        if (p.isTouchingWater() || p.isInLava()) { Util.mc.options.jumpKey.setPressed(true); return; }
        switch (ph) {
            case CHOOSE -> choose();
            case CLEAR -> clear();
            case MOVE -> move();
        }
    }

    // ---------- wybor kierunku ----------
    private static void choose() {
        ClientWorld w = Util.mc.world;
        BlockPos feet = Util.mc.player.getBlockPos();
        Util.releaseAll();
        Direction bestDir = null; double bestScore = -1e9;
        for (Direction h : Direction.Type.HORIZONTAL) {
            double s = score(w, feet, h);
            if (s > bestScore) { bestScore = s; bestDir = h; }
        }
        heading = bestDir;
        BlockPos n = feet.offset(heading);
        cells.clear();
        cells.add(n.up()); cells.add(n); cells.add(n.down());
        dest = n.down();
        ph = Ph.CLEAR; phaseTicks = 0; workTicks = 0;
        delay = Config.humanize ? Util.rng.nextInt(4) : 0;
    }

    private static double score(ClientWorld w, BlockPos feet, Direction h) {
        if (banned.containsKey(h)) return -5000;
        double s = 0;
        if (h == last) s += 3;
        else if (last != null && h == last.getOpposite()) s -= 6;
        for (int step = 1; step <= 3; step++) {
            BlockPos f = feet.offset(h, step).down(step - 1);
            BlockPos[] chk = { f.up(), f, f.down(), f.down(2) };
            for (BlockPos c : chk) {
                BlockState st = w.getBlockState(c);
                if (!Util.loaded(w, c)) { s -= 2; continue; }
                if (Util.isLava(st)) s -= step == 1 ? 1000 : 300;
                else if (Util.isWater(st)) s -= step == 1 ? 200 : 60;
                else if (st.isAir()) s -= step == 1 ? 8 : 3;          // jaskinia - nie wpadamy
                else if (st.getHardness(w, c) < 0) s -= 1000;          // bedrock
                for (Direction d : Direction.values()) {
                    BlockState ns = w.getBlockState(c.offset(d));
                    if (Util.isLava(ns)) s -= step == 1 ? 150 : 40;
                    else if (Util.isWater(ns)) s -= step == 1 ? 40 : 10;
                }
            }
            if (w.getBlockState(f.up(2)).getBlock() instanceof FallingBlock) s -= 12;
        }
        // preferuj swiezy teren (nie wracaj w odwiedzone chunki)
        BlockPos t = feet.offset(h, 4);
        s -= visited.getOrDefault(chunkKey(t), 0) * 0.35;
        s += Util.rng.nextDouble() * 1.2;
        return s;
    }

    private static long chunkKey(BlockPos p) { return ((long) (p.getX() >> 4) << 32) ^ ((p.getZ() >> 4) & 0xffffffffL); }

    // ---------- kopanie / stawianie ----------
    private static void clear() {
        ClientWorld w = Util.mc.world;
        BlockPos feet = Util.mc.player.getBlockPos();
        Util.releaseAll();
        if (++phaseTicks > 400) { ban(); return; }

        for (BlockPos c : cells) {
            BlockState s = w.getBlockState(c);
            if (s.isAir()) continue;
            if (Util.isFluid(s)) {
                if (!Config.autoPlace) { ban(); return; }
                int r = place(c);
                if (r < 0) ban();
                return;
            }
            // plomba na plyny sasiadujace z kopanym blokiem (zeby nas nie zalalo)
            for (Direction d : Direction.values()) {
                BlockPos nb = c.offset(d);
                if (cells.contains(nb) || nb.equals(feet) || nb.equals(feet.up())) continue;
                if (Util.isFluid(w.getBlockState(nb))) {
                    if (!Config.autoPlace) { ban(); return; }
                    int r = place(nb);
                    if (r < 0) ban();
                    return;
                }
            }
            mine(c, s);
            return;
        }
        // wszystko wykopane - sprawdz podloge docelowa
        BlockPos floor = dest.down();
        BlockState fs = w.getBlockState(floor);
        if (Util.isFluid(fs) || (fs.isAir() && Config.autoPlace)) {
            if (!Config.autoPlace) { ban(); return; }
            int r = place(floor);
            if (r < 0) ban();
            return;
        }
        ph = Ph.MOVE; phaseTicks = 0;
        delay = Config.humanize ? Util.rng.nextInt(3) : 0;
    }

    private static void mine(BlockPos c, BlockState s) {
        ClientPlayerEntity p = Util.mc.player;
        Util.selectSlot(Util.bestToolSlot(s));
        Vec3d center = Vec3d.ofCenter(c);
        Vec3d jitter = Config.humanize ? new Vec3d((Util.rng.nextDouble() - 0.5) * 0.3, (Util.rng.nextDouble() - 0.5) * 0.3, (Util.rng.nextDouble() - 0.5) * 0.3) : Vec3d.ZERO;
        Look.aim(center.add(jitter));
        HitResult hr = Util.mc.crosshairTarget;
        boolean onTarget = hr instanceof BlockHitResult b && b.getBlockPos().equals(c);
        if (!onTarget || !Look.aligned(Config.humanize ? 8f : 90f)) {
            Util.mc.interactionManager.cancelBlockBreaking();
            if (++workTicks > 80) ban();
            return;
        }
        workTicks = 0;
        BlockHitResult b = (BlockHitResult) hr;
        if (Util.mc.interactionManager.updateBlockBreakingProgress(c, b.getSide())) p.swingHand(Hand.MAIN_HAND);
        // po ukonczeniu bloku krotka losowa przerwa
        if (Config.humanize && Util.rng.nextInt(180) == 0) delay = 4 + Util.rng.nextInt(14);
    }

    /** 0 = postawiono, 1 = jeszcze celuje, -1 = nie da sie. */
    private static int place(BlockPos target) {
        ClientWorld w = Util.mc.world;
        int slot = Util.blockSlot();
        if (slot < 0) return -1;
        BlockPos support = null; Direction face = null;
        for (Direction d : Direction.values()) {
            BlockPos sp = target.offset(d);
            BlockState st = w.getBlockState(sp);
            if (!st.isAir() && !Util.isFluid(st) && !st.getCollisionShape(w, sp).isEmpty()) { support = sp; face = d.getOpposite(); break; }
        }
        if (support == null) return -1;
        Util.selectSlot(slot);
        Vec3d pt = Vec3d.ofCenter(support).add(Vec3d.of(face.getVector()).multiply(0.49));
        Look.aim(pt);
        HitResult hr = Util.mc.crosshairTarget;
        if (hr instanceof BlockHitResult b && b.getBlockPos().equals(support) && b.getSide() == face && Look.aligned(Config.humanize ? 6f : 90f)) {
            Util.mc.interactionManager.interactBlock(Util.mc.player, Hand.MAIN_HAND, b);
            Util.mc.player.swingHand(Hand.MAIN_HAND);
            delay = Config.humanize ? 2 + Util.rng.nextInt(3) : 1;
            workTicks = 0;
            return 0;
        }
        if (++workTicks > 60) return -1;
        return 1;
    }

    private static void ban() {
        if (heading != null) banned.put(heading, 60);
        Util.mc.interactionManager.cancelBlockBreaking();
        ph = Ph.CHOOSE; workTicks = 0;
    }

    // ---------- przejscie ----------
    private static void move() {
        ClientPlayerEntity p = Util.mc.player;
        BlockPos feet = p.getBlockPos();
        if (feet.equals(dest)) {
            Util.releaseAll();
            last = heading;
            visited.merge(chunkKey(feet), 1, Integer::sum);
            ph = Ph.CHOOSE;
            return;
        }
        if (++phaseTicks > 60) { ban(); return; }
        Look.aim(new Vec3d(dest.getX() + 0.5, dest.getY() + 1.0, dest.getZ() + 0.5));
        boolean facing = Math.abs(net.minecraft.util.math.MathHelper.wrapDegrees(Look.ty - p.getYaw())) < 30f;
        Util.mc.options.forwardKey.setPressed(facing);
        Util.mc.options.sprintKey.setPressed(false);
    }
}
