package app.ada.movil

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.content.pm.PackageManager
import android.media.*
import android.os.Build

/**
 * Los auriculares por los que suena. El nombre se sabe siempre; la batería pide el permiso de Bluetooth.
 * La de cada lado Android la guarda para las apps del sistema: se muestra cuando el teléfono la entrega, y si no, la del conjunto.
 */
data class Auris(val name: String, val all: Int? = null, val left: Int? = null, val right: Int? = null, val asks: Boolean = false) {
    val sides get() = left != null || right != null
    val said get() = name + if (sides) ". " + listOfNotNull(left?.let { "Izquierdo $it por ciento" }, right?.let { "derecho $it por ciento" }).joinToString(", ") else if (all != null) ". Batería $all por ciento" else ""

    /** «L 100% - R 98%», o un solo número si el teléfono da uno. */
    val charge get() = if (sides) listOfNotNull(left?.let { "L $it%" }, right?.let { "R $it%" }).joinToString(" - ") else all?.let { "$it%" }.orEmpty()

    companion object {
        private val AIR = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_HEARING_AID, 26 /* BLE_HEADSET */, 27 /* BLE_SPEAKER */); private val WIRE = setOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET)
        fun allowed(c: Context) = Build.VERSION.SDK_INT < 31 || c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

        fun now(c: Context): Auris? { val l = c.getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val air = l.firstOrNull { it.type in AIR } ?: return if (l.any { it.type in WIRE }) Auris("Auriculares con cable") else null
            val name = air.productName?.toString()?.trim().orEmpty().ifEmpty { "Auriculares" }
            return if (!allowed(c)) Auris(name, asks = true) else runCatching { battery(c, name) }.getOrNull() ?: Auris(name) }

        @SuppressLint("MissingPermission") private fun battery(c: Context, name: String): Auris? {
            val on = c.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices.orEmpty().filter { call<Boolean>(it, "isConnected") == true }
            val mine = on.filter { it.name == name || (Build.VERSION.SDK_INT >= 30 && it.alias == name) }.ifEmpty { on.filter { it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO } }; val d = mine.firstOrNull() ?: return null
            // 10 y 11: la batería del izquierdo y la del derecho.
            fun side(k: Int) = runCatching { (BluetoothDevice::class.java.getMethod("getMetadata", Int::class.javaPrimitiveType).invoke(d, k) as? ByteArray)?.decodeToString()?.trim()?.toIntOrNull() }.getOrNull()?.takeIf { it in 0..100 }
            return Auris(name, mine.firstNotNullOfOrNull { x -> call<Int>(x, "getBatteryLevel")?.takeIf { it in 0..100 } }, side(10), side(11)) }
        @Suppress("UNCHECKED_CAST") private fun <T> call(d: BluetoothDevice, m: String): T? = runCatching { BluetoothDevice::class.java.getMethod(m).invoke(d) as? T }.getOrNull()
    }
}
