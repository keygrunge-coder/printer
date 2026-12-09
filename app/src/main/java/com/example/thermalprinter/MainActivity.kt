package com.example.thermalprinter

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.io.OutputStream
import java.util.UUID

class MainActivity : AppCompatActivity() {

    private lateinit var spinnerPrinters: Spinner
    private lateinit var btnRefresh: Button
    private lateinit var btnPrint: Button
    private lateinit var etStoreName: EditText
    private lateinit var tvStatus: TextView

    private var pairedDevices: List<BluetoothDevice> = emptyList()
    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.values.all { it }
        if (allGranted) {
            loadPairedPrinters()
        } else {
            tvStatus.text = "Status: Izin Bluetooth ditolak."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        spinnerPrinters = findViewById(R.id.spinnerPrinters)
        btnRefresh = findViewById(R.id.btnRefresh)
        btnPrint = findViewById(R.id.btnPrint)
        etStoreName = findViewById(R.id.etStoreName)
        tvStatus = findViewById(R.id.tvStatus)

        btnRefresh.setOnClickListener { checkPermissionsAndLoad() }
        btnPrint.setOnClickListener { printTestReceipt() }

        checkPermissionsAndLoad()
    }

    private fun checkPermissionsAndLoad() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val needed = arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
            val missing = needed.filter {
                ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
            }
            if (missing.isNotEmpty()) {
                permissionLauncher.launch(missing.toTypedArray())
                return
            }
        }
        loadPairedPrinters()
    }

    @SuppressLint("MissingPermission")
    private fun loadPairedPrinters() {
        val manager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        val adapter: BluetoothAdapter? = manager.adapter
        if (adapter == null || !adapter.isEnabled) {
            tvStatus.text = "Status: Aktifkan Bluetooth terlebih dahulu."
            return
        }

        pairedDevices = adapter.bondedDevices.toList()
        val names = if (pairedDevices.isEmpty()) {
            listOf("Belum ada perangkat ter-pair")
        } else {
            pairedDevices.map { "${it.name ?: "Unknown"} (${it.address})" }
        }

        val listAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
        spinnerPrinters.adapter = listAdapter
        tvStatus.text = "Status: Ditemukan ${pairedDevices.size} perangkat Bluetooth."
    }

    @SuppressLint("MissingPermission")
    private fun printTestReceipt() {
        if (pairedDevices.isEmpty()) {
            Toast.makeText(this, "Pair printer di Pengaturan HP dulu", Toast.LENGTH_SHORT).show()
            return
        }

        val index = spinnerPrinters.selectedItemPosition
        if (index < 0 || index >= pairedDevices.size) return

        val device = pairedDevices[index]
        val storeName = etStoreName.text.toString().ifBlank { "TOKO MAJU JAYA" }
        tvStatus.text = "Status: Menghubungkan ke ${device.name}..."
        btnPrint.isEnabled = false

        Thread {
            var socket: BluetoothSocket? = null
            try {
                val manager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
                manager.adapter?.cancelDiscovery()

                socket = device.createRfcommSocketToServiceRecord(sppUuid)
                socket.connect()

                val out: OutputStream = socket.outputStream
                out.write(byteArrayOf(0x1B, 0x40)) // Init
                out.write(byteArrayOf(0x1B, 0x61, 0x01)) // Center
                out.write(byteArrayOf(0x1B, 0x45, 0x01)) // Bold ON
                out.write("$storeName\n".toByteArray(Charsets.UTF_8))
                out.write(byteArrayOf(0x1B, 0x45, 0x00)) // Bold OFF
                out.write("Tes Cetak Printer Thermal\n".toByteArray(Charsets.UTF_8))
                out.write("--------------------------------\n".toByteArray())

                out.write(byteArrayOf(0x1B, 0x61, 0x00)) // Left
                out.write("Kopi Susu x2          Rp 36.000\n".toByteArray())
                out.write("Roti Bakar x1         Rp 15.000\n".toByteArray())
                out.write("--------------------------------\n".toByteArray())

                out.write(byteArrayOf(0x1B, 0x61, 0x02)) // Right
                out.write(byteArrayOf(0x1B, 0x45, 0x01)) // Bold ON
                out.write("TOTAL: Rp 51.000\n\n\n".toByteArray())

                out.write(byteArrayOf(0x1D, 0x56, 0x41, 0x10)) // Cut
                out.flush()

                runOnUiThread {
                    tvStatus.text = "Status: Berhasil mencetak ke ${device.name}"
                    btnPrint.isEnabled = true
                }
            } catch (e: Exception) {
                runOnUiThread {
                    tvStatus.text = "Status: Gagal - ${e.message}"
                    btnPrint.isEnabled = true
                }
            } finally {
                try { socket?.close() } catch (_: Exception) {}
            }
        }.start()
    }
}
