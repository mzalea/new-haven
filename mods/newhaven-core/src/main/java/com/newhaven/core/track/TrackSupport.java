package com.newhaven.core.track;

import com.newhaven.core.mixin.create.PlacementInfoAccessor;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.ITrackBlock;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.createmod.catnip.math.VecHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;

/** Read-only validation of Create 6.0.10's complete proposed track footprint. */
public final class TrackSupport {
    private TrackSupport() {}

    public static boolean supportsBlock(Level level, BlockPos trackPos) {
        return supportsTop(level, trackPos.below());
    }

    public static boolean supportsPlan(Level level, PlacementInfoAccessor info) {
        Set<BlockPos> checked = new HashSet<>();
        BezierConnection curve = info.newhaven$curve();
        for (boolean first : new boolean[] {true, false}) {
            BlockPos start = first ? info.newhaven$pos1() : info.newhaven$pos2();
            Vec3 axis = first ? info.newhaven$axis1() : info.newhaven$axis2();
            int extent = first ? info.newhaven$extent1() : info.newhaven$extent2();
            for (int i = 0; i < extent + (curve == null ? 0 : 1); i++) {
                BlockPos pos = start.offset(BlockPos.containing(axis.scale(i)));
                if (checked.add(pos) && !supportsBlock(level, pos)) {
                    return false;
                }
            }
        }
        if (curve == null) {
            return true;
        }
        // rasterise() prunes some centreline columns for rendering fake tracks. Support cannot
        // use that thinned footprint: visit every column crossed by every curve segment instead.
        for (var entry : curveDeck(curve).entrySet()) {
            double deckY = entry.getValue();
            int floor = Mth.floor(deckY);
            BlockPos deck = new BlockPos(entry.getKey().getX(), floor, entry.getKey().getZ());
            if (!supportsTop(level, deck)
                    && !(deckY - floor >= 0.5 && supportsBottomSlab(level, deck.above()))) {
                return false;
            }
        }
        return true;
    }

    private static Map<BlockPos, Double> curveDeck(BezierConnection curve) {
        Map<BlockPos, Double> columns = new HashMap<>();
        Vec3 previous = deckPoint(curve, 0);
        for (int i = 1; i <= curve.getSegmentCount(); i++) {
            Vec3 next = deckPoint(curve, curve.getSegmentT(i));
            visitColumns(previous, next, columns);
            previous = next;
        }
        return columns;
    }

    private static Vec3 deckPoint(BezierConnection curve, float t) {
        // Same deck offset and interpolated face normal as TrackPaver.paveCurve. getNormal()
        // returns the lateral rail normal, so use the connection's face normals explicitly.
        Vec3 face = curve.normals.getFirst().equals(curve.normals.getSecond())
                ? curve.normals.getFirst() : VecHelper.slerp(t, curve.normals.getFirst(), curve.normals.getSecond());
        return curve.getPosition(t).add(0, 3.0 / 16, 0).add(face.scale(-1.125));
    }

    private static void visitColumns(Vec3 from, Vec3 to, Map<BlockPos, Double> columns) {
        // Split the segment at *every* X/Z grid crossing, rather than sampling endpoints or
        // skipping short diagonal corner crossings. Within each interval the column is constant.
        Set<Double> cuts = new TreeSet<>();
        cuts.add(0.0);
        cuts.add(1.0);
        crossings(from.x, to.x, cuts);
        crossings(from.z, to.z, cuts);
        double previous = 0;
        for (double cut : cuts) {
            if (cut > previous) {
                Vec3 middle = from.lerp(to, (previous + cut) / 2);
                double minY = Math.min(Mth.lerp(previous, from.y, to.y), Mth.lerp(cut, from.y, to.y));
                BlockPos key = new BlockPos(Mth.floor(middle.x), 0, Mth.floor(middle.z));
                columns.merge(key, minY, Math::min);
            }
            previous = cut;
        }
    }

    private static void crossings(double from, double to, Set<Double> cuts) {
        if (from == to) {
            return;
        }
        for (int grid = Mth.floor(Math.min(from, to)) + 1; grid < Math.max(from, to); grid++) {
            cuts.add((grid - from) / (to - from));
        }
    }

    private static boolean supportsTop(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        // CENTER uses getBlockSupportShape: Create girders explicitly add an eight-voxel pole.
        // Waterlogged real supports work; air, liquids, replaceable foliage and rails do not.
        return !state.canBeReplaced() && !(state.getBlock() instanceof ITrackBlock)
                && state.isFaceSturdy(level, pos, Direction.UP, SupportType.CENTER);
    }

    private static boolean supportsBottomSlab(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof SlabBlock && state.getValue(SlabBlock.TYPE) == SlabType.BOTTOM
                && !state.getCollisionShape(level, pos).isEmpty();
    }
}
