package com.lucastestlab.reignofchess.ui

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lucastestlab.reignofchess.audio.EpicSoundEngine
import com.lucastestlab.reignofchess.engine.AiDifficulty
import com.lucastestlab.reignofchess.engine.ChessAi
import com.lucastestlab.reignofchess.engine.ChessBoardState
import com.lucastestlab.reignofchess.engine.ChessEngine
import com.lucastestlab.reignofchess.engine.ChessMove
import com.lucastestlab.reignofchess.engine.GameMode
import com.lucastestlab.reignofchess.engine.GameStatus
import com.lucastestlab.reignofchess.engine.PieceColor
import com.lucastestlab.reignofchess.engine.PieceType
import com.lucastestlab.reignofchess.engine.Square
import com.lucastestlab.reignofchess.engine.ViewMode
import com.lucastestlab.reignofchess.gl3d.Chess3DSnapshot
import com.lucastestlab.reignofchess.gl3d.PieceWalkAnimation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Coordinates the full chess state, 2D/3D mode toggle, Confirm/Cancel staging flow,
 * 3D walk animations, King Chess dialogue, AI turns, and epic audio triggers.
 */
class ChessGameController(
    private val scope: CoroutineScope,
    val soundEngine: EpicSoundEngine
) {
    var boardState by mutableStateOf(ChessEngine.createInitialState())
        private set

    var viewMode by mutableStateOf(ViewMode.MODE_3D)
        private set

    var gameMode by mutableStateOf(GameMode.VS_AI)
        private set

    var aiDifficulty by mutableStateOf(AiDifficulty.MEDIUM)
        private set

    var selectedSquare by mutableStateOf<Square?>(null)
        private set

    var legalMovesForSelected by mutableStateOf<List<ChessMove>>(emptyList())
        private set

    /**
     * Move chosen by the player awaiting explicit "Confirm" or "Cancel".
     */
    var stagedMove by mutableStateOf<ChessMove?>(null)
        private set

    /**
     * If a staged pawn move reaches the final rank, stores candidate promotion moves when Confirm is pressed.
     */
    var pendingPromotionMoves by mutableStateOf<List<ChessMove>?>(null)
        private set

    var activeAnimation by mutableStateOf<PieceWalkAnimation?>(null)
        private set

    var isAiThinking by mutableStateOf(false)
        private set

    var isMuted by mutableStateOf(false)
        private set

    var cameraResetNonce by mutableIntStateOf(0)
        private set

    private val history = ArrayDeque<ChessBoardState>()
    private var animationJob: Job? = null
    private var aiJob: Job? = null

    val canUndo: Boolean
        get() = history.isNotEmpty() && activeAnimation == null && !isAiThinking

    val kingChessCommandHeadline: String
        get() {
            val anim = activeAnimation
            if (anim != null) {
                return anim.move.formatKingChessCommand(anim.piece)
            }
            val staged = stagedMove
            if (staged != null) {
                val piece = boardState.pieceAt(staged.from)
                if (piece != null) {
                    return staged.formatKingChessCommand(piece)
                }
            }
            val last = boardState.lastMove
            if (last != null) {
                return last.commandText
            }
            return "King Chess awaits the Gods..."
        }

    val kingChessSubtitle: String
        get() {
            val anim = activeAnimation
            if (anim != null) {
                return if (anim.isCaptureDuel) {
                    "Weapons drawn! Watch the clash for the square!"
                } else {
                    "Make way, everyone! Step aside to the music..."
                }
            }
            if (isAiThinking) {
                return "Oh dear... the black kingdom is plotting its next step..."
            }
            if (stagedMove != null) {
                return "Press Confirm to march to the lit square, or Cancel to pick again."
            }
            if (selectedSquare != null) {
                val piece = boardState.pieceAt(selectedSquare!!)
                return if (piece != null) {
                    "\"${piece.storyName}, please show the glowing orbs where you can walk...\""
                } else {
                    "Choose a glowing square."
                }
            }
            return when (boardState.status) {
                GameStatus.CHECK -> if (boardState.activeTurn == PieceColor.WHITE) {
                    "Eep! My crown is in danger! Please guide us, great Gods!"
                } else {
                    "Oh! We have the Black King in check!"
                }
                GameStatus.CHECKMATE_WHITE_WINS -> "We... we actually won! Thank you, oh kind Gods!"
                GameStatus.CHECKMATE_BLACK_WINS -> "Alas, our little kingdom has fallen... shall we try again?"
                GameStatus.STALEMATE -> "A stalemate! Nobody dares to move another step."
                GameStatus.DRAW_INSUFFICIENT_MATERIAL,
                GameStatus.DRAW_FIFTY_MOVE_RULE -> "A peaceful draw across the tabletop of the Gods."
                GameStatus.IN_PROGRESS -> if (boardState.activeTurn == PieceColor.WHITE) {
                    "U-um... tap one of my subjects to see where they can go."
                } else {
                    "Black kingdom's turn — choose a piece to command."
                }
            }
        }

    fun build3DSnapshot(): Chess3DSnapshot {
        val checkedKing = if (boardState.status == GameStatus.CHECK ||
            boardState.status == GameStatus.CHECKMATE_WHITE_WINS ||
            boardState.status == GameStatus.CHECKMATE_BLACK_WINS
        ) {
            boardState.findKing(boardState.activeTurn)
        } else {
            null
        }

        val staged = stagedMove
        val pathOrbs = if (staged != null) {
            val piece = boardState.pieceAt(staged.from)
            if (piece != null) {
                ChessEngine.getPathSquares(staged.from, staged.to, piece.type)
            } else emptyList()
        } else {
            emptyList()
        }

        return Chess3DSnapshot(
            pieces = boardState.pieces,
            capturedByWhite = boardState.capturedByWhite,
            capturedByBlack = boardState.capturedByBlack,
            activeTurn = boardState.activeTurn,
            selectedSquare = selectedSquare,
            legalTargets = legalMovesForSelected.map { it.to }.toSet(),
            legalPathOrbs = pathOrbs,
            stagedMove = stagedMove,
            lastMoveFrom = boardState.lastMove?.move?.from,
            lastMoveTo = boardState.lastMove?.move?.to,
            checkedKingSquare = checkedKing,
            activeAnimation = activeAnimation
        )
    }

    fun toggleViewMode(mode: ViewMode) {
        viewMode = mode
    }

    fun toggleMute() {
        isMuted = !isMuted
        soundEngine.setMuted(isMuted)
    }

    fun resetCamera() {
        cameraResetNonce++
    }

    fun startNewGame(mode: GameMode = gameMode, difficulty: AiDifficulty = aiDifficulty) {
        animationJob?.cancel()
        aiJob?.cancel()
        soundEngine.setMarchActive(false)
        soundEngine.setCombatMusicActive(false)
        gameMode = mode
        aiDifficulty = difficulty
        boardState = ChessEngine.createInitialState()
        history.clear()
        selectedSquare = null
        legalMovesForSelected = emptyList()
        stagedMove = null
        pendingPromotionMoves = null
        activeAnimation = null
        isAiThinking = false
    }

    fun undoMove() {
        if (!canUndo) return
        selectedSquare = null
        legalMovesForSelected = emptyList()
        stagedMove = null
        pendingPromotionMoves = null

        // In vs AI mode, undo both Black's reply and White's move so it returns to White's turn
        if (gameMode == GameMode.VS_AI && history.size >= 2 && boardState.activeTurn == PieceColor.WHITE) {
            history.removeLast()
            boardState = history.removeLast()
        } else {
            boardState = history.removeLast()
        }
    }

    fun onSquareTapped(square: Square) {
        if (boardState.isGameOver || activeAnimation != null || isAiThinking) return
        if (gameMode == GameMode.VS_AI && boardState.activeTurn == PieceColor.BLACK) return

        val currentSelected = selectedSquare
        val tappedPiece = boardState.pieceAt(square)

        // If a piece is already selected and user taps one of its legal destination squares -> STAGE IT!
        if (currentSelected != null) {
            val matchingMoves = legalMovesForSelected.filter { it.to == square }
            if (matchingMoves.isNotEmpty()) {
                // Default to Queen promotion for preview; user picks piece on Confirm if promotion
                stagedMove = matchingMoves.firstOrNull { it.promotion == PieceType.QUEEN } ?: matchingMoves.first()
                soundEngine.playSelectChime()
                return
            }
        }

        // Selecting one of the active player's own pieces
        if (tappedPiece != null && tappedPiece.color == boardState.activeTurn) {
            if (square == currentSelected && stagedMove == null) {
                clearSelection()
            } else {
                selectedSquare = square
                legalMovesForSelected = ChessEngine.getLegalMovesForSquare(boardState, square)
                stagedMove = null
                soundEngine.playSelectChime()
            }
        } else {
            clearSelection()
        }
    }

    /**
     * Cancels the staged destination so the player can choose a new allowed square.
     */
    fun cancelStagedMove() {
        stagedMove = null
        pendingPromotionMoves = null
    }

    /**
     * Confirms the staged move! If pawn promotion is needed, opens the promotion picker first;
     * otherwise launches the epic musical march animation!
     */
    fun confirmStagedMove() {
        val staged = stagedMove ?: return
        if (activeAnimation != null || isAiThinking) return

        val promoCandidates = legalMovesForSelected.filter {
            it.from == staged.from && it.to == staged.to && it.promotion != null
        }
        if (promoCandidates.size > 1) {
            pendingPromotionMoves = promoCandidates
            return
        }

        executeAnimatedMove(staged)
    }

    fun confirmPromotion(chosenMove: ChessMove) {
        pendingPromotionMoves = null
        executeAnimatedMove(chosenMove)
    }

    fun dismissPromotionDialog() {
        pendingPromotionMoves = null
    }

    private fun clearSelection() {
        selectedSquare = null
        legalMovesForSelected = emptyList()
        stagedMove = null
        pendingPromotionMoves = null
    }

    private fun executeAnimatedMove(move: ChessMove) {
        val piece = boardState.pieceAt(move.from) ?: return
        val commandingKingSquare = boardState.findKing(piece.color)
        val capturedSquare = if (move.isEnPassant) Square(move.from.row, move.to.col) else move.to
        val capturedPiece = boardState.pieceAt(capturedSquare)
        val path = ChessEngine.getPathSquares(move.from, move.to, piece.type)

        val is3D = viewMode == ViewMode.MODE_3D
        val is3DCapture = is3D && capturedPiece != null
        val isKingMoving = piece.type == PieceType.KING
        val dist = path.size.coerceAtLeast(1)

        val kingCommandDurationMs: Long
        val bowDurationMs: Long
        val walkDurationMs: Long
        val combatDurationMs: Long
        val sidelineDurationMs: Long

        if (is3D) {
            kingCommandDurationMs = if (commandingKingSquare != null) {
                if (isKingMoving) 760L else 1200L
            } else {
                0L
            }
            bowDurationMs = if (commandingKingSquare != null && !isKingMoving) 950L else 0L

            val customWalkMs = soundEngine.pieceTrackDurationMs?.coerceIn(1800L, 60_000L)
            walkDurationMs = customWalkMs ?: if (is3DCapture) {
                (850L + dist * 135L).coerceAtMost(1550L)
            } else {
                (1150L + dist * 165L).coerceAtMost(2150L)
            }

            val customCombatMs = soundEngine.combatTrackDurationMs?.coerceIn(2200L, 60_000L)
            combatDurationMs = if (is3DCapture) customCombatMs ?: 2250L else 0L
            sidelineDurationMs = if (is3DCapture) 1450L else 0L
        } else {
            kingCommandDurationMs = 0L
            bowDurationMs = 0L
            walkDurationMs = 520L
            combatDurationMs = 0L
            sidelineDurationMs = 0L
        }

        val durationMs = kingCommandDurationMs + bowDurationMs + walkDurationMs + combatDurationMs + sidelineDurationMs

        val anim = PieceWalkAnimation(
            move = move,
            piece = piece,
            commandingKingSquare = commandingKingSquare,
            capturedPiece = capturedPiece,
            capturedSquare = if (capturedPiece != null) capturedSquare else null,
            pathSquares = path,
            startTimeMs = SystemClock.uptimeMillis(),
            durationMs = durationMs,
            kingCommandDurationMs = kingCommandDurationMs,
            bowDurationMs = bowDurationMs,
            walkDurationMs = walkDurationMs,
            combatDurationMs = combatDurationMs,
            sidelineDurationMs = sidelineDurationMs
        )

        selectedSquare = null
        legalMovesForSelected = emptyList()
        stagedMove = null
        activeAnimation = anim

        soundEngine.playConfirmFanfare()

        animationJob?.cancel()
        animationJob = scope.launch {
            val preWalkMs = kingCommandDurationMs + bowDurationMs
            if (preWalkMs > 0L) {
                delay(preWalkMs)
            }
            soundEngine.setMarchActive(true)

            if (is3DCapture) {
                delay(walkDurationMs)
                soundEngine.setMarchActive(false)
                soundEngine.setCombatMusicActive(true)

                val impactOffsetMs = (combatDurationMs * 0.74f).toLong()
                delay(impactOffsetMs)
                soundEngine.playCaptureClash()

                val remainingCombatMs = (combatDurationMs - impactOffsetMs).coerceAtLeast(0L)
                if (remainingCombatMs > 0L) {
                    delay(remainingCombatMs)
                }
                soundEngine.setCombatMusicActive(false)
                delay(sidelineDurationMs)
            } else {
                delay(walkDurationMs)
                soundEngine.setMarchActive(false)
            }

            history.addLast(boardState)
            val updated = ChessEngine.applyMove(boardState, move)
            boardState = updated
            activeAnimation = null

            when {
                updated.status == GameStatus.CHECKMATE_WHITE_WINS ||
                updated.status == GameStatus.CHECKMATE_BLACK_WINS -> soundEngine.playVictoryFanfare()
                capturedPiece != null && !is3DCapture -> soundEngine.playCaptureClash()
            }

            if (!updated.isGameOver && gameMode == GameMode.VS_AI && updated.activeTurn == PieceColor.BLACK) {
                triggerAiTurn()
            }
        }
    }

    private fun triggerAiTurn() {
        aiJob?.cancel()
        isAiThinking = true
        val snapshotState = boardState
        val diff = aiDifficulty

        aiJob = scope.launch {
            // Brief natural pause so the player sees their move settle before Black responds
            delay(380L)
            val bestMove = withContext(Dispatchers.Default) {
                ChessAi.chooseBestMove(snapshotState, diff)
            }
            isAiThinking = false
            if (bestMove != null && !boardState.isGameOver) {
                executeAnimatedMove(bestMove)
            }
        }
    }
}
