package com.kuttybot.app.robot

import java.security.SecureRandom
import java.util.Locale

/** Live data the robot sends 10 times a second. */
data class Telemetry(
    val state: Int = 0,          // 0 idle 1 balance 2 fallen 3 standup 4 low bat 5 needs cal
    val tilt: Float = 0f,        // deg from balance point
    val setpoint: Float = 0f,
    val u: Float = 0f,           // motor command -1..1
    val vbat: Float = 0f,
    val falls: Int = 0,
    val at: Long = 0L
) {
    /** 2S Li-ion: 6.4 V empty .. 8.4 V full */
    val batteryPct: Int get() = (((vbat - 6.4f) / 2.0f) * 100f).toInt().coerceIn(0, 100)

    companion object {
        const val IDLE = 0; const val BALANCE = 1; const val FALLEN = 2; const val STANDUP = 3; const val LOW_BAT = 4; const val NEEDS_CAL = 5
    }
}

/** Reply to Q: gains, flags and (from firmware 2.0) version + protocol. */
data class RobotInfo(
    val kp: Float, val kd: Float, val ksp: Float, val isp: Float, val balancePoint: Float,
    val calibrated: Boolean, val invL: Int, val invR: Int, val autoStand: Boolean,
    val firmware: String?, val protocol: Int
)

/** The text protocol spoken with the ESP32 (see the top of KuttyBot.ino). Pure Kotlin, unit tested. */
object Protocol {
    const val CURRENT = 2

    fun parseTelemetry(line: String, now: Long): Telemetry? {
        val p = line.trim().split(",")
        if (p.size < 7 || p[0] != "T") return null
        return Telemetry(
            state = p[1].toIntOrNull() ?: 0,
            tilt = p[2].toFloatOrNull() ?: 0f,
            setpoint = p[3].toFloatOrNull() ?: 0f,
            u = p[4].toFloatOrNull() ?: 0f,
            vbat = p[5].toFloatOrNull() ?: 0f,
            falls = p[6].toIntOrNull() ?: 0,
            at = now
        )
    }

    fun parseInfo(line: String): RobotInfo? {
        val p = line.trim().split(",")
        if (p.size < 10 || p[0] != "I") return null
        return RobotInfo(
            kp = p[1].toFloatOrNull() ?: 0f, kd = p[2].toFloatOrNull() ?: 0f,
            ksp = p[3].toFloatOrNull() ?: 0f, isp = p[4].toFloatOrNull() ?: 0f,
            balancePoint = p[5].toFloatOrNull() ?: 0f,
            calibrated = p[6] == "1", invL = p[7].toIntOrNull() ?: 0, invR = p[8].toIntOrNull() ?: 1,
            autoStand = p[9] == "1",
            firmware = p.getOrNull(10)?.takeIf { it.isNotBlank() },
            protocol = p.getOrNull(11)?.toIntOrNull() ?: 1
        )
    }

    fun drive(speed: Float, turn: Float) = String.format(Locale.US, "D,%.2f,%.2f", speed.coerceIn(-1f, 1f), turn.coerceIn(-1f, 1f))
    fun gains(kp: Float, kd: Float, ksp: Float, isp: Float) = String.format(Locale.US, "P,%.4f,%.5f,%.2f,%.2f", kp, kd, ksp, isp)

    /** Easy to read out and type: no 0/O, 1/I/L. */
    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    fun newOwnerCode(rnd: SecureRandom = SecureRandom()): String = buildString { repeat(8) { append(ALPHABET[rnd.nextInt(ALPHABET.length)]) } }
    fun isValidOwnerCode(code: String) = code.trim().length in 6..32

    /** "2.0.0" -> comparable number; unknown = 0 (older than anything). */
    fun versionNumber(v: String?): Int {
        val parts = v?.split(".")?.map { it.toIntOrNull() ?: 0 } ?: return 0
        return (parts.getOrElse(0) { 0 } * 10000) + (parts.getOrElse(1) { 0 } * 100) + parts.getOrElse(2) { 0 }
    }
}
