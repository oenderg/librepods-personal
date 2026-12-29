package me.kavishdevar.librepods.services;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothAdapter$BluetoothConnectionCallback;
import android.bluetooth.BluetoothDevice;
import android.util.Log;

import java.util.concurrent.Executor;
import java.util.function.BiConsumer;

/**
 * Why each Bluetooth link ended. In Java because the callback's class isn't in the public android.jar: :stubs stands
 * in for it at compile time, and javac takes its binary name. On the phone the framework's own class is used, and it
 * registers the callback again after Bluetooth was off.
 */
public final class DisconnectReasonWatcher {
    private static final String TAG = "DisconnectReasons";

    private DisconnectReasonWatcher() {
    }

    /**
     * Calls {@code listener} for every link that ends. Returns what stops that, or null if the system said no. Needs
     * BLUETOOTH_PRIVILEGED. Throws, a LinkageError included, where the callback isn't there.
     */
    public static Runnable watch(BluetoothAdapter adapter, Executor executor, BiConsumer<BluetoothDevice, Integer> listener)
            throws ReflectiveOperationException {
        Class<?> type = BluetoothAdapter$BluetoothConnectionCallback.class;
        Callback callback = new Callback(listener);
        Object registered = BluetoothAdapter.class
                .getMethod("registerBluetoothConnectionCallback", Executor.class, type)
                .invoke(adapter, executor, callback);
        if (!Boolean.TRUE.equals(registered)) return null;
        return () -> {
            try {
                BluetoothAdapter.class.getMethod("unregisterBluetoothConnectionCallback", type).invoke(adapter, callback);
            } catch (ReflectiveOperationException | RuntimeException e) {
                Log.w(TAG, "Couldn't stop listening for disconnect reasons", e);
            }
        };
    }

    private static final class Callback extends BluetoothAdapter$BluetoothConnectionCallback {
        private final BiConsumer<BluetoothDevice, Integer> listener;

        Callback(BiConsumer<BluetoothDevice, Integer> listener) {
            this.listener = listener;
        }

        @Override
        public void onDeviceDisconnected(BluetoothDevice device, int reason) {
            listener.accept(device, reason);
        }
    }
}
