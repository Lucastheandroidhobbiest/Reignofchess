package com.lucastestlab.reignofchess.gl3d

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class GlMesh(
    val vertexBuffer: FloatBuffer,
    val normalBuffer: FloatBuffer,
    val vertexCount: Int
)

/**
 * Procedural 3D mesh generator for Reign of Chess.
 * Builds articulated character primitives (limbs, armor, robes, horses) and role-specific
 * medieval weapons (swords, spears, siege battle-axes, cleric staves, royal scepters, shields)
 * plus board tiles, glowing directional spheres, and giant "World of the Gods" table props.
 */
object MeshBuilder {

    private class MeshAccumulator {
        private val positions = ArrayList<Float>(1024)
        private val normals = ArrayList<Float>(1024)

        fun addTriangle(a: Vec3, b: Vec3, c: Vec3) {
            val n = (b - a).cross(c - a).normalized()
            addVertex(a, n)
            addVertex(b, n)
            addVertex(c, n)
        }

        fun addTriangleSmooth(a: Vec3, na: Vec3, b: Vec3, nb: Vec3, c: Vec3, nc: Vec3) {
            addVertex(a, na.normalized())
            addVertex(b, nb.normalized())
            addVertex(c, nc.normalized())
        }

        fun addQuad(a: Vec3, b: Vec3, c: Vec3, d: Vec3) {
            addTriangle(a, b, c)
            addTriangle(a, c, d)
        }

        private fun addVertex(v: Vec3, n: Vec3) {
            positions.add(v.x); positions.add(v.y); positions.add(v.z)
            normals.add(n.x); normals.add(n.y); normals.add(n.z)
        }

        fun addBox(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float) {
            val hx = sx * 0.5f
            val hy = sy * 0.5f
            val hz = sz * 0.5f

            val x0 = cx - hx; val x1 = cx + hx
            val y0 = cy - hy; val y1 = cy + hy
            val z0 = cz - hz; val z1 = cz + hz

            // Front (+Z)
            addQuad(Vec3(x0, y0, z1), Vec3(x1, y0, z1), Vec3(x1, y1, z1), Vec3(x0, y1, z1))
            // Back (-Z)
            addQuad(Vec3(x1, y0, z0), Vec3(x0, y0, z0), Vec3(x0, y1, z0), Vec3(x1, y1, z0))
            // Top (+Y)
            addQuad(Vec3(x0, y1, z1), Vec3(x1, y1, z1), Vec3(x1, y1, z0), Vec3(x0, y1, z0))
            // Bottom (-Y)
            addQuad(Vec3(x0, y0, z0), Vec3(x1, y0, z0), Vec3(x1, y0, z1), Vec3(x0, y0, z1))
            // Right (+X)
            addQuad(Vec3(x1, y0, z1), Vec3(x1, y0, z0), Vec3(x1, y1, z0), Vec3(x1, y1, z1))
            // Left (-X)
            addQuad(Vec3(x0, y0, z0), Vec3(x0, y0, z1), Vec3(x0, y1, z1), Vec3(x0, y1, z0))
        }

        fun addLathe(profile: List<Pair<Float, Float>>, segments: Int = 16) {
            val n = profile.size
            if (n < 2) return

            val profNormals = Array(n) { i ->
                val prev = profile[(i - 1).coerceAtLeast(0)]
                val next = profile[(i + 1).coerceAtMost(n - 1)]
                val dr = next.first - prev.first
                val dy = next.second - prev.second
                val len = sqrt(dy * dy + dr * dr).coerceAtLeast(1e-5f)
                (dy / len) to (-dr / len)
            }

            for (i in 0 until n - 1) {
                val (r0, y0) = profile[i]
                val (r1, y1) = profile[i + 1]
                val (nr0, ny0) = profNormals[i]
                val (nr1, ny1) = profNormals[i + 1]

                for (s in 0 until segments) {
                    val a0 = (2.0 * PI * s / segments).toFloat()
                    val a1 = (2.0 * PI * (s + 1) / segments).toFloat()
                    val c0 = cos(a0); val s0 = sin(a0)
                    val c1 = cos(a1); val s1 = sin(a1)

                    val p00 = Vec3(r0 * c0, y0, r0 * s0)
                    val p01 = Vec3(r0 * c1, y0, r0 * s1)
                    val p10 = Vec3(r1 * c0, y1, r1 * s0)
                    val p11 = Vec3(r1 * c1, y1, r1 * s1)

                    val n00 = Vec3(nr0 * c0, ny0, nr0 * s0)
                    val n01 = Vec3(nr0 * c1, ny0, nr0 * s1)
                    val n10 = Vec3(nr1 * c0, ny1, nr1 * s0)
                    val n11 = Vec3(nr1 * c1, ny1, nr1 * s1)

                    if (r0 > 1e-4f) {
                        addTriangleSmooth(p00, n00, p01, n01, p11, n11)
                    }
                    if (r1 > 1e-4f) {
                        addTriangleSmooth(p00, n00, p11, n11, p10, n10)
                    }
                }
            }
        }

        fun addSphere(cx: Float, cy: Float, cz: Float, radius: Float, rings: Int = 10, sectors: Int = 16) {
            for (r in 0 until rings) {
                val phi0 = (PI * r / rings).toFloat()
                val phi1 = (PI * (r + 1) / rings).toFloat()
                for (s in 0 until sectors) {
                    val theta0 = (2.0 * PI * s / sectors).toFloat()
                    val theta1 = (2.0 * PI * (s + 1) / sectors).toFloat()

                    fun pt(phi: Float, theta: Float): Pair<Vec3, Vec3> {
                        val nx = sin(phi) * cos(theta)
                        val ny = cos(phi)
                        val nz = sin(phi) * sin(theta)
                        val normal = Vec3(nx, ny, nz)
                        return Vec3(cx + nx * radius, cy + ny * radius, cz + nz * radius) to normal
                    }

                    val (p00, n00) = pt(phi0, theta0)
                    val (p01, n01) = pt(phi0, theta1)
                    val (p10, n10) = pt(phi1, theta0)
                    val (p11, n11) = pt(phi1, theta1)

                    if (r > 0) addTriangleSmooth(p00, n00, p11, n11, p01, n01)
                    if (r < rings - 1) addTriangleSmooth(p00, n00, p10, n10, p11, n11)
                }
            }
        }

        fun addPyramid(cx: Float, baseY: Float, cz: Float, sx: Float, height: Float, sz: Float) {
            val hx = sx * 0.5f
            val hz = sz * 0.5f
            val p0 = Vec3(cx - hx, baseY, cz + hz)
            val p1 = Vec3(cx + hx, baseY, cz + hz)
            val p2 = Vec3(cx + hx, baseY, cz - hz)
            val p3 = Vec3(cx - hx, baseY, cz - hz)
            val tip = Vec3(cx, baseY + height, cz)

            addTriangle(p0, p1, tip)
            addTriangle(p1, p2, tip)
            addTriangle(p2, p3, tip)
            addTriangle(p3, p0, tip)
            addQuad(p3, p2, p1, p0)
        }

        fun build(): GlMesh {
            val vBuf = ByteBuffer.allocateDirect(positions.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
            val posArr = FloatArray(positions.size) { positions[it] }
            vBuf.put(posArr).position(0)

            val nBuf = ByteBuffer.allocateDirect(normals.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
            val normArr = FloatArray(normals.size) { normals[it] }
            nBuf.put(normArr).position(0)

            return GlMesh(vBuf, nBuf, positions.size / 3)
        }
    }

    fun createUnitBox(): GlMesh = MeshAccumulator().apply {
        addBox(0f, 0f, 0f, 1f, 1f, 1f)
    }.build()

    fun createUnitSphere(): GlMesh = MeshAccumulator().apply {
        addSphere(0f, 0f, 0f, 1f, rings = 10, sectors = 16)
    }.build()

    /**
     * Unit cylinder with radius 0.5 and height 1.0 (y from -0.5 to +0.5).
     */
    fun createUnitCylinder(segments: Int = 14): GlMesh = MeshAccumulator().apply {
        addLathe(
            listOf(
                0.00f to -0.50f,
                0.50f to -0.50f,
                0.50f to 0.50f,
                0.00f to 0.50f
            ),
            segments = segments
        )
    }.build()

    /**
     * Tapered skirt / robe / cone mesh: base radius 0.5 at y=0 tapering to radius 0.16 at y=1.
     */
    fun createRobeConeMesh(segments: Int = 16): GlMesh = MeshAccumulator().apply {
        addLathe(
            listOf(
                0.00f to 0.00f,
                0.50f to 0.00f,
                0.44f to 0.28f,
                0.34f to 0.68f,
                0.22f to 1.00f,
                0.00f to 1.00f
            ),
            segments = segments
        )
    }.build()

    /**
     * Pointed cone: base radius 0.5 at y=0 tapering to sharp point at y=1 (helmets, mitres, plumes).
     */
    fun createUnitCone(segments: Int = 14): GlMesh = MeshAccumulator().apply {
        addLathe(
            listOf(
                0.00f to 0.00f,
                0.50f to 0.00f,
                0.35f to 0.35f,
                0.18f to 0.72f,
                0.00f to 1.00f
            ),
            segments = segments
        )
    }.build()

    fun createUnitDisc(segments: Int = 24): GlMesh = MeshAccumulator().apply {
        val center = Vec3(0f, 0f, 0f)
        val up = Vec3(0f, 1f, 0f)
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val p0 = Vec3(cos(a0), 0f, sin(a0))
            val p1 = Vec3(cos(a1), 0f, sin(a1))
            addTriangleSmooth(center, up, p1, up, p0, up)
        }
    }.build()

    /**
     * Medieval Knight & Queen Broadsword: origin at hand grip, blade extends up along +Y.
     */
    fun createSwordMesh(): GlMesh = MeshAccumulator().apply {
        // Pommel & grip
        addSphere(0f, -0.10f, 0f, 0.042f, rings = 5, sectors = 8)
        addBox(0f, -0.02f, 0f, 0.036f, 0.14f, 0.036f)
        // Wide crossguard
        addBox(0f, 0.06f, 0f, 0.22f, 0.036f, 0.048f)
        // Gleaming double-edged blade
        addBox(0f, 0.36f, 0f, 0.064f, 0.56f, 0.024f)
        // Sharp blade tip
        addPyramid(0f, 0.64f, 0f, 0.064f, 0.16f, 0.024f)
    }.build()

    /**
     * Foot-soldier Pawn Spear / Pike: origin at hand grip, spearhead extends along +Y.
     */
    fun createSpearMesh(): GlMesh = MeshAccumulator().apply {
        // Wooden pole shaft
        addBox(0f, 0.16f, 0f, 0.032f, 0.84f, 0.032f)
        // Metal collar
        addBox(0f, 0.58f, 0f, 0.055f, 0.05f, 0.055f)
        // Sharp steel spear blade
        addPyramid(0f, 0.60f, 0f, 0.075f, 0.22f, 0.032f)
    }.build()

    /**
     * Heavy Rook Siege Battle-Axe / Greataxe: origin at hand grip, twin axe head along +Y.
     */
    fun createBattleAxeMesh(): GlMesh = MeshAccumulator().apply {
        // Reinforced haft
        addBox(0f, 0.18f, 0f, 0.042f, 0.86f, 0.042f)
        // Heavy iron head socket
        addBox(0f, 0.56f, 0f, 0.10f, 0.16f, 0.08f)
        // Broad front crescent axe blade (-Z forward edge)
        addBox(0f, 0.56f, -0.11f, 0.032f, 0.24f, 0.16f)
        addBox(0f, 0.56f, -0.19f, 0.018f, 0.29f, 0.06f)
        // Heavy siege hammer-spike on the back (+Z)
        addBox(0f, 0.56f, 0.10f, 0.07f, 0.12f, 0.12f)
        // Top pike tip
        addPyramid(0f, 0.64f, 0f, 0.06f, 0.12f, 0.06f)
    }.build()

    /**
     * Battle-Cleric Bishop Crozier / Mystic Halberd-Staff: origin at hand grip, extending along +Y.
     */
    fun createClericStaffMesh(): GlMesh = MeshAccumulator().apply {
        // Tall gilded pole
        addBox(0f, 0.24f, 0f, 0.036f, 0.96f, 0.036f)
        // Ornate crescent ring & crosspiece at top
        addBox(0f, 0.72f, 0f, 0.16f, 0.042f, 0.042f)
        addBox(-0.075f, 0.82f, 0f, 0.034f, 0.18f, 0.034f)
        addBox(0.075f, 0.82f, 0f, 0.034f, 0.18f, 0.034f)
        addBox(0f, 0.90f, 0f, 0.16f, 0.034f, 0.034f)
        // Glowing mystic crystal orb nestled in the staff head
        addSphere(0f, 0.81f, 0f, 0.062f, rings = 6, sectors = 10)
    }.build()

    /**
     * King Chess's Royal Command Scepter: origin at hand grip, extending along +Y.
     */
    fun createRoyalScepterMesh(): GlMesh = MeshAccumulator().apply {
        addBox(0f, 0.16f, 0f, 0.038f, 0.54f, 0.038f)
        addSphere(0f, 0.46f, 0f, 0.075f, rings = 7, sectors = 12)
        // Royal cross atop the scepter
        addBox(0f, 0.57f, 0f, 0.030f, 0.13f, 0.030f)
        addBox(0f, 0.59f, 0f, 0.10f, 0.030f, 0.030f)
    }.build()

    /**
     * Medieval Kite / Heater Shield mounted on left forearm.
     */
    fun createKiteShieldMesh(): GlMesh = MeshAccumulator().apply {
        // Upper shield body
        addBox(0f, 0.06f, 0f, 0.22f, 0.20f, 0.036f)
        // Tapered lower shield tip
        addBox(0f, -0.08f, 0f, 0.15f, 0.11f, 0.034f)
        addBox(0f, -0.15f, 0f, 0.08f, 0.07f, 0.030f)
        // Center boss
        addSphere(0f, 0.04f, -0.025f, 0.042f, rings = 5, sectors = 8)
    }.build()

    /**
     * Steep pitched medieval gabled roof: base 1x1 at y=0, ridge along Z at y=1.
     */
    fun createGabledRoofMesh(): GlMesh = MeshAccumulator().apply {
        val fl = Vec3(-0.5f, 0f, 0.5f)
        val fr = Vec3(0.5f, 0f, 0.5f)
        val bl = Vec3(-0.5f, 0f, -0.5f)
        val br = Vec3(0.5f, 0f, -0.5f)
        val fPeak = Vec3(0f, 1f, 0.5f)
        val bPeak = Vec3(0f, 1f, -0.5f)

        // Front & back triangular gables
        addTriangle(fl, fr, fPeak)
        addTriangle(br, bl, bPeak)
        // Left & right roof slopes
        addQuad(bl, fl, fPeak, bPeak)
        addQuad(fr, br, bPeak, fPeak)
        // Bottom cap
        addQuad(bl, br, fr, fl)
    }.build()

    /**
     * Medieval cylindrical stone watchtower with flared parapet and 8 carved battlements.
     * Base radius 0.45 at y=0, parapet top at y=1.0, merlons up to y=1.12.
     */
    fun createCrenellatedTowerMesh(): GlMesh = MeshAccumulator().apply {
        addLathe(
            listOf(
                0.00f to 0.00f,
                0.48f to 0.00f,
                0.46f to 0.12f,
                0.40f to 0.78f,
                0.48f to 0.86f,
                0.49f to 1.00f,
                0.38f to 1.00f,
                0.38f to 0.92f,
                0.00f to 0.92f
            ),
            segments = 16
        )
        val merlons = 8
        for (i in 0 until merlons) {
            val a = (2.0 * PI * i / merlons).toFloat()
            addBox(cos(a) * 0.42f, 1.06f, sin(a) * 0.42f, 0.14f, 0.12f, 0.14f)
        }
    }.build()

    /**
     * Tapered royal medieval pennant banner hanging downward from y=0 to y=-1.
     */
    fun createBannerFlagMesh(): GlMesh = MeshAccumulator().apply {
        // Upper cloth rectangle
        addBox(0f, -0.35f, 0f, 0.50f, 0.70f, 0.04f)
        // Pointed lower pennant tail
        val tl = Vec3(-0.25f, -0.70f, 0.02f)
        val tr = Vec3(0.25f, -0.70f, 0.02f)
        val tipF = Vec3(0f, -1.00f, 0.02f)
        addTriangle(tl, tipF, tr)

        val bl = Vec3(-0.25f, -0.70f, -0.02f)
        val br = Vec3(0.25f, -0.70f, -0.02f)
        val tipB = Vec3(0f, -1.00f, -0.02f)
        addTriangle(br, tipB, bl)
    }.build()

    /**
     * Medieval stone archway gatehouse spanning X in [-0.5, 0.5], Y in [0, 1].
     */
    fun createArchGateMesh(): GlMesh = MeshAccumulator().apply {
        // Left & right stone gate piers
        addBox(-0.36f, 0.42f, 0f, 0.28f, 0.84f, 0.36f)
        addBox(0.36f, 0.42f, 0f, 0.28f, 0.84f, 0.36f)
        // Upper lintel & battlement parapet
        addBox(0f, 0.88f, 0f, 1.00f, 0.24f, 0.40f)
        addBox(-0.36f, 1.06f, 0f, 0.18f, 0.12f, 0.40f)
        addBox(0f, 1.06f, 0f, 0.20f, 0.12f, 0.40f)
        addBox(0.36f, 1.06f, 0f, 0.18f, 0.12f, 0.40f)
    }.build()

    // === CLASSIC REGULAR STAUNTON CHESS PIECES (for defeated pieces set to the side) ===

    fun createClassicPawnMesh(): GlMesh = MeshAccumulator().apply {
        addLathe(
            listOf(
                0.00f to 0.00f,
                0.22f to 0.00f,
                0.22f to 0.06f,
                0.18f to 0.10f,
                0.16f to 0.14f,
                0.11f to 0.22f,
                0.075f to 0.44f,
                0.125f to 0.47f,
                0.125f to 0.51f,
                0.075f to 0.53f,
                0.00f to 0.54f
            ),
            segments = 16
        )
        addSphere(0f, 0.62f, 0f, 0.115f, rings = 8, sectors = 14)
    }.build()

    fun createClassicRookMesh(): GlMesh = MeshAccumulator().apply {
        addLathe(
            listOf(
                0.00f to 0.00f,
                0.24f to 0.00f,
                0.24f to 0.07f,
                0.19f to 0.12f,
                0.15f to 0.20f,
                0.13f to 0.54f,
                0.185f to 0.60f,
                0.195f to 0.72f,
                0.14f to 0.72f,
                0.14f to 0.66f,
                0.00f to 0.66f
            ),
            segments = 16
        )
        for (i in 0 until 6) {
            val a = (2.0 * PI * i / 6.0).toFloat()
            addBox(cos(a) * 0.162f, 0.765f, sin(a) * 0.162f, 0.062f, 0.09f, 0.062f)
        }
    }.build()

    fun createClassicKnightMesh(): GlMesh = MeshAccumulator().apply {
        // Classic turned base & pedestal
        addLathe(
            listOf(
                0.00f to 0.00f,
                0.24f to 0.00f,
                0.24f to 0.07f,
                0.19f to 0.12f,
                0.16f to 0.19f,
                0.13f to 0.24f,
                0.00f to 0.24f
            ),
            segments = 16
        )
        // Sculpted Staunton horse-head bust facing -Z
        addBox(0f, 0.36f, 0.02f, 0.16f, 0.26f, 0.22f)
        addBox(0f, 0.54f, 0.04f, 0.14f, 0.22f, 0.20f)
        // Arched mane crest
        addBox(0f, 0.52f, 0.14f, 0.065f, 0.34f, 0.08f)
        // Horse head & forward snout (-Z)
        addBox(0f, 0.68f, -0.04f, 0.135f, 0.16f, 0.24f)
        addBox(0f, 0.60f, -0.17f, 0.105f, 0.11f, 0.14f)
        // Two pointed knight ears
        addPyramid(-0.045f, 0.76f, 0.01f, 0.048f, 0.10f, 0.055f)
        addPyramid(0.045f, 0.76f, 0.01f, 0.048f, 0.10f, 0.055f)
    }.build()

    fun createClassicBishopMesh(): GlMesh = MeshAccumulator().apply {
        addLathe(
            listOf(
                0.00f to 0.00f,
                0.24f to 0.00f,
                0.24f to 0.07f,
                0.19f to 0.12f,
                0.15f to 0.19f,
                0.10f to 0.48f,
                0.15f to 0.52f,
                0.15f to 0.56f,
                0.105f to 0.58f,
                0.15f to 0.68f,
                0.135f to 0.77f,
                0.07f to 0.85f,
                0.00f to 0.89f
            ),
            segments = 16
        )
        addSphere(0f, 0.925f, 0f, 0.042f, rings = 6, sectors = 10)
    }.build()

    fun createClassicQueenMesh(): GlMesh = MeshAccumulator().apply {
        addLathe(
            listOf(
                0.00f to 0.00f,
                0.25f to 0.00f,
                0.25f to 0.08f,
                0.20f to 0.13f,
                0.155f to 0.22f,
                0.105f to 0.56f,
                0.165f to 0.62f,
                0.165f to 0.67f,
                0.12f to 0.70f,
                0.185f to 0.86f,
                0.14f to 0.89f,
                0.00f to 0.88f
            ),
            segments = 16
        )
        for (i in 0 until 6) {
            val a = (2.0 * PI * i / 6.0).toFloat()
            addPyramid(cos(a) * 0.145f, 0.87f, sin(a) * 0.145f, 0.055f, 0.11f, 0.055f)
        }
        addSphere(0f, 0.96f, 0f, 0.052f, rings = 6, sectors = 10)
    }.build()

    fun createClassicKingMesh(): GlMesh = MeshAccumulator().apply {
        addLathe(
            listOf(
                0.00f to 0.00f,
                0.26f to 0.00f,
                0.26f to 0.08f,
                0.21f to 0.14f,
                0.16f to 0.24f,
                0.11f to 0.62f,
                0.175f to 0.68f,
                0.175f to 0.73f,
                0.13f to 0.76f,
                0.19f to 0.92f,
                0.15f to 0.98f,
                0.00f to 1.01f
            ),
            segments = 16
        )
        // Classic cross atop the King
        addBox(0f, 1.11f, 0f, 0.045f, 0.20f, 0.045f)
        addBox(0f, 1.14f, 0f, 0.14f, 0.045f, 0.045f)
    }.build()
}
