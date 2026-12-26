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

    // Non-locked spawned walk camera, King focus, & hard-cut combat/spectator camera state
    @Volatile private var userCameraTouchSeq: Int = 0
    private var trackedAnimStartMs: Long = -1L
    private var animStartTouchSeq: Int = 0
    private var activeCameraShotId: Int = SHOT_NONE
    private var walkSpawnEye = Vec3(0f, 2.2f, 5.2f)
    private var combatCamEye = Vec3(0f, 1.4f, 2.2f)
    private var combatCamTarget = Vec3(0f, 0.65f, 0f)
    private var spectatorCamEye = Vec3(0f, 1.4f, 2.2f)
    private var spectatorCamTarget = Vec3(0f, 0.70f, 0f)
    private var kingCamEye = Vec3(0f, 1.4f, 2.2f)
    private var kingCamTarget = Vec3(0f, 0.85f, 0f)
    private var blackKingCurrentYaw = 180f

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
    private lateinit var classicPawnMesh: GlMesh
    private lateinit var classicRookMesh: GlMesh
    private lateinit var classicKnightMesh: GlMesh
    private lateinit var classicBishopMesh: GlMesh
    private lateinit var classicQueenMesh: GlMesh
    private lateinit var classicKingMesh: GlMesh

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
        userCameraTouchSeq++
    }

    fun orbitBy(deltaYawDeg: Float, deltaPitchDeg: Float) {
        orbitYawDeg = (orbitYawDeg + deltaYawDeg) % 360f
        orbitPitchDeg = (orbitPitchDeg + deltaPitchDeg).coerceIn(minPitchForDistance(orbitDistance), 78f)
        userCameraTouchSeq++
    }

    fun zoomBy(scaleFactor: Float) {
        if (scaleFactor > 0.01f) {
            orbitDistance = (orbitDistance / scaleFactor).coerceIn(2.6f, 24f)
            orbitPitchDeg = orbitPitchDeg.coerceIn(minPitchForDistance(orbitDistance), 78f)
            userCameraTouchSeq++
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
        classicPawnMesh = MeshBuilder.createClassicPawnMesh()
        classicRookMesh = MeshBuilder.createClassicRookMesh()
        classicKnightMesh = MeshBuilder.createClassicKnightMesh()
        classicBishopMesh = MeshBuilder.createClassicBishopMesh()
        classicQueenMesh = MeshBuilder.createClassicQueenMesh()
        classicKingMesh = MeshBuilder.createClassicKingMesh()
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
        val elapsedMs = if (anim != null) {
            (nowMs - anim.startTimeMs).coerceIn(0L, anim.durationMs)
        } else {
            0L
        }
        val movingWorldPos = if (anim != null) computeAttackerWorldPosition(anim, elapsedMs) else null

        updateCamera(snap, anim, elapsedMs, movingWorldPos, dtSec)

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
        drawCapturedSidelinePieces(snap)
        drawPieces(snap, anim, elapsedMs, movingWorldPos, timeSec, dtSec)
        drawFloatingDirectionSpheres(snap, anim, elapsedMs, timeSec)
    }

    private fun updateCamera(
        snap: Chess3DSnapshot,
        anim: PieceWalkAnimation?,
        elapsedMs: Long,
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

        if (anim == null || movingWorldPos == null) {
            trackedAnimStartMs = -1L
            activeCameraShotId = SHOT_NONE
            val desiredTarget = if (snap.stagedMove != null) {
                val focus = Math3D.lerpVec3(
                    Math3D.boardToWorld(snap.stagedMove.from),
                    Math3D.boardToWorld(snap.stagedMove.to),
                    0.5f
                )
                Math3D.lerpVec3(orbitTarget, focus + Vec3(0f, 0.35f, 0f), 0.22f)
            } else {
                orbitTarget
            }
            val followRate = (dtSec * 6.5f).coerceIn(0.08f, 1f)
            currentCamEye = Math3D.lerpVec3(currentCamEye, orbitEye, followRate)
            currentCamTarget = Math3D.lerpVec3(currentCamTarget, desiredTarget, followRate)
            return
        }

        val fromW = Math3D.boardToWorld(anim.move.from)
        val toW = Math3D.boardToWorld(anim.move.to)

        // Initialize per-animation camera anchor points once when a new move starts
        if (anim.startTimeMs != trackedAnimStartMs) {
            trackedAnimStartMs = anim.startTimeMs
            animStartTouchSeq = userCameraTouchSeq
            activeCameraShotId = SHOT_NONE

            val travelDir = (toW - fromW).let { v ->
                if (v.length() > 0.01f) v.normalized() else Vec3(0f, 0f, -1f)
            }
            val sideDir = Vec3(-travelDir.z, 0f, travelDir.x)
            val rawSpawn = fromW - travelDir * 2.75f + sideDir * 0.62f + Vec3(0f, 1.88f, 0f)
            val clampedX = rawSpawn.x.coerceIn(-5.45f, 5.45f)
            val clampedZ = rawSpawn.z.coerceIn(-5.75f, 5.75f)
            val clampShift = abs(rawSpawn.x - clampedX) + abs(rawSpawn.z - clampedZ)
            walkSpawnEye = Vec3(clampedX, rawSpawn.y + (clampShift * 0.22f).coerceAtMost(0.55f), clampedZ)
        }

        // === PHASE 1: KING COMMAND SHOT (camera focuses on the King processing & pointing!) ===
        if (anim.hasKingCommand && elapsedMs < anim.bowStartMs) {
            val kingSq = anim.commandingKingSquare!!
            val kingW = Math3D.boardToWorld(kingSq)
            if (activeCameraShotId != SHOT_KING) {
                activeCameraShotId = SHOT_KING
                animStartTouchSeq = userCameraTouchSeq

                val subjectW = if (anim.piece.type == PieceType.KING) toW else fromW
                val lookDir = (subjectW - kingW).let { v ->
                    val flat = Vec3(v.x, 0f, v.z)
                    if (flat.length() > 0.05f) flat.normalized() else Vec3(0f, 0f, if (anim.piece.color == PieceColor.WHITE) -1f else 1f)
                }
                val perpA = Vec3(-lookDir.z, 0f, lookDir.x)
                val perpB = Vec3(lookDir.z, 0f, -lookDir.x)
                val chosenSide = if ((kingW + perpA).length() <= (kingW + perpB).length()) perpA else perpB

                val rawKingEye = kingW + lookDir * 2.05f + chosenSide * 1.05f + Vec3(0f, 1.38f, 0f)
                kingCamEye = Vec3(
                    rawKingEye.x.coerceIn(-5.25f, 5.25f),
                    rawKingEye.y,
                    rawKingEye.z.coerceIn(-5.45f, 5.45f)
                )
                kingCamTarget = kingW + Vec3(0f, 0.88f, 0f)

                // Hard cut to the commanding King!
                currentCamEye = kingCamEye
                currentCamTarget = kingCamTarget
                return
            }

            if (userCameraTouchSeq != animStartTouchSeq) {
                val followRate = (dtSec * 8.0f).coerceIn(0.10f, 1f)
                currentCamEye = Math3D.lerpVec3(currentCamEye, orbitEye, followRate)
                currentCamTarget = Math3D.lerpVec3(currentCamTarget, orbitTarget, followRate)
            } else {
                currentCamEye = kingCamEye
                currentCamTarget = kingCamTarget
            }
            return
        }

        // === PHASE 4 & 5: COMBAT MODE (Duel -> Spectator Reaction -> Decisive Blow) & SIDELINE ===
        if (anim.isCaptureDuel && elapsedMs >= anim.combatStartMs) {
            val defenderW = Math3D.boardToWorld(anim.capturedSquare!!)
            val standPos = computeCombatStandPosition(anim)
            val duelMid = (standPos + defenderW) * 0.5f

            if (elapsedMs < anim.sidelineStartMs) {
                val combatT = ((elapsedMs - anim.combatStartMs).toFloat() / anim.combatDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                val desiredShot = when {
                    combatT < 0.36f -> SHOT_COMBAT_DUEL
                    combatT < 0.62f -> SHOT_SPECTATOR
                    else -> SHOT_COMBAT_FINISH
                }

                if (activeCameraShotId != desiredShot) {
                    activeCameraShotId = desiredShot
                    animStartTouchSeq = userCameraTouchSeq

                    // Precompute close-up duel framing
                    val duelAxis = (defenderW - standPos).let { v ->
                        if (v.length() > 0.01f) v.normalized() else Vec3(0f, 0f, -1f)
                    }
                    val perpA = Vec3(-duelAxis.z, 0f, duelAxis.x)
                    val perpB = Vec3(duelAxis.z, 0f, -duelAxis.x)
                    val sideDir = if ((duelMid + perpA).length() <= (duelMid + perpB).length()) perpA else perpB
                    val rawCombatEye = duelMid + sideDir * 2.30f - duelAxis * 0.28f + Vec3(0f, 1.24f, 0f)
                    combatCamEye = Vec3(
                        rawCombatEye.x.coerceIn(-5.25f, 5.25f),
                        rawCombatEye.y,
                        rawCombatEye.z.coerceIn(-5.45f, 5.45f)
                    )
                    combatCamTarget = duelMid + Vec3(0f, 0.66f, 0f)

                    if (desiredShot == SHOT_SPECTATOR) {
                        val specSq = findBestSpectatorSquare(snap, anim, duelMid)
                        if (specSq != null) {
                            val specW = Math3D.boardToWorld(specSq)
                            val toDuel = (duelMid - specW).let { v ->
                                val flat = Vec3(v.x, 0f, v.z)
                                if (flat.length() > 0.05f) flat.normalized() else Vec3(0f, 0f, -1f)
                            }
                            val sPerpA = Vec3(-toDuel.z, 0f, toDuel.x)
                            val sPerpB = Vec3(toDuel.z, 0f, -toDuel.x)
                            val sSide = if ((specW + sPerpA).length() <= (specW + sPerpB).length()) sPerpA else sPerpB
                            val rawSpecEye = specW + toDuel * 1.85f + sSide * 1.15f + Vec3(0f, 1.22f, 0f)
                            spectatorCamEye = Vec3(
                                rawSpecEye.x.coerceIn(-5.25f, 5.25f),
                                rawSpecEye.y,
                                rawSpecEye.z.coerceIn(-5.45f, 5.45f)
                            )
                            spectatorCamTarget = specW + Vec3(0f, 0.70f, 0f)
                            currentCamEye = spectatorCamEye
                            currentCamTarget = spectatorCamTarget
                        } else {
                            currentCamEye = combatCamEye
                            currentCamTarget = combatCamTarget
                        }
                    } else {
                        currentCamEye = combatCamEye
                        currentCamTarget = combatCamTarget
                    }
                    return
                }

                if (userCameraTouchSeq != animStartTouchSeq) {
                    val followRate = (dtSec * 8.0f).coerceIn(0.10f, 1f)
                    currentCamEye = Math3D.lerpVec3(currentCamEye, orbitEye, followRate)
                    currentCamTarget = Math3D.lerpVec3(currentCamTarget, orbitTarget, followRate)
                    return
                }

                if (desiredShot == SHOT_SPECTATOR) {
                    currentCamEye = spectatorCamEye
                    currentCamTarget = spectatorCamTarget
                } else {
                    // Subtle impact micro-shake right on the decisive winning blow (0.72..0.86)
                    val shake = if (combatT in 0.72f..0.86f) {
                        val s = sin(((combatT - 0.72f) / 0.14f) * PI.toFloat())
                        sin(combatT * 190f) * 0.045f * s
                    } else {
                        0f
                    }
                    currentCamEye = combatCamEye + Vec3(shake, abs(shake) * 0.6f, -shake)
                    currentCamTarget = combatCamTarget
                }
            } else {
                // Post-combat: hold close-up while loser transforms to regular piece, then widen as kingdom watches them fly to the side!
                if (userCameraTouchSeq != animStartTouchSeq) {
                    val followRate = (dtSec * 8.0f).coerceIn(0.10f, 1f)
                    currentCamEye = Math3D.lerpVec3(currentCamEye, orbitEye, followRate)
                    currentCamTarget = Math3D.lerpVec3(currentCamTarget, orbitTarget, followRate)
                    return
                }
                val postT = ((elapsedMs - anim.sidelineStartMs).toFloat() / anim.sidelineDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                if (postT < 0.38f) {
                    currentCamEye = combatCamEye
                    currentCamTarget = Math3D.lerpVec3(combatCamTarget, defenderW + Vec3(0f, 0.52f, 0f), (dtSec * 6f).coerceIn(0.08f, 1f))
                } else {
                    val widenT = Math3D.smoothstep(((postT - 0.38f) / 0.62f).coerceIn(0f, 1f))
                    val capturedPiece = anim.capturedPiece!!
                    val existingCount = if (capturedPiece.color == PieceColor.BLACK) snap.capturedByWhite.size else snap.capturedByBlack.size
                    val sidelineSlot = capturedSlotWorldPos(capturedPiece.color, existingCount)
                    val wideTarget = Math3D.lerpVec3(sidelineSlot + Vec3(0f, 0.42f, 0f), orbitTarget, 0.50f)
                    currentCamEye = Math3D.lerpVec3(combatCamEye, orbitEye, widenT)
                    currentCamTarget = Math3D.lerpVec3(defenderW + Vec3(0f, 0.52f, 0f), wideTarget, widenT)
                }
            }
            return
        }

        // === PHASE 2 & 3: POLITE BOW/KNEEL + WALK PHASE (Spawn behind piece, NOT locked!) ===
        if (activeCameraShotId != SHOT_WALK_SPAWN) {
            activeCameraShotId = SHOT_WALK_SPAWN
            animStartTouchSeq = userCameraTouchSeq
            currentCamEye = walkSpawnEye
            currentCamTarget = Math3D.lerpVec3(
                fromW + Vec3(0f, 0.72f, 0f),
                toW + Vec3(0f, 0.48f, 0f),
                0.22f
            )
            return
        }

        if (userCameraTouchSeq != animStartTouchSeq) {
            val followRate = (dtSec * 8.0f).coerceIn(0.10f, 1f)
            currentCamEye = Math3D.lerpVec3(currentCamEye, orbitEye, followRate)
            currentCamTarget = Math3D.lerpVec3(currentCamTarget, orbitTarget, followRate)
        } else {
            // Stay planted at spawned vantage behind piece (not locked moving with it!) while gently watching it bow & stride forward
            currentCamEye = walkSpawnEye
            val lookPoint = movingWorldPos + Vec3(0f, 0.68f, 0f)
            currentCamTarget = Math3D.lerpVec3(currentCamTarget, lookPoint, (dtSec * 7.5f).coerceIn(0.10f, 1f))
        }
    }

    /**
     * Picks the best waiting piece on the board to star in the Combat Mode spectator reaction shot.
     */
    private fun findBestSpectatorSquare(snap: Chess3DSnapshot, anim: PieceWalkAnimation, duelMid: Vec3): Square? {
        var bestSq: Square? = null
        var bestScore = Float.MAX_VALUE
        for ((sq, piece) in snap.pieces) {
            if (sq == anim.move.from || sq == anim.capturedSquare) continue
            val w = Math3D.boardToWorld(sq)
            val dist = (w - duelMid).length()
            if (dist < 1.15f) continue // Avoid overlapping the duelists themselves
            // Slight preference for mid-range spectators (1.6..4.2 units away) and for the defender's worried kingdom!
            val distPenalty = abs(dist - 2.4f)
            val kingdomBonus = if (anim.capturedPiece != null && piece.color == anim.capturedPiece.color) -0.45f else 0f
            val score = distPenalty + kingdomBonus
            if (score < bestScore) {
                bestScore = score
                bestSq = sq
            }
        }
        if (bestSq != null) return bestSq
        return snap.pieces.keys.firstOrNull { it != anim.move.from && it != anim.capturedSquare }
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
     * Where an attacking warrior stops right in front of the defending warrior to fight in Combat Mode.
     */
    private fun computeCombatStandPosition(anim: PieceWalkAnimation): Vec3 {
        val defenderSq = anim.capturedSquare ?: anim.move.to
        val defenderW = Math3D.boardToWorld(defenderSq)
        val approachOrigin = if (anim.piece.type == PieceType.KNIGHT) {
            computeKnightCorner(anim.move.from, anim.move.to)
        } else {
            Math3D.boardToWorld(anim.move.from)
        }
        val approachDir = (defenderW - approachOrigin).let { v ->
            if (v.length() > 0.01f) v.normalized() else Vec3(0f, 0f, -1f)
        }
        val standDist = if (anim.piece.type == PieceType.KNIGHT || anim.capturedPiece?.type == PieceType.KNIGHT) {
            0.78f
        } else {
            0.64f
        }
        return defenderW - approachDir * standDist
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

    private fun computeWalkPointToTarget(from: Square, destWorld: Vec3, pieceType: PieceType, toSquare: Square, t: Float): Vec3 {
        val fromW = Math3D.boardToWorld(from)
        val clamped = t.coerceIn(0f, 1f)
        if (pieceType != PieceType.KNIGHT) {
            return Math3D.lerpVec3(fromW, destWorld, clamped)
        }
        val corner = computeKnightCorner(from, toSquare)
        val u = 1f - clamped
        val x = u * u * fromW.x + 2f * u * clamped * corner.x + clamped * clamped * destWorld.x
        val z = u * u * fromW.z + 2f * u * clamped * corner.z + clamped * clamped * destWorld.z
        return Vec3(x, 0f, z)
    }

    private fun computeAttackerWorldPosition(anim: PieceWalkAnimation, elapsedMs: Long): Vec3 {
        val fromW = Math3D.boardToWorld(anim.move.from)
        // Stay standing at starting square during King Command and Polite Bow/Kneel!
        if (elapsedMs < anim.walkStartMs) {
            return fromW
        }
        val walkElapsed = (elapsedMs - anim.walkStartMs).coerceAtLeast(0L)
        if (!anim.isCaptureDuel) {
            val walkT = (walkElapsed.toFloat() / anim.walkDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            return computeGroundWalkPoint(anim.move.from, anim.move.to, anim.piece.type, Math3D.easeInOutCubic(walkT))
        }
        val standPos = computeCombatStandPosition(anim)
        val toW = Math3D.boardToWorld(anim.move.to)
        return when {
            elapsedMs < anim.combatStartMs -> {
                val walkT = (walkElapsed.toFloat() / anim.walkDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                computeWalkPointToTarget(anim.move.from, standPos, anim.piece.type, anim.move.to, Math3D.easeInOutCubic(walkT))
            }
            elapsedMs < anim.sidelineStartMs -> {
                // During Combat Mode, lunge forward right on the decisive winning blow (0.64..0.92)!
                val combatT = ((elapsedMs - anim.combatStartMs).toFloat() / anim.combatDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                val defenderW = Math3D.boardToWorld(anim.capturedSquare!!)
                val duelDir = (defenderW - standPos).let { v ->
                    if (v.length() > 0.01f) v.normalized() else Vec3(0f, 0f, -1f)
                }
                val lunge = if (combatT in 0.64f..0.92f) {
                    sin(((combatT - 0.64f) / 0.28f) * PI.toFloat()) * 0.20f
                } else {
                    0f
                }
                standPos + duelDir * lunge
            }
            else -> {
                // Victor steps forward onto the conquered square while the loser transforms & leaves!
                val postT = ((elapsedMs - anim.sidelineStartMs).toFloat() / anim.sidelineDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                val stepT = Math3D.easeInOutCubic(((postT - 0.18f) / 0.44f).coerceIn(0f, 1f))
                Math3D.lerpVec3(standPos, toW, stepT)
            }
        }
    }

    private fun computeWalkHeadingYaw(anim: PieceWalkAnimation, walkT: Float): Float {
        val targetWorld = if (anim.isCaptureDuel) computeCombatStandPosition(anim) else Math3D.boardToWorld(anim.move.to)
        val t0 = (walkT - 0.02f).coerceAtLeast(0f)
        val t1 = (walkT + 0.02f).coerceAtMost(1f)
        val p0 = computeWalkPointToTarget(anim.move.from, targetWorld, anim.piece.type, anim.move.to, t0)
        val p1 = computeWalkPointToTarget(anim.move.from, targetWorld, anim.piece.type, anim.move.to, t1)
        return Math3D.yawDegreesToward(p0, p1)
    }

    /**
     * Exact world position on the wooden sideline trays where defeated regular chess pieces sit.
     * - Black pieces captured by White sit on the East (+X) tray.
     * - White pieces captured by Black sit on the West (-X) tray.
     */
    private fun capturedSlotWorldPos(capturedColor: PieceColor, index: Int): Vec3 {
        val clampedIndex = index.coerceIn(0, 15)
        val col = clampedIndex / 8
        val row = clampedIndex % 8
        return if (capturedColor == PieceColor.BLACK) {
            val x = if (col == 0) 4.72f else 5.20f
            val z = 3.15f - row * 0.90f
            Vec3(x, SIDELINE_SURFACE_Y, z)
        } else {
            val x = if (col == 0) -4.72f else -5.20f
            val z = -3.15f + row * 0.90f
            Vec3(x, SIDELINE_SURFACE_Y, z)
        }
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

        // 2. 8 Flickering Medieval Street Braziers / Torches framing the chessboard & sideline trays
        val torchCoords = arrayOf(
            -5.55f to -4.95f, 5.55f to -4.95f,
            -5.55f to 4.95f,  5.55f to 4.95f,
            -4.96f to -4.25f, -4.96f to 4.25f,
            4.96f to -4.25f,  4.96f to 4.25f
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

        // Market stalls right beside the West avenue (clear of the captured-piece sideline tray)
        drawMarketStall(-6.22f, groundY, -3.1f, yawDeg = 90f, awningColor = ColorRgb(0.78f, 0.20f, 0.20f))
        drawMarketStall(-6.22f, groundY, 3.1f, yawDeg = 90f, awningColor = ColorRgb(0.20f, 0.48f, 0.64f))
        // Charming stone courtyard fountain at the West plaza
        drawTownFountain(-6.55f, groundY, 0f, timeSec)

        // Half-timbered medieval cottages & grand tavern (West Quarter)
        drawMedievalHouse(-8.4f, groundY, -4.6f, width = 2.0f, height = 1.9f, depth = 1.8f, yawDeg = 90f, plaster = plasterWarm, roof = roofRed)
        drawMedievalHouse(-8.6f, groundY, -2.1f, width = 2.2f, height = 2.3f, depth = 2.0f, yawDeg = 90f, plaster = plasterGold, roof = roofBlue)
        drawMedievalHouse(-8.5f, groundY, 2.3f, width = 2.4f, height = 2.5f, depth = 2.1f, yawDeg = 90f, plaster = plasterWarm, roof = roofRed) // Grand Chess Tavern
        drawMedievalHouse(-8.4f, groundY, 4.9f, width = 1.9f, height = 1.8f, depth = 1.7f, yawDeg = 90f, plaster = plasterGold, roof = roofBrown)
        drawMedievalHouse(-11.4f, groundY, -3.3f, width = 2.1f, height = 2.2f, depth = 2.0f, yawDeg = 0f, plaster = plasterWarm, roof = roofBlue)
        drawMedievalHouse(-11.4f, groundY, 0.2f, width = 2.2f, height = 2.0f, depth = 2.2f, yawDeg = 90f, plaster = plasterGold, roof = roofRed)
        drawMedievalHouse(-11.4f, groundY, 3.6f, width = 2.0f, height = 2.1f, depth = 1.9f, yawDeg = 0f, plaster = plasterWarm, roof = roofBrown)

        // 6. EAST DISTRICT: Knight Stables, Blacksmith Forge, Guildhalls & Houses
        drawMarketStall(6.22f, groundY, -3.1f, yawDeg = -90f, awningColor = ColorRgb(0.76f, 0.56f, 0.18f))
        drawBlacksmithForge(6.38f, groundY, 3.1f, timeSec)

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

        // Wooden sideline trays beside West (-X) and East (+X) edges where defeated regular pieces sit
        for (sideSign in listOf(-1f, 1f)) {
            val trayX = sideSign * 4.96f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, trayX, -0.15f, 0f)
            Matrix.scaleM(modelMatrix, 0, 0.96f, 0.22f, 7.72f)
            drawMesh(boxMesh, 0.24f, 0.15f, 0.09f, 1f, emissive = 0.03f, shininess = 26f)

            // Thin antique-gold border trim inset along the sideline tray top
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, trayX, -0.042f, 0f)
            Matrix.scaleM(modelMatrix, 0, 0.88f, 0.014f, 7.56f)
            drawMesh(boxMesh, 0.44f, 0.34f, 0.20f, 1f, emissive = 0.04f, shininess = 34f)
        }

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

    /**
     * Renders all previously defeated pieces sitting to the side of the board as regular carved chess pieces.
     */
    private fun drawCapturedSidelinePieces(snap: Chess3DSnapshot) {
        for (i in snap.capturedByWhite.indices) {
            val piece = snap.capturedByWhite[i]
            val slotPos = capturedSlotWorldPos(PieceColor.BLACK, i)
            drawClassicRegularPiece(piece, slotPos, yawDeg = -90f, scale = 0.92f, alpha = 1f, glow = 0f)
        }
        for (i in snap.capturedByBlack.indices) {
            val piece = snap.capturedByBlack[i]
            val slotPos = capturedSlotWorldPos(PieceColor.WHITE, i)
            drawClassicRegularPiece(piece, slotPos, yawDeg = 90f, scale = 0.92f, alpha = 1f, glow = 0f)
        }
    }

    /**
     * Renders a single carved classic Staunton regular chess piece (ivory for White, obsidian for Black).
     */
    private fun drawClassicRegularPiece(
        piece: ChessPiece,
        worldPos: Vec3,
        yawDeg: Float,
        scale: Float,
        alpha: Float,
        glow: Float
    ) {
        val mesh = when (piece.type) {
            PieceType.PAWN -> classicPawnMesh
            PieceType.ROOK -> classicRookMesh
            PieceType.KNIGHT -> classicKnightMesh
            PieceType.BISHOP -> classicBishopMesh
            PieceType.QUEEN -> classicQueenMesh
            PieceType.KING -> classicKingMesh
        }
        val color = if (piece.color == PieceColor.WHITE) {
            ColorRgb(0.93f, 0.89f, 0.80f)
        } else {
            ColorRgb(0.17f, 0.18f, 0.23f)
        }

        // Subtle shadow directly underneath when resting near a surface
        if (worldPos.y <= 0.12f) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, worldPos.x, worldPos.y + 0.004f, worldPos.z)
            Matrix.scaleM(modelMatrix, 0, 0.24f * scale, 1f, 0.24f * scale)
            drawMesh(discMesh, 0.02f, 0.02f, 0.03f, 0.26f * alpha, emissive = 0f, shininess = 4f)
        }

        Matrix.setIdentityM(pieceRootMat, 0)
        Matrix.translateM(pieceRootMat, 0, worldPos.x, worldPos.y, worldPos.z)
        Matrix.rotateM(pieceRootMat, 0, yawDeg, 0f, 1f, 0f)
        Matrix.scaleM(pieceRootMat, 0, scale, scale, scale)
        drawMeshWithMatrix(mesh, pieceRootMat, color.r, color.g, color.b, alpha, 0.06f + glow, 74f)
    }

    /**
     * Draws a brief luminous spark burst right between two dueling weapons at the moment of impact.
     */
    private fun drawCombatClashSparks(center: Vec3, impactT: Float) {
        val burst = sin(impactT * PI.toFloat()).coerceIn(0f, 1f)
        if (burst <= 0.02f) return

        // Central clash flash orb
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, center.x, center.y, center.z)
        val flashR = 0.08f + 0.14f * burst
        Matrix.scaleM(modelMatrix, 0, flashR, flashR, flashR)
        drawMesh(sphereMesh, 1.0f, 0.96f, 0.72f, 0.92f * burst, emissive = 1.0f, shininess = 32f)

        // 8 flying weapon-clash sparks
        for (i in 0 until 8) {
            val a = (2.0 * PI * i / 8.0).toFloat()
            val elev = ((i % 3) - 1) * 0.22f
            val dist = 0.10f + impactT * 0.55f
            val sx = center.x + cos(a) * dist
            val sy = center.y + elev * dist + burst * 0.14f
            val sz = center.z + sin(a) * dist
            val r = (0.048f * (1f - impactT * 0.6f)).coerceAtLeast(0.015f)

            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, sx, sy, sz)
            Matrix.scaleM(modelMatrix, 0, r, r, r)
            drawMesh(sphereMesh, 1.0f, 0.78f, 0.28f, 0.95f * burst, emissive = 1.0f, shininess = 24f)
        }
    }

    private fun drawPieces(
        snap: Chess3DSnapshot,
        anim: PieceWalkAnimation?,
        elapsedMs: Long,
        movingWorldPos: Vec3?,
        timeSec: Float,
        dtSec: Float
    ) {
        val inKingCommand = anim != null && anim.hasKingCommand && elapsedMs < anim.bowStartMs
        val inBowPhase = anim != null && anim.hasBowPhase && elapsedMs >= anim.bowStartMs && elapsedMs < anim.walkStartMs
        val inWalkPhase = anim != null && elapsedMs >= anim.walkStartMs && (!anim.isCaptureDuel || elapsedMs < anim.combatStartMs)
        val inCombatMode = anim != null && anim.isCaptureDuel && elapsedMs >= anim.combatStartMs && elapsedMs < anim.sidelineStartMs
        val inSidelinePhase = anim != null && anim.isCaptureDuel && elapsedMs >= anim.sidelineStartMs

        val kingCmdT = if (anim != null && anim.hasKingCommand) {
            (elapsedMs.toFloat() / anim.kingCommandDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val bowT = if (inBowPhase) {
            ((elapsedMs - anim.bowStartMs).toFloat() / anim.bowDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val walkT = if (anim != null && elapsedMs >= anim.walkStartMs) {
            ((elapsedMs - anim.walkStartMs).toFloat() / anim.walkDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val easedWalkT = Math3D.easeInOutCubic(walkT)
        val combatT = if (anim != null && anim.isCaptureDuel && elapsedMs >= anim.combatStartMs) {
            ((elapsedMs - anim.combatStartMs).toFloat() / anim.combatDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val postT = if (anim != null && anim.isCaptureDuel && elapsedMs >= anim.sidelineStartMs) {
            ((elapsedMs - anim.sidelineStartMs).toFloat() / anim.sidelineDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        val whiteKingSquare = snap.pieces.entries.firstOrNull {
            it.value.color == PieceColor.WHITE && it.value.type == PieceType.KING
        }?.key
        val blackKingSquare = snap.pieces.entries.firstOrNull {
            it.value.color == PieceColor.BLACK && it.value.type == PieceType.KING
        }?.key

        // White King Chess points during selection/staging, or after brief move processing during King Command & Bow!
        val whiteCommandPointActive = when {
            anim != null && anim.piece.color == PieceColor.WHITE && anim.piece.type != PieceType.KING -> {
                if (inKingCommand) kingCmdT >= 0.44f else (inBowPhase || inWalkPhase)
            }
            snap.stagedMove != null && snap.pieces[snap.stagedMove.from]?.color == PieceColor.WHITE -> true
            snap.selectedSquare != null && snap.pieces[snap.selectedSquare]?.color == PieceColor.WHITE &&
                snap.pieces[snap.selectedSquare]?.type != PieceType.KING -> true
            else -> false
        }
        val whitePointTargetWorld: Vec3? = when {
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

        val desiredWhitePointBlend = if (whiteCommandPointActive && whitePointTargetWorld != null) 1f else 0f
        kingPointBlend = Math3D.lerp(kingPointBlend, desiredWhitePointBlend, (dtSec * 7.5f).coerceIn(0.08f, 1f))

        if (whiteKingSquare != null && whitePointTargetWorld != null && (!inKingCommand || kingCmdT >= 0.32f)) {
            val kingW = Math3D.boardToWorld(whiteKingSquare)
            val targetYaw = Math3D.yawDegreesToward(kingW, whitePointTargetWorld)
            kingCurrentYaw = lerpAngleDeg(kingCurrentYaw, targetYaw, (dtSec * 8f).coerceIn(0.10f, 1f))
        } else if (inKingCommand && anim.piece.color == PieceColor.WHITE) {
            // Shy King Chess briefly ponders the Gods' command with a quick nervous glance!
            val ponderYaw = sin(kingCmdT * PI.toFloat() * 2.5f) * 24f
            kingCurrentYaw = lerpAngleDeg(kingCurrentYaw, ponderYaw, (dtSec * 9f).coerceIn(0.12f, 1f))
        } else {
            // Shy idle glancing when waiting
            val shyGlance = sin(timeSec * 0.75f) * 14f + sin(timeSec * 2.1f) * 5f
            kingCurrentYaw = lerpAngleDeg(kingCurrentYaw, shyGlance, (dtSec * 3.5f).coerceIn(0.05f, 1f))
        }

        // Black Dark Monarch processing & pointing during Black's turns
        val blackCommandPointing = anim != null && anim.piece.color == PieceColor.BLACK && anim.piece.type != PieceType.KING &&
            ((inKingCommand && kingCmdT >= 0.44f) || inBowPhase || inWalkPhase)
        val blackPointBlend = if (blackCommandPointing) 1f else 0f
        if (blackKingSquare != null && anim != null && anim.piece.color == PieceColor.BLACK && movingWorldPos != null) {
            val bKingW = Math3D.boardToWorld(blackKingSquare)
            val bTargetYaw = if (inKingCommand && kingCmdT < 0.34f) {
                180f + sin(kingCmdT * PI.toFloat() * 2.2f) * 18f
            } else {
                Math3D.yawDegreesToward(bKingW, movingWorldPos)
            }
            blackKingCurrentYaw = lerpAngleDeg(blackKingCurrentYaw, bTargetYaw, (dtSec * 8f).coerceIn(0.10f, 1f))
        } else {
            val monarchSurveyYaw = 180f + sin(timeSec * 0.55f) * 12f
            blackKingCurrentYaw = lerpAngleDeg(blackKingCurrentYaw, monarchSurveyYaw, (dtSec * 3.0f).coerceIn(0.05f, 1f))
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
        val combatStandPos = if (anim != null && anim.isCaptureDuel) computeCombatStandPosition(anim) else null
        val duelMidWorld = if (anim != null && anim.isCaptureDuel && combatStandPos != null) {
            (combatStandPos + Math3D.boardToWorld(anim.capturedSquare!!)) * 0.5f
        } else null

        // Live flying world position of the defeated regular piece during Beat E2 (so its kingdom can watch it fly to the side!)
        val flyingCapturedWorldPos: Vec3? = if (inSidelinePhase && anim != null && anim.capturedPiece != null && anim.capturedSquare != null && postT >= 0.38f) {
            val capturedPiece = anim.capturedPiece
            val existingCount = if (capturedPiece.color == PieceColor.BLACK) snap.capturedByWhite.size else snap.capturedByBlack.size
            val sidelineSlot = capturedSlotWorldPos(capturedPiece.color, existingCount)
            val boardStart = Math3D.boardToWorld(anim.capturedSquare, y = 0.04f)
            val arcT = Math3D.easeInOutCubic(((postT - 0.38f) / 0.62f).coerceIn(0f, 1f))
            Math3D.lerpVec3(boardStart, sidelineSlot, arcT) + Vec3(0f, sin(arcT * PI.toFloat()) * 1.48f, 0f)
        } else null

        for ((sq, piece) in snap.pieces) {
            if (anim != null && sq == anim.move.from) continue

            var worldPos = Math3D.boardToWorld(sq, y = 0.04f)
            var scale = 1.0f
            var alpha = 1.0f
            var leanRollDeg = 0f
            var leanPitchDeg = 0f
            var walkCycle = 0f
            var walkIntensity = 0f
            var attackSwing = 0f
            var extraYawDeg = if (piece.color == PieceColor.BLACK) 180f else 0f
            var isWatchingEvent = false

            if (castlingRookSquares != null && sq == castlingRookSquares.first) {
                val rFrom = Math3D.boardToWorld(castlingRookSquares.first, y = 0.04f)
                val rTo = Math3D.boardToWorld(castlingRookSquares.second, y = 0.04f)
                worldPos = Math3D.lerpVec3(rFrom, rTo, easedWalkT)
                walkCycle = easedWalkT * 16f
                walkIntensity = if (inWalkPhase) 1f else 0f
            } else if (anim != null && anim.capturedSquare == sq) {
                if (anim.isCaptureDuel && combatStandPos != null) {
                    val baseYaw = extraYawDeg
                    val faceAttackerYaw = Math3D.yawDegreesToward(worldPos, combatStandPos)
                    val turnBlend = Math3D.smoothstep(((walkT - 0.50f) / 0.50f).coerceIn(0f, 1f))
                    extraYawDeg = lerpAngleDeg(baseYaw, faceAttackerYaw, if (elapsedMs >= anim.combatStartMs) 1f else turnBlend)
                    isWatchingEvent = elapsedMs >= anim.walkStartMs

                    if (inCombatMode) {
                        val awayDir = (worldPos - combatStandPos).let { v ->
                            val flat = Vec3(v.x, 0f, v.z)
                            if (flat.length() > 0.01f) flat.normalized() else Vec3(0f, 0f, 1f)
                        }
                        // Sub-shot D1 (0.04..0.35): Defender strikes/parries first!
                        // Sub-shot D3 (0.72..1.00): Defender reels backward from the attacker's winning blow!
                        attackSwing = when {
                            combatT < 0.12f -> -0.30f * sin((combatT / 0.12f) * PI.toFloat())
                            combatT < 0.36f -> sin(((combatT - 0.12f) / 0.24f) * PI.toFloat()) * 1.08f
                            else -> 0f
                        }
                        if (combatT in 0.12f..0.34f) {
                            val counterLunge = sin(((combatT - 0.12f) / 0.22f) * PI.toFloat()) * 0.11f
                            worldPos -= awayDir * counterLunge
                        }
                        if (combatT > 0.74f) {
                            val hitT = ((combatT - 0.74f) / 0.26f).coerceIn(0f, 1f)
                            val stagger = Math3D.smoothstep(hitT)
                            worldPos += awayDir * (stagger * 0.16f)
                            leanPitchDeg = -stagger * 28f
                            leanRollDeg = sin(hitT * 14f) * 8f * (1f - hitT)
                        }
                    } else if (inSidelinePhase) {
                        // Beat E1 (0.0..0.38): Losing warrior turns into a classic regular chess piece!
                        // Beat E2 (0.38..1.0): Regular chess piece lifts & is sat down on the side while their kingdom watches!
                        val existingCount = if (piece.color == PieceColor.BLACK) snap.capturedByWhite.size else snap.capturedByBlack.size
                        val sidelineSlot = capturedSlotWorldPos(piece.color, existingCount)
                        val boardStart = Math3D.boardToWorld(sq, y = 0.04f)
                        val regularYaw = if (piece.color == PieceColor.BLACK) -90f else 90f

                        if (postT < 0.38f) {
                            val transformT = (postT / 0.38f).coerceIn(0f, 1f)
                            val livingFade = (1f - (transformT / 0.55f)).coerceIn(0f, 1f)
                            val regularGrow = Math3D.smoothstep(((transformT - 0.20f) / 0.72f).coerceIn(0f, 1f))
                            val auraPulse = sin(transformT * PI.toFloat()).coerceIn(0f, 1f)

                            // Shimmering transformation ring around the defeated warrior
                            Matrix.setIdentityM(modelMatrix, 0)
                            Matrix.translateM(modelMatrix, 0, boardStart.x, 0.06f + transformT * 0.95f, boardStart.z)
                            val ringR = 0.34f + 0.16f * auraPulse
                            Matrix.scaleM(modelMatrix, 0, ringR, 1f, ringR)
                            drawMesh(discMesh, 0.98f, 0.88f, 0.45f, 0.72f * auraPulse, emissive = 0.95f, shininess = 24f)

                            if (regularGrow > 0.02f) {
                                drawClassicRegularPiece(
                                    piece = piece,
                                    worldPos = boardStart,
                                    yawDeg = lerpAngleDeg(faceAttackerYaw, regularYaw, transformT),
                                    scale = 0.92f * (0.45f + 0.55f * regularGrow),
                                    alpha = regularGrow,
                                    glow = 0.45f * auraPulse
                                )
                            }

                            if (livingFade <= 0.02f) {
                                continue
                            }
                            scale = 0.45f + 0.55f * livingFade
                            alpha = livingFade
                            leanPitchDeg = -22f * livingFade
                        } else {
                            val arcPos = flyingCapturedWorldPos ?: sidelineSlot
                            val arcT = Math3D.easeInOutCubic(((postT - 0.38f) / 0.62f).coerceIn(0f, 1f))
                            drawClassicRegularPiece(
                                piece = piece,
                                worldPos = arcPos,
                                yawDeg = regularYaw,
                                scale = 0.92f,
                                alpha = 1f,
                                glow = 0.18f * sin(arcT * PI.toFloat())
                            )
                            continue
                        }
                    }
                } else {
                    if (walkT > 0.72f) {
                        val vanishT = ((walkT - 0.72f) / 0.28f).coerceIn(0f, 1f)
                        scale = (1f - vanishT * 0.85f).coerceAtLeast(0.05f)
                        alpha = (1f - vanishT).coerceIn(0f, 1f)
                        leanPitchDeg = vanishT * 62f
                    }
                }
            } else if (inCombatMode && duelMidWorld != null) {
                // Waiting pieces turn their "wooden eyes" to watch the combat duel unfold!
                isWatchingEvent = true
                extraYawDeg = Math3D.yawDegreesToward(worldPos, duelMidWorld)
                leanPitchDeg = 7.5f + sin(timeSec * 3.6f + piece.id) * 1.4f
            } else if (flyingCapturedWorldPos != null && anim?.capturedPiece != null && piece.color == anim.capturedPiece.color) {
                // Surviving kingdom turns and gazes upward as their defeated friend flies to the side!
                isWatchingEvent = true
                extraYawDeg = Math3D.yawDegreesToward(worldPos, flyingCapturedWorldPos)
                val skyFactor = ((flyingCapturedWorldPos.y - 0.04f) / 1.48f).coerceIn(0f, 1f)
                leanPitchDeg = -11f * skyFactor
            } else if (inWalkPhase && anim != null && movingWorldPos != null && animFromW != null && animToW != null) {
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
                    worldPos += Vec3(pushDir.x * sidestep, 0f, pushDir.z * sidestep)
                    leanRollDeg = -pushDir.x * sidestep * 30f
                    leanPitchDeg = pushDir.z * sidestep * 30f
                    walkCycle = timeSec * 11f + piece.id
                    walkIntensity = (sidestep / 0.44f).coerceIn(0f, 0.85f)
                }
            }

            val isWhiteKing = piece.color == PieceColor.WHITE && piece.type == PieceType.KING
            val isBlackKing = piece.color == PieceColor.BLACK && piece.type == PieceType.KING
            val isSelected = sq == snap.selectedSquare

            // Unique per-piece idle breathing & glance (no generic uniform side-to-side rocking!)
            val uniqueBreath = computeUniqueIdleBreath(piece, timeSec)
            if (!isWatchingEvent && walkIntensity < 0.05f && attackSwing == 0f) {
                when {
                    isWhiteKing -> extraYawDeg = kingCurrentYaw
                    isBlackKing -> extraYawDeg = blackKingCurrentYaw
                    else -> extraYawDeg += computeUniqueIdleYawDeg(piece, timeSec)
                }
                leanPitchDeg += computeUniqueIdlePitchDeg(piece, timeSec)
            }

            val piecePointProgress = when {
                isWhiteKing && attackSwing == 0f && !isWatchingEvent -> kingPointBlend
                isBlackKing && attackSwing == 0f && !isWatchingEvent -> blackPointBlend
                else -> 0f
            }

            drawCharacterPiece(
                piece = piece,
                worldPos = worldPos,
                yawDeg = extraYawDeg,
                leanPitchDeg = leanPitchDeg,
                leanRollDeg = leanRollDeg,
                scale = scale,
                breathY = uniqueBreath,
                alpha = alpha,
                isHighlighted = isSelected,
                walkCycle = walkCycle,
                walkIntensity = walkIntensity,
                attackSwing = attackSwing,
                bowProgress = 0f,
                kingPointProgress = piecePointProgress,
                timeSec = timeSec
            )
        }

        // Draw the actively commanded / bowing / walking / fighting warrior firmly grounded on the chessboard!
        if (anim != null && movingWorldPos != null) {
            val fromW = Math3D.boardToWorld(anim.move.from)
            val toW = Math3D.boardToWorld(anim.move.to)
            val distSquares = (toW - fromW).length().coerceAtLeast(1f)
            val isWhiteKing = anim.piece.color == PieceColor.WHITE && anim.piece.type == PieceType.KING
            val isBlackKing = anim.piece.color == PieceColor.BLACK && anim.piece.type == PieceType.KING

            val yawDeg: Float
            val walkCycle: Float
            val walkIntensity: Float
            val leanPitch: Float
            val leanRoll: Float
            val attackSwing: Float
            val bowProgress: Float
            var kingCmdPoint = 0f

            if (inKingCommand) {
                if (anim.piece.type == PieceType.KING) {
                    // King himself is moving: briefly ponders, then turns & gestures toward his target!
                    val targetYaw = Math3D.yawDegreesToward(fromW, toW)
                    val baseYaw = if (anim.piece.color == PieceColor.BLACK) 180f else 0f
                    yawDeg = if (kingCmdT < 0.45f) {
                        baseYaw + sin(kingCmdT * PI.toFloat() * 2.2f) * 20f
                    } else {
                        lerpAngleDeg(baseYaw, targetYaw, Math3D.smoothstep(((kingCmdT - 0.45f) / 0.55f).coerceIn(0f, 1f)))
                    }
                    kingCmdPoint = Math3D.smoothstep(((kingCmdT - 0.45f) / 0.45f).coerceIn(0f, 1f)) * 0.85f
                } else {
                    // Subject awaits its King's command at attention, looking slightly toward its King
                    val kSq = anim.commandingKingSquare
                    val baseYaw = if (anim.piece.color == PieceColor.BLACK) 180f else 0f
                    yawDeg = if (kSq != null) {
                        lerpAngleDeg(baseYaw, Math3D.yawDegreesToward(fromW, Math3D.boardToWorld(kSq)), 0.65f)
                    } else {
                        baseYaw
                    }
                }
                walkCycle = 0f
                walkIntensity = 0f
                leanPitch = 0f
                leanRoll = 0f
                attackSwing = 0f
                bowProgress = 0f
            } else if (inBowPhase) {
                // Polite bow or kneel to the King before turning onto the marching heading!
                val walkHeading = computeWalkHeadingYaw(anim, 0f)
                val kSq = anim.commandingKingSquare
                val kingFacing = if (kSq != null) Math3D.yawDegreesToward(fromW, Math3D.boardToWorld(kSq)) else walkHeading
                val turnToMarch = Math3D.smoothstep(((bowT - 0.72f) / 0.28f).coerceIn(0f, 1f))
                yawDeg = lerpAngleDeg(kingFacing, walkHeading, turnToMarch)
                bowProgress = sin((bowT / 0.86f).coerceIn(0f, 1f) * PI.toFloat())
                walkCycle = 0f
                walkIntensity = 0f
                leanPitch = 0f
                leanRoll = 0f
                attackSwing = 0f
            } else if (!anim.isCaptureDuel || elapsedMs < anim.combatStartMs) {
                yawDeg = computeWalkHeadingYaw(anim, easedWalkT)
                walkCycle = easedWalkT * (distSquares * 8.5f).coerceIn(10f, 28f)
                walkIntensity = 1.0f
                leanPitch = if (anim.piece.type == PieceType.KNIGHT) 2.5f else 5.0f
                leanRoll = sin(walkCycle) * 3.8f
                attackSwing = 0f
                bowProgress = 0f
                kingCmdPoint = if (isWhiteKing || isBlackKing) 0.35f else 0f
            } else if (inCombatMode) {
                val defenderW = Math3D.boardToWorld(anim.capturedSquare!!)
                yawDeg = Math3D.yawDegreesToward(movingWorldPos, defenderW)
                walkCycle = combatT * 8f
                walkIntensity = 0.22f
                // Attacker braces during D1, winds up through spectator cut, and delivers decisive strike in D3 (0.62..0.94)!
                attackSwing = when {
                    combatT < 0.56f -> 0f
                    combatT < 0.66f -> -0.40f * sin(((combatT - 0.56f) / 0.10f) * PI.toFloat())
                    combatT < 0.94f -> sin(((combatT - 0.66f) / 0.28f) * PI.toFloat()) * 1.20f
                    else -> 0f
                }
                leanPitch = 6f + attackSwing * 14f
                leanRoll = sin(combatT * 10f) * 2.5f
                bowProgress = 0f

                // Luminous weapon clash sparks right at the decisive impact (0.72..0.90)!
                if (combatT in 0.72f..0.90f) {
                    val sparkT = ((combatT - 0.72f) / 0.18f).coerceIn(0f, 1f)
                    val clashPoint = Math3D.lerpVec3(movingWorldPos, defenderW, 0.55f) + Vec3(0f, 0.68f, 0f)
                    drawCombatClashSparks(clashPoint, sparkT)
                }
            } else {
                // Post-combat victory step onto the conquered square!
                val standPos = combatStandPos ?: fromW
                yawDeg = if ((toW - standPos).length() > 0.05f) {
                    Math3D.yawDegreesToward(standPos, toW)
                } else {
                    if (anim.piece.color == PieceColor.BLACK) 180f else 0f
                }
                val stepProgress = ((postT - 0.18f) / 0.44f).coerceIn(0f, 1f)
                val isStepping = postT in 0.18f..0.62f
                walkCycle = stepProgress * 7.5f
                walkIntensity = if (isStepping) 0.85f else 0f
                leanPitch = if (isStepping) 4.0f else 0f
                leanRoll = if (isStepping) sin(walkCycle) * 3.0f else 0f
                attackSwing = 0f
                bowProgress = 0f
            }

            drawCharacterPiece(
                piece = anim.piece,
                worldPos = movingWorldPos + Vec3(0f, 0.04f, 0f),
                yawDeg = yawDeg,
                leanPitchDeg = leanPitch,
                leanRollDeg = leanRoll,
                scale = 1.03f,
                breathY = 1.0f,
                alpha = 1.0f,
                isHighlighted = true,
                walkCycle = walkCycle,
                walkIntensity = walkIntensity,
                attackSwing = attackSwing,
                bowProgress = bowProgress,
                kingPointProgress = kingCmdPoint,
                timeSec = timeSec
            )
        }
    }

    /**
     * Unique per-piece vertical breathing rhythm so pieces feel individually alive instead of swaying identically.
     */
    private fun computeUniqueIdleBreath(piece: ChessPiece, timeSec: Float): Float {
        val phase = piece.id * 1.37f
        return when (piece.type) {
            PieceType.PAWN -> 1.0f + sin(timeSec * 2.5f + phase) * 0.014f
            PieceType.ROOK -> 1.0f + sin(timeSec * 1.35f + phase) * 0.024f // Deep heavy armored breath
            PieceType.KNIGHT -> 1.0f + sin(timeSec * 2.1f + phase) * 0.016f
            PieceType.BISHOP -> 1.0f + sin(timeSec * 1.6f + phase) * 0.020f
            PieceType.QUEEN -> 1.0f + sin(timeSec * 1.85f + phase) * 0.016f
            PieceType.KING -> 1.0f + sin(timeSec * 2.2f + phase) * 0.018f
        }
    }

    /**
     * Unique per-piece idle glance yaw so each chess class has its own distinct waiting behavior.
     */
    private fun computeUniqueIdleYawDeg(piece: ChessPiece, timeSec: Float): Float {
        val phase = piece.id * 1.91f
        return when (piece.type) {
            // Pawns scan left & right like alert sentries (staggered per soldier)
            PieceType.PAWN -> {
                val cycle = (timeSec * 0.42f + phase) % 1f
                when {
                    cycle < 0.25f -> sin((cycle / 0.25f) * PI.toFloat()) * 16f
                    cycle in 0.50f..0.75f -> -sin(((cycle - 0.50f) / 0.25f) * PI.toFloat()) * 16f
                    else -> 0f
                }
            }
            // Rooks stay rock-solid like living fortress towers with tiny stoic turns
            PieceType.ROOK -> sin(timeSec * 0.45f + phase) * 4.5f
            // Knights subtly angle their warhorse while ready to charge
            PieceType.KNIGHT -> sin(timeSec * 0.65f + phase) * 7.0f
            // Bishops slowly meditate with serene stillness
            PieceType.BISHOP -> sin(timeSec * 0.52f + phase) * 6.0f
            // Queens proudly survey the battlefield
            PieceType.QUEEN -> sin(timeSec * 0.72f + phase) * 14.0f
            PieceType.KING -> 0f
        }
    }

    /**
     * Unique per-piece idle posture pitch (subtle nods/dips unique to each role).
     */
    private fun computeUniqueIdlePitchDeg(piece: ChessPiece, timeSec: Float): Float {
        val phase = piece.id * 1.63f
        return when (piece.type) {
            PieceType.PAWN -> 0f
            PieceType.ROOK -> sin(timeSec * 1.35f + phase) * 1.2f
            PieceType.KNIGHT -> 0f
            // Bishop gentle devotional meditation nod
            PieceType.BISHOP -> sin(timeSec * 1.6f + phase) * 3.5f
            // Queen poised chin-up posture
            PieceType.QUEEN -> -1.5f + sin(timeSec * 1.2f + phase) * 1.5f
            // Shy King Chess bashful dip
            PieceType.KING -> if (piece.color == PieceColor.WHITE) {
                val shyBurst = ((sin(timeSec * 0.9f) - 0.55f) / 0.45f).coerceIn(0f, 1f)
                shyBurst * 6.5f
            } else {
                -1.5f
            }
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
        bowProgress: Float,
        kingPointProgress: Float,
        timeSec: Float
    ) {
        val palette = if (piece.color == PieceColor.WHITE) whitePalette else blackPalette
        val highlightGlow = if (isHighlighted) 0.16f else 0f

        // Subtle ground contact shadow beneath boots/hooves
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, worldPos.x, 0.042f, worldPos.z)
        val shadowRadius = if (piece.type == PieceType.KNIGHT) 0.34f else 0.22f
        Matrix.scaleM(modelMatrix, 0, shadowRadius * scale, 1f, shadowRadius * scale)
        drawMesh(discMesh, 0.02f, 0.02f, 0.03f, 0.24f * alpha, emissive = 0f, shininess = 4f)

        // Root matrix for this character — grounded directly on the chessboard with no plinth/platform
        // so boots and warhorse hooves walk freely across the tiles.
        val footGroundOffsetY = if (piece.type == PieceType.KNIGHT) 0.040f else 0.057f
        val kneelDipY = if (piece.type == PieceType.KNIGHT) -0.025f * bowProgress else -0.095f * bowProgress
        val bowBodyPitch = if (piece.type == PieceType.KNIGHT) 14f * bowProgress else 28f * bowProgress

        Matrix.setIdentityM(pieceRootMat, 0)
        Matrix.translateM(pieceRootMat, 0, worldPos.x, worldPos.y + kneelDipY, worldPos.z)
        Matrix.rotateM(pieceRootMat, 0, yawDeg, 0f, 1f, 0f)
        Matrix.rotateM(pieceRootMat, 0, leanPitchDeg + bowBodyPitch, 1f, 0f, 0f)
        Matrix.rotateM(pieceRootMat, 0, leanRollDeg, 0f, 0f, 1f)
        Matrix.scaleM(pieceRootMat, 0, scale, scale * breathY, scale)
        Matrix.translateM(pieceRootMat, 0, 0f, -footGroundOffsetY, 0f)

        when (piece.type) {
            PieceType.PAWN -> drawPawnWarrior(palette, piece.id, alpha, highlightGlow, walkCycle, walkIntensity, attackSwing, bowProgress, timeSec)
            PieceType.ROOK -> drawRookJuggernaut(palette, piece.id, alpha, highlightGlow, walkCycle, walkIntensity, attackSwing, bowProgress, timeSec)
            PieceType.KNIGHT -> drawMountedKnight(palette, piece.id, alpha, highlightGlow, walkCycle, walkIntensity, attackSwing, bowProgress, timeSec)
            PieceType.BISHOP -> drawBishopCleric(palette, piece.id, alpha, highlightGlow, walkCycle, walkIntensity, attackSwing, bowProgress, timeSec)
            PieceType.QUEEN -> drawQueenChampion(palette, piece.id, alpha, highlightGlow, walkCycle, walkIntensity, attackSwing, bowProgress, timeSec)
            PieceType.KING -> drawKingSovereign(
                isKingChess = piece.color == PieceColor.WHITE,
                p = palette,
                pieceId = piece.id,
                alpha = alpha,
                highlightGlow = highlightGlow,
                walkCycle = walkCycle,
                walkIntensity = walkIntensity,
                attackSwing = attackSwing,
                kingPointProgress = kingPointProgress,
                timeSec = timeSec
            )
        }
    }

    /**
     * PAWN: Foot-soldier squire with articulated legs, armored tunic, kettle helmet,
     * kite shield on left arm, and spear/pike in right arm!
     * Unique idle: periodic spear-tap & shield guard check staggered per soldier.
     */
    private fun drawPawnWarrior(
        p: FactionPalette,
        pieceId: Int,
        alpha: Float,
        glow: Float,
        walkCycle: Float,
        walkIntensity: Float,
        attackSwing: Float,
        bowProgress: Float,
        timeSec: Float
    ) {
        val phase = pieceId * 1.43f
        val idleActive = if (walkIntensity < 0.05f && attackSwing == 0f && bowProgress < 0.05f) 1f else 0f
        // Periodic sentry spear tap every ~4.2s
        val tapWindow = ((timeSec * 0.24f + phase * 0.17f) % 1f)
        val spearTap = if (tapWindow < 0.16f) sin((tapWindow / 0.16f) * PI.toFloat() * 2f).coerceAtLeast(0f) * idleActive else 0f
        val shieldCheck = if (tapWindow in 0.48f..0.68f) sin(((tapWindow - 0.48f) / 0.20f) * PI.toFloat()) * idleActive else 0f

        val legSwing = sin(walkCycle) * 32f * walkIntensity
        val armSwing = sin(walkCycle) * 24f * walkIntensity

        // Left & Right animated legs + leather boots (bends into respectful kneel on bow!)
        drawLeg(p, xOffset = -0.095f, hipY = 0.34f, length = 0.28f, thickness = 0.095f, swingDeg = legSwing + bowProgress * 26f, alpha = alpha, glow = glow)
        drawLeg(p, xOffset = 0.095f, hipY = 0.34f, length = 0.28f, thickness = 0.095f, swingDeg = -legSwing - bowProgress * 22f, alpha = alpha, glow = glow)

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

        // Left arm holding medieval shield (tucks politely on bow, checks shield guard while idle)
        drawArmWithAttachment(
            shoulderX = -0.19f, shoulderY = 0.60f,
            armPitchDeg = 22f - armSwing * 0.6f + shieldCheck * 22f + bowProgress * 18f,
            armRollDeg = 10f - bowProgress * 14f,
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

        // Right arm wielding foot-soldier spear (taps spear while sentry-idle, lowers on bow, thrusts on capture!)
        val spearPitch = 28f + spearTap * 18f + armSwing * 0.6f + attackSwing * 52f - bowProgress * 22f
        drawArmWithAttachment(
            shoulderX = 0.19f, shoulderY = 0.60f,
            armPitchDeg = spearPitch, armRollDeg = -8f,
            armLength = 0.25f, armThickness = 0.078f,
            sleeveColor = p.armor, handColor = p.skin, alpha = alpha, glow = glow
        ) { handMat ->
            Matrix.setIdentityM(weaponMat, 0)
            Matrix.rotateM(weaponMat, 0, -spearPitch - 16f - attackSwing * 72f + bowProgress * 12f, 1f, 0f, 0f)
            Matrix.scaleM(weaponMat, 0, 1.08f, 1.08f, 1.08f)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(spearMesh, childMat, p.blade.r, p.blade.g, p.blade.b, alpha, 0.10f + glow, 72f)
        }
    }

    /**
     * ROOK: Heavy fortress juggernaut with broad plate armor, castle-battlement tower helmet,
     * heavy boots, cape, and massive siege battle-axe!
     * Unique idle: stoic heavy battle-axe shoulder heft & shield brace.
     */
    private fun drawRookJuggernaut(
        p: FactionPalette,
        pieceId: Int,
        alpha: Float,
        glow: Float,
        walkCycle: Float,
        walkIntensity: Float,
        attackSwing: Float,
        bowProgress: Float,
        timeSec: Float
    ) {
        val phase = pieceId * 1.19f
        val idleActive = if (walkIntensity < 0.05f && attackSwing == 0f && bowProgress < 0.05f) 1f else 0f
        val heftCycle = (timeSec * 0.19f + phase * 0.21f) % 1f
        val axeHeft = if (heftCycle < 0.30f) sin((heftCycle / 0.30f) * PI.toFloat()) * idleActive else 0f

        val legSwing = sin(walkCycle) * 26f * walkIntensity
        val armSwing = sin(walkCycle) * 20f * walkIntensity

        // Heavy armored legs
        drawLeg(p, xOffset = -0.125f, hipY = 0.36f, length = 0.30f, thickness = 0.125f, swingDeg = legSwing + bowProgress * 22f, alpha = alpha, glow = glow)
        drawLeg(p, xOffset = 0.125f, hipY = 0.36f, length = 0.30f, thickness = 0.125f, swingDeg = -legSwing - bowProgress * 20f, alpha = alpha, glow = glow)

        // Broad fortress chestplate & flowing back cape
        drawPart(pieceRootMat, boxMesh, 0f, 0.56f, 0f, 0.38f, 0.38f, 0.25f, p.armor, alpha, 0.06f + glow, 60f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.56f, -0.02f, 0.16f, 0.30f, 0.25f, p.trim, alpha, 0.08f + glow, 64f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.45f, 0.145f, 0.34f, 0.48f, 0.04f, p.cape, alpha, 0.05f + glow, 24f)

        // Crenellated fortress shoulder pauldrons
        drawPart(pieceRootMat, boxMesh, -0.23f, 0.72f, 0f, 0.14f, 0.14f, 0.18f, p.armor, alpha, 0.08f + glow, 60f)
        drawPart(pieceRootMat, boxMesh, 0.23f, 0.72f, 0f, 0.14f, 0.14f, 0.18f, p.armor, alpha, 0.08f + glow, 60f)

        // Tower-helmet head with 4 castle merlons on top!
        drawPart(pieceRootMat, cylinderMesh, 0f, 0.88f, 0f, 0.28f, 0.25f, 0.28f, p.armor, alpha, 0.08f + glow, 64f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.87f, -0.135f, 0.16f, 0.04f, 0.03f, p.leather, alpha, 0.02f, 16f)
        for (i in 0..3) {
            val a = (i * PI * 0.5 + PI * 0.25).toFloat()
            drawPart(
                pieceRootMat, boxMesh,
                cos(a) * 0.10f, 1.04f, sin(a) * 0.10f,
                0.075f, 0.095f, 0.075f,
                p.trim, alpha, 0.10f + glow, 68f
            )
        }

        // Left armored bracing arm + heavy tower buckler
        drawArmWithAttachment(
            shoulderX = -0.25f, shoulderY = 0.68f,
            armPitchDeg = 18f - armSwing * 0.5f + axeHeft * 10f + bowProgress * 16f,
            armRollDeg = 12f - bowProgress * 12f,
            armLength = 0.29f, armThickness = 0.105f,
            sleeveColor = p.armor, handColor = p.armor, alpha = alpha, glow = glow
        ) { handMat ->
            Matrix.setIdentityM(weaponMat, 0)
            Matrix.translateM(weaponMat, 0, -0.05f, -0.02f, -0.06f)
            Matrix.scaleM(weaponMat, 0, 0.95f, 1.25f, 1.1f)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(kiteShieldMesh, childMat, p.trim.r, p.trim.g, p.trim.b, alpha, 0.08f + glow, 60f)
        }

        // Right armored arm wielding the massive Siege Battle-Axe
        val axePitch = 32f + axeHeft * 26f + armSwing * 0.5f + attackSwing * 78f - bowProgress * 22f
        drawArmWithAttachment(
            shoulderX = 0.25f, shoulderY = 0.68f,
            armPitchDeg = axePitch, armRollDeg = -10f,
            armLength = 0.29f, armThickness = 0.105f,
            sleeveColor = p.armor, handColor = p.armor, alpha = alpha, glow = glow
        ) { handMat ->
            Matrix.setIdentityM(weaponMat, 0)
            Matrix.rotateM(weaponMat, 0, -axePitch - 14f + axeHeft * 24f - attackSwing * 82f + bowProgress * 18f, 1f, 0f, 0f)
            Matrix.scaleM(weaponMat, 0, 1.15f, 1.15f, 1.15f)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(battleAxeMesh, childMat, p.blade.r, p.blade.g, p.blade.b, alpha, 0.10f + glow, 72f)
        }
    }

    /**
     * KNIGHT: Armored Knight riding a sculpted 4-legged galloping warhorse, holding a kite shield
     * and brandishing a gleaming medieval broadsword!
     * Unique idle: warhorse paws the ground with a front hoof, tosses its head & swishes tail while rider salutes.
     */
    private fun drawMountedKnight(
        p: FactionPalette,
        pieceId: Int,
        alpha: Float,
        glow: Float,
        walkCycle: Float,
        walkIntensity: Float,
        attackSwing: Float,
        bowProgress: Float,
        timeSec: Float
    ) {
        val phase = pieceId * 1.71f
        val idleActive = if (walkIntensity < 0.05f && attackSwing == 0f && bowProgress < 0.05f) 1f else 0f
        val horseCycle = (timeSec * 0.22f + phase * 0.19f) % 1f
        val hoofPaw = if (horseCycle < 0.24f) sin((horseCycle / 0.24f) * PI.toFloat() * 2f) * 26f * idleActive else 0f
        val headToss = if (horseCycle in 0.45f..0.72f) sin(((horseCycle - 0.45f) / 0.27f) * PI.toFloat()) * 14f * idleActive else 0f
        val tailSwish = sin(timeSec * 3.8f + phase) * 10f

        val frontGallop = sin(walkCycle) * 34f * walkIntensity
        val rearGallop = -sin(walkCycle + 0.6f) * 32f * walkIntensity

        // === 1. THE WARHORSE ===
        drawHorseLeg(p, x = -0.13f, y = 0.42f, z = -0.22f, swingDeg = frontGallop + bowProgress * 18f, alpha = alpha, glow = glow)
        drawHorseLeg(p, x = 0.13f, y = 0.42f, z = -0.22f, swingDeg = frontGallop * 0.85f + 6f * walkIntensity + hoofPaw - bowProgress * 12f, alpha = alpha, glow = glow)
        drawHorseLeg(p, x = -0.13f, y = 0.42f, z = 0.22f, swingDeg = rearGallop, alpha = alpha, glow = glow)
        drawHorseLeg(p, x = 0.13f, y = 0.42f, z = 0.22f, swingDeg = rearGallop * 0.85f - 6f * walkIntensity, alpha = alpha, glow = glow)

        // Horse barrel torso & royal draped caparison
        drawPart(pieceRootMat, boxMesh, 0f, 0.50f, 0f, 0.34f, 0.26f, 0.64f, p.horseCoat, alpha, 0.04f + glow, 36f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.53f, 0.02f, 0.37f, 0.24f, 0.32f, p.cape, alpha, 0.08f + glow, 36f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.43f, 0.02f, 0.38f, 0.04f, 0.33f, p.trim, alpha, 0.10f + glow, 56f)

        // Horse neck, head, snout, ears & mane (bows deeply on polite bow, tosses proudly while idle!)
        val headBob = headToss + sin(walkCycle) * 6f * walkIntensity - bowProgress * 32f
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, 0f, 0.58f, -0.27f)
        Matrix.rotateM(partMat, 0, -24f + headBob, 1f, 0f, 0f)
        Matrix.multiplyMM(childMat, 0, pieceRootMat, 0, partMat, 0)

        drawPart(childMat, boxMesh, 0f, 0.14f, 0f, 0.18f, 0.34f, 0.20f, p.horseCoat, alpha, 0.04f + glow, 36f)
        drawPart(childMat, boxMesh, 0f, 0.16f, 0.10f, 0.07f, 0.32f, 0.08f, p.horseMane, alpha, 0.02f, 16f)
        drawPart(childMat, boxMesh, 0f, 0.31f, -0.09f, 0.16f, 0.16f, 0.28f, p.horseCoat, alpha, 0.05f + glow, 38f)
        drawPart(childMat, boxMesh, 0f, 0.33f, -0.15f, 0.11f, 0.11f, 0.18f, p.trim, alpha, 0.10f + glow, 68f)
        drawPart(childMat, boxMesh, 0f, 0.25f, -0.24f, 0.12f, 0.11f, 0.15f, p.horseCoat, alpha, 0.04f + glow, 30f)
        drawPart(childMat, coneMesh, -0.055f, 0.38f, -0.01f, 0.055f, 0.11f, 0.055f, p.horseCoat, alpha, 0.04f, 24f)
        drawPart(childMat, coneMesh, 0.055f, 0.38f, -0.01f, 0.055f, 0.11f, 0.055f, p.horseCoat, alpha, 0.04f, 24f)

        // Animated swishing horse tail (+Z)
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, 0f, 0.56f, 0.32f)
        Matrix.rotateM(partMat, 0, -28f + tailSwish, 1f, 0f, 0f)
        Matrix.multiplyMM(childMat, 0, pieceRootMat, 0, partMat, 0)
        drawPart(childMat, boxMesh, 0f, -0.14f, 0.04f, 0.08f, 0.30f, 0.08f, p.horseMane, alpha, 0.02f, 16f)

        // === 2. THE ARMORED KNIGHT RIDER IN THE SADDLE ===
        drawPart(pieceRootMat, boxMesh, -0.19f, 0.56f, 0.02f, 0.085f, 0.24f, 0.11f, p.armor, alpha, 0.06f + glow, 56f)
        drawPart(pieceRootMat, boxMesh, 0.19f, 0.56f, 0.02f, 0.085f, 0.24f, 0.11f, p.armor, alpha, 0.06f + glow, 56f)
        drawPart(pieceRootMat, boxMesh, -0.19f, 0.43f, -0.01f, 0.09f, 0.07f, 0.14f, p.leather, alpha, 0.03f, 20f)
        drawPart(pieceRootMat, boxMesh, 0.19f, 0.43f, -0.01f, 0.09f, 0.07f, 0.14f, p.leather, alpha, 0.03f, 20f)

        drawPart(pieceRootMat, boxMesh, 0f, 0.80f, 0.03f, 0.28f, 0.32f, 0.20f, p.armor, alpha, 0.08f + glow, 68f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.80f, 0.02f, 0.11f, 0.24f, 0.21f, p.trim, alpha, 0.10f + glow, 72f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.74f, 0.16f, 0.24f, 0.34f, 0.04f, p.cape, alpha, 0.07f + glow, 28f)

        drawPart(pieceRootMat, sphereMesh, -0.17f, 0.92f, 0.03f, 0.075f, 0.075f, 0.075f, p.armor, alpha, 0.08f + glow, 68f)
        drawPart(pieceRootMat, sphereMesh, 0.17f, 0.92f, 0.03f, 0.075f, 0.075f, 0.075f, p.armor, alpha, 0.08f + glow, 68f)

        drawPart(pieceRootMat, sphereMesh, 0f, 1.07f, 0.03f, 0.115f, 0.125f, 0.125f, p.armor, alpha, 0.10f + glow, 72f)
        drawPart(pieceRootMat, boxMesh, 0f, 1.06f, -0.09f, 0.13f, 0.035f, 0.03f, p.leather, alpha, 0.02f, 16f)
        drawPart(pieceRootMat, boxMesh, 0f, 1.21f, 0.05f, 0.055f, 0.14f, 0.19f, p.cape, alpha, 0.12f + glow, 36f)

        // Rider left arm holding royal Kite Shield
        drawArmWithAttachment(
            shoulderX = -0.19f, shoulderY = 0.90f, shoulderZ = 0.03f,
            armPitchDeg = 32f + bowProgress * 12f, armRollDeg = 14f,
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

        // Rider right arm brandishing the gleaming Broadsword (dips in salute on bow, lifts slightly on idle toss!)
        val swordPitch = 52f + headToss * 1.2f + walkIntensity * 22f + attackSwing * 68f - bowProgress * 32f
        drawArmWithAttachment(
            shoulderX = 0.19f, shoulderY = 0.90f, shoulderZ = 0.03f,
            armPitchDeg = swordPitch, armRollDeg = -14f,
            armLength = 0.24f, armThickness = 0.078f,
            sleeveColor = p.armor, handColor = p.armor, alpha = alpha, glow = glow
        ) { handMat ->
            Matrix.setIdentityM(weaponMat, 0)
            Matrix.rotateM(weaponMat, 0, -swordPitch - 18f - attackSwing * 78f - bowProgress * 22f, 1f, 0f, 0f)
            Matrix.scaleM(weaponMat, 0, 1.15f, 1.15f, 1.15f)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(swordMesh, childMat, p.blade.r, p.blade.g, p.blade.b, alpha, 0.14f + glow, 80f)
        }
    }

    /**
     * BISHOP: Battle-cleric in flowing vestments & embroidered stole, pointed Bishop's Mitre,
     * striding legs beneath the robe, and a tall mystic crystal-topped staff!
     * Unique idle: serene left-hand blessing gesture & pulsing mystic staff crystal orb.
     */
    private fun drawBishopCleric(
        p: FactionPalette,
        pieceId: Int,
        alpha: Float,
        glow: Float,
        walkCycle: Float,
        walkIntensity: Float,
        attackSwing: Float,
        bowProgress: Float,
        timeSec: Float
    ) {
        val phase = pieceId * 1.57f
        val idleActive = if (walkIntensity < 0.05f && attackSwing == 0f && bowProgress < 0.05f) 1f else 0f
        val chantPulse = 0.5f + 0.5f * sin(timeSec * 1.9f + phase)
        val blessLift = sin(timeSec * 1.4f + phase).coerceAtLeast(0f) * 26f * idleActive

        val legSwing = sin(walkCycle) * 28f * walkIntensity
        val armSwing = sin(walkCycle) * 20f * walkIntensity

        drawLeg(p, xOffset = -0.09f, hipY = 0.34f, length = 0.28f, thickness = 0.09f, swingDeg = legSwing + bowProgress * 24f, alpha = alpha, glow = glow)
        drawLeg(p, xOffset = 0.09f, hipY = 0.34f, length = 0.28f, thickness = 0.09f, swingDeg = -legSwing - bowProgress * 20f, alpha = alpha, glow = glow)

        drawPart(pieceRootMat, robeConeMesh, 0f, 0.18f, 0f, 0.56f, 0.62f, 0.52f, p.tunic, alpha, 0.05f + glow, 32f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.50f, -0.14f, 0.10f, 0.54f, 0.04f, p.cape, alpha, 0.08f + glow, 36f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.50f, -0.155f, 0.045f, 0.52f, 0.02f, p.trim, alpha, 0.10f + glow, 60f)

        drawPart(pieceRootMat, sphereMesh, 0f, 0.90f, 0f, 0.115f, 0.115f, 0.115f, p.skin, alpha, 0.04f, 24f)
        drawPart(pieceRootMat, cylinderMesh, 0f, 0.97f, 0f, 0.25f, 0.055f, 0.25f, p.trim, alpha, 0.10f + glow, 64f)
        drawPart(pieceRootMat, coneMesh, 0f, 0.99f, 0f, 0.24f, 0.30f, 0.26f, p.cape, alpha, 0.08f + glow, 40f)
        drawPart(pieceRootMat, sphereMesh, 0f, 1.30f, 0f, 0.048f, 0.048f, 0.048f, p.trim, alpha, 0.14f + glow, 72f)

        // Left robed arm raised gracefully in mystical blessing (tucks reverently on bow)
        drawArmWithAttachment(
            shoulderX = -0.18f, shoulderY = 0.74f,
            armPitchDeg = 24f - armSwing * 0.5f + blessLift + bowProgress * 22f,
            armRollDeg = 14f - bowProgress * 18f,
            armLength = 0.26f, armThickness = 0.082f,
            sleeveColor = p.tunic, handColor = p.skin, alpha = alpha, glow = glow
        ) { _ -> }

        // Right robed arm wielding the ornate Battle-Cleric Mystic Staff!
        val staffPitch = 34f + chantPulse * 6f * idleActive + armSwing * 0.4f + attackSwing * 58f - bowProgress * 22f
        drawArmWithAttachment(
            shoulderX = 0.18f, shoulderY = 0.74f,
            armPitchDeg = staffPitch, armRollDeg = -10f,
            armLength = 0.26f, armThickness = 0.082f,
            sleeveColor = p.tunic, handColor = p.skin, alpha = alpha, glow = glow
        ) { handMat ->
            val worldTilt = -staffPitch - 10f - attackSwing * 68f + bowProgress * 16f
            Matrix.setIdentityM(weaponMat, 0)
            Matrix.rotateM(weaponMat, 0, worldTilt, 1f, 0f, 0f)
            Matrix.scaleM(weaponMat, 0, 1.05f, 1.05f, 1.05f)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(clericStaffMesh, childMat, p.trim.r, p.trim.g, p.trim.b, alpha, 0.14f + glow, 72f)

            // Pulsing mystic crystal orb inside the staff head!
            val orbEmissive = (0.55f + 0.45f * chantPulse + abs(attackSwing) * 0.45f).coerceAtMost(1.0f)
            val orbScale = 0.072f + 0.014f * chantPulse + abs(attackSwing) * 0.025f
            Matrix.setIdentityM(weaponMat, 0)
            Matrix.rotateM(weaponMat, 0, worldTilt, 1f, 0f, 0f)
            Matrix.translateM(weaponMat, 0, 0f, 0.85f, 0f)
            Matrix.scaleM(weaponMat, 0, orbScale, orbScale, orbScale)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(sphereMesh, childMat, p.magicOrb.r, p.magicOrb.g, p.magicOrb.b, 0.95f * alpha, orbEmissive, 40f)
        }
    }

    /**
     * QUEEN: Sovereign warrior-queen in regal armored gown & royal cape, radiant 5-point crown,
     * striding legs, parrying buckler, and gleaming tall royal longsword!
     * Unique idle: poised royal sword-inspection flourish.
     */
    private fun drawQueenChampion(
        p: FactionPalette,
        pieceId: Int,
        alpha: Float,
        glow: Float,
        walkCycle: Float,
        walkIntensity: Float,
        attackSwing: Float,
        bowProgress: Float,
        timeSec: Float
    ) {
        val phase = pieceId * 1.29f
        val idleActive = if (walkIntensity < 0.05f && attackSwing == 0f && bowProgress < 0.05f) 1f else 0f
        val flourishCycle = (timeSec * 0.20f + phase * 0.15f) % 1f
        val swordFlourish = if (flourishCycle < 0.34f) sin((flourishCycle / 0.34f) * PI.toFloat()) * idleActive else 0f

        val legSwing = sin(walkCycle) * 30f * walkIntensity
        val armSwing = sin(walkCycle) * 22f * walkIntensity

        drawLeg(p, xOffset = -0.10f, hipY = 0.36f, length = 0.30f, thickness = 0.095f, swingDeg = legSwing + bowProgress * 22f, alpha = alpha, glow = glow)
        drawLeg(p, xOffset = 0.10f, hipY = 0.36f, length = 0.30f, thickness = 0.095f, swingDeg = -legSwing - bowProgress * 22f, alpha = alpha, glow = glow)

        drawPart(pieceRootMat, robeConeMesh, 0f, 0.20f, 0f, 0.56f, 0.44f, 0.50f, p.tunic, alpha, 0.06f + glow, 44f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.68f, 0f, 0.28f, 0.30f, 0.20f, p.armor, alpha, 0.08f + glow, 64f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.54f, 0.14f, 0.30f, 0.62f, 0.04f, p.cape, alpha, 0.08f + glow, 30f)
        drawPart(pieceRootMat, sphereMesh, -0.17f, 0.80f, 0f, 0.075f, 0.075f, 0.075f, p.trim, alpha, 0.10f + glow, 72f)
        drawPart(pieceRootMat, sphereMesh, 0.17f, 0.80f, 0f, 0.075f, 0.075f, 0.075f, p.trim, alpha, 0.10f + glow, 72f)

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
        drawPart(pieceRootMat, sphereMesh, 0f, 1.24f, 0f, 0.052f, 0.052f, 0.052f, p.magicOrb, alpha, 0.55f + 0.25f * swordFlourish, 64f)

        // Left arm with royal shield
        drawArmWithAttachment(
            shoulderX = -0.19f, shoulderY = 0.78f,
            armPitchDeg = 22f - armSwing * 0.6f + bowProgress * 18f,
            armRollDeg = 12f - bowProgress * 14f,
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

        // Right arm wielding the gleaming Royal Longsword (regal flourish when idle, dips on curtsy/bow!)
        val swordPitch = 40f + swordFlourish * 24f + armSwing * 0.6f + attackSwing * 75f - bowProgress * 26f
        drawArmWithAttachment(
            shoulderX = 0.19f, shoulderY = 0.78f,
            armPitchDeg = swordPitch, armRollDeg = -12f,
            armLength = 0.27f, armThickness = 0.078f,
            sleeveColor = p.armor, handColor = p.skin, alpha = alpha, glow = glow
        ) { handMat ->
            Matrix.setIdentityM(weaponMat, 0)
            Matrix.rotateM(weaponMat, 0, -swordPitch - 16f - swordFlourish * 22f - attackSwing * 80f - bowProgress * 18f, 1f, 0f, 0f)
            Matrix.scaleM(weaponMat, 0, 1.24f, 1.28f, 1.15f)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(swordMesh, childMat, p.blade.r, p.blade.g, p.blade.b, alpha, 0.16f + glow, 84f)
        }
    }

    /**
     * KING: Shy King Chess (White) & Dark Monarch (Black) with royal boots & legs, regal velvet cape,
     * cross-topped Sovereign Crown, defensive royal blade at left, and Royal Command Scepter in right arm.
     * Unique idle: King Chess shyly fidgets & tucks his shortsword close; Dark Monarch taps his commanding scepter.
     */
    private fun drawKingSovereign(
        isKingChess: Boolean,
        p: FactionPalette,
        pieceId: Int,
        alpha: Float,
        highlightGlow: Float,
        walkCycle: Float,
        walkIntensity: Float,
        attackSwing: Float,
        kingPointProgress: Float,
        timeSec: Float
    ) {
        val phase = pieceId * 1.13f
        val idleActive = if (walkIntensity < 0.05f && attackSwing == 0f && kingPointProgress < 0.1f) 1f else 0f
        val shyFidget = if (isKingChess) sin(timeSec * 2.3f + phase).coerceAtLeast(0f) * idleActive else 0f
        val scepterTap = if (!isKingChess) {
            val cyc = (timeSec * 0.25f + phase * 0.1f) % 1f
            if (cyc < 0.22f) sin((cyc / 0.22f) * PI.toFloat()) * idleActive else 0f
        } else 0f

        val legSwing = sin(walkCycle) * 28f * walkIntensity
        val armSwing = sin(walkCycle) * 18f * walkIntensity

        drawLeg(p, xOffset = -0.11f, hipY = 0.38f, length = 0.32f, thickness = 0.105f, swingDeg = legSwing, alpha = alpha, glow = highlightGlow)
        drawLeg(p, xOffset = 0.11f, hipY = 0.38f, length = 0.32f, thickness = 0.105f, swingDeg = -legSwing, alpha = alpha, glow = highlightGlow)

        drawPart(pieceRootMat, robeConeMesh, 0f, 0.24f, 0f, 0.56f, 0.38f, 0.48f, p.tunic, alpha, 0.06f + highlightGlow, 40f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.70f, 0f, 0.32f, 0.34f, 0.22f, p.tunic, alpha, 0.06f + highlightGlow, 44f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.70f, -0.01f, 0.13f, 0.32f, 0.23f, p.cape, alpha, 0.10f + highlightGlow, 36f)
        drawPart(pieceRootMat, boxMesh, 0f, 0.54f, 0.155f, 0.36f, 0.68f, 0.045f, p.cape, alpha, 0.10f + highlightGlow, 32f)
        drawPart(pieceRootMat, cylinderMesh, 0f, 0.87f, 0f, 0.36f, 0.07f, 0.30f, p.trim, alpha, 0.14f + highlightGlow, 72f)

        drawPart(pieceRootMat, sphereMesh, 0f, 1.02f, 0f, 0.125f, 0.125f, 0.125f, p.skin, alpha, 0.05f, 24f)
        if (isKingChess) {
            drawPart(pieceRootMat, sphereMesh, -0.065f, 1.00f, -0.10f, 0.032f, 0.022f, 0.02f, ColorRgb(0.95f, 0.52f, 0.52f), alpha, 0.15f + shyFidget * 0.12f, 16f)
            drawPart(pieceRootMat, sphereMesh, 0.065f, 1.00f, -0.10f, 0.032f, 0.022f, 0.02f, ColorRgb(0.95f, 0.52f, 0.52f), alpha, 0.15f + shyFidget * 0.12f, 16f)
        }
        drawPart(pieceRootMat, cylinderMesh, 0f, 1.14f, 0f, 0.29f, 0.12f, 0.29f, p.trim, alpha, 0.16f + highlightGlow, 76f)
        drawPart(pieceRootMat, sphereMesh, 0f, 1.20f, 0f, 0.12f, 0.07f, 0.12f, p.cape, alpha, 0.12f + highlightGlow, 40f)
        drawPart(pieceRootMat, boxMesh, 0f, 1.35f, 0f, 0.048f, 0.20f, 0.048f, p.trim, alpha, 0.18f + highlightGlow, 80f)
        drawPart(pieceRootMat, boxMesh, 0f, 1.38f, 0f, 0.15f, 0.048f, 0.048f, p.trim, alpha, 0.18f + highlightGlow, 80f)

        // Left arm (shyly tucked closer when King Chess fidgets, slashes defensive royal shortsword in combat!)
        val leftPitch = (if (isKingChess) 26f + shyFidget * 14f else 22f - armSwing * 0.5f) + attackSwing * 68f
        val leftRoll = if (isKingChess && attackSwing == 0f) -12f - shyFidget * 8f else 10f
        drawArmWithAttachment(
            shoulderX = -0.21f, shoulderY = 0.82f,
            armPitchDeg = leftPitch, armRollDeg = leftRoll,
            armLength = 0.27f, armThickness = 0.088f,
            sleeveColor = p.tunic, handColor = p.skin, alpha = alpha, glow = highlightGlow
        ) { handMat ->
            Matrix.setIdentityM(weaponMat, 0)
            Matrix.rotateM(weaponMat, 0, -leftPitch - 32f - attackSwing * 62f, 1f, 0f, 0f)
            Matrix.scaleM(weaponMat, 0, 0.78f, 0.78f, 0.78f)
            Matrix.multiplyMM(childMat, 0, handMat, 0, weaponMat, 0)
            drawMeshWithMatrix(swordMesh, childMat, p.blade.r, p.blade.g, p.blade.b, alpha, 0.12f + highlightGlow, 76f)
        }

        // Right arm with Royal Command Scepter!
        val pointBob = sin(timeSec * 5.2f) * 5f * kingPointProgress
        val rightPitch = Math3D.lerp(
            26f + scepterTap * 22f + armSwing * 0.5f,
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
                0.18f + 0.28f * kingPointProgress + highlightGlow,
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
        elapsedMs: Long,
        timeSec: Float
    ) {
        if (anim != null) {
            if (anim.hasKingCommand && elapsedMs < anim.bowStartMs) return
            if (anim.isCaptureDuel && elapsedMs >= anim.combatStartMs) return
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
        private const val SIDELINE_SURFACE_Y = -0.04f

        private const val SHOT_NONE = 0
        private const val SHOT_KING = 1
        private const val SHOT_WALK_SPAWN = 2
        private const val SHOT_COMBAT_DUEL = 3
        private const val SHOT_SPECTATOR = 4
        private const val SHOT_COMBAT_FINISH = 5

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
