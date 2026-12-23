package com.sam.donutjar;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.block.entity.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

public class DonutJarClient implements ClientModInitializer {
    public static final String MOD_ID = "donutjar";
    public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

    public static boolean baseFinder = true;
    public static boolean chunkOverlay = true;
    public static boolean playerEsp = true;
    public static boolean tracers = true;
    public static boolean chestEsp = true;
    public static boolean fly = false;

    public static final List<ChunkHit> hits = new ArrayList<>();
    public static final List<BlockPos> chests = new ArrayList<>();

    private static final int SCAN_RADIUS = 32;
    private static final double ESP_RANGE = 96.0;

    @Override
    public void onInitializeClient() {
        LOG.info("[donutjar] loaded — visual layer up");
        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(this::onWorldRender);
        HudRenderCallback.EVENT.register(this::onHud);
    }

    private void onTick(MinecraftClient mc) {
        if (mc.world == null || mc.player == null) return;
        if (baseFinder || chunkOverlay || chestEsp) scan(mc);
        if (fly) applyFlight(mc);
    }

    private void scan(MinecraftClient mc) {
        hits.clear();
        chests.clear();
        ChunkPos center = mc.player.getChunkPos();
        for (int dx = -SCAN_RADIUS; dx <= SCAN_RADIUS; dx++) {
            for (int dz = -SCAN_RADIUS; dz <= SCAN_RADIUS; dz++) {
                WorldChunk chunk = mc.world.getChunk(center.x + dx, center.z + dz);
                if (chunk == null) continue;
                int containers = 0;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof ChestBlockEntity) { containers += 2; chests.add(be.getPos()); }
                    else if (be instanceof BarrelBlockEntity) { containers += 1; chests.add(be.getPos()); }
                    else if (be instanceof ShulkerBoxBlockEntity) { containers += 3; chests.add(be.getPos()); }
                    else if (be instanceof HopperBlockEntity) { containers += 1; }
                }
                if (containers >= 6) hits.add(new ChunkHit(chunk.getPos().x, chunk.getPos().z, containers * 10));
            }
        }
    }

    public static class ChunkHit {
        public final int x, z, score;
        public ChunkHit(int x, int z, int score) { this.x = x; this.z = z; this.score = score; }
    }

    private void applyFlight(MinecraftClient mc) {
        if (mc.player == null) return;
        mc.player.getAbilities().allowFlying = true;
        mc.player.getAbilities().flying = true;
        mc.player.getAbilities().setFlySpeed(0.05f);
    }

    private void onWorldRender(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) return;
        Vec3d cam = ctx.camera().getPos();
        if (chunkOverlay) renderChunkBoxes(ctx, cam);
        if (playerEsp) renderPlayerBoxes(ctx, cam);
        if (chestEsp) renderChestBoxes(ctx, cam);
        if (tracers) renderTracers(ctx, cam);
        mc.getBufferBuilders().getEntityVertexConsumers().draw();
    }

    private void renderChunkBoxes(WorldRenderContext ctx, Vec3d cam) {
        MatrixStack m = ctx.matrixStack();
        VertexConsumer vc = ctx.consumers().getBuffer(RenderLayer.getLines());
        for (ChunkHit hit : hits) {
            double x1 = hit.x * 16 - cam.x, z1 = hit.z * 16 - cam.z;
            drawLineBox(m, vc, x1, -cam.y, z1, x1 + 16, 64 - cam.y, z1 + 16, 0.2f, 1f, 0.9f, 0.8f);
        }
    }

    private void renderPlayerBoxes(WorldRenderContext ctx, Vec3d cam) {
        MinecraftClient mc = MinecraftClient.getInstance();
        MatrixStack m = ctx.matrixStack();
        VertexConsumer vc = ctx.consumers().getBuffer(RenderLayer.getLines());
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof PlayerEntity) || e == mc.player) continue;
            if (e.getPos().distanceTo(mc.player.getPos()) > ESP_RANGE) continue;
            Box b = e.getBoundingBox().offset(-cam.x, -cam.y, -cam.z);
            drawLineBox(m, vc, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, 1f, 0.2f, 0.2f, 1f);
        }
    }

    private void renderChestBoxes(WorldRenderContext ctx, Vec3d cam) {
        MatrixStack m = ctx.matrixStack();
        VertexConsumer vc = ctx.consumers().getBuffer(RenderLayer.getLines());
        for (BlockPos pos : chests) {
            double x = pos.getX() - cam.x, y = pos.getY() - cam.y, z = pos.getZ() - cam.z;
            drawLineBox(m, vc, x, y, z, x + 1, y + 1, z + 1, 1f, 0.85f, 0.1f, 0.9f);
        }
    }

    private void renderTracers(WorldRenderContext ctx, Vec3d cam) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Vec3d eye = mc.player.getEyePos().subtract(cam);
        MatrixStack m = ctx.matrixStack();
        VertexConsumer vc = ctx.consumers().getBuffer(RenderLayer.getLines());
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof PlayerEntity) || e == mc.player) continue;
            if (e.getPos().distanceTo(mc.player.getPos()) > ESP_RANGE) continue;
            Vec3d t = e.getPos().add(0, e.getHeight() * 0.5, 0).subtract(cam);
            edge(vc, m.peek().getPositionMatrix(),
                    (float) eye.x, (float) eye.y, (float) eye.z,
                    (float) t.x, (float) t.y, (float) t.z, 1f, 1f, 0f, 1f);
        }
    }

    private static void drawLineBox(MatrixStack m, VertexConsumer vc,
                                    double x1, double y1, double z1,
                                    double x2, double y2, double z2,
                                    float r, float g, float b, float a) {
        Matrix4f mat = m.peek().getPositionMatrix();
        edge(vc, mat, x1,y1,z1, x2,y1,z1, r,g,b,a);
        edge(vc, mat, x2,y1,z1, x2,y1,z2, r,g,b,a);
        edge(vc, mat, x2,y1,z2, x1,y1,z2, r,g,b,a);
        edge(vc, mat, x1,y1,z2, x1,y1,z1, r,g,b,a);
        edge(vc, mat, x1,y2,z1, x2,y2,z1, r,g,b,a);
        edge(vc, mat, x2,y2,z1, x2,y2,z2, r,g,b,a);
        edge(vc, mat, x2,y2,z2, x1,y2,z2, r,g,b,a);
        edge(vc, mat, x1,y2,z2, x1,y2,z1, r,g,b,a);
        edge(vc, mat, x1,y1,z1, x1,y2,z1, r,g,b,a);
        edge(vc, mat, x2,y1,z1, x2,y2,z1, r,g,b,a);
        edge(vc, mat, x2,y1,z2, x2,y2,z2, r,g,b,a);
        edge(vc, mat, x1,y1,z2, x1,y2,z2, r,g,b,a);
    }

    private static void edge(VertexConsumer vc, Matrix4f mat,
                             double x1, double y1, double z1,
                             double x2, double y2, double z2,
                             float r, float g, float b, float a) {
        vc.vertex(mat, (float) x1, (float) y1, (float) z1).color(r, g, b, a).normal(0, 1, 0).next();
        vc.vertex(mat, (float) x2, (float) y2, (float) z2).color(r, g, b, a).normal(0, 1, 0).next();
    }

    private void onHud(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        ctx.drawText(mc.textRenderer,
                Text.literal("chunks: " + hits.size() + " | chests: " + chests.size()),
                10, 10, 0x55FF55, true);
    }
}
