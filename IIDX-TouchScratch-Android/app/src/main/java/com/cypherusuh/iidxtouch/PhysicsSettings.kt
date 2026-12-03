package com.cypherusuh.iidxtouch

data class PhysicsSettings(
    val friction: Float = DEFAULT_FRICTION,
    val velocityWindowMs: Int = DEFAULT_VELOCITY_WINDOW_MS,
    val inputResetGapMs: Int = DEFAULT_INPUT_RESET_GAP_MS,
    val stopThreshold: Float = DEFAULT_STOP_THRESHOLD
)

internal const val DEFAULT_FRICTION = 4f
internal const val MIN_FRICTION = DEFAULT_FRICTION / 3f
internal const val MAX_FRICTION = DEFAULT_FRICTION * 3f

internal const val DEFAULT_VELOCITY_WINDOW_MS = 30
internal const val MIN_VELOCITY_WINDOW_MS = DEFAULT_VELOCITY_WINDOW_MS / 3
internal const val MAX_VELOCITY_WINDOW_MS = DEFAULT_VELOCITY_WINDOW_MS * 3

internal const val DEFAULT_INPUT_RESET_GAP_MS = 100
internal const val MIN_INPUT_RESET_GAP_MS = (DEFAULT_INPUT_RESET_GAP_MS + 2) / 3
internal const val MAX_INPUT_RESET_GAP_MS = DEFAULT_INPUT_RESET_GAP_MS * 3

internal const val DEFAULT_STOP_THRESHOLD = 0.05f
internal const val MIN_STOP_THRESHOLD = DEFAULT_STOP_THRESHOLD / 3f
internal const val MAX_STOP_THRESHOLD = DEFAULT_STOP_THRESHOLD * 3f

internal fun PhysicsSettings.bounded(): PhysicsSettings {
    val velocityWindowMs = velocityWindowMs.coerceIn(
        MIN_VELOCITY_WINDOW_MS,
        MAX_VELOCITY_WINDOW_MS
    )
    val inputResetGapMs = inputResetGapMs.coerceIn(
        maxOf(MIN_INPUT_RESET_GAP_MS, velocityWindowMs),
        MAX_INPUT_RESET_GAP_MS
    )

    return copy(
        friction = (friction.takeIf { it.isFinite() } ?: DEFAULT_FRICTION)
            .coerceIn(MIN_FRICTION, MAX_FRICTION),
        velocityWindowMs = velocityWindowMs,
        inputResetGapMs = inputResetGapMs,
        stopThreshold = (
                stopThreshold.takeIf { it.isFinite() } ?: DEFAULT_STOP_THRESHOLD
                ).coerceIn(MIN_STOP_THRESHOLD, MAX_STOP_THRESHOLD)
    )
}
