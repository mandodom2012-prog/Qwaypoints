package pl.basefinder;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** ESP (skrzynki/shulkery przez sciany) + HUD. */
public final class Esp {
    private Esp() {}

    public static void renderWorld(WorldRenderContext ctx) {
        if (!Config.esp || Scan.storages.isEmpty() || ctx.matrixStack() == null) return;
        Vec3d cam = ctx.camera().getPos();
        Matrix4f m = ctx.matrixStack().peek().getPositionMatrix();

        RenderSystem.disableDepthTest();   // widac przez sciany
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);

        BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        for (Scan.Cluster c : Scan.clusters) {
            boolean base = Scan.isBase(c);
            for (BlockPos p : c.blocks) {
                var be = Util.mc.world.getBlockEntity(p);
                float r, g, b, a;
                if (base) { r = 1f; g = 0.1f; b = 0.1f; a = 0.55f; }
                else if (be instanceof ShulkerBoxBlockEntity) { r = 0.8f; g = 0.3f; b = 1f; a = 0.4f; }
                else if (be instanceof BarrelBlockEntity) { r = 0.7f; g = 0.5f; b = 0.2f; a = 0.4f; }
                else { r = 1f; g = 0.65f; b = 0.1f; a = 0.4f; }
                box(buf, m, p.getX() - cam.x, p.getY() - cam.y, p.getZ() - cam.z, r, g, b, a);
            }
        }
        BuiltBuffer built = buf.endNullable();
        if (built != null) BufferRenderer.drawWithGlobalProgram(built);

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
    }

    private static void box(BufferBuilder b, Matrix4f m, double x, double y, double z, float r, float g, float bl, float a) {
        float x0 = (float) x, y0 = (float) y, z0 = (float) z, x1 = x0 + 1, y1 = y0 + 1, z1 = z0 + 1;
        q(b, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, bl, a); // dol
        q(b, m, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, bl, a); // gora
        q(b, m, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, r, g, bl, a); // polnoc
        q(b, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, bl, a); // poludnie
        q(b, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, bl, a); // zachod
        q(b, m, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, r, g, bl, a); // wschod
    }

    private static void q(BufferBuilder b, Matrix4f m, float ax, float ay, float az, float bx, float by, float bz,
                          float cx, float cy, float cz, float dx, float dy, float dz, float r, float g, float bl, float a) {
        b.vertex(m, ax, ay, az).color(r, g, bl, a);
        b.vertex(m, bx, by, bz).color(r, g, bl, a);
        b.vertex(m, cx, cy, cz).color(r, g, bl, a);
        b.vertex(m, dx, dy, dz).color(r, g, bl, a);
    }

    // ---------------- HUD ----------------
    public static void renderHud(DrawContext ctx, RenderTickCounter tc) {
        var mc = Util.mc;
        if (mc.player == null) return;
        int w = ctx.getScaledWindowWidth();

        if (Bot.running || Bot.state == Bot.State.FOUND) {
            int best = Scan.best == null ? 0 : Scan.best.blocks.size();
            ctx.drawTextWithShadow(mc.textRenderer, "BaseFinder: " + Bot.state + "  | kontenery: " + Scan.storages.size() + "  | najwiekszy klaster: " + best, 6, 6, 0xFFFFFF);
        }
        if (!Bot.foundText.isEmpty()) {   // napis zostaje po wylaczeniu bota, az go zamkniesz lub wlaczysz ponownie
            String t = Bot.foundText;
            ctx.getMatrices().push();
            ctx.getMatrices().scale(2f, 2f, 1f);
            int tw = mc.textRenderer.getWidth(t);
            boolean blink = (System.currentTimeMillis() / 400) % 2 == 0;
            ctx.drawTextWithShadow(mc.textRenderer, t, (int) ((w / 2f) / 2f - tw / 2f), 30, blink ? 0xFF3030 : 0xFFFF55);
            ctx.getMatrices().pop();
        }
    }
}
