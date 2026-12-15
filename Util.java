package pl.basefinder;

import net.minecraft.block.*;
import net.minecraft.block.entity.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.Random;
import java.util.Set;

public final class Util {
    public static final MinecraftClient mc = MinecraftClient.getInstance();
    public static final Random rng = new Random();

    private static final Set<Block> PLACEABLE = Set.of(Blocks.COBBLESTONE, Blocks.COBBLED_DEEPSLATE, Blocks.DEEPSLATE,
            Blocks.STONE, Blocks.DIRT, Blocks.NETHERRACK, Blocks.ANDESITE, Blocks.DIORITE, Blocks.GRANITE, Blocks.TUFF,
            Blocks.BLACKSTONE, Blocks.COBBLED_DEEPSLATE);

    private Util() {}

    public static boolean isLava(BlockState s) { return s.getFluidState().isIn(FluidTags.LAVA); }
    public static boolean isWater(BlockState s) { return s.getFluidState().isIn(FluidTags.WATER); }
    public static boolean isFluid(BlockState s) { return !s.getFluidState().isEmpty(); }

    public static boolean loaded(World w, BlockPos p) {
        return w.getChunkManager().isChunkLoaded(p.getX() >> 4, p.getZ() >> 4);
    }

    /** Czy mozna tu wejsc cialem (brak kolizji, brak lawy/wody/ognia). */
    public static boolean passable(World w, BlockPos p) {
        if (!loaded(w, p)) return false;
        BlockState s = w.getBlockState(p);
        if (isFluid(s)) return false;
        if (s.isOf(Blocks.FIRE) || s.isOf(Blocks.SOUL_FIRE) || s.isOf(Blocks.CAMPFIRE) || s.isOf(Blocks.SWEET_BERRY_BUSH)
                || s.isOf(Blocks.COBWEB) || s.isOf(Blocks.POWDER_SNOW)) return false;
        return s.getCollisionShape(w, p).isEmpty();
    }

    public static boolean solidFloor(World w, BlockPos p) {
        if (!loaded(w, p)) return false;
        BlockState s = w.getBlockState(p);
        if (s.isOf(Blocks.MAGMA_BLOCK) || s.isOf(Blocks.CACTUS) || s.isOf(Blocks.SOUL_SAND) || s.isOf(Blocks.HONEY_BLOCK)) return false;
        return !s.getCollisionShape(w, p).isEmpty();
    }

    public static boolean canStand(World w, BlockPos p) {
        return passable(w, p) && passable(w, p.up()) && solidFloor(w, p.down());
    }

    public static boolean isStorage(BlockEntity be) {
        return be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity || be instanceof ShulkerBoxBlockEntity;
    }

    // ---- klawisze ----
    public static void releaseAll() {
        var o = mc.options;
        o.forwardKey.setPressed(false);
        o.backKey.setPressed(false);
        o.leftKey.setPressed(false);
        o.rightKey.setPressed(false);
        o.jumpKey.setPressed(false);
        o.sprintKey.setPressed(false);
        o.sneakKey.setPressed(false);
        o.attackKey.setPressed(false);
        o.useKey.setPressed(false);
    }

    // ---- ekwipunek ----
    public static void selectSlot(int slot) {
        if (mc.player != null && slot >= 0 && slot < 9) mc.player.getInventory().selectedSlot = slot;
    }

    public static int bestToolSlot(BlockState s) {
        ClientPlayerEntity p = mc.player;
        int best = p.getInventory().selectedSlot;
        float bs = p.getInventory().getStack(best).getMiningSpeedMultiplier(s);
        for (int i = 0; i < 9; i++) {
            float sp = p.getInventory().getStack(i).getMiningSpeedMultiplier(s);
            if (sp > bs + 0.01f) { bs = sp; best = i; }
        }
        return best;
    }

    /** Slot hotbary z blokiem do stawiania (kamien, ziemia itp.), -1 gdy brak. */
    public static int blockSlot() {
        PlayerInventory inv = mc.player.getInventory();
        for (int i = 0; i < 9; i++) {
            ItemStack st = inv.getStack(i);
            if (!st.isEmpty() && st.getItem() instanceof BlockItem bi && PLACEABLE.contains(bi.getBlock())) return i;
        }
        return -1;
    }
}
