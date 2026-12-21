package com.freetuner.guitar

import android.Manifest
import android.content.DialogInterface
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.Button
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowAudioRecord
import java.io.File
import java.time.Duration

// Makes the raw 1920x1080 phone screens for the Play Store page, in build/store. Not a test of behaviour.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w640dp-h360dp-land-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StoreScreenshots {
    @Before
    fun allowMic() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.RECORD_AUDIO)
        ShadowAudioRecord.setSourceProvider {
            object : ShadowAudioRecord.AudioRecordSource {
                override fun readInShortArray(data: ShortArray, offset: Int, size: Int, blocking: Boolean) = 0
            }
        }
    }

    private fun idle() = shadowOf(android.os.Looper.getMainLooper()).idle()

    private fun shot(name: String, root: View) {
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(400)) // let the needle settle
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        val file = File("build/store/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun makeScreens() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idle()
        val screen = activity.window.decorView
        shot("1-main", screen)

        repeat(3) { activity.onPitch(frequency("A2") * 0.985) }
        shot("2-tighten", screen)

        // Open the list with one favourite so the Favourites group shows too.
        activity.findViewById<Button>(R.id.tunings).performClick()
        idle()
        val list = ShadowAlertDialog.getLatestAlertDialog()
        shot("4-tunings", list.window!!.decorView)
        list.getButton(DialogInterface.BUTTON_NEUTRAL).performClick()
        idle()
        val form = ShadowAlertDialog.getLatestAlertDialog()
        idle()
        shot("5-new-tuning", form.window!!.decorView)
        form.dismiss()
        list.dismiss()

        val standard = BUILT_IN.first()
        standard.notes.forEach { note ->
            repeat(12) { activity.onPitch(null) }
            repeat(8) { activity.onPitch(frequency(note)) }
        }
        shot("3-all-tuned", screen)
    }
}
