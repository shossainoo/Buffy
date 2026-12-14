package com.sonoho.buffy.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonoho.buffy.BuildConfig
import com.sonoho.buffy.R
import com.sonoho.buffy.audio.BuffyVoice
import com.sonoho.buffy.audio.VoiceMode
import com.sonoho.buffy.audio.VoiceState
import com.sonoho.buffy.sim.BuffyEngine
import com.sonoho.buffy.sim.Constants
import com.sonoho.buffy.ui.theme.ChildButtonTone
import com.sonoho.buffy.ui.theme.LocalBuffyPalette
import com.sonoho.buffy.ui.theme.ThemeMode
import com.sonoho.buffy.ui.theme.childDockButtonColors
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun BuffyScreen(
    engine: BuffyEngine,
    voice: BuffyVoice,
    bubbleText: String,
    isAsleep: Boolean,
    footballActive: Boolean,
    dualActive: Boolean,
    muted: Boolean,
    gyroOn: Boolean,
    buffyPx: Int,
    ballPct: Int,
    voiceMode: VoiceMode,
    themeMode: ThemeMode,
    isLandscapeConfig: Boolean,
    showRationaleDialog: Boolean,
    showSettingsDialog: Boolean,
    isActiveForeground: Boolean,
    onSizesChanged: (buffyPx: Int, ballPct: Int) -> Unit,
    onResetSizes: () -> Unit,
    onVoiceModeSelected: (VoiceMode) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onToggleMute: () -> Unit,
    onGyroClick: () -> Unit,
    onDismissRationale: () -> Unit,
    onConfirmRationale: () -> Unit,
    onDismissAppSettings: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    val palette = LocalBuffyPalette.current
    val voiceState by voice.state.collectAsState()
    var settingsOpen by remember { mutableStateOf(false) }
    val frameTickState = remember { mutableLongStateOf(0L) }
    val metrics = remember { StageMetrics() }

    BackHandler(enabled = settingsOpen) {
        settingsOpen = false
    }

    // Single 60fps game loop driven by Choreographer (withFrameNanos) while foregrounded
    LaunchedEffect(isActiveForeground) {
        if (!isActiveForeground) return@LaunchedEffect
        var lastNs = withFrameNanos { it }
        engine.initClock(lastNs / 1_000_000_000.0)
        while (true) {
            withFrameNanos { nowNs ->
                val dt = ((nowNs - lastNs) / 1_000_000_000.0).toFloat()
                lastNs = nowNs
                val nowSec = nowNs / 1_000_000_000.0
                engine.step(dt, nowSec, nowNs / 1_000_000.0)
                frameTickState.longValue++
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .safeDrawingPadding()
    ) {
        val isCompactWidth = maxWidth <= 380.dp
        val stageMaxHeight = maxHeight
        val isLandscape = maxWidth > stageMaxHeight || isLandscapeConfig
        val isCompactLandscape = isLandscape && stageMaxHeight <= 540.dp
        val maxContentWidth = if (isLandscape) 640.dp else 460.dp
        val stagePadH = if (isCompactWidth) 12.dp else if (isCompactLandscape) 14.dp else 16.dp
        val stagePadTop = if (isCompactWidth) 10.dp else if (isCompactLandscape) 6.dp else 14.dp
        val stagePadBot = if (isCompactWidth) 14.dp else if (isCompactLandscape) 10.dp else 18.dp
        val verticalGap = if (isCompactLandscape) 4.dp else 10.dp
        val density = LocalDensity.current
        val marginPx = with(density) { 10.dp.toPx() }
        val bottomClearPx = with(density) { 4.dp.toPx() }
        val buffySizePx = with(density) { buffyPx.dp.toPx() }

        LaunchedEffect(buffyPx, metrics.canvasWidthPx, metrics.canvasHeightPx) {
            if (metrics.canvasWidthPx > 0f && metrics.canvasHeightPx > 0f) {
                engine.bounds = metrics.update(
                    metrics.canvasWidthPx,
                    metrics.canvasHeightPx,
                    buffySizePx,
                    marginPx
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = stagePadH, end = stagePadH, top = stagePadTop, bottom = stagePadBot),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(verticalGap)
        ) {
            // Top Utility Bar
            Box(
                modifier = Modifier
                    .widthIn(max = maxContentWidth)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Brand pill with live/sleep status dot
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.surface,
                        border = BorderStroke(1.dp, palette.line),
                        shadowElevation = 2.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            val dotColor by animateColorAsState(
                                targetValue = if (isAsleep) palette.muted.copy(alpha = 0.6f) else palette.body,
                                animationSpec = tween(300),
                                label = "statusDotColor"
                            )
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Text(
                                text = stringResource(R.string.brand_name),
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.ink
                            )
                        }
                    }

                    // Top utility buttons
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TopIconButton(
                            contentDescription = stringResource(R.string.cd_settings),
                            activeBorder = false,
                            onClick = {
                                engine.touchActivity()
                                settingsOpen = !settingsOpen
                            }
                        ) {
                            SettingsCogIcon(color = palette.ink)
                        }

                        TopIconButton(
                            contentDescription = stringResource(R.string.cd_gyro),
                            activeBorder = gyroOn,
                            onClick = {
                                engine.touchActivity()
                                onGyroClick()
                            }
                        ) {
                            GyroIcon(color = if (gyroOn) palette.body else palette.ink)
                        }

                        TopIconButton(
                            contentDescription = stringResource(if (muted) R.string.cd_sound_off else R.string.cd_sound_on),
                            activeBorder = false,
                            onClick = onToggleMute
                        ) {
                            Text(
                                text = stringResource(if (muted) R.string.icon_sound_off else R.string.icon_sound_on),
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }

            // Center Stage: Full-width Buffy + Football Canvas + Centered Speech Bubble
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 4.dp else 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .onSizeChanged { sz ->
                            if (sz.width > 0 && sz.height > 0) {
                                val h = max(1f, sz.height.toFloat() - bottomClearPx)
                                engine.bounds = metrics.update(
                                    sz.width.toFloat(),
                                    h,
                                    buffySizePx,
                                    marginPx
                                )
                            }
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val downMs = System.nanoTime() / 1_000_000.0
                                settingsOpen = false

                                val svgX = metrics.screenToSvgX(down.position.x)
                                val svgY = metrics.screenToSvgY(down.position.y)

                                // Update pointer look
                                if (metrics.wrapSizePx > 0f) {
                                    val centerX = metrics.wrapLeftPx + metrics.wrapSizePx * 0.5f
                                    val centerY = metrics.wrapTopPx + metrics.wrapSizePx * 0.55f
                                    engine.onPointerLook(
                                        (down.position.x - centerX) / metrics.wrapSizePx,
                                        (down.position.y - centerY) / metrics.wrapSizePx
                                    )
                                }

                                val ballHitRadius = min(
                                    72f,
                                    max(46f * max(1f, engine.ballScale), 18f / max(0.2f, metrics.scale))
                                )
                                val hitBall = engine.ball.active &&
                                    hypot(svgX - engine.ball.x, svgY - engine.ball.y) <= ballHitRadius

                                if (hitBall) {
                                    engine.onBallPointerDown(down.id.value, svgX, svgY, downMs)
                                    down.consume()
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        val nowMs = System.nanoTime() / 1_000_000.0
                                        if (change.pressed) {
                                            val mx = metrics.screenToSvgX(change.position.x)
                                            val my = metrics.screenToSvgY(change.position.y)
                                            engine.onBallPointerMove(down.id.value, mx, my, nowMs)
                                            change.consume()
                                        } else {
                                            engine.onBallPointerUp(down.id.value, nowMs)
                                            change.consume()
                                            break
                                        }
                                    }
                                } else {
                                    val hitBuffy2 = engine.b2.active &&
                                        svgX in (40f + engine.b2.x)..(200f + engine.b2.x) &&
                                        svgY in (45f + engine.b2.y)..(226f + engine.b2.y)

                                    val hitWrapOrBuffy1 = (svgX in -10f..250f && svgY in -10f..250f) ||
                                        (svgX in (36f + engine.bxBuffy)..(204f + engine.bxBuffy) &&
                                            svgY in (48f + engine.y)..(226f + engine.y))

                                    if (hitBuffy2) {
                                        engine.tapBuffy2()
                                    } else if (hitWrapOrBuffy1) {
                                        engine.tapBuffy()
                                    } else {
                                        engine.touchActivity()
                                    }

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (event.type == PointerEventType.Move && metrics.wrapSizePx > 0f) {
                                            val centerX = metrics.wrapLeftPx + metrics.wrapSizePx * 0.5f
                                            val centerY = metrics.wrapTopPx + metrics.wrapSizePx * 0.55f
                                            engine.onPointerLook(
                                                (change.position.x - centerX) / metrics.wrapSizePx,
                                                (change.position.y - centerY) / metrics.wrapSizePx
                                            )
                                        }
                                        if (!change.pressed) break
                                    }
                                }
                            }
                        }
                ) {
                    BuffyCanvas(
                        engine = engine,
                        frameTickProvider = { frameTickState.longValue },
                        buffyPx = buffyPx,
                        metrics = metrics
                    )
                }

                // Speech Bubble (#bub)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.line),
                    shadowElevation = 2.dp,
                    modifier = Modifier.widthIn(max = 340.dp)
                ) {
                    Text(
                        text = bubbleText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.ink,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(
                            horizontal = if (isCompactWidth || isCompactLandscape) 12.dp else 16.dp,
                            vertical = if (isCompactWidth || isCompactLandscape) 6.dp else 8.dp
                        )
                    )
                }
            }

            // Bottom Action Dock (.btns)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, palette.line),
                shadowElevation = 3.dp,
                modifier = Modifier.widthIn(max = maxContentWidth)
            ) {
                FlowRow(
                    modifier = Modifier.padding(if (isCompactLandscape) 4.dp else 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 4.dp else 5.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DockButton(
                        label = stringResource(R.string.btn_jump),
                        tone = ChildButtonTone.RED,
                        pressed = false,
                        compactWidth = isCompactWidth,
                        compactLandscape = isCompactLandscape,
                        onClick = { engine.act("jump", true) }
                    )
                    DockButton(
                        label = stringResource(R.string.btn_dance),
                        tone = ChildButtonTone.GREEN,
                        pressed = false,
                        compactWidth = isCompactWidth,
                        compactLandscape = isCompactLandscape,
                        onClick = { engine.act("dance", true) }
                    )
                    DockButton(
                        label = stringResource(R.string.btn_wave),
                        tone = ChildButtonTone.BLUE,
                        pressed = false,
                        compactWidth = isCompactWidth,
                        compactLandscape = isCompactLandscape,
                        onClick = { engine.act("wave", true) }
                    )
                    DockButton(
                        label = stringResource(R.string.btn_sleep),
                        tone = ChildButtonTone.YELLOW,
                        pressed = isAsleep,
                        compactWidth = isCompactWidth,
                        compactLandscape = isCompactLandscape,
                        onClick = { engine.act("sleep", true) }
                    )
                    DockButton(
                        label = stringResource(R.string.btn_football),
                        tone = ChildButtonTone.GREEN,
                        pressed = footballActive,
                        compactWidth = isCompactWidth,
                        compactLandscape = isCompactLandscape,
                        onClick = { engine.toggleFootball() },
                        leadingIcon = { iconColor ->
                            FootballIcon(color = iconColor, sizeDp = if (isCompactWidth) 15 else 17)
                        }
                    )
                    if (footballActive) {
                        DockButton(
                            label = stringResource(R.string.btn_dual),
                            tone = ChildButtonTone.YELLOW,
                            pressed = dualActive,
                            compactWidth = isCompactWidth,
                            compactLandscape = isCompactLandscape,
                            onClick = { engine.toggleDual() }
                        )
                    } else {
                        AudioDockButton(
                            voiceState = voiceState,
                            audioLevelProvider = {
                                when (voiceState) {
                                    VoiceState.LISTENING -> voice.micLevel
                                    VoiceState.SPEAKING -> voice.voiceAmp
                                    VoiceState.IDLE -> 0f
                                }
                            },
                            frameTickProvider = { frameTickState.longValue },
                            compactWidth = isCompactWidth,
                            compactLandscape = isCompactLandscape,
                            onClick = { voice.onAudioButtonClick() },
                            onDebugLongClick = if (BuildConfig.DEBUG) {
                                { voice.onDebugSelfTest() }
                            } else null
                        )
                    }
                }
            }
        }

        // Settings Popover Overlay (#setPop) with outside-tap scrim
        if (settingsOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = true).consume()
                            settingsOpen = false
                        }
                    }
            )
            Box(
                modifier = Modifier
                    .widthIn(max = maxContentWidth)
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(top = stagePadTop + 46.dp, end = stagePadH),
                contentAlignment = Alignment.TopEnd
            ) {
                SettingsPopover(
                    buffyPx = buffyPx,
                    ballPct = ballPct,
                    voiceMode = voiceMode,
                    themeMode = themeMode,
                    maxPopoverHeight = (stageMaxHeight - stagePadTop - 60.dp).coerceAtLeast(180.dp),
                    onSizesChanged = { b, p ->
                        engine.touchActivity()
                        onSizesChanged(b, p)
                    },
                    onReset = {
                        engine.touchActivity()
                        onResetSizes()
                    },
                    onVoiceModeSelected = { mode ->
                        engine.touchActivity()
                        onVoiceModeSelected(mode)
                    },
                    onThemeModeSelected = { mode ->
                        engine.touchActivity()
                        onThemeModeSelected(mode)
                    }
                )
            }
        }
    }

    if (showRationaleDialog) {
        AlertDialog(
            onDismissRequest = onDismissRationale,
            title = { Text(stringResource(R.string.perm_mic_rationale_title)) },
            text = { Text(stringResource(R.string.perm_mic_rationale_body)) },
            confirmButton = {
                TextButton(onClick = onConfirmRationale) {
                    Text(stringResource(R.string.perm_mic_allow))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissRationale) {
                    Text(stringResource(R.string.perm_mic_cancel))
                }
            }
        )
    }

    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = onDismissAppSettings,
            title = { Text(stringResource(R.string.perm_mic_settings_title)) },
            text = { Text(stringResource(R.string.perm_mic_settings_body)) },
            confirmButton = {
                TextButton(onClick = onOpenAppSettings) {
                    Text(stringResource(R.string.perm_mic_open_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissAppSettings) {
                    Text(stringResource(R.string.perm_mic_cancel))
                }
            }
        )
    }
}

@Composable
private fun TopIconButton(
    contentDescription: String,
    activeBorder: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val palette = LocalBuffyPalette.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = palette.surface,
        border = BorderStroke(1.dp, if (activeBorder) palette.body else palette.line),
        shadowElevation = 2.dp,
        modifier = Modifier
            .size(38.dp)
            .semantics { this.contentDescription = contentDescription }
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
private fun DockButton(
    label: String,
    tone: ChildButtonTone,
    pressed: Boolean,
    compactWidth: Boolean,
    compactLandscape: Boolean,
    onClick: () -> Unit,
    leadingIcon: (@Composable (Color) -> Unit)? = null
) {
    val palette = LocalBuffyPalette.current
    val toneColors = childDockButtonColors(tone, palette.isDark)
    val bgColor = if (pressed) toneColors.activeBg else toneColors.bg
    val contentColor = if (pressed) toneColors.activeContent else toneColors.content
    val borderColor = if (pressed) toneColors.activeBorder else toneColors.border
    val minHeight = if (compactLandscape) 32.dp else if (compactWidth) 34.dp else 38.dp
    val padH = if (compactWidth) 10.dp else if (compactLandscape) 12.dp else 14.dp
    val padV = if (compactLandscape) 6.dp else if (compactWidth) 7.dp else 8.dp
    val fontSize = if (compactWidth || compactLandscape) 12.sp else 13.sp

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(1.5.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = padH, vertical = padV)
                .height(minHeight - padV * 2),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compactWidth) 4.dp else 6.dp)
        ) {
            if (leadingIcon != null) {
                leadingIcon(contentColor)
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = fontSize),
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AudioDockButton(
    voiceState: VoiceState,
    audioLevelProvider: () -> Float,
    frameTickProvider: () -> Long,
    compactWidth: Boolean,
    compactLandscape: Boolean,
    onClick: () -> Unit,
    onDebugLongClick: (() -> Unit)?
) {
    val palette = LocalBuffyPalette.current
    val isListening = voiceState == VoiceState.LISTENING
    val isSpeaking = voiceState == VoiceState.SPEAKING

    val activeTone = when {
        isListening -> ChildButtonTone.RED
        isSpeaking -> ChildButtonTone.GREEN
        else -> ChildButtonTone.BLUE
    }
    val toneColors = childDockButtonColors(activeTone, palette.isDark)

    var pulseAlphaState: State<Float>? = null
    var pulseExpandState: State<Float>? = null
    if (isListening || isSpeaking) {
        val pulseTransition = rememberInfiniteTransition(label = "micPulse")
        pulseAlphaState = pulseTransition.animateFloat(
            initialValue = 0.55f,
            targetValue = 0.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(900),
                repeatMode = RepeatMode.Restart
            ),
            label = "micPulseAlpha"
        )
        pulseExpandState = pulseTransition.animateFloat(
            initialValue = 1.5f,
            targetValue = 7.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(900),
                repeatMode = RepeatMode.Restart
            ),
            label = "micPulseExpand"
        )
    }

    val bgColor = if (isListening || isSpeaking) toneColors.activeBg else toneColors.bg
    val contentColor = if (isListening || isSpeaking) toneColors.activeContent else toneColors.content
    val borderColor = if (isListening || isSpeaking) toneColors.activeBorder else toneColors.border

    val minHeight = if (compactLandscape) 32.dp else if (compactWidth) 34.dp else 38.dp
    val padH = if (compactWidth) 10.dp else if (compactLandscape) 12.dp else 14.dp
    val padV = if (compactLandscape) 6.dp else if (compactWidth) 7.dp else 8.dp
    val fontSize = if (compactWidth || compactLandscape) 12.sp else 13.sp
    val iconSize = if (compactWidth) 15 else 17

    Box(
        contentAlignment = Alignment.Center,
        modifier = if (isListening || isSpeaking) {
            val haloColor = toneColors.activeBg
            Modifier.drawBehind {
                // Observe frameTick inside DrawScope while active so halo tracks live mic/voice level at 60fps
                val unusedTick = frameTickProvider()
                if (unusedTick < 0L) return@drawBehind
                val level = audioLevelProvider().coerceIn(0f, 1f)
                val pulseAlpha = pulseAlphaState?.value ?: 0.25f
                val pulseExpand = pulseExpandState?.value ?: 2f
                val expandPx = (pulseExpand + level * 5f).dp.toPx()
                val strokePx = (2.2f + level * 2.2f).dp.toPx()
                val haloAlpha = (pulseAlpha + level * 0.4f).coerceIn(0.2f, 0.9f)
                val radiusPx = (12.dp.toPx() + expandPx * 0.5f)
                drawRoundRect(
                    color = haloColor.copy(alpha = haloAlpha),
                    topLeft = Offset(-expandPx, -expandPx),
                    size = Size(size.width + expandPx * 2f, size.height + expandPx * 2f),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = strokePx)
                )
            }
        } else {
            Modifier
        }
    ) {
        val shape = RoundedCornerShape(12.dp)
        val interactionSource = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .clip(shape)
                .background(bgColor)
                .border(1.5.dp, borderColor, shape)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                    onLongClick = onDebugLongClick
                )
                .padding(horizontal = padH, vertical = padV)
        ) {
            Row(
                modifier = Modifier.height(minHeight - padV * 2),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compactWidth) 4.dp else 6.dp)
            ) {
                MicIcon(color = contentColor, sizeDp = iconSize)
                Text(
                    text = stringResource(R.string.btn_audio),
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = fontSize),
                    color = contentColor,
                    maxLines = 1
                )
                if (isListening || isSpeaking) {
                    AnimatedLevelBars(
                        color = contentColor,
                        audioLevelProvider = audioLevelProvider,
                        frameTickProvider = frameTickProvider
                    )
                }
            }
        }
    }
}

@Composable
private fun AnimatedLevelBars(
    color: Color,
    audioLevelProvider: () -> Float,
    frameTickProvider: () -> Long
) {
    Canvas(modifier = Modifier.size(width = 14.dp, height = 14.dp)) {
        val tick = frameTickProvider()
        val level = audioLevelProvider().coerceIn(0f, 1f)
        val t = (tick % 10000L) * 0.14f
        val barW = size.width / 5f
        val gap = barW
        val baseActivity = 0.25f + level * 0.75f
        for (i in 0 until 3) {
            val wave = 0.55f + 0.45f * sin(t + i * 1.35f)
            val hFrac = (0.28f + 0.72f * baseActivity * wave).coerceIn(0.22f, 1f)
            val barH = size.height * hFrac
            val x = i * (barW + gap)
            val y = (size.height - barH) * 0.5f
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW * 0.5f, barW * 0.5f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsPopover(
    buffyPx: Int,
    ballPct: Int,
    voiceMode: VoiceMode,
    themeMode: ThemeMode,
    maxPopoverHeight: androidx.compose.ui.unit.Dp,
    onSizesChanged: (Int, Int) -> Unit,
    onReset: () -> Unit,
    onVoiceModeSelected: (VoiceMode) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit
) {
    val palette = LocalBuffyPalette.current
    val buffySliderState = remember {
        SliderState(
            buffyPx.toFloat(),
            (Constants.MAX_BUFFY_PX - Constants.MIN_BUFFY_PX) / Constants.BUFFY_STEP_PX - 1,
            Constants.MIN_BUFFY_PX.toFloat()..Constants.MAX_BUFFY_PX.toFloat()
        )
    }
    val ballSliderState = remember {
        SliderState(
            ballPct.toFloat(),
            (Constants.MAX_BALL_PCT - Constants.MIN_BALL_PCT) / Constants.BALL_STEP_PCT - 1,
            Constants.MIN_BALL_PCT.toFloat()..Constants.MAX_BALL_PCT.toFloat()
        )
    }

    LaunchedEffect(buffyPx) {
        if (!buffySliderState.isDragging && buffySliderState.value.roundToInt() != buffyPx) {
            buffySliderState.value = buffyPx.toFloat()
        }
    }
    LaunchedEffect(ballPct) {
        if (!ballSliderState.isDragging && ballSliderState.value.roundToInt() != ballPct) {
            ballSliderState.value = ballPct.toFloat()
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.line),
        shadowElevation = 10.dp,
        modifier = Modifier
            .width(272.dp)
            .heightIn(max = maxPopoverHeight)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = true).consume()
                }
            }
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.ink
                )
                OutlinedButton(
                    onClick = onReset,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, palette.line),
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 3.dp),
                    modifier = Modifier.height(28.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.muted)
                ) {
                    Text(
                        text = stringResource(R.string.settings_reset),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            SizeSettingSlider(
                label = stringResource(R.string.settings_buffy_size),
                valueText = "${buffyPx}px",
                state = buffySliderState,
                onValueChange = { raw ->
                    buffySliderState.value = raw
                    val stepped = Constants.MIN_BUFFY_PX +
                        ((raw - Constants.MIN_BUFFY_PX) / Constants.BUFFY_STEP_PX).roundToInt() * Constants.BUFFY_STEP_PX
                    onSizesChanged(stepped.coerceIn(Constants.MIN_BUFFY_PX, Constants.MAX_BUFFY_PX), ballPct)
                }
            )

            SizeSettingSlider(
                label = stringResource(R.string.settings_ball_size),
                valueText = "$ballPct%",
                state = ballSliderState,
                onValueChange = { raw ->
                    ballSliderState.value = raw
                    val stepped = Constants.MIN_BALL_PCT +
                        ((raw - Constants.MIN_BALL_PCT) / Constants.BALL_STEP_PCT).roundToInt() * Constants.BALL_STEP_PCT
                    onSizesChanged(buffyPx, stepped.coerceIn(Constants.MIN_BALL_PCT, Constants.MAX_BALL_PCT))
                }
            )

            // Theme option (Auto system vs Manual Light / Dark)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_theme),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.ink
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OptionChip(
                        label = stringResource(R.string.theme_auto),
                        selected = themeMode == ThemeMode.AUTO,
                        onClick = { onThemeModeSelected(ThemeMode.AUTO) }
                    )
                    OptionChip(
                        label = stringResource(R.string.theme_light),
                        selected = themeMode == ThemeMode.LIGHT,
                        onClick = { onThemeModeSelected(ThemeMode.LIGHT) }
                    )
                    OptionChip(
                        label = stringResource(R.string.theme_dark),
                        selected = themeMode == ThemeMode.DARK,
                        onClick = { onThemeModeSelected(ThemeMode.DARK) }
                    )
                }
            }

            // Optional Voice Mode toggle (Echo default vs Speech)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_voice_mode),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.ink
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OptionChip(
                        label = stringResource(R.string.voice_mode_echo),
                        selected = voiceMode == VoiceMode.ECHO,
                        onClick = { onVoiceModeSelected(VoiceMode.ECHO) }
                    )
                    OptionChip(
                        label = stringResource(R.string.voice_mode_speech),
                        selected = voiceMode == VoiceMode.SPEECH,
                        onClick = { onVoiceModeSelected(VoiceMode.SPEECH) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SizeSettingSlider(
    label: String,
    valueText: String,
    state: SliderState,
    onValueChange: (Float) -> Unit
) {
    val palette = LocalBuffyPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = palette.ink
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = palette.muted
            )
        }
        Slider(
            state = state,
            onValueChange = onValueChange,
            colors = SliderDefaults.colors(
                thumbColor = palette.body,
                activeTrackColor = palette.body
            )
        )
    }
}

@Composable
private fun OptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalBuffyPalette.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) palette.body else Color.Transparent,
        border = BorderStroke(1.dp, if (selected) palette.body else palette.line)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Color.White else palette.muted,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SettingsCogIcon(color: Color) {
    val gearPath = remember {
        PathParser().parsePathString(
            "M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9c.26.604.852.997 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"
        ).toPath()
    }
    Canvas(modifier = Modifier.size(17.dp)) {
        val s = size.width / 24f
        val stroke = Stroke(width = 1.9f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawCircle(color = color, radius = 3f * s, center = Offset(12f * s, 12f * s), style = stroke)
        withTransform({ scale(s, s, Offset.Zero) }) {
            drawPath(gearPath, color = color, style = Stroke(1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
private fun GyroIcon(color: Color) {
    Canvas(modifier = Modifier.size(17.dp)) {
        val s = size.width / 24f
        val stroke = Stroke(width = 1.9f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawCircle(color = color, radius = 9f * s, center = Offset(12f * s, 12f * s), style = stroke)
        withTransform({
            rotate(-25f, pivot = Offset(12f * s, 12f * s))
        }) {
            drawOval(
                color = color,
                topLeft = Offset(3f * s, (12f - 3.8f) * s),
                size = Size(18f * s, 7.6f * s),
                style = stroke
            )
        }
        drawCircle(color = color, radius = 1.8f * s, center = Offset(12f * s, 12f * s))
    }
}

@Composable
private fun FootballIcon(color: Color, sizeDp: Int) {
    val pentagon = remember {
        PathParser().parsePathString("M12 7.2 L16 10.1 L14.5 14.8 L9.5 14.8 L8 10.1 Z").toPath()
    }
    val seams = remember {
        PathParser().parsePathString(
            "M12 2.4V7.2M16 10.1L21 8.5M14.5 14.8L17.6 19.5M9.5 14.8L6.4 19.5M8 10.1L3 8.5"
        ).toPath()
    }
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val s = size.width / 24f
        withTransform({ scale(s, s, Offset.Zero) }) {
            drawCircle(color = color, radius = 9.6f, center = Offset(12f, 12f), style = Stroke(1.8f))
            drawPath(pentagon, color = color)
            drawPath(seams, color = color, style = Stroke(1.45f, cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun MicIcon(color: Color, sizeDp: Int) {
    val arc = remember {
        PathParser().parsePathString("M5 10.5a7 7 0 0 0 14 0").toPath()
    }
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val s = size.width / 24f
        withTransform({ scale(s, s, Offset.Zero) }) {
            val st = Stroke(1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawRoundRect(
                color = color,
                topLeft = Offset(9f, 2.5f),
                size = Size(6f, 11f),
                cornerRadius = CornerRadius(3f, 3f),
                style = st
            )
            drawPath(arc, color = color, style = st)
            drawLine(color, Offset(12f, 17.5f), Offset(12f, 21.5f), strokeWidth = 1.9f, cap = StrokeCap.Round)
            drawLine(color, Offset(8.5f, 21.5f), Offset(15.5f, 21.5f), strokeWidth = 1.9f, cap = StrokeCap.Round)
        }
    }
}
