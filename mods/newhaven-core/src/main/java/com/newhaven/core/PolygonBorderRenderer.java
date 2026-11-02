package com.newhaven.core;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** Client rendering for the server-synchronized polygon, styled like the vanilla world border. */
public final class PolygonBorderRenderer {
    private static final ResourceLocation FORCEFIELD = ResourceLocation.withDefaultNamespace("textures/misc/forcefield.png");
    private static volatile ResourceLocation dimension;
    private static volatile List<PolygonBorder.Point> vertices = List.of();

    private PolygonBorderRenderer() {
    }

    static void receive(PolygonBorderPayload payload) {
        dimension = payload.dimension();
        vertices = payload.vertices();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        dimension = null;
        vertices = List.of();
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || !minecraft.level.dimension().location().equals(dimension)) return;
        List<PolygonBorder.Point> points = vertices;
        if (points.size() < 3) return;

        Camera camera = event.getCamera();
        Vec3 cameraPos = camera.getPosition();
        double range = minecraft.options.getEffectiveRenderDistance() * 16.0;
        double nearest = distanceToBoundary(points, cameraPos.x, cameraPos.z);
        if (nearest >= range) return;

        double alpha = Mth.clamp(Math.pow(1.0 - nearest / range, 4.0), 0.0, 1.0);
        double depth = minecraft.gameRenderer.getDepthFar();
        float scroll = (float)(Util.getMillis() % 3000L) / 3000.0F;
        float vBottom = (float)(-Mth.frac(cameraPos.y * 0.5)) + (float)depth;
        float vTop = (float)(-Mth.frac(cameraPos.y * 0.5));

        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        RenderSystem.setShaderTexture(0, FORCEFIELD);
        RenderSystem.depthMask(Minecraft.useShaderTransparency());
        RenderSystem.setShaderColor(0.125F, 0.627F, 1.0F, (float)alpha);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.polygonOffset(-3.0F, -3.0F);
        RenderSystem.enablePolygonOffset();
        RenderSystem.disableCull();

        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        for (int i = 0; i < points.size(); i++) {
            appendEdge(builder, points.get(i), points.get((i + 1) % points.size()), cameraPos, range,
                    depth, scroll, vBottom, vTop);
        }
        MeshData mesh = builder.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);

        RenderSystem.enableCull();
        RenderSystem.polygonOffset(0.0F, 0.0F);
        RenderSystem.disablePolygonOffset();
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.depthMask(true);
    }

    private static void appendEdge(BufferBuilder builder, PolygonBorder.Point a, PolygonBorder.Point b,
                                   Vec3 camera, double range, double depth, float scroll,
                                   float vBottom, float vTop) {
        double[] clipped = clipToSquare(a, b, camera.x - range, camera.x + range,
                camera.z - range, camera.z + range);
        if (clipped == null) return;
        double dx = b.x() - a.x();
        double dz = b.z() - a.z();
        double edgeLength = Math.hypot(dx, dz);
        double startDistance = edgeLength * clipped[0];
        double visibleLength = edgeLength * (clipped[1] - clipped[0]);
        int pieces = Math.max(1, (int)Math.ceil(visibleLength));
        for (int piece = 0; piece < pieces; piece++) {
            double t0 = clipped[0] + (clipped[1] - clipped[0]) * piece / pieces;
            double t1 = clipped[0] + (clipped[1] - clipped[0]) * (piece + 1) / pieces;
            float x0 = (float)(a.x() + dx * t0 - camera.x);
            float z0 = (float)(a.z() + dz * t0 - camera.z);
            float x1 = (float)(a.x() + dx * t1 - camera.x);
            float z1 = (float)(a.z() + dz * t1 - camera.z);
            float u0 = scroll + (float)((startDistance + visibleLength * piece / pieces) * 0.5);
            float u1 = scroll + (float)((startDistance + visibleLength * (piece + 1) / pieces) * 0.5);
            builder.addVertex(x0, (float)-depth, z0).setUv(u0, scroll + vBottom);
            builder.addVertex(x1, (float)-depth, z1).setUv(u1, scroll + vBottom);
            builder.addVertex(x1, (float)depth, z1).setUv(u1, scroll + vTop);
            builder.addVertex(x0, (float)depth, z0).setUv(u0, scroll + vTop);
        }
    }

    private static double distanceToBoundary(List<PolygonBorder.Point> points, double x, double z) {
        double nearest = Double.POSITIVE_INFINITY;
        for (int i = 0; i < points.size(); i++) {
            PolygonBorder.Point a = points.get(i);
            PolygonBorder.Point b = points.get((i + 1) % points.size());
            double dx = b.x() - a.x();
            double dz = b.z() - a.z();
            double t = Mth.clamp(((x - a.x()) * dx + (z - a.z()) * dz) / (dx * dx + dz * dz), 0.0, 1.0);
            nearest = Math.min(nearest, Math.hypot(x - (a.x() + dx * t), z - (a.z() + dz * t)));
        }
        return nearest;
    }

    /** Liang-Barsky clipping; returns the visible interval along a->b. */
    private static double[] clipToSquare(PolygonBorder.Point a, PolygonBorder.Point b,
                                         double minX, double maxX, double minZ, double maxZ) {
        double dx = b.x() - a.x();
        double dz = b.z() - a.z();
        double[] interval = {0.0, 1.0};
        if (!clip(-dx, a.x() - minX, interval) || !clip(dx, maxX - a.x(), interval)
                || !clip(-dz, a.z() - minZ, interval) || !clip(dz, maxZ - a.z(), interval)) return null;
        return interval;
    }

    private static boolean clip(double p, double q, double[] interval) {
        if (p == 0.0) return q >= 0.0;
        double r = q / p;
        if (p < 0.0) interval[0] = Math.max(interval[0], r);
        else interval[1] = Math.min(interval[1], r);
        return interval[0] <= interval[1];
    }
}
