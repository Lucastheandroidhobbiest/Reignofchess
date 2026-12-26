package com.lucastestlab.reignofchess

import com.lucastestlab.reignofchess.engine.AiDifficulty
import com.lucastestlab.reignofchess.engine.ChessAi
import com.lucastestlab.reignofchess.engine.ChessBoardState
import com.lucastestlab.reignofchess.engine.ChessEngine
import com.lucastestlab.reignofchess.engine.ChessMove
import com.lucastestlab.reignofchess.engine.ChessPiece
import com.lucastestlab.reignofchess.engine.GameStatus
import com.lucastestlab.reignofchess.engine.PieceColor
import com.lucastestlab.reignofchess.engine.PieceType
import com.lucastestlab.reignofchess.engine.Square
import com.lucastestlab.reignofchess.gl3d.Math3D
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ChessEngineTest {

    @Test
    fun initialPositionHas32PiecesAnd20WhiteMoves() {
        val state = ChessEngine.createInitialState()
        assertEquals(32, state.pieces.size)
        assertEquals(PieceColor.WHITE, state.activeTurn)
        assertEquals(20, ChessEngine.getAllLegalMoves(state).size)
        assertEquals("King Chess", state.pieceAt(Square.fromAlgebraic("e1"))?.storyName)
    }

    @Test
    fun kingChessCommandFormattingMatchesRequestedFormat() {
        val state = ChessEngine.createInitialState()
        val knight = state.pieceAt(Square.fromAlgebraic("g1"))!!
        val knightMove = ChessMove(Square.fromAlgebraic("g1"), Square.fromAlgebraic("f3"))
        assertEquals("Knight g1 to f3", knightMove.formatKingChessCommand(knight))

        val king = state.pieceAt(Square.fromAlgebraic("e1"))!!
        val kingMove = ChessMove(Square.fromAlgebraic("e1"), Square.fromAlgebraic("e2"))
        assertEquals("King Chess e1 to e2", kingMove.formatKingChessCommand(king))
    }

    @Test
    fun foolsMateEndsInCheckmateBlackWins() {
        var state = ChessEngine.createInitialState()
        state = playAlgebraic(state, "f2", "f3")
        state = playAlgebraic(state, "e7", "e5")
        state = playAlgebraic(state, "g2", "g4")
        state = playAlgebraic(state, "d8", "h4")

        assertEquals(GameStatus.CHECKMATE_BLACK_WINS, state.status)
        assertTrue(state.isGameOver)
    }

    @Test
    fun scholarsMateEndsInCheckmateWhiteWins() {
        var state = ChessEngine.createInitialState()
        state = playAlgebraic(state, "e2", "e4")
        state = playAlgebraic(state, "e7", "e5")
        state = playAlgebraic(state, "f1", "c4")
        state = playAlgebraic(state, "b8", "c6")
        state = playAlgebraic(state, "d1", "h5")
        state = playAlgebraic(state, "g8", "f6")
        state = playAlgebraic(state, "h5", "f7")

        assertEquals(GameStatus.CHECKMATE_WHITE_WINS, state.status)
        assertTrue(state.isGameOver)
    }

    @Test
    fun kingsideCastlingMovesKingAndRook() {
        val pieces = mapOf(
            Square.fromAlgebraic("e1") to ChessPiece(1, PieceType.KING, PieceColor.WHITE),
            Square.fromAlgebraic("h1") to ChessPiece(2, PieceType.ROOK, PieceColor.WHITE),
            Square.fromAlgebraic("e8") to ChessPiece(3, PieceType.KING, PieceColor.BLACK)
        )
        val state = ChessBoardState(pieces = pieces, activeTurn = PieceColor.WHITE)
        val kingMoves = ChessEngine.getLegalMovesForSquare(state, Square.fromAlgebraic("e1"))
        val castleMove = kingMoves.firstOrNull { it.isCastleKingside }
        assertNotNull("Expected kingside castling move", castleMove)

        val next = ChessEngine.applyMove(state, castleMove!!)
        assertEquals(PieceType.KING, next.pieceAt(Square.fromAlgebraic("g1"))?.type)
        assertEquals(PieceType.ROOK, next.pieceAt(Square.fromAlgebraic("f1"))?.type)
        assertNull(next.pieceAt(Square.fromAlgebraic("e1")))
        assertNull(next.pieceAt(Square.fromAlgebraic("h1")))
    }

    @Test
    fun enPassantCaptureRemovesEnemyPawn() {
        var state = ChessEngine.createInitialState()
        state = playAlgebraic(state, "e2", "e4")
        state = playAlgebraic(state, "a7", "a6")
        state = playAlgebraic(state, "e4", "e5")
        state = playAlgebraic(state, "d7", "d5")

        val moves = ChessEngine.getLegalMovesForSquare(state, Square.fromAlgebraic("e5"))
        val epMove = moves.firstOrNull { it.isEnPassant && it.to == Square.fromAlgebraic("d6") }
        assertNotNull("Expected en passant capture to d6", epMove)

        val next = ChessEngine.applyMove(state, epMove!!)
        assertEquals(PieceType.PAWN, next.pieceAt(Square.fromAlgebraic("d6"))?.type)
        assertNull(next.pieceAt(Square.fromAlgebraic("d5")))
    }

    @Test
    fun pawnPromotionGeneratesAllFourChoicesAndPromotes() {
        val pieces = mapOf(
            Square.fromAlgebraic("a7") to ChessPiece(1, PieceType.PAWN, PieceColor.WHITE),
            Square.fromAlgebraic("e1") to ChessPiece(2, PieceType.KING, PieceColor.WHITE),
            Square.fromAlgebraic("h8") to ChessPiece(3, PieceType.KING, PieceColor.BLACK)
        )
        val state = ChessBoardState(pieces = pieces, activeTurn = PieceColor.WHITE)
        val moves = ChessEngine.getLegalMovesForSquare(state, Square.fromAlgebraic("a7"))
        assertEquals(4, moves.size)

        val queenPromo = moves.first { it.promotion == PieceType.QUEEN }
        val next = ChessEngine.applyMove(state, queenPromo)
        assertEquals(PieceType.QUEEN, next.pieceAt(Square.fromAlgebraic("a8"))?.type)
    }

    @Test
    fun stalemateIsDetectedCorrectly() {
        val pieces = mapOf(
            Square.fromAlgebraic("h8") to ChessPiece(1, PieceType.KING, PieceColor.BLACK),
            Square.fromAlgebraic("f7") to ChessPiece(2, PieceType.QUEEN, PieceColor.WHITE),
            Square.fromAlgebraic("f6") to ChessPiece(3, PieceType.KING, PieceColor.WHITE)
        )
        val state = ChessBoardState(pieces = pieces, activeTurn = PieceColor.WHITE)
        val next = playAlgebraic(state, "f7", "g6")
        assertEquals(GameStatus.STALEMATE, next.status)
    }

    @Test
    fun aiFindsMateInOneAndReturnsLegalMovesAcrossDifficulties() {
        val mateInOneBoard = ChessBoardState(
            pieces = mapOf(
                Square.fromAlgebraic("h8") to ChessPiece(1, PieceType.KING, PieceColor.BLACK),
                Square.fromAlgebraic("f7") to ChessPiece(2, PieceType.KING, PieceColor.WHITE),
                Square.fromAlgebraic("a1") to ChessPiece(3, PieceType.QUEEN, PieceColor.WHITE)
            ),
            activeTurn = PieceColor.WHITE
        )

        val best = ChessAi.chooseBestMove(mateInOneBoard, AiDifficulty.HARD, Random(42))
        assertNotNull(best)
        val after = ChessEngine.applyMove(mateInOneBoard, best!!)
        assertEquals(GameStatus.CHECKMATE_WHITE_WINS, after.status)

        val opening = ChessEngine.createInitialState()
        for (diff in AiDifficulty.entries) {
            val move = ChessAi.chooseBestMove(opening, diff, Random(7))
            assertNotNull("Expected legal move for $diff", move)
            assertTrue(move in ChessEngine.getAllLegalMoves(opening))
        }
    }

    @Test
    fun math3dSidestepPushesNeighborAwayFromPath() {
        val from = Math3D.boardToWorld(Square.fromAlgebraic("e2"))
        val to = Math3D.boardToWorld(Square.fromAlgebraic("e5"))
        val neighbor = Math3D.boardToWorld(Square.fromAlgebraic("f3"))

        val (dist, push) = Math3D.distanceAndPushAwayFromSegmentXZ(neighbor, from, to)
        assertEquals(1.0f, dist, 0.01f)
        assertTrue("Neighbor on f-file should step toward +X", push.x > 0.9f)
    }

    private fun playAlgebraic(state: ChessBoardState, from: String, to: String): ChessBoardState {
        val fromSq = Square.fromAlgebraic(from)
        val toSq = Square.fromAlgebraic(to)
        val move = ChessEngine.getLegalMovesForSquare(state, fromSq).first { it.to == toSq }
        return ChessEngine.applyMove(state, move)
    }
}
