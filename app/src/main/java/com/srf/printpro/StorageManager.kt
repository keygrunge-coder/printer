package com.srf.printpro

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class StorageManager(context: Context) {
    private val prefs = context.getSharedPreferences("srf_print_pro_prefs", Context.MODE_PRIVATE)

    fun savePrinters(printers: List<PrinterDevice>) {
        val arr = JSONArray()
        printers.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("address", p.address)
                put("type", p.connectionType.name)
                put("lang", p.language.name)
                put("primary", p.isPrimary)
            })
        }
        prefs.edit().putString("printers", arr.toString()).apply()
    }

    fun getPrinters(): MutableList<PrinterDevice> {
        val raw = prefs.getString("printers", "[]") ?: "[]"
        val list = mutableListOf<PrinterDevice>()
        val arr = JSONArray(raw)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(
                PrinterDevice(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    address = o.getString("address"),
                    connectionType = ConnectionType.valueOf(o.getString("type")),
                    language = PrinterLanguage.valueOf(o.optString("lang", PrinterLanguage.ESC_POS.name)),
                    isPrimary = o.optBoolean("primary", false)
                )
            )
        }
        return list
    }

    fun getPrimaryPrinter(): PrinterDevice? {
        val all = getPrinters()
        return all.firstOrNull { it.isPrimary } ?: all.firstOrNull()
    }

    fun addHistory(item: PrintHistoryItem) {
        val arr = JSONArray(prefs.getString("history", "[]") ?: "[]")
        arr.put(JSONObject().apply {
            put("ts", item.timestamp)
            put("file", item.fileName)
            put("pages", item.pageCount)
            put("printer", item.printerName)
            put("ok", item.success)
        })
        prefs.edit().putString("history", arr.toString()).apply()
    }

    fun getHistory(): List<PrintHistoryItem> {
        val arr = JSONArray(prefs.getString("history", "[]") ?: "[]")
        val list = mutableListOf<PrintHistoryItem>()
        for (i in arr.length() - 1 downTo 0) {
            val o = arr.getJSONObject(i)
            list.add(
                PrintHistoryItem(
                    timestamp = o.getLong("ts"),
                    fileName = o.getString("file"),
                    pageCount = o.getInt("pages"),
                    printerName = o.getString("printer"),
                    success = o.getBoolean("ok")
                )
            )
        }
        return list
    }

    fun clearHistory() {
        prefs.edit().putString("history", "[]").apply()
    }

    fun findDuplicate(fileName: String): PrintHistoryItem? {
        return getHistory().firstOrNull { it.fileName == fileName && it.success }
    }

    fun getStats(): Triple<Int, Int, Int> {
        val history = getHistory().filter { it.success }
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        val startOfDay = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, -7)
        val startOfWeek = cal.timeInMillis

        val today = history.count { it.timestamp >= startOfDay }
        val week = history.count { it.timestamp >= startOfWeek }
        return Triple(today, week, history.size)
    }

    fun exportHistoryCsv(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        val sb = StringBuilder("Tanggal,File,Halaman,Printer,Status\n")
        getHistory().forEach {
            val status = if (it.success) "Berhasil" else "Gagal"
            sb.append("${sdf.format(Date(it.timestamp))},\"${it.fileName}\",${it.pageCount},\"${it.printerName}\",$status\n")
        }
        return sb.toString()
    }

    fun addLog(msg: String) {
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val line = "[${sdf.format(Date())}] $msg"
        val prev = prefs.getString("logs", "") ?: ""
        val lines = (listOf(line) + prev.lines().filter { it.isNotBlank() }).take(25)
        prefs.edit().putString("logs", lines.joinToString("\n")).apply()
    }

    fun getLogs(): String = prefs.getString("logs", "Belum ada log.") ?: ""

    var isDarkMode: Boolean
        get() = prefs.getBoolean("dark_mode", false)
        set(value) = prefs.edit().putBoolean("dark_mode", value).apply()

    var isDuplicateGuardEnabled: Boolean
        get() = prefs.getBoolean("dup_guard", true)
        set(value) = prefs.edit().putBoolean("dup_guard", value).apply()

    var isPremiumActive: Boolean
        get() = prefs.getBoolean("premium_active", false)
        set(value) = prefs.edit().putBoolean("premium_active", value).apply()

    fun exportBackupJson(): String {
        return JSONObject().apply {
            put("printers", JSONArray(prefs.getString("printers", "[]")))
            put("dark_mode", isDarkMode)
            put("dup_guard", isDuplicateGuardEnabled)
        }.toString(2)
    }
}
