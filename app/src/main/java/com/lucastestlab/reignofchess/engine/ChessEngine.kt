package com.lucastestlab.reignofchess.engine

import kotlin.math.abs

object ChessEngine {

    private val KNIGHT_OFFSETS = listOf(
        -2 to -1, -2 to 1, -1 to -2, -1 to 2,
        1 to -2, 1 to 2, 2 to -1, 2 to 1
    )

    private val KING_OFFSETS = listOf(
        -1 to -1, -1 to 0, -1 to 1,
        0 to -1,           0 to 1,
        1 to -1,  1 to 0,  1 to 1
    )

    private val ROOK_DIRS = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
    private val BISHOP_DIRS = listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
    private val QUEEN_DIRS = ROOK_DIRS + BISHOP_DIRS

    fun createInitialState(): ChessBoardState {
        val pieces = LinkedHashMap<Square, ChessPiece>()
        var nextId = 1

        val backRank = listOf(
            PieceType.ROOK, PieceType.KNIGHT, PieceType.BISHOP, PieceType.QUEEN,
            PieceType.KING, PieceType.BISHOP, PieceType.KNIGHT, PieceType.ROOK
        )

        // Black pieces (rows 0 and 1)
        backRank.forEachIndexed { col, type ->
            pieces[Square(0, col)] = ChessPiece(nextId++, type, PieceColor.BLACK)
        }
        for (col in 0..7) {
            pieces[Square(1, col)] = ChessPiece(nextId++, PieceType.PAWN, PieceColor.BLACK)
        }

        // White pieces (rows 6 and 7)
        for (col in 0..7) {
            pieces[Square(6, col)] = ChessPiece(nextId++, PieceType.PAWN, PieceColor.WHITE)
        }
        backRank.forEachIndexed { col, type ->
            pieces[Square(7, col)] = ChessPiece(nextId++, type, PieceColor.WHITE)
        }

        return ChessBoardState(pieces = pieces)
    }

    fun getLegalMovesForSquare(state: ChessBoardState, from: Square): List<ChessMove> {
        val piece = state.pieceAt(from) ?: return emptyList()
        if (piece.color != state.activeTurn) return emptyList()
        return generatePseudoLegalMovesForSquare(state, from, piece).filter { move ->
            val nextPieces = applyMoveToPieceMap(state.pieces, move, piece)
            !isKingInCheck(nextPieces, piece.color)
        }
    }

    fun getAllLegalMoves(state: ChessBoardState, color: PieceColor = state.activeTurn): List<ChessMove> {
        val moves = mutableListOf<ChessMove>()
        for ((sq, piece) in state.pieces) {
            if (piece.color != color) continue
            for (move in generatePseudoLegalMovesForSquare(state, sq, piece)) {
                val nextPieces = applyMoveToPieceMap(state.pieces, move, piece)
                if (!isKingInCheck(nextPieces, color)) {
                    moves.add(move)
                }
            }
        }
        return moves
    }

    fun applyMove(state: ChessBoardState, move: ChessMove): ChessBoardState {
        val movingPiece = state.pieceAt(move.from)
            ?: throw IllegalArgumentException("No piece at ${move.from.algebraic}")

        val capturedSquare = if (move.isEnPassant) {
            Square(move.from.row, move.to.col)
        } else {
            move.to
        }
        val capturedPiece = state.pieceAt(capturedSquare)
        val nextPieces = applyMoveToPieceMap(state.pieces, move, movingPiece)

        val nextTurn = state.activeTurn.opposite()
        val nextCastling = updateCastlingRights(state.castlingRights, move, movingPiece, capturedPiece)
        val nextEnPassant = if (
            movingPiece.type == PieceType.PAWN &&
            abs(move.to.row - move.from.row) == 2
        ) {
            Square((move.from.row + move.to.row) / 2, move.from.col)
        } else {
            null
        }

        val nextHalfMove = if (movingPiece.type == PieceType.PAWN || capturedPiece != null) {
            0
        } else {
            state.halfMoveClock + 1
        }
        val nextFullMove = if (state.activeTurn == PieceColor.BLACK) {
            state.fullMoveNumber + 1
        } else {
            state.fullMoveNumber
        }

        val capturedByWhite = if (capturedPiece != null && movingPiece.color == PieceColor.WHITE) {
            state.capturedByWhite + capturedPiece
        } else {
            state.capturedByWhite
        }
        val capturedByBlack = if (capturedPiece != null && movingPiece.color == PieceColor.BLACK) {
            state.capturedByBlack + capturedPiece
        } else {
            state.capturedByBlack
        }

        val provisionalState = ChessBoardState(
            pieces = nextPieces,
            activeTurn = nextTurn,
            castlingRights = nextCastling,
            enPassantTarget = nextEnPassant,
            halfMoveClock = nextHalfMove,
            fullMoveNumber = nextFullMove,
            capturedByWhite = capturedByWhite,
            capturedByBlack = capturedByBlack
        )

        val inCheck = isKingInCheck(nextPieces, nextTurn)
        val opponentMoves = getAllLegalMoves(provisionalState, nextTurn)

        val status = when {
            opponentMoves.isEmpty() && inCheck -> {
                if (nextTurn == PieceColor.BLACK) GameStatus.CHECKMATE_WHITE_WINS
                else GameStatus.CHECKMATE_BLACK_WINS
            }
            opponentMoves.isEmpty() -> GameStatus.STALEMATE
            isInsufficientMaterial(nextPieces) -> GameStatus.DRAW_INSUFFICIENT_MATERIAL
            nextHalfMove >= 100 -> GameStatus.DRAW_FIFTY_MOVE_RULE
            inCheck -> GameStatus.CHECK
            else -> GameStatus.IN_PROGRESS
        }

        val notation = buildAlgebraicNotation(
            move = move,
            piece = movingPiece,
            captured = capturedPiece != null,
            status = status
        )

        val record = MoveRecord(
            move = move,
            piece = movingPiece,
            capturedPiece = capturedPiece,
            notation = notation,
            commandText = move.formatKingChessCommand(movingPiece)
        )

        return provisionalState.copy(
            status = status,
            lastMove = record
        )
    }

    /**
     * Returns the intermediate path squares (excluding start, including destination) for 3D walking &
     * floating directional spheres.
     */
    fun getPathSquares(from: Square, to: Square, pieceType: PieceType): List<Square> {
        if (pieceType == PieceType.KNIGHT) {
            return listOf(to)
        }
        val dRow = (to.row - from.row).coerceIn(-1, 1)
        val dCol = (to.col - from.col).coerceIn(-1, 1)
        val path = mutableListOf<Square>()
        var r = from.row + dRow
        var c = from.col + dCol
        while (r in 0..7 && c in 0..7) {
            val sq = Square(r, c)
            path.add(sq)
            if (sq == to) break
            r += dRow
            c += dCol
        }
        return path
    }

    fun isKingInCheck(pieces: Map<Square, ChessPiece>, kingColor: PieceColor): Boolean {
        val kingSquare = pieces.entries
            .firstOrNull { it.value.color == kingColor && it.value.type == PieceType.KING }
            ?.key ?: return false
        return isSquareAttacked(pieces, kingSquare, kingColor.opposite())
    }

    fun isSquareAttacked(
        pieces: Map<Square, ChessPiece>,
        target: Square,
        byColor: PieceColor
    ): Boolean {
        // Pawn attacks
        val pawnAttackSourceRow = if (byColor == PieceColor.WHITE) target.row + 1 else target.row - 1
        for (dc in listOf(-1, 1)) {
            val sq = Square(pawnAttackSourceRow, target.col + dc)
            if (sq.isValid) {
                val p = pieces[sq]
                if (p != null && p.color == byColor && p.type == PieceType.PAWN) return true
            }
        }

        // Knight attacks
        for ((dr, dc) in KNIGHT_OFFSETS) {
            val sq = Square(target.row + dr, target.col + dc)
            if (sq.isValid) {
                val p = pieces[sq]
                if (p != null && p.color == byColor && p.type == PieceType.KNIGHT) return true
            }
        }

        // King attacks
        for ((dr, dc) in KING_OFFSETS) {
            val sq = Square(target.row + dr, target.col + dc)
            if (sq.isValid) {
                val p = pieces[sq]
                if (p != null && p.color == byColor && p.type == PieceType.KING) return true
            }
        }

        // Rook / Queen orthogonal attacks
        for ((dr, dc) in ROOK_DIRS) {
            var r = target.row + dr
            var c = target.col + dc
            while (r in 0..7 && c in 0..7) {
                val p = pieces[Square(r, c)]
                if (p != null) {
                    if (p.color == byColor && (p.type == PieceType.ROOK || p.type == PieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                r += dr
                c += dc
            }
        }

        // Bishop / Queen diagonal attacks
        for ((dr, dc) in BISHOP_DIRS) {
            var r = target.row + dr
            var c = target.col + dc
            while (r in 0..7 && c in 0..7) {
                val p = pieces[Square(r, c)]
                if (p != null) {
                    if (p.color == byColor && (p.type == PieceType.BISHOP || p.type == PieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                r += dr
                c += dc
            }
        }

        return false
    }

    private fun generatePseudoLegalMovesForSquare(
        state: ChessBoardState,
        from: Square,
        piece: ChessPiece
    ): List<ChessMove> {
        return when (piece.type) {
            PieceType.PAWN -> generatePawnMoves(state, from, piece)
            PieceType.KNIGHT -> generateLeaperMoves(state, from, piece, KNIGHT_OFFSETS)
            PieceType.BISHOP -> generateSliderMoves(state, from, piece, BISHOP_DIRS)
            PieceType.ROOK -> generateSliderMoves(state, from, piece, ROOK_DIRS)
            PieceType.QUEEN -> generateSliderMoves(state, from, piece, QUEEN_DIRS)
            PieceType.KING -> generateKingMoves(state, from, piece)
        }
    }

    private fun generatePawnMoves(
        state: ChessBoardState,
        from: Square,
        piece: ChessPiece
    ): List<ChessMove> {
        val moves = mutableListOf<ChessMove>()
        val dir = if (piece.color == PieceColor.WHITE) -1 else 1
        val startRow = if (piece.color == PieceColor.WHITE) 6 else 1
        val promotionRow = if (piece.color == PieceColor.WHITE) 0 else 7
        val promotionChoices = listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)

        fun addPawnMove(to: Square, isEnPassant: Boolean = false) {
            if (to.row == promotionRow) {
                for (promo in promotionChoices) {
                    moves.add(ChessMove(from, to, promotion = promo))
                }
            } else {
                moves.add(ChessMove(from, to, isEnPassant = isEnPassant))
            }
        }

        // Forward 1
        val oneStep = Square(from.row + dir, from.col)
        if (oneStep.isValid && state.pieceAt(oneStep) == null) {
            addPawnMove(oneStep)
            // Forward 2 from starting row
            if (from.row == startRow) {
                val twoStep = Square(from.row + 2 * dir, from.col)
                if (twoStep.isValid && state.pieceAt(twoStep) == null) {
                    moves.add(ChessMove(from, twoStep))
                }
            }
        }

        // Diagonal captures & en passant
        for (dc in listOf(-1, 1)) {
            val diag = Square(from.row + dir, from.col + dc)
            if (!diag.isValid) continue
            val occupant = state.pieceAt(diag)
            if (occupant != null && occupant.color != piece.color) {
                addPawnMove(diag)
            } else if (state.enPassantTarget == diag) {
                addPawnMove(diag, isEnPassant = true)
            }
        }

        return moves
    }

    private fun generateLeaperMoves(
        state: ChessBoardState,
        from: Square,
        piece: ChessPiece,
        offsets: List<Pair<Int, Int>>
    ): List<ChessMove> {
        val moves = mutableListOf<ChessMove>()
        for ((dr, dc) in offsets) {
            val to = Square(from.row + dr, from.col + dc)
            if (!to.isValid) continue
            val target = state.pieceAt(to)
            if (target == null || target.color != piece.color) {
                moves.add(ChessMove(from, to))
            }
        }
        return moves
    }

    private fun generateSliderMoves(
        state: ChessBoardState,
        from: Square,
        piece: ChessPiece,
        directions: List<Pair<Int, Int>>
    ): List<ChessMove> {
        val moves = mutableListOf<ChessMove>()
        for ((dr, dc) in directions) {
            var r = from.row + dr
            var c = from.col + dc
            while (r in 0..7 && c in 0..7) {
                val to = Square(r, c)
                val target = state.pieceAt(to)
                if (target == null) {
                    moves.add(ChessMove(from, to))
                } else {
                    if (target.color != piece.color) {
                        moves.add(ChessMove(from, to))
                    }
                    break
                }
                r += dr
                c += dc
            }
        }
        return moves
    }

    private fun generateKingMoves(
        state: ChessBoardState,
        from: Square,
        piece: ChessPiece
    ): List<ChessMove> {
        val moves = generateLeaperMoves(state, from, piece, KING_OFFSETS).toMutableList()
        val enemy = piece.color.opposite()
        val homeRow = if (piece.color == PieceColor.WHITE) 7 else 0

        if (from != Square(homeRow, 4)) return moves
        if (isSquareAttacked(state.pieces, from, enemy)) return moves

        val canKingside = if (piece.color == PieceColor.WHITE) {
            state.castlingRights.whiteKingside
        } else {
            state.castlingRights.blackKingside
        }
        if (canKingside) {
            val rookSq = Square(homeRow, 7)
            val rook = state.pieceAt(rookSq)
            val fSq = Square(homeRow, 5)
            val gSq = Square(homeRow, 6)
            if (rook?.type == PieceType.ROOK && rook.color == piece.color &&
                state.pieceAt(fSq) == null && state.pieceAt(gSq) == null &&
                !isSquareAttacked(state.pieces, fSq, enemy) &&
                !isSquareAttacked(state.pieces, gSq, enemy)
            ) {
                moves.add(ChessMove(from, gSq, isCastleKingside = true))
            }
        }

        val canQueenside = if (piece.color == PieceColor.WHITE) {
            state.castlingRights.whiteQueenside
        } else {
            state.castlingRights.blackQueenside
        }
        if (canQueenside) {
            val rookSq = Square(homeRow, 0)
            val rook = state.pieceAt(rookSq)
            val bSq = Square(homeRow, 1)
            val cSq = Square(homeRow, 2)
            val dSq = Square(homeRow, 3)
            if (rook?.type == PieceType.ROOK && rook.color == piece.color &&
                state.pieceAt(bSq) == null && state.pieceAt(cSq) == null && state.pieceAt(dSq) == null &&
                !isSquareAttacked(state.pieces, dSq, enemy) &&
                !isSquareAttacked(state.pieces, cSq, enemy)
            ) {
                moves.add(ChessMove(from, cSq, isCastleQueenside = true))
            }
        }

        return moves
    }

    private fun applyMoveToPieceMap(
        pieces: Map<Square, ChessPiece>,
        move: ChessMove,
        movingPiece: ChessPiece
    ): Map<Square, ChessPiece> {
        val next = LinkedHashMap(pieces)
        next.remove(move.from)

        if (move.isEnPassant) {
            next.remove(Square(move.from.row, move.to.col))
        }

        val placedPiece = if (move.promotion != null) {
            movingPiece.copy(type = move.promotion)
        } else {
            movingPiece
        }
        next[move.to] = placedPiece

        if (move.isCastleKingside) {
            val rookFrom = Square(move.from.row, 7)
            val rookTo = Square(move.from.row, 5)
            next.remove(rookFrom)?.let { next[rookTo] = it }
        } else if (move.isCastleQueenside) {
            val rookFrom = Square(move.from.row, 0)
            val rookTo = Square(move.from.row, 3)
            next.remove(rookFrom)?.let { next[rookTo] = it }
        }

        return next
    }

    private fun updateCastlingRights(
        rights: CastlingRights,
        move: ChessMove,
        movingPiece: ChessPiece,
        capturedPiece: ChessPiece?
    ): CastlingRights {
        var wk = rights.whiteKingside
        var wq = rights.whiteQueenside
        var bk = rights.blackKingside
        var bq = rights.blackQueenside

        if (movingPiece.type == PieceType.KING) {
            if (movingPiece.color == PieceColor.WHITE) {
                wk = false
                wq = false
            } else {
                bk = false
                bq = false
            }
        }
        if (move.from == Square(7, 7) || (capturedPiece != null && move.to == Square(7, 7))) wk = false
        if (move.from == Square(7, 0) || (capturedPiece != null && move.to == Square(7, 0))) wq = false
        if (move.from == Square(0, 7) || (capturedPiece != null && move.to == Square(0, 7))) bk = false
        if (move.from == Square(0, 0) || (capturedPiece != null && move.to == Square(0, 0))) bq = false

        return CastlingRights(wk, wq, bk, bq)
    }

    private fun isInsufficientMaterial(pieces: Map<Square, ChessPiece>): Boolean {
        val nonKings = pieces.values.filter { it.type != PieceType.KING }
        if (nonKings.isEmpty()) return true
        if (nonKings.size == 1 && (nonKings[0].type == PieceType.BISHOP || nonKings[0].type == PieceType.KNIGHT)) {
            return true
        }
        if (nonKings.size == 2 && nonKings.all { it.type == PieceType.BISHOP }) {
            val bishopSquares = pieces.entries.filter { it.value.type == PieceType.BISHOP }.map { it.key }
            val sameSquareColor = bishopSquares.all { (it.row + it.col) % 2 == (bishopSquares[0].row + bishopSquares[0].col) % 2 }
            if (sameSquareColor) return true
        }
        return false
    }

    private fun buildAlgebraicNotation(
        move: ChessMove,
        piece: ChessPiece,
        captured: Boolean,
        status: GameStatus
    ): String {
        val suffix = when (status) {
            GameStatus.CHECKMATE_WHITE_WINS, GameStatus.CHECKMATE_BLACK_WINS -> "#"
            GameStatus.CHECK -> "+"
            else -> ""
        }
        if (move.isCastleKingside) return "O-O$suffix"
        if (move.isCastleQueenside) return "O-O-O$suffix"

        val piecePrefix = if (piece.type == PieceType.PAWN) {
            if (captured) "${'a' + move.from.col}" else ""
        } else {
            piece.type.notationLetter
        }
        val captureMark = if (captured) "x" else ""
        val promoMark = move.promotion?.let { "=${it.notationLetter}" } ?: ""
        return "$piecePrefix$captureMark${move.to.algebraic}$promoMark$suffix"
    }
}
