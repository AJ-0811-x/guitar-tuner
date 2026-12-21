package com.freetuner.guitar

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.TextView

/** The full list of tunings: favourites first, then the player's own, then the built-in groups. */
class TuningList(
    private val context: Context,
    private val custom: List<Tuning>,
    private val selected: Tuning,
    private val onDelete: (Tuning) -> Unit,
) : BaseAdapter() {
    private val prefs = context.getSharedPreferences("tuner", Context.MODE_PRIVATE)
    private val inflater = LayoutInflater.from(context)
    private var rows = build() // a String is a group heading, a Tuning is a choice

    private fun favourites() = prefs.getStringSet("favourites", emptySet())!!

    private fun build(): List<Any> {
        val favourites = favourites()
        val all = listOf(R.string.group_mine to custom) + GROUPS
        val liked = R.string.group_favourites to all.flatMap { it.second }.filter { it.name in favourites }
        return (listOf(liked) + all).filter { it.second.isNotEmpty() }
            .flatMap { (title, tunings) -> listOf<Any>(context.getString(title)) + tunings }
    }

    override fun getCount() = rows.size
    override fun getItem(position: Int) = rows[position]
    override fun getItemId(position: Int) = position.toLong()
    override fun getViewTypeCount() = 2
    override fun getItemViewType(position: Int) = if (rows[position] is Tuning) 1 else 0
    override fun areAllItemsEnabled() = false
    override fun isEnabled(position: Int) = rows[position] is Tuning

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val item = rows[position]
        if (item !is Tuning) {
            val heading = convertView ?: inflater.inflate(R.layout.tuning_header, parent, false)
            (heading as TextView).text = item as String
            return heading
        }
        val view = convertView ?: inflater.inflate(R.layout.tuning_row, parent, false)
        val title = view.findViewById<TextView>(R.id.title)
        title.text = if (item == selected) "${item.name}  ✓" else item.name
        title.setTextColor(context.getColor(if (item == selected) R.color.good else R.color.text))
        val letters = item.notes.joinToString(" ") { it.dropLast(1) }
        view.findViewById<TextView>(R.id.letters).text = if (mayBreakStrings(item.notes)) "$letters  ⚠" else letters

        val liked = item.name in favourites()
        view.findViewById<Button>(R.id.favourite).apply {
            text = if (liked) "♥" else "♡"
            setTextColor(context.getColor(if (liked) R.color.off else R.color.quiet))
            isSelected = liked
            contentDescription = context.getString(R.string.favourite, item.name)
            setOnClickListener {
                val kept = favourites()
                prefs.edit().putStringSet("favourites", if (liked) kept - item.name else kept + item.name).apply()
                rows = build()
                notifyDataSetChanged()
            }
        }
        view.findViewById<Button>(R.id.remove).apply {
            visibility = if (item in custom) View.VISIBLE else View.GONE
            text = "✕"
            setTextColor(context.getColor(R.color.quiet))
            contentDescription = context.getString(R.string.delete_named, item.name)
            setOnClickListener { onDelete(item) }
        }
        return view
    }
}
