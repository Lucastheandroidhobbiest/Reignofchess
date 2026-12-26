package com.lucastestlab.reignofchess.gl3d

import com.lucastestlab.reignofchess.engine.ChessMove
import com.lucastestlab.reignofchess.engine.ChessPiece
import com.lucastestlab.reignofchess.engine.PieceColor
import com.lucastestlab.reignofchess.engine.Square

data class PieceWalkAnimation(
    val move: ChessMove,
    val piece: ChessPiece,
    val commandingKingSquare: Square?,
    val capturedPiece: ChessPiece?,
    val capturedSquare: Square?,
    val pathSquares: List<Square>,
    val startTimeMs: Long,
    val durationMs: Long = 1650L,
    val kingCommandDurationMs: Long = 0L,
    val bowDurationMs: Long = 0L,
    val walkDurationMs: Long = durationMs,
    val combatDurationMs: Long = 0L,
    val sidelineDurationMs: Long = 0L
) {
    val hasKingCommand: Boolean
        get() = commandingKingSquare != null && kingCommandDurationMs > 0L

    val hasBowPhase: Boolean
        get() = bowDurationMs > 0L

    val bowStartMs: Long
        get() = kingCommandDurationMs

    val walkStartMs: Long
        get() = kingCommandDurationMs + bowDurationMs

    val combatStartMs: Long
        get() = walkStartMs + walkDurationMs

    val sidelineStartMs: Long
        get() = combatStartMs + combatDurationMs

    val isCaptureDuel: Boolean
        get() = (capturedPiece != null) && (capturedSquare != null) && (combatDurationMs > 0L)
}

/**
 * Thread-safe snapshot shared between Compose UI and the OpenGL ES render thread.
 */
data class Chess3DSnapshot(
    val pieces: Map<Square, ChessPiece> = emptyMap(),
    val capturedByWhite: List<ChessPiece> = emptyList(),
    val capturedByBlack: List<ChessPiece> = emptyList(),
    val activeTurn: PieceColor = PieceColor.WHITE,
    val selectedSquare: Square? = null,
    val legalTargets: Set<Square> = emptySet(),
    val legalPathOrbs: List<Square> = emptyList(),
    val stagedMove: ChessMove? = null,
    val lastMoveFrom: Square? = null,
    val lastMoveTo: Square? = null,
    val checkedKingSquare: Square? = null,
    val activeAnimation: PieceWalkAnimation? = null
)
