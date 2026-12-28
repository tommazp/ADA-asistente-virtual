package app.ada.movil

import android.app.AlertDialog
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.text.InputType
import android.view.*
import android.view.inputmethod.EditorInfo
import android.widget.*
import app.ada.movil.core.*
import app.ada.movil.core.llm.CloudError
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

// Pantallas de imágenes, voces, personalidad y equipos.

// ---- Imágenes ----

private val decoding = Executors.newFixedThreadPool(2)

/** Una imagen guardada, recortada para llenar su lugar. Se lee aparte para no trabar la pantalla. */
internal fun MainActivity.picture(name: String, side: Int, corner: Int = 18, open: () -> Unit) = ImageView(this).apply {
    scaleType = ImageView.ScaleType.CENTER_CROP; background = round(0xFF362D45.toInt(), corner); clipToOutline = true; foreground = ripple(round(0, corner)); setOnClickListener { open() }
    val about = mind.photos.origin(name).second; contentDescription = if (about.isBlank()) "Ver imagen" else "Ver imagen: $about"
    decoding.execute { val b = mind.photos.bitmap(name, side); post { if (b != null) setImageBitmap(b) else { scaleType = ImageView.ScaleType.CENTER; setImageResource(R.drawable.ic_image); contentDescription = "La imagen ya no está" } } }
}

internal fun MainActivity.gallery(names: List<String>): View = column().apply {
    if (names.size == 1) addView(picture(names[0], dp(300)) { look(names, 0) }, LinearLayout.LayoutParams(-1, dp(200)))
    else names.chunked(2).forEachIndexed { r, two -> addView(row().apply { two.forEachIndexed { k, n -> addView(picture(n, dp(150)) { look(names, r * 2 + k) }, LinearLayout.LayoutParams(0, dp(if (names.size == 2) 150 else 124), 1f).apply { if (k == 0 && two.size == 2) rightMargin = dp(6) }) } }, params().apply { if (r > 0) topMargin = dp(6) }) }
}

private fun MainActivity.full(fill: FrameLayout.(Dialog) -> Unit): Dialog {
    val d = Dialog(this, android.R.style.Theme_Material_NoActionBar); val f = FrameLayout(this).apply { setBackgroundColor(ink); fitsSystemWindows = true }
    f.fill(d); d.setContentView(f); d.window!!.run { setLayout(-1, -1); setBackgroundDrawable(android.graphics.drawable.ColorDrawable(ink)) }; d.show(); return d
}

internal fun MainActivity.look(names: List<String>, first: Int) {
    var at = first; val img = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }; val about = label("", 15f, soft).apply { maxLines = 3; ellipsize = android.text.TextUtils.TruncateAt.END }; val bar = row()
    fun draw() { val n = names[at]; val (page, text) = mind.photos.origin(n); img.setImageBitmap(mind.photos.bitmap(n, resources.displayMetrics.widthPixels)); img.contentDescription = text.ifBlank { "Imagen ${at + 1} de ${names.size}" }; about.text = text; about.visibility = if (text.isBlank()) View.GONE else View.VISIBLE
        bar.removeAllViews(); if (names.size > 1) { bar.addView(icon(R.drawable.ic_back, "Anterior") { at = (at + names.size - 1) % names.size; draw() }, square(48)); bar.addView(label("${at + 1} de ${names.size}", 15f, soft)); bar.addView(icon(R.drawable.ic_next, "Siguiente") { at = (at + 1) % names.size; draw() }, square(48)) }
        bar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f)); if (page.startsWith("https://")) bar.addView(button("De dónde salió", false) { go(Intent(Intent.ACTION_VIEW, Uri.parse(page))) }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) })
        bar.addView(button("Compartir", false) { val u = mind.photos.uri(n); go(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri("", u) }, null)) }) }
    full { d ->
        addView(img, FrameLayout.LayoutParams(-1, -1).apply { setMargins(0, dp(64), 0, dp(130)) })
        addView(icon(R.drawable.ic_close, "Cerrar") { d.dismiss() }, FrameLayout.LayoutParams(dp(52), dp(52), Gravity.TOP or Gravity.END).apply { setMargins(dp(8), dp(8), dp(8), dp(8)) })
        addView(column().apply { addView(about, params(v = 4)); addView(bar, params()) }, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(dp(16), 0, dp(16), dp(16)) }); draw()
    }
}

// ---- Voces ----

internal fun MainActivity.voiceName(): String { val v = store.voice
    return if (v.isEmpty()) Packs.first(File(filesDir, "voces"))?.let { Packs.parse(it)?.second?.name } ?: "Del teléfono" else Packs.parse(v)?.second?.name ?: if (v.startsWith("tel:")) "Del teléfono" else store.voiceLabel.ifEmpty { "ElevenLabs" } }

/** Qué voz se está bajando y cuánto va. Sobrevive a cambiar de pantalla. */
private object Getting { @Volatile var id: String? = null; @Volatile var part = 0f; @Volatile var cancel = false; @Volatile var error: Pair<String, String>? = null }

internal fun MainActivity.voices(): View = page("Voces", "Tocá una para elegirla y escucharla.") {
    val dir = File(filesDir, "voces"); val now = store.voice.ifEmpty { Packs.first(dir).orEmpty() }
    fun use(v: String, name: String = "") { store.voice = v; store.voiceLabel = name; if (mic() && store.on) AdaService.send(this@voices, AdaService.SAMPLE) else toast("Despertame para escucharla"); open("voces") }
    fun group(fill: LinearLayout.() -> Unit) = addView(column().apply { background = round(panel, 24); setPadding(dp(6), dp(6), dp(6), dp(6)); fill() }, params())

    addView(label("Las que se bajan son gratis y sin vencimiento: hablo sin internet, sin clave y sin límite. Conviene bajarlas con wifi.", 15f, soft), params())
    makeVoice(this)
    for (style in Packs.Style.entries) { section(style.title); addView(label(style.about, 14f, soft), params().apply { bottomMargin = dp(8) })
    for (p in Packs.all.filter { it.style == style }) {
        val have = Packs.installed(dir, p); val busy = Getting.id == p.id
        group {
            val state = label(if (busy) "Bajando…" else if (have) "Lista" else "${p.mb} MB", 14f, soft).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
            addView(row().apply { setPadding(dp(12), dp(4), dp(4), dp(4)); minimumHeight = dp(56)
                addView(column().apply { addView(label(p.title, 17f, cream, bold = true)); addView(state) }, LinearLayout.LayoutParams(0, -2, 1f))
                if (busy) addView(button("Cancelar", false) { Getting.cancel = true })
                else if (have) addView(button("Borrar", false) { File(dir, p.id).deleteRecursively(); if (now.startsWith("local:${p.id}:")) store.voice = Packs.first(dir) ?: ""; if (mic() && store.on) AdaService.send(this@voices, AdaService.CONFIG); open("voces") }.apply { contentDescription = "Borrar ${p.title}" })
                else addView(button("Bajar", true) { fetch(dir, p) }.apply { contentDescription = "Bajar ${p.title}"; isEnabled = Getting.id == null; alpha = if (isEnabled) 1f else 0.5f })
            })
            Getting.error?.takeIf { it.first == p.id }?.let { addView(label(it.second, 15f, bad), params(h = 12, v = 4)) }
            if (busy) { val bar = ProgressBar(this@voices, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000; progressTintList = android.content.res.ColorStateList.valueOf(gold) }; addView(bar, params(h = 12, v = 8))
                val tick = object : Runnable { override fun run() { if (Getting.id != p.id || screen != "voces") return; bar.progress = (Getting.part * 1000).toInt(); state.text = "Bajando… ${(Getting.part * 100).toInt()} %"; bar.postDelayed(this, 300) } }; bar.post(tick) }
            for (s in p.speakers) { val v = Packs.voice(p, s); if (have) addView(option(s.name, s.about, v == now) { use(v) }) else if (p.speakers.size > 1) addView(label("${s.name}: ${s.about}", 15f, soft), params(h = 12, v = 3)) }
        }
        addView(View(this@voices), LinearLayout.LayoutParams(1, dp(10)))
    } }

    val key = store.voiceKey.isNotEmpty(); val mine = column(); val slot = column(); addView(slot, params())
    // Solo las hechas en la cuenta propia: las demás vencen o son pagas.
    if (key) Thread { val l = ElevenLabs({ store.voiceKey }, store.testServer ?: ElevenLabs.BASE).mine().orEmpty()
        runOnUiThread { if (screen == "voces" && l.isNotEmpty()) { slot.section("Hechas por vos en ElevenLabs"); slot.addView(label("Gastan los créditos de tu cuenta y necesitan internet.", 14f, soft), params().apply { bottomMargin = dp(8) }); slot.addView(mine.apply { background = round(panel, 24); setPadding(dp(6), dp(6), dp(6), dp(6)) }, params()); l.forEach { v -> mine.addView(option(v.name, v.about, v.id == now) { use(v.id, v.name.substringBefore(" - ")) }) } } } }.start()

    section("Instantáneas, básicas"); addView(label("Las que trae el teléfono. Arrancan al toque, no ocupan nada y suenan más a robot.", 14f, soft), params().apply { bottomMargin = dp(8) }); val own = column(); group { addView(own) }; own.addView(label("Buscando…", 15f, soft), params(h = 12, v = 12))
    Thread { val l = AdaService.instance?.phoneVoices().orEmpty(); runOnUiThread { if (screen == "voces") { own.removeAllViews()
        if (l.isEmpty()) own.addView(label(if (AdaService.instance == null) "Despertame para verlas." else "No hay ninguna en español.", 15f, soft), params(h = 12, v = 12))
        l.forEach { (id, t) -> own.addView(option(t, "", "tel:$id" == now) { use("tel:$id") }) } } } }.start()
    addView(label("Android no dice cuáles son de mujer, así que hay que probarlas.", 14f, soft), params(v = 8))
    addView(label("Voces bajadas: " + Packs.all.joinToString("; ") { it.credit } + ". Motor: sherpa-onnx.", 13f, soft), params(v = 14))
    refresh = {}
}

/** La voz que se está inventando. Sobrevive a cambiar de pantalla. */
internal object Making { @Volatile var busy = false; @Volatile var error = ""; @Volatile var drafts = emptyList<ElevenLabs.Draft>(); @Volatile var about = ""; @Volatile var pick = 0; @Volatile var own = ""
    const val SAMPLE = "¿Qué onda? Acá estoy. Decime qué necesitás y lo vemos juntos. Mañana arrancás tarde, así que podés dormir un rato más. Pero no te me acostumbres, eh."
    private const val BASE = "Argentine woman from Buenos Aires in her late twenties, speaking Rioplatense Spanish with natural porteño intonation. Close, conversational phone-call delivery with varied intonation, like a real friend picking up. Studio quality, no background noise. "
    val styles = listOf(Triple("Pícara y cercana", "rápida, con humor y calidez", BASE + "Warm, quick-witted and playful, with a smile in the voice and a touch of dry humor. Medium pitch, lively pace."),
        Triple("Tranquila y cálida", "suave, segura, sin apuro", BASE + "Calm, warm and reassuring, slightly husky, low-medium pitch, relaxed but not slow."),
        Triple("Enérgica y directa", "clara, despierta, al grano", BASE + "Bright, energetic and confident, crisp diction, medium-high pitch, brisk pace."))
    fun words() = if (pick < styles.size) styles[pick].third else own
    private var track: android.media.AudioTrack? = null
    fun play(b: ByteArray) { hush(); track = runCatching { android.media.AudioTrack.Builder().setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setAudioFormat(android.media.AudioFormat.Builder().setSampleRate(ElevenLabs.RATE).setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT).setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).build())
        .setTransferMode(android.media.AudioTrack.MODE_STATIC).setBufferSizeInBytes(b.size and 1.inv()).build().apply { write(b, 0, b.size and 1.inv()); play() } }.getOrNull() }
    fun hush() { runCatching { track?.stop(); track?.release() }; track = null }
}

private fun many(n: Int) = java.text.NumberFormat.getIntegerInstance(java.util.Locale("es", "AR")).format(n)

/** Una voz única para ADA, inventada en la cuenta de ElevenLabs de la persona. */
private fun MainActivity.makeVoice(body: LinearLayout) = with(body) {
    section("Una voz única")
    if (store.voiceKey.isEmpty()) {
        addView(label("La más parecida a una persona. Se crea en tu cuenta gratis de ElevenLabs, que da unos minutos de voz por mes. Cuando se terminan, sigo con la que tengas bajada.", 14f, soft), params().apply { bottomMargin = dp(8) })
        addView(button("Conectar ElevenLabs", true) { open("conexiones") }, params(v = 4)); return@with
    }
    val left = label("Crear tres para elegir gasta unos ${Making.SAMPLE.length} créditos o más de tu cuenta.", 14f, soft); addView(left, params().apply { bottomMargin = dp(8) })
    Thread { val c = ElevenLabs({ store.voiceKey }, store.testServer ?: ElevenLabs.BASE).credits() ?: return@Thread; runOnUiThread { if (screen == "voces") left.text = "Te quedan ${many(c.first)} de ${many(c.second)} créditos este mes. " + left.text } }.start()
    addView(column().apply { background = round(panel, 24); setPadding(dp(6), dp(6), dp(6), dp(6))
        if (Making.drafts.isEmpty()) {
            Making.styles.forEachIndexed { i, s -> addView(option(s.first, s.second, Making.pick == i) { if (!Making.busy) { Making.pick = i; open("voces") } }) }
            addView(option("Como yo la imagino", Making.own.ifEmpty { "la describís con tus palabras" }, Making.pick == Making.styles.size) { if (!Making.busy) describe() })
        } else Making.drafts.forEachIndexed { i, d ->
            addView(row().apply { setPadding(dp(12), dp(4), dp(4), dp(4)); minimumHeight = dp(56); addView(label("Voz ${i + 1}", 17f, cream, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
                addView(button("Escuchar", false) { Making.play(d.audio) }.apply { contentDescription = "Escuchar la voz ${i + 1}" }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) })
                addView(button("Elegir", true) { adopt(d) }.apply { contentDescription = "Elegir la voz ${i + 1}"; isEnabled = !Making.busy; alpha = if (isEnabled) 1f else 0.5f }) })
        }
    }, params())
    if (Making.error.isNotEmpty()) addView(label(Making.error, 15f, bad), params(v = 6))
    addView(button(if (Making.busy) "Un momento…" else if (Making.drafts.isEmpty()) "Crear tres para elegir" else "Probar otras", Making.drafts.isEmpty()) { if (Making.drafts.isEmpty()) invent() else { Making.hush(); Making.drafts = emptyList(); open("voces") } }.apply { isEnabled = !Making.busy; alpha = if (isEnabled) 1f else 0.5f }, params(v = 10))
}
private fun MainActivity.describe() {
    val f = EditText(this).apply { setText(Making.own); textSize = 16f; setTextColor(cream); setHintTextColor(soft); hint = "Mujer argentina, voz grave, irónica, habla tranquila…"; gravity = Gravity.TOP; minLines = 4; maxLines = 8; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; contentDescription = "Cómo querés que suene" }
    Popup(this).setTitle("¿Cómo querés que suene?").setMessage("Describí edad, tono y carácter. No sirve para imitar a una persona real.").setView(FrameLayout(this).apply { setPadding(dp(22), dp(8), dp(22), 0); addView(f) })
        .setPositiveButton("Listo") { _, _ -> val t = f.text.toString().trim().take(800); if (t.length < 20) toast("Contame un poco más") else { Making.own = t; Making.pick = Making.styles.size; open("voces") } }.setNegativeButton("Cancelar", null).show()
}
private fun MainActivity.work(f: (ElevenLabs) -> Unit) {
    if (Making.busy) return
    Making.busy = true; Making.error = ""; open("voces")
    Thread {
        try { f(ElevenLabs({ store.voiceKey }, store.testServer ?: ElevenLabs.BASE)) } catch (e: ElevenLabs.Problem) { Making.error = e.message!! } catch (e: Exception) { Making.error = "No pude hablar con ElevenLabs. Fijate la conexión y probá de nuevo." }
        Making.busy = false; runOnUiThread { if (screen == "voces") open("voces") }
    }.start()
}
private fun MainActivity.invent() { val about = Making.words(); work { e -> val l = e.design(about, Making.SAMPLE); if (l.isEmpty()) Making.error = "No salió ninguna. Probá de nuevo." else { Making.about = about; Making.drafts = l } } }
private fun MainActivity.adopt(d: ElevenLabs.Draft) { Making.hush(); work { e ->
    val id = e.adopt(d.id, "ADA", Making.about); Making.drafts = emptyList()
    store.expressive = true; store.voice = id; store.voiceLabel = "Voz única"
    runOnUiThread { if (mic() && store.on) AdaService.send(this, AdaService.SAMPLE) }
} }

private fun MainActivity.fetch(dir: File, p: Packs.Pack) {
    if (Getting.id != null) return
    if (dir.apply { mkdirs() }.usableSpace < p.mb * 3L * 1_048_576) { Getting.error = p.id to "No hay lugar: hacen falta unos ${p.mb * 3} MB libres."; open("voces"); return }
    Getting.id = p.id; Getting.part = 0f; Getting.cancel = false; Getting.error = null; open("voces")
    Thread {
        val r = runCatching { Packs.install(dir, p, store.testServer?.let { "$it/voces" } ?: Packs.BASE, { Getting.part = it }) { Getting.cancel } }
        Getting.id = null; r.exceptionOrNull()?.let { if (!Getting.cancel) Getting.error = p.id to "No se pudo bajar: ${it.message ?: "falló la conexión"}." }
        runOnUiThread {
            // La primera que se baja queda elegida: para eso la bajó.
            if (r.isSuccess && !store.voice.startsWith("local:")) { store.voice = Packs.voice(p, p.speakers.first()); if (mic() && store.on) AdaService.send(this, AdaService.SAMPLE) }
            if (screen == "voces") open("voces")
        }
    }.start()
}

// ---- Personalidad ----

internal fun MainActivity.character(body: LinearLayout) {
    body.section("Mi personalidad")
    body.toggle("Que me vaya formando con el uso", "Cada tanto repaso lo que hablamos y ajusto mi forma de ser con vos: tono, humor, temas, cosas pendientes. Uso la misma IA que contesta.", store.learns) { store.learns = it; open("ajustes") }
    if (!store.learns) return
    body.addView(label(store.bond.ifBlank { "Todavía nos estamos conociendo. Después de unos ${Bond.EVERY} mensajes vas a ver acá cómo voy siendo." }, 15f, if (store.bond.isBlank()) soft else cream).apply { background = round(panel, 18, edge); setPadding(dp(16), dp(14), dp(16), dp(14)) }, params(v = 8))
    body.addView(Flow(this, dp(8)).apply {
        addView(button(if (store.bond.isBlank()) "Escribirla yo" else "Cambiarla", false) {
            val f = EditText(this@character).apply { setText(store.bond); textSize = 16f; setTextColor(cream); setHintTextColor(soft); hint = "Sos irónica pero cariñosa. Le gusta que vayas al grano…"; gravity = Gravity.TOP; minLines = 6; maxLines = 14; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; contentDescription = "Cómo soy con vos" }
            Popup(this@character).setTitle("Cómo soy con vos").setView(FrameLayout(this@character).apply { setPadding(dp(22), dp(8), dp(22), 0); addView(f) }).setPositiveButton("Guardar") { _, _ -> store.bond = f.text.toString().trim().take(Bond.MAX); mind.sync.soon(); open("ajustes") }.setNegativeButton("Cancelar", null).show()
        })
        if (store.bond.isNotBlank()) addView(button("Empezar de cero", false) { Popup(this@character).setMessage("¿Que vuelva a conocerte desde cero? Lo que recuerdo de vos no se borra.").setPositiveButton("Empezar de cero") { _, _ -> store.bond = ""; store.bondUntil = System.currentTimeMillis(); mind.sync.soon(); open("ajustes") }.setNegativeButton("Cancelar", null).show() })
    }, params(v = 4))
}

// ---- Equipos ----

internal fun MainActivity.copy(what: String, text: String, secret: Boolean = false) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(what, text).apply { if (secret) description.extras = android.os.PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) } }); toast("Copiado")
}

internal fun MainActivity.devices(): View = page("Mis equipos", "Manejá la compu, u otro celular, desde acá o pidiéndomelo.") {
    refresh = {}
    if (!mind.sync.signedIn()) {
        addView(label("Los equipos se hablan a través de una base de datos tuya, gratis, en Supabase. Lo que pasa por ahí va cifrado: ni Supabase puede leerlo. Se prepara una sola vez.", 16f, cream), params())
        link("1. Crear un proyecto en Supabase", "https://supabase.com/dashboard/new")
        addView(label("2. Copiá el SQL, pegalo en el editor de tu proyecto y tocá Run.", 15f, cream), params(v = 8))
        addView(Flow(this@devices, dp(8)).apply { addView(button("Copiar el SQL", true) { copy("SQL de ADA", assets.open("schema.sql").use { it.readBytes().decodeToString() }) }); addView(button("Abrir el editor", false) { go(Intent(Intent.ACTION_VIEW, Uri.parse("https://supabase.com/dashboard/project/_/sql/new"))) }) }, params())
        addView(label("3. Copiá de Project Settings, API Keys, la clave pública, y creá tu cuenta.", 15f, cream), params().apply { topMargin = dp(14) })
        account(this, "equipos"); return@page
    }
    if (store.deviceCode.isEmpty()) {
        addView(label("Falta el código que comparten tus equipos. Con él se cifra todo.", 16f, cream), params(v = 6))
        addView(button("Crear el código", true) { store.deviceCode = Link.code(); open("equipos") }, params(v = 8))
        addView(button("Ya tengo uno de otro celular", false) { ask("Código de tus equipos", "XXXX-XXXX-XXXX-XXXX-XXXX-XXXX") { t -> val c = Link.readInvite(t)?.third ?: t; if (Link.valid(c)) { store.deviceCode = Link.clean(c).chunked(4).joinToString("-"); open("equipos") } else toast("Ese código no está completo") } }, params()); return@page
    }
    val list = column().apply { addView(label("Buscando…", 15f, soft), params(v = 12)) }; addView(list, params())
    fun load() { Thread {
        val r = runCatching { mind.phone.devices() }
        runOnUiThread { if (screen == "equipos" && list.isAttachedToWindow) { list.removeAllViews()
            r.onFailure { list.addView(label((it as? CloudError)?.message ?: "No pude ver la lista.", 16f, bad), params(v = 8)); if ("schema.sql" in it.message.orEmpty()) list.addView(button("Copiar el SQL", true) { copy("SQL de ADA", assets.open("schema.sql").use { s -> s.readBytes().decodeToString() }) }) }
            r.onSuccess { l -> if (l.isEmpty()) list.addView(label("Todavía no hay ninguno. Sumá el primero con los pasos de abajo.", 16f, soft), params(v = 8)); l.forEach { d -> list.addView(device(d), params().apply { topMargin = dp(10) }) } } } }
    }.start() }
    load(); addView(button("Actualizar la lista", false) { load() }, params(v = 10))

    section("Sumar la compu")
    addView(label("1. Pasá mi programa a la compu y abrilo.\n2. Compartite el enlace y pegalo ahí.\n3. Poné el correo y la contraseña de tu cuenta.", 16f, cream), params())
    val invite = { Link.invite(store.cloudUrl, store.cloudKey, store.deviceCode) }
    addView(Flow(this@devices, dp(8)).apply { addView(button("Compartir el enlace", true) { go(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, invite()), null)) }); addView(button("Copiarlo", false) { copy("Enlace de ADA", invite(), true) }) }, params(v = 10))
    addView(label("Mandátelo solo a vos. Sin tu contraseña no alcanza para entrar, pero tratalo como una clave.", 14f, soft), params())
    addView(label("Código, por si lo escribís a mano", 14f, soft), params().apply { topMargin = dp(14) }); addView(label(store.deviceCode, 17f, cream).apply { typeface = android.graphics.Typeface.MONOSPACE; setTextIsSelectable(true) }, params(v = 4))

    section("Permisos")
    toggle("Hacer todo sin preguntarme", "Apagado, te confirmo antes de ejecutar comandos, escribir, cerrar o apagar. Prendido, lo hago directo, también si entendí mal.", store.devicesFree) { store.devicesFree = it }
    toggle("Dejar que me pidan cosas a este celular", "Otro celular tuyo con ADA puede abrir apps, manejar la música y el volumen, y copiar texto acá.", store.deviceOpen) { v -> store.deviceOpen = v; if (mic() && store.on) AdaService.send(this@devices, AdaService.CONFIG); if (!v) Thread { runCatching { mind.remote.forget(store.deviceId) } }.start() }
    addView(button("Cambiar el código", false) { Popup(this@devices).setMessage("Todos los equipos dejan de responder hasta que les pongas el código nuevo. ¿Lo cambio?").setPositiveButton("Cambiar") { _, _ -> Thread { runCatching { mind.phone.devices().forEach { mind.remote.forget(it.id) } }; store.deviceNames = emptyList(); store.deviceCode = Link.code(); runOnUiThread { if (screen == "equipos") open("equipos") } }.start() }.setNegativeButton("Cancelar", null).show() }, params(v = 14))
    account(this, "equipos")
}

private fun MainActivity.ask(title: String, hint: String, long: Boolean = false, done: (String) -> Unit) {
    val f = field(hint, "").apply { contentDescription = title; if (long) { isSingleLine = false; maxLines = 8 } else imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN }
    Popup(this).setTitle(title).setView(FrameLayout(this).apply { setPadding(dp(22), dp(10), dp(22), 0); addView(f) }).setPositiveButton("Listo") { _, _ -> f.text.toString().let { if (it.isNotBlank()) done(it) } }.setNegativeButton("Cancelar", null).show()
}

private fun since(ms: Long): String { val m = ms / 60_000; return if (m < 60) "hace ${maxOf(1, m)} min" else if (m < 2880) "hace ${m / 60} h" else "hace ${m / 1440} días" }

private fun MainActivity.device(d: Device): View = card().apply {
    addView(row().apply { addView(ImageView(this@device).apply { setImageResource(if (d.kind == "telefono") R.drawable.ic_chat else R.drawable.ic_laptop); imageTintList = android.content.res.ColorStateList.valueOf(if (d.online) gold else soft) }, square(28))
        addView(column().apply { addView(label(d.name, 18f, cream, bold = true)); addView(label("${d.system}. " + if (d.online) "Conectado" else "Visto ${since(System.currentTimeMillis() - d.seen)}", 14f, soft)) }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(14) }) })
    foreground = ripple(round(0, 26)); contentDescription = "${d.name}, ${if (d.online) "conectado" else "sin conexión"}"; setOnClickListener { control(d) }
}

/** Una orden tocada en la pantalla: la persona ya la eligió, así que va directo. */
private fun MainActivity.send(d: Device, action: String, data: JSONObject, wait: Long = 25_000, done: (Outcome) -> Unit) { Thread {
    val r = try { mind.remote.order(d, action, data, wait) } catch (e: Exception) { Outcome(false, (e as? CloudError)?.message ?: "No pude mandarlo.") }; runOnUiThread { if (!isFinishing) done(r) } }.start() }
private fun d(v: String) = JSONObject().put("dato", v)

private fun MainActivity.control(v: Device): Unit = panel(v.name) { box ->
    val out = label(if (v.online) "" else "No está conectado: fijate que esté prendido y con ADA abierta.", 15f, soft).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE; setTextIsSelectable(true); maxLines = 14 }
    fun act(a: String, data: String = "", wait: Long = 25_000) { out.setTextColor(soft); out.text = "Un segundo…"; send(v, a, d(data), wait) { r -> out.setTextColor(if (r.ok) cream else bad); out.text = r.text.ifBlank { "Hecho." } } }
    fun sure(q: String, f: () -> Unit) = Popup(this@control).setMessage(q).setPositiveButton("Sí") { _, _ -> f() }.setNegativeButton("No", null).show()
    val f = Flow(this@control, dp(8))
    fun b(a: String, t: String, main: Boolean = false, go: () -> Unit) { if (a in v.allows) f.addView(button(t, main, go)) }
    b("pantalla", "Ver y manejar la pantalla", true) { box.dismiss(); live(v) }
    b("estado", "Cómo está") { act("estado") }
    b("musica", "Pausa") { act("musica", "pausa") }; b("musica", "Siguiente") { act("musica", "siguiente") }; b("volumen", "Bajar volumen") { act("volumen", "bajar") }; b("volumen", "Subir volumen") { act("volumen", "subir") }
    b("abrir", "Abrir…") { ask("¿Qué abro?", "Chrome, una página o una ruta") { act("abrir", it.trim()) } }
    b("copiar", "Pasarle texto") { ask("Texto para copiar allá", "Queda en el portapapeles", true) { act("copiar", it) } }
    b("guardar", "Mandarle un archivo") { box.dismiss(); sending = v; runCatching { @Suppress("DEPRECATION") startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE), 23) } }
    b("buscar", "Buscar un archivo") { ask("Parte del nombre", "factura") { act("buscar", it.trim(), 40_000) } }
    b("comando", "Comando…") { ask("Comando", "Get-Process", true) { act("comando", it, 70_000) } }
    b("bloquear", "Bloquear") { act("bloquear") }; b("suspender", "Suspender") { sure("¿Suspendo ${v.name}?") { act("suspender") } }
    b("reiniciar", "Reiniciar") { sure("¿Reinicio ${v.name}? Lo que no esté guardado se pierde.") { act("reiniciar") } }; b("apagar", "Apagar") { sure("¿Apago ${v.name}? Lo que no esté guardado se pierde.") { act("apagar") } }
    addView(f, params(h = 8, v = 8)); addView(out, params(h = 12, v = 8))
    addView(line("Quitar de la lista") { sure("¿Quito ${v.name}? Deja de responder hasta que la vuelvas a vincular.") { Thread { runCatching { mind.remote.forget(v.id) }; runOnUiThread { box.dismiss(); if (screen == "equipos") open("equipos") } }.start() } })
}

internal var sending: Device? = null
internal fun MainActivity.sendFile(u: Uri) {
    val v = sending ?: return; sending = null; toast("Mandando…")
    Thread {
        val r = runCatching {
            val name = contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "archivo"
            val b = contentResolver.openInputStream(u)!!.use { s -> val o = java.io.ByteArrayOutputStream(); val x = ByteArray(65536); while (true) { val n = s.read(x); if (n < 0) break; o.write(x, 0, n); if (o.size() > 4_000_000) throw IllegalArgumentException("El archivo pasa de 4 MB.") }; o.toByteArray() }
            mind.remote.order(v, "guardar", JSONObject().put("dato", name).put("archivo", android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP)), 60_000).text
        }.getOrElse { it.message ?: "No pude mandarlo." }
        runOnUiThread { toast(r) }
    }.start()
}

/** La pantalla del equipo, que se actualiza sola mientras está abierta. Un toque es un clic ahí. */
private fun MainActivity.live(v: Device) {
    val img = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = "Pantalla de ${v.name}. Tocá para hacer clic" }
    val say = label("Pidiendo la pantalla…", 15f, soft).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }; var mode = ""; var alive = true; var asking = false; var again = false
    fun shot() { if (!alive) return; if (asking) { again = true; return }; asking = true
        send(v, "pantalla", d("")) { r -> asking = false; if (!alive) return@send
            val f = r.file; if (r.ok && f != null) { android.graphics.BitmapFactory.decodeByteArray(f.bytes, 0, f.bytes.size)?.let { img.setImageBitmap(it) }; say.text = if (mode == "") "Tocá para hacer clic" else if (mode == "doble") "Tocá para doble clic" else "Tocá para clic derecho" } else say.text = r.text
            val soon = again; again = false; img.postDelayed({ shot() }, if (soon) 150 else if (r.ok) 1500 else 5000) } }
    fun act(a: String, j: JSONObject) { say.text = "Un segundo…"; send(v, a, j) { r -> if (!r.ok) say.text = r.text else img.postDelayed({ again = true; if (!asking) shot() }, 250) } }
    img.setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_UP) { img.performClick(); val m = android.graphics.Matrix(); val b = img.drawable
        if (b != null && img.imageMatrix.invert(m)) { val p = floatArrayOf(e.x, e.y); m.mapPoints(p); val x = p[0] / b.intrinsicWidth * 1000; val y = p[1] / b.intrinsicHeight * 1000
            if (x in 0f..1000f && y in 0f..1000f) act("clic", d(mode).put("x", x.toInt()).put("y", y.toInt())) } }; true }
    val box = full { w ->
        addView(img, FrameLayout.LayoutParams(-1, -1).apply { setMargins(0, dp(64), 0, dp(150)) })
        addView(row().apply { addView(label(v.name, 20f, cream, bold = true), LinearLayout.LayoutParams(0, -2, 1f)); addView(icon(R.drawable.ic_close, "Cerrar") { w.dismiss() }, square(52)) }, FrameLayout.LayoutParams(-1, -2, Gravity.TOP).apply { setMargins(dp(16), dp(8), dp(8), 0) })
        addView(column().apply { addView(say, params(v = 6)); addView(HorizontalScrollView(this@live).apply { isHorizontalScrollBarEnabled = false; addView(row().apply {
            fun b(t: String, f: () -> Unit) = addView(button(t, false, f), LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) })
            if ("clic" in v.allows) b("Tipo de clic") { pick("Al tocar", listOf("Clic" to { mode = "" }, "Doble clic" to { mode = "doble" }, "Clic derecho" to { mode = "derecho" })) }
            if ("escribir" in v.allows) b("Escribir") { ask("Texto", "Se escribe donde está el cursor", true) { act("escribir", d(it)) } }
            if ("teclas" in v.allows) { b("Enter") { act("teclas", d("enter")) }; b("Borrar") { act("teclas", d("backspace")) }; b("Esc") { act("teclas", d("esc")) }; b("Bajar") { act("teclas", d("pagedown")) }; b("Subir") { act("teclas", d("pageup")) }; b("Alt+Tab") { act("teclas", d("alt+tab")) }; b("Otras teclas") { ask("Atajo", "ctrl+shift+t") { act("teclas", d(it.trim())) } } }
        }) }, params()) }, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(dp(16), 0, dp(16), dp(20)) })
    }
    box.setOnDismissListener { alive = false }; shot()
}

// ---- Charla en vivo ----

/** El interruptor y, si está prendido, con qué voz habla. Prenderlo manda la voz a Google: antes se explica y se pregunta. */
internal fun MainActivity.liveSettings(): View = column().apply {
    fun draw() {
        removeAllViews(); val on = store.live && mind.usable("gemini")
        addView(row().apply {
            setPadding(0, dp(8), 0, dp(8)); minimumHeight = dp(56)
            addView(column().apply { addView(label("Charla en vivo con Gemini", 16f, cream)); addView(label("Te escucho y te hablo directo, sin pasar por texto: contesto más rápido y entiendo cómo lo decís. Prendida, durante la llamada tu voz va a Google.", 14f, soft)) }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(12) })
            addView(Switch(this@liveSettings).apply { isChecked = on; contentDescription = "Charla en vivo con Gemini"; thumbTintList = tint(); setOnCheckedChangeListener { _, v ->
                if (!v) { store.live = false; draw() }
                else if (store.avoidTraining) { draw(); Popup(this@liveSettings).setMessage("Tenés prendido «Evitar proveedores que entrenan con mis datos», y el plan gratis de Gemini entrena con ellos. Para usar la charla en vivo, apagá eso primero.").setPositiveButton("Entendido", null).show() }
                else if (!mind.usable("gemini")) { draw(); Popup(this@liveSettings).setMessage("Para esto hace falta la clave de Gemini, que es gratis, y tenerla activada.").setPositiveButton("Ir a Conexiones") { _, _ -> open("conexiones") }.setNegativeButton("Ahora no", null).show() }
                else { draw(); Popup(this@liveSettings).setTitle("Tu voz va a ir a Google").setMessage("Desde que te atiendo hasta que cortamos, lo que se oiga cerca del micrófono va a Google. También lo que recuerdo de vos y lo último que hablamos.\n\nCon el plan gratis, Google puede usarlo para mejorar sus productos y puede haber personas que lo revisen. No cuentes ahí nada confidencial.\n\nMientras espero que me llames, en pausa o con el celular bloqueado, no sale nada.")
                    .setPositiveButton("Prender") { _, _ -> store.live = true; draw(); AdaService.instance?.meet() }.setNegativeButton("Ahora no", null).show() }
            } })
        })
        if (!on) return
        if (Vivo.trouble.isNotEmpty()) addView(label(Vivo.trouble, 14f, cream), params(v = 4))
        val now = Live.VOICES.firstOrNull { it.first == store.liveVoice } ?: Live.VOICES[0]
        addView(entry("Voz en vivo", now.second) {
            panel("Voz en vivo") { d ->
                addView(label("Al elegir una la preparo y te digo una frase. Tarda unos segundos.", 14f, soft), params(h = 12, v = 4))
                Live.VOICES.forEach { (id, how) -> addView(option(how, "Voz $id de Google", id == store.liveVoice) { store.liveVoice = id; d.dismiss(); draw(); AdaService.instance?.meet() ?: toast("Prendeme para escucharla") }) }
            }
        }.apply { background = ripple(round(panel, 18, edge)) }, params(v = 6))
        addView(label("Los permisos y lo que leo en pantalla siguen con mi voz de siempre. Si Gemini no anda o se acaba lo gratis, sigo como antes.", 14f, soft), params(v = 4))
    }
    draw()
}
