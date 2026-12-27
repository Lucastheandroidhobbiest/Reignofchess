package com.lucastestlab.reignofchess.gl3d

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lucastestlab.reignofchess.engine.Square
import kotlin.math.hypot

/**
 * Custom GLSurfaceView supporting:
 * - Single tap -> 3D raycast square picking
 * - One-finger drag -> smooth 360° camera orbit & tilt around the board
 * - Two-finger pinch -> zoom in/out
 */
@SuppressLint("ViewConstructor")
class ChessGLSurfaceView(
    context: Context,
    val renderer: Chess3DRenderer,
    private var onSquareTapped: (Square) -> Unit
) : GLSurfaceView(context) {

    var isInteractive: Boolean = true

    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var moved = false
    private var isScaling = false

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                isScaling = true
                moved = true
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                renderer.zoomBy(detector.scaleFactor)
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                isScaling = false
            }
        }
    )

    init {
        setEGLContextClientVersion(2)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun updateTapCallback(callback: (Square) -> Unit) {
        onSquareTapped = callback
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isInteractive) return false
        scaleDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastX = event.x
                lastY = event.y
                moved = false
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                moved = true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!isScaling && event.pointerCount == 1) {
                    val dx = event.x - lastX
                    val dy = event.y - lastY
                    if (!moved && hypot(event.x - downX, event.y - downY) > 16f) {
                        moved = true
                    }
                    if (moved) {
                        renderer.orbitBy(
                            deltaYawDeg = -dx * 0.34f,
                            deltaPitchDeg = dy * 0.26f
                        )
                    }
                    lastX = event.x
                    lastY = event.y
                }
            }

            MotionEvent.ACTION_UP -> {
                if (!moved && !isScaling) {
                    if (renderer.isOpeningCeremonyActive) {
                        renderer.skipOpeningCeremony()
                    } else {
                        val picked = renderer.pickSquare(event.x, event.y)
                        if (picked != null) {
                            onSquareTapped(picked)
                        }
                    }
                }
            }
        }
        return true
    }
}

@Composable
fun Chess3DViewport(
    snapshot: Chess3DSnapshot,
    cameraResetNonce: Int,
    playTransitionNonce: Int = 0,
    openingCeremonyNonce: Int = 0,
    openingCeremonyFromSky: Boolean = true,
    playerColor: com.lucastestlab.reignofchess.engine.PieceColor = com.lucastestlab.reignofchess.engine.PieceColor.WHITE,
    interactive: Boolean = true,
    onSquareTapped: (Square) -> Unit,
    onOpeningCeremonyFinished: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val renderer = remember { Chess3DRenderer() }
    val latestOnTap = rememberUpdatedState(onSquareTapped)
    val latestOnCeremonyDone = rememberUpdatedState(onOpeningCeremonyFinished)
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(renderer) {
        renderer.onOpeningCeremonyComplete = {
            mainHandler.post { latestOnCeremonyDone.value() }
        }
    }

    LaunchedEffect(snapshot) {
        renderer.updateSnapshot(snapshot)
    }

    LaunchedEffect(cameraResetNonce) {
        if (cameraResetNonce > 0) {
            renderer.resetCamera(faceBlack = playerColor == com.lucastestlab.reignofchess.engine.PieceColor.BLACK)
        }
    }

    LaunchedEffect(playTransitionNonce) {
        if (playTransitionNonce > 0) {
            renderer.triggerPlayCameraTransition(faceBlack = playerColor == com.lucastestlab.reignofchess.engine.PieceColor.BLACK)
        }
    }

    LaunchedEffect(openingCeremonyNonce) {
        if (openingCeremonyNonce > 0) {
            renderer.triggerOpeningCeremony(
                fromSky = openingCeremonyFromSky,
                chosenColor = playerColor
            )
        }
    }

    val surfaceRef = remember { arrayOfNulls<ChessGLSurfaceView>(1) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> surfaceRef[0]?.onResume()
                Lifecycle.Event.ON_PAUSE -> surfaceRef[0]?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            ChessGLSurfaceView(
                context = context,
                renderer = renderer,
                onSquareTapped = { sq -> latestOnTap.value(sq) }
            ).also { view ->
                view.isInteractive = interactive
                surfaceRef[0] = view
                renderer.updateSnapshot(snapshot)
            }
        },
        update = { view ->
            view.isInteractive = interactive
            view.updateTapCallback { sq -> latestOnTap.value(sq) }
            renderer.updateSnapshot(snapshot)
        }
    )
}
