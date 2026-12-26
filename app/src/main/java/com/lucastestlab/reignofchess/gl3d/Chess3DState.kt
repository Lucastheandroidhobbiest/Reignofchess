package com.lucastestlab.reignofchess.gl3d

import com.lucastestlab.reignofchess.engine.ChessMove
import com.lucastestlab.reignofchess.engine.ChessPiece
import com.lucastestlab.reignofchess.engine.PieceColor
import com.lucastestlab.reignofchess.engine.Square

data class PieceWalkAnimation(
    val move: ChessMove,
    val piece: ChessPiece,
    val capturedPiece: ChessPiece?,
    val capturedSquare: Square?,
    val pathSquares: List<Square>,
    val startTimeMs: Long,
    val durationMs: Long = 1650L
)

/**
 * Thread-safe snapshot shared between Compose UI and the OpenGL ES render thread.
 */
data class Chess3DSnapshot(
    val pieces: Map<Square, ChessPiece> = emptyMap(),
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
