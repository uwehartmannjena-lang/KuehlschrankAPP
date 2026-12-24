// FIX: E-Mail-Multipart-Parsing repariert, Auto-Korrektur-Schwelle eingeführt, BLE-Waage wiederhergestellt und veraltete Angebote gefiltert.
package com.example.myapplication.data

import android.annotation.SuppressLint
import android.app.Service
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
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

@SuppressLint("MissingPermission")
class BLEService : Service() {

    private val binder = LocalBinder()

    inner class LocalBinder : Binder() {
        fun getService(): BLEService = this@BLEService
    }

    override fun onBind(intent: Intent): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        activeServiceInstance = this
        initBluetooth(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        disconnectInternal()
        if (activeServiceInstance === this) {
            activeServiceInstance = null
        }
    }

    companion object {
        private const val TAG = "BLEService"
        const val PREFS_BLE = "ble_scale_prefs"
        const val KEY_LAST_DEVICE_ADDRESS = "last_scale_address"
        const val KEY_LAST_DEVICE_NAME = "last_scale_name"

        val WEIGHT_SERVICE_UUID: UUID = UUID.fromString("0000181D-0000-1000-8000-00805f9b34fb")
        val WEIGHT_MEASUREMENT_CHAR_UUID: UUID = UUID.fromString("00002A9D-0000-1000-8000-00805f9b34fb")
        val CCCD_DESCRIPTOR_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        private var activeServiceInstance: BLEService? = null
        private var bluetoothManager: BluetoothManager? = null
        private var bluetoothAdapter: BluetoothAdapter? = null
        private var bluetoothGatt: BluetoothGatt? = null

        private val _currentWeight = MutableStateFlow<Float?>(null)
        val currentWeight: StateFlow<Float?> = _currentWeight.asStateFlow()

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _connectedDeviceName = MutableStateFlow<String?>(null)
        val connectedDeviceName: StateFlow<String?> = _connectedDeviceName.asStateFlow()

        private val _isScanning = MutableStateFlow(false)
        val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

        private val _scannedDevices = MutableStateFlow<List<BluetoothDevice>>(emptyList())
        val scannedDevices: StateFlow<List<BluetoothDevice>> = _scannedDevices.asStateFlow()

        fun initBluetooth(context: Context): Boolean {
            if (bluetoothManager == null) {
                bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            }
            bluetoothAdapter = bluetoothManager?.adapter
            return bluetoothAdapter != null
        }

        fun startScan(context: Context) {
            if (!initBluetooth(context)) return
            val scanner = bluetoothAdapter?.bluetoothLeScanner ?: return
            _scannedDevices.value = emptyList()
            _isScanning.value = true

            try {
                scanner.startScan(scanCallback)
            } catch (e: Exception) {
                Log.e(TAG, "Fehler beim Starten des BLE-Scans: ${e.message}", e)
                _isScanning.value = false
            }
        }

        fun stopScan() {
            try {
                val scanner = bluetoothAdapter?.bluetoothLeScanner
                scanner?.stopScan(scanCallback)
            } catch (e: Exception) {
                Log.e(TAG, "Fehler beim Stoppen des BLE-Scans", e)
            } finally {
                _isScanning.value = false
            }
        }

        private val scanCallback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult?) {
                val device = result?.device ?: return
                val current = _scannedDevices.value.toMutableList()
                if (current.none { it.address == device.address }) {
                    current.add(device)
                    _scannedDevices.value = current
                }
            }

            override fun onScanFailed(errorCode: Int) {
                Log.w(TAG, "BLE Scan fehlgeschlagen mit Code: $errorCode")
                _isScanning.value = false
            }
        }

        fun connect(context: Context, address: String, deviceName: String? = null): Boolean {
            if (!initBluetooth(context) || address.isBlank()) return false
            stopScan()

            disconnectInternal()

            val device = try {
                bluetoothAdapter?.getRemoteDevice(address)
            } catch (e: Exception) {
                null
            } ?: return false

            val name = deviceName ?: try { device.name } catch (_: Exception) { null } ?: "Bluetooth-Waage"
            _connectedDeviceName.value = name

            return try {
                bluetoothGatt = device.connectGatt(context.applicationContext, false, gattCallback)
                val prefs = context.getSharedPreferences(PREFS_BLE, Context.MODE_PRIVATE)
                prefs.edit()
                    .putString(KEY_LAST_DEVICE_ADDRESS, address)
                    .putString(KEY_LAST_DEVICE_NAME, name)
                    .apply()
                true
            } catch (e: Exception) {
                Log.e(TAG, "Fehler beim Verbinden mit BLE-Gerät: ${e.message}", e)
                _isConnected.value = false
                false
            }
        }

        fun disconnect() {
            disconnectInternal()
        }

        private fun disconnectInternal() {
            try {
                bluetoothGatt?.disconnect()
                bluetoothGatt?.close()
            } catch (e: Exception) {
                Log.w(TAG, "Fehler beim Trennen von GATT: ${e.message}")
            } finally {
                bluetoothGatt = null
                _isConnected.value = false
                _connectedDeviceName.value = null
            }
        }

        private val gattCallback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    Log.d(TAG, "GATT verbunden: ${gatt.device.address}")
                    _isConnected.value = true
                    try {
                        gatt.discoverServices()
                    } catch (e: Exception) {
                        Log.e(TAG, "Fehler beim Erkunden der Services", e)
                    }
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    Log.d(TAG, "GATT getrennt")
                    _isConnected.value = false
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    val service = gatt.getService(WEIGHT_SERVICE_UUID)
                    val characteristic = service?.getCharacteristic(WEIGHT_MEASUREMENT_CHAR_UUID)
                        ?: gatt.services.flatMap { it.characteristics }.find { it.uuid == WEIGHT_MEASUREMENT_CHAR_UUID }

                    if (characteristic != null) {
                        try {
                            gatt.setCharacteristicNotification(characteristic, true)
                            val descriptor = characteristic.getDescriptor(CCCD_DESCRIPTOR_UUID)
                            if (descriptor != null) {
                                descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                                gatt.writeDescriptor(descriptor)
                                Log.d(TAG, "Weight Measurement Notification erfolgreich aktiviert")
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Fehler beim Aktivieren der Notifications", e)
                        }
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic
            ) {
                if (WEIGHT_MEASUREMENT_CHAR_UUID == characteristic.uuid) {
                    val rawValue = characteristic.value
                    if (rawValue != null && rawValue.isNotEmpty()) {
                        val parsedWeight = parseWeightData(rawValue)
                        _currentWeight.value = parsedWeight
                        Log.d(TAG, "Neues Gewicht von Waage empfangen: $parsedWeight g")
                    }
                }
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray
            ) {
                if (WEIGHT_MEASUREMENT_CHAR_UUID == characteristic.uuid && value.isNotEmpty()) {
                    val parsedWeight = parseWeightData(value)
                    _currentWeight.value = parsedWeight
                    Log.d(TAG, "Neues Gewicht von Waage empfangen: $parsedWeight g")
                }
            }
        }

        fun parseWeightData(bytes: ByteArray): Float {
            if (bytes.isEmpty()) return 0f
            return try {
                val flags = bytes[0].toInt() and 0xFF
                val isImperial = (flags and 0x01) != 0

                if (bytes.size >= 3) {
                    val raw = (bytes[1].toInt() and 0xFF) or ((bytes[2].toInt() and 0xFF) shl 8)

                    // Consumer-Küchenwaagen senden häufig Gramm direkt (z.B. 450 = 450 g)
                    if (raw in 1..40000) {
                        raw.toFloat()
                    } else {
                        // Standard Bluetooth SIG Weight Scale (SI resolution 0.005 kg = 5 g)
                        val kg = if (isImperial) (raw * 0.01f * 0.453592f) else (raw * 0.005f)
                        kg * 1000f // In Gramm umrechnen
                    }
                } else 0f
            } catch (e: Exception) {
                Log.e(TAG, "Fehler beim Parsen der Waagen-Rohdaten", e)
                0f
            }
        }
    }
}
