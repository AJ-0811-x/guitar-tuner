package com.freetuner.guitar

import android.Manifest
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAudioRecord
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w800dp-h360dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenTest {
    private val app get() = RuntimeEnvironment.getApplication() as Application

    @Before
    fun allowMic() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        // The pretend microphone has nothing to say. (A real one waits for sound; the default fake never does.)
        ShadowAudioRecord.setSourceProvider {
            object : ShadowAudioRecord.AudioRecordSource {
                override fun readInShortArray(data: ShortArray, offset: Int, size: Int, blocking: Boolean) = 0
            }
        }
    }

    private fun open(): MainActivity {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idle()
        return activity
    }

    private fun idle() = shadowOf(android.os.Looper.getMainLooper()).idle()

    private fun MainActivity.text(id: Int) = findViewById<TextView>(id).text.toString()

    private val pegs = listOf(R.id.string6, R.id.string5, R.id.string4, R.id.string3, R.id.string2, R.id.string1)

    private fun MainActivity.strings(): List<String> = pegs.map { findViewById<Button>(it).text.toString().substringBefore("\n").drop(1) }

    private fun MainActivity.openList(): android.app.AlertDialog {
        findViewById<Button>(R.id.tunings).performClick()
        idle()
        return org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()
    }

    private val android.app.AlertDialog.list get() = findViewById<android.widget.ListView>(android.R.id.list)!!

    private fun android.app.AlertDialog.names() =
        (0 until list.count).map { list.adapter.getItem(it) }.map { (it as? Tuning)?.name ?: it.toString() }

    private fun android.app.AlertDialog.row(name: String): View =
        list.adapter.getView(names().indexOf(name), null, list)

    private fun MainActivity.pick(name: String) {
        val dialog = openList()
        val position = dialog.names().indexOf(name)
        dialog.list.performItemClick(null, position, position.toLong())
        idle()
    }

    private fun MainActivity.selected() = text(R.id.tunings).removeSuffix("  ▾")

    private fun MainActivity.hear(frequency: Double) = repeat(3) { onPitch(frequency) }

    private fun MainActivity.save(name: String, root: View = window.decorView) {
        // let the needle finish moving
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(300))
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun menuChangesTheStringsAndIsRemembered() {
        val activity = open()
        assertEquals(listOf("E", "A", "D", "G", "B", "E"), activity.strings())
        assertEquals("6E", activity.text(R.id.string6))
        assertEquals("1E", activity.text(R.id.string1))
        activity.pick("Open A")
        assertEquals(listOf("E", "A", "E", "A", "C#", "E"), activity.strings())
        assertEquals("Open A", open().selected())
    }

    @Test
    fun everyTuningShowsItsOwnLettersOnTheCircles() {
        val activity = open()
        val expected = listOf( // string 6 to string 1
            "Standard" to "E A D G B E",
            "Half step down" to "D# G# C# F# A# D#",
            "Whole step down" to "D G C F A D",
            "Drop D" to "D A D G B E",
            "Drop C#" to "C# G# C# F# A# D#",
            "Drop C" to "C G C F A D",
            "Open G" to "D G D G B D",
            "Open D" to "D A D F# A D",
            "Open A" to "E A E A C# E",
            "DADGAD" to "D A D G A D",
        )
        assertEquals(expected.map { it.first }, BUILT_IN.take(10).map { it.name })
        for ((name, letters) in expected) {
            activity.pick(name)
            val circles = letters.split(" ").mapIndexed { i, letter -> "${6 - i}$letter" }
            assertEquals(name, circles, pegs.map { activity.text(it) })
        }
    }

    @Test
    fun aHeartPutsATuningAtTheTopOfTheList() {
        val activity = open()
        val dialog = activity.openList()
        assertEquals("Common", dialog.names().first())
        dialog.row("Open C").findViewById<Button>(R.id.favourite).performClick()
        assertEquals(listOf("Favourites", "Open C", "Common"), dialog.names().take(3))
        activity.save("list", dialog.window!!.decorView)
        dialog.dismiss()
        val again = activity.openList()
        assertEquals("Favourites", again.names().first()) // remembered
        again.row("Open C").findViewById<Button>(R.id.favourite).performClick()
        assertEquals("Common", again.names().first())
    }

    @Test
    fun bothDStringsOfDadDadCanBeTicked() {
        val activity = open()
        activity.pick("DAD-DAD")
        repeat(2) {
            repeat(12) { activity.onPitch(null) }
            repeat(8) { activity.onPitch(frequency("D3")) }
        }
        assertTrue(activity.text(R.id.string4).endsWith("✓") && activity.text(R.id.string3).endsWith("✓"))
    }

    @Test
    fun aVeryHighTuningWarnsAsSoonAsItIsChosen() {
        val activity = open()
        activity.pick("All fifths")
        assertTrue(activity.text(R.id.advice).contains("may break"))
    }

    @Test
    fun saysTightenLoosenAndInTune() {
        val activity = open()
        activity.save("idle")
        val content = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
        assertTrue("fits without scrolling", !content.getChildAt(0).canScrollVertically(1))
        activity.hear(frequency("A2") * 0.98)
        assertEquals("A", activity.text(R.id.note))
        assertEquals("▲ Tighten", activity.text(R.id.advice))
        activity.save("too-low")
        activity.hear(frequency("A2") * 1.02)
        assertEquals("▼ Loosen", activity.text(R.id.advice))
        activity.hear(frequency("A2"))
        assertEquals("✓ In tune", activity.text(R.id.advice))
        activity.save("in-tune")
    }

    private fun MainActivity.tapAndWait(id: Int): Button {
        val button = findViewById<Button>(id)
        button.performClick()
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(3)) // the reference note ends
        return button
    }

    @Test
    fun aTappedStringStaysTheTargetWhileItIsBeingTuned() {
        val activity = open()
        val low = activity.tapAndWait(R.id.string6)
        assertTrue(low.isSelected)
        activity.hear(frequency("F#2")) // badly tuned, not clearly any other string
        assertEquals("E", activity.text(R.id.note))
        assertEquals("▼ Loosen", activity.text(R.id.advice))
        low.performClick()
        assertTrue(!low.isSelected)
    }

    @Test
    fun playingAnotherStringMovesOnFromTheTappedOne() {
        val activity = open()
        val five = activity.tapAndWait(R.id.string5)
        activity.hear(frequency("D3") * 0.98) // straight to string 4, a little low
        assertEquals("D", activity.text(R.id.note))
        assertTrue(!five.isSelected)
    }

    @Test
    fun aTappedStringIsReleasedOnceItIsInTune() {
        val activity = open()
        val five = activity.tapAndWait(R.id.string5)
        repeat(8) { activity.onPitch(frequency("A2")) }
        assertTrue(!five.isSelected)
        repeat(12) { activity.onPitch(null) }
        activity.hear(frequency("D3") * 0.89) // string 4, two semitones low
        assertEquals("D", activity.text(R.id.note))
    }

    @Test
    fun customTuningIsSavedSelectedAndCanBeDeleted() {
        val activity = open()
        activity.saveTuning("  Raga  one ", listOf("C2", "G2", "C3", "G3", "C4", "E4"))
        idle()
        assertEquals("★ Raga one", activity.selected())

        val again = open()
        assertEquals(listOf("C", "G", "C", "G", "C", "E"), again.strings())
        again.openList().row("Raga one").findViewById<Button>(R.id.remove).performClick()
        idle()
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()
            .getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        idle()
        assertEquals("Standard", again.selected())
        assertTrue("My tunings" !in again.openList().names())
    }

    @Test
    fun newTuningFormSavesWhatItShows() {
        val activity = open()
        activity.pick("Drop D")
        activity.openList().getButton(android.content.DialogInterface.BUTTON_NEUTRAL).performClick()
        idle()
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()
            .getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        idle()
        assertEquals("★ My tuning 1", activity.selected())
        assertEquals(listOf("D", "A", "D", "G", "B", "E"), activity.strings())
    }

    @Test
    fun newTuningFormWarnsAboutVeryHighNotes() {
        val activity = open()
        activity.openList().getButton(android.content.DialogInterface.BUTTON_NEUTRAL).performClick()
        idle()
        val dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()
        idle()
        val warning = dialog.findViewById<View>(R.id.warning)!!
        assertEquals(View.GONE, warning.visibility)
        val rows = dialog.findViewById<android.view.ViewGroup>(R.id.rows)!!
        val thinnest = rows.getChildAt(rows.childCount - 1).findViewById<Spinner>(R.id.picker)
        thinnest.setSelection(ALL_NOTES.indexOf("A4"))
        idle()
        assertEquals(View.VISIBLE, warning.visibility)
    }

    @Test
    fun eachStringIsTickedWhenInTuneAndAllTunedIsSaid() {
        val activity = open()
        val standard = BUILT_IN.first()
        standard.notes.forEachIndexed { i, note ->
            // a pause between strings, as when a player moves to the next one
            repeat(12) { activity.onPitch(null) }
            repeat(8) { activity.onPitch(frequency(note)) }
            assertTrue(note, activity.findViewById<Button>(pegs[i]).text.endsWith("✓"))
        }
        assertEquals("✓ All strings tuned!", activity.text(R.id.advice))
        activity.save("all-tuned")

        repeat(12) { activity.onPitch(null) }
        activity.hear(frequency("A2") * 0.97) // it slipped
        assertTrue(!activity.findViewById<Button>(R.id.string5).text.endsWith("✓"))
        activity.pick("Drop D")
        assertTrue(pegs.none { activity.findViewById<Button>(it).text.endsWith("✓") })
    }

    @Test
    fun withoutTheMicItAsksForIt() {
        shadowOf(app).denyPermissions(Manifest.permission.RECORD_AUDIO)
        val activity = open()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.allow).visibility)
        assertTrue(activity.text(R.id.advice).contains("microphone"))
    }

    @Test
    @Config(qualifiers = "hi-w568dp-h320dp-land-xhdpi")
    fun hindiOnASmallPhone() {
        val activity = open()
        activity.hear(frequency("G3") * 0.98)
        assertEquals("▲ तार कसें", activity.text(R.id.advice))
        activity.save("hindi-small")
        val content = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
        assertTrue("fits without scrolling", !content.getChildAt(0).canScrollVertically(1))
    }
}
