package com.lucastestlab.reignofchess.gl3d

import android.opengl.Matrix
import com.lucastestlab.reignofchess.engine.Square
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.sqrt

data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)

    fun length(): Float = sqrt(x * x + y * y + z * z)

    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-6f) Vec3(x / len, y / len, z / len) else Vec3(0f, 1f, 0f)
    }

    fun cross(o: Vec3) = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )

    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z
}

object Math3D {
    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)

    fun lerpVec3(a: Vec3, b: Vec3, t: Float): Vec3 = Vec3(
        lerp(a.x, b.x, t),
        lerp(a.y, b.y, t),
        lerp(a.z, b.z, t)
    )

    fun smoothstep(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    fun easeInOutCubic(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).let { it * it * it } / 2f
    }

    /**
     * Converts board coordinates (row 0..7, col 0..7) to 3D world space centered at (0, 0, 0).
     * White is on +Z (row 7), Black is on -Z (row 0).
     */
    fun boardToWorld(square: Square, y: Float = 0f): Vec3 {
        return Vec3(
            x = square.col - 3.5f,
            y = y,
            z = square.row - 3.5f
        )
    }

    /**
     * Returns yaw angle in degrees so an object facing -Z turns toward [target] from [origin].
     */
    fun yawDegreesToward(origin: Vec3, target: Vec3): Float {
        val dx = target.x - origin.x
        val dz = target.z - origin.z
        // Default forward is -Z (dx=0, dz=-1 -> yaw=0)
        return (atan2(-dx, -dz) * (180.0 / PI)).toFloat()
    }

    /**
     * Shortest distance from point P to segment AB in the XZ plane, plus unit perpendicular vector
     * pushing P away from the path (used so pieces smoothly step aside to make room for passersby!).
     */
    fun distanceAndPushAwayFromSegmentXZ(
        point: Vec3,
        segStart: Vec3,
        segEnd: Vec3
    ): Pair<Float, Vec3> {
        val abX = segEnd.x - segStart.x
        val abZ = segEnd.z - segStart.z
        val abLenSq = abX * abX + abZ * abZ
        if (abLenSq < 1e-6f) {
            val dx = point.x - segStart.x
            val dz = point.z - segStart.z
            val d = sqrt(dx * dx + dz * dz)
            return if (d > 1e-5f) d to Vec3(dx / d, 0f, dz / d) else 0f to Vec3(1f, 0f, 0f)
        }
        val apX = point.x - segStart.x
        val apZ = point.z - segStart.z
        val proj = ((apX * abX + apZ * abZ) / abLenSq).coerceIn(0f, 1f)
        val closestX = segStart.x + abX * proj
        val closestZ = segStart.z + abZ * proj
        val dx = point.x - closestX
        val dz = point.z - closestZ
        val dist = sqrt(dx * dx + dz * dz)
        val push = if (dist > 1e-4f) {
            Vec3(dx / dist, 0f, dz / dist)
        } else {
            // Exactly on the line: push perpendicular to travel direction
            val len = sqrt(abLenSq)
            Vec3(-abZ / len, 0f, abX / len)
        }
        return dist to push
    }

    /**
     * Casts a ray from screen touch coordinates into the 3D board plane (y = planeY)
     * and returns the intersected chess Square, or null if outside the 8x8 board.
     */
    fun raycastBoardSquare(
        touchX: Float,
        touchY: Float,
        viewportWidth: Int,
        viewportHeight: Int,
        viewMatrix: FloatArray,
        projMatrix: FloatArray,
        planeY: Float = 0.08f
    ): Square? {
        if (viewportWidth <= 0 || viewportHeight <= 0) return null

        val vp = FloatArray(16)
        val invVp = FloatArray(16)
        Matrix.multiplyMM(vp, 0, projMatrix, 0, viewMatrix, 0)
        if (!Matrix.invertM(invVp, 0, vp, 0)) return null

        val ndcX = (2f * touchX) / viewportWidth - 1f
        val ndcY = 1f - (2f * touchY) / viewportHeight

        val nearPoint = floatArrayOf(ndcX, ndcY, -1f, 1f)
        val farPoint = floatArrayOf(ndcX, ndcY, 1f, 1f)
        val nearWorld = FloatArray(4)
        val farWorld = FloatArray(4)

        Matrix.multiplyMV(nearWorld, 0, invVp, 0, nearPoint, 0)
        Matrix.multiplyMV(farWorld, 0, invVp, 0, farPoint, 0)

        if (abs(nearWorld[3]) < 1e-6f || abs(farWorld[3]) < 1e-6f) return null

        val nx = nearWorld[0] / nearWorld[3]
        val ny = nearWorld[1] / nearWorld[3]
        val nz = nearWorld[2] / nearWorld[3]

        val fx = farWorld[0] / farWorld[3]
        val fy = farWorld[1] / farWorld[3]
        val fz = farWorld[2] / farWorld[3]

        val dirX = fx - nx
        val dirY = fy - ny
        val dirZ = fz - nz

        if (abs(dirY) < 1e-5f) return null
        val t = (planeY - ny) / dirY
        if (t < 0f) return null

        val hitX = nx + dirX * t
        val hitZ = nz + dirZ * t

        val col = floor(hitX + 4.0f).toInt()
        val row = floor(hitZ + 4.0f).toInt()
        val sq = Square(row, col)
        return if (sq.isValid) sq else null
    }
}
