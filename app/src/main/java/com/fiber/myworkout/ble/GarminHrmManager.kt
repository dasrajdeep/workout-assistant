package com.fiber.myworkout.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

enum class HrmConnectionState {
    DISCONNECTED,
    SCANNING,
    CONNECTING,
    CONNECTED
}

data class HrmUiState(
    val connectionState: HrmConnectionState = HrmConnectionState.DISCONNECTED,
    val deviceName: String? = null,
    val heartRateBpm: Int? = null,
    val batteryLevel: Int? = null,
    val errorMessage: String? = null
)

class GarminHrmManager(private val context: Context) {

    companion object {
        // Standard Bluetooth SIG UUIDs for Heart Rate Service
        val HEART_RATE_SERVICE_UUID: UUID = UUID.fromString("0000180D-0000-1000-8000-00805f9b34fb")
        val HEART_RATE_MEASUREMENT_CHAR_UUID: UUID = UUID.fromString("00002A37-0000-1000-8000-00805f9b34fb")
        val CLIENT_CHARACTERISTIC_CONFIG_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        // Standard Battery Service UUIDs
        val BATTERY_SERVICE_UUID: UUID = UUID.fromString("0000180F-0000-1000-8000-00805f9b34fb")
        val BATTERY_LEVEL_CHAR_UUID: UUID = UUID.fromString("00002A19-0000-1000-8000-00805f9b34fb")
    }

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private var bluetoothGatt: BluetoothGatt? = null
    private val handler = Handler(Looper.getMainLooper())

    private val _hrmState = MutableStateFlow(HrmUiState())
    val hrmState: StateFlow<HrmUiState> = _hrmState.asStateFlow()

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            val device = result?.device ?: return
            val name = result.scanRecord?.deviceName ?: device.name ?: ""

            // Garmin HRM Dual broadcasts with standard Heart Rate Service or name containing HRM / Garmin
            val hasHrmService = result.scanRecord?.serviceUuids?.any { it.uuid == HEART_RATE_SERVICE_UUID } == true
            val isGarminOrHrm = name.contains("HRM", ignoreCase = true) ||
                    name.contains("Garmin", ignoreCase = true) ||
                    name.contains("Heart", ignoreCase = true)

            if (hasHrmService || isGarminOrHrm) {
                stopScan()
                connectToDevice(device, name.ifEmpty { "Garmin HRM-Dual" })
            }
        }

        override fun onScanFailed(errorCode: Int) {
            _hrmState.value = _hrmState.value.copy(
                connectionState = HrmConnectionState.DISCONNECTED,
                errorMessage = "Scan failed with error code: $errorCode"
            )
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt?, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    _hrmState.value = _hrmState.value.copy(connectionState = HrmConnectionState.CONNECTING)
                    gatt?.discoverServices()
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    _hrmState.value = _hrmState.value.copy(
                        connectionState = HrmConnectionState.DISCONNECTED,
                        heartRateBpm = null
                    )
                    closeGatt()
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt?, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS && gatt != null) {
                _hrmState.value = _hrmState.value.copy(connectionState = HrmConnectionState.CONNECTED)

                // Subscribe to Heart Rate Measurement notifications
                val hrService = gatt.getService(HEART_RATE_SERVICE_UUID)
                val hrChar = hrService?.getCharacteristic(HEART_RATE_MEASUREMENT_CHAR_UUID)
                if (hrChar != null) {
                    gatt.setCharacteristicNotification(hrChar, true)
                    val descriptor = hrChar.getDescriptor(CLIENT_CHARACTERISTIC_CONFIG_UUID)
                    if (descriptor != null) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            gatt.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                        } else {
                            @Suppress("DEPRECATION")
                            descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                            @Suppress("DEPRECATION")
                            gatt.writeDescriptor(descriptor)
                        }
                    }
                }

                // Check Battery Level Characteristic
                val batteryService = gatt.getService(BATTERY_SERVICE_UUID)
                val batteryChar = batteryService?.getCharacteristic(BATTERY_LEVEL_CHAR_UUID)
                if (batteryChar != null) {
                    gatt.readCharacteristic(batteryChar)
                }
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(gatt: BluetoothGatt?, characteristic: BluetoothGattCharacteristic?) {
            if (characteristic?.uuid == HEART_RATE_MEASUREMENT_CHAR_UUID) {
                val bpm = parseHeartRate(characteristic.value)
                _hrmState.value = _hrmState.value.copy(heartRateBpm = bpm)
            }
        }

        // Android 13+ callback
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            if (characteristic.uuid == HEART_RATE_MEASUREMENT_CHAR_UUID) {
                val bpm = parseHeartRate(value)
                _hrmState.value = _hrmState.value.copy(heartRateBpm = bpm)
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicRead(gatt: BluetoothGatt?, characteristic: BluetoothGattCharacteristic?, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS && characteristic?.uuid == BATTERY_LEVEL_CHAR_UUID) {
                val battery = characteristic.value?.firstOrNull()?.toInt()?.and(0xFF)
                _hrmState.value = _hrmState.value.copy(batteryLevel = battery)
            }
        }

        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid == BATTERY_LEVEL_CHAR_UUID) {
                val battery = value.firstOrNull()?.toInt()?.and(0xFF)
                _hrmState.value = _hrmState.value.copy(batteryLevel = battery)
            }
        }
    }

    /**
     * Parses the Bluetooth SIG standard Heart Rate Measurement value (0x2A37).
     * Flag bit 0 specifies whether HR is 8-bit or 16-bit.
     */
    private fun parseHeartRate(data: ByteArray?): Int? {
        if (data == null || data.isEmpty()) return null
        val flags = data[0].toInt()
        val is16Bit = (flags and 0x01) != 0
        return if (is16Bit && data.size >= 3) {
            (data[1].toInt() and 0xFF) or ((data[2].toInt() and 0xFF) shl 8)
        } else if (data.size >= 2) {
            data[1].toInt() and 0xFF
        } else {
            null
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            _hrmState.value = _hrmState.value.copy(errorMessage = "Bluetooth is turned off. Please enable Bluetooth.")
            return
        }

        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            _hrmState.value = _hrmState.value.copy(errorMessage = "Bluetooth LE Scanner is unavailable.")
            return
        }

        _hrmState.value = _hrmState.value.copy(
            connectionState = HrmConnectionState.SCANNING,
            errorMessage = null
        )

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        // Scanning without filter matches devices advertising either Heart Rate service or Garmin/HRM name
        // (Garmin HRM-Dual often rotates advertisement packets between service UUIDs and device name)
        scanner.startScan(null, settings, scanCallback)

        // Automatically timeout scan after 20 seconds
        handler.postDelayed({
            if (_hrmState.value.connectionState == HrmConnectionState.SCANNING) {
                stopScan()
                _hrmState.value = _hrmState.value.copy(
                    connectionState = HrmConnectionState.DISCONNECTED,
                    errorMessage = "Scan timed out. Make sure your Garmin HRM-Dual strap is worn and active."
                )
            }
        }, 20000)
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        try {
            bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (_: Exception) {}
        if (_hrmState.value.connectionState == HrmConnectionState.SCANNING) {
            _hrmState.value = _hrmState.value.copy(connectionState = HrmConnectionState.DISCONNECTED)
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectToDevice(device: BluetoothDevice, name: String) {
        closeGatt()
        _hrmState.value = _hrmState.value.copy(
            connectionState = HrmConnectionState.CONNECTING,
            deviceName = name,
            errorMessage = null
        )
        bluetoothGatt = device.connectGatt(context, false, gattCallback)
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        stopScan()
        bluetoothGatt?.disconnect()
        closeGatt()
        _hrmState.value = HrmUiState()
    }

    @SuppressLint("MissingPermission")
    private fun closeGatt() {
        try {
            bluetoothGatt?.close()
        } catch (_: Exception) {}
        bluetoothGatt = null
    }
}
