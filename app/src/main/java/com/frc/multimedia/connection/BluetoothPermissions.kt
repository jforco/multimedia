package com.frc.multimedia.connection

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

object BluetoothPermissions {

    /** Permiso para conectarse a un dispositivo emparejado. */
    fun hasConnect(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else true
    }

    val scanPermission: String
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_SCAN
        else Manifest.permission.ACCESS_FINE_LOCATION

    fun hasScan(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, scanPermission) == PackageManager.PERMISSION_GRANTED

    /** Bluetooth del teléfono encendido y adaptador disponible. */
    fun isAdapterReady(context: Context): Boolean {
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return false
        return runCatching { adapter.isEnabled }.getOrDefault(false)
    }
}
