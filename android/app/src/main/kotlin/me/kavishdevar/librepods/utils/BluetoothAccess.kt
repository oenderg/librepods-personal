package me.kavishdevar.librepods.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager

/** What LibrePods needs to run at all. Android asks for them together, as "Nearby devices". */
internal val BluetoothPermissions = listOf(
    Manifest.permission.BLUETOOTH_CONNECT,
    Manifest.permission.BLUETOOTH_SCAN,
)

internal fun Context.canUseBluetooth(): Boolean = canUseBluetooth(::isGranted)

internal fun canUseBluetooth(isGranted: (permission: String) -> Boolean): Boolean = BluetoothPermissions.all(isGranted)

internal fun Context.isGranted(permission: String): Boolean =
    checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

/** The paired devices whose address isn't [known] yet. */
internal fun <Device, Address> Iterable<Device>.notIn(known: Set<Address>, address: (Device) -> Address): List<Device> =
    filterNot { address(it) in known }.distinctBy(address)
