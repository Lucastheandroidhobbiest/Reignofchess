package com.lucastestlab.reignofchess.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucastestlab.reignofchess.engine.ChessBoardState
import com.lucastestlab.reignofchess.engine.ChessMove
import com.lucastestlab.reignofchess.engine.ChessPiece
import com.lucastestlab.reignofchess.engine.GameStatus
import com.lucastestlab.reignofchess.engine.PieceColor
import com.lucastestlab.reignofchess.engine.PieceType
import com.lucastestlab.reignofchess.engine.Square
import com.lucastestlab.reignofchess.ui.theme.AntiqueGold
import com.lucastestlab.reignofchess.ui.theme.BoardBorderWood
import com.lucastestlab.reignofchess.ui.theme.BoardDarkSquare
import com.lucastestlab.reignofchess.ui.theme.BoardLightSquare
import com.lucastestlab.reignofchess.ui.theme.CrimsonAccent
import com.lucastestlab.reignofchess.ui.theme.EmeraldGlow
import com.lucastestlab.reignofchess.ui.theme.ParchmentCream
import com.lucastestlab.reignofchess.ui.theme.ParchmentText
import com.lucastestlab.reignofchess.ui.theme.RoyalSlate

/**
 * Classic 2D Chess view:
 * - Features shy King Chess's royal portrait & speech bubble announcing "[piecename and placement] to [new placement]"
 * - Crisp, completely classic 2D Staunton chess pieces on a clean tournament board.
 */
@Composable
fun Chess2DView(
    boardState: ChessBoardState,
    selectedSquare: Square?,
    legalTargets: Set<Square>,
    stagedMove: ChessMove?,
    kingCommandHeadline: String,
    kingSubtitle: String,
    onSquareTapped: (Square) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        val isWideLandscape = maxWidth > maxHeight + 80.dp

        if (isWideLandscape) {
            val boardSide = minOf(maxHeight, maxWidth * 0.58f)
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally)
            ) {
                Classic2DBoardGrid(
                    boardState = boardState,
                    selectedSquare = selectedSquare,
                    legalTargets = legalTargets,
                    stagedMove = stagedMove,
                    onSquareTapped = onSquareTapped,
                    modifier = Modifier.size(boardSide)
                )

                KingChessSpeechBubble(
                    headline = kingCommandHeadline,
                    subtitle = kingSubtitle,
                    modifier = Modifier
                        .widthIn(min = 220.dp, max = 380.dp)
                        .weight(1f, fill = false)
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KingChessSpeechBubble(
                    headline = kingCommandHeadline,
                    subtitle = kingSubtitle,
                    modifier = Modifier.fillMaxWidth()
                )

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val boardSide = minOf(maxWidth, maxHeight)
                    Classic2DBoardGrid(
                        boardState = boardState,
                        selectedSquare = selectedSquare,
                        legalTargets = legalTargets,
                        stagedMove = stagedMove,
                        onSquareTapped = onSquareTapped,
                        modifier = Modifier.size(boardSide)
                    )
                }
            }
        }
    }
}

@Composable
private fun Classic2DBoardGrid(
    boardState: ChessBoardState,
    selectedSquare: Square?,
    legalTargets: Set<Square>,
    stagedMove: ChessMove?,
    onSquareTapped: (Square) -> Unit,
    modifier: Modifier = Modifier
) {
    val checkedKingSq = if (boardState.status == GameStatus.CHECK ||
        boardState.status == GameStatus.CHECKMATE_WHITE_WINS ||
        boardState.status == GameStatus.CHECKMATE_BLACK_WINS
    ) {
        boardState.findKing(boardState.activeTurn)
    } else null

    val infiniteTransition = rememberInfiniteTransition(label = "litSquarePulse")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowAlpha"
    )

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(BoardBorderWood)
            .border(2.dp, AntiqueGold.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .padding(6.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            for (row in 0..7) {
                Row(modifier = Modifier.weight(1f)) {
                    for (col in 0..7) {
                        val sq = Square(row, col)
                        val isLight = (row + col) % 2 == 0
                        val piece = boardState.pieceAt(sq)
                        val isSelected = sq == selectedSquare
                        val isLegalTarget = sq in legalTargets
                        val isStagedDest = sq == stagedMove?.to
                        val isLastMove = sq == boardState.lastMove?.move?.from || sq == boardState.lastMove?.move?.to
                        val isCheckedKing = sq == checkedKingSq

                        val squareColor = when {
                            isStagedDest -> EmeraldGlow.copy(alpha = glowAlpha)
                            isCheckedKing -> CrimsonAccent.copy(alpha = 0.78f)
                            isSelected -> AntiqueGold.copy(alpha = 0.85f)
                            isLastMove -> if (isLight) Color(0xFFE7DA8A) else Color(0xFFB39848)
                            else -> if (isLight) BoardLightSquare else BoardDarkSquare
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(squareColor)
                                .clickable { onSquareTapped(sq) },
                            contentAlignment = Alignment.Center
                        ) {
                            // File & Rank edge coordinates
                            if (col == 0) {
                                Text(
                                    text = "${8 - row}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isLight) BoardDarkSquare else BoardLightSquare,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(start = 2.dp, top = 1.dp)
                                )
                            }
                            if (row == 7) {
                                Text(
                                    text = "${'a' + col}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isLight) BoardDarkSquare else BoardLightSquare,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 2.dp, bottom = 1.dp)
                                )
                            }

                            // Classic normal 2D chess piece
                            if (piece != null) {
                                Classic2DChessPiece(
                                    piece = piece,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(3.dp)
                                )
                            }

                            // Legal move dot / capture ring
                            if (isLegalTarget && !isStagedDest) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    if (piece != null) {
                                        drawCircle(
                                            color = CrimsonAccent.copy(alpha = 0.72f),
                                            radius = size.minDimension * 0.44f,
                                            style = Stroke(width = size.minDimension * 0.10f)
                                        )
                                    } else {
                                        drawCircle(
                                            color = Color(0xFF1F6E8C).copy(alpha = 0.65f),
                                            radius = size.minDimension * 0.17f
                                        )
                                    }
                                }
                            }

                            // Highlighted border on the staged illuminated square
                            if (isStagedDest) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .border(2.5.dp, Color.White)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KingChessSpeechBubble(
    headline: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Shy King Chess Portrait Medallion
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(RoyalSlate)
                .border(2.dp, AntiqueGold, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            ShyKingAvatar(modifier = Modifier.size(44.dp))
        }

        Spacer(modifier = Modifier.width(10.dp))

        // Royal Parchment Speech Bubble
        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(
                topStart = 4.dp,
                topEnd = 16.dp,
                bottomEnd = 16.dp,
                bottomStart = 16.dp
            ),
            color = ParchmentCream,
            shadowElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .border(
                        width = 1.5.dp,
                        color = AntiqueGold,
                        shape = RoundedCornerShape(
                            topStart = 4.dp,
                            topEnd = 16.dp,
                            bottomEnd = 16.dp,
                            bottomStart = 16.dp
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "King Chess:",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF7B5624)
                )
                Text(
                    text = "\"$headline\"",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = ParchmentText
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontStyle = FontStyle.Italic,
                    color = Color(0xFF5A4735),
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun ShyKingAvatar(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Royal robe shoulders
        drawOval(
            color = Color(0xFF9C2929),
            topLeft = Offset(w * 0.14f, h * 0.68f),
            size = Size(w * 0.72f, h * 0.42f)
        )
        // Ivory head
        drawCircle(
            color = Color(0xFFF6EBD4),
            radius = w * 0.27f,
            center = Offset(w * 0.50f, h * 0.54f)
        )
        // Shy rosy blush cheeks
        drawCircle(
            color = Color(0xFFE88B8B).copy(alpha = 0.65f),
            radius = w * 0.065f,
            center = Offset(w * 0.34f, h * 0.58f)
        )
        drawCircle(
            color = Color(0xFFE88B8B).copy(alpha = 0.65f),
            radius = w * 0.065f,
            center = Offset(w * 0.66f, h * 0.58f)
        )
        // Bashful gentle eyes looking slightly sideways
        drawCircle(
            color = Color(0xFF2B2118),
            radius = w * 0.036f,
            center = Offset(w * 0.43f, h * 0.52f)
        )
        drawCircle(
            color = Color(0xFF2B2118),
            radius = w * 0.036f,
            center = Offset(w * 0.60f, h * 0.52f)
        )
        // Tiny shy smile
        drawLine(
            color = Color(0xFF2B2118),
            start = Offset(w * 0.46f, h * 0.63f),
            end = Offset(w * 0.55f, h * 0.62f),
            strokeWidth = w * 0.03f,
            cap = StrokeCap.Round
        )
        // Golden royal crown
        val crown = Path().apply {
            moveTo(w * 0.25f, h * 0.36f)
            lineTo(w * 0.29f, h * 0.15f)
            lineTo(w * 0.42f, h * 0.27f)
            lineTo(w * 0.50f, h * 0.10f)
            lineTo(w * 0.58f, h * 0.27f)
            lineTo(w * 0.71f, h * 0.15f)
            lineTo(w * 0.75f, h * 0.36f)
            close()
        }
        drawPath(crown, color = AntiqueGold, style = Fill)
        drawPath(crown, color = Color(0xFF6B4E15), style = Stroke(width = 1.6f))
    }
}

/**
 * Draws clean, unmistakable classic 2D Staunton chess piece silhouettes so 2D mode looks
 * just like a normal timeless chessboard on every Android device.
 */
@Composable
fun Classic2DChessPiece(
    piece: ChessPiece,
    modifier: Modifier = Modifier
) {
    val fillColor = if (piece.color == PieceColor.WHITE) Color(0xFFFAF6EC) else Color(0xFF212127)
    val strokeColor = if (piece.color == PieceColor.WHITE) Color(0xFF231F20) else Color(0xFFDCD5C4)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(
            width = (w * 0.055f).coerceAtLeast(1.6f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )

        when (piece.type) {
            PieceType.PAWN -> drawPawn2D(w, h, fillColor, strokeColor, stroke)
            PieceType.ROOK -> drawRook2D(w, h, fillColor, strokeColor, stroke)
            PieceType.KNIGHT -> drawKnight2D(w, h, fillColor, strokeColor, stroke)
            PieceType.BISHOP -> drawBishop2D(w, h, fillColor, strokeColor, stroke)
            PieceType.QUEEN -> drawQueen2D(w, h, fillColor, strokeColor, stroke)
            PieceType.KING -> drawKing2D(w, h, fillColor, strokeColor, stroke)
        }
    }
}

private fun DrawScope.drawPawn2D(w: Float, h: Float, fill: Color, strokeColor: Color, stroke: Stroke) {
    val body = Path().apply {
        moveTo(w * 0.24f, h * 0.88f)
        lineTo(w * 0.76f, h * 0.88f)
        lineTo(w * 0.72f, h * 0.78f)
        lineTo(w * 0.61f, h * 0.72f)
        lineTo(w * 0.56f, h * 0.46f)
        lineTo(w * 0.44f, h * 0.46f)
        lineTo(w * 0.39f, h * 0.72f)
        lineTo(w * 0.28f, h * 0.78f)
        close()
    }
    drawPath(body, fill, style = Fill)
    drawPath(body, strokeColor, style = stroke)

    drawRoundRect(
        color = fill,
        topLeft = Offset(w * 0.35f, h * 0.42f),
        size = Size(w * 0.30f, h * 0.08f),
        cornerRadius = CornerRadius(4f, 4f)
    )
    drawRoundRect(
        color = strokeColor,
        topLeft = Offset(w * 0.35f, h * 0.42f),
        size = Size(w * 0.30f, h * 0.08f),
        cornerRadius = CornerRadius(4f, 4f),
        style = stroke
    )

    drawCircle(fill, radius = w * 0.17f, center = Offset(w * 0.50f, h * 0.29f))
    drawCircle(strokeColor, radius = w * 0.17f, center = Offset(w * 0.50f, h * 0.29f), style = stroke)
}

private fun DrawScope.drawRook2D(w: Float, h: Float, fill: Color, strokeColor: Color, stroke: Stroke) {
    val path = Path().apply {
        moveTo(w * 0.20f, h * 0.88f)
        lineTo(w * 0.80f, h * 0.88f)
        lineTo(w * 0.76f, h * 0.77f)
        lineTo(w * 0.67f, h * 0.73f)
        lineTo(w * 0.66f, h * 0.38f)
        lineTo(w * 0.76f, h * 0.32f)
        lineTo(w * 0.76f, h * 0.16f)
        lineTo(w * 0.64f, h * 0.16f)
        lineTo(w * 0.64f, h * 0.24f)
        lineTo(w * 0.56f, h * 0.24f)
        lineTo(w * 0.56f, h * 0.16f)
        lineTo(w * 0.44f, h * 0.16f)
        lineTo(w * 0.44f, h * 0.24f)
        lineTo(w * 0.36f, h * 0.24f)
        lineTo(w * 0.36f, h * 0.16f)
        lineTo(w * 0.24f, h * 0.16f)
        lineTo(w * 0.24f, h * 0.32f)
        lineTo(w * 0.34f, h * 0.38f)
        lineTo(w * 0.33f, h * 0.73f)
        lineTo(w * 0.24f, h * 0.77f)
        close()
    }
    drawPath(path, fill, style = Fill)
    drawPath(path, strokeColor, style = stroke)
    drawLine(strokeColor, Offset(w * 0.33f, h * 0.38f), Offset(w * 0.67f, h * 0.38f), stroke.width)
    drawLine(strokeColor, Offset(w * 0.28f, h * 0.76f), Offset(w * 0.72f, h * 0.76f), stroke.width)
}

private fun DrawScope.drawKnight2D(w: Float, h: Float, fill: Color, strokeColor: Color, stroke: Stroke) {
    val horse = Path().apply {
        moveTo(w * 0.20f, h * 0.88f)
        lineTo(w * 0.80f, h * 0.88f)
        lineTo(w * 0.76f, h * 0.76f)
        lineTo(w * 0.72f, h * 0.44f)
        cubicTo(w * 0.72f, h * 0.24f, w * 0.60f, h * 0.15f, w * 0.47f, h * 0.17f)
        lineTo(w * 0.42f, h * 0.10f)
        lineTo(w * 0.37f, h * 0.21f)
        lineTo(w * 0.21f, h * 0.39f)
        lineTo(w * 0.26f, h * 0.49f)
        lineTo(w * 0.43f, h * 0.45f)
        lineTo(w * 0.46f, h * 0.56f)
        lineTo(w * 0.28f, h * 0.76f)
        close()
    }
    drawPath(horse, fill, style = Fill)
    drawPath(horse, strokeColor, style = stroke)
    drawCircle(strokeColor, radius = w * 0.036f, center = Offset(w * 0.38f, h * 0.31f))
}

private fun DrawScope.drawBishop2D(w: Float, h: Float, fill: Color, strokeColor: Color, stroke: Stroke) {
    val body = Path().apply {
        moveTo(w * 0.21f, h * 0.88f)
        lineTo(w * 0.79f, h * 0.88f)
        lineTo(w * 0.73f, h * 0.77f)
        lineTo(w * 0.61f, h * 0.68f)
        cubicTo(w * 0.70f, h * 0.52f, w * 0.68f, h * 0.30f, w * 0.50f, h * 0.18f)
        cubicTo(w * 0.32f, h * 0.30f, w * 0.30f, h * 0.52f, w * 0.39f, h * 0.68f)
        lineTo(w * 0.27f, h * 0.77f)
        close()
    }
    drawPath(body, fill, style = Fill)
    drawPath(body, strokeColor, style = stroke)
    drawCircle(fill, radius = w * 0.065f, center = Offset(w * 0.50f, h * 0.13f))
    drawCircle(strokeColor, radius = w * 0.065f, center = Offset(w * 0.50f, h * 0.13f), style = stroke)
    // Classic bishop mitre slash
    drawLine(strokeColor, Offset(w * 0.44f, h * 0.42f), Offset(w * 0.58f, h * 0.32f), stroke.width)
    drawLine(strokeColor, Offset(w * 0.35f, h * 0.69f), Offset(w * 0.65f, h * 0.69f), stroke.width)
}

private fun DrawScope.drawQueen2D(w: Float, h: Float, fill: Color, strokeColor: Color, stroke: Stroke) {
    val crown = Path().apply {
        moveTo(w * 0.22f, h * 0.88f)
        lineTo(w * 0.78f, h * 0.88f)
        lineTo(w * 0.73f, h * 0.75f)
        lineTo(w * 0.84f, h * 0.30f)
        lineTo(w * 0.65f, h * 0.52f)
        lineTo(w * 0.65f, h * 0.22f)
        lineTo(w * 0.50f, h * 0.48f)
        lineTo(w * 0.50f, h * 0.18f)
        lineTo(w * 0.35f, h * 0.48f)
        lineTo(w * 0.35f, h * 0.22f)
        lineTo(w * 0.35f, h * 0.52f)
        lineTo(w * 0.16f, h * 0.30f)
        lineTo(w * 0.27f, h * 0.75f)
        close()
    }
    drawPath(crown, fill, style = Fill)
    drawPath(crown, strokeColor, style = stroke)

    val tips = listOf(
        Offset(w * 0.16f, h * 0.27f),
        Offset(w * 0.35f, h * 0.19f),
        Offset(w * 0.50f, h * 0.15f),
        Offset(w * 0.65f, h * 0.19f),
        Offset(w * 0.84f, h * 0.27f)
    )
    for (pt in tips) {
        drawCircle(fill, radius = w * 0.048f, center = pt)
        drawCircle(strokeColor, radius = w * 0.048f, center = pt, style = stroke)
    }
    drawLine(strokeColor, Offset(w * 0.26f, h * 0.76f), Offset(w * 0.74f, h * 0.76f), stroke.width)
}

private fun DrawScope.drawKing2D(w: Float, h: Float, fill: Color, strokeColor: Color, stroke: Stroke) {
    // Royal cross on top
    drawLine(strokeColor, Offset(w * 0.50f, h * 0.09f), Offset(w * 0.50f, h * 0.28f), stroke.width * 1.25f, StrokeCap.Round)
    drawLine(strokeColor, Offset(w * 0.41f, h * 0.16f), Offset(w * 0.59f, h * 0.16f), stroke.width * 1.25f, StrokeCap.Round)

    val body = Path().apply {
        moveTo(w * 0.22f, h * 0.88f)
        lineTo(w * 0.78f, h * 0.88f)
        lineTo(w * 0.73f, h * 0.75f)
        cubicTo(w * 0.86f, h * 0.52f, w * 0.78f, h * 0.30f, w * 0.56f, h * 0.34f)
        lineTo(w * 0.50f, h * 0.27f)
        lineTo(w * 0.44f, h * 0.34f)
        cubicTo(w * 0.22f, h * 0.30f, w * 0.14f, h * 0.52f, w * 0.27f, h * 0.75f)
        close()
    }
    drawPath(body, fill, style = Fill)
    drawPath(body, strokeColor, style = stroke)
    drawLine(strokeColor, Offset(w * 0.50f, h * 0.31f), Offset(w * 0.50f, h * 0.73f), stroke.width)
    drawLine(strokeColor, Offset(w * 0.26f, h * 0.75f), Offset(w * 0.74f, h * 0.75f), stroke.width)
}
