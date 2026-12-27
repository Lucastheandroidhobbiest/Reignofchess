package com.lucastestlab.reignofchess.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucastestlab.reignofchess.engine.AiDifficulty
import com.lucastestlab.reignofchess.engine.GameMode
import com.lucastestlab.reignofchess.engine.PieceColor
import com.lucastestlab.reignofchess.engine.ViewMode
import com.lucastestlab.reignofchess.ui.theme.AntiqueGold
import com.lucastestlab.reignofchess.ui.theme.EmeraldGlow
import com.lucastestlab.reignofchess.ui.theme.ParchmentCream
import com.lucastestlab.reignofchess.ui.theme.RoyalObsidian
import com.lucastestlab.reignofchess.ui.theme.RoyalSlate
import com.lucastestlab.reignofchess.ui.theme.RoyalSurface
import com.lucastestlab.reignofchess.ui.theme.WarmGoldBright
import kotlinx.coroutines.delay

enum class AppScreen {
    HOME,
    GAME,
    CREDITS
}

/**
 * Landscape Home Screen hovering cleanly over the live 3D medieval chess world:
 * - Floating midair chess-themed logo with royal crown crest & shimmer
 * - Common buttons: Play, Options, Credits (+ Music toggle)
 * - Official "© Lucky Entertainment" copyright footer
 */
@Composable
fun HomeScreenOverlay(
    hasActiveMatch: Boolean,
    playerColor: PieceColor,
    isMuted: Boolean,
    onSelectPlayerColor: (PieceColor) -> Unit,
    onPlay: () -> Unit,
    onOpenOptions: () -> Unit,
    onOpenCredits: () -> Unit,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "homeLogoFloat")
    val floatOffsetDp by infinite.animateFloat(
        initialValue = -7f,
        targetValue = 7f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "floatY"
    )
    val glowPulse by infinite.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow"
    )

    val btnFloatA by infinite.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2900, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "btnFloatA"
    )
    val btnFloatB by infinite.animateFloat(
        initialValue = 5f,
        targetValue = -5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3150, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "btnFloatB"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .displayCutoutPadding()
            .padding(horizontal = 24.dp, vertical = 14.dp)
    ) {
        // Top-right quick sound pill floating cleanly in the sky
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = RoyalObsidian.copy(alpha = 0.62f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .clip(RoundedCornerShape(20.dp))
                .border(1.dp, AntiqueGold.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                .clickable(onClick = onToggleMute)
        ) {
            Text(
                text = if (isMuted) "Sound: Off" else "Sound: On",
                color = if (isMuted) ParchmentCream.copy(alpha = 0.78f) else WarmGoldBright,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }

        // Centered sky-floating chess logo + weightlessly bobbing sky menu buttons right in front of the straight-forward sky camera
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 18.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            FloatingChessLogo(
                floatOffsetDp = floatOffsetDp,
                glowPulse = glowPulse
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Sky-floating Play, Options & Credits buttons with staggered gentle midair hover
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onPlay,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AntiqueGold,
                        contentColor = RoyalObsidian
                    ),
                    modifier = Modifier
                        .graphicsLayer { translationY = btnFloatA * density }
                        .height(50.dp)
                        .widthIn(min = 172.dp)
                        .border(1.6.dp, WarmGoldBright, RoundedCornerShape(18.dp))
                ) {
                    Text(
                        text = if (hasActiveMatch) "RESUME PLAY" else "PLAY",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.8.sp
                    )
                }

                HomeMenuSecondaryButton(
                    label = "OPTIONS",
                    onClick = onOpenOptions,
                    modifier = Modifier.graphicsLayer { translationY = btnFloatB * density }
                )

                HomeMenuSecondaryButton(
                    label = "CREDITS",
                    onClick = onOpenCredits,
                    modifier = Modifier.graphicsLayer { translationY = btnFloatA * 0.85f * density }
                )
            }

            if (!hasActiveMatch) {
                Spacer(modifier = Modifier.height(12.dp))
                // Compact floating side selector so player can choose White or Black before the Great Hand prepares the board!
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = RoyalObsidian.copy(alpha = 0.64f),
                    modifier = Modifier
                        .graphicsLayer { translationY = btnFloatB * 0.65f * density }
                        .border(1.dp, AntiqueGold.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "SIDE",
                            color = WarmGoldBright.copy(alpha = 0.86f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp,
                            modifier = Modifier.padding(start = 8.dp, end = 4.dp)
                        )
                        HomeSideChip(
                            label = "White",
                            selected = playerColor == PieceColor.WHITE,
                            onClick = { onSelectPlayerColor(PieceColor.WHITE) }
                        )
                        HomeSideChip(
                            label = "Black",
                            selected = playerColor == PieceColor.BLACK,
                            onClick = { onSelectPlayerColor(PieceColor.BLACK) }
                        )
                    }
                }
            }
        }

        // Official Copyright Notice at bottom center
        Text(
            text = "© 2026 Lucky Entertainment  •  All Rights Reserved",
            color = ParchmentCream.copy(alpha = 0.84f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.8.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .background(RoyalObsidian.copy(alpha = 0.52f), RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun HomeMenuSecondaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = RoyalObsidian.copy(alpha = 0.68f),
        modifier = modifier
            .height(50.dp)
            .widthIn(min = 128.dp)
            .clip(RoundedCornerShape(18.dp))
            .border(1.3.dp, AntiqueGold.copy(alpha = 0.80f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 18.dp)
        ) {
            Text(
                text = label,
                color = ParchmentCream,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.2.sp
            )
        }
    }
}

@Composable
private fun HomeSideChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) AntiqueGold else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) RoyalObsidian else ParchmentCream.copy(alpha = 0.85f),
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.6.sp
        )
    }
}

/**
 * Floating midair chess-themed emblem & metallic gold title suspended above the 3D castle.
 */
@Composable
private fun FloatingChessLogo(
    floatOffsetDp: Float,
    glowPulse: Float
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.graphicsLayer {
            translationY = floatOffsetDp * density
        }
    ) {
        // Floating chess-themed crest (royal crown + checkerboard shield + king cross)
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(92.dp)) {
                val cx = size.width / 2f
                val cy = size.height / 2f

                // Soft radiant golden aura behind floating crest
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            WarmGoldBright.copy(alpha = 0.42f * glowPulse),
                            AntiqueGold.copy(alpha = 0.14f * glowPulse),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = size.minDimension * 0.56f
                    ),
                    radius = size.minDimension * 0.56f,
                    center = Offset(cx, cy)
                )

                // Medieval royal shield body
                val shieldPath = Path().apply {
                    moveTo(cx - size.width * 0.28f, cy - size.height * 0.16f)
                    lineTo(cx + size.width * 0.28f, cy - size.height * 0.16f)
                    lineTo(cx + size.width * 0.25f, cy + size.height * 0.16f)
                    lineTo(cx, cy + size.height * 0.38f)
                    lineTo(cx - size.width * 0.25f, cy + size.height * 0.16f)
                    close()
                }
                drawPath(
                    path = shieldPath,
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF1F2438), Color(0xFF121524))
                    )
                )

                // Miniature 2x2 chess checkerboard inside the shield
                val cell = size.width * 0.11f
                val gridLeft = cx - cell
                val gridTop = cy - size.height * 0.06f
                drawRect(Color(0xFFF3E6C4), Offset(gridLeft, gridTop), Size(cell, cell))
                drawRect(Color(0xFF4A3728), Offset(gridLeft + cell, gridTop), Size(cell, cell))
                drawRect(Color(0xFF4A3728), Offset(gridLeft, gridTop + cell), Size(cell, cell))
                drawRect(Color(0xFFF3E6C4), Offset(gridLeft + cell, gridTop + cell), Size(cell, cell))

                // Gilded shield border
                drawPath(
                    path = shieldPath,
                    color = WarmGoldBright,
                    style = Stroke(width = 3.2f, join = StrokeJoin.Round)
                )

                // Floating Royal King Crown perched atop the shield
                val crownBaseY = cy - size.height * 0.18f
                val crownPath = Path().apply {
                    moveTo(cx - size.width * 0.24f, crownBaseY)
                    lineTo(cx - size.width * 0.29f, crownBaseY - size.height * 0.20f)
                    lineTo(cx - size.width * 0.11f, crownBaseY - size.height * 0.10f)
                    lineTo(cx, crownBaseY - size.height * 0.26f)
                    lineTo(cx + size.width * 0.11f, crownBaseY - size.height * 0.10f)
                    lineTo(cx + size.width * 0.29f, crownBaseY - size.height * 0.20f)
                    lineTo(cx + size.width * 0.24f, crownBaseY)
                    close()
                }
                drawPath(
                    path = crownPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(WarmGoldBright, AntiqueGold)
                    )
                )
                drawPath(
                    path = crownPath,
                    color = Color(0xFF6B4D12),
                    style = Stroke(width = 2.0f, join = StrokeJoin.Round)
                )

                // Tiny royal cross above King Chess's crown
                val crossTop = crownBaseY - size.height * 0.35f
                drawLine(
                    color = WarmGoldBright,
                    start = Offset(cx, crossTop),
                    end = Offset(cx, crownBaseY - size.height * 0.24f),
                    strokeWidth = 3.2f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = WarmGoldBright,
                    start = Offset(cx - size.width * 0.05f, crossTop + size.height * 0.04f),
                    end = Offset(cx + size.width * 0.05f, crossTop + size.height * 0.04f),
                    strokeWidth = 3.0f,
                    cap = StrokeCap.Round
                )

                // Ruby crown gem
                drawCircle(
                    color = Color(0xFFD9383A),
                    radius = size.width * 0.032f,
                    center = Offset(cx, crownBaseY - size.height * 0.07f)
                )
            }
        }

        // Floating title wordmark with shadow & warm gold gradient
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = "REIGN OF CHESS",
                style = TextStyle(
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 4.sp,
                    color = Color.Black.copy(alpha = 0.65f)
                ),
                modifier = Modifier.graphicsLayer {
                    translationX = 2f * density
                    translationY = 3f * density
                }
            )
            Text(
                text = "REIGN OF CHESS",
                style = TextStyle(
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 4.sp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFFF4C8),
                            WarmGoldBright,
                            AntiqueGold
                        )
                    )
                )
            )
        }

        Spacer(modifier = Modifier.height(3.dp))

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = RoyalObsidian.copy(alpha = 0.62f),
            modifier = Modifier.border(
                1.dp,
                AntiqueGold.copy(alpha = 0.45f),
                RoundedCornerShape(14.dp)
            )
        ) {
            Text(
                text = "Chronicles of Shy King Chess",
                color = ParchmentCream.copy(alpha = 0.92f),
                fontSize = 12.sp,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
            )
        }
    }
}

/**
 * Landscape-friendly Options dialog (usable from Home Screen and Game Screen).
 */
@Composable
fun OptionsDialog(
    currentMode: GameMode,
    currentDifficulty: AiDifficulty,
    currentViewMode: ViewMode,
    currentPlayerColor: PieceColor,
    isMuted: Boolean,
    showStartMatchAction: Boolean,
    onApplyAndStart: (GameMode, AiDifficulty, ViewMode, PieceColor) -> Unit,
    onApplySettingsOnly: (GameMode, AiDifficulty, ViewMode, PieceColor) -> Unit,
    onToggleMute: () -> Unit,
    onOpenCredits: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedMode by remember { mutableStateOf(currentMode) }
    var selectedDifficulty by remember { mutableStateOf(currentDifficulty) }
    var selectedViewMode by remember { mutableStateOf(currentViewMode) }
    var selectedPlayerColor by remember { mutableStateOf(currentPlayerColor) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RoyalSlate,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Royal Options",
                    color = WarmGoldBright,
                    fontWeight = FontWeight.ExtraBold
                )
                TextButton(onClick = onToggleMute) {
                    Text(
                        text = if (isMuted) "Music: Muted" else "Music: On",
                        color = if (isMuted) ParchmentCream.copy(alpha = 0.7f) else EmeraldGlow,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "Choose Your Side",
                    style = MaterialTheme.typography.labelLarge,
                    color = AntiqueGold,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OptionChoiceChip(
                        label = "White (King Chess)",
                        active = selectedPlayerColor == PieceColor.WHITE,
                        activeBg = AntiqueGold,
                        activeFg = RoyalObsidian,
                        onClick = { selectedPlayerColor = PieceColor.WHITE },
                        modifier = Modifier.weight(1f)
                    )
                    OptionChoiceChip(
                        label = "Black Kingdom",
                        active = selectedPlayerColor == PieceColor.BLACK,
                        activeBg = AntiqueGold,
                        activeFg = RoyalObsidian,
                        onClick = { selectedPlayerColor = PieceColor.BLACK },
                        modifier = Modifier.weight(1f)
                    )
                }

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
                        OptionChoiceChip(
                            label = mode.label,
                            active = active,
                            activeBg = AntiqueGold,
                            activeFg = RoyalObsidian,
                            onClick = { selectedMode = mode },
                            modifier = Modifier.weight(1f)
                        )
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
                            OptionChoiceChip(
                                label = diff.label,
                                active = selectedDifficulty == diff,
                                activeBg = EmeraldGlow,
                                activeFg = Color(0xFF0A2418),
                                onClick = { selectedDifficulty = diff },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Text(
                    text = "Viewport Style",
                    style = MaterialTheme.typography.labelLarge,
                    color = AntiqueGold,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OptionChoiceChip(
                        label = "3D Living Kingdom",
                        active = selectedViewMode == ViewMode.MODE_3D,
                        activeBg = AntiqueGold,
                        activeFg = RoyalObsidian,
                        onClick = { selectedViewMode = ViewMode.MODE_3D },
                        modifier = Modifier.weight(1f)
                    )
                    OptionChoiceChip(
                        label = "Classic 2D Board",
                        active = selectedViewMode == ViewMode.MODE_2D,
                        activeBg = AntiqueGold,
                        activeFg = RoyalObsidian,
                        onClick = { selectedViewMode = ViewMode.MODE_2D },
                        modifier = Modifier.weight(1f)
                    )
                }

                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenCredits()
                    }
                ) {
                    Text(
                        text = "View Credits & Tools Used →",
                        color = WarmGoldBright,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (showStartMatchAction) {
                    OutlinedButton(
                        onClick = { onApplySettingsOnly(selectedMode, selectedDifficulty, selectedViewMode, selectedPlayerColor) },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Save", color = ParchmentCream)
                    }
                    Button(
                        onClick = { onApplyAndStart(selectedMode, selectedDifficulty, selectedViewMode, selectedPlayerColor) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AntiqueGold,
                            contentColor = RoyalObsidian
                        )
                    ) {
                        Text("New Match", fontWeight = FontWeight.ExtraBold)
                    }
                } else {
                    Button(
                        onClick = { onApplySettingsOnly(selectedMode, selectedDifficulty, selectedViewMode, selectedPlayerColor) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AntiqueGold,
                            contentColor = RoyalObsidian
                        )
                    ) {
                        Text("Save Options", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = ParchmentCream)
            }
        }
    )
}

@Composable
private fun OptionChoiceChip(
    label: String,
    active: Boolean,
    activeBg: Color,
    activeFg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) activeBg else RoyalObsidian)
            .border(1.dp, AntiqueGold.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = if (active) activeFg else ParchmentCream,
            maxLines = 1
        )
    }
}

/**
 * Credits Screen over the slowly orbiting 3D medieval world:
 * - Acknowledges Antigravity (Gemini), Suno AI, Android Studio + logos for Kotlin, Compose, OpenGL ES, Gradle
 * - Transitions to a warm "Thanks for playing" note before automatically returning to the Home Screen.
 */
@Composable
fun CreditsScreenOverlay(
    onFinishedReturnHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showThanksFinale by remember { mutableStateOf(false) }

    // Automatically flow from Credits showcase -> Thanks for playing -> Home Screen
    LaunchedEffect(Unit) {
        delay(10_500L)
        showThanksFinale = true
    }

    LaunchedEffect(showThanksFinale) {
        if (showThanksFinale) {
            delay(3_600L)
            onFinishedReturnHome()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(RoyalObsidian.copy(alpha = 0.80f))
            .displayCutoutPadding()
            .padding(horizontal = 24.dp, vertical = 14.dp)
    ) {
        AnimatedContent(
            targetState = showThanksFinale,
            transitionSpec = { fadeIn(tween(550)) togetherWith fadeOut(tween(450)) },
            label = "creditsStage",
            modifier = Modifier.fillMaxSize()
        ) { isThanksStage ->
            if (!isThanksStage) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Header bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "CREDITS & CRAFT",
                                color = WarmGoldBright,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 2.5.sp
                            )
                            Text(
                                text = "Reign of Chess  •  Story & Vision by Lucas  •  © Lucky Entertainment",
                                color = ParchmentCream.copy(alpha = 0.78f),
                                fontSize = 12.sp
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showThanksFinale = true },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Continue", color = WarmGoldBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = onFinishedReturnHome) {
                                Text("Home", color = ParchmentCream, fontSize = 12.sp)
                            }
                        }
                    }

                    // Featured Tools Row: Antigravity (Gemini), Suno AI, Android Studio
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FeaturedCreditCard(
                            title = "Antigravity",
                            subtitle = "Gemini (Neon / High)",
                            role = "AI Co-Developer, 3D Graphics & Architecture",
                            accent = Color(0xFF7FA6FF),
                            logo = { AntigravityGeminiLogo(Modifier.size(42.dp)) },
                            modifier = Modifier.weight(1f)
                        )
                        FeaturedCreditCard(
                            title = "Suno AI",
                            subtitle = "Audio & Music Creation",
                            role = "Soundtrack Prototyping & Musical Inspiration",
                            accent = Color(0xFFFFB74D),
                            logo = { SunoAiLogo(Modifier.size(42.dp)) },
                            modifier = Modifier.weight(1f)
                        )
                        FeaturedCreditCard(
                            title = "Android Studio",
                            subtitle = "Official Android IDE",
                            role = "Development, Debugging & Device Deployment",
                            accent = Color(0xFF4ADE80),
                            logo = { AndroidStudioLogo(Modifier.size(42.dp)) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Powered-By Tool Logos Row
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "BUILT WITH",
                            color = AntiqueGold.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MiniToolBadge("Kotlin") { KotlinMiniLogo(Modifier.size(22.dp)) }
                            MiniToolBadge("Jetpack Compose") { ComposeMiniLogo(Modifier.size(22.dp)) }
                            MiniToolBadge("OpenGL ES 2.0") { OpenGlMiniLogo(Modifier.size(22.dp)) }
                            MiniToolBadge("Gradle") { GradleMiniLogo(Modifier.size(22.dp)) }
                        }
                    }
                }
            } else {
                // Act 2: Heartfelt "Thanks for playing" screen before returning to Home Screen
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(onClick = onFinishedReturnHome),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = RoyalSlate.copy(alpha = 0.92f),
                        modifier = Modifier
                            .widthIn(max = 520.dp)
                            .border(1.5.dp, AntiqueGold, RoundedCornerShape(24.dp))
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 36.dp, vertical = 26.dp)
                        ) {
                            Text(
                                text = "THANKS FOR PLAYING!",
                                color = WarmGoldBright,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 2.sp,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Shy King Chess and the entire tabletop kingdom salute you.\nReturning to the Home Screen...",
                                color = ParchmentCream.copy(alpha = 0.88f),
                                fontSize = 14.sp,
                                fontStyle = FontStyle.Italic,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "© 2026 Lucky Entertainment",
                                color = AntiqueGold,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = onFinishedReturnHome,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AntiqueGold,
                                    contentColor = RoyalObsidian
                                )
                            ) {
                                Text("Back to Home", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturedCreditCard(
    title: String,
    subtitle: String,
    role: String,
    accent: Color,
    logo: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = RoyalSlate.copy(alpha = 0.88f),
        modifier = modifier
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(RoyalObsidian)
                    .border(1.2.dp, accent.copy(alpha = 0.7f), CircleShape)
            ) {
                logo()
            }
            Text(
                text = title,
                color = WarmGoldBright,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = role,
                color = ParchmentCream.copy(alpha = 0.80f),
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                lineHeight = 14.sp
            )
        }
    }
}

@Composable
private fun MiniToolBadge(
    label: String,
    icon: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = RoyalSurface.copy(alpha = 0.90f),
        modifier = Modifier.border(1.dp, AntiqueGold.copy(alpha = 0.42f), RoundedCornerShape(14.dp))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            icon()
            Text(
                text = label,
                color = ParchmentCream,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

// =========================================================================
// Custom Vector Tool Logos for the Credits Screen
// =========================================================================

@Composable
private fun AntigravityGeminiLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.42f
        val star = Path().apply {
            moveTo(cx, cy - r)
            quadraticTo(cx, cy, cx + r, cy)
            quadraticTo(cx, cy, cx, cy + r)
            quadraticTo(cx, cy, cx - r, cy)
            quadraticTo(cx, cy, cx, cy - r)
            close()
        }
        drawPath(
            path = star,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF4285F4), Color(0xFF9B72CB), Color(0xFF5CE1E6))
            )
        )
        // Small orbiting sparkle for Antigravity
        drawCircle(
            color = Color(0xFFE0F2FE),
            radius = size.minDimension * 0.08f,
            center = Offset(cx + r * 0.65f, cy - r * 0.65f)
        )
    }
}

@Composable
private fun SunoAiLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.36f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFE082), Color(0xFFFF7043), Color(0xFFAD1457)),
                center = Offset(cx, cy),
                radius = r * 1.2f
            ),
            radius = r,
            center = Offset(cx, cy)
        )
        // Stylized audio equalizer bars inside the Suno disc
        val barX = listOf(-0.20f, -0.07f, 0.07f, 0.20f)
        val barH = listOf(0.18f, 0.34f, 0.26f, 0.16f)
        for (i in barX.indices) {
            val x = cx + size.width * barX[i]
            val h = size.height * barH[i]
            drawLine(
                color = Color.White,
                start = Offset(x, cy - h * 0.5f),
                end = Offset(x, cy + h * 0.5f),
                strokeWidth = 3.2f,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun AndroidStudioLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        // Studio drafting compass "A" over Android green arc
        drawArc(
            color = Color(0xFF3DDC84),
            startAngle = 15f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(size.width * 0.16f, size.height * 0.22f),
            size = Size(size.width * 0.68f, size.height * 0.62f),
            style = Stroke(width = 4.5f, cap = StrokeCap.Round)
        )
        // Compass legs
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(cx, size.height * 0.14f),
            end = Offset(size.width * 0.26f, size.height * 0.84f),
            strokeWidth = 5.0f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(cx, size.height * 0.14f),
            end = Offset(size.width * 0.74f, size.height * 0.84f),
            strokeWidth = 5.0f,
            cap = StrokeCap.Round
        )
        // Compass hinge circle
        drawCircle(
            color = Color.White,
            radius = size.minDimension * 0.09f,
            center = Offset(cx, size.height * 0.22f)
        )
    }
}

@Composable
private fun KotlinMiniLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.12f, h * 0.12f)
            lineTo(w * 0.88f, h * 0.12f)
            lineTo(w * 0.50f, h * 0.50f)
            lineTo(w * 0.88f, h * 0.88f)
            lineTo(w * 0.12f, h * 0.88f)
            close()
        }
        drawPath(
            path = path,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF7F52FF), Color(0xFFC711E1), Color(0xFFE44857))
            )
        )
    }
}

@Composable
private fun ComposeMiniLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.40f
        val diamond = Path().apply {
            moveTo(cx, cy - r)
            lineTo(cx + r, cy)
            lineTo(cx, cy + r)
            lineTo(cx - r, cy)
            close()
        }
        drawPath(diamond, Color(0xFF4285F4))
        drawCircle(Color(0xFF3DDC84), radius = r * 0.42f, center = Offset(cx, cy))
    }
}

@Composable
private fun OpenGlMiniLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = Color(0xFF38BDF8),
            topLeft = Offset(w * 0.14f, h * 0.24f),
            size = Size(w * 0.52f, h * 0.52f),
            cornerRadius = CornerRadius(3f, 3f),
            style = Stroke(width = 2.4f)
        )
        drawRoundRect(
            color = Color(0xFF93C5FD),
            topLeft = Offset(w * 0.34f, h * 0.14f),
            size = Size(w * 0.52f, h * 0.52f),
            cornerRadius = CornerRadius(3f, 3f),
            style = Stroke(width = 2.4f)
        )
    }
}

@Composable
private fun GradleMiniLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        drawCircle(
            color = Color(0xFF02C39A),
            radius = size.minDimension * 0.36f,
            center = Offset(cx, cy),
            style = Stroke(width = 3.2f)
        )
        drawCircle(
            color = Color(0xFF02C39A),
            radius = size.minDimension * 0.14f,
            center = Offset(cx, cy)
        )
    }
}
