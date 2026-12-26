package com.lucastestlab.reignofchess.engine

enum class PieceColor {
    WHITE,
    BLACK;

    fun opposite(): PieceColor = if (this == WHITE) BLACK else WHITE
}

enum class PieceType(
    val displayName: String,
    val value: Int,
    val notationLetter: String
) {
    KING("King", 20000, "K"),
    QUEEN("Queen", 900, "Q"),
    ROOK("Rook", 500, "R"),
    BISHOP("Bishop", 330, "B"),
    KNIGHT("Knight", 320, "N"),
    PAWN("Pawn", 100, "")
}

data class ChessPiece(
    val id: Int,
    val type: PieceType,
    val color: PieceColor
) {
    val storyName: String
        get() = if (color == PieceColor.WHITE && type == PieceType.KING) {
            "King Chess"
        } else {
            type.displayName
        }
}

/**
 * Board coordinates:
 * - row 0 = rank 8 (Black's back rank)
 * - row 7 = rank 1 (White's back rank)
 * - col 0 = file 'a'
 * - col 7 = file 'h'
 */
data class Square(val row: Int, val col: Int) {
    val isValid: Boolean
        get() = row in 0..7 && col in 0..7

    val algebraic: String
        get() = "${'a' + col}${8 - row}"

    companion object {
        fun fromAlgebraic(notation: String): Square {
            require(notation.length == 2) { "Invalid square notation: $notation" }
            val col = notation[0].lowercaseChar() - 'a'
            val row = 8 - (notation[1] - '0')
            return Square(row, col).also {
                require(it.isValid) { "Square out of bounds: $notation" }
            }
        }
    }
}

data class ChessMove(
    val from: Square,
    val to: Square,
    val promotion: PieceType? = null,
    val isCastleKingside: Boolean = false,
    val isCastleQueenside: Boolean = false,
    val isEnPassant: Boolean = false
) {
    fun formatKingChessCommand(piece: ChessPiece): String {
        val base = "${piece.storyName} ${from.algebraic} to ${to.algebraic}"
        return if (promotion != null) "$base (${promotion.displayName})" else base
    }
}

data class CastlingRights(
    val whiteKingside: Boolean = true,
    val whiteQueenside: Boolean = true,
    val blackKingside: Boolean = true,
    val blackQueenside: Boolean = true
)

enum class GameStatus {
    IN_PROGRESS,
    CHECK,
    CHECKMATE_WHITE_WINS,
    CHECKMATE_BLACK_WINS,
    STALEMATE,
    DRAW_INSUFFICIENT_MATERIAL,
    DRAW_FIFTY_MOVE_RULE
}

enum class GameMode(val label: String) {
    VS_AI("vs AI"),
    PASS_AND_PLAY("2 Players")
}

enum class AiDifficulty(val label: String, val searchDepth: Int, val randomnessCentipawns: Int) {
    EASY("Novice", searchDepth = 1, randomnessCentipawns = 120),
    MEDIUM("Knight", searchDepth = 2, randomnessCentipawns = 35),
    HARD("Grandmaster", searchDepth = 3, randomnessCentipawns = 0)
}

enum class ViewMode {
    MODE_3D,
    MODE_2D
}

data class MoveRecord(
    val move: ChessMove,
    val piece: ChessPiece,
    val capturedPiece: ChessPiece?,
    val notation: String,
    val commandText: String
)

data class ChessBoardState(
    val pieces: Map<Square, ChessPiece>,
    val activeTurn: PieceColor = PieceColor.WHITE,
    val castlingRights: CastlingRights = CastlingRights(),
    val enPassantTarget: Square? = null,
    val halfMoveClock: Int = 0,
    val fullMoveNumber: Int = 1,
    val status: GameStatus = GameStatus.IN_PROGRESS,
    val lastMove: MoveRecord? = null,
    val capturedByWhite: List<ChessPiece> = emptyList(),
    val capturedByBlack: List<ChessPiece> = emptyList()
) {
    val isGameOver: Boolean
        get() = status != GameStatus.IN_PROGRESS && status != GameStatus.CHECK

    fun pieceAt(square: Square): ChessPiece? = pieces[square]

    fun findKing(color: PieceColor): Square? =
        pieces.entries.firstOrNull { it.value.color == color && it.value.type == PieceType.KING }?.key
}
