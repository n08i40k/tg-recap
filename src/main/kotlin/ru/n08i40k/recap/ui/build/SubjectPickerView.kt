package ru.n08i40k.recap.ui.build

import android.annotation.SuppressLint
import android.content.Context
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.RecyclerListView
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.recap.RecapSubject
import ru.n08i40k.recap.recap.SubjectOption
import ru.n08i40k.recap.util.dp

@SuppressLint("ViewConstructor", "NotifyDataSetChanged")
internal class SubjectPickerView(
    context: Context,
    private val account: SubjectOption,
    onPicked: (RecapSubject) -> Unit
) : LinearLayout(context) {
    private companion object {
        const val SIDE = 20
        const val MAX_HEIGHT = 620
    }

    private var options: List<SubjectOption>? = null
    private var shown = listOf(account)
    private var showsChannels = false

    private val chips = LinearLayout(context)
    private val emptyText =
        sheetText(context, Strings.build_subject_empty(), 15f, Theme.key_dialogTextGray3).apply {
            gravity = Gravity.CENTER
            visibility = GONE
        }

    private val search: EditText = EditTextBoldCursor(context).apply {
        textSize = 16f
        hint = Strings.build_subject_search()
        background = sheetSurface(radius = 22)
        inputType = InputType.TYPE_CLASS_TEXT
        imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
        setHintTextColor(Theme.getColor(Theme.key_dialogTextGray3))
        setCursorColor(Theme.getColor(Theme.key_featuredStickers_addButton))
        setPadding(dp(18), 0, dp(18), 0)
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit

            override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) = Unit

            override fun afterTextChanged(text: Editable?) =
                refresh()
        })
    }

    private val adapter = object : RecyclerListView.SelectionAdapter() {
        override fun getItemCount(): Int =
            shown.size

        override fun isEnabled(holder: RecyclerView.ViewHolder): Boolean =
            true

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val row = SubjectRowView(context).apply {
                setPadding(dp(SIDE), 0, dp(SIDE), 0)
                layoutParams = RecyclerView.LayoutParams(-1, dp(SubjectRowView.HEIGHT))
            }

            return RecyclerListView.Holder(row)
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) =
            (holder.itemView as SubjectRowView).show(shown[position])
    }

    private val list = RecyclerListView(context).apply {
        layoutManager = LinearLayoutManager(context)
        adapter = this@SubjectPickerView.adapter
        setOnItemClickListener { _, position -> shown.getOrNull(position)?.let { onPicked(it.subject) } }
    }

    init {
        orientation = VERTICAL
        setPadding(0, dp(20), 0, 0)

        addView(
            sheetText(context, Strings.build_subject_title(), 24f, Theme.key_dialogTextBlack, isBold = true),
            sideParams(bottom = 14)
        )
        addView(search, sideParams(bottom = 12, height = dp(44)))

        chips.visibility = GONE
        addView(chips, sideParams(bottom = 8, height = dp(36)))

        val content = FrameLayout(context).apply {
            addView(list)
            addView(emptyText, FrameLayout.LayoutParams(-1, dp(120)))
        }

        addView(content, LayoutParams(-1, 0, 1f))
    }

    // высота постоянная, чтобы лист не прыгал во время поиска
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val available = MeasureSpec.getSize(heightMeasureSpec)
            .takeIf { MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED }
            ?: Int.MAX_VALUE

        super.onMeasure(
            widthMeasureSpec,
            MeasureSpec.makeMeasureSpec(minOf(available, dp(MAX_HEIGHT)), MeasureSpec.EXACTLY)
        )
    }

    fun show(options: List<SubjectOption>, showsChannels: Boolean) {
        this.options = options
        this.showsChannels = showsChannels
        refresh()
    }

    private fun refresh() {
        val query = search.text.toString().trim()
        val options = options.orEmpty()

        val (channels, people) = options.partition { it.subject is RecapSubject.Channel }

        shown =
            if (query.isEmpty())
                listOf(account) + if (showsChannels) channels else people
            else
                options.filter { it.matches(query) }

        showChips(isVisible = query.isEmpty() && channels.isNotEmpty())
        emptyText.visibility = if (shown.isEmpty() && this.options != null) VISIBLE else GONE

        adapter.notifyDataSetChanged()
        list.scrollToPosition(0)
    }

    private fun showChips(isVisible: Boolean) {
        chips.visibility = if (isVisible) VISIBLE else GONE
        chips.removeAllViews()

        val tabs = listOf(false to Strings.build_subject_people(), true to Strings.build_subject_channels())

        for ((isChannels, title) in tabs) {
            val chip = sheetChip(context, title, isSelected = isChannels == showsChannels) {
                showsChannels = isChannels
                refresh()
            }

            chips.addView(chip, LayoutParams(-2, -1).apply { rightMargin = dp(8) })
        }
    }

    private fun sideParams(bottom: Int, height: Int = -2) =
        LayoutParams(-1, height).apply { setMargins(dp(SIDE), 0, dp(SIDE), dp(bottom)) }
}
