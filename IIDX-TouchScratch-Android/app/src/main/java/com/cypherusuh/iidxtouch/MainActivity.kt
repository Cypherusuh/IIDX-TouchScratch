package com.cypherusuh.iidxtouch

import android.graphics.Color as AndroidColor
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cypherusuh.iidxtouch.network.UdpClient
import kotlin.math.PI

class MainActivity : ComponentActivity() {

    companion object {
        private const val TAG = "IIDXTouch"
        private const val DEFAULT_BACKEND_IP = "192.168.1.69"
        private const val BACKEND_PORT = 6699
        private const val CONNECTION_TIMEOUT_MS = 5_000L
        private const val PREFERENCES_NAME = "backend_settings"
        private const val BACKEND_IP_KEY = "backend_ip"
        private const val DISK_BACKGROUND_COLOR_KEY = "disk_background_color"
        private const val LINES_COLOR_KEY = "lines_color"
        private const val BACKGROUND_COLOR_KEY = "background_color"
        private const val FRICTION_KEY = "physics_friction"
        private const val VELOCITY_WINDOW_KEY = "physics_velocity_window_ms"
        private const val INPUT_RESET_GAP_KEY = "physics_input_reset_gap_ms"
        private const val STOP_THRESHOLD_KEY = "physics_stop_threshold"
    }

    private var connectionStatus by mutableStateOf(BackendConnectionStatus.CONNECTING)
    private var backendIp by mutableStateOf(DEFAULT_BACKEND_IP)
    private var diskBackgroundColor by mutableStateOf(ScratchAppearanceDefaults.diskBackground)
    private var linesColor by mutableStateOf(ScratchAppearanceDefaults.lines)
    private var backgroundColor by mutableStateOf(ScratchAppearanceDefaults.background)
    private var physicsSettings by mutableStateOf(PhysicsSettings())
    private var localPlatterRotation by mutableFloatStateOf(0f)
    private var angularVelocity by mutableFloatStateOf(0f)
    private var averageRadius by mutableFloatStateOf(0f)
    private var touchAngle by mutableFloatStateOf(0f)
    private var fingerCount by mutableIntStateOf(0)
    private var lastTelemetryAt by mutableLongStateOf(0L)

    private var udpClient: UdpClient? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var connectionAttempt = 0
    private var connectionTimeout: Runnable? = null
    private lateinit var touchHandler: ScratchTouchHandler

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val preferences = getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
        backendIp = preferences
            .getString(BACKEND_IP_KEY, DEFAULT_BACKEND_IP)
            ?: DEFAULT_BACKEND_IP
        diskBackgroundColor = Color(
            preferences.getInt(
                DISK_BACKGROUND_COLOR_KEY,
                ScratchAppearanceDefaults.diskBackground.toArgb()
            )
        )
        linesColor = Color(
            preferences.getInt(
                LINES_COLOR_KEY,
                ScratchAppearanceDefaults.lines.toArgb()
            )
        )
        backgroundColor = Color(
            preferences.getInt(
                BACKGROUND_COLOR_KEY,
                ScratchAppearanceDefaults.background.toArgb()
            )
        )
        physicsSettings = PhysicsSettings(
            friction = preferences.getFloat(FRICTION_KEY, DEFAULT_FRICTION),
            velocityWindowMs = preferences.getInt(
                VELOCITY_WINDOW_KEY,
                DEFAULT_VELOCITY_WINDOW_MS
            ),
            inputResetGapMs = preferences.getInt(
                INPUT_RESET_GAP_KEY,
                DEFAULT_INPUT_RESET_GAP_MS
            ),
            stopThreshold = preferences.getFloat(
                STOP_THRESHOLD_KEY,
                DEFAULT_STOP_THRESHOLD
            )
        ).bounded()

        configureWindow()
        initializeTouchHandler()

        setContent {
            ScratchScreen(
                connectionStatus = connectionStatus,
                backendIp = backendIp,
                diskBackgroundColor = diskBackgroundColor,
                linesColor = linesColor,
                backgroundColor = backgroundColor,
                physicsSettings = physicsSettings,
                localPlatterRotation = localPlatterRotation,
                angularVelocity = angularVelocity,
                averageRadius = averageRadius,
                touchAngle = touchAngle,
                fingerCount = fingerCount,
                lastTelemetryAt = lastTelemetryAt,
                onReconnect = ::reconnectToBackend,
                onDiskBackgroundColorChanged = { color ->
                    updateAppearanceColor(
                        DISK_BACKGROUND_COLOR_KEY,
                        color
                    ) { diskBackgroundColor = it }
                },
                onLinesColorChanged = { color ->
                    updateAppearanceColor(
                        LINES_COLOR_KEY,
                        color
                    ) { linesColor = it }
                },
                onBackgroundColorChanged = { color ->
                    updateAppearanceColor(
                        BACKGROUND_COLOR_KEY,
                        color
                    ) { backgroundColor = it }
                },
                onTouchEvent = ::handleTouchEvent,
                onTouchAreaSizeChanged = { size ->
                    touchHandler.updateSize(
                        size.width,
                        size.height
                    )
                },
                onTelemetryTimeout = {
                    angularVelocity = 0f
                    fingerCount = 0
                }
            )
        }

        configureGestureExclusion()

        connectToBackend(backendIp, physicsSettings)
    }

    private fun configureWindow() {
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )

        window.statusBarColor = AndroidColor.BLACK
        window.navigationBarColor = AndroidColor.BLACK
    }


    private fun configureGestureExclusion() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return
        }

        val decorView = window.decorView

        fun updateExclusionRects(view: View) {
            val density = resources.displayMetrics.density

            // Android normally limits exclusion to 200dp per screen edge.
            val maxExclusionHeight = (200 * density).toInt()

            // Cover the system back gesture area.
            val edgeWidth = (32 * density).toInt()

            val width = view.width
            val height = view.height

            if (width <= 0 || height <= 0) return

            val exclusionHeight = minOf(height, maxExclusionHeight)
            val top = (height - exclusionHeight) / 2
            val actualEdgeWidth = minOf(edgeWidth, width / 2)

            view.systemGestureExclusionRects = listOf(
                Rect(
                    0,
                    top,
                    actualEdgeWidth,
                    top + exclusionHeight
                ),
                Rect(
                    width - actualEdgeWidth,
                    top,
                    width,
                    top + exclusionHeight
                )
            )

            Log.d(
                TAG,
                "Gesture exclusion updated: " +
                        "height=${exclusionHeight / density}dp, " +
                        "width=${actualEdgeWidth / density}dp"
            )
        }

        decorView.addOnLayoutChangeListener {
                view, _, _, _, _, _, _, _, _ ->
            updateExclusionRects(view)
        }

        decorView.post {
            updateExclusionRects(decorView)
        }
    }

    private fun connectToBackend(
        host: String,
        requestedPhysicsSettings: PhysicsSettings
    ) {
        connectionTimeout?.let(mainHandler::removeCallbacks)
        connectionTimeout = null
        connectionAttempt += 1
        val attempt = connectionAttempt
        udpClient?.close()

        if (host.isBlank()) {
            connectionStatus = BackendConnectionStatus.FAILED
            Log.e(TAG, "Backend IP cannot be empty")
            return
        }

        connectionStatus = BackendConnectionStatus.CONNECTING
        val client = UdpClient(
            host = host,
            port = BACKEND_PORT,
            physicsSettings = requestedPhysicsSettings,

            onConnected = { appliedSettings ->
                runOnUiThread {
                    if (
                        attempt != connectionAttempt ||
                        connectionStatus != BackendConnectionStatus.CONNECTING
                    ) {
                        return@runOnUiThread
                    }
                    connectionTimeout?.let(mainHandler::removeCallbacks)
                    connectionTimeout = null
                    connectionStatus = BackendConnectionStatus.CONNECTED
                    physicsSettings = appliedSettings
                    savePhysicsSettings(appliedSettings)
                }
            },

            onError = { error ->
                Log.e(
                    TAG,
                    "Backend connection failed: $error"
                )

                runOnUiThread {
                    if (attempt != connectionAttempt) return@runOnUiThread
                    connectionTimeout?.let(mainHandler::removeCallbacks)
                    connectionTimeout = null
                    connectionStatus = BackendConnectionStatus.FAILED
                }
            },

            onTelemetry = { packet ->
                runOnUiThread {
                    if (attempt != connectionAttempt) return@runOnUiThread
                    angularVelocity = packet.deltaAngle
                    averageRadius = packet.averageRadius
                    touchAngle = packet.touchAngle
                    fingerCount = packet.fingerCount

                    lastTelemetryAt =
                        android.os.SystemClock.uptimeMillis()
                }
            }
        )

        udpClient = client
        connectionTimeout = Runnable {
            if (
                attempt == connectionAttempt &&
                connectionStatus == BackendConnectionStatus.CONNECTING
            ) {
                connectionStatus = BackendConnectionStatus.FAILED
                connectionTimeout = null
                client.close()
            }
        }.also {
            mainHandler.postDelayed(it, CONNECTION_TIMEOUT_MS)
        }
        client.start()
    }

    private fun reconnectToBackend(
        host: String,
        requestedPhysicsSettings: PhysicsSettings
    ) {
        val trimmedHost = host.trim()
        backendIp = trimmedHost
        physicsSettings = requestedPhysicsSettings.bounded()
        getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
            .edit()
            .putString(BACKEND_IP_KEY, trimmedHost)
            .apply()
        savePhysicsSettings(physicsSettings)
        connectToBackend(trimmedHost, physicsSettings)
    }

    private fun savePhysicsSettings(settings: PhysicsSettings) {
        getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
            .edit()
            .putFloat(FRICTION_KEY, settings.friction)
            .putInt(VELOCITY_WINDOW_KEY, settings.velocityWindowMs)
            .putInt(INPUT_RESET_GAP_KEY, settings.inputResetGapMs)
            .putFloat(STOP_THRESHOLD_KEY, settings.stopThreshold)
            .apply()
    }

    private fun updateAppearanceColor(
        key: String,
        color: Color,
        updateState: (Color) -> Unit
    ) {
        updateState(color)
        getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
            .edit()
            .putInt(key, color.toArgb())
            .apply()
    }

    private fun initializeTouchHandler() {
        touchHandler = ScratchTouchHandler(
            onSample = { sample ->
                localPlatterRotation =
                    (localPlatterRotation +
                            sample.deltaAngle * (180f / PI.toFloat())) % 360f

                udpClient?.sendTouch(
                    deltaAngle = sample.deltaAngle,
                    averageRadius = sample.averageRadius,
                    touchAngle = sample.touchAngle,
                    timestamp = sample.timestamp,
                    fingerCount = sample.fingerCount
                )
            },

            onRelease = { timestamp ->
                udpClient?.sendRelease(timestamp)
            }
        )
    }

    private fun handleTouchEvent(event: MotionEvent) {
        touchHandler.handleTouchEvent(event)
    }

    override fun onDestroy() {
        connectionTimeout?.let(mainHandler::removeCallbacks)
        connectionAttempt += 1
        udpClient?.close()

        super.onDestroy()
    }
}