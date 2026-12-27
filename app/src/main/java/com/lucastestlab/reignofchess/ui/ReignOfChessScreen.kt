package com.lucastestlab.reignofchess.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lucastestlab.reignofchess.audio.EpicSoundEngine
import com.lucastestlab.reignofchess.engine.ChessMove
import com.lucastestlab.reignofchess.engine.ChessPiece
import com.lucastestlab.reignofchess.engine.GameMode
import com.lucastestlab.reignofchess.engine.GameStatus
import com.lucastestlab.reignofchess.engine.PieceColor
import com.lucastestlab.reignofchess.engine.ViewMode
import com.lucastestlab.reignofchess.gl3d.CameraSceneMode
import com.lucastestlab.reignofchess.gl3d.Chess3DViewport
import com.lucastestlab.reignofchess.ui.theme.AntiqueGold
import com.lucastestlab.reignofchess.ui.theme.CrimsonAccent
import com.lucastestlab.reignofchess.ui.theme.EmeraldGlow
import com.lucastestlab.reignofchess.ui.theme.ParchmentCream
import com.lucastestlab.reignofchess.ui.theme.RoyalObsidian
import com.lucastestlab.reignofchess.ui.theme.RoyalSlate
import com.lucastestlab.reignofchess.ui.theme.RoyalSurface
import com.lucastestlab.reignofchess.ui.theme.WarmGoldBright

@Composable
fun ReignOfChessScreen() {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val soundEngine = remember(context) { EpicSoundEngine(context) }
    val controller = remember { ChessGameController(scope, soundEngine) }
    val lifecycleOwner = LocalLifecycleOwner.current

    var currentScreen by remember { mutableStateOf(AppScreen.HOME) }
    var showOptionsDialog by remember { mutableStateOf(false) }
    var playTransitionNonce by remember { mutableIntStateOf(0) }

    // Manage procedural + custom track music lifecycle cleanly
    DisposableEffect(lifecycleOwner) {
        soundEngine.start()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> soundEngine.resume()
                Lifecycle.Event.ON_PAUSE -> soundEngine.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            soundEngine.stop()
        }
    }

    val cameraSceneMode = when (currentScreen) {
        AppScreen.HOME -> CameraSceneMode.HOME_SHOWCASE
        AppScreen.GAME -> CameraSceneMode.GAMEPLAY
        AppScreen.CREDITS -> CameraSceneMode.CREDITS_PANORAMA
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RoyalObsidian)
    ) {
        // 1. Live 3D Medieval World stays active behind Home, Credits, and 3D Gameplay
        val show3DBackdrop = currentScreen != AppScreen.GAME || controller.viewMode == ViewMode.MODE_3D
        if (show3DBackdrop) {
            Chess3DViewport(
                snapshot = controller.build3DSnapshot(cameraSceneMode = cameraSceneMode),
                cameraResetNonce = controller.cameraResetNonce,
                playTransitionNonce = playTransitionNonce,
                openingCeremonyNonce = controller.openingCeremonyNonce,
                openingCeremonyFromSky = controller.openingCeremonyFromSky,
                playerColor = controller.playerColor,
                interactive = currentScreen == AppScreen.GAME,
                onSquareTapped = controller::onSquareTapped,
                onOpeningCeremonyFinished = controller::onOpeningCeremonyFinished,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Classic 2D Board layout with full 3D parity: real-time piece spacing, march speed, ceremony & sidelines
            Chess2DView(
                boardState = controller.boardState,
                playerColor = controller.playerColor,
                selectedSquare = controller.selectedSquare,
                legalTargets = controller.legalMovesForSelected.map { it.to }.toSet(),
                stagedMove = controller.stagedMove,
                activeAnimation = controller.activeAnimation,
                openingCeremonyNonce = controller.openingCeremonyNonce,
                isOpeningCeremonyRunning = controller.isOpeningCeremonyRunning,
                kingCommandHeadline = controller.kingChessCommandHeadline,
                kingSubtitle = controller.kingChessSubtitle,
                onSquareTapped = controller::onSquareTapped,
                onOpeningCeremonyFinished = controller::onOpeningCeremonyFinished,
                modifier = Modifier
                    .fillMaxSize()
                    .displayCutoutPadding()
                    .padding(top = 52.dp, bottom = 58.dp)
            )
        }

        // 2. Active Screen Overlay: Home, Game Landscape HUD, or Credits
        AnimatedVisibility(
            visible = currentScreen == AppScreen.HOME,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            HomeScreenOverlay(
                hasActiveMatch = controller.hasMovesPlayed,
                playerColor = controller.playerColor,
                isMuted = controller.isMuted,
                onSelectPlayerColor = controller::selectPlayerColor,
                onPlay = {
                    currentScreen = AppScreen.GAME
                    if (!controller.hasMovesPlayed) {
                        controller.triggerOpeningCeremony(fromSky = true)
                    } else {
                        playTransitionNonce++
                    }
                },
                onOpenOptions = { showOptionsDialog = true },
                onOpenCredits = { currentScreen = AppScreen.CREDITS },
                onToggleMute = controller::toggleMute
            )
        }

        AnimatedVisibility(
            visible = currentScreen == AppScreen.GAME,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            LandscapeGameHudOverlay(
                controller = controller,
                onReturnHome = { currentScreen = AppScreen.HOME },
                onOpenOptions = { showOptionsDialog = true }
            )
        }

        AnimatedVisibility(
            visible = currentScreen == AppScreen.CREDITS,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            CreditsScreenOverlay(
                onFinishedReturnHome = { currentScreen = AppScreen.HOME }
            )
        }
    }

    // Pawn Promotion Picker Dialog
    val promoMoves = controller.pendingPromotionMoves
    if (promoMoves != null) {
        PromotionDialog(
            color = controller.boardState.activeTurn,
            moves = promoMoves,
            onChoose = controller::confirmPromotion,
            onDismiss = controller::dismissPromotionDialog
        )
    }

    // Unified Options Dialog (accessible from both Home Screen and Game Screen)
    if (showOptionsDialog) {
        OptionsDialog(
            currentMode = controller.gameMode,
            currentDifficulty = controller.aiDifficulty,
            currentViewMode = controller.viewMode,
            currentPlayerColor = controller.playerColor,
            isMuted = controller.isMuted,
            showStartMatchAction = currentScreen == AppScreen.GAME || controller.hasMovesPlayed,
            onApplyAndStart = { mode, diff, view, side ->
                val wasOnHome = currentScreen != AppScreen.GAME
                controller.toggleViewMode(view)
                showOptionsDialog = false
                if (wasOnHome) {
                    currentScreen = AppScreen.GAME
                }
                controller.startNewGame(mode, diff, side, fromSky = wasOnHome)
            },
            onApplySettingsOnly = { mode, diff, view, side ->
                controller.updateSettings(mode, diff, view, side)
                showOptionsDialog = false
            },
            onToggleMute = controller::toggleMute,
            onOpenCredits = { currentScreen = AppScreen.CREDITS },
            onDismiss = { showOptionsDialog = false }
        )
    }
}

/**
 * Sleek full-landscape game HUD overlaying the 3D medieval world (and framing the 2D board)
 * with minimal footprint so the battlefield and cinematics take center stage.
 */
@Composable
private fun LandscapeGameHudOverlay(
    controller: ChessGameController,
    onReturnHome: () -> Unit,
    onOpenOptions: () -> Unit
) {
    val board = controller.boardState
    val staged = controller.stagedMove

    val turnLabel = when (board.status) {
        GameStatus.CHECKMATE_WHITE_WINS -> "Checkmate! White Wins!"
        GameStatus.CHECKMATE_BLACK_WINS -> "Checkmate! Black Wins!"
        GameStatus.STALEMATE -> "Draw • Stalemate"
        GameStatus.DRAW_INSUFFICIENT_MATERIAL -> "Draw • Insufficient Material"
        GameStatus.DRAW_FIFTY_MOVE_RULE -> "Draw • 50-Move Rule"
        GameStatus.CHECK -> if (board.activeTurn == PieceColor.WHITE) "CHECK! White to move" else "CHECK! Black to move"
        GameStatus.IN_PROGRESS -> if (board.activeTurn == PieceColor.WHITE) {
            if (controller.gameMode == GameMode.VS_AI && controller.playerColor != PieceColor.WHITE) {
                "White • AI (${controller.aiDifficulty.label})"
            } else {
                "White • King Chess"
            }
        } else {
            if (controller.gameMode == GameMode.VS_AI && controller.playerColor != PieceColor.BLACK) {
                "Black • AI (${controller.aiDifficulty.label})"
            } else {
                "Black's Turn"
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .displayCutoutPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        // TOP FLOATING HUD BAR
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left cluster: Home + Turn Status + Captured Counts
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                HudPillButton(
                    label = "Home",
                    highlighted = false,
                    onClick = onReturnHome
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = RoyalObsidian.copy(alpha = 0.80f),
                    modifier = Modifier.border(
                        1.dp,
                        if (board.status == GameStatus.CHECK) CrimsonAccent else AntiqueGold.copy(alpha = 0.55f),
                        RoundedCornerShape(18.dp)
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        board.status == GameStatus.CHECK -> CrimsonAccent
                                        board.activeTurn == PieceColor.WHITE -> ParchmentCream
                                        else -> Color(0xFF3E3A4A)
                                    }
                                )
                                .border(1.dp, AntiqueGold, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = turnLabel,
                            color = if (board.status == GameStatus.CHECK) CrimsonAccent else ParchmentCream,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "W:${board.capturedByWhite.size} B:${board.capturedByBlack.size}",
                            color = WarmGoldBright.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Right cluster: 3D/2D Toggle + Reset Cam + Music + Options
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(RoyalObsidian.copy(alpha = 0.82f))
                        .border(1.dp, AntiqueGold.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                        .padding(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ModePill(
                        label = "3D",
                        selected = controller.viewMode == ViewMode.MODE_3D,
                        onClick = { controller.toggleViewMode(ViewMode.MODE_3D) }
                    )
                    ModePill(
                        label = "2D",
                        selected = controller.viewMode == ViewMode.MODE_2D,
                        onClick = { controller.toggleViewMode(ViewMode.MODE_2D) }
                    )
                }

                if (controller.viewMode == ViewMode.MODE_3D) {
                    HudPillButton(
                        label = "Reset Cam",
                        highlighted = true,
                        onClick = controller::resetCamera
                    )
                }

                HudPillButton(
                    label = if (controller.isMuted) "Muted" else "Music",
                    highlighted = !controller.isMuted,
                    onClick = controller::toggleMute
                )

                HudPillButton(
                    label = "Options",
                    highlighted = false,
                    onClick = onOpenOptions
                )
            }
        }

        // BOTTOM FLOATING ACTION DECK
        if (staged != null) {
            val stagedPiece = board.pieceAt(staged.from)
            val moveLabel = stagedPiece?.let { staged.formatKingChessCommand(it) }
                ?: "${staged.from.algebraic} to ${staged.to.algebraic}"

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = RoyalSlate.copy(alpha = 0.92f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 620.dp)
                    .border(1.2.dp, EmeraldGlow.copy(alpha = 0.78f), RoundedCornerShape(18.dp))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Chosen Move: $moveLabel",
                            color = EmeraldGlow,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Confirm to command your piece, or Cancel to pick another square.",
                            color = ParchmentCream.copy(alpha = 0.78f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = controller::cancelStagedMove,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ParchmentCream)
                    ) {
                        Text("Cancel", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = controller::confirmStagedMove,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldGlow,
                            contentColor = Color(0xFF0A2418)
                        )
                    ) {
                        Text("Confirm", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        } else {
            // Compact bottom-left cinematic hint & bottom-right Undo/New pills
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = RoyalObsidian.copy(alpha = 0.74f),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .border(1.dp, AntiqueGold.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                ) {
                    Text(
                        text = when {
                            controller.isOpeningCeremonyRunning ->
                                "The Great Hand places your pieces • Tap to skip"
                            controller.activeAnimation != null ->
                                "Battle & March: ${controller.kingChessCommandHeadline}"
                            controller.selectedSquare != null ->
                                "Follow the glowing path • Tap a destination square"
                            controller.isAiThinking ->
                                "${if (controller.playerColor == PieceColor.WHITE) "Black" else "White"} kingdom is plotting its next move..."
                            controller.viewMode == ViewMode.MODE_3D ->
                                "Drag to orbit • Pinch to zoom • Tap a piece"
                            else ->
                                "2D Living Board • Tap a piece to move"
                        },
                        color = ParchmentCream,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudPillButton(
                        label = "Undo",
                        highlighted = false,
                        enabled = controller.canUndo,
                        onClick = controller::undoMove
                    )
                    HudPillButton(
                        label = "New Match",
                        highlighted = true,
                        onClick = { controller.startNewGame() }
                    )
                }
            }
        }
    }
}

@Composable
private fun ModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) AntiqueGold else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (selected) RoyalObsidian else ParchmentCream.copy(alpha = 0.78f)
        )
    }
}

@Composable
private fun HudPillButton(
    label: String,
    highlighted: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val alpha = if (enabled) 1f else 0.45f
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                (if (highlighted) RoyalSurface else RoyalObsidian).copy(alpha = 0.84f * alpha)
            )
            .border(
                1.dp,
                (if (highlighted) AntiqueGold.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.20f))
                    .copy(alpha = alpha),
                RoundedCornerShape(16.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = (if (highlighted) WarmGoldBright else ParchmentCream).copy(alpha = alpha),
            maxLines = 1
        )
    }
}

@Composable
private fun PromotionDialog(
    color: PieceColor,
    moves: List<ChessMove>,
    onChoose: (ChessMove) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RoyalSlate,
        title = {
            Text(
                text = "Promote Pawn",
                color = WarmGoldBright,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column {
                Text(
                    text = "Choose which royal rank this brave pawn shall ascend to:",
                    color = ParchmentCream,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    moves.forEach { move ->
                        val type = move.promotion ?: return@forEach
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(RoyalSurface)
                                .border(1.dp, AntiqueGold, RoundedCornerShape(12.dp))
                                .clickable { onChoose(move) }
                                .padding(10.dp)
                        ) {
                            Classic2DChessPiece(
                                piece = ChessPiece(id = 0, type = type, color = color),
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = type.displayName,
                                color = ParchmentCream,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = AntiqueGold)
            }
        }
    )
}
