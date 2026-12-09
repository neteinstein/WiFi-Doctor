package com.neteinstein.wifidoctor.core.data.source

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.core.util.forEach
import com.neteinstein.wifidoctor.core.model.BluetoothStatus
import com.neteinstein.wifidoctor.core.model.ExcludeFromCoverage
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow

/** Thin adapter over the Bluetooth LE scanner. */
@ExcludeFromCoverage
internal class AndroidBluetoothDataSource(private val context: Context) : BluetoothDataSource {
    private val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter

    override fun status(): BluetoothStatus = when {
        adapter == null || !context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) -> BluetoothStatus.UNSUPPORTED

        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED ->
            BluetoothStatus.NEEDS_PERMISSION

        !adapter.isEnabled -> BluetoothStatus.OFF

        else -> BluetoothStatus.READY
    }

    @SuppressLint("MissingPermission") // status() checks BLUETOOTH_SCAN first.
    override fun advertisements(): Flow<RawBleAdvertisement> = callbackFlow {
        val scanner = adapter?.takeIf { status() == BluetoothStatus.READY }?.bluetoothLeScanner
        if (scanner == null) {
            close()
            return@callbackFlow
        }
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                trySend(result.toRaw())
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { trySend(it.toRaw()) }
            }

            override fun onScanFailed(errorCode: Int) {
                close()
            }
        }
        // Low latency is the most power hungry mode, but it only runs while the tracker is on screen.
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        try {
            scanner.startScan(null, settings, callback)
        } catch (_: SecurityException) {
            close()
        }
        awaitClose {
            try {
                scanner.stopScan(callback)
            } catch (_: RuntimeException) {
                // Bluetooth was switched off meanwhile, or the permission revoked: nothing left to stop.
            }
        }
    }.buffer(capacity = ADVERTISEMENT_BUFFER, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private fun ScanResult.toRaw(): RawBleAdvertisement {
        val companyIds = mutableListOf<Int>()
        scanRecord?.manufacturerSpecificData?.forEach { id, _ -> companyIds += id }
        return RawBleAdvertisement(
            address = device.address,
            // The advertised name needs no permission, unlike BluetoothDevice.getName().
            name = scanRecord?.deviceName,
            rssiDbm = rssi,
            companyIds = companyIds,
        )
    }

    private companion object {
        const val ADVERTISEMENT_BUFFER = 256
    }
}
