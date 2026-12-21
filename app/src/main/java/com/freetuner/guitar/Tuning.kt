package com.freetuner.guitar

import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow

private val NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

/** Notes a tuning can use: D1 (Drop D, an octave down) to E5 (Standard, an octave up). */
val ALL_NOTES: List<String> = (1..5).flatMap { octave -> NAMES.map { "$it$octave" } }.let { it.subList(it.indexOf("D1"), it.indexOf("E5") + 1) }

/** Frequency of a note such as "E2" or "C#3", with A4 = 440 Hz. */
fun frequency(note: String): Double {
    val midi = (note.last().digitToInt() + 1) * 12 + NAMES.indexOf(note.dropLast(1))
    return 440.0 * 2.0.pow((midi - 69) / 12.0)
}

/** How far [heard] is from [target], in cents (100 cents = one fret). Negative means too low. */
fun cents(heard: Double, target: Double): Double = 1200.0 * log2(heard / target)

/** True if a string is set more than two frets above Standard, where it may snap. */
fun mayBreakStrings(notes: List<String>): Boolean =
    notes.indices.any { ALL_NOTES.indexOf(notes[it]) - ALL_NOTES.indexOf(BUILT_IN.first().notes[it]) > 2 }

data class Tuning(val name: String, val notes: List<String>) {
    fun closestString(heard: Double): Int = notes.indices.minBy { abs(cents(heard, frequency(notes[it]))) }

    fun encode(): String = name + "\t" + notes.joinToString(",")

    companion object {
        fun decode(line: String): Tuning? {
            val name = line.substringBefore('\t', "")
            val notes = line.substringAfter('\t', "").split(",")
            return if (name.isNotBlank() && notes.size == 6 && notes.all { it in ALL_NOTES }) Tuning(name, notes) else null
        }
    }
}

private fun tuning(name: String, notes: String) = Tuning(name, notes.split(" "))

/** The same shape moved up or down: [frets] is the number of semitones. */
private fun Tuning.moved(name: String, frets: Int) = Tuning(name, notes.map { ALL_NOTES[ALL_NOTES.indexOf(it) + frets] })

private val STANDARD = tuning("Standard", "E2 A2 D3 G3 B3 E4")
private val DROP_D = tuning("Drop D", "D2 A2 D3 G3 B3 E4")
private val DOUBLE_DROP_D = tuning("Double drop D", "D2 A2 D3 G3 B3 D4")

// The key each step below D lands on, for the names of the drop tunings.
private val BELOW_D = listOf("C#", "C", "B", "A#", "A", "G#", "G", "F#", "F", "E", "D#")

/** The tunings the app comes with, in the groups the list shows them in. */
val GROUPS: List<Pair<Int, List<Tuning>>> = listOf(
    R.string.group_common to listOf(
        STANDARD,
        tuning("Half step down", "D#2 G#2 C#3 F#3 A#3 D#4"),
        tuning("Whole step down", "D2 G2 C3 F3 A3 D4"),
        DROP_D,
        tuning("Drop C#", "C#2 G#2 C#3 F#3 A#3 D#4"),
        tuning("Drop C", "C2 G2 C3 F3 A3 D4"),
        tuning("Open G", "D2 G2 D3 G3 B3 D4"),
        tuning("Open D", "D2 A2 D3 F#3 A3 D4"),
        tuning("Open A", "E2 A2 E3 A3 C#4 E4"),
        tuning("DADGAD", "D2 A2 D3 G3 A3 D4"),
    ),
    // Half and whole step down, Drop C# and Drop C are already in Common.
    R.string.group_higher to listOf("F", "F#", "G", "G#", "A", "A#", "B", "C", "C#", "D", "D#")
        .mapIndexed { i, key -> STANDARD.moved("High $key", i + 1) } + STANDARD.moved("Octave up", 12),
    R.string.group_lower to listOf("C#", "C", "B", "A#", "A", "G#", "G", "F#", "F")
        .mapIndexed { i, key -> STANDARD.moved("Low $key", -3 - i) } + STANDARD.moved("Octave down", -12),
    R.string.group_drop to BELOW_D.drop(2).mapIndexed { i, key -> DROP_D.moved("Drop $key", -3 - i) } +
        DROP_D.moved("Drop D (octave down)", -12),
    R.string.group_double_drop to listOf(DOUBLE_DROP_D) +
        BELOW_D.mapIndexed { i, key -> DOUBLE_DROP_D.moved("Double drop $key", -1 - i) } +
        DOUBLE_DROP_D.moved("Double drop D (octave down)", -12),
    R.string.group_open to listOf(
        tuning("Open A alternate", "E2 A2 C#3 E3 A3 C#4"),
        tuning("Open B", "B1 F#2 B2 F#3 B3 D#4"),
        tuning("Open C", "C2 G2 C3 G3 C4 E4"),
        tuning("Open E", "E2 B2 E3 G#3 B3 E4"),
        tuning("Open F", "F2 A2 C3 F3 C4 F4"),
        tuning("Open F alternate", "C2 F2 C3 F3 A3 F4"),
        tuning("Open B alternate", "F#2 B2 D#3 F#3 B3 D#4"),
        tuning("Open G alternate", "G2 B2 D3 G3 B3 D4"),
    ),
    R.string.group_minor to listOf(
        tuning("A minor", "E2 A2 E3 A3 C4 E4"),
        tuning("A minor alternate", "E2 A2 C3 E3 A3 E4"),
        tuning("C minor", "C2 G2 C3 G3 C4 D#4"),
        tuning("D minor", "D2 A2 D3 F3 A3 D4"),
        tuning("E minor", "E2 B2 E3 G3 B3 E4"),
        tuning("F minor", "F2 C3 F3 G#3 C4 F4"),
        tuning("F minor alternate", "F2 G#2 C3 F3 C4 F4"),
        tuning("G minor", "D2 G2 D3 G3 A#3 D4"),
    ),
    R.string.group_modal to listOf(
        tuning("Asus2", "E2 A2 E3 A3 B3 E4"),
        tuning("Asus4", "E2 A2 E3 A3 D4 E4"),
        tuning("C6", "C2 A2 C3 G3 C4 E4"),
        tuning("Csus2", "C2 G2 C3 G3 C4 D4"),
        tuning("Csus4", "C2 G2 C3 G3 C4 F4"),
        tuning("Dsus2", "D2 A2 D3 E3 A3 D4"),
        tuning("Esus2", "E2 B2 E3 F#3 B3 E4"),
        tuning("Esus4", "E2 B2 E3 A3 B3 E4"),
        tuning("G6", "D2 G2 D3 G3 B3 E4"),
        tuning("Gsus2", "D2 G2 D3 G3 A3 D4"),
        tuning("Gsus4", "D2 G2 D3 G3 C4 D4"),
        tuning("Orkney", "C2 G2 D3 G3 C4 D4"),
    ),
    R.string.group_other to listOf(
        tuning("Minor thirds", "C3 D#3 F#3 A3 C4 D#4"),
        tuning("Major thirds", "E2 G#2 C3 E3 G#3 C4"),
        tuning("All fourths", "E2 A2 D3 G3 C4 F4"),
        tuning("Augmented fourths", "C2 F#2 C3 F#3 C4 F#4"),
        tuning("All fifths", "C2 G2 D3 A3 E4 B4"),
        tuning("New standard", "C2 G2 D3 A3 E4 G4"),
        tuning("DAD-DAD", "D2 A2 D3 D3 A3 D4"),
    ),
)

val BUILT_IN: List<Tuning> = GROUPS.flatMap { it.second }
