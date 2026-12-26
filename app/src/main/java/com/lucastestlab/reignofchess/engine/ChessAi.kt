package com.lucastestlab.reignofchess.engine

import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Minimax + Alpha-Beta pruning chess AI with piece-square positional tables.
 * Supports Novice (depth 1 + randomness), Knight (depth 2 + mild variety), and
 * Grandmaster (depth 3 deterministic tactical play).
 */
object ChessAi {

    private val PAWN_TABLE = intArrayOf(
        0,  0,  0,  0,  0,  0,  0,  0,
        50, 50, 50, 50, 50, 50, 50, 50,
        10, 10, 20, 30, 30, 20, 10, 10,
        5,  5, 10, 25, 25, 10,  5,  5,
        0,  0,  0, 20, 20,  0,  0,  0,
        5, -5,-10,  0,  0,-10, -5,  5,
        5, 10, 10,-20,-20, 10, 10,  5,
        0,  0,  0,  0,  0,  0,  0,  0
    )

    private val KNIGHT_TABLE = intArrayOf(
        -50,-40,-30,-30,-30,-30,-40,-50,
        -40,-20,  0,  0,  0,  0,-20,-40,
        -30,  0, 10, 15, 15, 10,  0,-30,
        -30,  5, 15, 20, 20, 15,  5,-30,
        -30,  0, 15, 20, 20, 15,  0,-30,
        -30,  5, 10, 15, 15, 10,  5,-30,
        -40,-20,  0,  5,  5,  0,-20,-40,
        -50,-40,-30,-30,-30,-30,-40,-50
    )

    private val BISHOP_TABLE = intArrayOf(
        -20,-10,-10,-10,-10,-10,-10,-20,
        -10,  0,  0,  0,  0,  0,  0,-10,
        -10,  0,  5, 10, 10,  5,  0,-10,
        -10,  5,  5, 10, 10,  5,  5,-10,
        -10,  0, 10, 10, 10, 10,  0,-10,
        -10, 10, 10, 10, 10, 10, 10,-10,
        -10,  5,  0,  0,  0,  0,  5,-10,
        -20,-10,-10,-10,-10,-10,-10,-20
    )

    private val ROOK_TABLE = intArrayOf(
        0,  0,  0,  0,  0,  0,  0,  0,
        5, 10, 10, 10, 10, 10, 10,  5,
        -5,  0,  0,  0,  0,  0,  0, -5,
        -5,  0,  0,  0,  0,  0,  0, -5,
        -5,  0,  0,  0,  0,  0,  0, -5,
        -5,  0,  0,  0,  0,  0,  0, -5,
        -5,  0,  0,  0,  0,  0,  0, -5,
        0,  0,  0,  5,  5,  0,  0,  0
    )

    private val QUEEN_TABLE = intArrayOf(
        -20,-10,-10, -5, -5,-10,-10,-20,
        -10,  0,  0,  0,  0,  0,  0,-10,
        -10,  0,  5,  5,  5,  5,  0,-10,
        -5,   0,  5,  5,  5,  5,  0, -5,
        0,    0,  5,  5,  5,  5,  0, -5,
        -10,  5,  5,  5,  5,  5,  0,-10,
        -10,  0,  5,  0,  0,  0,  0,-10,
        -20,-10,-10, -5, -5,-10,-10,-20
    )

    private val KING_TABLE = intArrayOf(
        -30,-40,-40,-50,-50,-40,-40,-30,
        -30,-40,-40,-50,-50,-40,-40,-30,
        -30,-40,-40,-50,-50,-40,-40,-30,
        -30,-40,-40,-50,-50,-40,-40,-30,
        -20,-30,-30,-40,-40,-30,-30,-20,
        -10,-20,-20,-20,-20,-20,-20,-10,
        20,  20,  0,  0,  0,  0, 20, 20,
        20,  30, 10,  0,  0, 10, 30, 20
    )

    fun chooseBestMove(
        state: ChessBoardState,
        difficulty: AiDifficulty,
        random: Random = Random.Default
    ): ChessMove? {
        val legalMoves = orderMoves(state, ChessEngine.getAllLegalMoves(state))
        if (legalMoves.isEmpty()) return null

        val maximizing = state.activeTurn == PieceColor.WHITE
        val depth = difficulty.searchDepth
        val scoredMoves = mutableListOf<Pair<ChessMove, Int>>()

        var alpha = Int.MIN_VALUE / 2
        var beta = Int.MAX_VALUE / 2

        for (move in legalMoves) {
            val nextState = ChessEngine.applyMove(state, move)
            val score = minimax(
                state = nextState,
                depth = depth - 1,
                alpha = alpha,
                beta = beta,
                maximizingWhite = !maximizing
            )
            scoredMoves.add(move to score)
            if (maximizing) {
                alpha = max(alpha, score)
            } else {
                beta = min(beta, score)
            }
        }

        val bestScore = if (maximizing) {
            scoredMoves.maxOf { it.second }
        } else {
            scoredMoves.minOf { it.second }
        }

        val tolerance = difficulty.randomnessCentipawns
        val candidates = scoredMoves.filter { (_, score) ->
            if (maximizing) score >= bestScore - tolerance else score <= bestScore + tolerance
        }

        return candidates[random.nextInt(candidates.size)].first
    }

    private fun minimax(
        state: ChessBoardState,
        depth: Int,
        alpha: Int,
        beta: Int,
        maximizingWhite: Boolean
    ): Int {
        if (state.isGameOver || depth <= 0) {
            return evaluate(state, depth)
        }

        val moves = orderMoves(state, ChessEngine.getAllLegalMoves(state))
        if (moves.isEmpty()) {
            return evaluate(state, depth)
        }

        var currentAlpha = alpha
        var currentBeta = beta

        return if (maximizingWhite) {
            var best = Int.MIN_VALUE / 2
            for (move in moves) {
                val child = ChessEngine.applyMove(state, move)
                val value = minimax(child, depth - 1, currentAlpha, currentBeta, false)
                best = max(best, value)
                currentAlpha = max(currentAlpha, best)
                if (currentBeta <= currentAlpha) break
            }
            best
        } else {
            var best = Int.MAX_VALUE / 2
            for (move in moves) {
                val child = ChessEngine.applyMove(state, move)
                val value = minimax(child, depth - 1, currentAlpha, currentBeta, true)
                best = min(best, value)
                currentBeta = min(currentBeta, best)
                if (currentBeta <= currentAlpha) break
            }
            best
        }
    }

    private fun orderMoves(state: ChessBoardState, moves: List<ChessMove>): List<ChessMove> {
        return moves.sortedByDescending { move ->
            var priority = 0
            val target = state.pieceAt(move.to)
            val mover = state.pieceAt(move.from)
            if (target != null) {
                priority += 10 * target.type.value - (mover?.type?.value ?: 0)
            }
            if (move.promotion != null) {
                priority += move.promotion.value
            }
            if (move.isCastleKingside || move.isCastleQueenside) {
                priority += 60
            }
            priority
        }
    }

    private fun evaluate(state: ChessBoardState, remainingDepth: Int): Int {
        when (state.status) {
            GameStatus.CHECKMATE_WHITE_WINS -> return 100_000 + remainingDepth * 100
            GameStatus.CHECKMATE_BLACK_WINS -> return -100_000 - remainingDepth * 100
            GameStatus.STALEMATE,
            GameStatus.DRAW_INSUFFICIENT_MATERIAL,
            GameStatus.DRAW_FIFTY_MOVE_RULE -> return 0
            else -> Unit
        }

        var score = 0
        for ((sq, piece) in state.pieces) {
            val tableIndex = if (piece.color == PieceColor.WHITE) {
                sq.row * 8 + sq.col
            } else {
                (7 - sq.row) * 8 + sq.col
            }
            val positional = when (piece.type) {
                PieceType.PAWN -> PAWN_TABLE[tableIndex]
                PieceType.KNIGHT -> KNIGHT_TABLE[tableIndex]
                PieceType.BISHOP -> BISHOP_TABLE[tableIndex]
                PieceType.ROOK -> ROOK_TABLE[tableIndex]
                PieceType.QUEEN -> QUEEN_TABLE[tableIndex]
                PieceType.KING -> KING_TABLE[tableIndex]
            }
            val total = piece.type.value + positional
            score += if (piece.color == PieceColor.WHITE) total else -total
        }
        return score
    }
}
