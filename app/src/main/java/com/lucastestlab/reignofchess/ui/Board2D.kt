package com.lucastestlab.reignofchess.ui

import android.os.SystemClock
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucastestlab.reignofchess.engine.ChessBoardState
import com.lucastestlab.reignofchess.engine.ChessEngine
import com.lucastestlab.reignofchess.engine.ChessMove
import com.lucastestlab.reignofchess.engine.ChessPiece
import com.lucastestlab.reignofchess.engine.GameStatus
import com.lucastestlab.reignofchess.engine.PieceColor
import com.lucastestlab.reignofchess.engine.PieceType
import com.lucastestlab.reignofchess.engine.Square
import com.lucastestlab.reignofchess.gl3d.Math3D
import com.lucastestlab.reignofchess.gl3d.PieceWalkAnimation
import com.lucastestlab.reignofchess.gl3d.Vec3
import com.lucastestlab.reignofchess.ui.theme.AntiqueGold
import com.lucastestlab.reignofchess.ui.theme.BoardBorderWood
import com.lucastestlab.reignofchess.ui.theme.BoardDarkSquare
import com.lucastestlab.reignofchess.ui.theme.BoardLightSquare
import com.lucastestlab.reignofchess.ui.theme.CrimsonAccent
import com.lucastestlab.reignofchess.ui.theme.EmeraldGlow
import com.lucastestlab.reignofchess.ui.theme.ParchmentCream
import com.lucastestlab.reignofchess.ui.theme.ParchmentText
import com.lucastestlab.reignofchess.ui.theme.RoyalObsidian
import com.lucastestlab.reignofchess.ui.theme.RoyalSlate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

// Chosen-side opening ceremony constants — identical timing & order to 3D mode!
private val WHITE_OPENING_ORDER_2D = listOf(
    Square(6, 0), Square(6, 1), Square(6, 2), Square(6, 3),
    Square(6, 4), Square(6, 5), Square(6, 6), Square(6, 7),
    Square(7, 0), Square(7, 1), Square(7, 2), Square(7, 3),
    Square(7, 5), Square(7, 6), Square(7, 7),
    Square(7, 4) // White King Chess finale!
)

private val BLACK_OPENING_ORDER_2D = listOf(
    Square(1, 7), Square(1, 6), Square(1, 5), Square(1, 4),
    Square(1, 3), Square(1, 2), Square(1, 1), Square(1, 0),
    Square(0, 7), Square(0, 6), Square(0, 5), Square(0, 3),
    Square(0, 2), Square(0, 1), Square(0, 0),
    Square(0, 4) // Black King finale!
)

private const val CEREMONY_2D_APPROACH_END = 0.75f
private const val CEREMONY_2D_PIECE_STEP = 0.44f
private const val CEREMONY_2D_ROW_END = 7.35f       // 0.75 + 15 * 0.44
private const val CEREMONY_2D_KING_ENTER_END = 7.90f
private const val CEREMONY_2D_KING_HOLD_END = 8.65f
private const val CEREMONY_2D_KING_PLACE_END = 9.35f
private const val CEREMONY_2D_HAND_LIFT_END = 9.95f
private const val CEREMONY_2D_TOTAL_SEC = 11.75f

/**
 * Full-parity 2D Living Chess view:
 * - Same real-time piece spacing & non-pushing corridor physics as 3D (Knights glide cleanly
 *   down the centerline while flanking pawns part smoothly into open space without pushing neighbors!)
 * - Exact same march speed, King Command beat, polite Bow/Kneel, smooth zero-jumpcut Arrival Settle,
 *   Combat Mode clash with sparks, and Sideline Farewell arc to the side trays
 * - Same Chosen-Side (White or Black) board orientation & Floating Hand Opening Ceremony
 * - Shy King Chess portrait & royal parchment speech bubble
 */
@Composable
fun Chess2DView(
    boardState: ChessBoardState,
    playerColor: PieceColor,
    selectedSquare: Square?,
    legalTargets: Set<Square>,
    stagedMove: ChessMove?,
    activeAnimation: PieceWalkAnimation?,
    openingCeremonyNonce: Int,
    isOpeningCeremonyRunning: Boolean,
    kingCommandHeadline: String,
    kingSubtitle: String,
    onSquareTapped: (Square) -> Unit,
    onOpeningCeremonyFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        val isWideLandscape = maxWidth > maxHeight + 80.dp

        if (isWideLandscape) {
            val boardSide = minOf(maxHeight, maxWidth * 0.54f)
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
            ) {
                // Left sideline tray (opponent's captured pieces)
                CapturedSidelineTray2D(
                    pieces = if (playerColor == PieceColor.WHITE) boardState.capturedByBlack else boardState.capturedByWhite,
                    modifier = Modifier
                        .height(boardSide)
                        .width(42.dp)
                )

                Living2DBoardStage(
                    boardState = boardState,
                    playerColor = playerColor,
                    selectedSquare = selectedSquare,
                    legalTargets = legalTargets,
                    stagedMove = stagedMove,
                    activeAnimation = activeAnimation,
                    openingCeremonyNonce = openingCeremonyNonce,
                    isOpeningCeremonyRunning = isOpeningCeremonyRunning,
                    onSquareTapped = onSquareTapped,
                    onOpeningCeremonyFinished = onOpeningCeremonyFinished,
                    modifier = Modifier.size(boardSide)
                )

                // Right sideline tray (player's captured pieces)
                CapturedSidelineTray2D(
                    pieces = if (playerColor == PieceColor.WHITE) boardState.capturedByWhite else boardState.capturedByBlack,
                    modifier = Modifier
                        .height(boardSide)
                        .width(42.dp)
                )

                KingChessSpeechBubble(
                    headline = kingCommandHeadline,
                    subtitle = kingSubtitle,
                    modifier = Modifier
                        .widthIn(min = 210.dp, max = 350.dp)
                        .weight(1f, fill = false)
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KingChessSpeechBubble(
                    headline = kingCommandHeadline,
                    subtitle = kingSubtitle,
                    modifier = Modifier.fillMaxWidth()
                )

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val boardSide = minOf(maxWidth - 96.dp, maxHeight).coerceAtLeast(180.dp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CapturedSidelineTray2D(
                            pieces = if (playerColor == PieceColor.WHITE) boardState.capturedByBlack else boardState.capturedByWhite,
                            modifier = Modifier
                                .height(boardSide)
                                .width(36.dp)
                        )
                        Living2DBoardStage(
                            boardState = boardState,
                            playerColor = playerColor,
                            selectedSquare = selectedSquare,
                            legalTargets = legalTargets,
                            stagedMove = stagedMove,
                            activeAnimation = activeAnimation,
                            openingCeremonyNonce = openingCeremonyNonce,
                            isOpeningCeremonyRunning = isOpeningCeremonyRunning,
                            onSquareTapped = onSquareTapped,
                            onOpeningCeremonyFinished = onOpeningCeremonyFinished,
                            modifier = Modifier.size(boardSide)
                        )
                        CapturedSidelineTray2D(
                            pieces = if (playerColor == PieceColor.WHITE) boardState.capturedByWhite else boardState.capturedByBlack,
                            modifier = Modifier
                                .height(boardSide)
                                .width(36.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapturedSidelineTray2D(
    pieces: List<ChessPiece>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(RoyalObsidian.copy(alpha = 0.72f))
            .border(1.dp, AntiqueGold.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        val visible = pieces.take(16)
        val rows = visible.chunked(2)
        for (pair in rows) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(1.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (p in pair) {
                    Classic2DChessPiece(
                        piece = p,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

/**
 * Stateful 2D real-time physics & spacing engine mirroring [Chess3DRenderer]'s exact math:
 * - Same mesh-accurate radii (`0.30..0.39`) and strict `< 1.00f` lane-only trigger so bystanders never shove
 * - Exact deficit yielding + 6-pass non-penetration solver with 85% / 15% stationary-bystander protection
 * - Direct diagonal centerline Knight corridor & opposite non-clipping Castling arcs
 * - Synchronized local frame clock for zero-jumpcut arrival
 */
private class Board2DSpacingEngine {
    val pieceYieldOffsets = HashMap<Int, Vec3>(32)
    val pieceDesiredOffsets = HashMap<Int, Vec3>(32)
    val pieceStandingBases = HashMap<Int, Vec3>(32)
    val pieceStandingTypes = HashMap<Int, PieceType>(32)
    val pieceChosenYieldDir = HashMap<Int, Vec3>(32)
    val pieceYieldWalkPhase = HashMap<Int, Float>(32)
    val pieceYieldSpeed = HashMap<Int, Float>(32)
    private val activePieceIds = HashSet<Int>(32)

    private var spacingTrackedAnimStartMs: Long = -1L
    private var animFirstSeenStartMs: Long = -1L
    private var animLocalOriginMs: Long = 0L

    var timeSec: Float = 0f
    var ceremonyActive: Boolean = false
    var ceremonyElapsedSec: Float = 0f
    var ceremonyColor: PieceColor = PieceColor.WHITE
    private var lastCeremonyNonce: Int = -1

    var lastElapsedMs: Long = 0L
        private set
    var lastMovingWorldPos: Vec3? = null
        private set
    var lastCastlingRookPos: Vec3? = null
        private set

    fun syncCeremonyTrigger(
        nonce: Int,
        isRunning: Boolean,
        playerColor: PieceColor
    ) {
        if (isRunning && nonce != lastCeremonyNonce) {
            lastCeremonyNonce = nonce
            ceremonyActive = true
            ceremonyElapsedSec = 0f
            ceremonyColor = playerColor
        } else if (!isRunning && ceremonyActive) {
            ceremonyActive = false
        }
    }

    fun skipCeremony(onFinished: () -> Unit) {
        if (ceremonyActive) {
            ceremonyActive = false
            onFinished()
        }
    }

    fun step(
        boardState: ChessBoardState,
        anim: PieceWalkAnimation?,
        dtSec: Float,
        onCeremonyFinished: () -> Unit
    ) {
        val safeDt = dtSec.coerceIn(0.004f, 0.05f)
        timeSec += safeDt

        if (ceremonyActive) {
            if (anim != null) {
                ceremonyActive = false
                onCeremonyFinished()
            } else {
                ceremonyElapsedSec += safeDt
                if (ceremonyElapsedSec >= CEREMONY_2D_TOTAL_SEC) {
                    ceremonyActive = false
                    onCeremonyFinished()
                }
            }
        }

        // Synchronized local animation clock (identical to Chess3DRenderer — prevents mid-walk skips & jumpcuts!)
        val elapsedMs = if (anim != null) {
            val nowMs = SystemClock.uptimeMillis()
            if (anim.startTimeMs != animFirstSeenStartMs) {
                animFirstSeenStartMs = anim.startTimeMs
                animLocalOriginMs = nowMs
            }
            (nowMs - animLocalOriginMs).coerceAtLeast(0L)
        } else {
            animFirstSeenStartMs = -1L
            0L
        }
        lastElapsedMs = elapsedMs

        val inBowPhase = anim != null && anim.hasBowPhase && elapsedMs >= anim.bowStartMs && elapsedMs < anim.walkStartMs
        val inWalkPhase = anim != null && elapsedMs >= anim.walkStartMs && elapsedMs < anim.walkEndMs
        val inCombatMode = anim != null && anim.isCaptureDuel && elapsedMs >= anim.combatStartMs && elapsedMs < anim.sidelineStartMs
        val inSidelinePhase = anim != null && anim.isCaptureDuel && elapsedMs >= anim.sidelineStartMs

        val walkT = if (anim != null && elapsedMs >= anim.walkStartMs) {
            ((elapsedMs - anim.walkStartMs).toFloat() / anim.walkDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
        } else 0f
        val easedWalkT = Math3D.easeInOutCubic(walkT)

        val movingWorldPos = if (anim != null) computeAttackerWorldPosition(anim, elapsedMs) else null
        lastMovingWorldPos = movingWorldPos

        val animFromW = anim?.let { Math3D.boardToWorld(it.move.from) }
        val animToW = anim?.let {
            if (it.isCaptureDuel) computeCombatStandPosition(it) else Math3D.boardToWorld(it.move.to)
        }

        val castlingRookSquares = if (anim != null && (anim.move.isCastleKingside || anim.move.isCastleQueenside)) {
            val r = anim.move.from.row
            if (anim.move.isCastleKingside) Square(r, 7) to Square(r, 5)
            else Square(r, 0) to Square(r, 3)
        } else null

        val castlingRookPos = if (castlingRookSquares != null && anim != null && elapsedMs >= anim.walkStartMs) {
            val rFrom = Math3D.boardToWorld(castlingRookSquares.first)
            val rTo = Math3D.boardToWorld(castlingRookSquares.second)
            val backZ = if (anim.piece.color == PieceColor.WHITE) 0.36f else -0.36f
            val tArc = if (inWalkPhase) easedWalkT else 1f
            Math3D.lerpVec3(rFrom, rTo, tArc) + Vec3(0f, 0f, sin(tArc * PI.toFloat()) * backZ)
        } else null
        lastCastlingRookPos = castlingRookPos

        // Reset per-frame maps
        pieceDesiredOffsets.clear()
        pieceStandingBases.clear()
        pieceStandingTypes.clear()
        activePieceIds.clear()

        val currentAnimId = anim?.startTimeMs ?: -1L
        if (currentAnimId != spacingTrackedAnimStartMs) {
            spacingTrackedAnimStartMs = currentAnimId
            pieceChosenYieldDir.clear()
        }

        // 1. Collect standing pieces
        for ((sq, piece) in boardState.pieces) {
            activePieceIds.add(piece.id)
            if (anim != null && sq == anim.move.from) continue
            if (castlingRookSquares != null && sq == castlingRookSquares.first) continue
            if (anim != null && anim.capturedSquare == sq && (inCombatMode || inSidelinePhase)) continue

            pieceStandingBases[piece.id] = Math3D.boardToWorld(sq)
            pieceStandingTypes[piece.id] = piece.type
            pieceDesiredOffsets[piece.id] = Vec3(0f, 0f, 0f)
        }

        val staleIds = pieceYieldOffsets.keys.filter { it !in activePieceIds }
        for (id in staleIds) {
            pieceYieldOffsets.remove(id)
            pieceYieldWalkPhase.remove(id)
            pieceYieldSpeed.remove(id)
            pieceChosenYieldDir.remove(id)
        }

        val capturedDefenderId = if (anim?.capturedSquare != null) boardState.pieces[anim.capturedSquare]?.id else null

        // 2. Precise lane-only avoidance (identical constants & math to Chess3DRenderer!)
        val moverActive = anim != null && (inBowPhase || inWalkPhase)
        val moverRadius = if (anim != null) pieceCollisionRadius(anim.piece.type) else 0.32f
        if (moverActive && movingWorldPos != null && animFromW != null && animToW != null) {
            val isKnight = anim.piece.type == PieceType.KNIGHT
            val segDx = animToW.x - animFromW.x
            val segDz = animToW.z - animFromW.z
            val segLenSq = (segDx * segDx + segDz * segDz).coerceAtLeast(0.001f)
            val liveRadius = if (isKnight) 2.25f else 1.85f
            val phaseFactor = if (inBowPhase) 0.50f else 1.0f

            for ((id, basePos) in pieceStandingBases) {
                if (id == capturedDefenderId) continue

                val projT = ((basePos.x - animFromW.x) * segDx + (basePos.z - animFromW.z) * segDz) / segLenSq
                if (projT < -0.06f || projT > 1.06f) continue

                val selfRadius = pieceCollisionRadius(pieceStandingTypes[id] ?: PieceType.PAWN)
                val neededClearDist = (moverRadius + selfRadius + 0.14f).coerceAtMost(0.88f)
                val triggerDist = (neededClearDist + 0.05f).coerceAtMost(0.93f)

                val (segDist, rawSegPush) = Math3D.distanceAndPushAwayFromSegmentXZ(basePos, animFromW, animToW)
                val liveVec = Vec3(basePos.x - movingWorldPos.x, 0f, basePos.z - movingWorldPos.z)
                val liveDist = liveVec.length()

                if (segDist < triggerDist && liveDist < liveRadius) {
                    val pushDir = pieceChosenYieldDir.getOrPut(id) {
                        chooseClearYieldDirection(id, basePos, animFromW, animToW, rawSegPush, segDist)
                    }
                    val exactDeficit = (neededClearDist - segDist).coerceAtLeast(0.06f)
                    val liveProximity = Math3D.smoothstep(((liveRadius - liveDist) / (liveRadius * 0.52f)).coerceIn(0f, 1f))
                    val strength = exactDeficit * liveProximity * phaseFactor
                    pieceDesiredOffsets[id] = clampBoardYield(basePos, Vec3(pushDir.x * strength, 0f, pushDir.z * strength))
                }
            }
        }

        // 3. Spring-integrate live positions smoothly toward desired yield offsets
        val prevLiveOffsets = HashMap<Int, Vec3>(activePieceIds.size)
        for (id in activePieceIds) {
            val prev = pieceYieldOffsets[id] ?: Vec3(0f, 0f, 0f)
            prevLiveOffsets[id] = prev
            val target = pieceDesiredOffsets[id] ?: Vec3(0f, 0f, 0f)
            val steppingOut = target.length() > prev.length()
            val springRate = if (steppingOut) 11.0f else 4.5f
            val next = Math3D.lerpVec3(prev, target, (safeDt * springRate).coerceIn(0.06f, 1f))
            pieceYieldOffsets[id] = if (next.length() < 0.003f && target.length() < 0.003f) Vec3(0f, 0f, 0f) else next
        }

        // 4. Clean 6-pass non-penetration solver (identical to 3D!)
        val ids = pieceStandingBases.keys.toList()
        repeat(6) {
            if (moverActive && movingWorldPos != null) {
                for (id in ids) {
                    if (id == capturedDefenderId) continue
                    val base = pieceStandingBases[id] ?: continue
                    val off = pieceYieldOffsets[id] ?: Vec3(0f, 0f, 0f)
                    val dx = (base.x + off.x) - movingWorldPos.x
                    val dz = (base.z + off.z) - movingWorldPos.z
                    val dist = sqrt(dx * dx + dz * dz)
                    val minClear = moverRadius + pieceCollisionRadius(pieceStandingTypes[id] ?: PieceType.PAWN) + 0.08f
                    if (dist < minClear) {
                        val pushDir = pieceChosenYieldDir[id] ?: if (dist > 0.02f) Vec3(dx / dist, 0f, dz / dist) else Vec3(1f, 0f, 0f)
                        val pushAmt = minClear - dist
                        pieceYieldOffsets[id] = clampBoardYield(base, Vec3(off.x + pushDir.x * pushAmt, 0f, off.z + pushDir.z * pushAmt))
                    }
                }
            }

            if (castlingRookPos != null && inWalkPhase) {
                for (id in ids) {
                    val base = pieceStandingBases[id] ?: continue
                    val off = pieceYieldOffsets[id] ?: Vec3(0f, 0f, 0f)
                    val dx = (base.x + off.x) - castlingRookPos.x
                    val dz = (base.z + off.z) - castlingRookPos.z
                    val dist = sqrt(dx * dx + dz * dz)
                    val minClear = 0.34f + pieceCollisionRadius(pieceStandingTypes[id] ?: PieceType.PAWN) + 0.06f
                    if (dist < minClear && dist > 0.01f) {
                        val pushAmt = minClear - dist
                        pieceYieldOffsets[id] = clampBoardYield(base, Vec3(off.x + (dx / dist) * pushAmt, 0f, off.z + (dz / dist) * pushAmt))
                    }
                }
            }

            for (i in ids.indices) {
                val idA = ids[i]
                val baseA = pieceStandingBases[idA] ?: continue
                var offA = pieceYieldOffsets[idA] ?: Vec3(0f, 0f, 0f)
                val rA = pieceCollisionRadius(pieceStandingTypes[idA] ?: PieceType.PAWN)

                for (j in i + 1 until ids.size) {
                    val idB = ids[j]
                    val baseB = pieceStandingBases[idB] ?: continue
                    var offB = pieceYieldOffsets[idB] ?: Vec3(0f, 0f, 0f)
                    val rB = pieceCollisionRadius(pieceStandingTypes[idB] ?: PieceType.PAWN)

                    val dx = (baseB.x + offB.x) - (baseA.x + offA.x)
                    val dz = (baseB.z + offB.z) - (baseA.z + offA.z)
                    val dist = sqrt(dx * dx + dz * dz)
                    val minDist = rA + rB + 0.04f

                    if (dist < minDist && dist > 0.001f) {
                        val overlap = minDist - dist
                        val nx = dx / dist
                        val nz = dz / dist
                        val aMoving = offA.length() > 0.02f
                        val bMoving = offB.length() > 0.02f
                        val weightA = when {
                            aMoving && !bMoving -> 0.85f
                            !aMoving && bMoving -> 0.15f
                            else -> 0.50f
                        }
                        val weightB = 1f - weightA

                        offA = clampBoardYield(baseA, Vec3(offA.x - nx * overlap * weightA, 0f, offA.z - nz * overlap * weightA))
                        offB = clampBoardYield(baseB, Vec3(offB.x + nx * overlap * weightB, 0f, offB.z + nz * overlap * weightB))
                        pieceYieldOffsets[idA] = offA
                        pieceYieldOffsets[idB] = offB
                    }
                }
            }
        }

        // 5. Velocity-driven footwork rhythm for teammates stepping aside
        for (id in activePieceIds) {
            val prev = prevLiveOffsets[id] ?: Vec3(0f, 0f, 0f)
            val now = pieceYieldOffsets[id] ?: Vec3(0f, 0f, 0f)
            val stepDist = (now - prev).length()
            val instantSpeed = stepDist / safeDt
            val prevSpeed = pieceYieldSpeed[id] ?: 0f
            val smoothedSpeed = Math3D.lerp(prevSpeed, instantSpeed, (safeDt * 12f).coerceIn(0.12f, 1f))
            pieceYieldSpeed[id] = if (smoothedSpeed < 0.01f) 0f else smoothedSpeed
            if (stepDist > 0.0005f) {
                val curPhase = pieceYieldWalkPhase[id] ?: (id * 1.1f)
                pieceYieldWalkPhase[id] = curPhase + stepDist * 19.5f
            }
        }
    }

    private fun pieceCollisionRadius(type: PieceType): Float = when (type) {
        PieceType.PAWN -> 0.30f
        PieceType.BISHOP -> 0.31f
        PieceType.QUEEN -> 0.32f
        PieceType.KING -> 0.32f
        PieceType.ROOK -> 0.34f
        PieceType.KNIGHT -> 0.39f
    }

    fun computeCombatStandPosition(anim: PieceWalkAnimation): Vec3 {
        val defenderSq = anim.capturedSquare ?: anim.move.to
        val defenderW = Math3D.boardToWorld(defenderSq)
        val approachOrigin = Math3D.boardToWorld(anim.move.from)
        val approachDir = (defenderW - approachOrigin).let { v ->
            if (v.length() > 0.01f) v.normalized() else Vec3(0f, 0f, -1f)
        }
        val standDist = if (anim.piece.type == PieceType.KNIGHT || anim.capturedPiece?.type == PieceType.KNIGHT) {
            1.02f
        } else {
            0.86f
        }
        return defenderW - approachDir * standDist
    }

    private fun computeGroundWalkPoint(
        from: Square,
        to: Square,
        pieceType: PieceType,
        t: Float,
        isCastlingMove: Boolean = false,
        pieceColor: PieceColor = PieceColor.WHITE
    ): Vec3 {
        val fromW = Math3D.boardToWorld(from)
        val toW = Math3D.boardToWorld(to)
        val clamped = t.coerceIn(0f, 1f)
        val base = Math3D.lerpVec3(fromW, toW, clamped)
        if (isCastlingMove && pieceType == PieceType.KING) {
            val forwardZ = if (pieceColor == PieceColor.WHITE) -0.34f else 0.34f
            return base + Vec3(0f, 0f, sin(clamped * PI.toFloat()) * forwardZ)
        }
        return base
    }

    private fun computeWalkPointToTarget(
        from: Square,
        destWorld: Vec3,
        pieceType: PieceType,
        t: Float,
        isCastlingMove: Boolean = false,
        pieceColor: PieceColor = PieceColor.WHITE
    ): Vec3 {
        val fromW = Math3D.boardToWorld(from)
        val clamped = t.coerceIn(0f, 1f)
        val base = Math3D.lerpVec3(fromW, destWorld, clamped)
        if (isCastlingMove && pieceType == PieceType.KING) {
            val forwardZ = if (pieceColor == PieceColor.WHITE) -0.34f else 0.34f
            return base + Vec3(0f, 0f, sin(clamped * PI.toFloat()) * forwardZ)
        }
        return base
    }

    private fun computeAttackerWorldPosition(anim: PieceWalkAnimation, elapsedMs: Long): Vec3 {
        val fromW = Math3D.boardToWorld(anim.move.from)
        if (elapsedMs < anim.walkStartMs) return fromW
        val walkElapsed = (elapsedMs - anim.walkStartMs).coerceAtLeast(0L)
        val toW = Math3D.boardToWorld(anim.move.to)
        val isCastling = anim.move.isCastleKingside || anim.move.isCastleQueenside

        if (!anim.isCaptureDuel) {
            if (elapsedMs >= anim.walkEndMs) return toW
            val walkT = (walkElapsed.toFloat() / anim.walkDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            return computeGroundWalkPoint(
                from = anim.move.from,
                to = anim.move.to,
                pieceType = anim.piece.type,
                t = Math3D.easeInOutCubic(walkT),
                isCastlingMove = isCastling,
                pieceColor = anim.piece.color
            )
        }

        val standPos = computeCombatStandPosition(anim)
        return when {
            elapsedMs < anim.combatStartMs -> {
                val walkT = (walkElapsed.toFloat() / anim.walkDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                computeWalkPointToTarget(anim.move.from, standPos, anim.piece.type, Math3D.easeInOutCubic(walkT))
            }
            elapsedMs < anim.sidelineStartMs -> {
                val combatT = ((elapsedMs - anim.combatStartMs).toFloat() / anim.combatDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                val defenderW = Math3D.boardToWorld(anim.capturedSquare!!)
                val duelDir = (defenderW - standPos).let { v ->
                    if (v.length() > 0.01f) v.normalized() else Vec3(0f, 0f, -1f)
                }
                val lunge = if (combatT in 0.64f..0.92f) {
                    sin(((combatT - 0.64f) / 0.28f) * PI.toFloat()) * 0.14f
                } else 0f
                standPos + duelDir * lunge
            }
            else -> {
                val postT = ((elapsedMs - anim.sidelineStartMs).toFloat() / anim.sidelineDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                val claimT = Math3D.easeInOutCubic((postT / 0.55f).coerceIn(0f, 1f))
                Math3D.lerpVec3(standPos, toW, claimT)
            }
        }
    }

    private fun chooseClearYieldDirection(
        selfId: Int,
        basePos: Vec3,
        fromW: Vec3,
        toW: Vec3,
        rawSegPush: Vec3,
        segDist: Float
    ): Vec3 {
        val travel = (toW - fromW).let { v ->
            val f = Vec3(v.x, 0f, v.z)
            if (f.length() > 0.01f) f.normalized() else Vec3(0f, 0f, -1f)
        }
        val perpA = Vec3(-travel.z, 0f, travel.x)
        val perpB = Vec3(travel.z, 0f, -travel.x)

        val sideDir = if (segDist >= 0.08f) {
            if (perpA.x * rawSegPush.x + perpA.z * rawSegPush.z >= 0f) perpA else perpB
        } else {
            perpA
        }

        val candidates = if (segDist >= 0.08f) {
            listOf(
                sideDir,
                (sideDir + travel * 0.72f).normalized(),
                (sideDir - travel * 0.72f).normalized(),
                (sideDir + Vec3(0f, 0f, -0.75f)).normalized(),
                (sideDir + Vec3(0f, 0f, 0.75f)).normalized()
            )
        } else {
            listOf(
                perpA,
                perpB,
                (perpA + travel * 0.72f).normalized(),
                (perpB + travel * 0.72f).normalized(),
                (perpA - travel * 0.72f).normalized(),
                (perpB - travel * 0.72f).normalized()
            )
        }

        var bestDir = sideDir
        var bestScore = Float.MAX_VALUE
        for (dir in candidates) {
            val candPos = basePos + dir * 0.45f
            val (candSegDist, _) = Math3D.distanceAndPushAwayFromSegmentXZ(candPos, fromW, toW)
            var score = scoreYieldSpot(candPos, selfId)
            if (candSegDist <= segDist + 0.14f) {
                score += 6.0f
            }
            if (score < bestScore) {
                bestScore = score
                bestDir = dir
            }
        }
        return bestDir
    }

    private fun scoreYieldSpot(candidatePos: Vec3, selfId: Int): Float {
        var score = 0f
        if (abs(candidatePos.x) > 3.95f) score += (abs(candidatePos.x) - 3.95f) * 3.0f
        if (abs(candidatePos.z) > 3.95f) score += (abs(candidatePos.z) - 3.95f) * 3.0f
        for ((otherId, otherBase) in pieceStandingBases) {
            if (otherId == selfId) continue
            val dx = candidatePos.x - otherBase.x
            val dz = candidatePos.z - otherBase.z
            val d = sqrt(dx * dx + dz * dz)
            if (d < 0.92f) {
                score += (0.92f - d) * 6.5f
            }
        }
        return score
    }

    private fun clampBoardYield(basePos: Vec3, rawOffset: Vec3): Vec3 {
        val len = rawOffset.length()
        val capped = if (len > 0.75f) rawOffset * (0.75f / len) else rawOffset
        val finalX = (basePos.x + capped.x).coerceIn(-4.10f, 4.10f) - basePos.x
        val finalZ = (basePos.z + capped.z).coerceIn(-4.10f, 4.10f) - basePos.z
        return Vec3(finalX, 0f, finalZ)
    }
}

@Composable
private fun Living2DBoardStage(
    boardState: ChessBoardState,
    playerColor: PieceColor,
    selectedSquare: Square?,
    legalTargets: Set<Square>,
    stagedMove: ChessMove?,
    activeAnimation: PieceWalkAnimation?,
    openingCeremonyNonce: Int,
    isOpeningCeremonyRunning: Boolean,
    onSquareTapped: (Square) -> Unit,
    onOpeningCeremonyFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val flipForBlack = playerColor == PieceColor.BLACK
    val engine = remember { Board2DSpacingEngine() }

    val latestBoard by rememberUpdatedState(boardState)
    val latestAnim by rememberUpdatedState(activeAnimation)
    val latestCeremonyFinished by rememberUpdatedState(onOpeningCeremonyFinished)
    val latestSquareTapped by rememberUpdatedState(onSquareTapped)
    val latestFlip by rememberUpdatedState(flipForBlack)

    engine.syncCeremonyTrigger(openingCeremonyNonce, isOpeningCeremonyRunning, playerColor)

    // Draw-phase frame clock (zero Composable recompositions per frame!)
    var frameTick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nowNanos ->
                val dtSec = if (lastNanos == 0L) 0.016f else (nowNanos - lastNanos) / 1_000_000_000f
                lastNanos = nowNanos
                engine.step(
                    boardState = latestBoard,
                    anim = latestAnim,
                    dtSec = dtSec,
                    onCeremonyFinished = { latestCeremonyFinished() }
                )
                frameTick = nowNanos
            }
        }
    }

    val checkedKingSq = if (boardState.status == GameStatus.CHECK ||
        boardState.status == GameStatus.CHECKMATE_WHITE_WINS ||
        boardState.status == GameStatus.CHECKMATE_BLACK_WINS
    ) {
        boardState.findKing(boardState.activeTurn)
    } else null

    val stagedPathSquares = remember(stagedMove, boardState) {
        if (stagedMove != null) {
            val p = boardState.pieceAt(stagedMove.from)
            if (p != null) ChessEngine.getPathSquares(stagedMove.from, stagedMove.to, p.type).toSet()
            else emptySet()
        } else emptySet()
    }

    val infiniteTransition = rememberInfiniteTransition(label = "litSquarePulse2D")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowAlpha2D"
    )

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(BoardBorderWood)
            .border(2.dp, AntiqueGold.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .padding(6.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (engine.ceremonyActive) {
                        engine.skipCeremony { latestCeremonyFinished() }
                        return@detectTapGestures
                    }
                    val cellW = size.width / 8f
                    val cellH = size.height / 8f
                    val displayCol = floor(offset.x / cellW).toInt().coerceIn(0, 7)
                    val displayRow = floor(offset.y / cellH).toInt().coerceIn(0, 7)
                    val boardCol = if (latestFlip) 7 - displayCol else displayCol
                    val boardRow = if (latestFlip) 7 - displayRow else displayRow
                    latestSquareTapped(Square(boardRow, boardCol))
                }
            }
    ) {
        // 1. Static 8x8 board tiles, highlights & rank/file labels
        Column(modifier = Modifier.fillMaxSize()) {
            for (displayRow in 0..7) {
                Row(modifier = Modifier.weight(1f)) {
                    for (displayCol in 0..7) {
                        val row = if (flipForBlack) 7 - displayRow else displayRow
                        val col = if (flipForBlack) 7 - displayCol else displayCol
                        val sq = Square(row, col)
                        val isLight = (row + col) % 2 == 0
                        val piece = boardState.pieceAt(sq)
                        val isSelected = sq == selectedSquare
                        val isLegalTarget = sq in legalTargets
                        val isStagedDest = sq == stagedMove?.to
                        val isStagedPath = sq in stagedPathSquares && !isStagedDest
                        val isLastMove = sq == boardState.lastMove?.move?.from || sq == boardState.lastMove?.move?.to
                        val isCheckedKing = sq == checkedKingSq

                        val squareColor = when {
                            isStagedDest -> EmeraldGlow.copy(alpha = glowAlpha)
                            isCheckedKing -> CrimsonAccent.copy(alpha = 0.78f)
                            isSelected -> AntiqueGold.copy(alpha = 0.85f)
                            isLastMove -> if (isLight) Color(0xFFE7DA8A) else Color(0xFFB39848)
                            else -> if (isLight) BoardLightSquare else BoardDarkSquare
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(squareColor),
                            contentAlignment = Alignment.Center
                        ) {
                            if (displayCol == 0) {
                                Text(
                                    text = "${8 - row}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isLight) BoardDarkSquare else BoardLightSquare,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(start = 2.dp, top = 1.dp)
                                )
                            }
                            if (displayRow == 7) {
                                Text(
                                    text = "${'a' + col}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isLight) BoardDarkSquare else BoardLightSquare,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 2.dp, bottom = 1.dp)
                                )
                            }

                            if (isStagedPath) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawCircle(
                                        color = EmeraldGlow.copy(alpha = 0.55f),
                                        radius = size.minDimension * 0.14f
                                    )
                                }
                            } else if (isLegalTarget && !isStagedDest) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    if (piece != null) {
                                        drawCircle(
                                            color = CrimsonAccent.copy(alpha = 0.72f),
                                            radius = size.minDimension * 0.44f,
                                            style = Stroke(width = size.minDimension * 0.10f)
                                        )
                                    } else {
                                        drawCircle(
                                            color = Color(0xFF1F6E8C).copy(alpha = 0.65f),
                                            radius = size.minDimension * 0.17f
                                        )
                                    }
                                }
                            }

                            if (isStagedDest) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .border(2.5.dp, Color.White)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Real-time 60 FPS Living Pieces, Spacing, Combat, Sideline Farewell & Floating Hand Ceremony Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read draw-phase tick so only Canvas redraws each frame
            if (frameTick == Long.MIN_VALUE) return@Canvas

            val cellSize = size.minDimension / 8f
            val pieceBoxSize = cellSize * 0.90f
            val timeSec = engine.timeSec
            val anim = activeAnimation
            val elapsedMs = engine.lastElapsedMs

            fun worldToCanvasCenter(worldPos: Vec3): Offset {
                val bCol = worldPos.x + 3.5f
                val bRow = worldPos.z + 3.5f
                val dCol = if (flipForBlack) 7f - bCol else bCol
                val dRow = if (flipForBlack) 7f - bRow else bRow
                return Offset((dCol + 0.5f) * cellSize, (dRow + 0.5f) * cellSize)
            }

            val inKingCommand = anim != null && anim.hasKingCommand && elapsedMs < anim.bowStartMs
            val inBowPhase = anim != null && anim.hasBowPhase && elapsedMs >= anim.bowStartMs && elapsedMs < anim.walkStartMs
            val inWalkPhase = anim != null && elapsedMs >= anim.walkStartMs && elapsedMs < anim.walkEndMs
            val inSettlePhase = anim != null && !anim.isCaptureDuel && elapsedMs >= anim.walkEndMs
            val inCombatMode = anim != null && anim.isCaptureDuel && elapsedMs >= anim.combatStartMs && elapsedMs < anim.sidelineStartMs
            val inSidelinePhase = anim != null && anim.isCaptureDuel && elapsedMs >= anim.sidelineStartMs

            val kingCmdT = if (anim != null && anim.hasKingCommand) {
                (elapsedMs.toFloat() / anim.kingCommandDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            } else 0f
            val bowT = if (inBowPhase) {
                ((elapsedMs - anim.bowStartMs).toFloat() / anim.bowDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            } else 0f
            val walkT = if (anim != null && elapsedMs >= anim.walkStartMs) {
                ((elapsedMs - anim.walkStartMs).toFloat() / anim.walkDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            } else 0f
            val combatT = if (anim != null && anim.isCaptureDuel && elapsedMs >= anim.combatStartMs) {
                ((elapsedMs - anim.combatStartMs).toFloat() / anim.combatDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            } else 0f
            val postT = if (anim != null && anim.isCaptureDuel && elapsedMs >= anim.sidelineStartMs) {
                ((elapsedMs - anim.sidelineStartMs).toFloat() / anim.sidelineDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            } else 0f

            val castlingRookSquares = if (anim != null && (anim.move.isCastleKingside || anim.move.isCastleQueenside)) {
                val r = anim.move.from.row
                if (anim.move.isCastleKingside) Square(r, 7) to Square(r, 5)
                else Square(r, 0) to Square(r, 3)
            } else null

            val ceremonyActive = engine.ceremonyActive && anim == null
            val ceremonyT = engine.ceremonyElapsedSec
            val ceremonyOrder = if (engine.ceremonyColor == PieceColor.WHITE) WHITE_OPENING_ORDER_2D else BLACK_OPENING_ORDER_2D
            val kingSqCeremony = ceremonyOrder.last()
            val kingOriginW = Math3D.boardToWorld(kingSqCeremony)

            // Draw King Command golden royal ring & pointing beam
            if (inKingCommand && anim.commandingKingSquare != null) {
                val kingCenter = worldToCanvasCenter(Math3D.boardToWorld(anim.commandingKingSquare))
                val targetCenter = worldToCanvasCenter(Math3D.boardToWorld(anim.move.from))
                val pulse = 0.55f + 0.45f * sin(kingCmdT * PI.toFloat() * 3f)
                drawCircle(
                    color = AntiqueGold.copy(alpha = 0.45f * pulse),
                    radius = cellSize * (0.46f + 0.08f * pulse),
                    center = kingCenter,
                    style = Stroke(width = 3.5f)
                )
                if (anim.piece.type != PieceType.KING && kingCmdT >= 0.36f) {
                    val beamT = Math3D.smoothstep(((kingCmdT - 0.36f) / 0.34f).coerceIn(0f, 1f))
                    val beamEnd = Offset(
                        Math3D.lerp(kingCenter.x, targetCenter.x, beamT),
                        Math3D.lerp(kingCenter.y, targetCenter.y, beamT)
                    )
                    drawLine(
                        color = Color(0xFFFFE082).copy(alpha = 0.78f),
                        start = kingCenter,
                        end = beamEnd,
                        strokeWidth = 4f,
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = Color(0xFFFFE082).copy(alpha = 0.85f * beamT),
                        radius = cellSize * 0.14f,
                        center = beamEnd
                    )
                }
            }

            // Compute gaze focus target for living pieces (watching combat or flying defeated friend!)
            val watchFocusCanvas: Offset? = when {
                inCombatMode && anim.capturedSquare != null -> {
                    worldToCanvasCenter(Math3D.boardToWorld(anim.capturedSquare))
                }
                inSidelinePhase && anim.capturedSquare != null -> {
                    val defW = Math3D.boardToWorld(anim.capturedSquare)
                    val destSideX = if (anim.capturedPiece?.color == playerColor) -4.6f else 4.6f
                    val flyW = Math3D.lerpVec3(defW, Vec3(destSideX, 0f, defW.z), Math3D.easeInOutCubic(postT))
                    worldToCanvasCenter(flyW)
                }
                inWalkPhase && engine.lastMovingWorldPos != null -> {
                    worldToCanvasCenter(engine.lastMovingWorldPos!!)
                }
                else -> null
            }

            // Collect drawable standing pieces sorted by canvas Y so lower pieces draw cleanly in front
            val standingEntries = boardState.pieces.entries.filter { (sq, _) ->
                if (anim != null && sq == anim.move.from) return@filter false
                if (castlingRookSquares != null && sq == castlingRookSquares.first) return@filter false
                if (anim != null && anim.capturedSquare == sq && (inCombatMode || inSidelinePhase)) return@filter false
                true
            }

            for ((sq, piece) in standingEntries) {
                var livingFactor = 1f
                var landingGlow = 0f

                if (ceremonyActive) {
                    if (ceremonyT < CEREMONY_2D_HAND_LIFT_END) {
                        livingFactor = 0f
                        if (piece.color == engine.ceremonyColor) {
                            val orderIdx = ceremonyOrder.indexOf(sq)
                            if (orderIdx in 0..14) {
                                val landTime = CEREMONY_2D_APPROACH_END + orderIdx * CEREMONY_2D_PIECE_STEP + CEREMONY_2D_PIECE_STEP * 0.68f
                                if (ceremonyT < landTime) continue
                                landingGlow = (1f - ((ceremonyT - landTime) / 0.35f).coerceIn(0f, 1f)) * 0.55f
                            } else if (sq == kingSqCeremony) {
                                if (ceremonyT < CEREMONY_2D_KING_PLACE_END) continue
                                landingGlow = ((CEREMONY_2D_HAND_LIFT_END - ceremonyT) / (CEREMONY_2D_HAND_LIFT_END - CEREMONY_2D_KING_PLACE_END)).coerceIn(0f, 1f) * 0.72f
                            }
                        }
                    } else {
                        val baseW = Math3D.boardToWorld(sq)
                        val waveRadius = (ceremonyT - CEREMONY_2D_HAND_LIFT_END) * 8.6f
                        val distFromKing = (baseW - kingOriginW).length()
                        livingFactor = Math3D.smoothstep(((waveRadius - distFromKing) / 1.1f).coerceIn(0f, 1f))
                        if (abs(waveRadius - distFromKing) < 0.85f) {
                            landingGlow = (1f - abs(waveRadius - distFromKing) / 0.85f) * 0.65f
                        }
                    }
                }

                val baseW = Math3D.boardToWorld(sq)
                val yieldOff = engine.pieceYieldOffsets[piece.id] ?: Vec3(0f, 0f, 0f)
                val worldPos = baseW + yieldOff
                val center = worldToCanvasCenter(worldPos)

                val yieldSpd = engine.pieceYieldSpeed[piece.id] ?: 0f
                val yieldPhase = engine.pieceYieldWalkPhase[piece.id] ?: 0f
                val stepMix = (yieldSpd / 1.2f).coerceIn(0f, 1f)

                // Unique per-piece living idle animation (never synchronized rocking!)
                val phaseSeed = piece.id * 1.37f
                val idleBob = if (livingFactor > 0.02f) {
                    val amp = when (piece.type) {
                        PieceType.KNIGHT -> 0.032f
                        PieceType.PAWN -> 0.024f
                        PieceType.KING -> 0.020f
                        PieceType.QUEEN -> 0.022f
                        PieceType.BISHOP -> 0.018f
                        PieceType.ROOK -> 0.014f
                    }
                    sin(timeSec * (1.85f + (piece.id % 5) * 0.27f) + phaseSeed) * cellSize * amp * livingFactor
                } else 0f

                val idleTilt = if (livingFactor > 0.02f) {
                    val tiltAmp = when (piece.type) {
                        PieceType.PAWN -> 2.6f
                        PieceType.KNIGHT -> 3.4f
                        PieceType.BISHOP -> 2.0f
                        PieceType.KING -> 1.6f
                        PieceType.QUEEN -> 1.8f
                        PieceType.ROOK -> 0.9f
                    }
                    sin(timeSec * (1.35f + (piece.id % 4) * 0.29f) + phaseSeed * 1.7f) * tiltAmp * livingFactor
                } else 0f

                val stepBob = abs(sin(yieldPhase)) * cellSize * 0.055f * stepMix
                val stepTilt = sin(yieldPhase) * 4.5f * stepMix

                if (landingGlow > 0.02f) {
                    drawCircle(
                        color = Color(0xFFFFE082).copy(alpha = landingGlow * 0.72f),
                        radius = cellSize * (0.42f + (1f - landingGlow) * 0.14f),
                        center = center,
                        style = Stroke(width = 3f)
                    )
                }

                val eyeLookOffset = computeEyeLookOffset2D(center, watchFocusCanvas, livingFactor)
                drawPieceEntity2D(
                    piece = piece,
                    center = Offset(center.x, center.y - idleBob - stepBob),
                    boxSize = pieceBoxSize,
                    livingFactor = livingFactor,
                    scaleX = 1f,
                    scaleY = 1f,
                    rotationDeg = idleTilt + stepTilt,
                    shadowLift = stepMix * 0.35f,
                    eyeLookOffset = eyeLookOffset
                )
            }

            // Draw Castling Rook gliding smoothly along its back-rank separation arc
            if (castlingRookSquares != null && anim != null && engine.lastCastlingRookPos != null) {
                val rookPiece = boardState.pieceAt(castlingRookSquares.first)
                if (rookPiece != null) {
                    val rookCenter = worldToCanvasCenter(engine.lastCastlingRookPos!!)
                    val strideBob = if (inWalkPhase) abs(sin(walkT * PI.toFloat() * 6f)) * cellSize * 0.05f else 0f
                    drawPieceEntity2D(
                        piece = rookPiece,
                        center = Offset(rookCenter.x, rookCenter.y - strideBob),
                        boxSize = pieceBoxSize,
                        livingFactor = 1f,
                        scaleX = 1f,
                        scaleY = 1f,
                        rotationDeg = if (inWalkPhase) sin(walkT * PI.toFloat() * 6f) * 3.5f else 0f,
                        shadowLift = if (inWalkPhase) 0.45f else 0f,
                        eyeLookOffset = Offset.Zero
                    )
                }
            }

            // Draw Defending piece during Combat Mode or flying as classic piece during Sideline Farewell
            if (anim != null && anim.isCaptureDuel && anim.capturedPiece != null && anim.capturedSquare != null && (inCombatMode || inSidelinePhase)) {
                val defW = Math3D.boardToWorld(anim.capturedSquare)
                if (inCombatMode) {
                    val standPos = engine.computeCombatStandPosition(anim)
                    val pushDir = (defW - standPos).let { v -> if (v.length() > 0.01f) v.normalized() else Vec3(1f, 0f, 0f) }
                    val recoil = if (combatT >= 0.72f) {
                        sin(((combatT - 0.72f) / 0.28f).coerceIn(0f, 1f) * PI.toFloat()) * 0.16f
                    } else 0f
                    val defCenter = worldToCanvasCenter(defW + pushDir * recoil)
                    val shakeDeg = if (combatT in 0.72f..0.95f) sin(combatT * 75f) * 8f else sin(timeSec * 6f) * 2.5f
                    drawPieceEntity2D(
                        piece = anim.capturedPiece,
                        center = defCenter,
                        boxSize = pieceBoxSize,
                        livingFactor = 1f,
                        scaleX = 1f,
                        scaleY = 1f,
                        rotationDeg = shakeDeg,
                        shadowLift = 0.25f,
                        eyeLookOffset = computeEyeLookOffset2D(defCenter, worldToCanvasCenter(standPos), 1f)
                    )
                } else {
                    // Sideline Farewell: revert to regular classic Staunton piece and arc cleanly off to its side tray!
                    val isPlayerCaptured = anim.capturedPiece.color == playerColor
                    val trayWorldX = if (isPlayerCaptured) (if (flipForBlack) 4.45f else -4.45f) else (if (flipForBlack) -4.45f else 4.45f)
                    val arcT = Math3D.easeInOutCubic(postT)
                    val flyW = Math3D.lerpVec3(defW, Vec3(trayWorldX, 0f, defW.z), arcT)
                    val flyCenter = worldToCanvasCenter(flyW)
                    val arcLiftPx = sin(arcT * PI.toFloat()) * cellSize * 0.85f
                    val shrink = Math3D.lerp(1f, 0.56f, arcT)
                    val classicFade = (1f - postT * 3.2f).coerceIn(0f, 1f)
                    drawPieceEntity2D(
                        piece = anim.capturedPiece,
                        center = Offset(flyCenter.x, flyCenter.y - arcLiftPx),
                        boxSize = pieceBoxSize * shrink,
                        livingFactor = classicFade,
                        scaleX = 1f,
                        scaleY = 1f,
                        rotationDeg = arcT * (if (isPlayerCaptured) -22f else 22f),
                        shadowLift = sin(arcT * PI.toFloat()) * 0.9f,
                        eyeLookOffset = Offset.Zero
                    )
                }
            }

            // Draw Active Moving Piece (Bow -> Walk/Gallop -> Settle / Combat)
            if (anim != null && engine.lastMovingWorldPos != null) {
                val moverCenter = worldToCanvasCenter(engine.lastMovingWorldPos!!)
                val bowDip = if (inBowPhase) sin(bowT * PI.toFloat()) else 0f
                val settleT = if (inSettlePhase) {
                    ((elapsedMs - anim.walkEndMs).toFloat() / anim.settleDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                } else 0f

                val strideCycles = (anim.pathSquares.size.coerceAtLeast(2) * 2.5f).coerceIn(4f, 10f)
                val walkEnvelope = if (inWalkPhase) sin(walkT * PI.toFloat()).coerceIn(0f, 1f) else 0f
                val strideBobPx = if (inWalkPhase) {
                    val hop = if (anim.piece.type == PieceType.KNIGHT) 0.14f else 0.08f
                    abs(sin(walkT * PI.toFloat() * strideCycles)) * cellSize * hop * walkEnvelope
                } else 0f

                val scaleX = when {
                    inBowPhase -> 1f + bowDip * 0.08f
                    inWalkPhase -> 1f + 0.03f * walkEnvelope
                    inSettlePhase -> Math3D.lerp(1.03f, 1.0f, Math3D.smoothstep(settleT))
                    else -> 1f
                }
                val scaleY = when {
                    inBowPhase -> 1f - bowDip * 0.16f
                    inWalkPhase -> 1f + 0.04f * walkEnvelope
                    inSettlePhase -> Math3D.lerp(1.03f, 1.0f, Math3D.smoothstep(settleT))
                    else -> 1f
                }
                val tiltDeg = when {
                    inBowPhase -> bowDip * 6f
                    inWalkPhase -> sin(walkT * PI.toFloat() * strideCycles) * 5.0f * walkEnvelope
                    inCombatMode && combatT in 0.62f..0.90f -> sin(((combatT - 0.62f) / 0.28f) * PI.toFloat()) * 14f
                    else -> 0f
                }
                val lift = when {
                    inWalkPhase -> 0.55f * walkEnvelope
                    inSettlePhase -> Math3D.lerp(0.25f, 0f, Math3D.smoothstep(settleT))
                    inCombatMode -> 0.35f
                    else -> 0f
                }

                if (inBowPhase && bowDip > 0.05f) {
                    drawCircle(
                        color = Color(0xFFFFE082).copy(alpha = 0.48f * bowDip),
                        radius = cellSize * 0.44f,
                        center = moverCenter,
                        style = Stroke(width = 3f)
                    )
                }

                val moverDestCanvas = worldToCanvasCenter(Math3D.boardToWorld(anim.move.to))
                drawPieceEntity2D(
                    piece = anim.piece,
                    center = Offset(moverCenter.x, moverCenter.y - strideBobPx + bowDip * cellSize * 0.06f),
                    boxSize = pieceBoxSize,
                    livingFactor = 1f,
                    scaleX = scaleX,
                    scaleY = scaleY,
                    rotationDeg = tiltDeg,
                    shadowLift = lift,
                    eyeLookOffset = computeEyeLookOffset2D(moverCenter, moverDestCanvas, 1f)
                )

                // Combat weapon clash sparks right between attacker and defender on decisive impact!
                if (inCombatMode && anim.capturedSquare != null && combatT in 0.68f..0.96f) {
                    val defCenter = worldToCanvasCenter(Math3D.boardToWorld(anim.capturedSquare))
                    val clashMid = Offset((moverCenter.x + defCenter.x) * 0.5f, (moverCenter.y + defCenter.y) * 0.5f)
                    val impactT = ((combatT - 0.68f) / 0.28f).coerceIn(0f, 1f)
                    drawCombatClashSparks2D(clashMid, cellSize, impactT)
                }
            }

            // 3. Chosen-Side Floating Hand Opening Ceremony & Golden Awakening Wave
            if (ceremonyActive) {
                if (ceremonyT >= CEREMONY_2D_HAND_LIFT_END) {
                    // Expanding golden awakening ring from the newly placed King!
                    val waveElapsed = ceremonyT - CEREMONY_2D_HAND_LIFT_END
                    val waveRadiusPx = waveElapsed * 8.6f * cellSize
                    val waveFade = (1f - waveElapsed / (CEREMONY_2D_TOTAL_SEC - CEREMONY_2D_HAND_LIFT_END)).coerceIn(0f, 1f)
                    val kingCenter = worldToCanvasCenter(kingOriginW)
                    drawCircle(
                        color = Color(0xFFFFE082).copy(alpha = 0.72f * waveFade),
                        radius = waveRadiusPx,
                        center = kingCenter,
                        style = Stroke(width = cellSize * 0.14f)
                    )
                    drawCircle(
                        color = Color(0xFFFFF8DC).copy(alpha = 0.45f * waveFade),
                        radius = (waveRadiusPx - cellSize * 0.12f).coerceAtLeast(1f),
                        center = kingCenter,
                        style = Stroke(width = cellSize * 0.06f)
                    )
                } else if (ceremonyT in (CEREMONY_2D_APPROACH_END - 0.20f)..CEREMONY_2D_ROW_END) {
                    // Phase A: Floating hand places the chosen side's 15 pieces along the board
                    val rawIdx = ((ceremonyT - CEREMONY_2D_APPROACH_END) / CEREMONY_2D_PIECE_STEP).toInt().coerceIn(0, 14)
                    val localT = ((ceremonyT - (CEREMONY_2D_APPROACH_END + rawIdx * CEREMONY_2D_PIECE_STEP)) / CEREMONY_2D_PIECE_STEP).coerceIn(0f, 1f)
                    val sq = ceremonyOrder[rawIdx]
                    val targetCenter = worldToCanvasCenter(Math3D.boardToWorld(sq))
                    val piece = boardState.pieceAt(sq)

                    val holdLiftPx: Float
                    val pinchClosed: Float
                    if (localT < 0.68f) {
                        val dropT = Math3D.easeInOutCubic((localT / 0.68f).coerceIn(0f, 1f))
                        holdLiftPx = Math3D.lerp(cellSize * 0.95f, 0f, dropT)
                        pinchClosed = 1f
                    } else {
                        val releaseT = Math3D.smoothstep(((localT - 0.68f) / 0.32f).coerceIn(0f, 1f))
                        holdLiftPx = Math3D.lerp(0f, cellSize * 0.85f, releaseT)
                        pinchClosed = 1f - releaseT
                    }

                    val piecePos = Offset(targetCenter.x, targetCenter.y - holdLiftPx)
                    if (piece != null && localT < 0.68f) {
                        drawPieceEntity2D(
                            piece = piece,
                            center = piecePos,
                            boxSize = pieceBoxSize * 1.06f,
                            livingFactor = 0f,
                            scaleX = 1f,
                            scaleY = 1f,
                            rotationDeg = 0f,
                            shadowLift = (holdLiftPx / cellSize).coerceIn(0f, 1f),
                            eyeLookOffset = Offset.Zero
                        )
                    }
                    val entryFade = ((ceremonyT - (CEREMONY_2D_APPROACH_END - 0.20f)) / 0.22f).coerceIn(0f, 1f)
                    drawFloatingHumanHand2D(
                        gripCenter = Offset(piecePos.x, piecePos.y - cellSize * 0.22f),
                        cellSize = cellSize,
                        pinchClosed = pinchClosed,
                        alpha = entryFade,
                        scale = 1.0f
                    )
                } else if (ceremonyT in CEREMONY_2D_ROW_END..CEREMONY_2D_HAND_LIFT_END) {
                    // Phase B: Hero close-up holding & placing the chosen King!
                    val kingPiece = boardState.pieceAt(kingSqCeremony)
                    val kingTarget = worldToCanvasCenter(kingOriginW)
                    val enterT = Math3D.easeInOutCubic(((ceremonyT - CEREMONY_2D_ROW_END) / (CEREMONY_2D_KING_ENTER_END - CEREMONY_2D_ROW_END)).coerceIn(0f, 1f))
                    val placeT = Math3D.easeInOutCubic(((ceremonyT - CEREMONY_2D_KING_HOLD_END) / (CEREMONY_2D_KING_PLACE_END - CEREMONY_2D_KING_HOLD_END)).coerceIn(0f, 1f))
                    val releaseT = Math3D.smoothstep(((ceremonyT - CEREMONY_2D_KING_PLACE_END) / 0.24f).coerceIn(0f, 1f))
                    val liftT = Math3D.easeInOutCubic(((ceremonyT - (CEREMONY_2D_KING_PLACE_END + 0.12f)) / (CEREMONY_2D_HAND_LIFT_END - (CEREMONY_2D_KING_PLACE_END + 0.12f))).coerceIn(0f, 1f))

                    val liftPx = when {
                        ceremonyT < CEREMONY_2D_KING_HOLD_END -> Math3D.lerp(cellSize * 1.45f, cellSize * 0.90f, enterT)
                        ceremonyT < CEREMONY_2D_KING_PLACE_END -> Math3D.lerp(cellSize * 0.90f, 0f, placeT)
                        else -> Math3D.lerp(0f, cellSize * 1.65f, liftT)
                    }
                    val heroScale = Math3D.lerp(1.22f, 1.0f, placeT)
                    val kingHoldPos = Offset(kingTarget.x, kingTarget.y - liftPx)

                    if (kingPiece != null && ceremonyT < CEREMONY_2D_KING_PLACE_END) {
                        val gentleTilt = sin((ceremonyT - CEREMONY_2D_ROW_END) * 2.2f) * 5f * (1f - placeT)
                        drawPieceEntity2D(
                            piece = kingPiece,
                            center = kingHoldPos,
                            boxSize = pieceBoxSize * heroScale,
                            livingFactor = 0f,
                            scaleX = 1f,
                            scaleY = 1f,
                            rotationDeg = gentleTilt,
                            shadowLift = (liftPx / cellSize).coerceIn(0f, 1f),
                            eyeLookOffset = Offset.Zero
                        )
                    }
                    drawFloatingHumanHand2D(
                        gripCenter = Offset(kingHoldPos.x, kingHoldPos.y - cellSize * 0.26f),
                        cellSize = cellSize,
                        pinchClosed = 1f - releaseT,
                        alpha = (1f - liftT * 0.9f).coerceIn(0f, 1f),
                        scale = 1.15f
                    )
                }
            }
        }
    }
}

private fun computeEyeLookOffset2D(pieceCenter: Offset, target: Offset?, livingFactor: Float): Offset {
    if (target == null || livingFactor < 0.05f) return Offset.Zero
    val dx = target.x - pieceCenter.x
    val dy = target.y - pieceCenter.y
    val len = sqrt(dx * dx + dy * dy)
    if (len < 1f) return Offset.Zero
    return Offset((dx / len) * livingFactor, (dy / len) * livingFactor)
}

private fun DrawScope.drawPieceEntity2D(
    piece: ChessPiece,
    center: Offset,
    boxSize: Float,
    livingFactor: Float,
    scaleX: Float,
    scaleY: Float,
    rotationDeg: Float,
    shadowLift: Float,
    eyeLookOffset: Offset
) {
    // Soft grounded contact shadow underneath the piece
    val shadowAlpha = (0.30f - shadowLift * 0.12f).coerceIn(0.10f, 0.34f)
    val shadowW = boxSize * (0.64f - shadowLift * 0.10f)
    val shadowH = boxSize * 0.18f
    drawOval(
        color = Color.Black.copy(alpha = shadowAlpha),
        topLeft = Offset(center.x - shadowW * 0.5f, center.y + boxSize * 0.34f + shadowLift * boxSize * 0.08f),
        size = Size(shadowW, shadowH)
    )

    val fillColor = if (piece.color == PieceColor.WHITE) Color(0xFFFAF6EC) else Color(0xFF212127)
    val strokeColor = if (piece.color == PieceColor.WHITE) Color(0xFF231F20) else Color(0xFFDCD5C4)
    val stroke = Stroke(
        width = (boxSize * 0.055f).coerceAtLeast(1.6f),
        cap = StrokeCap.Round,
        join = StrokeJoin.Round
    )

    withTransform({
        translate(left = center.x - boxSize * 0.5f, top = center.y - boxSize * 0.5f)
        rotate(degrees = rotationDeg, pivot = Offset(boxSize * 0.5f, boxSize * 0.78f))
        scale(scaleX = scaleX, scaleY = scaleY, pivot = Offset(boxSize * 0.5f, boxSize * 0.85f))
    }) {
        when (piece.type) {
            PieceType.PAWN -> drawPawn2D(boxSize, boxSize, fillColor, strokeColor, stroke)
            PieceType.ROOK -> drawRook2D(boxSize, boxSize, fillColor, strokeColor, stroke)
            PieceType.KNIGHT -> drawKnight2D(boxSize, boxSize, fillColor, strokeColor, stroke)
            PieceType.BISHOP -> drawBishop2D(boxSize, boxSize, fillColor, strokeColor, stroke)
            PieceType.QUEEN -> drawQueen2D(boxSize, boxSize, fillColor, strokeColor, stroke)
            PieceType.KING -> drawKing2D(boxSize, boxSize, fillColor, strokeColor, stroke)
        }

        // Subtle expressive living eyes (fading in smoothly after the golden awakening wave!)
        if (livingFactor > 0.05f && piece.type != PieceType.KNIGHT) {
            val eyeY = when (piece.type) {
                PieceType.PAWN -> boxSize * 0.29f
                PieceType.ROOK -> boxSize * 0.50f
                PieceType.BISHOP -> boxSize * 0.52f
                PieceType.QUEEN -> boxSize * 0.60f
                PieceType.KING -> boxSize * 0.50f
                else -> boxSize * 0.31f
            }
            val eyeSpacing = boxSize * 0.075f
            val eyeRadius = boxSize * 0.036f
            val pupilRadius = boxSize * 0.019f
            val lookShiftX = eyeLookOffset.x * boxSize * 0.014f
            val lookShiftY = eyeLookOffset.y * boxSize * 0.012f
            val scleraColor = (if (piece.color == PieceColor.WHITE) Color.White else Color(0xFFFFF6DC)).copy(alpha = 0.92f * livingFactor)
            val pupilColor = Color(0xFF1A1614).copy(alpha = 0.95f * livingFactor)

            val leftEye = Offset(boxSize * 0.50f - eyeSpacing, eyeY)
            val rightEye = Offset(boxSize * 0.50f + eyeSpacing, eyeY)

            drawCircle(scleraColor, radius = eyeRadius, center = leftEye)
            drawCircle(scleraColor, radius = eyeRadius, center = rightEye)
            drawCircle(pupilColor, radius = pupilRadius, center = Offset(leftEye.x + lookShiftX, leftEye.y + lookShiftY))
            drawCircle(pupilColor, radius = pupilRadius, center = Offset(rightEye.x + lookShiftX, rightEye.y + lookShiftY))

            // Shy King Chess gets his signature gentle rosy blush cheeks!
            if (piece.type == PieceType.KING && piece.color == PieceColor.WHITE) {
                val blush = Color(0xFFE88B8B).copy(alpha = 0.58f * livingFactor)
                drawCircle(blush, radius = boxSize * 0.034f, center = Offset(boxSize * 0.36f, eyeY + boxSize * 0.055f))
                drawCircle(blush, radius = boxSize * 0.034f, center = Offset(boxSize * 0.64f, eyeY + boxSize * 0.055f))
            }
        }
    }
}

private fun DrawScope.drawCombatClashSparks2D(center: Offset, cellSize: Float, impactT: Float) {
    val burst = sin(impactT * PI.toFloat()).coerceIn(0f, 1f)
    if (burst <= 0.02f) return

    drawCircle(
        color = Color(0xFFFFF3B0).copy(alpha = 0.88f * burst),
        radius = cellSize * (0.14f + 0.18f * burst),
        center = center
    )

    for (i in 0 until 8) {
        val a = (2.0 * PI * i / 8.0).toFloat()
        val dist = cellSize * (0.12f + impactT * 0.42f)
        val sx = center.x + cos(a) * dist
        val sy = center.y + sin(a) * dist
        drawCircle(
            color = Color(0xFFFFB703).copy(alpha = 0.92f * burst),
            radius = cellSize * (0.055f * (1f - impactT * 0.55f)).coerceAtLeast(0.02f),
            center = Offset(sx, sy)
        )
    }
}

/**
 * Draws the stylized floating human hand (hand-only, no forearm/sleeve) pinching & placing
 * classic regular chess pieces during the 2D Opening Ceremony.
 */
private fun DrawScope.drawFloatingHumanHand2D(
    gripCenter: Offset,
    cellSize: Float,
    pinchClosed: Float,
    alpha: Float,
    scale: Float
) {
    if (alpha <= 0.02f) return
    val s = cellSize * scale
    val skinLight = Color(0xFFF3C6A5).copy(alpha = alpha)
    val skinMid = Color(0xFFE0A882).copy(alpha = alpha)
    val skinOutline = Color(0xFF7B5038).copy(alpha = 0.85f * alpha)
    val openSpread = (1f - pinchClosed.coerceIn(0f, 1f)) * s * 0.16f

    // Soft cast shadow under the floating hand
    drawOval(
        color = Color.Black.copy(alpha = 0.22f * alpha),
        topLeft = Offset(gripCenter.x - s * 0.10f, gripCenter.y + s * 0.10f),
        size = Size(s * 0.95f, s * 0.52f)
    )

    withTransform({
        translate(left = gripCenter.x, top = gripCenter.y)
        rotate(degrees = -16f, pivot = Offset.Zero)
    }) {
        // Thumb (left lower side pinching inward)
        val thumb = Path().apply {
            moveTo(s * 0.22f, s * 0.05f)
            quadraticTo(s * 0.02f, s * 0.18f + openSpread, -s * 0.16f - openSpread * 0.6f, s * 0.06f + openSpread * 0.4f)
            quadraticTo(-s * 0.20f - openSpread * 0.6f, -s * 0.04f + openSpread * 0.2f, s * 0.06f, -s * 0.05f)
            close()
        }
        drawPath(thumb, color = skinMid)
        drawPath(thumb, color = skinOutline, style = Stroke(width = 2.2f, join = StrokeJoin.Round))

        // Rounded hand back / palm (hand-only, terminating cleanly at the wrist base!)
        val palmBrush = Brush.radialGradient(
            colors = listOf(skinLight, skinMid),
            center = Offset(s * 0.42f, -s * 0.12f),
            radius = s * 0.65f
        )
        drawRoundRect(
            brush = palmBrush,
            topLeft = Offset(s * 0.16f, -s * 0.34f),
            size = Size(s * 0.62f, s * 0.56f),
            cornerRadius = CornerRadius(s * 0.24f, s * 0.24f)
        )
        drawRoundRect(
            color = skinOutline,
            topLeft = Offset(s * 0.16f, -s * 0.34f),
            size = Size(s * 0.62f, s * 0.56f),
            cornerRadius = CornerRadius(s * 0.24f, s * 0.24f),
            style = Stroke(width = 2.2f)
        )

        // Index finger reaching over the top of the piece crown
        val indexFinger = Path().apply {
            moveTo(s * 0.24f, -s * 0.26f)
            quadraticTo(s * 0.02f, -s * 0.32f - openSpread, -s * 0.15f - openSpread * 0.5f, -s * 0.12f - openSpread * 0.4f)
            quadraticTo(-s * 0.18f - openSpread * 0.5f, -s * 0.01f - openSpread * 0.2f, s * 0.14f, -s * 0.10f)
            close()
        }
        drawPath(indexFinger, color = skinLight)
        drawPath(indexFinger, color = skinOutline, style = Stroke(width = 2.2f, join = StrokeJoin.Round))

        // Curled middle/ring fingers tucked gracefully along the side of the hand
        for (i in 0..1) {
            val yOff = -s * 0.16f + i * s * 0.15f
            drawRoundRect(
                color = skinMid,
                topLeft = Offset(s * 0.08f, yOff),
                size = Size(s * 0.26f, s * 0.13f),
                cornerRadius = CornerRadius(s * 0.07f, s * 0.07f)
            )
            drawRoundRect(
                color = skinOutline,
                topLeft = Offset(s * 0.08f, yOff),
                size = Size(s * 0.26f, s * 0.13f),
                cornerRadius = CornerRadius(s * 0.07f, s * 0.07f),
                style = Stroke(width = 1.8f)
            )
        }
    }
}

@Composable
private fun KingChessSpeechBubble(
    headline: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Shy King Chess Portrait Medallion
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(RoyalSlate)
                .border(2.dp, AntiqueGold, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            ShyKingAvatar(modifier = Modifier.size(44.dp))
        }

        Spacer(modifier = Modifier.width(10.dp))

        // Royal Parchment Speech Bubble
        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(
                topStart = 4.dp,
                topEnd = 16.dp,
                bottomEnd = 16.dp,
                bottomStart = 16.dp
            ),
            color = ParchmentCream,
            shadowElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .border(
                        width = 1.5.dp,
                        color = AntiqueGold,
                        shape = RoundedCornerShape(
                            topStart = 4.dp,
                            topEnd = 16.dp,
                            bottomEnd = 16.dp,
                            bottomStart = 16.dp
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "King Chess:",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF7B5624)
                )
                Text(
                    text = "\"$headline\"",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = ParchmentText
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontStyle = FontStyle.Italic,
                    color = Color(0xFF5A4735),
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun ShyKingAvatar(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Royal robe shoulders
        drawOval(
            color = Color(0xFF9C2929),
            topLeft = Offset(w * 0.14f, h * 0.68f),
            size = Size(w * 0.72f, h * 0.42f)
        )
        // Ivory head
        drawCircle(
            color = Color(0xFFF6EBD4),
            radius = w * 0.27f,
            center = Offset(w * 0.50f, h * 0.54f)
        )
        // Shy rosy blush cheeks
        drawCircle(
            color = Color(0xFFE88B8B).copy(alpha = 0.65f),
            radius = w * 0.065f,
            center = Offset(w * 0.34f, h * 0.58f)
        )
        drawCircle(
            color = Color(0xFFE88B8B).copy(alpha = 0.65f),
            radius = w * 0.065f,
            center = Offset(w * 0.66f, h * 0.58f)
        )
        // Bashful gentle eyes looking slightly sideways
        drawCircle(
            color = Color(0xFF2B2118),
            radius = w * 0.036f,
            center = Offset(w * 0.43f, h * 0.52f)
        )
        drawCircle(
            color = Color(0xFF2B2118),
            radius = w * 0.036f,
            center = Offset(w * 0.60f, h * 0.52f)
        )
        // Tiny shy smile
        drawLine(
            color = Color(0xFF2B2118),
            start = Offset(w * 0.46f, h * 0.63f),
            end = Offset(w * 0.55f, h * 0.62f),
            strokeWidth = w * 0.03f,
            cap = StrokeCap.Round
        )
        // Golden royal crown
        val crown = Path().apply {
            moveTo(w * 0.25f, h * 0.36f)
            lineTo(w * 0.29f, h * 0.15f)
            lineTo(w * 0.42f, h * 0.27f)
            lineTo(w * 0.50f, h * 0.10f)
            lineTo(w * 0.58f, h * 0.27f)
            lineTo(w * 0.71f, h * 0.15f)
            lineTo(w * 0.75f, h * 0.36f)
            close()
        }
        drawPath(crown, color = AntiqueGold, style = Fill)
        drawPath(crown, color = Color(0xFF6B4E15), style = Stroke(width = 1.6f))
    }
}

/**
 * Draws clean, unmistakable classic 2D Staunton chess piece silhouettes (used in Promotion picker,
 * captured side trays, and classic board states).
 */
@Composable
fun Classic2DChessPiece(
    piece: ChessPiece,
    modifier: Modifier = Modifier
) {
    val fillColor = if (piece.color == PieceColor.WHITE) Color(0xFFFAF6EC) else Color(0xFF212127)
    val strokeColor = if (piece.color == PieceColor.WHITE) Color(0xFF231F20) else Color(0xFFDCD5C4)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(
            width = (w * 0.055f).coerceAtLeast(1.6f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )

        when (piece.type) {
            PieceType.PAWN -> drawPawn2D(w, h, fillColor, strokeColor, stroke)
            PieceType.ROOK -> drawRook2D(w, h, fillColor, strokeColor, stroke)
            PieceType.KNIGHT -> drawKnight2D(w, h, fillColor, strokeColor, stroke)
            PieceType.BISHOP -> drawBishop2D(w, h, fillColor, strokeColor, stroke)
            PieceType.QUEEN -> drawQueen2D(w, h, fillColor, strokeColor, stroke)
            PieceType.KING -> drawKing2D(w, h, fillColor, strokeColor, stroke)
        }
    }
}

private fun DrawScope.drawPawn2D(w: Float, h: Float, fill: Color, strokeColor: Color, stroke: Stroke) {
    val body = Path().apply {
        moveTo(w * 0.24f, h * 0.88f)
        lineTo(w * 0.76f, h * 0.88f)
        lineTo(w * 0.72f, h * 0.78f)
        lineTo(w * 0.61f, h * 0.72f)
        lineTo(w * 0.56f, h * 0.46f)
        lineTo(w * 0.44f, h * 0.46f)
        lineTo(w * 0.39f, h * 0.72f)
        lineTo(w * 0.28f, h * 0.78f)
        close()
    }
    drawPath(body, fill, style = Fill)
    drawPath(body, strokeColor, style = stroke)

    drawRoundRect(
        color = fill,
        topLeft = Offset(w * 0.35f, h * 0.42f),
        size = Size(w * 0.30f, h * 0.08f),
        cornerRadius = CornerRadius(4f, 4f)
    )
    drawRoundRect(
        color = strokeColor,
        topLeft = Offset(w * 0.35f, h * 0.42f),
        size = Size(w * 0.30f, h * 0.08f),
        cornerRadius = CornerRadius(4f, 4f),
        style = stroke
    )

    drawCircle(fill, radius = w * 0.17f, center = Offset(w * 0.50f, h * 0.29f))
    drawCircle(strokeColor, radius = w * 0.17f, center = Offset(w * 0.50f, h * 0.29f), style = stroke)
}

private fun DrawScope.drawRook2D(w: Float, h: Float, fill: Color, strokeColor: Color, stroke: Stroke) {
    val path = Path().apply {
        moveTo(w * 0.20f, h * 0.88f)
        lineTo(w * 0.80f, h * 0.88f)
        lineTo(w * 0.76f, h * 0.77f)
        lineTo(w * 0.67f, h * 0.73f)
        lineTo(w * 0.66f, h * 0.38f)
        lineTo(w * 0.76f, h * 0.32f)
        lineTo(w * 0.76f, h * 0.16f)
        lineTo(w * 0.64f, h * 0.16f)
        lineTo(w * 0.64f, h * 0.24f)
        lineTo(w * 0.56f, h * 0.24f)
        lineTo(w * 0.56f, h * 0.16f)
        lineTo(w * 0.44f, h * 0.16f)
        lineTo(w * 0.44f, h * 0.24f)
        lineTo(w * 0.36f, h * 0.24f)
        lineTo(w * 0.36f, h * 0.16f)
        lineTo(w * 0.24f, h * 0.16f)
        lineTo(w * 0.24f, h * 0.32f)
        lineTo(w * 0.34f, h * 0.38f)
        lineTo(w * 0.33f, h * 0.73f)
        lineTo(w * 0.24f, h * 0.77f)
        close()
    }
    drawPath(path, fill, style = Fill)
    drawPath(path, strokeColor, style = stroke)
    drawLine(strokeColor, Offset(w * 0.33f, h * 0.38f), Offset(w * 0.67f, h * 0.38f), stroke.width)
    drawLine(strokeColor, Offset(w * 0.28f, h * 0.76f), Offset(w * 0.72f, h * 0.76f), stroke.width)
}

private fun DrawScope.drawKnight2D(w: Float, h: Float, fill: Color, strokeColor: Color, stroke: Stroke) {
    val horse = Path().apply {
        moveTo(w * 0.20f, h * 0.88f)
        lineTo(w * 0.80f, h * 0.88f)
        lineTo(w * 0.76f, h * 0.76f)
        lineTo(w * 0.72f, h * 0.44f)
        cubicTo(w * 0.72f, h * 0.24f, w * 0.60f, h * 0.15f, w * 0.47f, h * 0.17f)
        lineTo(w * 0.42f, h * 0.10f)
        lineTo(w * 0.37f, h * 0.21f)
        lineTo(w * 0.21f, h * 0.39f)
        lineTo(w * 0.26f, h * 0.49f)
        lineTo(w * 0.43f, h * 0.45f)
        lineTo(w * 0.46f, h * 0.56f)
        lineTo(w * 0.28f, h * 0.76f)
        close()
    }
    drawPath(horse, fill, style = Fill)
    drawPath(horse, strokeColor, style = stroke)
    drawCircle(strokeColor, radius = w * 0.036f, center = Offset(w * 0.38f, h * 0.31f))
}

private fun DrawScope.drawBishop2D(w: Float, h: Float, fill: Color, strokeColor: Color, stroke: Stroke) {
    val body = Path().apply {
        moveTo(w * 0.21f, h * 0.88f)
        lineTo(w * 0.79f, h * 0.88f)
        lineTo(w * 0.73f, h * 0.77f)
        lineTo(w * 0.61f, h * 0.68f)
        cubicTo(w * 0.70f, h * 0.52f, w * 0.68f, h * 0.30f, w * 0.50f, h * 0.18f)
        cubicTo(w * 0.32f, h * 0.30f, w * 0.30f, h * 0.52f, w * 0.39f, h * 0.68f)
        lineTo(w * 0.27f, h * 0.77f)
        close()
    }
    drawPath(body, fill, style = Fill)
    drawPath(body, strokeColor, style = stroke)
    drawCircle(fill, radius = w * 0.065f, center = Offset(w * 0.50f, h * 0.13f))
    drawCircle(strokeColor, radius = w * 0.065f, center = Offset(w * 0.50f, h * 0.13f), style = stroke)
    // Classic bishop mitre slash
    drawLine(strokeColor, Offset(w * 0.44f, h * 0.42f), Offset(w * 0.58f, h * 0.32f), stroke.width)
    drawLine(strokeColor, Offset(w * 0.35f, h * 0.69f), Offset(w * 0.65f, h * 0.69f), stroke.width)
}

private fun DrawScope.drawQueen2D(w: Float, h: Float, fill: Color, strokeColor: Color, stroke: Stroke) {
    val crown = Path().apply {
        moveTo(w * 0.22f, h * 0.88f)
        lineTo(w * 0.78f, h * 0.88f)
        lineTo(w * 0.73f, h * 0.75f)
        lineTo(w * 0.84f, h * 0.30f)
        lineTo(w * 0.65f, h * 0.52f)
        lineTo(w * 0.65f, h * 0.22f)
        lineTo(w * 0.50f, h * 0.48f)
        lineTo(w * 0.50f, h * 0.18f)
        lineTo(w * 0.35f, h * 0.48f)
        lineTo(w * 0.35f, h * 0.22f)
        lineTo(w * 0.35f, h * 0.52f)
        lineTo(w * 0.16f, h * 0.30f)
        lineTo(w * 0.27f, h * 0.75f)
        close()
    }
    drawPath(crown, fill, style = Fill)
    drawPath(crown, strokeColor, style = stroke)

    val tips = listOf(
        Offset(w * 0.16f, h * 0.27f),
        Offset(w * 0.35f, h * 0.19f),
        Offset(w * 0.50f, h * 0.15f),
        Offset(w * 0.65f, h * 0.19f),
        Offset(w * 0.84f, h * 0.27f)
    )
    for (pt in tips) {
        drawCircle(fill, radius = w * 0.048f, center = pt)
        drawCircle(strokeColor, radius = w * 0.048f, center = pt, style = stroke)
    }
    drawLine(strokeColor, Offset(w * 0.26f, h * 0.76f), Offset(w * 0.74f, h * 0.76f), stroke.width)
}

private fun DrawScope.drawKing2D(w: Float, h: Float, fill: Color, strokeColor: Color, stroke: Stroke) {
    // Royal cross on top
    drawLine(strokeColor, Offset(w * 0.50f, h * 0.09f), Offset(w * 0.50f, h * 0.28f), stroke.width * 1.25f, StrokeCap.Round)
    drawLine(strokeColor, Offset(w * 0.41f, h * 0.16f), Offset(w * 0.59f, h * 0.16f), stroke.width * 1.25f, StrokeCap.Round)

    val body = Path().apply {
        moveTo(w * 0.22f, h * 0.88f)
        lineTo(w * 0.78f, h * 0.88f)
        lineTo(w * 0.73f, h * 0.75f)
        cubicTo(w * 0.86f, h * 0.52f, w * 0.78f, h * 0.30f, w * 0.56f, h * 0.34f)
        lineTo(w * 0.50f, h * 0.27f)
        lineTo(w * 0.44f, h * 0.34f)
        cubicTo(w * 0.22f, h * 0.30f, w * 0.14f, h * 0.52f, w * 0.27f, h * 0.75f)
        close()
    }
    drawPath(body, fill, style = Fill)
    drawPath(body, strokeColor, style = stroke)
    drawLine(strokeColor, Offset(w * 0.50f, h * 0.31f), Offset(w * 0.50f, h * 0.73f), stroke.width)
    drawLine(strokeColor, Offset(w * 0.26f, h * 0.75f), Offset(w * 0.74f, h * 0.75f), stroke.width)
}
