package app.ada.movil

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.view.*
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.EditorInfo
import android.widget.*
import app.ada.movil.core.Ear
import app.ada.movil.core.Attach
import app.ada.movil.core.Calls
import app.ada.movil.core.Keys
import app.ada.movil.core.Near
import app.ada.movil.core.Setup
import app.ada.movil.core.Song
import app.ada.movil.core.Spark
import app.ada.movil.core.Tint
import app.ada.movil.core.llm.*

class MainActivity : Activity() {
    internal lateinit var store: Store
    internal lateinit var slider: Slider
    internal val root: FrameLayout get() = slider
    internal var halo: HaloView? = null
    internal var screen = "chat"
        set(v) { field = v; onFocus = v.startsWith("foco:"); onChat = v == "chat"; if (visible) State.floating?.invoke(State.now) }
    internal var refresh: (State) -> Unit = {}
    internal lateinit var mind: Mind
    internal lateinit var links: Connections
    /** Lo escrito en Ajustes que todavía no se guardó. */
    internal val pending = ArrayList<() -> Unit>()
    internal val cards = ArrayList<() -> Unit>()
    internal var opened: String? = null

    internal val ink = 0xFF0C0A11.toInt(); internal val panel = 0xFF221E2B.toInt(); internal val edge = 0xFF3C3549.toInt()
    internal val cream = 0xFFFAF4FC.toInt(); internal val soft = 0xFFBAAFC6.toInt(); internal val gold get() = Tint.now.main; /** Enlaces y lo elegido. */ internal val sky = 0xFF86C5F4.toInt(); internal val bad = 0xFFFF9B85.toInt()

    /** La letra puede ir más grande o más chica que la del teléfono. */
    override fun attachBaseContext(c: Context) { val n = c.getSharedPreferences("ada", MODE_PRIVATE).getInt("letters", 100)
        super.attachBaseContext(if (n == 100) c else c.createConfigurationContext(android.content.res.Configuration(c.resources.configuration).apply { fontScale = fontScale * n / 100f })) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        store = Store(this); mind = Mind.get(this); links = Connections(this, store, mind)
        window.setDecorFitsSystemWindows()
        slider = Slider(this) { sidebar(it) }.apply { setBackgroundColor(ink); clipToPadding = false }
        setContentView(root)
        root.setOnApplyWindowInsetsListener { v, i ->
            if (Build.VERSION.SDK_INT >= 30) { val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout()); v.setPadding(s.left, 0, s.right, s.bottom); top = s.top; typing = i.isVisible(WindowInsets.Type.ime()) }
            else @Suppress("DEPRECATION") { v.setPadding(i.systemWindowInsetLeft, 0, i.systemWindowInsetRight, i.systemWindowInsetBottom); top = i.systemWindowInsetTop; typing = i.systemWindowInsetBottom > dp(120) }
            fit(); shine()
            i
        }
        State.update { copy(errands = store.errands) }
        open(if (Specs.all.none { mind.has(it.id) } || !mic()) "ajustes" else "chat")
        if (b == null) shortcut(intent)
        if (!store.toured && b == null && screen == "chat" && intent?.action == Intent.ACTION_MAIN) root.post { if (!isFinishing) tour() }
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); shortcut(i) }
    /** Los atajos del ícono de la app. */
    internal fun shortcut(i: Intent?) { when (i?.action) {
        "app.ada.movil.HABLAR" -> { open("chat"); talk() }
        "app.ada.movil.CHAMIGO" -> write("Duet, ")
        "app.ada.movil.CODIGO" -> write("Claude Code, ")
        "app.ada.movil.ESCRIBIR" -> { open("chat"); root.postDelayed({ raise() }, 250) }
        "app.ada.movil.NUEVO" -> { fresh(); root.postDelayed({ raise() }, 350) }
        "app.ada.movil.CAMARA" -> { open("chat"); camera() }
        "app.ada.movil.ATAJO" -> store.shortcuts.firstOrNull { it.first == i.getStringExtra("nombre") }?.let { run(it.second) } ?: open("atajos")
        "app.ada.movil.VERANIMO" -> open("animo")
        // Solo el número de una frase fija: un texto que venga de afuera no se manda.
        PHRASE -> i.getStringExtra("id")?.toIntOrNull()?.let { Widgets.phrases.getOrNull(it) }?.let { i.action = null; run(it) }
        EAR -> open("oido"); ART -> open("arte"); BREATHE -> open("respirar"); CAR -> open("auto"); FOCUS -> open("foco:" + i.getStringExtra("id").orEmpty()); DAY, Bell.MORNING -> open("dia")
        "android.intent.action.VIEW_PERMISSION_USAGE" -> settingsAt("Hábitos")
        SETTINGS -> settingsAt("Copia en la nube"); TASKS -> open(i.getStringExtra("id").orEmpty().let { if (it.isNotEmpty() && mind.post.tasks().any { a -> a.id == it }) "tarea:$it" else "tareas" })
        Bell.ROUTINE -> { open("chat"); Shelf.get(this).desk.plan(i.getStringExtra("id").orEmpty())?.let { p -> if (mic()) { store.on = true; AdaService.send(this); root.postDelayed({ AdaService.instance?.routine(p) }, if (AdaService.instance == null) 4000 else 300) } } }
        Intent.ACTION_VOICE_COMMAND -> { open("chat"); talk() }
        Intent.ACTION_PROCESS_TEXT -> i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { write("«${it.take(8000)}» "); i.action = null }
        HABITS -> open(i.getStringExtra("id").orEmpty().let { if (it.isEmpty() || Book.get(this).habits.get(it) == null) "habitos" else "habito:$it" })
        Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> {
            @Suppress("DEPRECATION") val u = if (i.action == Intent.ACTION_SEND) listOf(i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)) else i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
            i.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let { write(it.take(8000) + " ") } ?: open("chat"); Fresh.take(this, u) { attach(u) }; i.action = null
        }
        // Vuelve del navegador, de dar permiso en otra app. Lo que trae se comprueba contra lo que se pidió.
        // Tocaron un archivo y eligieron ADA: solo puede ser una actualización.
        Intent.ACTION_VIEW -> if (i.data?.scheme == "content") { i.data?.let { Fresh.choose(this, it) }; i.action = null } else i.dataString?.takeIf { it.startsWith(app.ada.movil.core.Permit.BACK) }?.let { u -> i.action = null; i.data = null; open("conexiones"); toast("Terminando de conectar…"); Thread { val s = mind.apps.back(u); mind.reload(); runOnUiThread { toast(s.said); if (screen == "conexiones") open(screen) } }.start() }
        PULSE -> open("celular")
        TUNES -> { i.action = null; askTunes() }
        BUDS -> { i.action = null; if (Build.VERSION.SDK_INT >= 31 && !Auris.allowed(this)) requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 9) }
        CONNECT -> { open("conexiones"); i.getStringExtra("id")?.let { id -> if (Setup.SERVICES.any { it.id == id }) connect(id) } }
    } }

    /** La luz llega hasta el borde de abajo de la pantalla, por detrás de la barra del teléfono. */
    private fun shine() { halo?.run { (layoutParams as FrameLayout.LayoutParams).setMargins(-root.paddingLeft, 0, -root.paddingRight, -root.paddingBottom); requestLayout() } }

    /** Alto de la barra de estado, y si está abierto el teclado. */
    internal var top = 0
    internal var typing = false
    internal var fit: () -> Unit = {}
    internal var draft = ""

    internal fun Window.setDecorFitsSystemWindows() { if (Build.VERSION.SDK_INT >= 30) setDecorFitsSystemWindows(false) }

    override fun onStart() {
        super.onStart(); visible = true; Fresh.back(this)
        // Una sola vez: el aviso fijo lo puede sacar solo la persona.
        if (AdaService.instance != null && !store.told && !AdaService.hidden(this)) { store.told = true; sure("Para que te avise solo de cosas que pasan, sacá el aviso fijo de que estoy despierta: apagá «ADA despierta» en la pantalla que sigue. Te sigo escuchando igual.", "Ir") { go(AdaService.unseen(this)) } }
        // Cada vez que vuelve, la recibe con otro saludo. Un ida y vuelta de un instante no cuenta.
        if (gone > 0 && System.currentTimeMillis() - gone > 3_000 && screen == "chat" && State.now.messages.isEmpty()) again?.invoke()
        State.watcher = { refresh(it); showHalo(it) }; showHalo(State.now); State.floating?.invoke(State.now)
        if (mic() && store.on) AdaService.send(this)
        mind.post.check()
        if (screen == "ajustes") open(screen) else refresh(State.now)
    }
    override fun onStop() { super.onStop(); gone = System.currentTimeMillis(); halo?.show(false); Turn.finish(); keep(); visible = false; State.watcher = null; State.floating?.invoke(State.now); AdaService.instance?.stopTeaching() }

    @Deprecated("") override fun onBackPressed() { if (slider.isOpen) slider.close() else if (origin == "todo" && ':' !in screen && screen != "auto") open("todo") else if (screen == "oido") open("ajustes") else if (screen == "voz" || screen == "voces") open("ajustes") else if (screen.startsWith("tarea:")) open("tareas") else if (screen.startsWith("lista:") || screen == "notas" || screen == "respirar" || screen.startsWith("foco:")) open("dia") else if (screen == "auto") { mind.butler.use(app.ada.movil.core.Mode.NORMAL); open("chat") } else if (screen == "animo" || screen.startsWith("habito:")) open("habitos") else if (screen.startsWith("editar:")) open(screen.substringAfter(':').let { if (it.isEmpty()) "habitos" else "habito:$it" }) else if (screen != "chat") open("chat") else @Suppress("DEPRECATION") super.onBackPressed() }

    override fun dispatchTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_DOWN) Turn.touched(slider.now, e.x, e.y); return super.dispatchTouchEvent(e) }

    /** Sin el permiso para aparecer encima, el reborde se ve al menos dentro de la app. */
    internal fun showHalo(s: State) {
        val on = s.phase == Phase.LISTENING || s.phase == Phase.THINKING || s.phase == Phase.SPEAKING
        halo?.bare = true; halo?.show(on && s.aloud && (screen == "chat" || !Settings.canDrawOverlays(this)))
    }

    /** Si se entró desde «Todo a mano», atrás vuelve ahí. */
    private var origin = ""
    internal fun open(s: String) { val moved = s != screen
        AdaService.instance?.stopTeaching(); keep(); pending.clear(); cards.clear()
        // Entre secciones la página se corre para el lado del botón. De la de antes queda un dibujo, sin lo que se queda quieto.
        val was = slider.now; val alive = moved && visible && was != null && was.width > 0 && !slider.isOpen && android.animation.ValueAnimator.areAnimatorsEnabled(); val side = if (alive) Turn.side(screen, s) else 0; var tabs = -1
        // «Todo a mano» sale del logo y vuelve a él. Si se arrepiente a mitad de camino, sigue desde donde estaba.
        val orb = if (alive && screen == "chat" && s == "todo") Turn.find(was!!, Turn.ORB) else null
        val iris = if (orb != null || alive && screen == "todo" && s == "chat") Iris(this, was!!.also { if (orb != null) orb.visibility = View.INVISIBLE }, orb != null, Turn.half ?: if (orb != null) 0f else 1f, ink, GLASS, edge, gold).also { i -> orb?.let { i.aim(it, was) } } else null
        // El dibujo se saca antes de acomodar lo que se estaba moviendo, así no pega un salto.
        if (iris == null) Turn.pace()
        val ghost = if (side == 0) null else { Turn.find(was!!, Turn.STILL)?.visibility = View.INVISIBLE
            if (s in listOf("dia", "habitos", "numeros")) Turn.find(was, Turn.TABS)?.let { val p = IntArray(2); it.getLocationInWindow(p); if (p[1] > 0) { tabs = p[1]; it.visibility = View.INVISIBLE } }
            Turn.hold(); Ghost(this, was) }; Turn.finish()
        if (s != screen) Folded.y = 0; if (moved && s == "chat") hello = ""; if (s == "chat" || s == "todo") origin = "" else if (screen == "todo") origin = "todo"
        screen = s; Book.get(this).watcher = null; Shelf.get(this).watcher = null; mind.post.watcher = null; slider.clear(); fit = {}
        val page = when (s) { "ajustes" -> settings(); "voz" -> teach(); "actividad" -> activity(); "atajos" -> shortcuts(); "conexiones" -> connections(); "voces" -> voices(); "equipos" -> devices(); "habitos" -> habits(); "animo" -> moods(); "tareas" -> tasks(); "dia" -> day(); "notas" -> notes(); "buscar" -> find(); "guardados" -> kept(); "memoria" -> memory(); "todo" -> everything(); "numeros" -> numbers(); "arte" -> gallery(); "oido" -> hearing(); "respirar" -> breathe(); "auto" -> car(); "celular" -> vitals()
            else -> if (s.startsWith("tarea:")) task(s.substringAfter(':')) else if (s.startsWith("lista:")) list(s.substringAfter(':')) else if (s.startsWith("foco:")) focus(s.substringAfter(':')) else if (s.startsWith("habito:")) habit(s.substringAfter(':')) else if (s.startsWith("editar:")) edit(s.substringAfter(':')) else chat() }
        if (s == "ajustes" || s == "voz" || s == "oido") { val p = page.paddingTop; fit = { page.setPadding(page.paddingLeft, p + top, page.paddingRight, page.paddingBottom) } }
        // En la charla la luz va por detrás de los botones; en lo demás, por delante.
        halo = HaloView(this); if (s == "chat") { slider.page(page); slider.page(halo!!) } else { slider.page(halo!!); slider.page(page) }; slider.now = page; fit(); shine()
        if (iris != null) { slider.addView(iris, slider.indexOfChild(page) + 1, FrameLayout.LayoutParams(-1, -1)); Turn.orb(page as ViewGroup, iris) { slider.removeView(iris) } }
        else if (ghost != null) { slider.page(ghost); Turn.go(page as ViewGroup, ghost, side, tabs) { slider.removeView(ghost) } }
        // Lo demás entra subiendo, cada bloque a su tiempo.
        else if (moved && visible && android.animation.ValueAnimator.areAnimatorsEnabled()) Turn.enter(page as ViewGroup)
        refresh(State.now)
    }

    // ---- Charla ----

    internal fun say(t: String, images: List<String> = emptyList()) { if (t.isBlank() && images.isEmpty() || t.isNotBlank() && own(t)) return; if (mic()) { store.on = true; AdaService.send(this, AdaService.SAY, t.trim(), images) } else askPermissions() }
    /** Imágenes elegidas que todavía no se mandaron. */
    internal val picked = ArrayList<String>()
    internal var redraw: () -> Unit = {}

    internal fun choose() = runCatching { @Suppress("DEPRECATION") startActivityForResult(Intent.createChooser(Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), "Elegí hasta ${Photos.MAX} imágenes"), 21) }.onFailure { toast("No encontré ninguna galería") }
    internal fun chooseFile() = runCatching { @Suppress("DEPRECATION") startActivityForResult(Intent.createChooser(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), "Elegí archivos"), 24) }.onFailure { toast("No encontré con qué elegir archivos") }
    internal fun camera() { val u = mind.photos.shot(); val f = Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION
        runCatching { @Suppress("DEPRECATION") startActivityForResult(Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).putExtra(android.provider.MediaStore.EXTRA_OUTPUT, u).addFlags(f).apply { clipData = android.content.ClipData.newRawUri("", u) }, 22) }.onFailure { toast("No encontré la cámara") } }
    @Deprecated("") override fun onActivityResult(code: Int, result: Int, d: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(code, result, d); if (result != RESULT_OK) return
        if (code == 21 || code == 24) attach(d?.clipData?.let { c -> List(c.itemCount) { c.getItemAt(it).uri } } ?: listOfNotNull(d?.data))
        if (code == 23) d?.data?.let { sendFile(it) }
        if (code == 25) d?.data?.let { restore(it) }
        if (code == 26) d?.data?.let { Fresh.choose(this, it) }
        if (code == 22) attach(listOf(Uri.parse("content://$packageName.fotos/camara/foto.jpg")))
    }
    internal fun attach(from: List<Uri?>) {
        val list = from.filterNotNull().filter { it.scheme == "content" }; if (list.isEmpty()) return
        Thread { var wrong: String? = null; val got = list.take(10).flatMap { u -> runCatching { mind.files.add(u) }.getOrElse { wrong = if (it is IllegalArgumentException) it.message else "No pude abrir ese archivo"; emptyList() } }; runOnUiThread { wrong?.let { toast(it) }
            var pics = picked.count { !Attach.isRef(it) }; val fit = got.filter { Attach.isRef(it) || pics++ < Photos.MAX }; if (fit.size < got.size || list.size > 10) toast("Puedo mirar hasta ${Photos.MAX} imágenes y 10 archivos a la vez"); picked += fit; if (screen != "chat") open("chat") else redraw() } }.start()
    }
    internal fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()
    /** El lugar donde se escribe, para abrir el teclado desde un atajo. */
    private var writer: EditText? = null
    private fun raise() { writer?.let { it.requestFocus(); getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(it, 0) } }
    internal fun talk() { store.on = true; if (mic()) AdaService.send(this, AdaService.LISTEN) else askPermissions() }
    /** Deja [t] escrito para completarlo. */
    internal fun write(t: String) { draft = t; open("chat") }
    internal fun run(t: String) { if (t.endsWith(" ")) write(t) else { if (screen != "chat") open("chat"); say(t) } }
    internal fun active(s: State) = s.phase == Phase.LISTENING || s.phase == Phase.THINKING || s.phase == Phase.SPEAKING

    internal fun chat(): View {
        val page = FrameLayout(this); val list = column()
        val scroll = Fading(this).apply { addView(list); isFillViewport = true; isVerticalScrollBarEnabled = false }
        page.addView(scroll, FrameLayout.LayoutParams(-1, -1)); scroll.tag = Turn.WHOLE
        val live = card().apply { visibility = View.GONE }; val liveText = body(""); live.addView(liveText)
        // Lo que la persona va diciendo: su propio mensaje, escribiéndose de a poco en la charla.
        val mineText = body(""); val mine = column().apply { background = round(0xFF3B2C4E.toInt(), 24, 0xFF6D5C86.toInt()); setPadding(dp(18), dp(12), dp(18), dp(12)); visibility = View.GONE; contentDescription = "Lo que vas diciendo"; addView(mineText) }
        list.clipToPadding = false; list.clipChildren = false; val chips = Flow(this, dp(8)); var belts: Belts? = null

        // Abajo: estado, mensaje y navegación, flotando sobre la charla.
        val dock = column().apply { tag = Turn.DOCK; setPadding(dp(16), dp(28), dp(16), dp(10)); background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(ink, ink, ink, ink and 0xFFFFFF)) }
        val status = label("", 15f, soft).apply { setPadding(dp(8), dp(4), dp(8), dp(10)); gravity = Gravity.CENTER_VERTICAL; minHeight = dp(48); accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        dock.addView(status)
        val input = EditText(this).apply {
            hint = "Mensaje"; contentDescription = "Mensaje"; textSize = 17f; setTextColor(cream); setHintTextColor(soft); background = null; maxLines = 5; minHeight = dp(48); setPadding(dp(4), dp(10), dp(4), dp(10)); gravity = Gravity.CENTER_VERTICAL
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE; imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN
        }
        writer = input
        val send = { val t = input.text.toString(); val images = picked.toList(); if (t.isNotBlank() || images.isNotEmpty()) { if (mic()) { picked.clear(); input.setText(""); redraw() }; say(t, images) } }
        val mic = icon(R.drawable.ic_mic, "Dictar") {}
        var dictating = false
        fun listening(on: Boolean) { dictating = on; mic.imageTintList = ColorStateList.valueOf(if (on) gold else cream); input.hint = if (on) "Te escucho…" else "Mensaje"; mic.contentDescription = if (on) "Dejar de dictar" else "Dictar" }
        mic.setOnClickListener {
            if (dictating) { AdaService.instance?.stopTeaching(); listening(false) }
            else if (AdaService.instance?.dictate { t -> runOnUiThread { listening(false); if (t.isNotBlank()) { input.append((if (input.text.isNotEmpty() && !input.text.endsWith(" ")) " " else "") + t.trim()); input.setSelection(input.length()) } } } == true) listening(true)
            else if (!mic()) askPermissions() else Toast.makeText(this, "Todavía me estoy despertando", Toast.LENGTH_SHORT).show()
        }
        val main = icon(R.drawable.ic_wave, "Hablar") {}.apply { background = ripple(blend(24)); imageTintList = ColorStateList.valueOf(0xFF1D0A22.toInt()) }
        // Qué modelo contesta y cuánto piensa, como en Claude.
        val chosen = label("", 15f, cream).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(48); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(dp(12), 0, dp(12), 0); background = ripple(round(0, 24)); setOnClickListener { models() } }
        val box = column().apply { background = round(panel, 28, edge); setPadding(dp(5), dp(4), dp(5), dp(4)); addView(input, params(h = 11)) }
        val tray = column().apply { visibility = View.GONE; setPadding(dp(6), dp(6), dp(6), 0) }; box.addView(tray, 0, params())
        box.addView(row().apply {
            addView(icon(R.drawable.ic_plus, "Archivos, imágenes y atajos") { sheet() }, square(48))
            addView(chosen, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(2); rightMargin = dp(4) }); addView(mic, square(48)); addView(main, square(48))
        }, params())
        dock.addView(box, params())
        val nav = nav(); dock.addView(nav, params().apply { topMargin = dp(10) })
        page.addView(dock, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        val call = Call(this, scroll, dock, box, main) { raise() }; page.addView(call, FrameLayout.LayoutParams(-1, -1))
        val dot = header(page)

        fun pad() { list.setPadding(dp(16), top + dp(92), dp(16), dock.height + dp(4) + call.room) }
        // Mientras habla se sigue lo último que dijo, salvo que haya subido a leer otra cosa.
        var moved = false
        @Suppress("ClickableViewAccessibility") scroll.setOnTouchListener { _, e -> if (e.actionMasked == MotionEvent.ACTION_MOVE) moved = true; false }
        fun down() { if (State.now.run { messages.isNotEmpty() || asking != null || aloud }) scroll.post { scroll.smoothScrollTo(0, list.height) } }
        call.onRoom = { pad(); if (call.room > 0) down() }
        list.addOnLayoutChangeListener { _, _, t, _, bottom, _, ot, _, ob -> if (mine.visibility == View.VISIBLE && !moved && bottom - t != ob - ot) down() }
        dock.addOnLayoutChangeListener { _, _, t, _, bottom, _, ot, _, ob -> if (bottom - t != ob - ot) list.post { pad(); down() } }
        fit = { nav.visibility = if (typing) View.GONE else View.VISIBLE; dock.setPadding(dp(16), dp(28), dp(16), dp(if (typing) 8 else 10)); pad() }

        fun shape(s: State) {
            val text = input.text.isNotBlank() || picked.isNotEmpty(); val stop = active(s) && !text
            main.setImageResource(if (text) R.drawable.ic_send else if (stop) R.drawable.ic_stop else R.drawable.ic_wave)
            main.contentDescription = if (text) "Enviar" else if (stop) "Parar" else "Hablar"; mic.visibility = if (text && !dictating) View.GONE else View.VISIBLE
        }
        main.setOnClickListener { if (input.text.isNotBlank() || picked.isNotEmpty()) send() else if (active(State.now)) AdaService.instance?.interrupt() else talk() }
        input.addTextChangedListener(object : android.text.TextWatcher { override fun afterTextChanged(e: android.text.Editable?) = shape(State.now); override fun beforeTextChanged(c: CharSequence?, a: Int, b: Int, d: Int) {}; override fun onTextChanged(c: CharSequence?, a: Int, b: Int, d: Int) {} })
        redraw = {
            tray.removeAllViews(); tray.visibility = if (picked.isEmpty()) View.GONE else View.VISIBLE; input.hint = if (picked.isEmpty()) "Mensaje" else if (picked.any(Attach::isRef)) "Preguntá algo sobre el archivo" else "Preguntá algo sobre la imagen"
            picked.filter(Attach::isRef).forEach { n -> tray.addView(row().apply { addView(fileChip(n), LinearLayout.LayoutParams(0, -2, 1f)); addView(icon(R.drawable.ic_close, "Quitar ${Attach.name(n)}") { picked.remove(n); redraw() }, square(48)) }, params(v = 3)) }
            val pics = picked.filterNot(Attach::isRef); if (pics.isNotEmpty()) tray.addView(row().also { line -> pics.forEachIndexed { i, n -> line.addView(FrameLayout(this).apply {
                addView(picture(n, dp(72), 14) { look(pics, i) }.apply { contentDescription = "Imagen ${i + 1} para mandar" }, FrameLayout.LayoutParams(dp(72), dp(72), Gravity.BOTTOM or Gravity.START))
                addView(icon(R.drawable.ic_close, "Quitar la imagen ${i + 1}") { picked.remove(n); redraw() }.apply { setPadding(dp(14), dp(14), dp(14), dp(14)); background = android.graphics.drawable.InsetDrawable(oval(0xFF362D45.toInt(), 0xFF6D5C86.toInt()), dp(10)) }, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.END))
            }, LinearLayout.LayoutParams(dp(88), dp(88)).apply { rightMargin = dp(2) }) } })
            shape(State.now)
        }
        redraw()
        if (draft.isNotEmpty()) { input.setText(draft); input.setSelection(draft.length); draft = ""; input.requestFocus(); input.postDelayed({ getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(input, 0) }, 200) }

        var drawn: List<Message>? = null; var asked: String? = null; var held: String? = null; var said = ""
        refresh = { s ->
            chosen.text = pill(); chosen.contentDescription = "Elegir modelo. Ahora: ${chosen.text}"
            val line = s.problem ?: when (s.phase) {
                Phase.OFF -> "Estoy apagada. Tocá acá para despertarme."
                Phase.LOADING -> "Despertándome…"
                Phase.THINKING -> if (s.partial.isNotEmpty()) "" else s.line.takeIf { it.endsWith("…") } ?: "Pensando…"
                Phase.LISTENING -> if (s.muted) MUTED else if (writing(s) == null) "Te escucho…" else ""
                else -> if (s.muted) MUTED else s.voiceProblem.orEmpty()
            }
            status.text = line; status.visibility = if (line.isEmpty()) View.GONE else View.VISIBLE; status.setTextColor(if (s.problem != null) bad else soft)
            status.setOnClickListener(if (s.phase == Phase.OFF) View.OnClickListener { store.on = true; if (mic()) AdaService.send(this) else askPermissions() } else if (s.muted) View.OnClickListener { AdaService.instance?.pause(false) } else null)
            call.show(s, line)
            dot.visibility = if (s.asking != null) View.VISIBLE else View.GONE
            shape(s)
            val low = scroll.scrollY + scroll.height >= list.height - dp(80)
            if (drawn !== s.messages || asked != s.asking || held != s.draft) {
                drawn = s.messages; asked = s.asking; held = s.draft; list.removeAllViews(); (chips.parent as? ViewGroup)?.removeView(chips)
                if (s.messages.isEmpty()) welcome(list)
                s.messages.forEachIndexed { i, m -> bubble(list, m, s.messages.getOrNull(i - 1)?.takeIf { !it.mine && !m.mine }?.from == m.from && i > 0) }
                list.addView(mine, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.END; setMargins(dp(48), dp(10), 0, 0) })
                list.addView(live, params().apply { topMargin = dp(10) })
                if (s.draft != null) list.addView(draftCard(s.draft, 0), params().apply { topMargin = dp(10) }) else s.asking?.let { question(list, it) }
                // Con TalkBack se usan los botones quietos de siempre: así no se le escapan al que va escuchando.
                val still = s.messages.isNotEmpty() || s.asking != null || s.draft != null || getSystemService(android.view.accessibility.AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
                (belts?.parent as? ViewGroup)?.removeView(belts); belts = if (still) null else starters().also { list.addView(it, LinearLayout.LayoutParams(-1, -2).apply { setMargins(-dp(16), dp(18), -dp(16), 0) }) }
                chips.removeAllViews(); if (still) replies(s).forEach { (t, text) -> chips.addView(chip(t) { if (text.endsWith(" ")) write(text) else run(text) }) }
                list.addView(chips, params().apply { topMargin = dp(12) })
                down()
            }
            live.visibility = if (s.partial.isEmpty()) View.GONE else View.VISIBLE
            val w = writing(s); mine.visibility = if (w == null) View.GONE else View.VISIBLE
            if (w != null && w.toString() != mineText.text.toString()) { mineText.text = w; if (!moved) list.requestLayout() }
            if (w == null) moved = false
            belts?.visibility = if (active(s)) View.GONE else View.VISIBLE
            chips.visibility = if (belts != null || active(s) && (s.phase != Phase.LISTENING || s.messages.lastOrNull()?.options.isNullOrEmpty())) View.GONE else View.VISIBLE
            if (s.partial != said) { said = s.partial; liveText.text = rich(s.partial); if (low) down() }
        }
        return page
    }

    /** El mensaje que la persona está diciendo, o null si no hay ninguno a medias. Lo que todavía puede cambiar va más apagado. */
    private fun writing(s: State): CharSequence? {
        val h = s.hearing
        if (!h.empty && s.phase == Phase.LISTENING) return SpannableStringBuilder(h.text).apply {
            if (h.loose.isNotBlank() && h.steady.length < length) setSpan(ForegroundColorSpan(0xFFBAAFC6.toInt()), h.steady.length, length, 0)
            if (s.talking) append(" …") }
        // Ya terminó de hablar: queda en su lugar hasta que entra el mensaje definitivo, sin parpadear.
        return s.said.takeIf { it.isNotBlank() && s.aloud && s.phase == Phase.THINKING && s.reply == null && s.partial.isEmpty() && s.messages.lastOrNull()?.mine != true }
    }

    /** Menú, ADA y atajos, flotando arriba. Devuelve el puntito de aviso. */
    internal fun header(page: FrameLayout): View {
        val shade = View(this).apply { background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(ink, 0xCC0C0A11.toInt(), ink and 0xFFFFFF)) }
        page.addView(shade, FrameLayout.LayoutParams(-1, dp(100)))
        val glass = GLASS
        val menu = icon(R.drawable.ic_menu, "Menú") { slider.open() }.apply { background = ripple(oval(glass, edge)) }
        val face = icon(R.drawable.ic_ada, "Todo a mano") { open("todo") }.apply { tag = Turn.ORB; background = ripple(oval(glass, edge)); imageTintList = null; setImageDrawable(Brand.Alive(this@MainActivity, dp(40))); setPadding(dp(14), dp(14), dp(14), dp(14)); scaleType = ImageView.ScaleType.FIT_CENTER; Brand.breathe(this) }
        val dot = View(this).apply { background = oval(gold); visibility = View.GONE; contentDescription = "Hay una pregunta sin contestar" }
        val pill = row().apply {
            background = round(glass, 27, edge); setPadding(dp(3), dp(3), dp(3), dp(3))
            addView(FrameLayout(this@MainActivity).apply { addView(icon(R.drawable.ic_grid, "Conexiones") { open("conexiones") }, FrameLayout.LayoutParams(dp(48), dp(48))); addView(dot, FrameLayout.LayoutParams(dp(9), dp(9), Gravity.TOP or Gravity.END).apply { setMargins(0, dp(9), dp(9), 0) }) })
            addView(label(store.name.trim().take(1).uppercase().ifEmpty { "A" }, 18f, cream, bold = true).apply { gravity = Gravity.CENTER; background = ripple(oval(panel, edge)); contentDescription = "Ajustes"; setOnClickListener { open("ajustes") } }, square(46))
        }
        page.addView(menu, FrameLayout.LayoutParams(dp(54), dp(54), Gravity.TOP or Gravity.START)); page.addView(face, FrameLayout.LayoutParams(dp(68), dp(68), Gravity.TOP or Gravity.CENTER_HORIZONTAL)); page.addView(pill, FrameLayout.LayoutParams(-2, dp(54), Gravity.TOP or Gravity.END))
        fun place() { listOf(menu to 12, face to 6, pill to 12).forEach { (v, y) -> (v.layoutParams as FrameLayout.LayoutParams).setMargins(dp(16), top + dp(y), dp(16), 0); v.requestLayout() }; shade.layoutParams.height = top + dp(76); shade.requestLayout() }
        place(); page.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener { override fun onViewAttachedToWindow(v: View) = place(); override fun onViewDetachedFromWindow(v: View) {} })
        page.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener { private var at = -1; override fun onPreDraw(): Boolean { if (at != top) { at = top; place() }; return true } })
        return dot
    }

    internal fun nav(): View = row().apply {
        tag = Turn.STILL
        val here = if (screen == "equipos") "equipos" else if (screen == "tareas" || screen == "actividad" || screen.startsWith("tarea:")) "tareas" else if (screen in listOf("dia", "habitos", "numeros", "animo", "notas", "respirar") || listOf("lista:", "habito:", "editar:", "foco:").any(screen::startsWith)) "dia" else if (screen == "chat") "chat" else ""
        val ids = listOf(NavBar.Item("chat", R.drawable.ic_chat_f, "Chat", "Chat"), NavBar.Item("dia", R.drawable.ic_day_f, "Mi día", "Mi día y hábitos"), NavBar.Item("tareas", R.drawable.ic_tasks_f, "Tareas", "Tareas"), NavBar.Item("equipos", R.drawable.ic_laptop_f, "Equipos", "Mis equipos")); val at = ids.indexOfFirst { it.id == here }
        addView(NavBar(this@MainActivity, ids, Was.nav, at) { id -> val to = if (id == "dia") store.dayTab else id; if (screen != to) open(to) }, LinearLayout.LayoutParams(-1, dp(60))); Was.nav = at
    }

    /** La frase que está debajo del saludo; vacía, se eligen otra y otro saludo. */
    internal var hello = ""; set(v) { field = v; if (v.isEmpty()) hi = "" }
    internal var hi = ""; private set
    private var greeted = ""; private var gone = 0L
    /** Cambia el saludo que ya está en pantalla, sin tocar lo que se estaba escribiendo. */
    private var again: (() -> Unit)? = null
    private fun greet() { val name = store.name.trim(); val seen = store.greets.split('\n'); val t = app.ada.movil.core.Hellos.title(java.time.LocalTime.now().hour, name, seen); store.greets = (seen + t).filter { it.isNotEmpty() }.takeLast(8).joinToString("\n"); hi = t.replace("%", name) }
    internal fun welcome(list: LinearLayout) {
        if (greeted != mind.db.chat) { greeted = mind.db.chat; hello = "" }; if (hi.isEmpty()) greet()
        val big = label(hi, 30f, cream, bold = true).apply { gravity = Gravity.CENTER; textAlignment = View.TEXT_ALIGNMENT_CENTER }; val small = hello().apply { textAlignment = View.TEXT_ALIGNMENT_CENTER; (this as TextView).gravity = Gravity.CENTER }
        list.addView(big, params().apply { topMargin = dp(if (resources.configuration.screenHeightDp < 700) 12 else 56) }); list.addView(small, params().apply { topMargin = dp(2); bottomMargin = dp(20) })
        again = { if (big.isAttachedToWindow) { greet(); big.text = hi; small.callOnClick() } }
    }

    internal fun rich(t: String) = Rich.of(t, dp(26), soft, sky) { go(Intent(Intent.ACTION_VIEW, Uri.parse(it))) }
    internal fun card() = column().apply { background = round(panel, 26); setPadding(dp(18), dp(15), dp(18), dp(15)) }
    internal fun body(t: String, color: Int = cream) = label("", 17f, color).apply { setLineSpacing(0f, 1.24f); text = rich(t); setLinkTextColor(sky); movementMethod = android.text.method.LinkMovementMethod.getInstance() }

    internal fun bubble(list: LinearLayout, m: Message, together: Boolean) {
        if (m.draft > 0) { list.addView(draftCard(m.text, m.draft), params().apply { topMargin = dp(10) }); return }
        val box = if (m.mine) column().apply { background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Tint.mix(ink, gold, 0.30f), Tint.mix(ink, Tint.now.deep, 0.36f))).apply { cornerRadius = dp(24).toFloat() }; setPadding(dp(18), dp(12), dp(18), dp(12)) } else card()
        if (m.cut) box.addView(label("Interrumpida", 14f, soft, bold = true).apply { setPadding(0, 0, 0, dp(4)) })
        if (m.from.isNotEmpty() && !together) box.addView(label(m.from, 14f, gold, bold = true).apply { setPadding(0, 0, 0, dp(4)) })
        val pics = m.images.filterNot(Attach::isRef)
        if (pics.isNotEmpty()) box.addView(gallery(pics), LinearLayout.LayoutParams(if (m.mine) dp(if (pics.size == 1) 200 else 232) else -1, -2).apply { bottomMargin = dp(if (m.text.isBlank()) 0 else 10) })
        m.images.filter(Attach::isFile).forEach { box.addView(fileChip(it), LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = dp(8) }) }
        val text = body(m.text, if (m.error) bad else cream); if (m.text.isNotBlank()) box.addView(text)
        Song.all(m.images).let { l -> if (l.isNotEmpty()) box.addView(SongCards(this, l, ::say), params().apply { topMargin = dp(if (m.text.isBlank()) 0 else 12) }) }
        m.links.forEach { (t, u) -> box.addView(label(t, 15f, sky).apply { maxLines = 2; gravity = Gravity.CENTER_VERTICAL; minHeight = dp(48); paintFlags = paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG; setOnClickListener { go(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } }) }
        val more = View.OnLongClickListener { v -> options(v, m); true }; box.setOnLongClickListener(more); text.setOnLongClickListener(more)
        REACTIONS.filter { it.first in m.mark }.let { l -> if (l.isNotEmpty()) box.addView(row().apply { l.forEach { (_, img, t) -> addView(ImageView(this@MainActivity).apply { setImageResource(img); imageTintList = ColorStateList.valueOf(gold); contentDescription = t }, square(18).apply { rightMargin = dp(8) }) } }, params().apply { topMargin = dp(8) }) }
        list.addView(box, LinearLayout.LayoutParams(if (m.mine) -2 else -1, -2).apply { gravity = if (m.mine) Gravity.END else Gravity.START; setMargins(dp(if (m.mine) 48 else 0), dp(if (together) 4 else 10), 0, 0) })
    }

    /** Lo que se puede hacer con un mensaje, manteniéndolo apretado. */
    internal fun options(v: View, m: Message) = panel("Mensaje") { d ->
        if (!m.mine) addView(row().apply { REACTIONS.forEach { (r, img, t) -> val on = r in m.mark; addView(icon(img, t + if (on) ", puesta" else "") { d.dismiss(); react(m, r) }.apply { isSelected = on; imageTintList = ColorStateList.valueOf(if (on) gold else cream); background = ripple(round(if (on) Tint.alpha(gold, 0x2E) else panel, 18)) }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { rightMargin = dp(6) }) } }, params(h = 8, v = 6))
        listOfNotNull(
        "Copiar" to { getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("ADA", app.ada.movil.core.Signs.show(m.text))) },
        "Compartir" to { go(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, app.ada.movil.core.Signs.show(m.text)), null)) },
        if (m.mine) "Preguntar de nuevo" to { say(m.text) } else "Leer en voz alta" to { AdaService.instance?.aloud(m.text); Unit },
        if (!m.mine) null else "Guardar" to { react(m, "★") }, "Contestar a esto" to { write("Sobre «${m.text.replace('\n', ' ').let { if (it.length > 120) it.take(119).trimEnd() + "…" else it }}»: ") }, "Mandárselo a Duet" to { if (mind.post.on) say("Duet, ${m.text}") else write("Duet, ${m.text}") }, "Mandárselo a Claude" to { write("Claude, ${m.text}") },
        ).forEach { (t, f) -> addView(line(t) { d.dismiss(); f() }) }
    }

    /** Un permiso o una pregunta de Duet, para contestar con un toque. */
    internal fun question(list: LinearLayout, q: String) = list.addView(column().apply {
        background = round(0xFF2E1E36.toInt(), 26, gold); setPadding(dp(18), dp(15), dp(18), dp(15)); val duet = q.startsWith(AdaService.CHAMIGO_ASKS)
        // Si lo que preguntó Duet ya se lee justo arriba, no se repite.
        addView(label(if (duet && State.now.messages.lastOrNull()?.from == "Duet") "¿Qué le contesto a Duet?" else q, 17f, cream))
        addView(Flow(this@MainActivity, dp(8)).apply {
            addView(button("Sí", true) { say("Sí") }); if ("siempre" in q) addView(button("Siempre", false) { say("Siempre") }); addView(button("No", false) { say("No") })
            if (duet) { addView(button("Escribirle", false) { write("Duet, ") }); addView(button("Ahora no", false) { AdaService.instance?.dismiss() }) }
        }, params().apply { topMargin = dp(12) })
    }, params().apply { topMargin = dp(10) })

    /** Respuestas rápidas según lo último que se dijo. */
    internal fun replies(s: State): List<Pair<String, String>> {
        val m = s.messages.lastOrNull(); if (s.asking != null || s.draft != null || m?.draft == 1) return emptyList()
        if (m == null) return store.shortcuts.take(6)
        if (m.mine) return emptyList()
        val before = s.messages.lastOrNull { it.mine }?.text
        return when {
            m.error && before != null -> listOf("Probar de nuevo" to before)
            m.options.isNotEmpty() -> m.options.take(3).map { it to it }
            else -> app.ada.movil.core.Card.replies(m.text, m.from, m.images)
        }
    }

    internal fun chip(t: String, action: () -> Unit) = label(t, 16f, cream).apply { setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_reply, 0, 0, 0); compoundDrawablePadding = dp(8); gravity = Gravity.CENTER; minHeight = dp(48); setPadding(dp(16), 0, dp(20), 0); background = ripple(round(0xFF15111B.toInt(), 24, 0xFF584A6B.toInt())); contentDescription = t; setOnClickListener { action() } }

    // ---- Paneles ----

    internal fun pick(title: String, items: List<Pair<String, () -> Unit>>) = panel(title) { d -> items.forEach { (t, f) -> addView(line(t) { d.dismiss(); f() }) } }
    internal fun line(t: String, action: () -> Unit) = label(t, 17f, cream).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(52); setPadding(dp(12), 0, dp(12), 0); background = ripple(round(0, 16)); setOnClickListener { action() } }

    internal fun panel(title: String, fill: LinearLayout.(android.app.Dialog) -> Unit) {
        val d = object : android.app.Dialog(this, R.style.Ada_Hoja) { override fun onStart() { super.onStart(); Fog.change(slider, true) }; override fun onStop() { super.onStop(); Fog.change(slider, false) } }
        val col = column().apply { background = Glow(dp(30).toFloat(), 0xF517131E.toInt(), edge, resources.displayMetrics.density); setPadding(dp(16), 0, dp(16), dp(18))
            val grip = FrameLayout(this@MainActivity).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO; addView(View(this@MainActivity).apply { background = round(0x59FFFFFF, 2) }, FrameLayout.LayoutParams(dp(38), dp(4), Gravity.CENTER)) }; addView(grip, params().apply { height = dp(24) }); pull(grip, this) { d.dismiss() }
            addView(row().apply { addView(label(title, 21f, cream, bold = true), LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(12) }); addView(icon(R.drawable.ic_close, "Cerrar") { d.dismiss() }, square(48)) }, params().apply { bottomMargin = dp(4) }); fill(d) }
        d.setContentView(ScrollView(this).apply { addView(col) })
        d.window!!.run {
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(0)); setWindowAnimations(R.style.Hoja); setDimAmount(0.45f); addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            attributes = attributes.apply { gravity = Gravity.BOTTOM; width = -1; height = -2; x = 0; y = dp(8) }
        }
        d.setCanceledOnTouchOutside(true); d.show()
    }

    internal fun sheet() = panel("¿Qué hacemos?") { d ->
        addView(row().apply {
            listOf(Triple("Fotos", R.drawable.ic_image, ::choose), Triple("Cámara", R.drawable.ic_camera, ::camera), Triple("Archivo", R.drawable.ic_file, ::chooseFile)).forEachIndexed { i, (t, img, f) -> addView(row().apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = ripple(round(panel, 20, edge)); contentDescription = t; addView(ImageView(this@MainActivity).apply { setImageResource(img); imageTintList = ColorStateList.valueOf(gold) }, square(26)); addView(label(t, 15f, cream), LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(6) }); setOnClickListener { d.dismiss(); f() }
            }, LinearLayout.LayoutParams(0, dp(82), 1f).apply { if (i < 2) rightMargin = dp(10) }) }
        }, params(h = 8, v = 6))
        addView(Flow(this@MainActivity, dp(8)).apply { store.shortcuts.forEach { (t, text) -> addView(chip(t) { d.dismiss(); run(text) }) } }, params(h = 8, v = 8))
        addView(line("Escribirle a Duet") { d.dismiss(); write("Duet, ") }); addView(line("Escribirle a Claude") { d.dismiss(); write("Claude, ") }); addView(line("Pedirle algo a Claude Code") { d.dismiss(); write("Claude Code, ") })
        addView(line("Pegar lo copiado") { d.dismiss(); getSystemService(android.content.ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(this@MainActivity)?.let { write(it.toString()) } })
        addView(line("Crear un atajo") { d.dismiss(); edit(-1) })
    }

    // ---- Modelo y esfuerzo ----

    internal fun pill(): CharSequence = android.text.SpannableStringBuilder(mind.chosen()?.name ?: "Automático").also { b -> mind.effort()?.let { e -> val n = b.length; b.append("  ").append(e.label); b.setSpan(android.text.style.ForegroundColorSpan(soft), n, b.length, 0) } }

    internal fun option(name: String, about: String, on: Boolean, action: () -> Unit) = row().apply {
        setPadding(dp(12), dp(9), dp(8), dp(9)); minimumHeight = dp(56); background = ripple(round(0, 16)); isSelected = on; contentDescription = "$name. $about" + if (on) ". Elegido" else ""
        addView(column().apply { addView(label(name, 17f, if (on) sky else cream)); if (about.isNotEmpty()) addView(label(about, 14f, soft)) }, LinearLayout.LayoutParams(0, -2, 1f))
        if (on) addView(ImageView(this@MainActivity).apply { setImageResource(R.drawable.ic_check); imageTintList = ColorStateList.valueOf(sky) }, square(24))
        setOnClickListener { action() }
    }
    internal fun entry(name: String, value: String, action: () -> Unit) = row().apply {
        setPadding(dp(12), 0, dp(4), 0); minimumHeight = dp(54); background = ripple(round(0, 16)); contentDescription = "$name. $value"
        addView(label(name, 17f, cream), LinearLayout.LayoutParams(0, -2, 1f)); if (value.isNotEmpty()) addView(label(value, 16f, soft))
        addView(ImageView(this@MainActivity).apply { setImageResource(R.drawable.ic_next); imageTintList = ColorStateList.valueOf(soft); scaleType = ImageView.ScaleType.CENTER }, square(28)); setOnClickListener { action() }
    }
    internal fun rule() = View(this).apply { setBackgroundColor(edge) } to LinearLayout.LayoutParams(-1, dp(1)).apply { setMargins(dp(12), dp(8), dp(12), dp(8)) }

    internal fun models(): Unit = panel("Modelo") { d ->
        val now = mind.chosen(); val last = Specs.all.firstOrNull { it.id == store.answering }?.label?.substringBefore(" (")
        fun pick(m: Model?) { mind.choose(m); d.dismiss(); refresh(State.now) }
        if (now != null && last != null && store.answering != now.provider) addView(label("La última respuesta la dio $last.", 14f, soft), params(h = 12, v = 4))
        addView(option("Automático", "Usa el que esté disponible y conteste más rápido" + if (now == null && last != null) ". Recién contestó $last" else "", now == null) { pick(null) })
        mind.models().forEach { m -> val stuck = mind.cooldowns.get(m.provider) ?: mind.cooldowns.get(m.tag)
            addView(option(m.name, if (stuck == null) m.about else if (stuck.kind == Kind.MODEL) "No está disponible" else mind.status(m.provider).let { if (it.startsWith("Lista.")) "No contestó recién" else it.trimEnd('.') }, m.tag == now?.tag) { pick(m) }) }
        rule().let { (v, p) -> addView(v, p) }
        val e = mind.effort()
        if (e != null) addView(entry("Esfuerzo", e.label) { d.dismiss(); efforts() }) else addView(label("${now?.name} no deja elegir el esfuerzo.", 14f, soft), params(h = 12, v = 8))
        addView(entry("Conectar más modelos", "") { d.dismiss(); open("conexiones") })
        if (now != null) addView(label("Si el elegido no contesta, sigue otro para no dejarte sin respuesta.", 14f, soft), params(h = 12, v = 6))
    }

    internal fun efforts() = panel("Esfuerzo") { d ->
        val now = mind.effort()
        Models.efforts(mind.chosen()?.provider).forEach { e -> addView(option(e.label, e.about, e == now) { store.effort = e; d.dismiss(); refresh(State.now) }) }
    }

    // ---- Conexiones ----

    /** Lo que se escribe para la propia app: una clave, o «conectar NVIDIA». No sale del teléfono. */
    internal fun own(text: String): Boolean {
        Keys.find(text)?.let { received(it, text); return true }
        if (Ear.asks(text)) { open("oido"); return true }
        val s = Setup.parse(text) ?: return false
        if (s.connect != null) connect(s.connect) else if (s.list) open("conexiones") else return false
        return true
    }

    /** Llegó una clave escrita en la charla: se guarda cifrada, y ni la charla ni las IA la ven. */
    internal fun received(f: Keys.Found, text: String) {
        fun tell(ok: Boolean, t: String) = State.add(Message(false, t, error = !ok))
        fun save(id: String) {
            if (links.how(id) != Connections.How.KEY || id == "cloudflare" && store.account.isEmpty()) { connect(id, f.key); return }
            State.add(Message(true, "Clave de ${Setup.service(id).label} ••••")); tell(true, "La estoy probando…")
            Thread { val (ok, r) = links.connect(id, f.key); runOnUiThread { tell(ok, r); connected(id, ok) } }.start()
        }
        val id = f.service
        when {
            f.forbidden -> tell(false, "Esa es la clave secreta de Supabase y no se puede usar en el teléfono. No la guardé ni la mandé. Copiá la pública, que empieza con sb_publishable.")
            id != null && links.how(id) == Connections.How.KEY && links.has(id) -> pick("¿Cambio la clave de ${Setup.service(id).label.substringBefore(" (")}?", listOf("Sí, usar la nueva" to { save(id) }, "No, dejar la que está" to {}))
            id != null -> save(id)
            else -> pick("Parece una clave. ¿De qué es?", (if (f.key.startsWith("AIza")) listOf("gemini", "youtube") else Setup.SERVICES.map { it.id }.filter { links.how(it) == Connections.How.KEY || it == "code" }).map { Setup.service(it).label to { save(it) } } +
                (if (f.key.startsWith("AIza")) emptyList() else listOf("No es una clave, mandalo igual" to { if (mic()) { store.on = true; AdaService.send(this, AdaService.SAY, text.trim()) } else askPermissions() })))
        }
    }

    internal fun connected(id: String, ok: Boolean) { if (ok && id == "elevenlabs" && mic() && store.on) AdaService.send(this, AdaService.CONFIG); if (screen == "conexiones") open(screen) else refresh(State.now) }

    internal fun connections(): View = page("Conexiones", "Tocá una para conectarla. Las claves quedan cifradas en el teléfono.") {
        addView(Carousel(this@MainActivity, listOf("correo", "", "notion", "gemini", "github", "canva", "youtube", "todoist", "groq", "elevenlabs", "linear", "clickup", "jira", "huggingface").map { if (it.isEmpty()) 0 else resources.getIdentifier("mk_$it", "drawable", packageName) }), LinearLayout.LayoutParams(-1, -2).apply { setMargins(-dp(16), 0, -dp(16), dp(8)) })
        val ask = field("Pegá una clave o escribí un nombre", "").apply { contentDescription = "Pegá una clave o escribí qué conectar"; imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_FULLSCREEN; importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS }
        fun send() { val t = ask.text.toString(); if (t.isBlank()) return; ask.setText("")
            val f = Keys.find(t); if (f != null) { open("chat"); received(f, t); return }
            val id = Setup.parse(t)?.connect ?: Setup.mentioned(t); if (id != null) connect(id) else Toast.makeText(this@MainActivity, "Eso todavía no lo sé conectar", Toast.LENGTH_LONG).show() }
        ask.setOnEditorActionListener { _, _, _ -> send(); true }
        addView(row().apply { addView(ask, LinearLayout.LayoutParams(0, -2, 1f)); addView(icon(R.drawable.ic_send, "Conectar lo escrito") { send() }, square(48)) }, params())
        fun group(title: String, ids: List<String>) { section(title); addView(column().apply { background = round(panel, 24); setPadding(dp(6), dp(6), dp(6), dp(6)); ids.forEach { addView(link(it)) } }, params()) }
        group("Tus cuentas", listOf("correo", "github", "chamigo")); group("Otras apps", Setup.KNOWN.map { it.id } + mind.apps.all.map { it.id }.filter { it.startsWith("mcp:") } + "otra")
        group("Inteligencias artificiales", store.order); group("Voz, música y búsquedas", listOf("youtube", "audd", "acrcloud", "tavily", "elevenlabs")); group("Programas y nube", listOf("code", "supabase"))
        addView(label("Los nombres y los íconos son de cada empresa. El calendario y las cuentas que no estén acá las maneja Duet.", 14f, soft), params(v = 14))
        refresh = {}
    }

    /** El ícono de cada app, tal cual es, sobre una ficha blanca. El de Duet sale de la propia app. */
    internal fun logo(id: String, side: Int = 40) = ImageView(this).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        if (id == "chamigo") { setImageBitmap(DuetVoice.face(this@MainActivity, dp(side))); clipToOutline = true; background = round(-1, side * 3 / 10); return@apply }
        val r = resources.getIdentifier("mk_$id", "drawable", packageName); val p = dp(side * 19 / 100); setPadding(p, p, p, p); background = round(-1, side * 3 / 10); setImageResource(if (id == "otra") R.drawable.ic_plus else if (r != 0) r else R.drawable.mk_mcp); if (id == "otra") { background = round(0xFF2E2539.toInt(), side * 3 / 10); imageTintList = ColorStateList.valueOf(cream) } }

    internal fun link(id: String) = row().apply {
        val other = id == "otra"; val on = !other && links.has(id); val sick = links.trouble(id); val name = if (other) "Otra app" else mind.apps.get(id)?.label ?: Setup.service(id).label; val state = if (other) "Cualquiera que tenga dirección MCP" else links.status(id)
        addView(logo(id), square(40).apply { rightMargin = dp(12) })
        setPadding(dp(12), dp(8), dp(8), dp(8)); minimumHeight = dp(60); background = ripple(round(0, 18)); contentDescription = "$name. $state"
        addView(column().apply { addView(label(name, 17f, cream)); addView(label(state, 14f, if (sick) bad else soft)) }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(8) })
        if (on && !sick) addView(ImageView(this@MainActivity).apply { setImageResource(R.drawable.ic_check); imageTintList = ColorStateList.valueOf(sky) }, square(24)) else addView(label(if (sick) "Revisar" else if (id == "chamigo") "Instalar" else if (other) "Agregar" else "Conectar", 16f, sky))
        setOnClickListener { if (other || id.startsWith("mcp:")) other(id) else connect(id) }
    }

    /** Conectar algo en dos toques: abrir la página de la clave, y pegarla. */
    internal fun connect(id: String, key: String = ""): Unit = panel(Setup.service(id).label) { d ->
        val info = links.info(id); val how = links.how(id); val on = links.has(id)
        addView(label(info.what, 15f, soft), params(h = 12).apply { bottomMargin = dp(6) })
        if (store.avoidTraining && Specs.all.any { it.id == id && it.trains }) addView(label("Tenés activado «Evitar proveedores que entrenan con mis datos», así que no lo voy a usar.", 15f, bad), params(h = 12, v = 4))
        val inside = column().apply { setPadding(dp(12), 0, dp(12), 0) }; addView(inside)
        if (how == Connections.How.MCP) { hooked(inside, d, id, on) { k -> Setup.KNOWN.first { it.id == id }.let { mind.apps.connect(id, it.label, it.url, k) } }; return@panel }
        if (how == Connections.How.MAIL) { post(inside, d, on); return@panel }
        info.steps.forEachIndexed { i, (t, u) -> inside.link("${i + 1}. $t", u) }
        if (how == Connections.How.APP) {
            inside.addView(button(if (on) "Abrir Duet" else "Buscar en Play Store", true) { d.dismiss(); if (on) start(app.ada.movil.core.To.DUET.pkg) else go(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + app.ada.movil.core.To.DUET.pkg))) }, params(v = 8)); return@panel
        }
        if (how == Connections.How.SETTINGS) { inside.addView(button(if (on) "Ver en Ajustes" else "Cargar los datos", true) { d.dismiss(); store.cloudOn = true; open("ajustes") }, params(v = 8)); return@panel }
        val extra = when (id) { "cloudflare" -> inside.input("Número de cuenta (Account ID)", "32 letras y números", store.account); "code" -> inside.input("Dirección de la rutina", "https://api.anthropic.com/v1/claude_code/routines/…/fire", store.codeUrl); "acrcloud" -> inside.input("Host", "identify-….acrcloud.com", store.acrKey.substringBefore('\n')); else -> null }
        val extra2 = if (id == "acrcloud") inside.input("Access Key", "32 letras y números", "", secret = true) else null
        val field = inside.input("${info.steps.size + 1}. Copiá la clave y tocá el botón", if (on) "Ya hay una guardada" else info.hint, key, secret = true)
        val result = label("", 15f, soft).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        fun show(ok: Boolean?, t: String) { result.text = t; result.setTextColor(if (ok == null) soft else if (ok) sky else bad) }
        val main = button(if (key.isEmpty()) "Pegar y conectar" else "Conectar", true) {}
        main.setOnClickListener {
            val typed = field.text.toString().ifBlank { getSystemService(android.content.ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this@MainActivity)?.toString().orEmpty() }
            // Si se copió con algo de texto alrededor, se queda con la clave.
            val k = (Keys.find(typed)?.key ?: typed).filterNot { it.isWhitespace() }; val kind = Keys.kind(k)
            when {
                k.isEmpty() -> show(false, "Todavía no copiaste ninguna clave.")
                k.length < 12 || k.startsWith("http") -> show(false, "Lo que copiaste no parece una clave.")
                kind != null && kind != id && !(id == "youtube" && k.startsWith("AQ.")) -> show(false, "Esa clave es de ${Setup.service(kind).label}, no de esta conexión.")
                else -> { main.isEnabled = false; show(null, "Probando…")
                    Thread { val (ok, r) = links.connect(id, k, extra?.text?.toString()?.trim().orEmpty() + (extra2?.let { "\n" + it.text.toString().trim() } ?: "")); runOnUiThread {
                        main.isEnabled = true; show(ok, r); if (ok) { field.setText(""); connected(id, true) }
                    } }.start() }
            }
        }
        inside.addView(main, params(v = 10)); inside.addView(result, params(v = 2))
        if (on) inside.addView(row().apply {
            if (how == Connections.How.KEY) addView(button("Probar", false) { show(null, "Probando…"); Thread { val r = links.test(id); runOnUiThread { show(r == Router.OK, r) } }.start() }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(10) })
            addView(button("Desconectar", false) { links.remove(id); d.dismiss(); connected(id, false) })
        }, params(v = 6))
    }

    /** Una app por MCP: un botón, el permiso en su página, y vuelve. */
    private fun hooked(box: LinearLayout, d: android.app.Dialog, id: String, on: Boolean, go: (String) -> Apps.Step) {
        val result = label("", 15f, soft).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }; fun show(ok: Boolean?, t: String) { result.text = t; result.setTextColor(if (ok == null) soft else if (ok) sky else bad) }
        if (on) box.addView(label("Lo que sé hacer: " + mind.apps.get(id)!!.tools.let { l -> l.take(12).joinToString(", ") { it.title.ifBlank { it.name.replace('_', ' ').replace('-', ' ') } } + if (l.size > 12) " y ${l.size - 12} más" else "" } + ".", 15f, cream), params(v = 6))
        else { val main = button("Conectar", true) {}; main.setOnClickListener { main.isEnabled = false; show(null, "Conectando…"); Thread { val s = go(""); runOnUiThread { main.isEnabled = true; show(s.ok, s.said); if (s.page != null) go(Intent(Intent.ACTION_VIEW, Uri.parse(s.page))) else if (s.ok) { mind.reload(); d.dismiss(); toast(s.said); connected(id, true) } } }.start() }; box.addView(main, params(v = 10)) }
        box.addView(result, params(v = 2)); if (on) box.addView(ends(d, id, ::show), params(v = 6))
    }
    private fun ends(d: android.app.Dialog, id: String, show: (Boolean?, String) -> Unit) = row().apply {
        addView(button("Probar", false) { show(null, "Probando…"); Thread { val r = links.test(id); runOnUiThread { show(r == Router.OK, if (r == Router.OK) "Anda bien." else r) } }.start() }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(10) })
        addView(button("Desconectar", false) { links.remove(id); mind.reload(); d.dismiss(); connected(id, false) }) }

    /** Cualquier otra app: con la dirección alcanza. */
    internal fun other(id: String): Unit = panel(mind.apps.get(id)?.label ?: "Otra app") { d ->
        val inside = column().apply { setPadding(dp(12), 0, dp(12), 0) }
        if (id != "otra") { addView(inside); hooked(inside, d, id, true) { Apps.Step(false, "") }; return@panel }
        addView(label("Buscá en la ayuda de la app «MCP» y pegá la dirección que te da. Conectá solo las que conozcas: van a recibir lo que les pidas.", 15f, soft), params(h = 12)); addView(inside)
        val url = inside.input("Dirección", "https://mcp.ejemplo.com/mcp", ""); url.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI; val name = inside.input("Nombre, si querés", "Mi app", ""); val key = inside.input("Clave, solo si la app la pide", "Casi nunca hace falta", "", secret = true)
        val result = label("", 15f, soft).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }; val main = button("Conectar", true) {}
        main.setOnClickListener { val u = url.text.toString().trim(); if (u.isEmpty()) { result.text = "Falta la dirección."; result.setTextColor(bad); return@setOnClickListener }; main.isEnabled = false; result.text = "Conectando…"; result.setTextColor(soft)
            Thread { val s = mind.apps.connect(Apps.id(u), name.text.toString().trim().ifEmpty { Apps.name(u) }, u, key.text.toString().trim()); runOnUiThread { main.isEnabled = true; result.text = s.said; result.setTextColor(if (s.ok) sky else bad); if (s.page != null) go(Intent(Intent.ACTION_VIEW, Uri.parse(s.page))) else if (s.ok) { mind.reload(); d.dismiss(); toast(s.said); connected("", true) } } }.start() }
        inside.addView(main, params(v = 10)); inside.addView(result, params(v = 2))
    }

    private fun post(box: LinearLayout, d: android.app.Dialog, on: Boolean) {
        val result = label("", 15f, soft).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }; fun show(ok: Boolean?, t: String) { result.text = t; result.setTextColor(if (ok == null) soft else if (ok) sky else bad) }
        if (on) { box.addView(label(links.status("correo"), 16f, cream), params(v = 6)); box.addView(result, params(v = 2)); box.addView(ends(d, "correo", ::show), params(v = 6)); return }
        box.addView(label("Google pide una contraseña aparte, que sirve solo para esto y se puede borrar cuando quieras. No pongas la de siempre.", 15f, soft), params(v = 4))
        box.link("1. Activar la verificación en dos pasos, si no la tenés", "https://myaccount.google.com/signinoptions/two-step-verification"); box.link("2. Crear la contraseña de aplicación", "https://myaccount.google.com/apppasswords"); box.link("Con Yahoo se crea acá", "https://login.yahoo.com/account/security")
        val user = box.input("Tu correo", "nombre@gmail.com", ""); user.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS; val pass = box.input("3. Pegá las 16 letras", "abcd efgh ijkl mnop", "", secret = true)
        val main = button("Conectar", true) {}
        main.setOnClickListener { val u = user.text.toString().trim(); val p = pass.text.toString().filterNot { it.isWhitespace() }
            if (u.isEmpty() || p.isEmpty()) { show(false, "Falta ${if (u.isEmpty()) "tu correo" else "la contraseña de aplicación"}."); return@setOnClickListener }
            main.isEnabled = false; show(null, "Probando…"); Thread { val s = mind.apps.mail(u, p, true); runOnUiThread { main.isEnabled = true; show(s.ok, s.said); if (s.ok) { pass.setText(""); mind.reload(); d.dismiss(); toast(s.said); connected("correo", true) } } }.start() }
        box.addView(main, params(v = 10)); box.addView(result, params(v = 2))
    }

    // ---- Actividad y atajos ----

    /** Una pantalla con título, contenido y la navegación abajo. */
    internal fun page(title: String, about: String, fill: LinearLayout.() -> Unit): View {
        val page = FrameLayout(this); val list = column()
        list.addView(label(title, 28f, cream, bold = true).apply { tag = Turn.HEAD }); if (about.isNotEmpty()) list.addView(label(about, 16f, soft), params().apply { topMargin = dp(4) }); (list.getChildAt(list.childCount - 1).layoutParams as LinearLayout.LayoutParams).bottomMargin = dp(12); list.fill()
        page.addView(ScrollView(this).apply { addView(list); isVerticalScrollBarEnabled = false }, FrameLayout.LayoutParams(-1, -1))
        page.addView(column().apply { tag = Turn.DOCK; setPadding(dp(16), dp(28), dp(16), dp(10)); background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(ink, ink, ink and 0xFFFFFF)); addView(nav()) }, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        list.clipToPadding = false; list.clipChildren = false
        fit = { list.setPadding(dp(16), top + dp(20), dp(16), dp(110)) }
        return page
    }

    internal fun activity(): View {
        val box = column(); var drawn: List<Errand>? = null
        refresh = { s -> if (drawn !== s.errands) { drawn = s.errands; box.removeAllViews()
            did(box); if (s.errands.isNotEmpty()) box.section("Lo que pasé a otros") else if (box.childCount == 0) box.addView(label("Todavía no hay nada. Probá con «recordame mañana a las 9 llamar al banco».", 16f, soft), params(v = 12))
            s.errands.reversed().forEach { e -> box.addView(card().apply {
                addView(row().apply { addView(label(e.to, 15f, gold, bold = true), LinearLayout.LayoutParams(0, -2, 1f)); addView(label(java.text.SimpleDateFormat("d/M, H:mm", java.util.Locale("es", "AR")).format(java.util.Date(e.at)), 14f, soft)) })
                addView(label(e.text, 16f, cream), params(v = 4)); addView(label(e.status, 14f, if (e.status == "Enviado") soft else if (e.status == "Mandado") soft else bad))
                foreground = ripple(round(0, 26)); setOnClickListener { pick(e.to, listOf("Abrir" to { visit(e) }, "Mandar de nuevo" to { write("${e.to}, ${e.text}") }, "Quitar de la lista" to { store.errands = store.errands.filter { it.at != e.at }; State.update { copy(errands = store.errands) } })) }
            }, params().apply { topMargin = dp(10) }) }
        } }
        return page("Actividad", "Lo que hice y lo que le pasé a otros.") { addView(box) }
    }

    internal fun visit(e: Errand) { if (e.link.isNotEmpty()) go(Intent(Intent.ACTION_VIEW, Uri.parse(e.link))) else start(if (e.to == app.ada.movil.core.To.DUET.label) app.ada.movil.core.To.DUET.pkg else app.ada.movil.core.To.CLAUDE.pkg) }
    internal fun start(pkg: String) { packageManager.getLaunchIntentForPackage(pkg)?.let { go(it) } ?: Toast.makeText(this, "Esa app no está instalada", Toast.LENGTH_SHORT).show() }

    internal fun shortcuts(): View = page("Atajos y widgets", "Tocá un atajo para usarlo. Mantené apretado para cambiarlo.") {
        store.shortcuts.chunked(2).forEachIndexed { r, two -> addView(row().apply {
            two.forEachIndexed { k, (t, text) -> addView(card().apply {
                minimumHeight = dp(96); addView(label(t, 17f, cream, bold = true)); addView(label(if (text.endsWith(" ")) "$text…" else text, 14f, soft).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
                foreground = ripple(round(0, 26)); contentDescription = "$t. $text"; setOnClickListener { run(text) }; setOnLongClickListener { edit(r * 2 + k); true }
            }, LinearLayout.LayoutParams(0, -1, 1f).apply { if (k == 0) rightMargin = dp(10) }) }
            if (two.size == 1) addView(View(this@MainActivity), LinearLayout.LayoutParams(0, 1, 1f))
        }, params().apply { topMargin = dp(10) }) }
        addView(button("Crear un atajo", false) { edit(-1) }, params(v = 14))
        fun kinds(l: List<Widgets.Kind>, tip: String, where: String) { val b = Book.get(this@MainActivity).habits.takeIf { it.all.isNotEmpty() } ?: Widgets.sample()
            val home = l === Widgets.all
            l.forEachIndexed { i, w -> addView(column().apply { setPadding(dp(14), dp(12), dp(14), dp(12)); background = ripple(round(panel, 22, edge)); contentDescription = (if (home) "Agregar ${w.name} a la $where. " else "${w.name}, para la $where. ") + w.about; setOnClickListener { if (!home || !Widgets.pin(this@MainActivity, w)) toast(tip) }
                addView(row().apply { addView(column().apply { addView(label(w.name, 16f, cream, bold = true)); addView(label(w.about, 14f, soft)) }, LinearLayout.LayoutParams(0, -2, 1f)); if (home) addView(ImageView(this@MainActivity).apply { setImageResource(R.drawable.ic_plus); imageTintList = ColorStateList.valueOf(soft) }, square(22)) })
                // Una muestra de verdad, con lo de la persona. No se toca: el toque agrega el widget.
                val f = object : FrameLayout(this@MainActivity) { override fun onInterceptTouchEvent(e: android.view.MotionEvent) = true }; f.isClickable = false; f.background = round(0xFF14121A.toInt(), 22); f.clipToOutline = true; f.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS; f.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    // De a una, para que la pantalla abra enseguida.
                    f.postDelayed({ runCatching { f.addView(Widgets.sample(applicationContext, w, b).apply(applicationContext, android.appwidget.AppWidgetHostView(applicationContext)), FrameLayout.LayoutParams(-1, -1)) }.onFailure { android.util.Log.w("ADA", "muestra", it) } }, 40L * i + 60)
                    val high = if (w.type == BarWidget::class.java || w.type == MoodWidget::class.java) 80 else if (w.type == HabitsWidget::class.java) 264 else w.h; val wide = if (w.type == BarWidget::class.java || w.type == MoodWidget::class.java || w.type == HabitsWidget::class.java) 350 else w.w; val most = ((resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt() - 60)
                    addView(f, LinearLayout.LayoutParams(dp(minOf(wide, most)), dp(high)).apply { topMargin = dp(12); gravity = Gravity.CENTER_HORIZONTAL })
            }, params(v = 5)) } }
        section("En tu pantalla de inicio")
        kinds(Widgets.all, "Mantené apretada la pantalla de inicio, tocá Widgets y buscá ADA", "pantalla de inicio")
        addView(entry("Botones del widget de atajos", Widgets.chosen(this@MainActivity).joinToString { it.label }.let { if (it.length > 26) it.take(25) + "…" else it }) { panel("Elegí cuatro, en orden") { d -> val now = ArrayList<String>()
            val boxes = Widgets.keys.map { k -> line(k.label) {} }; boxes.forEachIndexed { i, v -> val k = Widgets.keys[i]; v.setOnClickListener { if (!now.remove(k.id)) now += k.id; boxes.forEachIndexed { n, b -> val at = now.indexOf(Widgets.keys[n].id); b.text = Widgets.keys[n].label + if (at >= 0) "  ·  ${at + 1}" else ""; b.setTextColor(if (at >= 0) gold else cream) }
                if (now.size == 4) { store.barKeys = now; Widgets.refresh(this@MainActivity); d.dismiss(); open("atajos") } }; addView(v) } } })
        section("En la pantalla de bloqueo")
        addView(label("Van debajo del reloj, en los Samsung con Android 15 o más nuevo. Con el teléfono bloqueado, mantené apretado un lugar vacío, tocá el espacio de widgets que está debajo del reloj y elegí ADA. Entran cuatro chicos o dos largos.", 15f, soft), params())
        kinds(Widgets.lock, "Se agrega desde la pantalla de bloqueo", "pantalla de bloqueo")
        toggle("Tarjeta fija", "Un aviso silencioso con lo que falta hoy, que se ve sin desbloquear. Si solo aparece el ícono, cambialo en los ajustes del teléfono: Pantalla de bloqueo, Notificaciones.", store.lockCard) { store.lockCard = it; store.lockAway = 0; LockCard.show(this@MainActivity) }
        toggle("Mostrar los nombres", "En la tarjeta y en «Lo que sigue» se ve cuál es, con el botón para marcarlo. Lo puede leer y tocar cualquiera que tenga el teléfono. Apagado, solo se ven cantidades.", store.lockNames) { store.lockNames = it; Widgets.refresh(this@MainActivity) }
        addView(label("¿No aparece ADA debajo del reloj? Con LockStar, que es de Samsung y está en Good Lock, si tu modelo lo permite, se puede poner ahí un widget de la pantalla de inicio.", 14f, soft), params(v = 8))
        Thread { Widgets.samples(applicationContext) }.start()
        refresh = {}; if (!Hands.included(this@MainActivity)) return@page
        section("Apps que puedo manejar")
        addView(label(if (store.trusted.isEmpty()) "Ninguna sin preguntarte. Cuando necesite una, te pido permiso; si le decís «siempre», aparece acá." else "En estas entro sin preguntarte. Igual te pregunto antes de enviar, pagar, borrar o publicar.", 15f, soft), params())
        store.trusted.forEach { p -> addView(row().apply { addView(label(runCatching { packageManager.run { getApplicationLabel(getApplicationInfo(p, 0)).toString() } }.getOrDefault(p), 17f, cream), LinearLayout.LayoutParams(0, -2, 1f)); addView(button("Quitar", false) { store.trusted -= p; open("atajos") }) }, params(v = 6)) }
        refresh = {}
    }

    internal fun edit(at: Int) {
        val old = store.shortcuts.getOrNull(at); val col = column().apply { setPadding(dp(22), dp(8), dp(22), 0) }
        val name = col.input("Nombre", "Mi atajo", old?.first.orEmpty()); val text = col.input("Qué me decís", "Duet, mandame el resumen del día", old?.second.orEmpty())
        col.addView(label("Si termina en un espacio, queda escrito para que lo completes.", 14f, soft), params(v = 6))
        val b = Popup(this).setTitle(if (old == null) "Atajo nuevo" else "Cambiar atajo").setView(col).setPositiveButton("Guardar") { _, _ ->
            if (name.text.isNotBlank() && text.text.isNotBlank()) { val n = name.text.toString().trim() to text.text.toString().trimStart(); store.shortcuts = if (old == null) store.shortcuts + n else store.shortcuts.toMutableList().also { it[at] = n }; open(screen) }
        }.setNegativeButton("Cancelar", null)
        if (old != null) col.addView(line("Ponerlo en la pantalla de inicio") { val m = getSystemService(android.content.pm.ShortcutManager::class.java)
            if (m.isRequestPinShortcutSupported) m.requestPinShortcut(android.content.pm.ShortcutInfo.Builder(this, "atajo-${old.first}").setShortLabel(old.first).setIcon(android.graphics.drawable.Icon.createWithResource(this, R.mipmap.ic_launcher)).setIntent(Intent(this, MainActivity::class.java).setAction("app.ada.movil.ATAJO").putExtra("nombre", old.first)).build(), null) else toast("Tu pantalla de inicio no deja agregarlo desde acá") }.apply { setTextColor(sky) })
        if (old != null) b.setNeutralButton("Borrar") { _, _ -> store.shortcuts = store.shortcuts.filterIndexed { i, _ -> i != at }; open(screen) }
        b.show()
    }

    internal fun forget() { Popup(this).setMessage(if (mind.sync.signedIn()) "¿Borrar todas las charlas, también de la copia en la nube?" else "¿Borrar todas las charlas?").setPositiveButton("Borrar") { _, _ -> mind.forgetChat() }.setNegativeButton("Cancelar", null).show() }

    // ---- Ajustes ----

    internal fun settings(): View {
        val col = column()
        col.addView(row().apply { addView(label("Ajustes", 26f, cream, bold = true), LinearLayout.LayoutParams(0, -2, 1f)); addView(button("Listo", true) { open("chat") }) }, params(h = 20, v = 12))
        val body = column().apply { setPadding(dp(20), 0, dp(20), dp(40)) }

        body.section("Color y letra")
        body.addView(Flow(this, dp(8)).apply { Tint.all.forEach { t -> val on = t.id == Tint.now.id
            addView(row().apply { minimumHeight = dp(52); setPadding(dp(8), dp(6), dp(16), dp(6)); background = ripple(round(if (on) Tint.alpha(t.main, 0x33) else panel, 26, if (on) t.main else edge)); isSelected = on; contentDescription = t.label + if (on) ". Elegido" else ""
                addView(View(this@MainActivity).apply { background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(t.glow, t.main, t.deep)).apply { shape = GradientDrawable.OVAL } }, square(34)); addView(label(t.label, 15f, cream), LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(10) })
                setOnClickListener { keep(); store.tint = t.id; Widgets.refresh(this@MainActivity); AdaService.instance?.recolor(); open("ajustes") } }) } }, params())
        looks(body)

        body.section("Para escucharte siempre")
        body.step("Micrófono y notificaciones", "Sin esto no puedo oírte.", mic()) { askPermissions() }
        body.step("Ser la asistente del teléfono", "Así vuelvo sola cuando reiniciás y puedo ver la pantalla cuando me lo pedís. Reemplazo a Gemini en el botón de asistente.", isAssistant()) { askAssistant() }
        body.step("Aparecer encima", "Para la pestaña, la burbuja, el reborde de luz y para abrir apps desde cualquier lado.", Settings.canDrawOverlays(this)) { go(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }
        body.step("Batería sin restricciones", "Para que Android no me duerma.", getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)) { go(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))) }
        body.step("Sin el aviso de que te escucho", "Android me obliga a ponerlo, y solo vos lo podés sacar: tocá acá y apagá «ADA despierta». Te sigo escuchando igual, y los demás avisos quedan.", AdaService.hidden(this)) { go(AdaService.unseen(this)) }
        maker()?.let { body.addView(label(it, 14f, soft), params(v = 8)) }
        val taught = store.loadPrint().calls.filterKeys { it.isNotEmpty() }
        body.step("Enseñarme cómo me llamás", if (taught.isNotEmpty()) "Me llamás con " + taught.keys.joinToString(", ") { "«$it»" } + "." else "Escribís cómo querés llamarme y lo decís cuatro veces, a tu velocidad.", taught.isNotEmpty()) { open("voz") }
        body.step("Test de transcripción", if (store.earScore >= 0) "La última vez entendí ${store.earScore} de cada 100 palabras. También podés decir o escribir «test_transcript»." else "Leés unas frases a tu velocidad y aprendo a entender tu tonada. También podés decir o escribir «test_transcript».", store.earScore >= 0) { open("oido") }

        body.addView(label("Hasta dónde te escucho", 16f, cream), params(v = 10))
        body.addView(label("Aprendo con qué fuerza me llega tu voz y dejo afuera lo que suena más bajo, como la tele o gente lejos.", 14f, soft), params(v = 2))
        val reach = RadioGroup(this); val far = listOf("Solo cerca del celular" to Near.CLOSE, "Normal" to Near.NORMAL, "Todo, también de lejos" to Near.ALL)
        far.forEachIndexed { i, (t, v) -> reach.addView(RadioButton(this).apply { id = 300 + i; text = t; textSize = 16f; setTextColor(cream); buttonTintList = tint(); minHeight = dp(48); isChecked = v == store.near }) }
        reach.setOnCheckedChangeListener { _, i -> store.near = far[i - 300].second }
        body.addView(reach)
        body.toggle("Simple con el celular bloqueado", "Música, volumen, linterna y hora sin pedirte que lo desbloquees. Cualquiera que tenga el celular podría usarlo.", store.whileLocked) { store.whileLocked = it }

        body.section("La pestaña del costado")
        fun again() { State.floating?.invoke(State.now) }
        body.toggle("Pestaña", "Te muestro cosas mías, estés en la app que estés. Tocala para abrirla y tocá afuera para guardarla. Arrastrala, abierta o cerrada, a cualquier borde o esquina, o dejala suelta.", store.island) { store.island = it; again() }
        body.toggle("Cuando hablamos", "Lo que decís y lo que te contesto. Apagado, vuelve la burbuja.", store.islandTalk) { store.islandTalk = it; again() }
        body.toggle("Mis avisos", "Hábitos, recordatorios, eventos y lo de Duet, con sus botones.", store.islandNews) { store.islandNews = it }
        body.toggle("Música", "Barritas mientras suena, y botones para pausar o cambiar de tema.", store.islandMusic) { store.islandMusic = it; again() }
        if (Tunes.included(this)) body.step("Ver canción y tapa", "El nombre, la tapa y los colores de lo que suene en cualquier app. No leo tus notificaciones.", Tunes.door(this) != null) { askTunes() }
        body.toggle("Al enchufar el cargador", "Cuánta batería hay, por unos segundos.", store.islandPower) { store.islandPower = it }
        body.toggle("Dejarla siempre a mano", "Aunque no pase nada: abrila y tenés la semana, lo que sigue, tus atajos y un menú corto. Se ve solo fuera de la app.", store.islandStays) { store.islandStays = it; again() }
        body.toggle("Solo una barrita", "Escondida del todo, queda una rayita gris en el borde: tocala y se abre el menú. También con «Ocultar», ahí mismo.", store.islandThin) { store.islandThin = it; again() }
        body.addView(button("Probar la pestaña", false) { toast(Island.demo(this)) }, params(v = 8)); body.addView(button("Volverla a su lugar", false) { store.islandAt = 0.25f; store.islandDock = app.ada.movil.core.Dock.LEFT; store.islandX = 0.5f; again(); toast("Listo") }, params(v = 4))

        body.section("Cómo aparezco sobre otras apps")
        body.toggle("Burbuja", "Con lo que decís y lo que te contesto, que podés mover, agrandar y cerrar. Con la pestaña prendida, sale solo si la abrís desde ahí.", store.bubble) { store.bubble = it; State.floating?.invoke(State.now) }
        body.toggle("Dejarla siempre a mano", "El círculo queda en pantalla aunque no estemos hablando. Tocalo y te escucho, sin llamarme.", store.bubbleStays) { store.bubbleStays = it }
        body.toggle("Mostrar lo que voy entendiendo", "Vas viendo tus palabras mientras hablás. Se hace en el teléfono y gasta un poco más de batería.", store.liveText) { store.liveText = it }
        body.addView(button("Volver la burbuja a su lugar", false) { store.bubbleHome(); toast("Listo") }, params(v = 8))

        body.section("Ver la pantalla")
        body.toggle("Mirar cuando te lo pido", "Decime «explicame lo que hay en la pantalla» o «¿qué dice esta imagen?» desde cualquier app. Miro una sola vez por pedido, nunca por mi cuenta. Lo que se ve va a la IA que tengas elegida, y la captura se borra al día siguiente. Apagado, te pregunto antes.", store.mayLook) { store.mayLook = it }
        body.toggle("Verla cada vez que te llamo", "Desde que me llamás hasta que cortamos, miro la pantalla cuando terminás de hablar, para saber de qué me hablás. Apagado, la compartís vos, diciendo o escribiendo «mirá mi pantalla» o «vení a ver esto». Para dejar de mostrarla, «no mires más».", store.shareCalls) { store.shareCalls = it }
        if (!isAssistant()) body.addView(label("Falta elegirme como asistente del teléfono, arriba de todo.", 14f, gold), params(v = 6))

        dayOptions(body)

        body.section("Hábitos")
        health(body)
        body.toggle("Recordármelos hablando", "A la hora de cada uno te lo digo, si estás cerca y el celular no está en silencio. Apagada, solo te dejo el aviso.", store.habitVoice) { store.habitVoice = it }
        body.toggle("Repaso de la noche", "A las ${app.ada.movil.core.Habits.clock(if (store.nightAt < 0) 1290 else store.nightAt)} te cuento cómo vino el día y te pregunto cómo estás.", store.nightAt >= 0) { store.nightAt = if (it) 21 * 60 + 30 else -1; Reminders.schedule(this) }
        if (store.nightAt >= 0) body.addView(button("Cambiar la hora del repaso", false) { android.app.TimePickerDialog(this, { _, a, b -> store.nightAt = a * 60 + b; Reminders.schedule(this); keep(); open("ajustes") }, store.nightAt / 60, store.nightAt % 60, true).show() }, params(v = 8))

        body.section("Música y videos")
        body.addView(label("Los pongo en YouTube Music y YouTube, con la cuenta que tengas abierta. Para que arranquen solos necesito una clave gratis de YouTube, que alcanza para unas 100 búsquedas por día. Lo que ya buscaste una vez no gasta.", 14f, soft), params())
        val tube = body.input("Clave de YouTube", if (store.youtubeKey.isEmpty()) "Pegala acá" else "Guardada. Escribí otra para cambiarla", "", secret = true)
        pending += { tube.text.toString().filterNot { it.isWhitespace() }.let { if (it.isNotEmpty()) { store.youtubeKey = it; tube.setText(""); tube.hint = "Guardada. Escribí otra para cambiarla" } } }
        body.tester({ if (store.youtubeKey.isEmpty()) "Falta la clave" else mind.finder.test() })
        body.link("1. Activar la API de YouTube", "https://console.cloud.google.com/apis/library/youtube.googleapis.com")
        body.link("2. Crear la clave", "https://console.cloud.google.com/apis/credentials")

        body.section("Reconocer canciones")
        body.addView(label("Preguntame qué canción suena, cantámela, tarareámela o decime una parte de la letra. Escucho 10 segundos, solo cuando lo pedís, y no guardo el audio. Para reconocerla se lo mando a ${if (store.acrKey.isEmpty()) "AudD" else "ACRCloud"}${if (mind.usable("gemini")) " y a Gemini" else ""}. Con el plan gratis, Gemini puede usarlo para mejorar sus productos.", 14f, soft), params())
        if (store.acrKey.isEmpty()) body.addView(label("Con los tarareos puedo errarle: para eso anda mucho mejor ACRCloud, que tiene 14 días de prueba y después es pago.", 14f, soft), params(v = 4))
        body.toggle("Mandar el audio para reconocerla", "Si lo apagás, te vuelvo a preguntar la próxima vez.", store.mayTune) { store.mayTune = it }
        body.addView(button("Conectar AudD o ACRCloud", false) { open("conexiones") }, params(v = 8))

        body.section("Duet, Claude y otras apps")
        bridge(body)
        if (!Hands.included(this)) body.addView(label("En esta versión no manejo otras apps ni leo sus avisos.", 14f, soft), params(v = 6)) else {
        body.step("Manejar otras apps", "Para usar otras apps cuando me lo pidas. Te pregunto antes de entrar a cada una. En la de Duet no toco nada: con él nos dejamos mensajes.", Hands.enabled(this)) { askHands() }
        body.step("Escuchar a Duet", "Si Duet te avisa o te pregunta algo, te lo digo. Le contesto solo después de leerte la respuesta y de que me digas que sí. De otras apps, solo las que elijas.", Notices.enabled(this)) { go(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        heard(body)
        }
        body.addView(label("Claude Code", 16f, cream), params(v = 10))
        body.addView(label("Para que arranque solo, creá una rutina en claude.ai/code/routines, agregale un disparador API y pegá acá la dirección y la clave que te muestra. Sin esto, abro la app de Claude con el pedido.", 14f, soft), params())
        val codeUrl = body.input("Dirección de la rutina", "https://api.anthropic.com/v1/claude_code/routines/…/fire", store.codeUrl)
        val codeKey = body.input("Clave de la rutina", if (store.codeToken.isEmpty()) "Pegala acá" else "Guardada. Escribí otra para cambiarla", "", secret = true)
        pending += {
            val u = codeUrl.text.toString().trim(); if (u.isEmpty()) { store.codeUrl = ""; store.codeToken = "" } else if (app.ada.movil.core.Routine.valid(u)) store.codeUrl = u else Toast.makeText(this, "La dirección de la rutina no es válida", Toast.LENGTH_LONG).show()
            codeKey.text.toString().filterNot { it.isWhitespace() }.let { if (it.isNotEmpty() && u.isNotEmpty()) { store.codeToken = it; codeKey.setText(""); codeKey.hint = "Guardada. Escribí otra para cambiarla" } }
        }
        body.link("Crear la rutina de Claude Code", "https://claude.ai/code/routines")

        brains(body)
        search(body)

        body.section("Nombre y voz")
        val name = body.input("Cómo te digo", "Tu nombre", store.name)
        val eleven = body.input("Clave de ElevenLabs (solo para voces hechas por vos)", if (store.voiceKey.isEmpty()) "No hace falta" else "Guardada. Escribí otra para cambiarla", "", secret = true)
        body.link("Conseguir la clave de ElevenLabs", "https://elevenlabs.io/app/settings/api-keys")
        body.addView(button("Guardar", true) {
            store.name = name.text.toString()
            eleven.text.toString().trim().let { if (it.isNotEmpty()) store.voiceKey = it }
            if (mic() && store.on) AdaService.send(this, AdaService.CONFIG)
            Toast.makeText(this, "Guardado", Toast.LENGTH_SHORT).show(); open("ajustes")
        }, params(v = 14))

        body.section("Charla en vivo")
        body.addView(liveSettings())

        body.section("Cómo me comporto")
        talk(body)
        body.toggle("Seguir la charla", "Después de contestar te escucho 10 segundos sin que me llames. Para cerrarla despedite como quieras: «chau», «gracias, nos vemos», «cerrate».", store.followUp) { store.followUp = it }
        body.toggle("Interrumpirme hablando", "Si me hablás encima, me callo y te escucho. Con un «ajá» o un «sí, claro» sigo de largo.", store.barge) { store.barge = it }
        body.toggle("Pausar la música mientras charlamos", "Apagado, solo le bajo el volumen para que me escuches, y vuelve solo. Prendido, la pauso y sigue al terminar.", store.quiet) { store.quiet = it }
        body.toggle("Atender solo a mi voz", "Aprendo tu voz sola, cada vez que me llamás. Siempre descarto canciones, videos y mi propia voz; prendido, tampoco le contesto a otra gente.", store.onlyMe) { store.onlyMe = it }
        if (store.voices.isNotEmpty()) body.addView(button("Olvidar las voces que aprendí", false) { AdaService.instance?.forgetVoices() ?: run { store.voices = "" }; open("ajustes") }, params(v = 8))
        body.toggle("Filtro de llamadas del teléfono", "Prendelo solo si con el parlante fuerte me callo sola o me contesto a mí misma. El teléfono saca mi voz antes de que me llegue, pero de lejos te oigo un poco peor. Lo más seguro siguen siendo los auriculares.", store.phoneFilter) { store.phoneFilter = it }
        body.addView(label("Cuánto te espero antes de contestar", 16f, cream), params(v = 10))
        body.addView(label("El silencio que dejo pasar por si seguís hablando.", 14f, soft), params(v = 2))
        val waits = RadioGroup(this); val calm = listOf("Poco, contesto al toque" to 0.0, "Un poco más, para no cortarte" to app.ada.movil.core.Listener.CALM, "Mucho, para pensar tranquilo" to 1.4)
        calm.forEachIndexed { i, (t, v) -> waits.addView(RadioButton(this).apply { id = 400 + i; text = t; textSize = 16f; setTextColor(cream); buttonTintList = tint(); minHeight = dp(48); isChecked = kotlin.math.abs(v - store.calm) < 0.05 }) }
        waits.setOnCheckedChangeListener { _, i -> store.calm = calm[i - 400].second }
        body.addView(waits)
        body.toggle("Charla nueva cada vez que me llamás", "Cuando me llamás desde afuera de la app. Las otras charlas quedan en el menú y me puedo acordar de ellas.", store.freshCalls) { store.freshCalls = it }
        body.toggle("Sumar imágenes a las respuestas", "Si busco algo en internet y se entiende mejor viéndolo, agrego dos o tres fotos de ejemplo. Gasta un pedido más a la IA.", store.examples) { store.examples = it }
        body.toggle("Contar lo que hago", "Apagada, hago la acción al toque y solo suena un aviso corto. Si algo falla, te lo digo igual.", store.sayActions) { store.sayActions = it }
        body.toggle("Contestarte en voz alta si me escribís", "Apagada, si escribís te contesto escrito.", store.readTyped) { store.readTyped = it }
        body.addView(entry("Voz", voiceName()) { open("voces") }.apply { background = ripple(round(panel, 18, edge)) }, params(v = 14))
        body.addView(label("Ritmo al hablar", 16f, cream), params(v = 6))
        val paces = RadioGroup(this); val steps = listOf("Tranquilo" to 0.9f, "Normal" to 1f, "Rápido" to 1.12f)
        steps.forEachIndexed { i, (t, v) -> paces.addView(RadioButton(this).apply { id = 200 + i; text = t; textSize = 16f; setTextColor(cream); buttonTintList = tint(); minHeight = dp(48); isChecked = v == store.pace }) }
        paces.setOnCheckedChangeListener { _, i -> store.pace = steps[i - 200].second; if (mic() && store.on) AdaService.send(this, AdaService.SAMPLE) }
        body.addView(paces)
        if (store.voiceKey.isNotEmpty()) body.toggle("Voz de ElevenLabs más expresiva", "Suena más actuada y arranca igual de rápido. Puede gastar más créditos.", store.expressive) { store.expressive = it; if (mic() && store.on) AdaService.send(this, AdaService.CONFIG) }
        body.toggle("Transcripción más precisa", "Manda el audio de cada pedido a ElevenLabs. Apagada, sin la charla en vivo, tu voz no sale del teléfono: solo el texto va a la IA que contesta.", store.cloudEars) { store.cloudEars = it }

        body.section("Buscarte charla")
        body.addView(label("Te hablo yo primero cuando tenés el celular en la mano, de 10 a 22, y nunca con música, en una llamada o bloqueado. En silencio o vibrador te dejo un aviso. Si no me contestás, espero cada vez más.", 14f, soft), params(v = 2))
        val seek = RadioGroup(this); Spark.How.entries.forEachIndexed { i, h -> seek.addView(RadioButton(this).apply { id = 500 + i; text = h.label; textSize = 16f; setTextColor(cream); buttonTintList = tint(); minHeight = dp(48); isChecked = h == store.initiative }) }
        seek.setOnCheckedChangeListener { _, i -> store.initiative = Spark.How.entries[i - 500]; store.ignored = 0 }
        body.addView(seek)

        character(body)

        cloud(body)
        backup(body)

        body.section("Charlas guardadas")
        body.addView(label("Las guardo en el teléfono para acordarme de lo que venimos hablando. Para borrar una sola, usá el menú de la izquierda.", 14f, soft), params())
        body.addView(button("Borrar todas las charlas", false) { forget() }, params(v = 10))
        if (store.memories.isNotEmpty()) {
            body.section("Lo que recuerdo de vos")
            body.addView(button("Ver y corregir", true) { open("memoria") }, params(v = 6))
            body.addView(button("Borrar todo", false) {
                Popup(this).setMessage("¿Borro todo lo que recuerdo de vos?").setPositiveButton("Borrar") { _, _ -> store.memories = emptyList(); mind.sync.soon(); AdaService.instance?.let { AdaService.send(this, AdaService.CONFIG) }; open("ajustes") }.setNegativeButton("Cancelar", null).show()
            }, params(v = 10))
        }
        body.addView(label("El reconocimiento de voz funciona dentro del teléfono con un modelo FastConformer de NVIDIA (CC BY 4.0) y sherpa-onnx.", 13f, soft), params(v = 28))
        faults(body)
        val scroll = ScrollView(this).apply { addView(body) }; if (!mic()) Folded.open += "Para escucharte siempre"; if (Specs.all.none { mind.has(it.id) }) Folded.open += "Inteligencias artificiales"; fold(body, scroll)
        col.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        refresh = {}
        return col
    }

    internal fun keep() { (pending + cards).forEach { it() } }

    internal fun brains(body: LinearLayout) {
        body.section("Inteligencias artificiales")
        val now = Specs.all.firstOrNull { it.id == store.answering }?.label
        body.addView(label("Contesta la primera de la lista que esté disponible; si una falla, sigue la próxima. Con una clave alcanza y con varias casi nunca se corta. Arrastrá ≡ para cambiar el orden." + if (now != null) "\n\nAhora contesta: $now" else "", 14f, soft), params(v = 2))
        val list = column(); body.addView(list, params(v = 8))
        fun draw() { list.removeAllViews(); cards.clear(); store.order.forEachIndexed { i, id -> list.addView(brain(id, i, list) { draw() }, params(v = 5)) } }
        draw()
        body.toggle("Contestar rápido", "Si la primera viene lenta, empieza por la gratis más veloz.", store.fastest) { store.fastest = it }
        if (store.lastDelay > 0) body.addView(label("La última respuesta hablada empezó a sonar a los ${"%.1f".format(java.util.Locale("es", "AR"), store.lastDelay / 1000f)} segundos.", 14f, soft), params(v = 4))
        body.toggle("Evitar proveedores que entrenan con mis datos", "Deja afuera a Gemini gratis, NVIDIA y OpenRouter.", store.avoidTraining) { store.avoidTraining = it; mind.reload(); keep(); draw() }
    }

    /** Una IA de la lista. Al tocarla se abre para cargar la clave. */
    internal fun brain(id: String, at: Int, list: LinearLayout, redraw: () -> Unit): View {
        val s = Specs.of(id); val card = column().apply { background = round(panel, 18, edge); setPadding(dp(4), dp(6), dp(14), dp(6)) }
        val line = label(mind.status(id), 13f, if (mind.has(id) && mind.cooldowns.get(id)?.kind == Kind.AUTH) bad else soft)
        val handle = label("≡", 26f, soft).apply { gravity = Gravity.CENTER; contentDescription = "Mover ${s.label}, puesto ${at + 1}" }
        card.addView(row().apply {
            addView(handle, LinearLayout.LayoutParams(dp(48), dp(56)))
            addView(column().apply {
                addView(label(s.label + if (s.paid) " (paga)" else "", 17f, cream)); addView(line)
                setPadding(0, dp(4), 0, dp(4)); contentDescription = "${s.label}. ${line.text}. Tocá para ${if (opened == id) "cerrar" else "cargar la clave"}"
                setOnClickListener { keep(); opened = if (opened == id) null else id; redraw() }
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(8) })
            addView(Switch(this@MainActivity).apply { isChecked = id !in store.off; contentDescription = "Usar ${s.label}"; thumbTintList = tint(); minHeight = dp(48)
                setOnCheckedChangeListener { _, v -> store.off = if (v) store.off - id else store.off + id; mind.reload() } })
        })
        fun move(to: Int) { val o = store.order.toMutableList(); o.remove(id); o.add(to.coerceIn(0, o.size), id); store.order = o; mind.reload(); keep(); redraw() }
        drag(handle, card, list, at, ::move)
        // Sin arrastrar, para quien usa lector de pantalla.
        handle.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(h: View, i: AccessibilityNodeInfo) { super.onInitializeAccessibilityNodeInfo(h, i); i.addAction(AccessibilityNodeInfo.AccessibilityAction(1 shl 25, "Subir")); i.addAction(AccessibilityNodeInfo.AccessibilityAction(1 shl 26, "Bajar")) }
            override fun performAccessibilityAction(h: View, a: Int, args: Bundle?): Boolean = when (a) { 1 shl 25 -> { move(at - 1); true }; 1 shl 26 -> { move(at + 1); true }; else -> super.performAccessibilityAction(h, a, args) }
        }
        if (opened != id) return card
        card.addView(column().apply {
            setPadding(dp(12), 0, 0, dp(8))
            addView(label(s.data, 14f, soft), params(v = 6))
            if (id == "cloudflare") {
                val n = input("Número de cuenta (Account ID)", "32 letras y números", store.account)
                cards += { n.text.toString().trim().let { if (it != store.account) { store.account = it; mind.reload() } } }
            }
            val key = input("Clave de ${s.label}", if (store.providerKey(id).isEmpty()) "Pegala acá" else "Guardada. Escribí otra para cambiarla", "", secret = true)
            cards += { key.text.toString().filterNot { it.isWhitespace() }.let { if (it.isNotEmpty()) { store.providerKey(id, it); mind.cooldowns.clear(id); mind.reload(); key.setText(""); key.hint = "Guardada. Escribí otra para cambiarla" } } }
            tester({ mind.test(id) }) { line.text = mind.status(id) }
            if (id == "claude") {
                val group = RadioGroup(this@MainActivity)
                Store.MODELS.forEachIndexed { i, (t, m) -> group.addView(RadioButton(this@MainActivity).apply { this.id = i + 1; text = t; textSize = 16f; setTextColor(cream); buttonTintList = tint(); minHeight = dp(48); isChecked = m == store.model }) }
                group.setOnCheckedChangeListener { _, i -> store.model = Store.MODELS[i - 1].second; mind.reload() }
                addView(group)
            }
            link("Conseguir la clave de ${s.label}", s.keyUrl)
            if (store.providerKey(id).isNotEmpty()) addView(label("Quitar la clave", 15f, soft).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(44); setOnClickListener { key.setText(""); store.providerKey(id, ""); mind.cooldowns.clear(id); mind.reload(); redraw() } })
        })
        return card
    }

    /** Mueve la tarjeta con el dedo; las demás le hacen lugar y el orden se guarda al soltar. */
    @android.annotation.SuppressLint("ClickableViewAccessibility") // las acciones Subir y Bajar cubren a quien no puede arrastrar
    internal fun drag(handle: View, card: View, list: LinearLayout, at: Int, move: (Int) -> Unit) {
        var from = 0f; var to = at
        handle.setOnTouchListener { h, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { from = e.rawY; to = at; h.parent.requestDisallowInterceptTouchEvent(true); card.elevation = dp(8).toFloat(); true }
                MotionEvent.ACTION_MOVE -> {
                    val dy = e.rawY - from; card.translationY = dy
                    val space = card.height + dp(10)
                    to = at
                    for (i in 0 until list.childCount) { val v = list.getChildAt(i); if (v === card) continue
                        val c = v.top + v.height / 2f
                        val shift = when { i < at && card.top + dy < c -> { to = minOf(to, i); space }; i > at && card.bottom + dy > c -> { to = maxOf(to, i); -space }; else -> 0 }
                        v.animate().translationY(shift.toFloat()).setDuration(120).start() }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    card.elevation = 0f
                    if (to != at && e.actionMasked == MotionEvent.ACTION_UP) h.post { move(to) } else for (i in 0 until list.childCount) list.getChildAt(i).animate().translationY(0f).setDuration(120).start()
                    true
                }
                else -> false
            }
        }
    }

    /** Botón Probar con el resultado al lado. */
    internal fun LinearLayout.tester(test: () -> String, after: () -> Unit = {}) {
        val result = label("", 15f, soft).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        val b = button("Probar", false) {}
        b.setOnClickListener {
            keep(); b.isEnabled = false; result.setTextColor(soft); result.text = "Probando…"
            Thread { val r = test(); runOnUiThread { b.isEnabled = true; result.text = r; result.setTextColor(if (r == Router.OK) gold else bad); after() } }.start()
        }
        addView(row().apply { addView(b); addView(result, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(14) }) }, params(v = 10))
    }

    internal fun search(body: LinearLayout) {
        body.section("Buscar en internet")
        body.addView(label("Claude busca por su cuenta; las demás usan Tavily, que da 1.000 búsquedas gratis por mes. Le llega solo lo que se busca.", 14f, soft), params())
        val key = body.input("Clave de Tavily", if (store.searchKey.isEmpty()) "tvly-…" else "Guardada. Escribí otra para cambiarla", "", secret = true)
        pending += { key.text.toString().filterNot { it.isWhitespace() }.let { if (it.isNotEmpty()) { store.searchKey = it; key.setText(""); key.hint = "Guardada. Escribí otra para cambiarla" } } }
        body.tester({ if (store.searchKey.isEmpty()) "Falta la clave" else mind.testSearch() })
        body.link("Conseguir la clave de Tavily", "https://app.tavily.com/home")
    }

    internal fun cloud(body: LinearLayout) {
        body.section("Copia en la nube")
        body.toggle("Guardar una copia en mi Supabase", "Para recuperar las charlas y lo que recuerdo si reinstalás. Apagada, todo queda solo en el teléfono.", store.cloudOn) { keep(); store.cloudOn = it; if (it) mind.sync.soon(); open("ajustes") }
        if (!store.cloudOn) return
        account(body, "ajustes")
    }

    /** Entrar a la base de la persona; sirve para la copia y para los equipos. */
    internal fun account(body: LinearLayout, back: String) {
        val said = label(store.cloudStatus, 15f, soft).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        if (mind.sync.signedIn()) {
            body.addView(said, params(v = 6))
            if (mind.sync.needsTables()) body.addView(Flow(this, dp(8)).apply { addView(button("Copiar el SQL", true) { copy("SQL de ADA", assets.open("schema.sql").use { it.readBytes().decodeToString() }) }); addView(button("Ya lo corrí, probar", false) { said.text = "Probando…"; mind.sync.retry(); root.postDelayed({ if (screen == back) open(back) }, 4000) }) }, params(v = 6))
            body.addView(button("Salir de la cuenta", false) { mind.sync.logout(); open(back) }, params(v = 8)); return
        }
        val url = body.input("Dirección del proyecto", "https://abcd.supabase.co", store.cloudUrl); val key = body.input("Clave pública (publishable o anon)", "sb_publishable_…", store.cloudKey)
        val mail = body.input("Tu correo", "", "").apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS }; val pass = body.input(if (back == "equipos") "Contraseña" else "Contraseña para esta copia", "Al menos 8 caracteres", "", secret = true)
        pending += { if (Cloud.problem(url.text.toString(), key.text.toString().trim()) == null) { store.cloudUrl = url.text.toString(); store.cloudKey = key.text.toString() } }
        fun go(create: Boolean) {
            val wrong = Cloud.problem(url.text.toString(), key.text.toString().trim()) ?: if (mail.text.isBlank() || pass.text.length < 8) "Poné tu correo y una contraseña de al menos 8 caracteres." else null
            if (wrong != null) { said.setTextColor(bad); said.text = wrong; return }
            keep(); said.setTextColor(soft); said.text = "Conectando…"
            val m = mail.text.toString().trim(); val p = pass.text.toString()
            Thread { val r = mind.sync.login(m, p, create); runOnUiThread { if (mind.sync.signedIn()) mind.post.retry(); if (mind.sync.signedIn() && screen == back) open(back) else said.text = r } }.start()
        }
        body.addView(row().apply { addView(button("Entrar", true) { go(false) }); addView(button("Crear cuenta", false) { go(true) }, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(10) }) }, params(v = 12))
        body.addView(said, params(v = 4))
        if (back != "equipos") body.link("Crear el proyecto en Supabase", "https://supabase.com/dashboard/new")
    }

    // ---- Enseñarle la llamada ----

    internal fun teach(): View {
        val col = column().apply { setPadding(dp(24), dp(12), dp(24), dp(24)) }
        val step = label("", 15f, soft); val say = label("", 30f, cream, bold = true); val hint = label("", 16f, soft).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        val write = field("Qué onda, ADA", "").apply { contentDescription = "Tu llamado, escrito"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; textSize = 20f }
        val dots = label("", 22f, gold).apply { letterSpacing = .3f; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }; val known = column()
        val page = column().apply { addView(step); addView(say, params(v = 10)); addView(write, params(v = 6)); addView(dots); addView(hint, params(v = 6)); addView(known, params(v = 18)) }
        col.addView(button("Volver", false) { onBackPressed() }, LinearLayout.LayoutParams(-2, -2))
        col.addView(ScrollView(this).apply { isFillViewport = true; addView(page.apply { gravity = Gravity.CENTER_VERTICAL }) }, LinearLayout.LayoutParams(-1, 0, 1f))
        val redo = button("Empezar de nuevo", false) {}; val main = button("Ahora lo digo", true) {}
        col.addView(redo, params()); col.addView(main, params().apply { topMargin = dp(10) })
        var label = ""; var take = 0; var on = false; var round = 0; var odd = 0

        fun list(edit: Boolean) {
            known.removeAllViews(); val calls = store.loadPrint().calls.filterKeys { it != label || !on }; if (calls.isEmpty()) return
            known.addView(label("Ya me llamás así", 14f, soft))
            calls.forEach { (l, n) -> known.addView(row().apply { minimumHeight = dp(48)
                addView(label(if (l.isEmpty()) "Grabaciones de antes ($n)" else l, 17f, cream), LinearLayout.LayoutParams(0, -2, 1f))
                if (edit) addView(button("Quitar", false) { AdaService.instance?.forgetCall(l) ?: store.loadPrint().without(l).let { if (it.size == 0) store.clearPrint() else store.savePrint(it) }; list(true) }.apply { contentDescription = "Quitar ${l.ifEmpty { "las grabaciones de antes" }}" }, LinearLayout.LayoutParams(-2, -2)) }, params(v = 4)) }
        }
        fun idle(done: String? = null) {
            on = false; round++; AdaService.instance?.stopTeaching(); redo.visibility = View.GONE; dots.visibility = View.GONE; write.visibility = View.VISIBLE; write.isEnabled = true; if (done != null) write.setText("")
            step.text = if (done != null) "Listo" else "Primero escribilo, después lo decís"
            say.text = if (done != null) "Ya aprendí «$done»" else "¿Cómo me querés llamar?"
            hint.text = if (done != null) "Salí de la app y probá. ¿Otro llamado? Escribilo acá." else "Escribilo tal cual lo decís. Después lo repetís cuatro veces en voz alta, con tu tonada y a tu velocidad. No importa si lo transcribo mal: ya sé lo que dice, y me quedo con cómo suena. Las grabaciones quedan en el teléfono."
            list(true); main.text = "Ahora lo digo"
        }
        fun next(after: Long = 0) {
            if (screen != "voz" || !on) return
            step.text = "Vez ${take + 1} de ${Calls.TAKES}"; say.text = "«$label»"; dots.visibility = View.VISIBLE; dots.text = "●".repeat(take) + "○".repeat(Calls.TAKES - take); redo.visibility = View.VISIBLE; list(false)
            val r = ++round
            say.postDelayed({
                if (screen != "voz" || !on || r != round) return@postDelayed
                hint.text = Calls.tone(take) + ". Te escucho…"
                AdaService.instance?.teach(label, odd >= 2) { l -> if (screen != "voz" || !on || r != round) return@teach
                    if (l.ended) main.performClick()
                    else if (l.problem != null) { odd++; hint.text = l.problem; next(1800) }
                    else { odd = 0; take++; if (take >= Calls.TAKES) idle(label) else { hint.text = "Bien"; next(700) } } }
            }, after)
        }
        /** Con una sola grabación no alcanza: se descarta. */
        fun drop(all: Boolean) { if (label.isNotEmpty() && take > 0 && (all || take < Calls.ENOUGH)) AdaService.instance?.forgetCall(label); take = 0; odd = 0 }
        main.setOnClickListener {
            if (on) { val kept = take >= Calls.ENOUGH; drop(false); idle(label.takeIf { kept }); return@setOnClickListener }
            val t = Calls.pretty(write.text.toString()); val wrong = if (t.isBlank()) "Escribí primero cómo me vas a llamar." else Calls.problem(t) ?: if (t in store.loadPrint().calls) "Ese ya lo sé. Si no te lo reconozco, quitalo y grabalo otra vez." else null
            if (wrong != null) { hint.text = wrong; return@setOnClickListener }
            if (State.now.phase == Phase.OFF || State.now.phase == Phase.LOADING || AdaService.instance == null) { hint.text = if (mic()) "Todavía me estoy despertando. Probá en unos segundos." else "Primero dame permiso para usar el micrófono."; return@setOnClickListener }
            getSystemService(android.view.inputmethod.InputMethodManager::class.java).hideSoftInputFromWindow(write.windowToken, 0); write.clearFocus(); write.visibility = View.GONE
            label = t; take = 0; odd = 0; on = true; main.text = "Terminar acá"; next(400)
        }
        redo.setOnClickListener { AdaService.instance?.stopTeaching(); drop(true); idle(); write.setText(label) }
        idle(); refresh = {}
        return col
    }

    // ---- Permisos ----

    internal fun mic() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    internal fun askPermissions() {
        val p = arrayListOf(Manifest.permission.RECORD_AUDIO); if (Build.VERSION.SDK_INT >= 33) p += Manifest.permission.POST_NOTIFICATIONS
        requestPermissions(p.toTypedArray(), 1)
    }
    override fun onRequestPermissionsResult(code: Int, p: Array<String>, r: IntArray) {
        super.onRequestPermissionsResult(code, p, r)
        if (code == 7) { Reminders.schedule(this); if (!Agenda.allowed(this)) toast("Sin ese permiso no puedo leer el calendario. Se da en los ajustes del teléfono."); open(screen); return }
        if (code == 9) { if (Auris.allowed(this)) { Island.tune(); toast("Listo. La batería sale en la pestaña cuando hay música.") } else toast("Sin ese permiso veo el nombre de los auriculares, pero no la batería."); return }
        if (code == 8) { store.healthOn = Health.allowed(this); if (store.healthOn) Health.pull(this) else toast("Sin ese permiso no puedo marcarlos sola."); open(screen); return }
        if (mic()) { store.on = true; AdaService.send(this); Widgets.refresh(this) }
        else if (!shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        open(screen)
    }

    internal fun isAssistant(): Boolean = if (Build.VERSION.SDK_INT >= 29) getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_ASSISTANT)
        else Settings.Secure.getString(contentResolver, "voice_interaction_service")?.startsWith(packageName) == true

    /** Android no deja pedir este permiso con un cartel: hay que elegirlo en su pantalla. */
    internal fun askAssistant() {
        Toast.makeText(this, "Elegí «App de asistencia digital» y después ADA", Toast.LENGTH_LONG).show()
        go(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
    }

    internal fun askHands() {
        Popup(this).setTitle("Manejar otras apps").setMessage(getString(R.string.manos) + "\n\nEn la pantalla que se abre: Apps instaladas › ADA › activar." + if (Build.VERSION.SDK_INT >= 33) "\n\nSi aparece «Ajuste restringido», tocá abajo «Info de la app», después ⋮ arriba a la derecha y «Permitir ajustes restringidos». Volvé acá y probá otra vez." else "")
            .setPositiveButton("Abrir Accesibilidad") { _, _ -> go(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            .setNeutralButton("Info de la app") { _, _ -> go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }.setNegativeButton("Ahora no", null).show()
    }

    internal fun go(i: Intent) { try { startActivity(i) } catch (e: Exception) { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } } }

    internal fun maker(): String? = when (Build.MANUFACTURER.lowercase()) {
        "samsung" -> "En Samsung, además: Ajustes › Batería › Límites de uso en segundo plano › Apps que nunca se suspenden, y agregá ADA."
        "xiaomi", "redmi", "poco" -> "En Xiaomi, además: en la información de la app ADA activá «Inicio automático», y en Otros permisos «Mostrar en pantalla de bloqueo» y «Abrir ventanas en segundo plano»."
        "motorola" -> null
        "huawei", "honor", "oppo", "realme", "vivo", "oneplus", "tecno", "infinix" -> "Tu marca suele cerrar apps en segundo plano: buscá ADA en Ajustes › Batería y permitile el inicio automático y la actividad en segundo plano."
        else -> null
    }

    // ---- Piezas ----

    internal fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    internal fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    internal fun row() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
    internal fun params(h: Int = 0, v: Int = 0) = LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(h), dp(v), dp(h), dp(v)) }
    internal fun round(color: Int, r: Int, line: Int = 0) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat(); if (line != 0) setStroke(dp(1), line) }
    internal fun oval(color: Int, line: Int = 0) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color); if (line != 0) setStroke(dp(1), line) }
    /** El degradé de ADA. */
    internal fun blend(r: Int) = Lit(dp(r).toFloat())
    internal fun ripple(d: android.graphics.drawable.Drawable) = if (d is Lit) d.touch() else ripple(d as GradientDrawable)
    internal fun ripple(d: GradientDrawable) = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), d, GradientDrawable().apply { shape = d.shape; cornerRadius = d.cornerRadius; setColor(-1) })
    internal fun square(v: Int) = LinearLayout.LayoutParams(dp(v), dp(v))
    internal fun icon(img: Int, about: String, action: () -> Unit) = ImageButton(this).apply { setImageResource(img); contentDescription = about; imageTintList = ColorStateList.valueOf(cream); background = ripple(oval(0)); scaleType = ImageView.ScaleType.CENTER; setPadding(0, 0, 0, 0); stateListAnimator = null; if (Build.VERSION.SDK_INT >= 26) tooltipText = about; setOnClickListener { action() } }
    internal fun tint() = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(gold, soft))
    internal fun label(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply { text = t; textSize = size; setTextColor(color); setLineSpacing(0f, 1.18f); typeface = if (bold) Face.bold else Face.plain }
    internal fun button(t: String, main: Boolean, action: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; textSize = 16f; typeface = Face.bold; setTextColor(if (main) 0xFF1D0A22.toInt() else cream); stateListAnimator = null
        background = if (main) ripple(blend(24)) else RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), round(panel, 24, edge), null)
        minHeight = dp(48); minimumHeight = dp(48); setPadding(dp(20), 0, dp(20), 0); setOnClickListener { action() }
    }
    internal fun field(hint: String, value: String) = EditText(this).apply {
        this.hint = hint; setText(value); textSize = 16f; setTextColor(cream); setHintTextColor(soft); background = round(panel, 16, edge); setPadding(dp(16), dp(12), dp(16), dp(12)); minHeight = dp(48); isSingleLine = true
    }
    internal fun LinearLayout.section(t: String) = addView(label(t, 20f, cream, bold = true).apply { tag = FOLD }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(28); bottomMargin = dp(8) })
    internal fun LinearLayout.input(t: String, hint: String, value: String, secret: Boolean = false): EditText {
        addView(label(t, 15f, soft), params(v = 6))
        return field(hint, value).also { if (secret) { it.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD; it.typeface = Face.plain; it.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO }; it.contentDescription = t; addView(it, params()) }
    }
    internal fun LinearLayout.link(t: String, url: String) = addView(label(t, 15f, sky).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(48); setOnClickListener { go(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }, params())
    internal fun LinearLayout.step(t: String, about: String, done: Boolean, action: () -> Unit) = addView(row().apply {
        setPadding(0, dp(8), 0, dp(8))
        addView(column().apply { addView(label(t, 16f, cream)); addView(label(about, 14f, soft)) }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(12) })
        addView(button(if (done) "Hecho" else "Activar", !done, action))
    })
    internal fun LinearLayout.toggle(t: String, about: String, on: Boolean, change: (Boolean) -> Unit) = addView(row().apply {
        setPadding(0, dp(8), 0, dp(8)); minimumHeight = dp(56)
        addView(column().apply { addView(label(t, 16f, cream)); addView(label(about, 14f, soft)) }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(12) })
        addView(Switch(this@MainActivity).apply { isChecked = on; contentDescription = t; thumbTintList = tint(); setOnCheckedChangeListener { _, v -> change(v) } })
    })

    companion object { @Volatile var visible = false; @Volatile private var onChat = true; /** La charla está a la vista. */ val inChat get() = visible && onChat; /** El fondo de los botones que flotan. */ private const val GLASS = 0xF0262030.toInt(); /** Está mirando la pantalla de concentración. */ @Volatile var onFocus = false; const val CONNECT = "app.ada.movil.CONECTAR"; const val BUDS = "app.ada.movil.AURICULARES"; const val TUNES = "app.ada.movil.QUE_SUENA"; const val PULSE = "app.ada.movil.CELULAR"; const val HABITS = "app.ada.movil.HABITOS"; const val BREATHE = "app.ada.movil.RESPIRAR"; const val FOCUS = "app.ada.movil.FOCO"; const val CAR = "app.ada.movil.AUTO"; const val SETTINGS = "app.ada.movil.AJUSTES"; const val TASKS = "app.ada.movil.TAREAS"; const val DAY = "app.ada.movil.DIA"; const val EAR = "app.ada.movil.OIDO"; const val ART = "app.ada.movil.ARTE"; const val PHRASE = "app.ada.movil.FRASE"; private const val MUTED = "Micrófono en pausa. Tocá acá para prenderlo." }
}
