package app.ada.movil

import android.content.res.ColorStateList
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import app.ada.movil.core.*

// La pantalla con todo junto, el test de transcripción y el selector de Mi día y Hábitos.

private const val DARK = 0xFF1D0A22.toInt()

/** Mi día y Hábitos comparten botón: arriba se elige cuál. */
internal fun MainActivity.both(list: LinearLayout, here: String) { store.dayTab = here; val ids = listOf("dia", "habitos", "numeros"); val at = ids.indexOf(here)
    list.addView(segment(listOf("Mi día", "Hábitos", "Números"), at, Was.tab) { open(ids[it]) }.apply { tag = Turn.TABS }, params().apply { bottomMargin = dp(14) }); Was.tab = at }

/** Un ícono sobre el color de la app. */
internal fun MainActivity.tile(img: Int, side: Int): View = ImageView(this).apply { setImageResource(img); imageTintList = ColorStateList.valueOf(Tint.now.glow); background = round(Tint.alpha(Look.accent, 0x33), side / 3); val p = dp(side / 4); setPadding(p, p, p, p) }

// ---- El test de transcripción ----

internal fun MainActivity.hearing(): View {
    val list = column().apply { setPadding(dp(24), dp(12), dp(24), dp(24)) }; val body = column().apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(16), 0, dp(16)) }
    list.addView(button("Volver", false) { onBackPressed() }, LinearLayout.LayoutParams(-2, -2))
    list.addView(ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = false; addView(body) }, LinearLayout.LayoutParams(-1, 0, 1f))
    val foot = column(); list.addView(foot, params())
    val takes = ArrayList<Ear.Take>(); val words = ArrayList<Pair<String, Ear.Take>>(); var turn = 0
    fun hint(t: String) = label(t, 16f, soft).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
    fun clear() { turn++; AdaService.instance?.stopTeaching(); body.removeAllViews(); foot.removeAllViews() }
    fun apply() { AdaService.instance?.tuneEar() }
    fun pct(n: Int) = "$n de cada 100 palabras"

    lateinit var intro: () -> Unit
    fun learned(l: LinearLayout) { val f = store.earFixes; if (f.isEmpty()) return
        l.addView(label("Lo que corrijo solo", 14f, soft, bold = true), params().apply { topMargin = dp(20) })
        f.reversed().forEach { x -> l.addView(row().apply { minimumHeight = dp(52); addView(column().apply { addView(label(x.meant, 16f, cream)); addView(label("Cuando oigo «${x.heard}»", 14f, soft)) }, LinearLayout.LayoutParams(0, -2, 1f)); addView(button("Quitar", false) { store.earFixes = store.earFixes - x; apply(); intro() }.apply { contentDescription = "Quitar la corrección de ${x.heard}" }) }, params(v = 4)) }
        l.addView(button("Olvidar todo lo aprendido", false) { sure("¿Borro las correcciones y el ritmo que aprendí?") { store.earFixes = emptyList(); store.earPace = 100; store.earScore = -1; apply(); intro() } }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) }) }
    /** Una frase o palabra: la muestra, la escucha y sigue. */
    fun ask(meant: String, at: String, tip: String, got: (List<String>) -> Unit, skip: () -> Unit, finish: () -> Unit) {
        clear(); val t = turn; body.addView(label(at, 15f, soft)); body.addView(label(meant, 28f, cream, bold = true), params(v = 12)); val say = hint(tip); body.addView(say)
        foot.addView(row().apply { addView(button("Saltar", false) { skip() }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(10) }); addView(button("Terminar", false) { finish() }, LinearLayout.LayoutParams(0, -2, 1f)) }, params())
        // Un instante antes de escuchar: si no, agarra el final de la frase anterior.
        fun go(after: Long) { body.postDelayed({ if (screen == "oido" && t == turn) { val ok = AdaService.instance?.read { l -> if (screen != "oido" || t != turn) return@read
            if (l.all { it.isBlank() } || l.maxOf { Ear.score(meant, it) } < 20 && meant.contains(' ')) { say.text = "No la agarré. Leela otra vez, como te sale."; go(300) } else { say.text = "Entendí: «${l[0]}»"; body.postDelayed({ if (screen == "oido" && t == turn) got(l) }, 900) } }; if (ok != true) say.text = "Me dormí en el medio. Volvé y empezá de nuevo." } }, after) }
        go(350)
    }
    fun result() {
        clear(); if (takes.isEmpty() && words.isEmpty()) { intro(); return }
        val pace = if (takes.size >= 4) Ear.best(takes) else store.earPace / 100f; val at = Ear.PACES.indexOfFirst { kotlin.math.abs(it - pace) < 0.02f }.coerceAtLeast(0); val own = words.map { Wake.plain(it.first) }.toSet()
        val new = takes.flatMap { Ear.fixes(it.meant, it.heard[at], own) } + words.mapNotNull { (w, x) -> Ear.own(w, x.heard[at]) }; val all = Ear.merge(store.earFixes, new)
        val before = Ear.percent(takes, 1f); val after = Ear.percent(takes, Ear.PACES[at], all)
        store.earPace = (Ear.PACES[at] * 100 + 0.5f).toInt(); store.earFixes = all; if (takes.isNotEmpty()) store.earScore = after; store.earAt = System.currentTimeMillis(); apply()
        body.addView(label(if (takes.isEmpty()) "Listo, las aprendí" else if (after > before) "Ahora te entiendo mejor" else "Ya te entendía bien", 28f, cream, bold = true))
        if (takes.isNotEmpty()) body.addView(label("Antes: ${pct(before)}.\nAhora: ${pct(after)}.", 18f, cream), params(v = 10))
        body.addView(label((if (at > 0) "Voy a escucharte un poquito más lento de lo que hablás, porque así te agarro mejor. " else "") + (if (new.isNotEmpty()) "Sumé ${if (new.size == 1) "una corrección" else "${new.size} correcciones"}. " else "") + "La cuenta es sobre estas mismas frases; en otras puede variar. No guardé ninguna grabación.", 16f, soft)); learned(body)
        foot.addView(button("Repetir el test", false) { intro() }, params()); foot.addView(button("Listo", true) { open("chat") }, params().apply { topMargin = dp(10) })
    }
    fun word(i: Int, l: List<String>) { if (i >= l.size * 2) { result(); return }; val w = l[i / 2]
        ask(w, if (i % 2 == 0) "Palabra ${i / 2 + 1} de ${l.size}" else "Otra vez", "Decila sola, a tu velocidad. Te escucho…", { h -> words += w to Ear.Take(w, h); word(i + 1, l) }, { word(i / 2 * 2 + 2, l) }, { result() }) }
    fun own() { clear(); body.addView(label("¿Qué palabras te entiendo siempre mal?", 26f, cream, bold = true)); body.addView(label("Nombres, apodos, lugares. Hasta seis, separadas por coma. Si no se te ocurre ninguna, terminá acá.", 16f, soft), params(v = 8))
        val f = field("Joaco, Chascomús, Rappi", store.earWords).apply { contentDescription = "Palabras tuyas" }; body.addView(f, params(v = 8))
        foot.addView(button("Terminar sin palabras", false) { result() }, params()); foot.addView(button("Decirlas", true) { val l = f.text.split(',', '\n', ';').map { it.trim().take(40) }.filter { it.any(Char::isLetter) }.distinct().take(6); store.earWords = l.joinToString(", "); if (l.isEmpty()) result() else word(0, l) }, params().apply { topMargin = dp(10) }) }
    fun phrase(i: Int) { if (i >= Ear.PHRASES.size) { own(); return }
        ask(Ear.PHRASES[i], "Frase ${i + 1} de ${Ear.PHRASES.size}", "Leela como hablás siempre, sin frenar ni marcar. Te escucho…", { h -> takes += Ear.Take(Ear.PHRASES[i], h); phrase(i + 1) }, { phrase(i + 1) }, { own() }) }
    intro = { clear(); takes.clear(); words.clear()
        body.addView(label("Test de transcripción", 28f, cream, bold = true)); body.addView(label("Leés diez frases cortas con tu tonada y a tu velocidad. Comparo lo que entendí con lo que decía, busco a qué ritmo te agarro mejor y aprendo a corregir lo que siempre escribo mal.", 17f, soft), params(v = 10))
        if (store.earScore >= 0) body.addView(label("La última vez entendí ${pct(store.earScore)}.", 16f, cream), params(v = 6)); val say = hint("Son unos dos minutos. Buscá un lugar tranquilo."); body.addView(say); learned(body)
        foot.addView(button("Empezar", true) { if (State.now.phase == Phase.OFF || State.now.phase == Phase.LOADING || AdaService.instance == null) say.text = if (mic()) "Todavía me estoy despertando. Probá en unos segundos." else "Primero dame permiso para usar el micrófono." else { AdaService.instance?.interrupt(); phrase(0) } }, params()) }
    intro(); refresh = {}; return list
}
