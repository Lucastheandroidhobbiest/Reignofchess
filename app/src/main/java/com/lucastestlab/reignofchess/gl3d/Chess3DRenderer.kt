package com.lucastestlab.reignofchess.gl3d

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import com.lucastestlab.reignofchess.engine.ChessPiece
import com.lucastestlab.reignofchess.engine.PieceColor
import com.lucastestlab.reignofchess.engine.PieceType
import com.lucastestlab.reignofchess.engine.Square
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private data class ColorRgb(val r: Float, val g: Float, val b: Float)

private data class FactionPalette(
    val armor: ColorRgb,
    val tunic: ColorRgb,
    val trim: ColorRgb,
    val cape: ColorRgb,
    val skin: ColorRgb,
    val leather: ColorRgb,
    val blade: ColorRgb,
    val horseCoat: ColorRgb,
    val horseMane: ColorRgb,
    val magicOrb: ColorRgb
)

/**
 * True OpenGL ES 2.0 renderer for Reign of Chess.
 *
 * Every 3D chess piece is a living, dressed, articulated medieval character with legs, torso,
 * arms, armor/robes, and role-fitting weapons:
 * - Pawn: Kettle-helmed foot soldier with spear & shield
 * - Rook: Fortress juggernaut in castle-crested armor with heavy siege battle-axe
 * - Knight: Armored knight riding a galloping 4-legged warhorse with broadsword & kite shield
 * - Bishop: Robed battle-cleric in pointed mitre with glowing mystic staff
 * - Queen: Crowned warrior-queen in royal mantle with gleaming longsword & buckler
 * - King: Shy King Chess (White) & Dark Monarch (Black) in royal cape & crown with command scepter
 */
class Chess3DRenderer : GLSurfaceView.Renderer {

    private val snapshotRef = AtomicReference(Chess3DSnapshot())

    // Camera orbit controls
    @Volatile var orbitYawDeg: Float = 0f
    @Volatile var orbitPitchDeg: Float = 42f
    @Volatile var orbitDistance: Float = 13.4f

    // Saved matrices for raycast tap picking
    private val matrixLock = Any()
    private val lastViewMatrix = FloatArray(16)
    private val lastProjMatrix = FloatArray(16)
    private var viewportWidth = 1
    private var viewportHeight = 1

    // Smooth camera & King Chess animation state (render thread)
    private var currentCamEye = Vec3(0f, 9.2f, 9.8f)
    private var currentCamTarget = Vec3(0f, 0.35f, 0f)
    private var kingPointBlend = 0f
    private var kingCurrentYaw = 0f
    private var lastFrameMs = SystemClock.uptimeMillis()

    // Shader handles
    private var program = 0
    private var aPositionHandle = 0
    private var aNormalHandle = 0
    private var uMvpHandle = 0
    private var uModelHandle = 0
    private var uColorHandle = 0
    private var uLightDirHandle = 0
    private var uEyePosHandle = 0
    private var uEmissiveHandle = 0
    private var uShininessHandle = 0

    // Pre-allocated scratch matrices (zero per-frame GC allocations)
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val pieceRootMat = FloatArray(16)
    private val partMat = FloatArray(16)
    private val childMat = FloatArray(16)
    private val weaponMat = FloatArray(16)
    private val combinedMat = FloatArray(16)
    private val armRootMat = FloatArray(16)
    private val handPivotMat = FloatArray(16)

    // Reusable procedural meshes
    private lateinit var boxMesh: GlMesh
    private lateinit var sphereMesh: GlMesh
    private lateinit var cylinderMesh: GlMesh
    private lateinit var robeConeMesh: GlMesh
    private lateinit var coneMesh: GlMesh
    private lateinit var discMesh: GlMesh
    private lateinit var swordMesh: GlMesh
    private lateinit var spearMesh: GlMesh
    private lateinit var battleAxeMesh: GlMesh
    private lateinit var clericStaffMesh: GlMesh
    private lateinit var royalScepterMesh: GlMesh
    private lateinit var kiteShieldMesh: GlMesh
    private lateinit var gabledRoofMesh: GlMesh
    private lateinit var watchtowerMesh: GlMesh
    private lateinit var bannerFlagMesh: GlMesh
    private lateinit var archGateMesh: GlMesh

    private val whitePalette = FactionPalette(
        armor = ColorRgb(0.92f, 0.90f, 0.85f),
        tunic = ColorRgb(0.96f, 0.93f, 0.84f),
        trim = ColorRgb(0.94f, 0.76f, 0.26f),
        cape = ColorRgb(0.76f, 0.17f, 0.19f),
        skin = ColorRgb(0.94f, 0.79f, 0.67f),
        leather = ColorRgb(0.38f, 0.24f, 0.14f),
        blade = ColorRgb(0.84f, 0.89f, 0.96f),
        horseCoat = ColorRgb(0.94f, 0.91f, 0.85f),
        horseMane = ColorRgb(0.78f, 0.66f, 0.44f),
        magicOrb = ColorRgb(0.45f, 0.92f, 1.00f)
    )

    private val blackPalette = FactionPalette(
        armor = ColorRgb(0.20f, 0.22f, 0.28f),
        tunic = ColorRgb(0.14f, 0.15f, 0.21f),
        trim = ColorRgb(0.68f, 0.70f, 0.78f),
        cape = ColorRgb(0.38f, 0.14f, 0.44f),
        skin = ColorRgb(0.78f, 0.70f, 0.66f),
        leather = ColorRgb(0.12f, 0.11f, 0.14f),
        blade = ColorRgb(0.64f, 0.68f, 0.76f),
        horseCoat = ColorRgb(0.21f, 0.15f, 0.14f),
        horseMane = ColorRgb(0.08f, 0.07f, 0.09f),
        magicOrb = ColorRgb(0.95f, 0.36f, 0.72f)
    )

    fun updateSnapshot(snapshot: Chess3DSnapshot) {
        snapshotRef.set(snapshot)
    }

    fun resetCamera(faceBlack: Boolean = false) {
        orbitYawDeg = if (faceBlack) 180f else 0f
        orbitPitchDeg = 42f
        orbitDistance = 13.4f
    }

    fun orbitBy(deltaYawDeg: Float, deltaPitchDeg: Float) {
        orbitYawDeg = (orbitYawDeg + deltaYawDeg) % 360f
        orbitPitchDeg = (orbitPitchDeg + deltaPitchDeg).coerceIn(minPitchForDistance(orbitDistance), 78f)
    }

    fun zoomBy(scaleFactor: Float) {
        if (scaleFactor > 0.01f) {
            orbitDistance = (orbitDistance / scaleFactor).coerceIn(2.6f, 24f)
            orbitPitchDeg = orbitPitchDeg.coerceIn(minPitchForDistance(orbitDistance), 78f)
        }
    }

    /**
     * Prevents the camera from dipping behind outer castle walls at far distances,
     * while unlocking true street-level angles (down to 8°) as you zoom close inside the city plaza!
     */
    private fun minPitchForDistance(distance: Float): Float {
        val farBlend = ((distance - 6.2f) / 4.8f).coerceIn(0f, 1f)
        return Math3D.lerp(8f, 30f, farBlend)
    }

    fun pickSquare(touchX: Float, touchY: Float): Square? {
        val viewCopy = FloatArray(16)
        val projCopy = FloatArray(16)
        val w: Int
        val h: Int
        synchronized(matrixLock) {
            System.arraycopy(lastViewMatrix, 0, viewCopy, 0, 16)
            System.arraycopy(lastProjMatrix, 0, projCopy, 0, 16)
            w = viewportWidth
            h = viewportHeight
        }
        return Math3D.raycastBoardSquare(touchX, touchY, w, h, viewCopy, projCopy, planeY = 0.06f)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.08f, 0.07f, 0.11f, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        program = createShaderProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        aPositionHandle = GLES20.glGetAttribLocation(program, "aPosition")
        aNormalHandle = GLES20.glGetAttribLocation(program, "aNormal")
        uMvpHandle = GLES20.glGetUniformLocation(program, "uMVP")
        uModelHandle = GLES20.glGetUniformLocation(program, "uModel")
        uColorHandle = GLES20.glGetUniformLocation(program, "uColor")
        uLightDirHandle = GLES20.glGetUniformLocation(program, "uLightDir")
        uEyePosHandle = GLES20.glGetUniformLocation(program, "uEyePos")
        uEmissiveHandle = GLES20.glGetUniformLocation(program, "uEmissive")
        uShininessHandle = GLES20.glGetUniformLocation(program, "uShininess")

        boxMesh = MeshBuilder.createUnitBox()
        sphereMesh = MeshBuilder.createUnitSphere()
        cylinderMesh = MeshBuilder.createUnitCylinder()
        robeConeMesh = MeshBuilder.createRobeConeMesh()
        coneMesh = MeshBuilder.createUnitCone()
        discMesh = MeshBuilder.createUnitDisc()
        swordMesh = MeshBuilder.createSwordMesh()
        spearMesh = MeshBuilder.createSpearMesh()
        battleAxeMesh = MeshBuilder.createBattleAxeMesh()
        clericStaffMesh = MeshBuilder.createClericStaffMesh()
        royalScepterMesh = MeshBuilder.createRoyalScepterMesh()
        kiteShieldMesh = MeshBuilder.createKiteShieldMesh()
        gabledRoofMesh = MeshBuilder.createGabledRoofMesh()
        watchtowerMesh = MeshBuilder.createCrenellatedTowerMesh()
        bannerFlagMesh = MeshBuilder.createBannerFlagMesh()
        archGateMesh = MeshBuilder.createArchGateMesh()
        lastFrameMs = SystemClock.uptimeMillis()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val safeHeight = height.coerceAtLeast(1)
        val aspect = width.toFloat() / safeHeight.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 44f, aspect, 0.2f, 120f)
        synchronized(matrixLock) {
            viewportWidth = width
            viewportHeight = safeHeight
            System.arraycopy(projMatrix, 0, lastProjMatrix, 0, 16)
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowMs = SystemClock.uptimeMillis()
        val dtSec = ((nowMs - lastFrameMs).coerceIn(1L, 64L)) / 1000f
        lastFrameMs = nowMs
        val timeSec = nowMs / 1000f

        val snap = snapshotRef.get()

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(program)

        val anim = snap.activeAnimation
        val animProgress = if (anim != null) {
            ((nowMs - anim.startTimeMs).toFloat() / anim.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val easedProgress = Math3D.easeInOutCubic(animProgress)
        val movingWorldPos = if (anim != null) computeMovingPiecePosition(anim, easedProgress) else null

        updateCamera(snap, anim, animProgress, movingWorldPos, dtSec)

        Matrix.setLookAtM(
            viewMatrix, 0,
            currentCamEye.x, currentCamEye.y, currentCamEye.z,
            currentCamTarget.x, currentCamTarget.y, currentCamTarget.z,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        synchronized(matrixLock) {
            System.arraycopy(viewMatrix, 0, lastViewMatrix, 0, 16)
        }

        val lightDir = Vec3(0.45f, 0.85f, 0.38f).normalized()
        GLES20.glUniform3f(uLightDirHandle, lightDir.x, lightDir.y, lightDir.z)
        GLES20.glUniform3f(uEyePosHandle, currentCamEye.x, currentCamEye.y, currentCamEye.z)

        drawMedievalChessCity(timeSec)
        drawChessBoard(snap, anim, timeSec)
        drawPieces(snap, anim, animProgress, easedProgress, movingWorldPos, timeSec, dtSec)
        drawFloatingDirectionSpheres(snap, anim, timeSec)
    }

    private fun updateCamera(
        snap: Chess3DSnapshot,
        anim: PieceWalkAnimation?,
        animProgress: Float,
        movingWorldPos: Vec3?,
        dtSec: Float
    ) {
        val yawRad = Math.toRadians(orbitYawDeg.toDouble()).toFloat()
        val safePitchDeg = orbitPitchDeg.coerceIn(minPitchForDistance(orbitDistance), 78f)
        val pitchRad = Math.toRadians(safePitchDeg.toDouble()).toFloat()
        val horiz = orbitDistance * cos(pitchRad)
        // When zooming in really close, gently raise focus to chess-piece eye height so the medieval city skyline shines!
        val closeZoomT = ((9.5f - orbitDistance) / 6.9f).coerceIn(0f, 1f)
        val targetHeight = Math3D.lerp(0.35f, 0.78f, closeZoomT)
        val orbitEye = Vec3(
            x = sin(yawRad) * horiz,
            y = (orbitDistance * sin(pitchRad) + closeZoomT * 0.42f).coerceAtLeast(0.55f),
            z = cos(yawRad) * horiz
        )
        val orbitTarget = Vec3(0f, targetHeight, 0f)

        val desiredEye: Vec3
        val desiredTarget: Vec3

        if (anim != null && movingWorldPos != null) {
            // Cinematic close-up follow-cam tracking the walking/galloping warrior to the illuminated square!
            val fromW = Math3D.boardToWorld(anim.move.from)
            val toW = Math3D.boardToWorld(anim.move.to)
            val travelDir = (toW - fromW).let { v ->
                if (v.length() > 0.01f) v.normalized() else Vec3(0f, 0f, -1f)
            }
            val sideDir = Vec3(-travelDir.z, 0f, travelDir.x)
            val followEye = movingWorldPos - travelDir * 3.3f + sideDir * 1.55f + Vec3(0f, 2.55f, 0f)
            val followTarget = Math3D.lerpVec3(
                movingWorldPos + Vec3(0f, 0.72f, 0f),
                toW + Vec3(0f, 0.42f, 0f),
                0.35f
            )

            val rampIn = Math3D.smoothstep((animProgress / 0.22f).coerceIn(0f, 1f))
            val rampOut = Math3D.smoothstep(((1f - animProgress) / 0.20f).coerceIn(0f, 1f))
            val blend = (rampIn * rampOut).coerceIn(0f, 1f)

            desiredEye = Math3D.lerpVec3(orbitEye, followEye, blend * 0.92f)
            desiredTarget = Math3D.lerpVec3(orbitTarget, followTarget, blend * 0.92f)
        } else if (snap.stagedMove != null) {
            val focus = Math3D.lerpVec3(
                Math3D.boardToWorld(snap.stagedMove.from),
                Math3D.boardToWorld(snap.stagedMove.to),
                0.5f
            )
            desiredEye = orbitEye
            desiredTarget = Math3D.lerpVec3(orbitTarget, focus + Vec3(0f, 0.35f, 0f), 0.22f)
        } else {
            desiredEye = orbitEye
            desiredTarget = orbitTarget
        }

        val followRate = (dtSec * 6.5f).coerceIn(0.08f, 1f)
        currentCamEye = Math3D.lerpVec3(currentCamEye, desiredEye, followRate)
        currentCamTarget = Math3D.lerpVec3(currentCamTarget, desiredTarget, followRate)
    }

    private fun computeKnightCorner(from: Square, to: Square): Vec3 {
        val cornerSquare = if (abs(to.row - from.row) > abs(to.col - from.col)) {
            Square(to.row, from.col)
        } else {
            Square(from.row, to.col)
        }
        return Math3D.boardToWorld(cornerSquare)
    }

    /**
     * Computes a piece's grounded position on the board surface (y = 0) at progress [t].
     * Knights ride smoothly along an L-shaped ground curve instead of jumping through the air,
     * and all other pieces walk straight across the board with feet firmly on the tiles.
     */
    private fun computeGroundWalkPoint(from: Square, to: Square, pieceType: PieceType, t: Float): Vec3 {
        val fromW = Math3D.boardToWorld(from)
        val toW = Math3D.boardToWorld(to)
        val clamped = t.coerceIn(0f, 1f)
        if (pieceType != PieceType.KNIGHT) {
            return Math3D.lerpVec3(fromW, toW, clamped)
        }
        val corner = computeKnightCorner(from, to)
        val u = 1f - clamped
        val x = u * u * fromW.x + 2f * u * clamped * corner.x + clamped * clamped * toW.x
        val z = u * u * fromW.z + 2f * u * clamped * corner.z + clamped * clamped * toW.z
        return Vec3(x, 0f, z)
    }

    private fun computeMovingPiecePosition(anim: PieceWalkAnimation, easedT: Float): Vec3 {
        return computeGroundWalkPoint(anim.move.from, anim.move.to, anim.piece.type, easedT)
    }

    private fun computeWalkHeadingYaw(anim: PieceWalkAnimation, easedT: Float): Float {
        val t0 = (easedT - 0.02f).coerceAtLeast(0f)
        val t1 = (easedT + 0.02f).coerceAtMost(1f)
        val p0 = computeGroundWalkPoint(anim.move.from, anim.move.to, anim.piece.type, t0)
        val p1 = computeGroundWalkPoint(anim.move.from, anim.move.to, anim.piece.type, t1)
        return Math3D.yawDegreesToward(p0, p1)
    }

    /**
     * Renders the grand chess-piece-scaled Medieval City surrounding the chessboard tournament plaza!
     * Includes King Chess's White Royal Castle (South), the Black Kingdom's Obsidian Citadel (North),
     * half-timbered medieval neighborhoods, market stalls, blacksmith forge, town fountain,
     * flickering street braziers, trees, banners, and outer fortified city walls.
     */
    private fun drawMedievalChessCity(timeSec: Float) {
        val groundY = -0.28f
        val bannerWave = sin(timeSec * 2.8f) * 9f

        // 1. Outer lush dark-twilight meadow & inner cobblestone city floor
        drawWorldBox(0f, groundY - 0.32f, 0f, 64f, 0.50f, 64f, 0.14f, 0.21f, 0.13f, emissive = 0.03f, shininess = 8f)
        drawWorldBox(0f, groundY - 0.22f, 0f, 29.5f, 0.44f, 29.5f, 0.34f, 0.32f, 0.29f, emissive = 0.04f, shininess = 14f)

        // Grand Royal Plaza courtyard border around the chessboard
        drawWorldBox(0f, groundY - 0.18f, 0f, 11.4f, 0.40f, 11.4f, 0.42f, 0.39f, 0.34f, emissive = 0.04f, shininess = 18f)

        // 4 Main Stone Avenues radiating North, South, East, West from the chessboard
        drawWorldBox(0f, groundY - 0.17f, 0f, 2.6f, 0.40f, 27.0f, 0.46f, 0.42f, 0.36f, emissive = 0.05f, shininess = 16f)
        drawWorldBox(0f, groundY - 0.17f, 0f, 27.0f, 0.40f, 2.6f, 0.46f, 0.42f, 0.36f, emissive = 0.05f, shininess = 16f)

        // 2. 8 Flickering Medieval Street Braziers / Torches framing the chessboard plaza
        val torchCoords = arrayOf(
            -4.95f to -4.95f, 4.95f to -4.95f,
            -4.95f to 4.95f,  4.95f to 4.95f,
            -5.15f to -1.55f, -5.15f to 1.55f,
            5.15f to -1.55f,  5.15f to 1.55f
        )
        for (i in torchCoords.indices) {
            val (tx, tz) = torchCoords[i]
            drawStreetBrazier(tx, groundY, tz, timeSec + i * 0.7f)
        }

        // 3. NORTH: Black Kingdom's Obsidian Citadel & Fortified Gatehouse (z < -6)
        val darkStone = ColorRgb(0.24f, 0.25f, 0.31f)
        val darkSpire = ColorRgb(0.16f, 0.14f, 0.22f)
        val darkBanner = ColorRgb(0.46f, 0.15f, 0.56f)
        val darkGlow = ColorRgb(0.95f, 0.48f, 0.85f)

        drawCityGatehouse(0f, groundY, -6.9f, yawDeg = 0f, stone = darkStone, banner = darkBanner, bannerWave = bannerWave)
        drawCastleWatchtower(-3.2f, groundY, -7.2f, height = 3.2f, radiusScale = 1.15f, stone = darkStone, roof = darkSpire, banner = darkBanner, bannerWave = bannerWave, windowGlow = darkGlow)
        drawCastleWatchtower(3.2f, groundY, -7.2f, height = 3.2f, radiusScale = 1.15f, stone = darkStone, roof = darkSpire, banner = darkBanner, bannerWave = bannerWave, windowGlow = darkGlow)
        // Central towering Obsidian Keep
        drawRoyalKeep(0f, groundY, -10.8f, stone = darkStone, roof = darkSpire, banner = darkBanner, windowGlow = darkGlow, bannerWave = bannerWave)
        // North fortress flanking walls
        drawWallSegment(-7.8f, groundY, -8.2f, length = 7.4f, yawDeg = 0f, stone = darkStone)
        drawWallSegment(7.8f, groundY, -8.2f, length = 7.4f, yawDeg = 0f, stone = darkStone)

        // 4. SOUTH: King Chess's White Royal Castle & Gatehouse (z > +6)
        val whiteStone = ColorRgb(0.84f, 0.80f, 0.72f)
        val royalRoof = ColorRgb(0.68f, 0.19f, 0.18f)
        val royalBanner = ColorRgb(0.82f, 0.18f, 0.20f)
        val warmWindow = ColorRgb(1.00f, 0.82f, 0.38f)

        drawCityGatehouse(0f, groundY, 6.9f, yawDeg = 180f, stone = whiteStone, banner = royalBanner, bannerWave = bannerWave)
        drawCastleWatchtower(-3.2f, groundY, 7.2f, height = 3.1f, radiusScale = 1.15f, stone = whiteStone, roof = royalRoof, banner = royalBanner, bannerWave = bannerWave, windowGlow = warmWindow)
        drawCastleWatchtower(3.2f, groundY, 7.2f, height = 3.1f, radiusScale = 1.15f, stone = whiteStone, roof = royalRoof, banner = royalBanner, bannerWave = bannerWave, windowGlow = warmWindow)
        // Central Royal Keep of King Chess
        drawRoyalKeep(0f, groundY, 10.8f, stone = whiteStone, roof = royalRoof, banner = royalBanner, windowGlow = warmWindow, bannerWave = bannerWave)
        drawWallSegment(-7.8f, groundY, 8.2f, length = 7.4f, yawDeg = 0f, stone = whiteStone)
        drawWallSegment(7.8f, groundY, 8.2f, length = 7.4f, yawDeg = 0f, stone = whiteStone)

        // 5. WEST DISTRICT: Chess-Scale Medieval Market Stalls, Fountain, Tavern & Half-Timbered Cottages
        val roofRed = ColorRgb(0.64f, 0.24f, 0.18f)
        val roofBlue = ColorRgb(0.24f, 0.32f, 0.44f)
        val roofBrown = ColorRgb(0.42f, 0.28f, 0.17f)
        val plasterWarm = ColorRgb(0.87f, 0.82f, 0.71f)
        val plasterGold = ColorRgb(0.84f, 0.77f, 0.62f)

        // Market stalls right beside the West avenue
        drawMarketStall(-5.9f, groundY, -3.1f, yawDeg = 90f, awningColor = ColorRgb(0.78f, 0.20f, 0.20f))
        drawMarketStall(-5.9f, groundY, 3.1f, yawDeg = 90f, awningColor = ColorRgb(0.20f, 0.48f, 0.64f))
        // Charming stone courtyard fountain at the West plaza
        drawTownFountain(-6.4f, groundY, 0f, timeSec)

        // Half-timbered medieval cottages & grand tavern (West Quarter)
        drawMedievalHouse(-8.4f, groundY, -4.6f, width = 2.0f, height = 1.9f, depth = 1.8f, yawDeg = 90f, plaster = plasterWarm, roof = roofRed)
        drawMedievalHouse(-8.6f, groundY, -2.1f, width = 2.2f, height = 2.3f, depth = 2.0f, yawDeg = 90f, plaster = plasterGold, roof = roofBlue)
        drawMedievalHouse(-8.5f, groundY, 2.3f, width = 2.4f, height = 2.5f, depth = 2.1f, yawDeg = 90f, plaster = plasterWarm, roof = roofRed) // Grand Chess Tavern
        drawMedievalHouse(-8.4f, groundY, 4.9f, width = 1.9f, height = 1.8f, depth = 1.7f, yawDeg = 90f, plaster = plasterGold, roof = roofBrown)
        drawMedievalHouse(-11.4f, groundY, -3.3f, width = 2.1f, height = 2.2f, depth = 2.0f, yawDeg = 0f, plaster = plasterWarm, roof = roofBlue)
        drawMedievalHouse(-11.4f, groundY, 0.2f, width = 2.2f, height = 2.0f, depth = 2.2f, yawDeg = 90f, plaster = plasterGold, roof = roofRed)
        drawMedievalHouse(-11.4f, groundY, 3.6f, width = 2.0f, height = 2.1f, depth = 1.9f, yawDeg = 0f, plaster = plasterWarm, roof = roofBrown)

        // 6. EAST DISTRICT: Knight Stables, Blacksmith Forge, Guildhalls & Houses
        drawMarketStall(5.9f, groundY, -3.1f, yawDeg = -90f, awningColor = ColorRgb(0.76f, 0.56f, 0.18f))
        drawBlacksmithForge(6.1f, groundY, 3.1f, timeSec)

        drawMedievalHouse(8.4f, groundY, -4.7f, width = 2.1f, height = 2.0f, depth = 1.8f, yawDeg = -90f, plaster = plasterGold, roof = roofBlue)
        drawMedievalHouse(8.6f, groundY, -2.0f, width = 2.3f, height = 2.4f, depth = 2.0f, yawDeg = -90f, plaster = plasterWarm, roof = roofRed)
        drawMedievalHouse(8.5f, groundY, 2.3f, width = 2.2f, height = 2.2f, depth = 2.0f, yawDeg = -90f, plaster = plasterGold, roof = roofBrown)
        drawMedievalHouse(8.4f, groundY, 4.9f, width = 2.0f, height = 1.8f, depth = 1.8f, yawDeg = -90f, plaster = plasterWarm, roof = roofBlue)
        drawMedievalHouse(11.4f, groundY, -3.4f, width = 2.1f, height = 2.3f, depth = 2.0f, yawDeg = 0f, plaster = plasterGold, roof = roofRed)
        drawMedievalHouse(11.4f, groundY, 0.1f, width = 2.3f, height = 2.6f, depth = 2.1f, yawDeg = -90f, plaster = plasterWarm, roof = roofBlue) // Royal Guildhall
        drawMedievalHouse(11.4f, groundY, 3.6f, width = 2.0f, height = 1.9f, depth = 1.9f, yawDeg = 0f, plaster = plasterGold, roof = roofRed)

        // 7. Miniature Medieval Trees dotting the city squares & castle gardens
        val treeCoords = arrayOf(
            -5.6f to -6.0f, 5.6f to -6.0f,
            -5.6f to 6.0f,  5.6f to 6.0f,
            -6.4f to -1.5f, -6.4f to 1.5f,
            6.4f to -1.5f,  6.4f to 1.5f,
            -10.2f to -6.5f, 10.2f to -6.5f,
            -10.2f to 6.5f,  10.2f to 6.5f
        )
        for (i in treeCoords.indices) {
            val (tx, tz) = treeCoords[i]
            drawMedievalTree(tx, groundY, tz, scale = 0.85f + (i % 3) * 0.16f)
        }

        // 8. Outer Fortified Medieval City Perimeter Walls & 4 Corner Watchtowers
        val wallStone = ColorRgb(0.56f, 0.53f, 0.48f)
        drawWallSegment(0f, groundY, -14.0f, length = 27.6f, yawDeg = 0f, stone = wallStone)
        drawWallSegment(0f, groundY, 14.0f, length = 27.6f, yawDeg = 0f, stone = wallStone)
        drawWallSegment(-14.0f, groundY, 0f, length = 27.6f, yawDeg = 90f, stone = wallStone)
        drawWallSegment(14.0f, groundY, 0f, length = 27.6f, yawDeg = 90f, stone = wallStone)

        drawCastleWatchtower(-13.8f, groundY, -13.8f, height = 3.8f, radiusScale = 1.35f, stone = wallStone, roof = darkSpire, banner = darkBanner, bannerWave = bannerWave, windowGlow = warmWindow)
        drawCastleWatchtower(13.8f, groundY, -13.8f, height = 3.8f, radiusScale = 1.35f, stone = wallStone, roof = darkSpire, banner = darkBanner, bannerWave = bannerWave, windowGlow = warmWindow)
        drawCastleWatchtower(-13.8f, groundY, 13.8f, height = 3.8f, radiusScale = 1.35f, stone = wallStone, roof = royalRoof, banner = royalBanner, bannerWave = bannerWave, windowGlow = warmWindow)
        drawCastleWatchtower(13.8f, groundY, 13.8f, height = 3.8f, radiusScale = 1.35f, stone = wallStone, roof = royalRoof, banner = royalBanner, bannerWave = bannerWave, windowGlow = warmWindow)
    }

    private fun drawWorldBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        emissive: Float = 0.04f,
        shininess: Float = 18f
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawMesh(boxMesh, r, g, b, 1f, emissive = emissive, shininess = shininess)
    }

    private fun drawStreetBrazier(x: Float, groundY: Float, z: Float, phase: Float) {
        // Carved stone pillar + iron bowl
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, groundY + 0.45f, z)
        Matrix.scaleM(modelMatrix, 0, 0.24f, 0.90f, 0.24f)
        drawMesh(cylinderMesh, 0.42f, 0.39f, 0.36f, 1f, emissive = 0.04f, shininess = 20f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, groundY + 0.94f, z)
        Matrix.scaleM(modelMatrix, 0, 0.34f, 0.14f, 0.34f)
        drawMesh(cylinderMesh, 0.18f, 0.17f, 0.20f, 1f, emissive = 0.04f, shininess = 48f)

        // Flickering warm flame
        val flicker = 0.88f + 0.14f * sin(phase * 8.5f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, groundY + 1.12f, z)
        Matrix.scaleM(modelMatrix, 0, 0.13f * flicker, 0.20f * flicker, 0.13f * flicker)
        drawMesh(sphereMesh, 1.0f, 0.72f, 0.22f, 0.94f, emissive = 0.92f, shininess = 8f)
    }

    private fun drawCityGatehouse(
        x: Float, groundY: Float, z: Float,
        yawDeg: Float,
        stone: ColorRgb,
        banner: ColorRgb,
        bannerWave: Float
    ) {
        Matrix.setIdentityM(pieceRootMat, 0)
        Matrix.translateM(pieceRootMat, 0, x, groundY, z)
        Matrix.rotateM(pieceRootMat, 0, yawDeg, 0f, 1f, 0f)

        // Arched stone gatehouse
        drawPart(pieceRootMat, archGateMesh, 0f, 0f, 0f, 3.6f, 2.6f, 1.5f, stone, 1f, 0.05f, 22f)
        // Raised iron portcullis teeth under the arch
        drawPart(pieceRootMat, boxMesh, 0f, 1.82f, 0f, 1.55f, 0.22f, 0.12f, ColorRgb(0.18f, 0.18f, 0.22f), 1f, 0.03f, 52f)
        // Flanking fluttering royal banners
        for (side in listOf(-1.25f, 1.25f)) {
            Matrix.setIdentityM(partMat, 0)
            Matrix.translateM(partMat, 0, side, 2.35f, 0.36f)
            Matrix.rotateM(partMat, 0, bannerWave, 1f, 0f, 0f)
            Matrix.multiplyMM(childMat, 0, pieceRootMat, 0, partMat, 0)
            drawPart(childMat, bannerFlagMesh, 0f, 0f, 0f, 0.65f, 1.05f, 1f, banner, 1f, 0.10f, 24f)
        }
    }

    private fun drawCastleWatchtower(
        x: Float, groundY: Float, z: Float,
        height: Float,
        radiusScale: Float,
        stone: ColorRgb,
        roof: ColorRgb,
        banner: ColorRgb,
        bannerWave: Float,
        windowGlow: ColorRgb
    ) {
        Matrix.setIdentityM(pieceRootMat, 0)
        Matrix.translateM(pieceRootMat, 0, x, groundY, z)

        // Stone crenellated watchtower
        drawPart(pieceRootMat, watchtowerMesh, 0f, 0f, 0f, radiusScale * 1.4f, height, radiusScale * 1.4f, stone, 1f, 0.05f, 24f)
        // Conical medieval spire roof
        drawPart(pieceRootMat, coneMesh, 0f, height * 0.98f, 0f, radiusScale * 1.22f, height * 0.56f, radiusScale * 1.22f, roof, 1f, 0.06f, 28f)
        // Glowing tower lantern window facing board center
        drawPart(pieceRootMat, boxMesh, 0f, height * 0.62f, 0f, radiusScale * 1.18f, 0.32f, 0.22f, windowGlow, 1f, 0.85f, 16f)
        drawPart(pieceRootMat, boxMesh, 0f, height * 0.62f, 0f, 0.22f, 0.32f, radiusScale * 1.18f, windowGlow, 1f, 0.85f, 16f)
        // Flagpole & pennant on roof peak
        val peakY = height * 1.54f
        drawPart(pieceRootMat, cylinderMesh, 0f, peakY + 0.32f, 0f, 0.04f, 0.65f, 0.04f, ColorRgb(0.85f, 0.72f, 0.32f), 1f, 0.10f, 64f)
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, 0.22f, peakY + 0.58f, 0f)
        Matrix.rotateM(partMat, 0, 90f, 0f, 0f, 1f)
        Matrix.rotateM(partMat, 0, bannerWave, 1f, 0f, 0f)
        Matrix.multiplyMM(childMat, 0, pieceRootMat, 0, partMat, 0)
        drawPart(childMat, bannerFlagMesh, 0f, 0f, 0f, 0.42f, 0.56f, 1f, banner, 1f, 0.12f, 24f)
    }

    private fun drawRoyalKeep(
        x: Float, groundY: Float, z: Float,
        stone: ColorRgb,
        roof: ColorRgb,
        banner: ColorRgb,
        windowGlow: ColorRgb,
        bannerWave: Float
    ) {
        Matrix.setIdentityM(pieceRootMat, 0)
        Matrix.translateM(pieceRootMat, 0, x, groundY, z)

        // Grand main palace keep body
        drawPart(pieceRootMat, boxMesh, 0f, 1.65f, 0f, 5.2f, 3.3f, 2.8f, stone, 1f, 0.05f, 22f)
        // Pitched royal hall roof
        drawPart(pieceRootMat, gabledRoofMesh, 0f, 3.30f, 0f, 5.4f, 1.55f, 3.0f, roof, 1f, 0.07f, 26f)
        // Tall central sovereign bell-tower rising from the keep
        drawPart(pieceRootMat, watchtowerMesh, 0f, 2.4f, 0f, 1.85f, 3.1f, 1.85f, stone, 1f, 0.06f, 24f)
        drawPart(pieceRootMat, coneMesh, 0f, 5.45f, 0f, 1.65f, 1.85f, 1.65f, roof, 1f, 0.08f, 32f)
        // Warm glowing grand hall windows
        for (wx in listOf(-1.6f, 0f, 1.6f)) {
            drawPart(pieceRootMat, boxMesh, wx, 1.85f, 0f, 0.48f, 0.95f, 2.86f, windowGlow, 1f, 0.85f, 16f)
        }
        // Royal spire banner
        drawPart(pieceRootMat, cylinderMesh, 0f, 7.65f, 0f, 0.05f, 0.85f, 0.05f, ColorRgb(0.94f, 0.78f, 0.30f), 1f, 0.14f, 72f)
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, 0.28f, 8.00f, 0f)
        Matrix.rotateM(partMat, 0, 90f, 0f, 0f, 1f)
        Matrix.rotateM(partMat, 0, bannerWave, 1f, 0f, 0f)
        Matrix.multiplyMM(childMat, 0, pieceRootMat, 0, partMat, 0)
        drawPart(childMat, bannerFlagMesh, 0f, 0f, 0f, 0.55f, 0.78f, 1f, banner, 1f, 0.16f, 24f)
    }

    private fun drawMedievalHouse(
        x: Float, groundY: Float, z: Float,
        width: Float, height: Float, depth: Float,
        yawDeg: Float,
        plaster: ColorRgb,
        roof: ColorRgb
    ) {
        val stoneBase = ColorRgb(0.46f, 0.43f, 0.39f)
        val oakTimber = ColorRgb(0.24f, 0.16f, 0.10f)
        val warmGlass = ColorRgb(1.00f, 0.80f, 0.36f)

        Matrix.setIdentityM(pieceRootMat, 0)
        Matrix.translateM(pieceRootMat, 0, x, groundY, z)
        Matrix.rotateM(pieceRootMat, 0, yawDeg, 0f, 1f, 0f)

        val lowerH = height * 0.45f
        val upperH = height * 0.55f

        // Ground floor medieval stone base
        drawPart(pieceRootMat, boxMesh, 0f, lowerH * 0.5f, 0f, width * 0.92f, lowerH, depth * 0.92f, stoneBase, 1f, 0.04f, 18f)
        // Arched wooden front door facing +Z (and -Z so visible from both sides)
        drawPart(pieceRootMat, boxMesh, 0f, lowerH * 0.42f, 0f, width * 0.28f, lowerH * 0.78f, depth * 0.96f, oakTimber, 1f, 0.03f, 16f)

        // Overhanging half-timbered upper story (authentic medieval jetty!)
        val upperCenterY = lowerH + upperH * 0.5f
        drawPart(pieceRootMat, boxMesh, 0f, upperCenterY, 0f, width, upperH, depth, plaster, 1f, 0.05f, 18f)
        // Dark oak timber frame horizontal & vertical beams
        drawPart(pieceRootMat, boxMesh, 0f, lowerH + 0.04f, 0f, width * 1.03f, 0.09f, depth * 1.03f, oakTimber, 1f, 0.02f, 14f)
        drawPart(pieceRootMat, boxMesh, 0f, height - 0.04f, 0f, width * 1.03f, 0.09f, depth * 1.03f, oakTimber, 1f, 0.02f, 14f)
        drawPart(pieceRootMat, boxMesh, -width * 0.47f, upperCenterY, 0f, 0.09f, upperH, depth * 1.03f, oakTimber, 1f, 0.02f, 14f)
        drawPart(pieceRootMat, boxMesh, width * 0.47f, upperCenterY, 0f, 0.09f, upperH, depth * 1.03f, oakTimber, 1f, 0.02f, 14f)

        // Warm glowing lantern-lit upstairs windows
        drawPart(pieceRootMat, boxMesh, -width * 0.22f, upperCenterY, 0f, 0.26f, 0.34f, depth * 1.04f, warmGlass, 1f, 0.85f, 12f)
        drawPart(pieceRootMat, boxMesh, width * 0.22f, upperCenterY, 0f, 0.26f, 0.34f, depth * 1.04f, warmGlass, 1f, 0.85f, 12f)

        // Steep gabled shingled medieval roof
        val roofH = height * 0.52f
        drawPart(pieceRootMat, gabledRoofMesh, 0f, height, 0f, width * 1.16f, roofH, depth * 1.12f, roof, 1f, 0.06f, 22f)

        // Cozy stone chimney rising out of the roof
        drawPart(pieceRootMat, boxMesh, width * 0.25f, height + roofH * 0.62f, -depth * 0.20f, 0.24f, roofH * 0.72f, 0.24f, stoneBase, 1f, 0.04f, 18f)
    }

    private fun drawMarketStall(x: Float, groundY: Float, z: Float, yawDeg: Float, awningColor: ColorRgb) {
        val wood = ColorRgb(0.36f, 0.24f, 0.14f)
        val cream = ColorRgb(0.92f, 0.88f, 0.76f)
        Matrix.setIdentityM(pieceRootMat, 0)
        Matrix.translateM(pieceRootMat, 0, x, groundY, z)
        Matrix.rotateM(pieceRootMat, 0, yawDeg, 0f, 1f, 0f)

        // Wooden counter & crates
        drawPart(pieceRootMat, boxMesh, 0f, 0.28f, 0f, 1.35f, 0.54f, 0.72f, wood, 1f, 0.03f, 16f)
        drawPart(pieceRootMat, boxMesh, -0.35f, 0.62f, 0f, 0.28f, 0.18f, 0.28f, ColorRgb(0.84f, 0.68f, 0.26f), 1f, 0.06f, 20f)
        drawPart(pieceRootMat, boxMesh, 0.28f, 0.62f, 0f, 0.30f, 0.18f, 0.28f, ColorRgb(0.76f, 0.26f, 0.22f), 1f, 0.06f, 20f)
        // 4 corner timber posts
        for (px in listOf(-0.62f, 0.62f)) {
            for (pz in listOf(-0.30f, 0.30f)) {
                drawPart(pieceRootMat, boxMesh, px, 0.72f, pz, 0.07f, 1.44f, 0.07f, wood, 1f, 0.02f, 12f)
            }
        }
        // Striped medieval cloth canopy awning
        drawPart(pieceRootMat, gabledRoofMesh, 0f, 1.38f, 0f, 1.50f, 0.38f, 0.92f, awningColor, 1f, 0.08f, 18f)
        drawPart(pieceRootMat, gabledRoofMesh, 0f, 1.40f, 0f, 0.54f, 0.38f, 0.94f, cream, 1f, 0.08f, 18f)
    }

    private fun drawTownFountain(x: Float, groundY: Float, z: Float, timeSec: Float) {
        val stone = ColorRgb(0.66f, 0.63f, 0.58f)
        val water = ColorRgb(0.32f, 0.72f, 0.92f)
        Matrix.setIdentityM(pieceRootMat, 0)
        Matrix.translateM(pieceRootMat, 0, x, groundY, z)

        // Outer stone basin
        drawPart(pieceRootMat, cylinderMesh, 0f, 0.22f, 0f, 1.55f, 0.44f, 1.55f, stone, 1f, 0.04f, 26f)
        // Shimmering water surface
        drawPart(pieceRootMat, cylinderMesh, 0f, 0.42f, 0f, 1.32f, 0.06f, 1.32f, water, 0.90f, 0.32f, 80f)
        // Center fountain pedestal & animated water jet
        drawPart(pieceRootMat, cylinderMesh, 0f, 0.64f, 0f, 0.34f, 0.88f, 0.34f, stone, 1f, 0.05f, 28f)
        val jetPulse = 0.92f + 0.12f * sin(timeSec * 6.5f)
        drawPart(pieceRootMat, sphereMesh, 0f, 1.18f, 0f, 0.16f * jetPulse, 0.22f * jetPulse, 0.16f * jetPulse, water, 0.88f, 0.55f, 72f)
    }

    private fun drawBlacksmithForge(x: Float, groundY: Float, z: Float, timeSec: Float) {
        val stone = ColorRgb(0.36f, 0.34f, 0.32f)
        val wood = ColorRgb(0.28f, 0.18f, 0.11f)
        Matrix.setIdentityM(pieceRootMat, 0)
        Matrix.translateM(pieceRootMat, 0, x, groundY, z)

        // Forge hearth & tall chimney
        drawPart(pieceRootMat, boxMesh, 0.20f, 0.45f, 0f, 0.90f, 0.90f, 0.95f, stone, 1f, 0.04f, 18f)
        drawPart(pieceRootMat, boxMesh, 0.32f, 1.25f, 0f, 0.45f, 1.65f, 0.48f, stone, 1f, 0.04f, 18f)
        // Glowing orange forge coals
        val coalGlow = 0.85f + 0.15f * sin(timeSec * 7.5f)
        drawPart(pieceRootMat, boxMesh, -0.18f, 0.56f, 0f, 0.32f, 0.22f, 0.48f, ColorRgb(1.0f, 0.42f * coalGlow, 0.10f), 1f, 0.92f, 12f)
        // Blacksmith anvil & wooden shelter roof
        drawPart(pieceRootMat, boxMesh, -0.58f, 0.22f, 0f, 0.28f, 0.34f, 0.22f, ColorRgb(0.18f, 0.19f, 0.22f), 1f, 0.04f, 64f)
        drawPart(pieceRootMat, boxMesh, -0.58f, 0.42f, 0f, 0.44f, 0.14f, 0.24f, ColorRgb(0.26f, 0.28f, 0.32f), 1f, 0.06f, 72f)
        drawPart(pieceRootMat, gabledRoofMesh, -0.10f, 1.32f, 0f, 1.65f, 0.42f, 1.35f, wood, 1f, 0.04f, 16f)
    }

    private fun drawMedievalTree(x: Float, groundY: Float, z: Float, scale: Float) {
        val trunk = ColorRgb(0.32f, 0.21f, 0.13f)
        val foliageDark = ColorRgb(0.18f, 0.38f, 0.18f)
        val foliageLight = ColorRgb(0.24f, 0.46f, 0.21f)
        Matrix.setIdentityM(pieceRootMat, 0)
        Matrix.translateM(pieceRootMat, 0, x, groundY, z)
        Matrix.scaleM(pieceRootMat, 0, scale, scale, scale)

        drawPart(pieceRootMat, cylinderMesh, 0f, 0.42f, 0f, 0.20f, 0.84f, 0.20f, trunk, 1f, 0.02f, 12f)
        drawPart(pieceRootMat, coneMesh, 0f, 0.64f, 0f, 1.05f, 0.95f, 1.05f, foliageDark, 1f, 0.04f, 14f)
        drawPart(pieceRootMat, coneMesh, 0f, 1.15f, 0f, 0.80f, 0.85f, 0.80f, foliageLight, 1f, 0.05f, 14f)
    }

    private fun drawWallSegment(
        x: Float, groundY: Float, z: Float,
        length: Float,
        yawDeg: Float,
        stone: ColorRgb
    ) {
        Matrix.setIdentityM(pieceRootMat, 0)
        Matrix.translateM(pieceRootMat, 0, x, groundY, z)
        Matrix.rotateM(pieceRootMat, 0, yawDeg, 0f, 1f, 0f)

        // Main curtain wall body
        drawPart(pieceRootMat, boxMesh, 0f, 0.95f, 0f, length, 1.90f, 0.68f, stone, 1f, 0.04f, 20f)
        // Battlement merlons spaced cleanly along the top parapet
        val merlonCount = (length / 1.15f).toInt().coerceIn(2, 24)
        val step = length / merlonCount
        for (i in 0 until merlonCount) {
            val mx = -length * 0.5f + (i + 0.5f) * step
            drawPart(pieceRootMat, boxMesh, mx, 2.02f, 0f, 0.42f, 0.26f, 0.72f, stone, 1f, 0.05f, 22f)
        }
    }

    private fun drawChessBoard(snap: Chess3DSnapshot, anim: PieceWalkAnimation?, timeSec: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, -0.15f, 0f)
        Matrix.scaleM(modelMatrix, 0, 8.85f, 0.28f, 8.85f)
        drawMesh(boxMesh, 0.27f, 0.17f, 0.10f, 1f, emissive = 0.03f, shininess = 28f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, -0.02f, 0f)
        Matrix.scaleM(modelMatrix, 0, 8.22f, 0.07f, 8.22f)
        drawMesh(boxMesh, 0.78f, 0.62f, 0.26f, 1f, emissive = 0.08f, shininess = 64f)

        val illuminatedTarget = anim?.move?.to ?: snap.stagedMove?.to
        val pulse = 0.5f + 0.5f * sin(timeSec * 4.5f)

        for (row in 0..7) {
            for (col in 0..7) {
                val sq = Square(row, col)
                val wPos = Math3D.boardToWorld(sq)
                val isLight = (row + col) % 2 == 0

                var r = if (isLight) 0.90f else 0.35f
                var g = if (isLight) 0.84f else 0.23f
                var b = if (isLight) 0.72f else 0.16f
                var emissive = 0.03f

                when {
                    sq == illuminatedTarget -> {
                        r = Math3D.lerp(0.32f, 0.55f, pulse)
                        g = Math3D.lerp(0.85f, 1.00f, pulse)
                        b = Math3D.lerp(0.55f, 0.74f, pulse)
                        emissive = 0.45f + 0.22f * pulse
                    }
                    sq == snap.selectedSquare -> {
                        r = 0.96f; g = 0.78f; b = 0.28f
                        emissive = 0.30f
                    }
                    sq == snap.checkedKingSquare -> {
                        r = 0.92f; g = 0.22f; b = 0.20f
                        emissive = 0.35f + 0.15f * pulse
                    }
                    sq == snap.lastMoveFrom || sq == snap.lastMoveTo -> {
                        r = Math3D.lerp(r, 0.85f, 0.32f)
                        g = Math3D.lerp(g, 0.74f, 0.32f)
                        b = Math3D.lerp(b, 0.32f, 0.32f)
                        emissive = 0.10f
                    }
                }

                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, wPos.x, 0.0f, wPos.z)
                Matrix.scaleM(modelMatrix, 0, 0.97f, 0.08f, 0.97f)
                drawMesh(boxMesh, r, g, b, 1f, emissive = emissive, shininess = 32f)

                if (sq == illuminatedTarget) {
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, wPos.x, 0.055f, wPos.z)
                    val ringScale = 0.38f + 0.06f * pulse
                    Matrix.scaleM(modelMatrix, 0, ringScale, 1f, ringScale)
                    drawMesh(discMesh, 0.80f, 1.0f, 0.82f, 0.65f, emissive = 0.85f, shininess = 8f)
                }
            }
        }
    }

    private fun drawPieces(
        snap: Chess3DSnapshot,
        anim: PieceWalkAnimation?,
        animProgress: Float,
        easedProgress: Float,
        movingWorldPos: Vec3?,
        timeSec: Float,
        dtSec: Float
    ) {
        val kingSquare = snap.pieces.entries.firstOrNull {
            it.value.color == PieceColor.WHITE && it.value.type == PieceType.KING
        }?.key

        val pointTargetWorld: Vec3? = when {
            anim != null && anim.piece.color == PieceColor.WHITE && anim.piece.type != PieceType.KING -> {
                movingWorldPos
            }
            snap.stagedMove != null && snap.pieces[snap.stagedMove.from]?.color == PieceColor.WHITE -> {
                val mover = snap.pieces[snap.stagedMove.from]
                if (mover?.type != PieceType.KING) Math3D.boardToWorld(snap.stagedMove.from)
                else Math3D.boardToWorld(snap.stagedMove.to)
            }
            snap.selectedSquare != null && snap.pieces[snap.selectedSquare]?.color == PieceColor.WHITE -> {
                val mover = snap.pieces[snap.selectedSquare]
                if (mover?.type != PieceType.KING) Math3D.boardToWorld(snap.selectedSquare) else null
            }
            else -> null
        }

        val desiredPointBlend = if (pointTargetWorld != null) 1f else 0f
        kingPointBlend = Math3D.lerp(kingPointBlend, desiredPointBlend, (dtSec * 6f).coerceIn(0.05f, 1f))

        if (kingSquare != null && pointTargetWorld != null) {
            val kingW = Math3D.boardToWorld(kingSquare)
            val targetYaw = Math3D.yawDegreesToward(kingW, pointTargetWorld)
            kingCurrentYaw = lerpAngleDeg(kingCurrentYaw, targetYaw, (dtSec * 7f).coerceIn(0.08f, 1f))
        } else {
            val shyIdleYaw = sin(timeSec * 0.9f) * 14f
            kingCurrentYaw = lerpAngleDeg(kingCurrentYaw, shyIdleYaw, (dtSec * 3.5f).coerceIn(0.05f, 1f))
        }

        val castlingRookSquares: Pair<Square, Square>? = if (anim != null) {
            when {
                anim.move.isCastleKingside -> Square(anim.move.from.row, 7) to Square(anim.move.from.row, 5)
                anim.move.isCastleQueenside -> Square(anim.move.from.row, 0) to Square(anim.move.from.row, 3)
                else -> null
            }
        } else null

        val animFromW = anim?.let { Math3D.boardToWorld(it.move.from) }
        val animToW = anim?.let { Math3D.boardToWorld(it.move.to) }

        for ((sq, piece) in snap.pieces) {
            if (anim != null && sq == anim.move.from) continue

            var worldPos = Math3D.boardToWorld(sq, y = 0.04f)
            var scale = 1.0f
            var alpha = 1.0f
            var leanRollDeg = 0f
            var leanPitchDeg = 0f
            var walkCycle = 0f
            var walkIntensity = 0f
            var extraYawDeg = if (piece.color == PieceColor.BLACK) 180f else 0f

            if (castlingRookSquares != null && sq == castlingRookSquares.first) {
                val rFrom = Math3D.boardToWorld(castlingRookSquares.first, y = 0.04f)
                val rTo = Math3D.boardToWorld(castlingRookSquares.second, y = 0.04f)
                worldPos = Math3D.lerpVec3(rFrom, rTo, easedProgress)
                walkCycle = easedProgress * 16f
                walkIntensity = 1f
            } else if (anim != null && anim.capturedSquare == sq) {
                // Captured warrior recoils backward and vanishes as the strike lands!
                if (animProgress > 0.72f) {
                    val vanishT = ((animProgress - 0.72f) / 0.28f).coerceIn(0f, 1f)
                    scale = (1f - vanishT * 0.85f).coerceAtLeast(0.05f)
                    alpha = (1f - vanishT).coerceIn(0f, 1f)
                    leanPitchDeg = vanishT * 62f
                }
            } else if (anim != null && movingWorldPos != null && animFromW != null && animToW != null) {
                // Neighboring warriors step aside on the board ("give plads til hinanden") with animated stepping legs!
                val (segDist, pushDir) = if (anim.piece.type == PieceType.KNIGHT) {
                    val corner = computeKnightCorner(anim.move.from, anim.move.to)
                    val leg1 = Math3D.distanceAndPushAwayFromSegmentXZ(worldPos, animFromW, corner)
                    val leg2 = Math3D.distanceAndPushAwayFromSegmentXZ(worldPos, corner, animToW)
                    if (leg1.first <= leg2.first) leg1 else leg2
                } else {
                    Math3D.distanceAndPushAwayFromSegmentXZ(worldPos, animFromW, animToW)
                }
                val liveDist = (Vec3(worldPos.x, 0f, worldPos.z) - Vec3(movingWorldPos.x, 0f, movingWorldPos.z)).length()
                if (segDist < 1.55f && liveDist < 2.25f) {
                    val proximity = ((1.55f - segDist) / 1.55f).coerceIn(0f, 1f)
                    val timing = ((2.25f - liveDist) / 1.45f).coerceIn(0f, 1f)
                    val sidestep = Math3D.smoothstep(proximity * timing) * 0.44f
                    worldPos = worldPos + Vec3(pushDir.x * sidestep, 0f, pushDir.z * sidestep)
                    leanRollDeg = -pushDir.x * sidestep * 30f
                    leanPitchDeg = pushDir.z * sidestep * 30f
                    walkCycle = timeSec * 11f + piece.id
                    walkIntensity = (sidestep / 0.44f).coerceIn(0f, 0.85f)
                }
            }

            val phase = piece.id * 0.83f
            val isKingChess = piece.color == PieceColor.WHITE && piece.type == PieceType.KING
            val isSelected = sq == snap.selectedSquare

            val breathY = 1.0f + sin(timeSec * 2.4f + phase) * 0.020f
            val swayDeg = if (isKingChess) {
                sin(timeSec * 1.7f) * (3.0f * (1f - kingPointBlend * 0.5f))
            } else {
                sin(timeSec * 1.9f + phase) * 1.8f
            }

            if (isKingChess) {
                extraYawDeg = kingCurrentYaw
            }

            drawCharacterPiece(
                piece = piece,
                worldPos = worldPos,
                yawDeg = extraYawDeg,
                leanPitchDeg = leanPitchDeg + swayDeg * 0.45f,
                leanRollDeg = leanRollDeg + swayDeg,
                scale = scale,
                breathY = breathY,
                alpha = alpha,
                isHighlighted = isSelected,
                walkCycle = walkCycle,
                walkIntensity = walkIntensity,
                attackSwing = 0f,
                kingPointProgress = if (isKingChess) kingPointBlend else 0f,
                timeSec = timeSec
            )
        }

        // Draw the actively walking / riding warrior firmly grounded on the chessboard!
        if (anim != null && movingWorldPos != null) {
            val fromW = Math3D.boardToWorld(anim.move.from)
            val toW = Math3D.boardToWorld(anim.move.to)
            val marchYaw = computeWalkHeadingYaw(anim, easedProgress)
            val distSquares = (toW - fromW).length().coerceAtLeast(1f)
            val walkCycle = easedProgress * (distSquares * 8.5f).coerceIn(10f, 28f)
            val stepRock = sin(walkCycle) * 3.8f
            val isKingChess = anim.piece.color == PieceColor.WHITE && anim.piece.type == PieceType.KING

            // Raise & slash weapon right as the warrior engages a captured enemy!
            val attackSwing = if (anim.capturedPiece != null && animProgress > 0.55f) {
                val strikeT = ((animProgress - 0.55f) / 0.35f).coerceIn(0f, 1f)
                sin(strikeT * PI.toFloat())
            } else {
                0f
            }

            drawCharacterPiece(
                piece = anim.piece,
                worldPos = movingWorldPos + Vec3(0f, 0.04f, 0f),
                yawDeg = marchYaw,
                leanPitchDeg = if (anim.piece.type == PieceType.KNIGHT) 2.5f else 5.0f,
                leanRollDeg = stepRock,
                scale = 1.03f,
                breathY = 1.0f,
                alpha = 1.0f,
                isHighlighted = true,
                walkCycle = walkCycle,
                walkIntensity = 1.0f,
                attackSwing = attackSwing,
                kingPointProgress = if (isKingChess) 0.4f else 0f,
                timeSec = timeSec
            )
        }
    }

    private fun drawCharacterPiece(
        piece: ChessPiece,
        worldPos: Vec3,
        yawDeg: Float,
        leanPitchDeg: Float,
        leanRollDeg: Float,
        scale: Float,
        breathY: Float,
        alpha: Float,
        isHighlighted: Boolean,
        walkCycle: Float,
        walkIntensity: Float,
        attackSwing: Float,
        kingPointProgress: Float,
        timeSec: Float
    ) {
        val palette = if (piece.color == PieceColor.WHITE) whitePalette else blackPalette
        val highlightGlow = if (isHighlighted) 0.16f else 0f

        // Ground shadow disc
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, worldPos.x, 0.046f, worldPos.z)
        val shadowRadius = if (piece.type == PieceType.KNIGHT) 0.42f else 0.34f
        Matrix.scaleM(modelMatrix, 0, shadowRadius * scale, 1f, shadowRadius * scale)
        drawMesh(discMesh, 0.02f, 0.02f, 0.03f, 0.42f * alpha, emissive = 0f, shininess = 4f)

        // Root matrix for this character
        Matrix.setIdentityM(pieceRootMat, 0)
        Matrix.translateM(pieceRootMat, 0, worldPos.x, worldPos.y, worldPos.z)
        Matrix.rotateM(pieceRootMat, 0, yawDeg, 0f, 1f, 0f)
        Matrix.rotateM(pieceRootMat, 0, leanPitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(pieceRootMat, 0, leanRollDeg, 0f, 0f, 1f)
        Matrix.scaleM(pieceRootMat, 0, scale, scale * breathY, scale)

        // Thin team plinth base under the feet so piece team & square alignment stay crisp
        drawPart(
            parent = pieceRootMat,
            mesh = cylinderMesh,
            tx = 0f, ty = 0.028f, tz = 0f,
            sx = if (piece.type == PieceType.KNIGHT) 0.68f else 0.56f,
            sy = 0.055f,
            sz = if (piece.type == PieceType.KNIGHT) 0.80f else 0.56f,
            color = palette.armor,
            alpha = alpha,
            emissive = 0.04f + highlightGlow,
            shininess = 44f
        )

        val idlePulse = sin(timeSec * 2.6f + piece.id * 0.9f)

        when (piece.type) {
            PieceType.PAWN -> drawPawnWarrior(palette, alpha, highlightGlow, walkCycle, walkIntensity, attackSwing, idlePulse)
            PieceType.ROOK -> drawRookJuggernaut(palette, alpha, highlightGlow, walkCycle, walkIntensity, attackSwing, idlePulse)
            PieceType.KNIGHT -> drawMountedKnight(palette, alpha, highlightGlow, walkCycle, walkIntensity, attackSwing, idlePulse)
            PieceType.BISHOP -> drawBishopCleric(palette, alpha, highlightGlow, walkCycle, walkIntensity, attackSwing, idlePulse)
            PieceType.QUEEN -> drawQueenChampion(palette, alpha, highlightGlow, walkCycle, walkIntensity, attackSwing, idlePulse)
            PieceType.KING -> drawKingSovereign(
                isKingChess = piece.color == PieceColor.WHITE,
                p = palette,
                alpha = alpha,
                highlightGlow = highlightGlow,
                walkCycle = walkCycle,
                walkIntensity = walkIntensity,
                attackSwing = attackSwing,
                kingPointProgress = kingPointProgress,
                idlePulse = idlePulse,
                timeSec = timeSec
            )
        }
    }

    /**
     * PAWN: Foot-soldier squire with articulated legs, armored tunic, kettle helmet,
     * kite shield on left arm, and spear/pike in right arm!
     */
    private fun drawPawnWarrior(
        p: FactionPalette,
        alpha: Float,
        glow: Float,
        walkCycle: Float,
        walkIntensity: Float,
        attackSwing: Float,
        idlePulse: Float
    ) {
        val legSwing = sin(walkCycle) * 32f * walkIntensity
        val armSwing = sin(walkCycle) * 24f * walkIntensity

        // Left & Right animated legs + leather boots
        drawLeg(p, xOffset = -0.095f, hipY = 0.34f, length = 0.28f, thickness = 0.095f, swingDeg = legSwing, alpha = alpha, glow = glow)
        drawLeg(p, xOffset = 0.095f, hipY = 0.34f, length = 0.28f, thickness = 0.095f, swingDeg = -legSwing, alpha = alpha, glow = glow)

        // Tunic skirt & armored torso
        drawPart(pieceRootMat, boxMesh, 0f, 0.49f, 0f, 0.28f, 0.32f, 0.19f, p.tunic, alpha, 0.04f + glow, 36f)
        // Team tabard stripe & belt
        drawPart(pieceRootMat, boxMesh, 0f, 0.40f, 0f, 0.30f, 0.055f, 0.21f, p.leather, alpha, 0.03f, 20f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.52f, -0.01f, 0.11f, 0.24f, 0.205f, p.cape, alpha, 0.06f + glow, 32f)
        // Shoulder pauldrons
        drawPart(pieceRootMat, sphereMesh, -0.17f, 0.62f, 0f, 0.075f, 0.075f, 0.075f, p.armor, alpha, 0.06f + glow, 56f)
        drawPart(pieceRootMat, sphereMesh, 0.17f, 0.62f, 0f, 0.075f, 0.075f, 0.075f, p.armor, alpha, 0.06f + glow, 56f)

        // Head + steel kettle helmet with wide brim
        drawPart(pieceRootMat, sphereMesh, 0f, 0.76f, 0f, 0.115f, 0.115f, 0.115f, p.skin, alpha, 0.04f, 24f)
        drawPart(pieceRootMat, cylinderMesh, 0f, 0.81f, 0f, 0.31f, 0.035f, 0.31f, p.armor, alpha, 0.08f + glow, 64f)
        drawPart(pieceRootMat, sphereMesh, 0f, 0.83f, 0f, 0.125f, 0.095f, 0.125f, p.armor, alpha, 0.08f + glow, 64f)

        // Left arm holding medieval shield
        drawArmWithAttachment(
            shoulderX = -0.19f, shoulderY = 0.60f,
            armPitchDeg = 22f - armSwing * 0.6f, armRollDeg = 10f,
            armLength = 0.25f, armThickness = 0.078f,
            sleeveColor = p.armor, handColor = p.skin, alpha = alpha, glow = glow
        ) { handMat ->
            Matrix.setIdentityM(weaponMat, 0)
            Matrix.translateM(weaponMat, 0, -0.06f, -0.04f, -0.05f)
            Matrix.rotateM(weaponMat, 0, 22f, 0f, 1f, 0f)
            Matrix.scaleM(weaponMat, 0, 1.05f, 1.05f, 1.05f)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(kiteShieldMesh, childMat, p.cape.r, p.cape.g, p.cape.b, alpha, 0.08f + glow, 48f)
        }

        // Right arm wielding foot-soldier spear (held upright-forward, thrusts straight ahead on capture!)
        val spearPitch = 28f + idlePulse * 3.5f + armSwing * 0.6f + attackSwing * 52f
        drawArmWithAttachment(
            shoulderX = 0.19f, shoulderY = 0.60f,
            armPitchDeg = spearPitch, armRollDeg = -8f,
            armLength = 0.25f, armThickness = 0.078f,
            sleeveColor = p.armor, handColor = p.skin, alpha = alpha, glow = glow
        ) { handMat ->
            Matrix.setIdentityM(weaponMat, 0)
            Matrix.rotateM(weaponMat, 0, -spearPitch - 16f - attackSwing * 72f, 1f, 0f, 0f)
            Matrix.scaleM(weaponMat, 0, 1.08f, 1.08f, 1.08f)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(spearMesh, childMat, p.blade.r, p.blade.g, p.blade.b, alpha, 0.10f + glow, 72f)
        }
    }

    /**
     * ROOK: Heavy fortress juggernaut with broad plate armor, castle-battlement tower helmet,
     * heavy boots, cape, and massive siege battle-axe!
     */
    private fun drawRookJuggernaut(
        p: FactionPalette,
        alpha: Float,
        glow: Float,
        walkCycle: Float,
        walkIntensity: Float,
        attackSwing: Float,
        idlePulse: Float
    ) {
        val legSwing = sin(walkCycle) * 26f * walkIntensity
        val armSwing = sin(walkCycle) * 20f * walkIntensity

        // Heavy armored legs
        drawLeg(p, xOffset = -0.125f, hipY = 0.36f, length = 0.30f, thickness = 0.125f, swingDeg = legSwing, alpha = alpha, glow = glow)
        drawLeg(p, xOffset = 0.125f, hipY = 0.36f, length = 0.30f, thickness = 0.125f, swingDeg = -legSwing, alpha = alpha, glow = glow)

        // Broad fortress chestplate & flowing back cape
        drawPart(pieceRootMat, boxMesh, 0f, 0.56f, 0f, 0.38f, 0.38f, 0.25f, p.armor, alpha, 0.06f + glow, 60f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.56f, -0.02f, 0.16f, 0.30f, 0.25f, p.trim, alpha, 0.08f + glow, 64f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.45f, 0.145f, 0.34f, 0.48f, 0.04f, p.cape, alpha, 0.05f + glow, 24f)

        // Crenellated fortress shoulder pauldrons (blocky tower look)
        drawPart(pieceRootMat, boxMesh, -0.23f, 0.72f, 0f, 0.14f, 0.14f, 0.18f, p.armor, alpha, 0.08f + glow, 60f)
        drawPart(pieceRootMat, boxMesh, 0.23f, 0.72f, 0f, 0.14f, 0.14f, 0.18f, p.armor, alpha, 0.08f + glow, 60f)

        // Tower-helmet head with 4 castle merlons on top!
        drawPart(pieceRootMat, cylinderMesh, 0f, 0.88f, 0f, 0.28f, 0.25f, 0.28f, p.armor, alpha, 0.08f + glow, 64f)
        // Visor slit
        drawPart(pieceRootMat, boxMesh, 0f, 0.87f, -0.135f, 0.16f, 0.04f, 0.03f, p.leather, alpha, 0.02f, 16f)
        // 4 Rook battlements atop the helmet
        for (i in 0..3) {
            val a = (i * PI * 0.5 + PI * 0.25).toFloat()
            drawPart(
                pieceRootMat, boxMesh,
                cos(a) * 0.10f, 1.04f, sin(a) * 0.10f,
                0.075f, 0.095f, 0.075f,
                p.trim, alpha, 0.10f + glow, 68f
            )
        }

        // Left armored bracing arm + small heavy tower buckler
        drawArmWithAttachment(
            shoulderX = -0.25f, shoulderY = 0.68f,
            armPitchDeg = 18f - armSwing * 0.5f, armRollDeg = 12f,
            armLength = 0.29f, armThickness = 0.105f,
            sleeveColor = p.armor, handColor = p.armor, alpha = alpha, glow = glow
        ) { handMat ->
            Matrix.setIdentityM(weaponMat, 0)
            Matrix.translateM(weaponMat, 0, -0.05f, -0.02f, -0.06f)
            Matrix.scaleM(weaponMat, 0, 0.95f, 1.25f, 1.1f)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(kiteShieldMesh, childMat, p.trim.r, p.trim.g, p.trim.b, alpha, 0.08f + glow, 60f)
        }

        // Right armored arm wielding the massive Siege Battle-Axe (raises & smashes down on capture!)
        val axePitch = 32f + idlePulse * 3f + armSwing * 0.5f + attackSwing * 78f
        drawArmWithAttachment(
            shoulderX = 0.25f, shoulderY = 0.68f,
            armPitchDeg = axePitch, armRollDeg = -10f,
            armLength = 0.29f, armThickness = 0.105f,
            sleeveColor = p.armor, handColor = p.armor, alpha = alpha, glow = glow
        ) { handMat ->
            Matrix.setIdentityM(weaponMat, 0)
            Matrix.rotateM(weaponMat, 0, -axePitch - 14f - attackSwing * 82f, 1f, 0f, 0f)
            Matrix.scaleM(weaponMat, 0, 1.15f, 1.15f, 1.15f)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(battleAxeMesh, childMat, p.blade.r, p.blade.g, p.blade.b, alpha, 0.10f + glow, 72f)
        }
    }

    /**
     * KNIGHT: Armored Knight riding a sculpted 4-legged galloping warhorse, holding a kite shield
     * and brandishing a gleaming medieval broadsword!
     */
    private fun drawMountedKnight(
        p: FactionPalette,
        alpha: Float,
        glow: Float,
        walkCycle: Float,
        walkIntensity: Float,
        attackSwing: Float,
        idlePulse: Float
    ) {
        val frontGallop = sin(walkCycle) * 34f * walkIntensity + idlePulse * 3f
        val rearGallop = -sin(walkCycle + 0.6f) * 32f * walkIntensity

        // === 1. THE WARHORSE ===
        // 4 articulated horse legs (front left/right, back left/right)
        drawHorseLeg(p, x = -0.13f, y = 0.42f, z = -0.22f, swingDeg = frontGallop, alpha = alpha, glow = glow)
        drawHorseLeg(p, x = 0.13f, y = 0.42f, z = -0.22f, swingDeg = frontGallop * 0.85f + 6f * walkIntensity, alpha = alpha, glow = glow)
        drawHorseLeg(p, x = -0.13f, y = 0.42f, z = 0.22f, swingDeg = rearGallop, alpha = alpha, glow = glow)
        drawHorseLeg(p, x = 0.13f, y = 0.42f, z = 0.22f, swingDeg = rearGallop * 0.85f - 6f * walkIntensity, alpha = alpha, glow = glow)

        // Horse barrel torso
        drawPart(pieceRootMat, boxMesh, 0f, 0.50f, 0f, 0.34f, 0.26f, 0.64f, p.horseCoat, alpha, 0.04f + glow, 36f)
        // Royal draped horse saddlecloth / caparison
        drawPart(pieceRootMat, boxMesh, 0f, 0.53f, 0.02f, 0.37f, 0.24f, 0.32f, p.cape, alpha, 0.08f + glow, 36f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.43f, 0.02f, 0.38f, 0.04f, 0.33f, p.trim, alpha, 0.10f + glow, 56f)

        // Horse neck, head, snout, ears & mane (angled proudly forward toward -Z!)
        val headBob = idlePulse * 4f + sin(walkCycle) * 6f * walkIntensity
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, 0f, 0.58f, -0.27f)
        Matrix.rotateM(partMat, 0, -24f + headBob, 1f, 0f, 0f)
        Matrix.multiplyMM(childMat, 0, pieceRootMat, 0, partMat, 0)

        // Neck
        drawPart(childMat, boxMesh, 0f, 0.14f, 0f, 0.18f, 0.34f, 0.20f, p.horseCoat, alpha, 0.04f + glow, 36f)
        // Flowing mane along back of neck
        drawPart(childMat, boxMesh, 0f, 0.16f, 0.10f, 0.07f, 0.32f, 0.08f, p.horseMane, alpha, 0.02f, 16f)
        // Horse head & brow armor plate
        drawPart(childMat, boxMesh, 0f, 0.31f, -0.09f, 0.16f, 0.16f, 0.28f, p.horseCoat, alpha, 0.05f + glow, 38f)
        drawPart(childMat, boxMesh, 0f, 0.33f, -0.15f, 0.11f, 0.11f, 0.18f, p.trim, alpha, 0.10f + glow, 68f)
        // Muzzle
        drawPart(childMat, boxMesh, 0f, 0.25f, -0.24f, 0.12f, 0.11f, 0.15f, p.horseCoat, alpha, 0.04f + glow, 30f)
        // Two alert horse ears
        drawPart(childMat, coneMesh, -0.055f, 0.38f, -0.01f, 0.055f, 0.11f, 0.055f, p.horseCoat, alpha, 0.04f, 24f)
        drawPart(childMat, coneMesh, 0.055f, 0.38f, -0.01f, 0.055f, 0.11f, 0.055f, p.horseCoat, alpha, 0.04f, 24f)

        // Animated swishing horse tail (+Z)
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, 0f, 0.56f, 0.32f)
        Matrix.rotateM(partMat, 0, -28f + idlePulse * 8f, 1f, 0f, 0f)
        Matrix.multiplyMM(childMat, 0, pieceRootMat, 0, partMat, 0)
        drawPart(childMat, boxMesh, 0f, -0.14f, 0.04f, 0.08f, 0.30f, 0.08f, p.horseMane, alpha, 0.02f, 16f)

        // === 2. THE ARMORED KNIGHT RIDER IN THE SADDLE ===
        // Rider legs straddling the horse
        drawPart(pieceRootMat, boxMesh, -0.19f, 0.56f, 0.02f, 0.085f, 0.24f, 0.11f, p.armor, alpha, 0.06f + glow, 56f)
        drawPart(pieceRootMat, boxMesh, 0.19f, 0.56f, 0.02f, 0.085f, 0.24f, 0.11f, p.armor, alpha, 0.06f + glow, 56f)
        drawPart(pieceRootMat, boxMesh, -0.19f, 0.43f, -0.01f, 0.09f, 0.07f, 0.14f, p.leather, alpha, 0.03f, 20f)
        drawPart(pieceRootMat, boxMesh, 0.19f, 0.43f, -0.01f, 0.09f, 0.07f, 0.14f, p.leather, alpha, 0.03f, 20f)

        // Rider armored torso & fluttering cape
        drawPart(pieceRootMat, boxMesh, 0f, 0.80f, 0.03f, 0.28f, 0.32f, 0.20f, p.armor, alpha, 0.08f + glow, 68f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.80f, 0.02f, 0.11f, 0.24f, 0.21f, p.trim, alpha, 0.10f + glow, 72f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.74f, 0.16f, 0.24f, 0.34f, 0.04f, p.cape, alpha, 0.07f + glow, 28f)

        // Rider shoulder pauldrons
        drawPart(pieceRootMat, sphereMesh, -0.17f, 0.92f, 0.03f, 0.075f, 0.075f, 0.075f, p.armor, alpha, 0.08f + glow, 68f)
        drawPart(pieceRootMat, sphereMesh, 0.17f, 0.92f, 0.03f, 0.075f, 0.075f, 0.075f, p.armor, alpha, 0.08f + glow, 68f)

        // Visored Knight Helmet + Bold Royal Crest Plume!
        drawPart(pieceRootMat, sphereMesh, 0f, 1.07f, 0.03f, 0.115f, 0.125f, 0.125f, p.armor, alpha, 0.10f + glow, 72f)
        drawPart(pieceRootMat, boxMesh, 0f, 1.06f, -0.09f, 0.13f, 0.035f, 0.03f, p.leather, alpha, 0.02f, 16f)
        // Flowing crest plume on helmet top
        drawPart(pieceRootMat, boxMesh, 0f, 1.21f, 0.05f, 0.055f, 0.14f, 0.19f, p.cape, alpha, 0.12f + glow, 36f)

        // Rider left arm holding royal Kite Shield
        drawArmWithAttachment(
            shoulderX = -0.19f, shoulderY = 0.90f, shoulderZ = 0.03f,
            armPitchDeg = 32f, armRollDeg = 14f,
            armLength = 0.24f, armThickness = 0.078f,
            sleeveColor = p.armor, handColor = p.armor, alpha = alpha, glow = glow
        ) { handMat ->
            Matrix.setIdentityM(weaponMat, 0)
            Matrix.translateM(weaponMat, 0, -0.06f, -0.02f, -0.06f)
            Matrix.rotateM(weaponMat, 0, 26f, 0f, 1f, 0f)
            Matrix.scaleM(weaponMat, 0, 1.15f, 1.15f, 1.15f)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(kiteShieldMesh, childMat, p.cape.r, p.cape.g, p.cape.b, alpha, 0.10f + glow, 52f)
        }

        // Rider right arm brandishing the gleaming Broadsword! (Held high & forward, slashes on capture!)
        val swordPitch = 52f + idlePulse * 5f + walkIntensity * 22f + attackSwing * 68f
        drawArmWithAttachment(
            shoulderX = 0.19f, shoulderY = 0.90f, shoulderZ = 0.03f,
            armPitchDeg = swordPitch, armRollDeg = -14f,
            armLength = 0.24f, armThickness = 0.078f,
            sleeveColor = p.armor, handColor = p.armor, alpha = alpha, glow = glow
        ) { handMat ->
            Matrix.setIdentityM(weaponMat, 0)
            Matrix.rotateM(weaponMat, 0, -swordPitch - 18f - attackSwing * 78f, 1f, 0f, 0f)
            Matrix.scaleM(weaponMat, 0, 1.15f, 1.15f, 1.15f)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(swordMesh, childMat, p.blade.r, p.blade.g, p.blade.b, alpha, 0.14f + glow, 80f)
        }
    }

    /**
     * BISHOP: Battle-cleric in flowing vestments & embroidered stole, pointed Bishop's Mitre,
     * striding legs beneath the robe, and a tall mystic crystal-topped staff!
     */
    private fun drawBishopCleric(
        p: FactionPalette,
        alpha: Float,
        glow: Float,
        walkCycle: Float,
        walkIntensity: Float,
        attackSwing: Float,
        idlePulse: Float
    ) {
        val legSwing = sin(walkCycle) * 28f * walkIntensity
        val armSwing = sin(walkCycle) * 20f * walkIntensity

        // Articulated legs stepping under the robe hem
        drawLeg(p, xOffset = -0.09f, hipY = 0.34f, length = 0.28f, thickness = 0.09f, swingDeg = legSwing, alpha = alpha, glow = glow)
        drawLeg(p, xOffset = 0.09f, hipY = 0.34f, length = 0.28f, thickness = 0.09f, swingDeg = -legSwing, alpha = alpha, glow = glow)

        // Flowing cleric robe & embroidered front stole
        drawPart(pieceRootMat, robeConeMesh, 0f, 0.18f, 0f, 0.56f, 0.62f, 0.52f, p.tunic, alpha, 0.05f + glow, 32f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.50f, -0.14f, 0.10f, 0.54f, 0.04f, p.cape, alpha, 0.08f + glow, 36f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.50f, -0.155f, 0.045f, 0.52f, 0.02f, p.trim, alpha, 0.10f + glow, 60f)

        // Head & unmistakable tall pointed Bishop's Mitre hat!
        drawPart(pieceRootMat, sphereMesh, 0f, 0.90f, 0f, 0.115f, 0.115f, 0.115f, p.skin, alpha, 0.04f, 24f)
        drawPart(pieceRootMat, cylinderMesh, 0f, 0.97f, 0f, 0.25f, 0.055f, 0.25f, p.trim, alpha, 0.10f + glow, 64f)
        drawPart(pieceRootMat, coneMesh, 0f, 0.99f, 0f, 0.24f, 0.30f, 0.26f, p.cape, alpha, 0.08f + glow, 40f)
        drawPart(pieceRootMat, sphereMesh, 0f, 1.30f, 0f, 0.048f, 0.048f, 0.048f, p.trim, alpha, 0.14f + glow, 72f)

        // Left robed arm raised gracefully
        drawArmWithAttachment(
            shoulderX = -0.18f, shoulderY = 0.74f,
            armPitchDeg = 24f - armSwing * 0.5f + idlePulse * 4f, armRollDeg = 14f,
            armLength = 0.26f, armThickness = 0.082f,
            sleeveColor = p.tunic, handColor = p.skin, alpha = alpha, glow = glow
        ) { _ -> }

        // Right robed arm wielding the ornate Battle-Cleric Mystic Staff!
        val staffPitch = 34f + idlePulse * 3.5f + armSwing * 0.4f + attackSwing * 58f
        drawArmWithAttachment(
            shoulderX = 0.18f, shoulderY = 0.74f,
            armPitchDeg = staffPitch, armRollDeg = -10f,
            armLength = 0.26f, armThickness = 0.082f,
            sleeveColor = p.tunic, handColor = p.skin, alpha = alpha, glow = glow
        ) { handMat ->
            val worldTilt = -staffPitch - 10f - attackSwing * 68f
            Matrix.setIdentityM(weaponMat, 0)
            Matrix.rotateM(weaponMat, 0, worldTilt, 1f, 0f, 0f)
            Matrix.scaleM(weaponMat, 0, 1.05f, 1.05f, 1.05f)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(clericStaffMesh, childMat, p.trim.r, p.trim.g, p.trim.b, alpha, 0.14f + glow, 72f)

            // Extra glowing mystic crystal orb inside the staff head!
            Matrix.setIdentityM(weaponMat, 0)
            Matrix.rotateM(weaponMat, 0, worldTilt, 1f, 0f, 0f)
            Matrix.translateM(weaponMat, 0, 0f, 0.85f, 0f)
            Matrix.scaleM(weaponMat, 0, 0.078f, 0.078f, 0.078f)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(sphereMesh, childMat, p.magicOrb.r, p.magicOrb.g, p.magicOrb.b, 0.95f * alpha, 0.85f, 40f)
        }
    }

    /**
     * QUEEN: Sovereign warrior-queen in regal armored gown & royal cape, radiant 5-point crown,
     * striding legs, parrying buckler, and gleaming tall royal longsword!
     */
    private fun drawQueenChampion(
        p: FactionPalette,
        alpha: Float,
        glow: Float,
        walkCycle: Float,
        walkIntensity: Float,
        attackSwing: Float,
        idlePulse: Float
    ) {
        val legSwing = sin(walkCycle) * 30f * walkIntensity
        val armSwing = sin(walkCycle) * 22f * walkIntensity

        // Striding armored legs
        drawLeg(p, xOffset = -0.10f, hipY = 0.36f, length = 0.30f, thickness = 0.095f, swingDeg = legSwing, alpha = alpha, glow = glow)
        drawLeg(p, xOffset = 0.10f, hipY = 0.36f, length = 0.30f, thickness = 0.095f, swingDeg = -legSwing, alpha = alpha, glow = glow)

        // Armored war-skirt + royal armored bodice + trailing royal cape
        drawPart(pieceRootMat, robeConeMesh, 0f, 0.20f, 0f, 0.56f, 0.44f, 0.50f, p.tunic, alpha, 0.06f + glow, 44f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.68f, 0f, 0.28f, 0.30f, 0.20f, p.armor, alpha, 0.08f + glow, 64f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.54f, 0.14f, 0.30f, 0.62f, 0.04f, p.cape, alpha, 0.08f + glow, 30f)
        // Golden royal pauldrons
        drawPart(pieceRootMat, sphereMesh, -0.17f, 0.80f, 0f, 0.075f, 0.075f, 0.075f, p.trim, alpha, 0.10f + glow, 72f)
        drawPart(pieceRootMat, sphereMesh, 0.17f, 0.80f, 0f, 0.075f, 0.075f, 0.075f, p.trim, alpha, 0.10f + glow, 72f)

        // Head + radiant spiked Queen's Coronet Crown
        drawPart(pieceRootMat, sphereMesh, 0f, 0.96f, 0f, 0.115f, 0.115f, 0.115f, p.skin, alpha, 0.04f, 24f)
        drawPart(pieceRootMat, cylinderMesh, 0f, 1.05f, 0f, 0.26f, 0.08f, 0.26f, p.trim, alpha, 0.14f + glow, 76f)
        for (i in 0 until 5) {
            val a = (2.0 * PI * i / 5.0).toFloat()
            drawPart(
                pieceRootMat, coneMesh,
                cos(a) * 0.105f, 1.09f, sin(a) * 0.105f,
                0.055f, 0.14f, 0.055f,
                p.trim, alpha, 0.16f + glow, 76f
            )
        }
        drawPart(pieceRootMat, sphereMesh, 0f, 1.24f, 0f, 0.052f, 0.052f, 0.052f, p.magicOrb, alpha, 0.55f, 64f)

        // Left arm with royal shield
        drawArmWithAttachment(
            shoulderX = -0.19f, shoulderY = 0.78f,
            armPitchDeg = 22f - armSwing * 0.6f, armRollDeg = 12f,
            armLength = 0.27f, armThickness = 0.078f,
            sleeveColor = p.armor, handColor = p.skin, alpha = alpha, glow = glow
        ) { handMat ->
            Matrix.setIdentityM(weaponMat, 0)
            Matrix.translateM(weaponMat, 0, -0.05f, -0.03f, -0.05f)
            Matrix.rotateM(weaponMat, 0, 20f, 0f, 1f, 0f)
            Matrix.scaleM(weaponMat, 0, 0.95f, 0.95f, 0.95f)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(kiteShieldMesh, childMat, p.trim.r, p.trim.g, p.trim.b, alpha, 0.12f + glow, 68f)
        }

        // Right arm wielding the gleaming Royal Longsword!
        val swordPitch = 40f + idlePulse * 4f + armSwing * 0.6f + attackSwing * 75f
        drawArmWithAttachment(
            shoulderX = 0.19f, shoulderY = 0.78f,
            armPitchDeg = swordPitch, armRollDeg = -12f,
            armLength = 0.27f, armThickness = 0.078f,
            sleeveColor = p.armor, handColor = p.skin, alpha = alpha, glow = glow
        ) { handMat ->
            Matrix.setIdentityM(weaponMat, 0)
            Matrix.rotateM(weaponMat, 0, -swordPitch - 16f - attackSwing * 80f, 1f, 0f, 0f)
            Matrix.scaleM(weaponMat, 0, 1.24f, 1.28f, 1.15f)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(swordMesh, childMat, p.blade.r, p.blade.g, p.blade.b, alpha, 0.16f + glow, 84f)
        }
    }

    /**
     * KING: Shy King Chess (White) & Dark Monarch (Black) with royal boots & legs, regal velvet cape,
     * cross-topped Sovereign Crown, defensive royal blade at left, and Royal Command Scepter in right arm
     * (which King Chess actively raises & points toward his chosen white subject!).
     */
    private fun drawKingSovereign(
        isKingChess: Boolean,
        p: FactionPalette,
        alpha: Float,
        highlightGlow: Float,
        walkCycle: Float,
        walkIntensity: Float,
        attackSwing: Float,
        kingPointProgress: Float,
        idlePulse: Float,
        timeSec: Float
    ) {
        val legSwing = sin(walkCycle) * 28f * walkIntensity
        val armSwing = sin(walkCycle) * 18f * walkIntensity

        // Royal legs & boots
        drawLeg(p, xOffset = -0.11f, hipY = 0.38f, length = 0.32f, thickness = 0.105f, swingDeg = legSwing, alpha = alpha, glow = highlightGlow)
        drawLeg(p, xOffset = 0.11f, hipY = 0.38f, length = 0.32f, thickness = 0.105f, swingDeg = -legSwing, alpha = alpha, glow = highlightGlow)

        // Regal doublet, golden royal sash, crimson/violet mantle cape
        drawPart(pieceRootMat, robeConeMesh, 0f, 0.24f, 0f, 0.56f, 0.38f, 0.48f, p.tunic, alpha, 0.06f + highlightGlow, 40f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.70f, 0f, 0.32f, 0.34f, 0.22f, p.tunic, alpha, 0.06f + highlightGlow, 44f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.70f, -0.01f, 0.13f, 0.32f, 0.23f, p.cape, alpha, 0.10f + highlightGlow, 36f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.54f, 0.155f, 0.36f, 0.68f, 0.045f, p.cape, alpha, 0.10f + highlightGlow, 32f)
        // Royal golden collar / mantle trim
        drawPart(pieceRootMat, cylinderMesh, 0f, 0.87f, 0f, 0.36f, 0.07f, 0.30f, p.trim, alpha, 0.14f + highlightGlow, 72f)

        // Head + tall Sovereign Crown topped with the Royal Cross!
        drawPart(pieceRootMat, sphereMesh, 0f, 1.02f, 0f, 0.125f, 0.125f, 0.125f, p.skin, alpha, 0.05f, 24f)
        // Subtle shy rosy cheeks on King Chess!
        if (isKingChess) {
            drawPart(pieceRootMat, sphereMesh, -0.065f, 1.00f, -0.10f, 0.032f, 0.022f, 0.02f, ColorRgb(0.95f, 0.52f, 0.52f), alpha, 0.15f, 16f)
            drawPart(pieceRootMat, sphereMesh, 0.065f, 1.00f, -0.10f, 0.032f, 0.022f, 0.02f, ColorRgb(0.95f, 0.52f, 0.52f), alpha, 0.15f, 16f)
        }
        // Sovereign Crown + Royal Cross
        drawPart(pieceRootMat, cylinderMesh, 0f, 1.14f, 0f, 0.29f, 0.12f, 0.29f, p.trim, alpha, 0.16f + highlightGlow, 76f)
        drawPart(pieceRootMat, sphereMesh, 0f, 1.20f, 0f, 0.12f, 0.07f, 0.12f, p.cape, alpha, 0.12f + highlightGlow, 40f)
        drawPart(pieceRootMat, boxMesh, 0f, 1.35f, 0f, 0.048f, 0.20f, 0.048f, p.trim, alpha, 0.18f + highlightGlow, 80f)
        drawPart(pieceRootMat, boxMesh, 0f, 1.38f, 0f, 0.15f, 0.048f, 0.048f, p.trim, alpha, 0.18f + highlightGlow, 80f)

        // Left arm (shyly tucked near his royal tunic for King Chess, holding a defensive royal shortsword!)
        val leftPitch = if (isKingChess) 24f + idlePulse * 3f else 22f - armSwing * 0.5f
        val leftRoll = if (isKingChess) -10f else 10f
        drawArmWithAttachment(
            shoulderX = -0.21f, shoulderY = 0.82f,
            armPitchDeg = leftPitch, armRollDeg = leftRoll,
            armLength = 0.27f, armThickness = 0.088f,
            sleeveColor = p.tunic, handColor = p.skin, alpha = alpha, glow = highlightGlow
        ) { handMat ->
            Matrix.setIdentityM(weaponMat, 0)
            Matrix.rotateM(weaponMat, 0, -leftPitch - 32f, 1f, 0f, 0f)
            Matrix.scaleM(weaponMat, 0, 0.72f, 0.72f, 0.72f)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(swordMesh, childMat, p.blade.r, p.blade.g, p.blade.b, alpha, 0.10f + highlightGlow, 76f)
        }

        // Right arm with Royal Command Scepter!
        // When King Chess points at his subject, arm raises straight forward (~88° pitch) and scepter aligns forward (-90° world)!
        val pointBob = sin(timeSec * 5.2f) * 5f * kingPointProgress
        val rightPitch = Math3D.lerp(
            26f + idlePulse * 3f + armSwing * 0.5f,
            88f + pointBob,
            kingPointProgress
        ) + attackSwing * 68f

        drawArmWithAttachment(
            shoulderX = 0.21f, shoulderY = 0.82f,
            armPitchDeg = rightPitch, armRollDeg = -8f * (1f - kingPointProgress),
            armLength = 0.28f, armThickness = 0.088f,
            sleeveColor = p.tunic, handColor = p.skin, alpha = alpha, glow = highlightGlow
        ) { handMat ->
            Matrix.setIdentityM(weaponMat, 0)
            val desiredWorldTilt = Math3D.lerp(-18f, -88f, kingPointProgress) - attackSwing * 62f
            Matrix.rotateM(weaponMat, 0, -rightPitch + desiredWorldTilt, 1f, 0f, 0f)
            Matrix.scaleM(weaponMat, 0, 1.12f, 1.12f, 1.12f)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(
                royalScepterMesh,
                childMat,
                p.trim.r, p.trim.g, p.trim.b,
                alpha,
                0.18f + 0.25f * kingPointProgress + highlightGlow,
                84f
            )
        }
    }

    // === SHARED ARTICULATED LIMB HELPERS ===

    private fun drawLeg(
        p: FactionPalette,
        xOffset: Float,
        hipY: Float,
        length: Float,
        thickness: Float,
        swingDeg: Float,
        alpha: Float,
        glow: Float
    ) {
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, xOffset, hipY, 0f)
        Matrix.rotateM(partMat, 0, swingDeg, 1f, 0f, 0f)
        Matrix.multiplyMM(childMat, 0, pieceRootMat, 0, partMat, 0)

        // Upper armored thigh/greave
        drawPart(childMat, cylinderMesh, 0f, -length * 0.45f, 0f, thickness, length * 0.78f, thickness, p.armor, alpha, 0.04f + glow, 48f)
        // Leather/armored boot pointing forward (-Z)
        drawPart(childMat, boxMesh, 0f, -length * 0.88f, -thickness * 0.26f, thickness * 1.06f, length * 0.26f, thickness * 1.55f, p.leather, alpha, 0.03f, 22f)
    }

    private fun drawHorseLeg(
        p: FactionPalette,
        x: Float,
        y: Float,
        z: Float,
        swingDeg: Float,
        alpha: Float,
        glow: Float
    ) {
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, x, y, z)
        Matrix.rotateM(partMat, 0, swingDeg, 1f, 0f, 0f)
        Matrix.multiplyMM(childMat, 0, pieceRootMat, 0, partMat, 0)

        drawPart(childMat, cylinderMesh, 0f, -0.17f, 0f, 0.088f, 0.34f, 0.088f, p.horseCoat, alpha, 0.04f + glow, 30f)
        // Dark hoof
        drawPart(childMat, cylinderMesh, 0f, -0.35f, 0f, 0.098f, 0.06f, 0.098f, p.leather, alpha, 0.02f, 24f)
    }

    private fun drawArmWithAttachment(
        shoulderX: Float,
        shoulderY: Float,
        shoulderZ: Float = 0f,
        armPitchDeg: Float,
        armRollDeg: Float,
        armLength: Float,
        armThickness: Float,
        sleeveColor: ColorRgb,
        handColor: ColorRgb,
        alpha: Float,
        glow: Float,
        drawWeapon: (handMatrix: FloatArray) -> Unit
    ) {
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, shoulderX, shoulderY, shoulderZ)
        Matrix.rotateM(partMat, 0, armPitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(partMat, 0, armRollDeg, 0f, 0f, 1f)
        Matrix.multiplyMM(armRootMat, 0, pieceRootMat, 0, partMat, 0)

        // Sleeve / armored arm cylinder hanging from shoulder down along -Y
        drawPart(armRootMat, cylinderMesh, 0f, -armLength * 0.48f, 0f, armThickness, armLength, armThickness, sleeveColor, alpha, 0.05f + glow, 48f)
        // Hand / gauntlet sphere at end of arm
        drawPart(armRootMat, sphereMesh, 0f, -armLength, 0f, armThickness * 0.62f, armThickness * 0.62f, armThickness * 0.62f, handColor, alpha, 0.05f, 36f)

        // Compute hand pivot matrix for weapons & shields
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, 0f, -armLength, 0f)
        Matrix.multiplyMM(handPivotMat, 0, armRootMat, 0, partMat, 0)
        drawWeapon(handPivotMat)
    }

    private fun drawPart(
        parent: FloatArray,
        mesh: GlMesh,
        tx: Float, ty: Float, tz: Float,
        sx: Float, sy: Float, sz: Float,
        color: ColorRgb,
        alpha: Float,
        emissive: Float,
        shininess: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, tx, ty, tz)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(combinedMat, 0, parent, 0, modelMatrix, 0)
        drawMeshWithMatrix(mesh, combinedMat, color.r, color.g, color.b, alpha, emissive, shininess)
    }

    /**
     * Draws luminous floating spheres ("svævende kugler") showing valid directions and destinations.
     */
    private fun drawFloatingDirectionSpheres(
        snap: Chess3DSnapshot,
        anim: PieceWalkAnimation?,
        timeSec: Float
    ) {
        if (anim != null) {
            val toW = Math3D.boardToWorld(anim.move.to)
            val hoverY = 1.55f + 0.12f * sin(timeSec * 5.5f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, toW.x, hoverY, toW.z)
            Matrix.scaleM(modelMatrix, 0, 0.18f, 0.18f, 0.18f)
            drawMesh(sphereMesh, 0.45f, 1.0f, 0.72f, 0.92f, emissive = 0.92f, shininess = 40f)
            return
        }

        val selectedSq = snap.selectedSquare ?: return
        val stagedDest = snap.stagedMove?.to
        val fromW = Math3D.boardToWorld(selectedSq)

        for (targetSq in snap.legalTargets) {
            val targetW = Math3D.boardToWorld(targetSq)
            val isStaged = targetSq == stagedDest
            val isCapture = snap.pieces[targetSq] != null
            val phase = (targetSq.row * 7 + targetSq.col) * 0.5f
            val hoverY = (if (isStaged) 1.02f else if (isCapture) 1.38f else 0.60f) + 0.10f * sin(timeSec * 3.8f + phase)
            val radius = if (isStaged) 0.20f else 0.135f

            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, targetW.x, hoverY, targetW.z)
            Matrix.scaleM(modelMatrix, 0, radius, radius, radius)

            when {
                isStaged -> drawMesh(sphereMesh, 0.40f, 1.0f, 0.68f, 0.96f, emissive = 0.95f, shininess = 48f)
                isCapture -> drawMesh(sphereMesh, 1.0f, 0.36f, 0.28f, 0.90f, emissive = 0.85f, shininess = 48f)
                else -> drawMesh(sphereMesh, 0.48f, 0.86f, 1.0f, 0.88f, emissive = 0.82f, shininess = 48f)
            }
        }

        if (stagedDest != null) {
            val destW = Math3D.boardToWorld(stagedDest)
            val dist = (destW - fromW).length()
            val dotCount = (dist * 2.8f).toInt().coerceIn(3, 10)
            val pieceType = snap.pieces[selectedSq]?.type ?: PieceType.PAWN

            for (i in 1 until dotCount) {
                val t = i.toFloat() / dotCount.toFloat()
                val p = computeGroundWalkPoint(selectedSq, stagedDest, pieceType, t)
                val hoverY = 0.52f + 0.06f * sin(timeSec * 5.2f - i * 0.7f)
                val pulseScale = 0.085f + 0.025f * sin(timeSec * 6.0f - i * 0.8f)

                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, p.x, hoverY, p.z)
                Matrix.scaleM(modelMatrix, 0, pulseScale, pulseScale, pulseScale)
                drawMesh(sphereMesh, 0.98f, 0.88f, 0.42f, 0.92f, emissive = 0.92f, shininess = 32f)
            }
        } else {
            val directionsShown = HashSet<Pair<Int, Int>>()
            for (targetSq in snap.legalTargets) {
                val dr = (targetSq.row - selectedSq.row).coerceIn(-1, 1)
                val dc = (targetSq.col - selectedSq.col).coerceIn(-1, 1)
                if (directionsShown.add(dr to dc)) {
                    val len = sqrt((dr * dr + dc * dc).toFloat()).coerceAtLeast(1f)
                    val guideX = fromW.x + (dc / len) * 0.54f
                    val guideZ = fromW.z + (dr / len) * 0.54f
                    val hoverY = 0.54f + 0.06f * sin(timeSec * 4.4f + dr + dc)

                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, guideX, hoverY, guideZ)
                    Matrix.scaleM(modelMatrix, 0, 0.068f, 0.068f, 0.068f)
                    drawMesh(sphereMesh, 0.98f, 0.84f, 0.36f, 0.88f, emissive = 0.85f, shininess = 32f)
                }
            }
        }
    }

    private fun drawMesh(
        mesh: GlMesh,
        r: Float,
        g: Float,
        b: Float,
        a: Float,
        emissive: Float,
        shininess: Float
    ) {
        drawMeshWithMatrix(mesh, modelMatrix, r, g, b, a, emissive, shininess)
    }

    private fun drawMeshWithMatrix(
        mesh: GlMesh,
        matrix: FloatArray,
        r: Float,
        g: Float,
        b: Float,
        a: Float,
        emissive: Float,
        shininess: Float
    ) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, matrix, 0)
        GLES20.glUniformMatrix4fv(uMvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uModelHandle, 1, false, matrix, 0)
        GLES20.glUniform4f(uColorHandle, r, g, b, a)
        GLES20.glUniform1f(uEmissiveHandle, emissive)
        GLES20.glUniform1f(uShininessHandle, shininess)

        GLES20.glEnableVertexAttribArray(aPositionHandle)
        GLES20.glVertexAttribPointer(aPositionHandle, 3, GLES20.GL_FLOAT, false, 0, mesh.vertexBuffer)

        GLES20.glEnableVertexAttribArray(aNormalHandle)
        GLES20.glVertexAttribPointer(aNormalHandle, 3, GLES20.GL_FLOAT, false, 0, mesh.normalBuffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)

        GLES20.glDisableVertexAttribArray(aPositionHandle)
        GLES20.glDisableVertexAttribArray(aNormalHandle)
    }

    private fun lerpAngleDeg(from: Float, to: Float, t: Float): Float {
        var diff = ((to - from + 540f) % 360f) - 180f
        if (diff < -180f) diff += 360f
        return from + diff * t
    }

    private fun createShaderProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        return prog
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        return shader
    }

    companion object {
        private const val VERTEX_SHADER = """
            uniform mat4 uMVP;
            uniform mat4 uModel;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            void main() {
                vec4 world = uModel * vec4(aPosition, 1.0);
                vWorldPos = world.xyz;
                vWorldNormal = normalize(mat3(uModel) * aNormal);
                gl_Position = uMVP * vec4(aPosition, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec4 uColor;
            uniform vec3 uLightDir;
            uniform vec3 uEyePos;
            uniform float uEmissive;
            uniform float uShininess;
            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            void main() {
                vec3 N = normalize(vWorldNormal);
                vec3 L = normalize(uLightDir);
                vec3 V = normalize(uEyePos - vWorldPos);
                vec3 H = normalize(L + V);

                float diff = max(dot(N, L), 0.0);
                float fill = max(dot(N, normalize(vec3(-0.5, 0.4, -0.6))), 0.0) * 0.30;
                float spec = pow(max(dot(N, H), 0.0), max(uShininess, 4.0)) * 0.34;
                float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * 0.16;

                vec3 ambient = uColor.rgb * (0.28 + uEmissive);
                vec3 diffuse = uColor.rgb * (diff * 0.78 + fill);
                vec3 specular = vec3(1.0, 0.95, 0.86) * (spec + rim);

                vec3 finalRgb = clamp(ambient + diffuse + specular, 0.0, 1.0);
                gl_FragColor = vec4(finalRgb, uColor.a);
            }
        """
    }
}
