package app.ada.movil.core

/** De qué lados está pegada la pestaña: uno, dos si es una esquina, o ninguno si anda suelta como una isla. */
object Dock {
    const val LEFT = 1; const val TOP = 2; const val RIGHT = 4; const val BOTTOM = 8; const val FREE = 0
    val SIDES = intArrayOf(LEFT, TOP, RIGHT, BOTTOM)

    fun has(dock: Int, side: Int) = dock and side != 0
    fun corner(dock: Int) = Integer.bitCount(dock) > 1
    /** Pegada a un costado va parada; arriba, abajo o suelta, acostada. */
    fun upright(dock: Int) = has(dock, LEFT) || has(dock, RIGHT)
    /** Un valor guardado que no se entiende vuelve al costado izquierdo. */
    fun valid(dock: Int) = if (dock in 0..15 && !(has(dock, LEFT) && has(dock, RIGHT)) && !(has(dock, TOP) && has(dock, BOTTOM))) dock else LEFT

    /** A qué se pega si se suelta con estas distancias a cada borde. De dos lados enfrentados gana el más cercano. */
    fun snap(left: Float, top: Float, right: Float, bottom: Float, near: Float): Int {
        val x = if (minOf(left, right) >= near) 0 else if (left <= right) LEFT else RIGHT
        val y = if (minOf(top, bottom) >= near) 0 else if (top <= bottom) TOP else BOTTOM
        return x or y
    }

    /** Lo mismo mientras se arrastra: un borde atrapa a [near] y no suelta hasta [far]. */
    fun magnet(now: Int, left: Float, top: Float, right: Float, bottom: Float, near: Float, far: Float): Int { fun d(v: Float, side: Int) = if (has(now, side)) v * near / far else v
        return snap(d(left, LEFT), d(top, TOP), d(right, RIGHT), d(bottom, BOTTOM), near) }

    /** La esquina del color, contraria a donde se apoya: 0 es izquierda o arriba, y 1, derecha o abajo. */
    fun light(dock: Int): Pair<Float, Float> = when {
        dock == TOP -> 1f to 1f
        else -> (if (has(dock, RIGHT)) 0f else 1f) to (if (has(dock, TOP)) 1f else 0f)
    }

    /**
     * Dónde flotan los botones de más: sueltos, separados de la pestaña abierta y de los bordes. [p] es la pestaña y [room], lo que se puede usar, de izquierda, arriba, derecha y abajo.
     * Va para el lado donde hay lugar: debajo si está arriba, encima si está abajo, al costado si está acostado, y ahí tiene el mismo alto que ella. Devuelve dónde y con qué alto.
     */
    fun raft(p: FloatArray, w: Float, h: Float, room: FloatArray, gap: Float, dock: Int): FloatArray {
        val x = ((p[0] + p[2]) / 2 - w / 2).coerceIn(room[0], maxOf(room[0], room[2] - w)); val tall = minOf(p[3] - p[1], room[3] - room[1]); val y = p[1].coerceIn(room[1], room[3] - tall)
        val low = room[3] - p[3] - gap; val high = p[1] - gap - room[1]; val right = room[2] - p[2] - gap; val left = p[0] - gap - room[0]
        fun under(k: Float) = floatArrayOf(x, p[3] + gap, k)
        fun over(k: Float) = floatArrayOf(x, p[1] - gap - k, k)
        val beside = if (right >= w && (right >= left || left < w)) floatArrayOf(p[2] + gap, y, tall) else if (left >= w) floatArrayOf(p[0] - gap - w, y, tall) else null
        if (beside != null && room[2] - room[0] > room[3] - room[1]) return beside
        val up = has(dock, BOTTOM) || !has(dock, TOP) && dock == FREE && high > low
        if (up && high >= h) return over(h); if (low >= h) return under(h); if (high >= h) return over(h)
        return beside ?: if (low >= high) under(low) else over(high)
    }

    /** Un gesto corto y rápido. 1: hacia adentro de la pantalla, abre. -1: hacia el borde, guarda. 0: es para moverla. */
    fun flick(dock: Int, dx: Float, dy: Float, ms: Long, most: Float): Int {
        if (ms > 260 || dock == FREE || maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) > most) return 0
        val x = if (has(dock, LEFT)) dx else if (has(dock, RIGHT)) -dx else 0f; val y = if (has(dock, TOP)) dy else if (has(dock, BOTTOM)) -dy else 0f
        val flat = kotlin.math.abs(dx) > kotlin.math.abs(dy); val v = if (flat) x else y
        return if (v > 0) 1 else if (v < 0) -1 else 0
    }
}
