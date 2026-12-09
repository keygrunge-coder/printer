package com.srf.printpro

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

object PrinterConnectionManager {
    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    @SuppressLint("MissingPermission")
    fun sendPayload(context: Context, device: PrinterDevice, payload: ByteArray) {
        when (device.connectionType) {
            ConnectionType.BLUETOOTH_CLASSIC -> {
                val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
                val adapter = manager.adapter ?: throw Exception("Bluetooth tidak tersedia")
                adapter.cancelDiscovery()
                val btDevice = adapter.getRemoteDevice(device.address)
                var socket: BluetoothSocket? = null
                try {
                    socket = btDevice.createRfcommSocketToServiceRecord(sppUuid)
                    socket.connect()
                    socket.outputStream.write(payload)
                    socket.outputStream.flush()
                } finally {
                    try { socket?.close() } catch (_: Exception) {}
                }
            }
            ConnectionType.WIFI_LAN -> {
                val parts = device.address.split(":")
                val host = parts[0]
                val port = parts.getOrNull(1)?.toIntOrNull() ?: 9100
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), 5000)
                    socket.getOutputStream().write(payload)
                    socket.getOutputStream().flush()
                }
            }
            ConnectionType.USB_OTG -> {
                val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
                val usbDevice = usbManager.deviceList.values.firstOrNull {
                    it.deviceName == device.address
                } ?: throw Exception("Perangkat USB tidak terhubung")
                if (!usbManager.hasPermission(usbDevice)) {
                    throw Exception("Izin USB OTG belum diberikan")
                }
                val intf = usbDevice.getInterface(0)
                val endpoint = (0 until intf.endpointCount)
                    .map { intf.getEndpoint(it) }
                    .firstOrNull { it.direction == UsbConstants.USB_DIR_OUT }
                    ?: throw Exception("Endpoint output USB tidak ditemukan")
                val conn = usbManager.openDevice(usbDevice)
                    ?: throw Exception("Gagal membuka koneksi USB")
                try {
                    conn.claimInterface(intf, true)
                    conn.bulkTransfer(endpoint, payload, payload.size, 5000)
                } finally {
                    conn.releaseInterface(intf)
                    conn.close()
                }
            }
        }
    }
}
