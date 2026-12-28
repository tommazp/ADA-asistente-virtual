package app.ada.movil

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.*
import android.view.View
import app.ada.movil.core.Signs

/** Negritas, listas y enlaces de una respuesta, en un solo texto para poder dibujarlo mientras llega. */
object Rich {
    private val INLINE = Regex("\\[([^\\]]+)]\\((https?://[^)\\s]+)\\)|\\*\\*(.+?)\\*\\*|`([^`]+)`|(?<![\\w*])\\*([^*\\n]+)\\*(?![\\w*])")
    private val ITEM = Regex("^\\s*(\\d+[.)]|[-*•])\\s+(.*)$")

    /** [exact]: es un documento y va tal cual está escrito, con los títulos más grandes. */
    fun of(text: String, indent: Int, mark: Int, link: Int, exact: Boolean = false, open: (String) -> Unit): CharSequence {
        fun show(s: String) = if (exact) s else Signs.show(s)
        val out = SpannableStringBuilder()
        var code = false
        for (raw in text.trim('\n', '\r').trimEnd().lines()) {
            if (raw.trimStart().startsWith("```")) { code = !code; continue }
            val line = raw.trimEnd(); if (out.isNotEmpty()) out.append('\n')
            // Código o un dibujo de letras: letra pareja y sin tocar los espacios.
            if (code) { val from = out.length; out.append(line.ifEmpty { " " }); out.setSpan(TypefaceSpan("monospace"), from, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(RelativeSizeSpan(0.78f), from, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); continue }
            val head = Regex("^#{1,6}\\s+(.*)$").find(line); val item = ITEM.find(line); val from = out.length
            if (item != null) {
                val m = item.groupValues[1].let { if (it[0].isDigit()) it.dropLast(1) + "." else "•" }
                out.append(m).append('\t')
                out.setSpan(ForegroundColorSpan(mark), from, from + m.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(StyleSpan(Typeface.BOLD), from, from + m.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                inline(out, show(item.groupValues[2]), link, open)
                out.setSpan(LeadingMarginSpan.Standard(0, indent), from, out.length, Spanned.SPAN_INCLUSIVE_EXCLUSIVE); out.setSpan(TabStopSpan.Standard(indent), from, out.length, Spanned.SPAN_INCLUSIVE_EXCLUSIVE)
            } else if (head != null) { inline(out, show(head.groupValues[1]), link, open); out.setSpan(StyleSpan(Typeface.BOLD), from, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                if (exact) out.setSpan(RelativeSizeSpan(when (line.trimStart().takeWhile { it == '#' }.length) { 1 -> 1.5f; 2 -> 1.3f; 3 -> 1.15f; else -> 1.05f }), from, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
            else inline(out, show(line), link, open)
        }
        return out
    }

    private fun inline(out: SpannableStringBuilder, s: String, link: Int, open: (String) -> Unit) {
        var at = 0
        for (m in INLINE.findAll(s)) {
            out.append(s, at, m.range.first); at = m.range.last + 1; val from = out.length; val g = m.groupValues
            fun span(what: Any) = out.setSpan(what, from, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            when {
                g[2].isNotEmpty() -> { out.append(g[1]); span(object : ClickableSpan() { override fun onClick(v: View) = open(g[2]); override fun updateDrawState(p: android.text.TextPaint) { p.color = link; p.isUnderlineText = true } }) }
                g[3].isNotEmpty() -> { out.append(g[3]); span(StyleSpan(Typeface.BOLD)) }
                g[4].isNotEmpty() -> { out.append(g[4]); span(TypefaceSpan("monospace")) }
                else -> { out.append(g[5]); span(StyleSpan(Typeface.ITALIC)) }
            }
        }
        out.append(s, at, s.length)
    }
}

/** Pone los botoncitos uno al lado del otro y baja de renglón cuando no entran. */
class Flow(c: android.content.Context, private val gap: Int) : android.view.ViewGroup(c) {
    private fun place(width: Int, put: Boolean): Int {
        var x = 0; var y = 0; var tall = 0
        for (i in 0 until childCount) { val v = getChildAt(i); if (v.visibility == View.GONE) continue
            if (x > 0 && x + v.measuredWidth > width) { x = 0; y += tall + gap; tall = 0 }
            if (put) v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight)
            x += v.measuredWidth + gap; tall = maxOf(tall, v.measuredHeight) }
        return y + tall
    }
    override fun onMeasure(w: Int, h: Int) { val width = MeasureSpec.getSize(w); for (i in 0 until childCount) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED); setMeasuredDimension(width, place(width, false)) }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) { place(r - l, true) }
}
