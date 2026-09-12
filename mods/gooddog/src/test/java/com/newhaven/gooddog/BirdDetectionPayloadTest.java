package com.newhaven.gooddog;

import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.common.minimap.waypoints.WaypointSet;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.WaypointPurpose;
import static org.junit.jupiter.api.Assertions.*;

class BirdDetectionPayloadTest {
    private static final ResourceLocation OVERWORLD = ResourceLocation.parse("minecraft:overworld");
    private static final ResourceLocation NETHER = ResourceLocation.parse("minecraft:the_nether");

    private BirdDetectionPayload packet(UUID bird, ResourceLocation dimension) {
        var original = new BirdDetectionPayload(bird, dimension, 12, 70, -8, 2, 200);
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            BirdDetectionPayload.STREAM_CODEC.encode(buffer, original);
            var decoded = BirdDetectionPayload.STREAM_CODEC.decode(buffer);
            assertEquals(original, decoded);
            assertFalse(buffer.isReadable());
            return decoded;
        } finally {
            buffer.release();
        }
    }

    @Test void decodedPacketsOwnExactObjectsAndRespectBirdAndDimension() {
        var state = new BirdMinimapMarkers();
        var set = new WaypointSet("Default");
        var user = new Waypoint(12, 70, -8, "Bird!", "!", WaypointColor.RED,
                WaypointPurpose.NORMAL, true, true);
        set.getList().add(user);
        state.context(new Object(), OVERWORLD, set);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        state.detect(packet(a, OVERWORLD), 0);
        var first = set.getList().get(1);
        assertTrue(first.isTemporary());
        assertTrue(first.isYIncluded());
        assertTrue(first.isThirdParty());
        state.detect(packet(b, OVERWORLD), 0);
        state.detect(packet(a, OVERWORLD), 0);
        assertFalse(set.getList().contains(first));
        assertEquals(3, set.getList().size());
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            var clear = new BirdDetectionClearPayload(a, OVERWORLD);
            BirdDetectionClearPayload.STREAM_CODEC.encode(buffer, clear);
            var decoded = BirdDetectionClearPayload.STREAM_CODEC.decode(buffer);
            assertEquals(clear, decoded);
            state.clear(decoded);
        } finally { buffer.release(); }
        assertEquals(2, set.getList().size()); // b plus user's identically named temporary point
        state.clear(new BirdDetectionClearPayload(b, NETHER));
        assertEquals(2, set.getList().size());
        state.expire(10_000_000_000L);
        assertEquals(java.util.List.of(user), set.getList());
    }

    @Test void switchingSetWorldAndDisconnectRemoveFromExactPreviousSet() {
        var state = new BirdMinimapMarkers();
        var first = new WaypointSet("Default");
        var second = new WaypointSet("Default");
        Object world = new Object();
        UUID bird = UUID.randomUUID();
        state.context(world, OVERWORLD, first);
        state.detect(packet(bird, OVERWORLD), 0);
        state.context(world, OVERWORLD, second);
        assertTrue(first.getList().isEmpty());
        state.detect(packet(bird, OVERWORLD), 0);
        state.context(new Object(), NETHER, second);
        assertTrue(second.getList().isEmpty());
        state.detect(packet(bird, OVERWORLD), 0);
        assertTrue(second.getList().isEmpty());
        state.detect(packet(bird, NETHER), 0);
        state.clear(new BirdDetectionClearPayload(bird, OVERWORLD));
        assertEquals(1, second.getList().size());
        state.context(null, null, null);
        assertTrue(second.getList().isEmpty());
    }

    @Test void malformedOrExcessSourcesStayBounded() {
        var state = new BirdMinimapMarkers();
        var set = new WaypointSet("Default");
        state.context(new Object(), OVERWORLD, set);
        for (int i = 0; i < 50; i++) state.detect(packet(UUID.randomUUID(), OVERWORLD), 0);
        assertEquals(BirdMinimapMarkers.MAX_MARKERS, set.getList().size());
        state.expire(10_000_000_000L);
        assertTrue(set.getList().isEmpty());
        UUID bird = UUID.randomUUID();
        state.detect(new BirdDetectionPayload(bird, OVERWORLD, 0, 0, 0, 1, 0), 0);
        assertTrue(set.getList().isEmpty());
        state.detect(new BirdDetectionPayload(bird, OVERWORLD, 0, 0, 0, 1, Integer.MAX_VALUE), 0);
        state.expire(120_000_000_000L);
        assertTrue(set.getList().isEmpty(), "server cannot request an unbounded lifetime");
    }
}
