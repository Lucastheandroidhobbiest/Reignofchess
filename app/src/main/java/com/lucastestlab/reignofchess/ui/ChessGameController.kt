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

    var playerColor by mutableStateOf(PieceColor.WHITE)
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

    var isOpeningCeremonyRunning by mutableStateOf(false)
        private set

    var isMuted by mutableStateOf(false)
        private set

    var cameraResetNonce by mutableIntStateOf(0)
        private set

    var openingCeremonyNonce by mutableIntStateOf(0)
        private set

    var openingCeremonyFromSky by mutableStateOf(true)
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
            if (isOpeningCeremonyRunning) {
                return if (playerColor == PieceColor.WHITE) {
                    "The Great Hand places White's pieces along the board..."
                } else {
                    "The Great Hand places Black's pieces along the board..."
                }
            }
            val anim = activeAnimation
            if (anim != null) {
                return if (anim.isCaptureDuel) {
                    "Weapons drawn! Watch the clash for the square!"
                } else {
                    "Make way, everyone! Step aside to the music..."
                }
            }
            if (isAiThinking) {
                val aiSide = if (playerColor == PieceColor.WHITE) "black" else "white"
                return "Oh dear... the $aiSide kingdom is plotting its next step..."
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

    fun build3DSnapshot(
        cameraSceneMode: com.lucastestlab.reignofchess.gl3d.CameraSceneMode = com.lucastestlab.reignofchess.gl3d.CameraSceneMode.GAMEPLAY
    ): Chess3DSnapshot {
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
            playerColor = playerColor,
            selectedSquare = selectedSquare,
            legalTargets = legalMovesForSelected.map { it.to }.toSet(),
            legalPathOrbs = pathOrbs,
            stagedMove = stagedMove,
            lastMoveFrom = boardState.lastMove?.move?.from,
            lastMoveTo = boardState.lastMove?.move?.to,
            checkedKingSquare = checkedKing,
            activeAnimation = activeAnimation,
            cameraSceneMode = cameraSceneMode
        )
    }

    val hasMovesPlayed: Boolean
        get() = history.isNotEmpty() || boardState.fullMoveNumber > 1

    fun toggleViewMode(mode: ViewMode) {
        val changed = viewMode != mode
        viewMode = mode
        if (changed && isOpeningCeremonyRunning) {
            onOpeningCeremonyFinished()
        }
    }

    fun selectPlayerColor(color: PieceColor) {
        playerColor = color
    }

    fun updateSettings(
        mode: GameMode,
        difficulty: AiDifficulty,
        newViewMode: ViewMode,
        newPlayerColor: PieceColor = playerColor
    ) {
        val changedView = viewMode != newViewMode
        gameMode = mode
        aiDifficulty = difficulty
        viewMode = newViewMode
        playerColor = newPlayerColor
        if (changedView && isOpeningCeremonyRunning) {
            onOpeningCeremonyFinished()
        }
    }

    fun toggleMute() {
        isMuted = !isMuted
        soundEngine.setMuted(isMuted)
    }

    fun resetCamera() {
        cameraResetNonce++
    }

    fun triggerOpeningCeremony(fromSky: Boolean) {
        isOpeningCeremonyRunning = true
        openingCeremonyFromSky = fromSky
        openingCeremonyNonce++
    }

    fun onOpeningCeremonyFinished() {
        if (!isOpeningCeremonyRunning && hasMovesPlayed) return
        isOpeningCeremonyRunning = false
        if (!boardState.isGameOver &&
            activeAnimation == null &&
            !isAiThinking &&
            gameMode == GameMode.VS_AI &&
            boardState.activeTurn != playerColor
        ) {
            triggerAiTurn()
        }
    }

    fun startNewGame(
        mode: GameMode = gameMode,
        difficulty: AiDifficulty = aiDifficulty,
        newPlayerColor: PieceColor = playerColor,
        fromSky: Boolean = false
    ) {
        animationJob?.cancel()
        aiJob?.cancel()
        soundEngine.setMarchActive(false)
        soundEngine.setCombatMusicActive(false)
        gameMode = mode
        aiDifficulty = difficulty
        playerColor = newPlayerColor
        boardState = ChessEngine.createInitialState()
        history.clear()
        selectedSquare = null
        legalMovesForSelected = emptyList()
        stagedMove = null
        pendingPromotionMoves = null
        activeAnimation = null
        isAiThinking = false
        triggerOpeningCeremony(fromSky = fromSky)
    }

    fun undoMove() {
        if (!canUndo || isOpeningCeremonyRunning) return
        selectedSquare = null
        legalMovesForSelected = emptyList()
        stagedMove = null
        pendingPromotionMoves = null

        // In vs AI mode, undo both AI's reply and player's move so it returns to player's turn
        if (gameMode == GameMode.VS_AI && history.size >= 2 && boardState.activeTurn == playerColor) {
            history.removeLast()
            boardState = history.removeLast()
        } else {
            boardState = history.removeLast()
        }
    }

    fun onSquareTapped(square: Square) {
        if (boardState.isGameOver || activeAnimation != null || isAiThinking || isOpeningCeremonyRunning) return
        if (gameMode == GameMode.VS_AI && boardState.activeTurn != playerColor) return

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

        val isCaptureDuel = capturedPiece != null
        val isKingMoving = piece.type == PieceType.KING
        val dist = path.size.coerceAtLeast(1)

        // Identical pacing, march speed, spacing, combat, and zero-jumpcut settle across both 3D and 2D!
        val kingCommandDurationMs = if (commandingKingSquare != null) {
            if (isKingMoving) 760L else 1200L
        } else {
            0L
        }
        val bowDurationMs = if (commandingKingSquare != null && !isKingMoving) 950L else 0L

        val customWalkMs = soundEngine.pieceTrackDurationMs?.coerceIn(1800L, 60_000L)
        val walkDurationMs = customWalkMs ?: if (isCaptureDuel) {
            (920L + dist * 155L).coerceAtMost(1750L)
        } else {
            (1220L + dist * 185L).coerceAtMost(2350L)
        }

        // Smooth arrival settle at destination square so pieces never jumpcut or snap on arrival!
        val settleDurationMs = if (isCaptureDuel) 0L else 380L
        val customCombatMs = soundEngine.combatTrackDurationMs?.coerceIn(2600L, 60_000L)
        val combatDurationMs = if (isCaptureDuel) customCombatMs ?: 3400L else 0L
        val sidelineDurationMs = if (isCaptureDuel) 1850L else 0L

        val durationMs = kingCommandDurationMs + bowDurationMs + walkDurationMs + settleDurationMs + combatDurationMs + sidelineDurationMs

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
            settleDurationMs = settleDurationMs,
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

            if (isCaptureDuel) {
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
                delay(sidelineDurationMs + 100L)
            } else {
                delay(walkDurationMs)
                soundEngine.setMarchActive(false)
                // Let the piece smoothly complete its walk & arrival settle (zero jumpcut in 3D & 2D!)
                delay(settleDurationMs + 100L)
            }

            history.addLast(boardState)
            val updated = ChessEngine.applyMove(boardState, move)
            boardState = updated
            activeAnimation = null

            if (updated.status == GameStatus.CHECKMATE_WHITE_WINS ||
                updated.status == GameStatus.CHECKMATE_BLACK_WINS
            ) {
                soundEngine.playVictoryFanfare()
            }

            if (!updated.isGameOver && gameMode == GameMode.VS_AI && updated.activeTurn != playerColor) {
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
