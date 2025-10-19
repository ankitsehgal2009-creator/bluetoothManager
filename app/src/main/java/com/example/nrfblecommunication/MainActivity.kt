package com.example.nrfblecommunication

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.TextView
import androidx.annotation.RequiresApi
import androidx.annotation.RequiresPermission
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.nio.charset.Charset
import java.util.UUID

class MainActivity : AppCompatActivity() {

    private lateinit var bluetoothAdapter: BluetoothAdapter
    private var bluetoothGatt: BluetoothGatt? = null

    private val SERVICE_UUID = UUID.fromString("00002a05-0000-1000-8000-00805f9b34fb")
    private val CHARACTERISTIC_UUID = UUID.fromString("00002a04-0000-1000-8000-00805f9b34fb")

    private lateinit var deviceAdapter: DeviceAdapter
    private val deviceList = mutableListOf<BluetoothDevice>()

    private lateinit var recyclerViewDevices: RecyclerView
    private lateinit var textViewStatus: TextView
    private lateinit var buttonScan: Button

    private lateinit var buttonTransmit1: Button
    private lateinit var buttonTransmit2: Button
    private lateinit var buttonTransmit3: Button
    private lateinit var buttonTransmit4: Button
    private lateinit var buttonTransmit5: Button

    companion object {
        private const val REQUEST_LOCATION_PERMISSION = 1
        private const val REQUEST_BLUETOOTH_SCAN = 2
        private const val REQUEST_BLUETOOTH_CONNECT = 3
        private const val REQUEST_ENABLE_BT = 4

        private const val SCAN_PERIOD: Long = 10000 // 10 seconds
    }

    private val handler = Handler(Looper.getMainLooper())

    private val scanSettings = ScanSettings.Builder()
        .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
        .build()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        recyclerViewDevices = findViewById(R.id.recyclerViewDevices)
        textViewStatus = findViewById(R.id.textViewStatus)
        buttonScan = findViewById(R.id.buttonScan)

        buttonTransmit1 = findViewById(R.id.button_transmit_1)
        buttonTransmit2 = findViewById(R.id.button_transmit_2)
        buttonTransmit3 = findViewById(R.id.button_transmit_3)
        buttonTransmit4 = findViewById(R.id.button_transmit_4)
        buttonTransmit5 = findViewById(R.id.button_transmit_5)

        deviceAdapter = DeviceAdapter(deviceList) { device ->
            connectToDevice(device)
        }

        recyclerViewDevices.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = deviceAdapter
        }

        val bluetoothManager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothAdapter = bluetoothManager.adapter

        buttonScan.setOnClickListener {
            checkPermissionsAndStartScan()
        }

        buttonTransmit1.setOnClickListener { writeStringData("String 1") }
        buttonTransmit2.setOnClickListener { writeStringData("String 2") }
        buttonTransmit3.setOnClickListener { writeStringData("String 3") }
        buttonTransmit4.setOnClickListener { writeStringData("String 4") }
        buttonTransmit5.setOnClickListener { writeStringData("String 5") }

        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
            val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
            startActivityForResult(enableBtIntent, REQUEST_ENABLE_BT)
        } else {
            // Optionally you can start scan right away or wait for button click
            textViewStatus.text = "Bluetooth is enabled. Click 'Scan for Devices' to start."
        }
    }

    private fun checkPermissionsAndStartScan() {
        val requiredPermissions = mutableListOf<String>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                requiredPermissions.add(Manifest.permission.BLUETOOTH_SCAN)
            }
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                requiredPermissions.add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requiredPermissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        if (requiredPermissions.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, requiredPermissions.toTypedArray(), REQUEST_LOCATION_PERMISSION)
        } else {
            startScan()
        }
    }

    private fun startScan() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                runOnUiThread { textViewStatus.text = "Bluetooth Scan permission required" }
                return
            }
        }

        runOnUiThread { textViewStatus.text = "Scanning for BLE devices..." }
        deviceList.clear()
        deviceAdapter.notifyDataSetChanged()

        handler.postDelayed({
            bluetoothAdapter.bluetoothLeScanner.stopScan(scanCallback)
            runOnUiThread { textViewStatus.text = "Scan stopped" }
        }, SCAN_PERIOD)

        bluetoothAdapter.bluetoothLeScanner.startScan(null, scanSettings, scanCallback)
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device
            if (deviceList.none { it.address == device.address }) {
                deviceList.add(device)
                runOnUiThread { deviceAdapter.notifyItemInserted(deviceList.size - 1) }
            }
        }

        override fun onScanFailed(errorCode: Int) {
            runOnUiThread { textViewStatus.text = "Scan failed with error: $errorCode" }
        }
    }

    private fun connectToDevice(device: BluetoothDevice) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.BLUETOOTH_CONNECT), REQUEST_BLUETOOTH_CONNECT)
            return
        }

        runOnUiThread {
            textViewStatus.text = "Connecting to ${device.name ?: device.address}..."
        }
        bluetoothAdapter.bluetoothLeScanner.stopScan(scanCallback)
        bluetoothGatt?.close()
        bluetoothGatt = device.connectGatt(this, false, gattCallback)
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread

                when (newState) {
                    BluetoothGatt.STATE_CONNECTED -> {
                        textViewStatus.text = "Connected, discovering services..."
                        gatt.discoverServices()
                    }
                    BluetoothGatt.STATE_DISCONNECTED -> {
                        textViewStatus.text = "Disconnected"
                        bluetoothGatt?.close()
                        bluetoothGatt = null
                    }
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val service = gatt.getService(SERVICE_UUID)
                val characteristic = service?.getCharacteristic(CHARACTERISTIC_UUID)

                if (characteristic != null) {
                    gatt.readCharacteristic(characteristic)
                } else {
                    runOnUiThread { textViewStatus.text = "Characteristic not found" }
                }
            } else {
                runOnUiThread { textViewStatus.text = "Service discovery failed: $status" }
            }
        }

        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val data = characteristic.value
                runOnUiThread { textViewStatus.text = "Data received (${data?.size ?: 0} bytes)" }
            }
        }

        override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            runOnUiThread {
                textViewStatus.text = if (status == BluetoothGatt.GATT_SUCCESS) {
                    "Characteristic written successfully"
                } else {
                    "Characteristic write failed: $status"
                }
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun writeStringData(dataString: String) {
        val service = bluetoothGatt?.getService(SERVICE_UUID)
        val characteristic = service?.getCharacteristic(CHARACTERISTIC_UUID)
        if (characteristic != null) {
            val dataBytes = dataString.toByteArray(Charset.forName("UTF-8"))
            characteristic.value = dataBytes
            bluetoothGatt?.writeCharacteristic(characteristic)
        } else {
            runOnUiThread { textViewStatus.text = "Write failed: characteristic not found" }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        bluetoothGatt?.close()
        bluetoothGatt = null
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
            when (requestCode) {
                REQUEST_LOCATION_PERMISSION, REQUEST_BLUETOOTH_SCAN, REQUEST_BLUETOOTH_CONNECT -> checkPermissionsAndStartScan()
            }
        } else {
            runOnUiThread { textViewStatus.text = "Permission denied" }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_ENABLE_BT) {
            if (bluetoothAdapter.isEnabled) {
                textViewStatus.text = "Bluetooth enabled. Click 'Scan for Devices' to start."
            } else {
                runOnUiThread { textViewStatus.text = "Bluetooth not enabled" }
            }
        }
    }
}
