package cn.academy.biohum;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 3D Oriented Bounding Box (OBB) swept volumetric collision utility (inspired by SpellEngine 1.21.1).
 * Ensures grand beams, wide sword waves, iron-sand whips, and Saten's home-run bat deflection
 * match their rendered 3D geometry accurately ("what you see is what hits").
 */
public final class ObbSweep {
    public record Box3D(Vec3 center, Vec3 forward, Vec3 right, Vec3 up,
                        double halfForward, double halfRight, double halfUp) {

        public static Box3D alongSegment(Vec3 start, Vec3 end, double halfWidth, double halfHeight) {
            Vec3 delta = end.subtract(start);
            double len = delta.length();
            Vec3 fwd = len < 1e-5 ? new Vec3(0, 0, 1) : delta.scale(1.0 / len);
            Vec3 r = fwd.cross(new Vec3(0, 1, 0));
            if (r.lengthSqr() < 1e-5) r = new Vec3(1, 0, 0);
            else r = r.normalize();
            Vec3 u = r.cross(fwd).normalize();
            return new Box3D(start.lerp(end, 0.5), fwd, r, u, len * 0.5 + halfWidth * 0.35, halfWidth, halfHeight);
        }

        public static Box3D frontArc(Vec3 origin, float yawDeg, double reach, double halfWidth, double halfHeight) {
            Vec3 fwd = Vec3.directionFromRotation(0, yawDeg).normalize();
            Vec3 r = new Vec3(-fwd.z, 0, fwd.x).normalize();
            Vec3 u = new Vec3(0, 1, 0);
            return new Box3D(origin.add(fwd.scale(reach * 0.5)), fwd, r, u, reach * 0.5, halfWidth, halfHeight);
        }

        public AABB enclosingAabb() {
            double ex = Math.abs(forward.x) * halfForward + Math.abs(right.x) * halfRight + Math.abs(up.x) * halfUp;
            double ey = Math.abs(forward.y) * halfForward + Math.abs(right.y) * halfRight + Math.abs(up.y) * halfUp;
            double ez = Math.abs(forward.z) * halfForward + Math.abs(right.z) * halfRight + Math.abs(up.z) * halfUp;
            return new AABB(center.x - ex, center.y - ey, center.z - ez,
                    center.x + ex, center.y + ey, center.z + ez);
        }

        /** Separating Axis Theorem (SAT) test between this 3D OBB and a world-space AABB. */
        public boolean intersects(AABB aabb) {
            Vec3 ac = aabb.getCenter();
            double ax = aabb.getXsize() * 0.5;
            double ay = aabb.getYsize() * 0.5;
            double az = aabb.getZsize() * 0.5;
            Vec3 t = ac.subtract(center);

            // 1. World axes X, Y, Z
            if (Math.abs(t.x) > ax + Math.abs(forward.x) * halfForward + Math.abs(right.x) * halfRight + Math.abs(up.x) * halfUp) return false;
            if (Math.abs(t.y) > ay + Math.abs(forward.y) * halfForward + Math.abs(right.y) * halfRight + Math.abs(up.y) * halfUp) return false;
            if (Math.abs(t.z) > az + Math.abs(forward.z) * halfForward + Math.abs(right.z) * halfRight + Math.abs(up.z) * halfUp) return false;

            // 2. OBB local axes forward, right, up
            if ( separatedOnAxis(t, forward, halfForward, ax, ay, az) ) return false;
            if ( separatedOnAxis(t, right, halfRight, ax, ay, az) ) return false;
            if ( separatedOnAxis(t, up, halfUp, ax, ay, az) ) return false;

            // 3. 9 Cross-product axes (OBB basis x World basis)
            Vec3[] obbAxes = {forward, right, up};
            Vec3[] worldAxes = {new Vec3(1, 0, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1)};
            for (Vec3 oa : obbAxes) {
                for (Vec3 wa : worldAxes) {
                    Vec3 cross = oa.cross(wa);
                    double lenSq = cross.lengthSqr();
                    if (lenSq < 1e-7) continue;
                    Vec3 axis = cross.scale(1.0 / Math.sqrt(lenSq));
                    double rObb = Math.abs(forward.dot(axis)) * halfForward
                            + Math.abs(right.dot(axis)) * halfRight
                            + Math.abs(up.dot(axis)) * halfUp;
                    double rAabb = Math.abs(axis.x) * ax + Math.abs(axis.y) * ay + Math.abs(axis.z) * az;
                    if (Math.abs(t.dot(axis)) > rObb + rAabb) return false;
                }
            }
            return true;
        }

        private boolean separatedOnAxis(Vec3 delta, Vec3 axis, double selfHalf, double ax, double ay, double az) {
            double rAabb = Math.abs(axis.x) * ax + Math.abs(axis.y) * ay + Math.abs(axis.z) * az;
            return Math.abs(delta.dot(axis)) > selfHalf + rAabb;
        }

        public Vec3 closestPointOnSpine(Vec3 point) {
            double proj = Math.clamp(point.subtract(center).dot(forward), -halfForward, halfForward);
            return center.add(forward.scale(proj));
        }
    }

    public static <T extends Entity> List<T> collect(Level level, Class<T> type, Box3D obb, Predicate<T> filter) {
        var candidates = level.getEntitiesOfClass(type, obb.enclosingAabb(), filter);
        var hits = new ArrayList<T>(candidates.size());
        for (var e : candidates) {
            if (obb.intersects(e.getBoundingBox())) {
                hits.add(e);
            }
        }
        Vec3 start = obb.center.subtract(obb.forward.scale(obb.halfForward));
        hits.sort(Comparator.comparingDouble(e -> e.getBoundingBox().getCenter().distanceToSqr(start)));
        return hits;
    }

    private ObbSweep() {}
}
