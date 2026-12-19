package com.example.game

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Fast 2D raycast visibility polygon builder for dynamic overhead torchlight shadows.
 * Culls wall segments outside [radius] and casts rays around unique endpoints plus
 * cardinal ring samples to keep the light polygon smooth at 60 FPS.
 */
object VisibilityShadowCaster {

    private const val EPS = 0.0005f
    private const val RING_RAYS = 24

    fun computeVisibilityPolygon(
        originX: Float,
        originY: Float,
        radius: Float,
        allWalls: List<WallSegment>
    ): List<Vec2> {
        val rPad = radius + 40f
        val minX = originX - rPad
        val maxX = originX + rPad
        val minY = originY - rPad
        val maxY = originY + rPad

        val localWalls = ArrayList<WallSegment>(32)
        for (i in allWalls.indices) {
            val w = allWalls[i]
            val segMaxX = if (w.ax > w.bx) w.ax else w.bx
            val segMinX = if (w.ax < w.bx) w.ax else w.bx
            val segMaxY = if (w.ay > w.by) w.ay else w.by
            val segMinY = if (w.ay < w.by) w.ay else w.by
            if (segMaxX >= minX && segMinX <= maxX && segMaxY >= minY && segMinY <= maxY) {
                localWalls.add(w)
            }
        }

        // Collect target ray angles
        val angles = FloatArray(localWalls.size * 6 + RING_RAYS)
        var count = 0

        val step = (2.0 * PI / RING_RAYS).toFloat()
        for (i in 0 until RING_RAYS) {
            angles[count++] = (-PI + i * step).toFloat()
        }

        for (i in localWalls.indices) {
            val w = localWalls[i]
            val dxA = w.ax - originX
            val dyA = w.ay - originY
            if (dxA * dxA + dyA * dyA <= rPad * rPad) {
                val a = atan2(dyA, dxA)
                angles[count++] = a - EPS
                angles[count++] = a
                angles[count++] = a + EPS
            }
            val dxB = w.bx - originX
            val dyB = w.by - originY
            if (dxB * dxB + dyB * dyB <= rPad * rPad) {
                val b = atan2(dyB, dxB)
                angles[count++] = b - EPS
                angles[count++] = b
                angles[count++] = b + EPS
            }
        }

        // Sort angles in place
        val sorted = angles.copyOf(count)
        sorted.sort()

        val result = ArrayList<Vec2>(count)
        var lastAngle = Float.NaN
        for (i in sorted.indices) {
            val angle = sorted[i]
            if (!lastAngle.isNaN() && angle - lastAngle < 0.00018f) continue
            lastAngle = angle

            val rdx = cos(angle)
            val rdy = sin(angle)
            var closestT = radius

            for (j in localWalls.indices) {
                val w = localWalls[j]
                val sdx = w.bx - w.ax
                val sdy = w.by - w.ay
                val denom = sdx * rdy - sdy * rdx
                if (denom > -1e-6f && denom < 1e-6f) continue
                val t2 = (rdx * (w.ay - originY) + rdy * (originX - w.ax)) / denom
                if (t2 < 0f || t2 > 1f) continue
                val t1 = if (kotlin.math.abs(rdx) > kotlin.math.abs(rdy)) {
                    (w.ax + sdx * t2 - originX) / rdx
                } else {
                    (w.ay + sdy * t2 - originY) / rdy
                }
                if (t1 > 0f && t1 < closestT) {
                    closestT = t1
                }
            }
            result.add(Vec2(originX + rdx * closestT, originY + rdy * closestT))
        }
        return result
    }

    /** Fast line-of-sight check for enemy aggro & hiding behind pillars. */
    fun hasLineOfSight(
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
        walls: List<WallSegment>
    ): Boolean {
        val dx = bx - ax
        val dy = by - ay
        val dist = sqrt(dx * dx + dy * dy)
        if (dist < 1f) return true
        val minX = if (ax < bx) ax else bx
        val maxX = if (ax > bx) ax else bx
        val minY = if (ay < by) ay else by
        val maxY = if (ay > by) ay else by

        for (i in walls.indices) {
            val w = walls[i]
            if ((if (w.ax > w.bx) w.ax else w.bx) < minX ||
                (if (w.ax < w.bx) w.ax else w.bx) > maxX ||
                (if (w.ay > w.by) w.ay else w.by) < minY ||
                (if (w.ay < w.by) w.ay else w.by) > maxY
            ) continue
            if (segmentsIntersect(ax, ay, bx, by, w.ax, w.ay, w.bx, w.by)) return false
        }
        return true
    }

    fun segmentsIntersect(
        ax: Float, ay: Float, bx: Float, by: Float,
        cx: Float, cy: Float, dx: Float, dy: Float
    ): Boolean {
        val d1 = cross(cx, cy, dx, dy, ax, ay)
        val d2 = cross(cx, cy, dx, dy, bx, by)
        val d3 = cross(ax, ay, bx, by, cx, cy)
        val d4 = cross(ax, ay, bx, by, dx, dy)
        return ((d1 > 0f && d2 < 0f) || (d1 < 0f && d2 > 0f)) &&
            ((d3 > 0f && d4 < 0f) || (d3 < 0f && d4 > 0f))
    }

    private fun cross(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float): Float =
        (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)

    fun closestPointOnSegment(
        px: Float, py: Float,
        ax: Float, ay: Float, bx: Float, by: Float
    ): Vec2 {
        val abx = bx - ax
        val aby = by - ay
        val lenSq = abx * abx + aby * aby
        if (lenSq < 1e-5f) return Vec2(ax, ay)
        val t = (((px - ax) * abx + (py - ay) * aby) / lenSq).coerceIn(0f, 1f)
        return Vec2(ax + abx * t, ay + aby * t)
    }

    fun pointToSegmentDist(
        px: Float, py: Float,
        ax: Float, ay: Float, bx: Float, by: Float
    ): Float {
        val c = closestPointOnSegment(px, py, ax, ay, bx, by)
        val dx = px - c.x
        val dy = py - c.y
        return sqrt(dx * dx + dy * dy)
    }

    fun segmentDistance(
        ax: Float, ay: Float, bx: Float, by: Float,
        cx: Float, cy: Float, dx: Float, dy: Float
    ): Float {
        if (segmentsIntersect(ax, ay, bx, by, cx, cy, dx, dy)) return 0f
        val d1 = pointToSegmentDist(ax, ay, cx, cy, dx, dy)
        val d2 = pointToSegmentDist(bx, by, cx, cy, dx, dy)
        val d3 = pointToSegmentDist(cx, cy, ax, ay, bx, by)
        val d4 = pointToSegmentDist(dx, dy, ax, ay, bx, by)
        return minOf(minOf(d1, d2), minOf(d3, d4))
    }
}
