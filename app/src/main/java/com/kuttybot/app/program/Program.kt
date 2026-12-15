package com.kuttybot.app.program

/**
 * Block coding: a kid builds a list of blocks, the robot runs them in order.
 * Kept simple on purpose (no nesting) so it works for 6-year-olds; "repeat" runs the whole list again.
 */
enum class Block { FORWARD, BACK, LEFT, RIGHT, SPIN, DANCE, NOD, WIGGLE, HAPPY, LOVE, SLEEPY, WAIT, SAY }

data class Step(val block: Block, val text: String = "")

/** Text format, one step per line: "FORWARD", "SAY<TAB>hello". Pure, unit tested. */
object ProgramCodec {
    fun encode(steps: List<Step>): String = steps.joinToString("\n") { s ->
        if (s.block == Block.SAY) "SAY\t" + s.text.replace('\n', ' ').replace('\t', ' ') else s.block.name
    }

    fun decode(text: String): List<Step> = text.lines().mapNotNull { line ->
        if (line.isBlank()) return@mapNotNull null
        val parts = line.split('\t', limit = 2)
        val b = runCatching { Block.valueOf(parts[0].trim()) }.getOrNull() ?: return@mapNotNull null
        Step(b, if (b == Block.SAY) parts.getOrElse(1) { "" } else "")
    }

    const val MAX_STEPS = 40
}
