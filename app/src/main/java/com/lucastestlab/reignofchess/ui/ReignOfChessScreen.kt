package com.lucastestlab.reignofchess.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lucastestlab.reignofchess.audio.EpicSoundEngine
import com.lucastestlab.reignofchess.engine.AiDifficulty
import com.lucastestlab.reignofchess.engine.ChessMove
import com.lucastestlab.reignofchess.engine.ChessPiece
import com.lucastestlab.reignofchess.engine.GameMode
import com.lucastestlab.reignofchess.engine.GameStatus
import com.lucastestlab.reignofchess.engine.PieceColor
import com.lucastestlab.reignofchess.engine.ViewMode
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

    var showSetupDialog by remember { mutableStateOf(false) }

    // Manage procedural music lifecycle cleanly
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RoyalObsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. Top Royal Header with 3D/2D Toggle, Music & Setup
        TopRoyalBar(
            viewMode = controller.viewMode,
            gameMode = controller.gameMode,
            aiDifficulty = controller.aiDifficulty,
            isMuted = controller.isMuted,
            onSelectViewMode = controller::toggleViewMode,
            onToggleMute = controller::toggleMute,
            onOpenSetup = { showSetupDialog = true }
        )

        // 2. Main Chess Viewport (True OpenGL ES 3D or Classic 2D with King Chess bubble)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (controller.viewMode == ViewMode.MODE_3D) {
                Chess3DViewport(
                    snapshot = controller.build3DSnapshot(),
                    cameraResetNonce = controller.cameraResetNonce,
                    onSquareTapped = controller::onSquareTapped,
                    modifier = Modifier.fillMaxSize()
                )

                // Compact translucent overlay for 3D story status & camera reset
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = RoyalObsidian.copy(alpha = 0.78f),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .border(1.dp, AntiqueGold.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                    ) {
                        Text(
                            text = when {
                                controller.activeAnimation != null ->
                                    "Marching: ${controller.kingChessCommandHeadline}"
                                controller.stagedMove != null ->
                                    "King Chess points: ${controller.kingChessCommandHeadline}"
                                controller.selectedSquare != null ->
                                    "Follow the floating orbs • Tap a square"
                                controller.isAiThinking ->
                                    "Black kingdom is thinking..."
                                else ->
                                    "Drag to orbit • Pinch to zoom • Tap piece"
                            },
                            color = ParchmentCream,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = RoyalObsidian.copy(alpha = 0.78f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .border(1.dp, AntiqueGold.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                            .clickable { controller.resetCamera() }
                    ) {
                        Text(
                            text = "Reset Cam",
                            color = WarmGoldBright,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            } else {
                Chess2DView(
                    boardState = controller.boardState,
                    selectedSquare = controller.selectedSquare,
                    legalTargets = controller.legalMovesForSelected.map { it.to }.toSet(),
                    stagedMove = controller.stagedMove,
                    kingCommandHeadline = controller.kingChessCommandHeadline,
                    kingSubtitle = controller.kingChessSubtitle,
                    onSquareTapped = controller::onSquareTapped,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // 3. Bottom Action Deck: Confirm / Cancel when a destination is chosen, or Match Controls
        BottomRoyalDeck(
            controller = controller,
            onOpenSetup = { showSetupDialog = true }
        )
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

    // New Match / Mode / Story Dialog
    if (showSetupDialog) {
        GameSetupDialog(
            currentMode = controller.gameMode,
            currentDifficulty = controller.aiDifficulty,
            onStartGame = { mode, diff ->
                controller.startNewGame(mode, diff)
                showSetupDialog = false
            },
            onDismiss = { showSetupDialog = false }
        )
    }
}

@Composable
private fun TopRoyalBar(
    viewMode: ViewMode,
    gameMode: GameMode,
    aiDifficulty: AiDifficulty,
    isMuted: Boolean,
    onSelectViewMode: (ViewMode) -> Unit,
    onToggleMute: () -> Unit,
    onOpenSetup: () -> Unit
) {
    Surface(
        color = RoyalSlate,
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Reign of Chess",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = WarmGoldBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (gameMode == GameMode.VS_AI) {
                        "vs AI • ${aiDifficulty.label}"
                    } else {
                        "2 Players • Pass & Play"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = ParchmentCream.copy(alpha = 0.72f),
                    maxLines = 1
                )
            }

            // Prominent 3D / 2D Segmented Toggle
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(RoyalObsidian)
                    .border(1.dp, AntiqueGold.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                    .padding(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ModePill(
                    label = "3D",
                    selected = viewMode == ViewMode.MODE_3D,
                    onClick = { onSelectViewMode(ViewMode.MODE_3D) }
                )
                ModePill(
                    label = "2D",
                    selected = viewMode == ViewMode.MODE_2D,
                    onClick = { onSelectViewMode(ViewMode.MODE_2D) }
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Music toggle button
            CompactHeaderButton(
                label = if (isMuted) "Muted" else "Music",
                highlighted = !isMuted,
                onClick = onToggleMute
            )

            Spacer(modifier = Modifier.width(6.dp))

            // Mode / Story menu button
            CompactHeaderButton(
                label = "Menu",
                highlighted = false,
                onClick = onOpenSetup
            )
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
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) AntiqueGold else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (selected) RoyalObsidian else ParchmentCream.copy(alpha = 0.78f)
        )
    }
}

@Composable
private fun CompactHeaderButton(
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (highlighted) RoyalSurface else RoyalObsidian)
            .border(
                1.dp,
                if (highlighted) AntiqueGold.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.16f),
                RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlighted) WarmGoldBright else ParchmentCream
        )
    }
}

@Composable
private fun BottomRoyalDeck(
    controller: ChessGameController,
    onOpenSetup: () -> Unit
) {
    val staged = controller.stagedMove
    val board = controller.boardState

    Surface(
        color = RoyalSlate,
        tonalElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(width = 1.dp, color = AntiqueGold.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (staged != null) {
                // Confirm / Cancel Decision Bar!
                val stagedPiece = board.pieceAt(staged.from)
                val moveLabel = stagedPiece?.let { staged.formatKingChessCommand(it) }
                    ?: "${staged.from.algebraic} to ${staged.to.algebraic}"

                Text(
                    text = "Chosen Move: $moveLabel",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = EmeraldGlow,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Confirm to march to the lit square, or Cancel to choose a new square.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ParchmentCream.copy(alpha = 0.78f)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = controller::cancelStagedMove,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ParchmentCream)
                    ) {
                        Text(text = "Cancel", fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = controller::confirmStagedMove,
                        modifier = Modifier.weight(1.4f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldGlow,
                            contentColor = Color(0xFF0A2418)
                        )
                    ) {
                        Text(text = "Confirm", fontWeight = FontWeight.ExtraBold)
                    }
                }
            } else {
                // Status, Turn Badge & Quick Controls
                val statusLabel = when (board.status) {
                    GameStatus.CHECKMATE_WHITE_WINS -> "Checkmate! King Chess's Kingdom Wins!"
                    GameStatus.CHECKMATE_BLACK_WINS -> "Checkmate! Black Kingdom Wins!"
                    GameStatus.STALEMATE -> "Draw by Stalemate"
                    GameStatus.DRAW_INSUFFICIENT_MATERIAL -> "Draw — Insufficient Material"
                    GameStatus.DRAW_FIFTY_MOVE_RULE -> "Draw — 50-Move Rule"
                    GameStatus.CHECK -> if (board.activeTurn == PieceColor.WHITE) {
                        "CHECK! White (King Chess) to move"
                    } else {
                        "CHECK! Black Kingdom to move"
                    }
                    GameStatus.IN_PROGRESS -> if (board.activeTurn == PieceColor.WHITE) {
                        "White's Turn — King Chess's Kingdom"
                    } else {
                        if (controller.gameMode == GameMode.VS_AI) "Black's Turn (AI)"
                        else "Black's Turn"
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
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
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (board.status == GameStatus.CHECK) CrimsonAccent else ParchmentCream,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Captured • White: ${board.capturedByWhite.size}  |  Black: ${board.capturedByBlack.size}  |  Move ${board.fullMoveNumber}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ParchmentCream.copy(alpha = 0.68f)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = controller::undoMove,
                            enabled = controller.canUndo,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = ButtonDefaults.ContentPadding
                        ) {
                            Text("Undo", fontSize = 12.sp)
                        }
                        Button(
                            onClick = onOpenSetup,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AntiqueGold,
                                contentColor = RoyalObsidian
                            )
                        ) {
                            Text("New", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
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

@Composable
private fun GameSetupDialog(
    currentMode: GameMode,
    currentDifficulty: AiDifficulty,
    onStartGame: (GameMode, AiDifficulty) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedMode by remember { mutableStateOf(currentMode) }
    var selectedDifficulty by remember { mutableStateOf(currentDifficulty) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RoyalSlate,
        title = {
            Text(
                text = "Reign of Chess",
                color = WarmGoldBright,
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "High upon a tabletop in the world of humans — \"the so-called Gods\" — shy King Chess leads his white kingdom against the black army. Switch anytime between living 3D and classic 2D!",
                    style = MaterialTheme.typography.bodySmall,
                    fontStyle = FontStyle.Italic,
                    color = ParchmentCream.copy(alpha = 0.85f)
                )

                Text(
                    text = "Game Mode",
                    style = MaterialTheme.typography.labelLarge,
                    color = AntiqueGold,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GameMode.entries.forEach { mode ->
                        val active = selectedMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) AntiqueGold else RoyalObsidian)
                                .border(1.dp, AntiqueGold.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                .clickable { selectedMode = mode }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (active) RoyalObsidian else ParchmentCream
                            )
                        }
                    }
                }

                if (selectedMode == GameMode.VS_AI) {
                    Text(
                        text = "AI Difficulty",
                        style = MaterialTheme.typography.labelLarge,
                        color = AntiqueGold,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AiDifficulty.entries.forEach { diff ->
                            val active = selectedDifficulty == diff
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) EmeraldGlow else RoyalObsidian)
                                    .border(1.dp, AntiqueGold.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                    .clickable { selectedDifficulty = diff }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = diff.label,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = if (active) Color(0xFF0A2418) else ParchmentCream
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onStartGame(selectedMode, selectedDifficulty) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = AntiqueGold,
                    contentColor = RoyalObsidian
                )
            ) {
                Text("Start Match", fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = ParchmentCream)
            }
        }
    )
}
