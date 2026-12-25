package me.kavishdevar.librepods.core.bluetooth.att

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.util.Log
import java.io.IOException
import java.util.UUID

private const val TAG = "GattATTClient"

/**
 * [ATTClient] on Android's own GATT client, over classic Bluetooth.
 *
 * Never open this channel (PSM 31) with a [android.bluetooth.BluetoothSocket]: that takes PSM 31 away from Android until
 * Bluetooth restarts. The AirPods then can't open it to the phone and disconnect about 55 seconds later.
 *
 * Android only reads and writes handles of services it knows, and not every phone finds those of the AirPods over classic
 * Bluetooth. So they are added by hand, which needs hidden API.
 */
@SuppressLint("MissingPermission")
internal class GattATTClient(
    private val context: Context,
    private val device: BluetoothDevice,
    private val handles: List<Int>,
) : ATTClient {
    private val lock = Any()
    private var gatt: BluetoothGatt? = null
    private var isClosed = false

    @Volatile
    private var characteristics = emptyMap<Int, BluetoothGattCharacteristic>()

    @Suppress("DEPRECATION") // Its successor needs a newer Android than LibrePods does
    override fun open(events: ATTClient.Events) {
        val opening = device.connectGatt(context, false, Callback(events), BluetoothDevice.TRANSPORT_BREDR)
            ?: throw IOException("no GATT client")
        keep(opening)
    }

    /** Called from [open] and the first callback, whichever comes first. */
    private fun keep(opened: BluetoothGatt) = synchronized(lock) {
        if (isClosed) opened.close() else gatt = opened
    }

    override fun read(handle: Int): Boolean {
        val characteristic = characteristics[handle] ?: return false
        return current()?.readCharacteristic(characteristic) == true
    }

    override fun write(handle: Int, value: ByteArray): Boolean {
        val characteristic = characteristics[handle] ?: return false
        val status = current()?.writeCharacteristic(characteristic, value, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
        return status == BluetoothStatusCodes.SUCCESS
    }

    private fun current() = synchronized(lock) { gatt }

    override fun close() = synchronized(lock) {
        isClosed = true
        gatt?.close()
        gatt = null
    }

    private inner class Callback(private val events: ATTClient.Events) : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> try {
                    keep(gatt)
                    characteristics = gatt.addHandles(device, handles)
                    events.onOpened()
                } catch (e: ReflectiveOperationException) {
                    Log.e(TAG, "couldn't add the handles", e)
                    events.onClosed(BluetoothGatt.GATT_FAILURE)
                }

                BluetoothProfile.STATE_DISCONNECTED -> events.onClosed(status)
            }
        }

        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray, status: Int) =
            events.onRead(characteristic.instanceId, value, status)

        override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) =
            events.onWritten(characteristic.instanceId, status)
    }
}

/** Android compares the handle with the instance ID of a characteristic. The UUIDs are never sent. */
@SuppressLint("DiscouragedPrivateApi", "BlockedPrivateApi", "SoonBlockedPrivateApi", "PrivateApi")
private fun BluetoothGatt.addHandles(device: BluetoothDevice, handles: List<Int>): Map<Int, BluetoothGattCharacteristic> {
    val service = BluetoothGattService(UUID(0, 0), BluetoothGattService.SERVICE_TYPE_PRIMARY)
    BluetoothGattService::class.java.getDeclaredMethod("setDevice", BluetoothDevice::class.java)
        .apply { isAccessible = true }
        .invoke(service, device)
    val int = Int::class.javaPrimitiveType
    val newCharacteristic = BluetoothGattCharacteristic::class.java.getDeclaredConstructor(UUID::class.java, int, int, int)
        .apply { isAccessible = true }
    val characteristics = handles.associateWith { handle ->
        newCharacteristic.newInstance(
            UUID(0, handle.toLong()),
            handle,
            BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_WRITE,
            BluetoothGattCharacteristic.PERMISSION_READ or BluetoothGattCharacteristic.PERMISSION_WRITE,
        )
    }
    characteristics.values.forEach(service::addCharacteristic)
    @Suppress("UNCHECKED_CAST")
    val services = BluetoothGatt::class.java.getDeclaredField("mServices")
        .apply { isAccessible = true }
        .get(this) as MutableList<BluetoothGattService>
    services.add(service)
    return characteristics
}
