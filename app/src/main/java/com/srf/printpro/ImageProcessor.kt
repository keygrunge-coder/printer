package com.srf.printpro

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor

object ImageProcessor {

    fun loadPagesFromUri(context: Context, uri: Uri): List<Bitmap> {
        val mime = context.contentResolver.getType(uri) ?: ""
        val pages = mutableListOf<Bitmap>()

        if (mime.contains("pdf") || uri.toString().lowercase().endsWith(".pdf")) {
            val pfd: ParcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r")
                ?: throw Exception("Tidak dapat membuka file PDF")
            pfd.use {
                val renderer = PdfRenderer(it)
                renderer.use { pdf ->
                    for (i in 0 until pdf.pageCount) {
                        pdf.openPage(i).use { page ->
                            val scale = 2.0f
                            val bmp = Bitmap.createBitmap(
                                (page.width * scale).toInt(),
                                (page.height * scale).toInt(),
                                Bitmap.Config.ARGB_8888
                            )
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            pages.add(bmp)
                        }
                    }
                }
            }
        } else if (mime.contains("text")) {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
            pages.add(renderTextToBitmap(text, 576))
        } else {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream)
                if (bmp != null) pages.add(bmp)
            }
        }
        return pages
    }

    private fun renderTextToBitmap(text: String, width: Int): Bitmap {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 24f
        }
        val lines = text.lines()
        val height = (lines.size * 34 + 60).coerceAtLeast(200)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        var y = 40f
        lines.forEach { line ->
            canvas.drawText(line, 16f, y, paint)
            y += 34f
        }
        return bmp
    }

    fun processForPrinter(
        source: Bitmap,
        targetWidth: Int,
        autoRotate: Boolean,
        applyThreshold: Boolean,
        thresholdValue: Int
    ): Bitmap {
        var bmp = source
        if (autoRotate && bmp.width > bmp.height) {
            val matrix = Matrix().apply { postRotate(90f) }
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        }

        val aspect = bmp.height.toFloat() / bmp.width.toFloat()
        val targetHeight = (targetWidth * aspect).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bmp, targetWidth, targetHeight, true)

        if (!applyThreshold) return scaled

        val out = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(targetWidth * targetHeight)
        scaled.getPixels(pixels, 0, targetWidth, 0, 0, targetWidth, targetHeight)

        for (i in pixels.indices) {
            val c = pixels[i]
            val lum = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
            pixels[i] = if (lum < thresholdValue) Color.BLACK else Color.WHITE
        }
        out.setPixels(pixels, 0, targetWidth, 0, 0, targetWidth, targetHeight)
        return out
    }
}
