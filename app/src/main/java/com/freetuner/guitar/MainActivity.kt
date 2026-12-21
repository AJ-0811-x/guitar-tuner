package com.freetuner.guitar

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Spinner
import android.widget.TextView
import kotlin.math.abs

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("tuner", MODE_PRIVATE) }
    private val tone = Tone()
    private val mic = Microphone { pitch -> runOnUiThread { onPitch(pitch) } }

    private val menu by lazy { findViewById<Button>(R.id.tunings) }
    private val note by lazy { findViewById<TextView>(R.id.note) }
    private val advice by lazy { findViewById<TextView>(R.id.advice) }
    private val meter by lazy { findViewById<MeterView>(R.id.meter) }
    private val headstock by lazy { findViewById<HeadstockView>(R.id.headstock) }
    private val buttons by lazy { // thickest string first
        listOf(R.id.string6, R.id.string5, R.id.string4, R.id.string3, R.id.string2, R.id.string1)
            .map { findViewById<Button>(it) }
    }
    private val done = BooleanArray(6) // strings that have been brought in tune
    private var steady = 0 // readings in a row that were in tune on steadyString
    private var steadyString = -1

    private var tunings = listOf<Tuning>()
    private var tuning = BUILT_IN.first()
    private var locked = -1 // string chosen by tapping; -1 = find it from the sound
    private val recent = ArrayDeque<Double>()
    private var quiet = 0
    private var mutedUntil = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.main)

        buttons.forEachIndexed { i, button -> button.setOnClickListener { tap(i) } }
        findViewById<Button>(R.id.help).setOnClickListener {
            AlertDialog.Builder(this).setMessage(R.string.how_to_steps).setPositiveButton(R.string.got_it, null).show()
        }
        menu.setOnClickListener { showList() }
        findViewById<Button>(R.id.allow).setOnClickListener { askForMic() }
        loadMenu(prefs.getString("selected", null))
        if (!micAllowed() && !prefs.getBoolean("useSettings", false)) {
            // Say why before Android asks. Only on a fresh start, so turning the phone does not show it twice.
            if (savedInstanceState != null) return
            AlertDialog.Builder(this)
                .setMessage(R.string.mic_needed)
                .setCancelable(false)
                .setPositiveButton(R.string.got_it) { _, _ -> requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), MIC) }
                .show()
        }
    }

    override fun onResume() {
        super.onResume()
        listen()
    }

    override fun onPause() {
        mic.stop()
        tone.stop()
        super.onPause()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (requestCode != MIC) return
        // Android stops asking after two "no" answers; only the phone's settings can change it then.
        if (grantResults.firstOrNull() != PackageManager.PERMISSION_GRANTED &&
            !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
        ) {
            prefs.edit().putBoolean("useSettings", true).apply()
        }
        listen()
    }

    private fun micAllowed() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun askForMic() {
        when {
            micAllowed() -> listen()
            prefs.getBoolean("useSettings", false) ->
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            else -> requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), MIC)
        }
    }

    private fun listen() {
        val listening = micAllowed() && mic.start()
        findViewById<View>(R.id.allow).visibility = if (listening) View.GONE else View.VISIBLE
        if (!listening) {
            advice.setText(if (micAllowed()) R.string.mic_busy else R.string.mic_needed)
        } else if (note.text.isEmpty()) {
            advice.setText(R.string.pluck)
        }
    }

    private fun customTunings() = prefs.getString("custom", "")!!.lines().mapNotNull(Tuning::decode)

    private fun loadMenu(selected: String?) {
        tunings = BUILT_IN + customTunings()
        choose(tunings.firstOrNull { it.encode() == selected } ?: tunings.first())
    }

    private fun title(chosen: Tuning) = (if (chosen in BUILT_IN) "" else "★ ") + chosen.name

    /** Everything about tunings lives in one list, so the screen stays clear. */
    private fun showList() {
        val list = ListView(this).apply {
            id = android.R.id.list
            divider = null
        }
        val dialog = AlertDialog.Builder(this)
            .setView(list)
            .setNeutralButton(R.string.add_tuning) { _, _ -> editTuning() }
            .setNegativeButton(R.string.cancel, null)
            .create()
        val rows = TuningList(this, customTunings(), tuning) {
            dialog.dismiss()
            confirmDelete(it)
        }
        list.adapter = rows
        list.setOnItemClickListener { _, _, position, _ ->
            choose(rows.getItem(position) as Tuning)
            dialog.dismiss()
        }
        dialog.show()
        // The whole screen, in the app's own colour: held sideways, a small box shows only three rows.
        dialog.window?.apply {
            setBackgroundDrawableResource(R.color.background)
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
    }

    private fun choose(chosen: Tuning) {
        if (chosen != tuning) {
            locked = -1
            done.fill(false)
        }
        val changed = chosen != tuning
        tuning = chosen
        if (changed) clearReading()
        prefs.edit().putString("selected", chosen.encode()).apply()
        menu.text = "${title(chosen)}  ▾"
        buttons.indices.forEach(::label)
        mark(locked)
    }

    private fun label(string: Int) {
        val name = tuning.notes[string]
        val tick = if (done[string]) "\n✓" else "" // its own line, so "6C#" still fits a small circle
        buttons[string].text = "${6 - string}${name.dropLast(1)}$tick"
        buttons[string].contentDescription = getString(R.string.string_description, 6 - string, name) + tick
    }

    /** Ticks a string after it has stayed in tune for a moment; takes the tick away if it has drifted well off. */
    private fun track(string: Int, off: Double) {
        if (abs(off) <= MeterView.IN_TUNE) {
            steady = if (string == steadyString) steady + 1 else 1
            steadyString = string
            if (steady >= 4 && locked == string) locked = -1 // done with the tapped string; follow the next one
            if (steady >= 4 && !done[string]) {
                done[string] = true
                label(string)
                note.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }
        } else {
            steady = 0
            if (done[string] && abs(off) > 15) {
                done[string] = false
                label(string)
            }
        }
    }

    private fun mark(active: Int) {
        headstock.active = active
        buttons.forEachIndexed { i, button ->
            button.backgroundTintList = ColorStateList.valueOf(getColor(if (i == active) R.color.chosen else R.color.button))
            button.isSelected = i == locked
            // green on the green highlight is hard to read, so the lit button stays white
            button.setTextColor(getColor(if (done[i] && i != active) R.color.good else R.color.text))
        }
    }

    private fun tap(string: Int) {
        clearReading()
        if (locked == string) {
            locked = -1
        } else {
            locked = string
            val name = tuning.notes[string]
            note.text = name.dropLast(1)
            tone.play(frequency(name))
            mutedUntil = SystemClock.elapsedRealtime() + TONE_MS + 200 // do not tune to our own sound
        }
        mark(locked)
    }

    private fun clearReading() {
        recent.clear()
        note.text = ""
        note.setTextColor(getColor(R.color.text))
        meter.show(null)
        advice.setText(if (mayBreakStrings(tuning.notes)) R.string.may_break else R.string.pluck)
    }

    internal fun onPitch(pitch: Double?) {
        if (SystemClock.elapsedRealtime() < mutedUntil) return
        if (pitch == null) {
            // the last reading stays on screen; a new pluck after a pause starts fresh
            if (++quiet > 10) recent.clear()
            return
        }
        quiet = 0
        recent.addLast(pitch)
        if (recent.size > 5) recent.removeFirst()
        if (recent.size < 3) return
        val heard = recent.sorted()[recent.size / 2]

        // A tapped string is the target only while it is being played: a clear note of another string moves on.
        // Two strings on the same note (DAD-DAD): move to the one not yet ticked.
        val closest = tuning.closestString(heard)
        val nearest = tuning.notes.indices.firstOrNull { !done[it] && tuning.notes[it] == tuning.notes[closest] } ?: closest
        val other = tuning.notes[nearest]
        if (locked >= 0 && other != tuning.notes[locked] && abs(cents(heard, frequency(other))) < 100) locked = -1
        val string = if (locked >= 0) locked else nearest
        val target = tuning.notes[string]
        val off = cents(heard, frequency(target))
        val good = abs(off) <= MeterView.IN_TUNE
        val color = getColor(if (good) R.color.good else R.color.off)
        note.text = target.dropLast(1)
        note.setTextColor(color)
        meter.show(off)
        track(string, off)
        advice.setText(
            when {
                good && done.all { it } -> R.string.all_tuned
                good -> R.string.in_tune
                off < 0 -> R.string.tighten
                else -> R.string.loosen
            },
        )
        mark(string)
    }

    private fun editTuning() {
        val form = layoutInflater.inflate(R.layout.new_tuning, null) as ViewGroup
        val rows = form.findViewById<LinearLayout>(R.id.rows)
        val pickers = tuning.notes.mapIndexed { i, current ->
            val row = layoutInflater.inflate(R.layout.note_row, rows, false)
            row.findViewById<TextView>(R.id.label).text = getString(R.string.string_number, 6 - i)
            rows.addView(row)
            row.findViewById<Spinner>(R.id.picker).apply {
                adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, ALL_NOTES)
                setSelection(ALL_NOTES.indexOf(current))
            }
        }
        val warning = form.findViewById<View>(R.id.warning)
        val check = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val high = mayBreakStrings(pickers.map { it.selectedItem as String })
                warning.visibility = if (high) View.VISIBLE else View.GONE
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        pickers.forEach { it.onItemSelectedListener = check }
        AlertDialog.Builder(this)
            .setTitle(R.string.new_tuning)
            .setView(form)
            .setPositiveButton(R.string.save) { _, _ ->
                saveTuning(form.findViewById<EditText>(R.id.name).text.toString(), pickers.map { it.selectedItem as String })
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** Adds a custom tuning, replacing one with the same name, and switches to it. */
    internal fun saveTuning(name: String, notes: List<String>) {
        val custom = customTunings()
        val clean = name.replace(Regex("\\s+"), " ").trim().ifEmpty { getString(R.string.my_tuning, custom.size + 1) }
        val added = Tuning(clean, notes)
        keep(custom.filterNot { it.name == clean } + added, added.encode())
    }

    private fun confirmDelete(doomed: Tuning) {
        AlertDialog.Builder(this)
            .setMessage(getString(R.string.delete_question, doomed.name))
            .setPositiveButton(R.string.delete) { _, _ ->
                keep(customTunings() - doomed, if (doomed == tuning) null else tuning.encode())
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun keep(custom: List<Tuning>, selected: String?) {
        prefs.edit().putString("custom", custom.joinToString("\n") { it.encode() }).apply()
        loadMenu(selected)
    }

    private companion object {
        const val MIC = 1
    }
}
