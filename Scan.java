package pl.basefinder;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.enums.ChestType;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.WorldChunk;

import java.util.*;

/** Skanuje zaladowane chunki w poszukiwaniu skrzynek/beczek/shulkerow i grupuje je w "miejsca". */
public final class Scan {
    public static final class Cluster {
        public final List<BlockPos> blocks = new ArrayList<>();
        public BlockPos center;
        public int shulkers;
    }

    public static List<BlockPos> storages = new ArrayList<>();
    public static List<Cluster> clusters = new ArrayList<>();
    public static Cluster best = null;

    private Scan() {}

    public static void run() {
        ClientWorld w = Util.mc.world;
        if (w == null || Util.mc.player == null) return;
        int vd = Util.mc.options.getClampedViewDistance();
        int pcx = Util.mc.player.getBlockX() >> 4, pcz = Util.mc.player.getBlockZ() >> 4;
        List<BlockPos> found = new ArrayList<>();
        for (int cx = pcx - vd; cx <= pcx + vd; cx++) {
            for (int cz = pcz - vd; cz <= pcz + vd; cz++) {
                WorldChunk c = w.getChunkManager().getWorldChunk(cx, cz);
                if (c == null) continue;
                for (Map.Entry<BlockPos, BlockEntity> e : c.getBlockEntities().entrySet()) {
                    if (!Util.isStorage(e.getValue())) continue;
                    BlockPos pos = e.getKey();
                    if (Config.countDoubleOnce) {
                        BlockState st = w.getBlockState(pos);
                        if (st.getBlock() instanceof ChestBlock && st.contains(ChestBlock.CHEST_TYPE)
                                && st.get(ChestBlock.CHEST_TYPE) == ChestType.RIGHT) continue;
                    }
                    found.add(pos.toImmutable());
                }
            }
        }
        storages = found;
        clusters = buildClusters(found);
        best = null;
        for (Cluster c : clusters) if (best == null || c.blocks.size() > best.blocks.size()) best = c;
    }

    private static List<Cluster> buildClusters(List<BlockPos> list) {
        List<Cluster> out = new ArrayList<>();
        boolean[] used = new boolean[list.size()];
        double r2 = (double) Config.clusterRadius * Config.clusterRadius;
        for (int i = 0; i < list.size(); i++) {
            if (used[i]) continue;
            Cluster c = new Cluster();
            Deque<Integer> q = new ArrayDeque<>();
            q.add(i); used[i] = true;
            while (!q.isEmpty()) {
                int a = q.poll();
                c.blocks.add(list.get(a));
                for (int b = 0; b < list.size(); b++) {
                    if (!used[b] && list.get(a).getSquaredDistance(list.get(b)) <= r2) { used[b] = true; q.add(b); }
                }
            }
            long sx = 0, sy = 0, sz = 0;
            for (BlockPos p : c.blocks) {
                sx += p.getX(); sy += p.getY(); sz += p.getZ();
                if (Util.mc.world.getBlockEntity(p) instanceof net.minecraft.block.entity.ShulkerBoxBlockEntity) c.shulkers++;
            }
            int n = c.blocks.size();
            c.center = new BlockPos((int) (sx / n), (int) (sy / n), (int) (sz / n));
            out.add(c);
        }
        return out;
    }

    public static boolean isBase(Cluster c) {
        return c.shulkers >= 1 || c.blocks.size() >= Config.minChests;
    }

    /** Zwraca klaster spelniajacy warunek bazy (>= minChests, poza strefa spawnu) albo null. */
    public static Cluster findBase(BlockPos spawnPos) {
        Cluster res = null;
        for (Cluster c : clusters) {
            // wystarczy 1 shulker ALBO min. liczba skrzynek/kontenerow w jednym miejscu
            if (!isBase(c)) continue;
            if (spawnPos != null) {
                double dx = c.center.getX() - spawnPos.getX(), dz = c.center.getZ() - spawnPos.getZ();
                if (Math.sqrt(dx * dx + dz * dz) < Config.spawnIgnore) continue;
            }
            if (res == null || c.blocks.size() > res.blocks.size()) res = c;
        }
        return res;
    }
}
