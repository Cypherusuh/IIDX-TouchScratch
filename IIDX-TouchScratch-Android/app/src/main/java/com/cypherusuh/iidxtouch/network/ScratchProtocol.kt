
package com.cypherusuh.iidxtouch.network

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.roundToInt

data class ScratchPacket(
    val type: Int,
    val sessionId: Long,
    val sequence: Int,
    val timestamp: Long,
    val deltaAngle: Float = 0f,
    val averageRadius: Float = 0f,
    val fingerCount: Int = 0,
    val touchAngle: Float = 0f,
    val friction: Float = 0f,
    val stopThreshold: Float = 0f,
    val velocityWindowMs: Int = 0,
    val inputResetGapMs: Int = 0
)

object ScratchProtocol {
    const val PACKET_SIZE = 40

    const val TYPE_HELLO = 1
    const val TYPE_TOUCH = 2
    const val TYPE_HEARTBEAT = 3
    const val TYPE_ACK = 4
    const val TYPE_TELEMETRY = 5
    const val TYPE_RELEASE = 6
    const val TYPE_PHYSICS_CONFIG = 7
    const val TYPE_PHYSICS_CONFIG_ACK = 8

    private const val VERSION = 2

    private val MAGIC = byteArrayOf(
        'I'.code.toByte(),
        'D'.code.toByte(),
        'X'.code.toByte(),
        'T'.code.toByte()
    )

    fun encode(packet: ScratchPacket): ByteArray {
        val isPhysicsConfig =
            packet.type == TYPE_PHYSICS_CONFIG ||
                    packet.type == TYPE_PHYSICS_CONFIG_ACK
        val encodedTimestamp = if (isPhysicsConfig) {
            (packet.velocityWindowMs.toLong() shl 32) or
                    (packet.inputResetGapMs.toLong() and 0xFFFFFFFFL)
        } else {
            packet.timestamp
        }
        val encodedDeltaAngle = if (isPhysicsConfig) {
            packet.friction
        } else {
            packet.deltaAngle
        }
        val encodedAverageRadius = if (isPhysicsConfig) {
            packet.stopThreshold
        } else {
            packet.averageRadius
        }

        val angle = packet.touchAngle.coerceIn(
            -PI.toFloat(),
            PI.toFloat()
        )

        val encodedAngle = (
                angle / PI.toFloat() * 32767f
                ).roundToInt().coerceIn(-32767, 32767)

        return ByteBuffer.allocate(PACKET_SIZE)
            .order(ByteOrder.LITTLE_ENDIAN)
            .apply {
                put(MAGIC)
                put(VERSION.toByte())
                put(packet.type.toByte())
                putShort(0)

                putLong(packet.sessionId)
                putInt(packet.sequence)
                putLong(encodedTimestamp)

                putFloat(encodedDeltaAngle)
                putFloat(encodedAverageRadius)

                put(packet.fingerCount.toByte())
                putShort(encodedAngle.toShort())
                put(0)
            }
            .array()
    }

    fun decode(data: ByteArray): ScratchPacket? {
        if (data.size != PACKET_SIZE) return null

        val buffer = ByteBuffer.wrap(data)
            .order(ByteOrder.LITTLE_ENDIAN)

        val magic = ByteArray(4)
        buffer.get(magic)

        if (!magic.contentEquals(MAGIC)) return null
        if ((buffer.get().toInt() and 0xFF) != VERSION) return null

        val type = buffer.get().toInt() and 0xFF
        buffer.short

        val sessionId = buffer.long
        val sequence = buffer.int
        val timestamp = buffer.long
        val deltaAngle = buffer.float
        val averageRadius = buffer.float
        val fingerCount = buffer.get().toInt() and 0xFF

        val encodedAngle = buffer.short.toInt()
        val touchAngle = encodedAngle / 32767f * PI.toFloat()
        val isPhysicsConfig =
            type == TYPE_PHYSICS_CONFIG || type == TYPE_PHYSICS_CONFIG_ACK

        return ScratchPacket(
            type = type,
            sessionId = sessionId,
            sequence = sequence,
            timestamp = timestamp,
            deltaAngle = deltaAngle,
            averageRadius = averageRadius,
            fingerCount = fingerCount,
            touchAngle = touchAngle,
            friction = if (isPhysicsConfig) deltaAngle else 0f,
            stopThreshold = if (isPhysicsConfig) averageRadius else 0f,
            velocityWindowMs = if (isPhysicsConfig) {
                (timestamp ushr 32).toInt()
            } else {
                0
            },
            inputResetGapMs = if (isPhysicsConfig) {
                timestamp.toInt()
            } else {
                0
            }
        )
    }
}
