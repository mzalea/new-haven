package com.newhaven.core;

import java.util.ArrayList;
import java.util.List;

/** Immutable simple polygon whose vertices are expressed in block coordinates. */
public final class PolygonBorder {
    private static final double EPSILON_BLOCKS = 0.25;

    public record Point(double x, double z) {
    }

    private final List<Point> vertices;

    private PolygonBorder(List<Point> vertices) {
        this.vertices = List.copyOf(vertices);
    }

    public static PolygonBorder parse(List<? extends String> encoded) {
        if (encoded.isEmpty()) return null;
        if (encoded.size() > 256) throw new IllegalArgumentException("at most 256 polygon points are supported");
        if (encoded.size() < 3) {
            throw new IllegalArgumentException("a polygon border needs at least three points");
        }

        List<Point> points = new ArrayList<>(encoded.size());
        for (String value : encoded) {
            String[] parts = value.split(",", -1);
            if (parts.length != 2) throw new IllegalArgumentException("point must be x,z: " + value);
            double blockX = Double.parseDouble(parts[0].trim());
            double blockZ = Double.parseDouble(parts[1].trim());
            if (!Double.isFinite(blockX) || !Double.isFinite(blockZ)) {
                throw new IllegalArgumentException("point must contain finite coordinates: " + value);
            }
            points.add(new Point(blockX, blockZ));
        }
        if (points.getFirst().equals(points.getLast())) {
            throw new IllegalArgumentException("do not repeat the first point; the loop closes automatically");
        }
        if (points.stream().distinct().count() != points.size()) {
            throw new IllegalArgumentException("polygon border contains a duplicate point");
        }
        validateEdges(points);
        return new PolygonBorder(points);
    }

    public List<Point> vertices() {
        return vertices;
    }

    public boolean contains(double blockX, double blockZ) {
        boolean inside = false;
        for (int i = 0, j = vertices.size() - 1; i < vertices.size(); j = i++) {
            Point a = vertices.get(j);
            Point b = vertices.get(i);
            if (onSegment(a, b, new Point(blockX, blockZ))) return true;
            boolean crosses = (a.z > blockZ) != (b.z > blockZ)
                    && blockX < (b.x - a.x) * (blockZ - a.z) / (b.z - a.z) + a.x;
            if (crosses) inside = !inside;
        }
        return inside;
    }

    public boolean containsRectangle(double minX, double minZ, double maxX, double maxZ) {
        if (!contains(minX, minZ) || !contains(minX, maxZ)
                || !contains(maxX, minZ) || !contains(maxX, maxZ)) return false;
        // A concave notch can enter a rectangle even when all four corners are inside.
        for (int i = 0; i < vertices.size(); i++) {
            Point a = vertices.get(i), b = vertices.get((i + 1) % vertices.size());
            double low = 0, high = 1;
            double[] starts = {a.x, a.z}, steps = {b.x - a.x, b.z - a.z};
            double[] mins = {minX, minZ}, maxs = {maxX, maxZ};
            boolean intersects = true;
            for (int dim = 0; dim < 2; dim++) {
                if (steps[dim] == 0) {
                    if (starts[dim] <= mins[dim] || starts[dim] >= maxs[dim]) intersects = false;
                } else {
                    double t0 = (mins[dim] - starts[dim]) / steps[dim];
                    double t1 = (maxs[dim] - starts[dim]) / steps[dim];
                    low = Math.max(low, Math.min(t0, t1));
                    high = Math.min(high, Math.max(t0, t1));
                }
            }
            if (intersects && low < high) return false;
        }
        return true;
    }

    /** Returns the same point when inside, otherwise the closest point nudged just inside an edge. */
    public Point clamp(double blockX, double blockZ) {
        return clamp(blockX, blockZ, EPSILON_BLOCKS);
    }

    public Point clamp(double blockX, double blockZ, double minimumInset) {
        if (contains(blockX, blockZ)) return new Point(blockX, blockZ);

        Point wanted = new Point(blockX, blockZ);
        Point closest = null;
        double closestDistance = Double.POSITIVE_INFINITY;
        for (int i = 0; i < vertices.size(); i++) {
            Point a = vertices.get(i);
            Point b = vertices.get((i + 1) % vertices.size());
            Point projected = project(wanted, a, b);
            double distance = distanceSquared(wanted, projected);
            if (distance < closestDistance) {
                closestDistance = distance;
                closest = projected;
            }
        }

        // Either normal can face inward depending on vertex winding. Test both rather than imposing winding.
        for (double amount : new double[]{minimumInset, Math.max(minimumInset, 1.0), Math.max(minimumInset, 4.0), 0.01, 0.00001}) {
            for (int i = 0; i < vertices.size(); i++) {
                Point a = vertices.get(i);
                Point b = vertices.get((i + 1) % vertices.size());
                Point projected = project(closest, a, b);
                if (distanceSquared(projected, closest) > 1.0e-8) continue;
                double dx = b.x - a.x;
                double dz = b.z - a.z;
                double length = Math.hypot(dx, dz);
                if (length == 0.0) continue;
                Point left = new Point(closest.x - dz / length * amount, closest.z + dx / length * amount);
                if (contains(left.x, left.z)) return left;
                Point right = new Point(closest.x + dz / length * amount, closest.z - dx / length * amount);
                if (contains(right.x, right.z)) return right;
            }
        }
        throw new IllegalStateException("could not find an interior point next to polygon boundary");
    }

    private static void validateEdges(List<Point> points) {
        int count = points.size();
        double twiceArea = 0.0;
        for (int i = 0; i < count; i++) {
            Point a = points.get(i);
            Point b = points.get((i + 1) % count);
            if (a.equals(b)) throw new IllegalArgumentException("polygon border contains a zero-length edge");
            // Translate before multiplying: tiny polygons far from 0,0 otherwise lose their area
            // through cancellation (the products can be ~10^14 near Minecraft's world limits).
            Point origin = points.getFirst();
            twiceArea += (a.x - origin.x) * (b.z - origin.z) - (b.x - origin.x) * (a.z - origin.z);
            for (int j = i + 1; j < count; j++) {
                if (j == i || j == (i + 1) % count || (j + 1) % count == i) continue;
                Point c = points.get(j);
                Point d = points.get((j + 1) % count);
                if (segmentsIntersect(a, b, c, d)) {
                    throw new IllegalArgumentException("polygon border edges intersect");
                }
            }
        }
        if (Math.abs(twiceArea) < 1.0e-9) throw new IllegalArgumentException("polygon border has zero area");
    }

    private static boolean segmentsIntersect(Point a, Point b, Point c, Point d) {
        double abC = cross(a, b, c);
        double abD = cross(a, b, d);
        double cdA = cross(c, d, a);
        double cdB = cross(c, d, b);
        if (((abC > 0 && abD < 0) || (abC < 0 && abD > 0))
                && ((cdA > 0 && cdB < 0) || (cdA < 0 && cdB > 0))) return true;
        return (abC == 0 && onSegment(a, b, c)) || (abD == 0 && onSegment(a, b, d))
                || (cdA == 0 && onSegment(c, d, a)) || (cdB == 0 && onSegment(c, d, b));
    }

    private static double cross(Point a, Point b, Point p) {
        return (b.x - a.x) * (p.z - a.z) - (b.z - a.z) * (p.x - a.x);
    }

    private static boolean onSegment(Point a, Point b, Point p) {
        if (Math.abs(cross(a, b, p)) > 1.0e-7) return false;
        return p.x >= Math.min(a.x, b.x) && p.x <= Math.max(a.x, b.x)
                && p.z >= Math.min(a.z, b.z) && p.z <= Math.max(a.z, b.z);
    }

    private static Point project(Point p, Point a, Point b) {
        double dx = b.x - a.x;
        double dz = b.z - a.z;
        double lengthSquared = dx * dx + dz * dz;
        double t = Math.max(0.0, Math.min(1.0, ((p.x - a.x) * dx + (p.z - a.z) * dz) / lengthSquared));
        return new Point(a.x + t * dx, a.z + t * dz);
    }

    private static double distanceSquared(Point a, Point b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return dx * dx + dz * dz;
    }
}
