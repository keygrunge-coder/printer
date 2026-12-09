package com.srf.printpro

import android.graphics.Bitmap
import android.graphics.Color
import java.io.ByteArrayOutputStream

object PrinterEngine {

    fun buildPrintPayload(
        bitmap: Bitmap,
        language: PrinterLanguage,
        paper: PaperPreset,
        copies: Int
    ): ByteArray {
        return when (language) {
            PrinterLanguage.ESC_POS -> buildEscPosRaster(bitmap, copies)
            PrinterLanguage.TSPL -> buildTsplBitmap(bitmap, paper, copies)
            PrinterLanguage.ZPL -> buildZplGraphic(bitmap, copies)
            PrinterLanguage.CPCL -> buildCpclBitmap(bitmap, copies)
        }
    }

    private fun toMonochromeBytes(bitmap: Bitmap): Triple<Int, Int, ByteArray> {
        val widthBytes = (bitmap.width + 7) / 8
        val height = bitmap.height
        val data = ByteArray(widthBytes * height)
        for (y in 0 until height) {
            for (x in 0 until bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                val lum = (Color.red(pixel) * 299 + Color.green(pixel) * 587 + Color.blue(pixel) * 114) / 1000
                if (lum < 128) {
                    val idx = y * widthBytes + (x / 8)
                    data[idx] = (data[idx].toInt() or (0x80 shr (x % 8))).toByte()
                }
            }
        }
        return Triple(widthBytes, height, data)
    }

    private fun buildEscPosRaster(bitmap: Bitmap, copies: Int): ByteArray {
        val (widthBytes, height, raster) = toMonochromeBytes(bitmap)
        val out = ByteArrayOutputStream()
        repeat(copies.coerceAtLeast(1)) {
            out.write(byteArrayOf(0x1B, 0x40)) // ESC @ Init
            out.write(byteArrayOf(0x1D, 0x76, 0x30, 0x00)) // GS v 0
            out.write(widthBytes and 0xFF)
            out.write((widthBytes shr 8) and 0xFF)
            out.write(height and 0xFF)
            out.write((height shr 8) and 0xFF)
            out.write(raster)
            out.write(byteArrayOf(0x0A, 0x0A, 0x0A))
            out.write(byteArrayOf(0x1D, 0x56, 0x41, 0x10)) // Cut
        }
        return out.toByteArray()
    }

    private fun buildTsplBitmap(bitmap: Bitmap, paper: PaperPreset, copies: Int): ByteArray {
        val (widthBytes, height, raw) = toMonochromeBytes(bitmap)
        // TSPL BITMAP uses 0=black, 1=white -> invert bits
        val inverted = ByteArray(raw.size) { i -> (raw[i].toInt() xor 0xFF).toByte() }
        val hMm = if (paper.heightMm > 0) paper.heightMm else (height / 8).coerceAtLeast(40)
        val out = ByteArrayOutputStream()
        val header = "SIZE ${paper.widthMm} mm,$hMm mm
GAP 3 mm,0 mm
CLS
BITMAP 0,0,$widthBytes,$height,0,"
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.write(inverted)
        out.write("
PRINT ${copies.coerceAtLeast(1)},1
".toByteArray(Charsets.US_ASCII))
        return out.toByteArray()
    }

    private fun buildZplGraphic(bitmap: Bitmap, copies: Int): ByteArray {
        val (widthBytes, height, raw) = toMonochromeBytes(bitmap)
        val totalBytes = widthBytes * height
        val hex = raw.joinToString("") { "%02X".format(it) }
        val zpl = "^XA^PQ${copies.coerceAtLeast(1)}^FO0,0^GFA,$totalBytes,$totalBytes,$widthBytes,$hex^FS^XZ"
        return zpl.toByteArray(Charsets.US_ASCII)
    }

    private fun buildCpclBitmap(bitmap: Bitmap, copies: Int): ByteArray {
        val (widthBytes, height, raw) = toMonochromeBytes(bitmap)
        val hex = raw.joinToString("") { "%02X".format(it) }
        val cpcl = "! 0 200 200 $height ${copies.coerceAtLeast(1)}
EG $widthBytes $height 0 0 $hex
PRINT
"
        return cpcl.toByteArray(Charsets.US_ASCII)
    }
}
