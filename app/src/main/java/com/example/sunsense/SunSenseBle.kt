
package com.example.sunsense

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import org.json.JSONObject
import java.util.UUID

class SunSenseBle(
    private val context: Context,
    private val onStatus: (String) -> Unit,
    private val onData: (JSONObject) -> Unit
) {

    companion object {

        val SERVICE_UUID: UUID = UUID.fromString(
            "12345678-1234-1234-1234-123456789000"
        )

        val CHARACTERISTIC_UUID: UUID = UUID.fromString(
            "12345678-1234-1234-1234-123456789001"
        )

        val CCCD_UUID: UUID = UUID.fromString(
            "00002902-0000-1000-8000-00805f9b34fb"
        )
    }

    private val bluetoothManager =
        context.getSystemService(
            Context.BLUETOOTH_SERVICE
        ) as BluetoothManager

    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager.adapter

    private val scanner: BluetoothLeScanner?
        get() = bluetoothAdapter?.bluetoothLeScanner

    private var bluetoothGatt: BluetoothGatt? = null

    private var scanning = false

    // ==================================
    // SCAN FOR SUNSENSE ESP32
    // ==================================

    @SuppressLint("MissingPermission")
    fun startScan() {

        if (scanning) return

        val bleScanner = scanner

        if (bleScanner == null) {
            onStatus("Bluetooth is unavailable or disabled.")
            return
        }

        val filter = ScanFilter.Builder()
            .setServiceUuid(
                ParcelUuid(SERVICE_UUID)
            )
            .build()

        val settings = ScanSettings.Builder()
            .setScanMode(
                ScanSettings.SCAN_MODE_LOW_LATENCY
            )
            .build()

        try {

            onStatus("Searching for SunSense ESP32...")

            scanning = true

            bleScanner.startScan(
                listOf(filter),
                settings,
                scanCallback
            )

        } catch (e: SecurityException) {

            scanning = false
            onStatus("Bluetooth permission is missing.")

        } catch (e: Exception) {

            scanning = false
            onStatus("Scan failed: ${e.message}")
        }
    }

    // ==================================
    // SCAN CALLBACK
    // ==================================

    private val scanCallback =
        object : ScanCallback() {

            @SuppressLint("MissingPermission")
            override fun onScanResult(
                callbackType: Int,
                result: android.bluetooth.le.ScanResult
            ) {

                val device = result.device

                if (
                    device.name == "SunSense_ESP32" ||
                    result.scanRecord?.deviceName == "SunSense_ESP32"
                ) {

                    stopScan()

                    onStatus("ESP32 found! Connecting...")

                    connect(device)
                }
            }

            override fun onScanFailed(errorCode: Int) {

                scanning = false

                onStatus("Scan failed. Error: $errorCode")
            }
        }

    // ==================================
    // STOP SCANNING
    // ==================================

    @SuppressLint("MissingPermission")
    fun stopScan() {

        if (!scanning) return

        try {

            scanner?.stopScan(scanCallback)

        } catch (_: SecurityException) {
        }

        scanning = false
    }

    // ==================================
    // CONNECT TO ESP32
    // ==================================

    @SuppressLint("MissingPermission")
    private fun connect(device: BluetoothDevice) {

        try {

            bluetoothGatt?.close()
            bluetoothGatt = null

            bluetoothGatt = device.connectGatt(
                context,
                false,
                gattCallback,
                BluetoothDevice.TRANSPORT_LE
            )

        } catch (e: SecurityException) {

            onStatus("Connection permission denied.")

        } catch (e: Exception) {

            onStatus("Connection error: ${e.message}")
        }
    }

    // ==================================
    // GATT CALLBACK
    // ==================================

    private val gattCallback =
        object : BluetoothGattCallback() {

            @SuppressLint("MissingPermission")
            override fun onConnectionStateChange(
                gatt: BluetoothGatt,
                status: Int,
                newState: Int
            ) {

                if (
                    status == BluetoothGatt.GATT_SUCCESS &&
                    newState == BluetoothProfile.STATE_CONNECTED
                ) {

                    onStatus("Connected! Discovering services...")

                    gatt.discoverServices()

                } else {

                    if (newState == BluetoothProfile.STATE_DISCONNECTED) {

                        onStatus("Disconnected from ESP32.")

                        gatt.close()

                        if (bluetoothGatt === gatt) {
                            bluetoothGatt = null
                        }
                    }
                }
            }

            @SuppressLint("MissingPermission")
            override fun onServicesDiscovered(
                gatt: BluetoothGatt,
                status: Int
            ) {

                if (status != BluetoothGatt.GATT_SUCCESS) {

                    onStatus("Unable to discover BLE services.")
                    return
                }

                val service = gatt.getService(SERVICE_UUID)

                if (service == null) {

                    onStatus("SunSense service not found.")
                    return
                }

                val characteristic =
                    service.getCharacteristic(
                        CHARACTERISTIC_UUID
                    )

                if (characteristic == null) {

                    onStatus("Sensor characteristic not found.")
                    return
                }

                val notificationEnabled =
                    gatt.setCharacteristicNotification(
                        characteristic,
                        true
                    )

                if (!notificationEnabled) {

                    onStatus("Unable to enable notifications.")
                    return
                }

                val descriptor =
                    characteristic.getDescriptor(CCCD_UUID)

                if (descriptor == null) {

                    onStatus("Notification descriptor not found.")
                    return
                }

                descriptor.value =
                    BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE

                val writeStarted =
                    gatt.writeDescriptor(descriptor)

                if (!writeStarted) {

                    onStatus("Unable to subscribe to sensor data.")
                }
            }

            @SuppressLint("MissingPermission")
            override fun onDescriptorWrite(
                gatt: BluetoothGatt,
                descriptor: BluetoothGattDescriptor,
                status: Int
            ) {

                if (
                    descriptor.uuid == CCCD_UUID &&
                    status == BluetoothGatt.GATT_SUCCESS
                ) {

                    onStatus("SunSense connected! Receiving data.")

                } else if (status != BluetoothGatt.GATT_SUCCESS) {

                    onStatus("Failed to enable sensor notifications.")
                }
            }

            @Deprecated("Deprecated in Android 13")
            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic
            ) {

                if (characteristic.uuid == CHARACTERISTIC_UUID) {

                    val rawData = characteristic.value
                        ?.toString(Charsets.UTF_8)
                        ?: return

                    try {

                        val json = JSONObject(rawData)

                        onData(json)

                    } catch (e: Exception) {

                        onStatus("Invalid sensor data received.")
                    }
                }
            }
        }

    // ==================================
    // DISCONNECT
    // ==================================

    @SuppressLint("MissingPermission")
    fun disconnect() {

        stopScan()

        bluetoothGatt?.disconnect()
        bluetoothGatt?.close()

        bluetoothGatt = null

        onStatus("Disconnected.")
    }
}