/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package me.kavishdevar.librepods.core.bluetooth.att

import android.bluetooth.BluetoothSocket
import android.util.Log
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

enum class ATTHandle(val value: Int) {
    TRANSPARENCY(0x18),
    LOUD_SOUND_REDUCTION(0x1B),

    /** Only the old pages know it. [ATTManager] never reads or writes it. */
    HEARING_AID(0x2A)
}

/**
 * Settings that the AirPods keep on a second Bluetooth channel. They only open it for a device with Apple's ID.
 *
 * The channel is opened for each [session] and closed after it, one at a time. All of it fails with an [ATTException].
 */
class ATTManager(
    private val tag: String,
    /** Opening the channel to AirPods that aren't connected could connect them. */
    private val isConnected: () -> Boolean,
    private val createSocket: () -> ATTSocket,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val connectTimeout: Duration = 5.seconds,
    private val answerTimeout: Duration = 3.seconds,
) {
    private val oneAtATime = Mutex()

    @Volatile
    private var socket: ATTSocket? = null

    inner class Session internal constructor(private val channel: ATTChannel) {
        fun read(handle: ATTHandle): ByteArray {
            check(handle != ATTHandle.HEARING_AID)
            return channel.read(handle.value, answerTimeout)
        }

        /** Returns once the AirPods have accepted the value. */
        fun write(handle: ATTHandle, value: ByteArray) {
            check(handle != ATTHandle.HEARING_AID)
            channel.write(handle.value, value, answerTimeout)
        }
    }

    suspend fun read(handle: ATTHandle): ByteArray = session { read(handle) }

    suspend fun write(handle: ATTHandle, value: ByteArray) = session { write(handle, value) }

    suspend fun <T> session(block: suspend Session.() -> T): T = withContext(dispatcher) {
        oneAtATime.withLock {
            if (!isConnected()) throw ATTException.NotOpen("not connected")
            val newSocket = try {
                createSocket()
            } catch (e: Exception) {
                throw ATTException.NotOpen("couldn't create the socket", e)
            }
            socket = newSocket
            try {
                val (channel, opening) = measureTimedValue { ATTChannel.open(newSocket, connectTimeout) }
                val (result, using) = measureTimedValue { channel.use { Session(it).block() } }
                Log.d(tag, "opened in ${opening.inWholeMilliseconds} ms, used for ${using.inWholeMilliseconds} ms")
                result
            } catch (e: ATTException) {
                Log.w(tag, "failed: ${e.message}")
                throw e
            } finally {
                socket = null
            }
        }
    }

    /** Ends a running session, because the AirPods are disconnected. */
    fun disconnect() {
        runCatching { socket?.close() }
    }
}

/** [ATTSocket] on an Android socket. */
internal class BluetoothATTSocket(private val socket: BluetoothSocket) : ATTSocket {
    override fun connect() = socket.connect()

    override fun read(): ByteArray? {
        val buffer = ByteArray(1024)
        val size = socket.inputStream.read(buffer)
        return if (size < 0) null else buffer.copyOf(size)
    }

    override fun write(message: ByteArray) {
        socket.outputStream.write(message)
        socket.outputStream.flush()
    }

    override fun close() = socket.close()
}
