package com.srf.printpro

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.bluetooth.BluetoothManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.switchmaterial.SwitchMaterial
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class MainActivity : AppCompatActivity() {

    private lateinit var storage: StorageManager
    private lateinit var bottomNav: BottomNavigationView

    private lateinit var tabDashboard: View
    private lateinit var tabPreview: View
    private lateinit var tabPrinters: View
    private lateinit var tabHistory: View
    private lateinit var tabSettings: View

    private lateinit var tvStatToday: TextView
    private lateinit var tvStatWeek: TextView
    private lateinit var tvStatTotal: TextView
    private lateinit var tvActivePrinter: TextView

    private lateinit var ivPreview: ImageView
    private lateinit var tvFileInfo: TextView
    private lateinit var tvPageIndicator: TextView
    private lateinit var spinnerSeller: Spinner
    private lateinit var spinnerPaper: Spinner
    private lateinit var spinnerLanguage: Spinner
    private lateinit var etCopies: EditText
    private lateinit var etPageRange: EditText
    private lateinit var cbThreshold: CheckBox
    private lateinit var cbAutoRotate: CheckBox
    private lateinit var seekThreshold: SeekBar

    private lateinit var llPrinterList: LinearLayout
    private lateinit var llQueueList: LinearLayout
    private lateinit var llHistoryList: LinearLayout
    private lateinit var etSearchHistory: EditText
    private lateinit var tvLogViewer: TextView
    private lateinit var tvLicenseStatus: TextView

    private var loadedPages: List<Bitmap> = emptyList()
    private var currentPageIdx: Int = 0
    private var currentFileName: String = ""
    private val printQueue = mutableListOf<PrintJobItem>()

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            loadDocumentUri(uri)
            bottomNav.selectedItemId = R.id.nav_preview
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        storage = StorageManager(this)
        AppCompatDelegate.setDefaultNightMode(
            if (storage.isDarkMode) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        bindViews()
        setupSpinners()
        setupListeners()
        requestNeededPermissions()
        refreshAllViews()

        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun bindViews() {
        bottomNav = findViewById(R.id.bottomNav)
        tabDashboard = findViewById(R.id.tabDashboard)
        tabPreview = findViewById(R.id.tabPreview)
        tabPrinters = findViewById(R.id.tabPrinters)
        tabHistory = findViewById(R.id.tabHistory)
        tabSettings = findViewById(R.id.tabSettings)

        tvStatToday = findViewById(R.id.tvStatToday)
        tvStatWeek = findViewById(R.id.tvStatWeek)
        tvStatTotal = findViewById(R.id.tvStatTotal)
        tvActivePrinter = findViewById(R.id.tvActivePrinter)

        ivPreview = findViewById(R.id.ivPreview)
        tvFileInfo = findViewById(R.id.tvFileInfo)
        tvPageIndicator = findViewById(R.id.tvPageIndicator)
        spinnerSeller = findViewById(R.id.spinnerSeller)
        spinnerPaper = findViewById(R.id.spinnerPaper)
        spinnerLanguage = findViewById(R.id.spinnerLanguage)
        etCopies = findViewById(R.id.etCopies)
        etPageRange = findViewById(R.id.etPageRange)
        cbThreshold = findViewById(R.id.cbThreshold)
        cbAutoRotate = findViewById(R.id.cbAutoRotate)
        seekThreshold = findViewById(R.id.seekThreshold)

        llPrinterList = findViewById(R.id.llPrinterList)
        llQueueList = findViewById(R.id.llQueueList)
        llHistoryList = findViewById(R.id.llHistoryList)
        etSearchHistory = findViewById(R.id.etSearchHistory)
        tvLogViewer = findViewById(R.id.tvLogViewer)
        tvLicenseStatus = findViewById(R.id.tvLicenseStatus)
    }

    private fun setupSpinners() {
        spinnerSeller.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item,
            SellerProfile.entries.map { it.label }
        )
        spinnerPaper.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item,
            PaperPreset.entries.map { it.label }
        )
        spinnerLanguage.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item,
            PrinterLanguage.entries.map { it.label }
        )

        spinnerSeller.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                val profile = SellerProfile.entries[pos]
                spinnerPaper.setSelection(profile.defaultPaper.ordinal)
                spinnerLanguage.setSelection(profile.defaultLang.ordinal)
                renderCurrentPreview()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun setupListeners() {
        bottomNav.setOnItemSelectedListener { item ->
            tabDashboard.visibility = if (item.itemId == R.id.nav_dashboard) View.VISIBLE else View.GONE
            tabPreview.visibility = if (item.itemId == R.id.nav_preview) View.VISIBLE else View.GONE
            tabPrinters.visibility = if (item.itemId == R.id.nav_printers) View.VISIBLE else View.GONE
            tabHistory.visibility = if (item.itemId == R.id.nav_history) View.VISIBLE else View.GONE
            tabSettings.visibility = if (item.itemId == R.id.nav_settings) View.VISIBLE else View.GONE
            refreshAllViews()
            true
        }

        val pickAction = {
            filePickerLauncher.launch(arrayOf("application/pdf", "image/*", "text/plain"))
        }
        findViewById<Button>(R.id.btnQuickPickFile).setOnClickListener { pickAction() }
        findViewById<Button>(R.id.btnPickFile).setOnClickListener { pickAction() }
        findViewById<Button>(R.id.btnQuickTestPrint).setOnClickListener { runTestPrint() }

        findViewById<Button>(R.id.btnPrevPage).setOnClickListener {
            if (currentPageIdx > 0) {
                currentPageIdx--
                renderCurrentPreview()
            }
        }
        findViewById<Button>(R.id.btnNextPage).setOnClickListener {
            if (currentPageIdx < loadedPages.size - 1) {
                currentPageIdx++
                renderCurrentPreview()
            }
        }

        cbThreshold.setOnCheckedChangeListener { _, _ -> renderCurrentPreview() }
        cbAutoRotate.setOnCheckedChangeListener { _, _ -> renderCurrentPreview() }
        seekThreshold.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {}
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) { renderCurrentPreview() }
        })

        findViewById<Button>(R.id.btnPrintNow).setOnClickListener { confirmAndPrint() }
        findViewById<Button>(R.id.btnScanBt).setOnClickListener { showBluetoothPickerDialog() }
        findViewById<Button>(R.id.btnAddWifi).setOnClickListener { showAddWifiDialog() }
        findViewById<Button>(R.id.btnScanUsb).setOnClickListener { scanUsbPrinters() }

        etSearchHistory.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { refreshHistoryList() }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        findViewById<Button>(R.id.btnExportCsv).setOnClickListener {
            val csv = storage.exportHistoryCsv()
            copyToClipboard("Riwayat CSV", csv)
            Toast.makeText(this, "CSV disalin ke clipboard!", Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btnClearHistory).setOnClickListener {
            storage.clearHistory()
            refreshAllViews()
        }

        val switchDark = findViewById<SwitchMaterial>(R.id.switchDarkMode)
        switchDark.isChecked = storage.isDarkMode
        switchDark.setOnCheckedChangeListener { _, isChecked ->
            storage.isDarkMode = isChecked
            AppCompatDelegate.setDefaultNightMode(
                if (isChecked) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
        }

        val switchDup = findViewById<SwitchMaterial>(R.id.switchDuplicateGuard)
        switchDup.isChecked = storage.isDuplicateGuardEnabled
        switchDup.setOnCheckedChangeListener { _, isChecked ->
            storage.isDuplicateGuardEnabled = isChecked
        }

        findViewById<Button>(R.id.btnActivateLicense).setOnClickListener {
            showLicenseDialog()
        }
        findViewById<Button>(R.id.btnExportBackup).setOnClickListener {
            copyToClipboard("Backup SRF PRINT PRO", storage.exportBackupJson())
            Toast.makeText(this, "Konfigurasi JSON disalin ke clipboard!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (uri != null) {
                    loadDocumentUri(uri)
                    bottomNav.selectedItemId = R.id.nav_preview
                }
            }
            Intent.ACTION_VIEW -> {
                intent.data?.let {
                    loadDocumentUri(it)
                    bottomNav.selectedItemId = R.id.nav_preview
                }
            }
        }
    }

    private fun loadDocumentUri(uri: Uri) {
        currentFileName = getFileName(uri)
        tvFileInfo.text = "Memuat: $currentFileName..."
        Thread {
            try {
                val pages = ImageProcessor.loadPagesFromUri(this, uri)
                runOnUiThread {
                    loadedPages = pages
                    currentPageIdx = 0
                    tvFileInfo.text = "$currentFileName (${pages.size} halaman)"
                    renderCurrentPreview()
                    storage.addLog("Dokumen dimuat: $currentFileName (${pages.size} hal)")
                }
            } catch (e: Exception) {
                runOnUiThread {
                    tvFileInfo.text = "Gagal memuat: ${e.message}"
                    storage.addLog("Error load file: ${e.message}")
                }
            }
        }.start()
    }

    private fun renderCurrentPreview() {
        if (loadedPages.isEmpty()) {
            tvPageIndicator.text = "0 / 0"
            return
        }
        val paper = PaperPreset.entries[spinnerPaper.selectedItemPosition]
        val processed = ImageProcessor.processForPrinter(
            source = loadedPages[currentPageIdx],
            targetWidth = paper.dotWidth,
            autoRotate = cbAutoRotate.isChecked,
            applyThreshold = cbThreshold.isChecked,
            thresholdValue = seekThreshold.progress.coerceIn(40, 220)
        )
        ivPreview.setImageBitmap(processed)
        tvPageIndicator.text = "${currentPageIdx + 1} / ${loadedPages.size}"
    }

    private fun confirmAndPrint() {
        val printer = storage.getPrimaryPrinter()
        if (printer == null) {
            Toast.makeText(this, "Tambahkan printer dulu di tab Printer!", Toast.LENGTH_LONG).show()
            bottomNav.selectedItemId = R.id.nav_printers
            return
        }
        if (loadedPages.isEmpty()) {
            Toast.makeText(this, "Pilih dokumen terlebih dahulu", Toast.LENGTH_SHORT).show()
            return
        }

        if (storage.isDuplicateGuardEnabled) {
            val dup = storage.findDuplicate(currentFileName)
            if (dup != null) {
                val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                AlertDialog.Builder(this)
                    .setTitle("Peringatan Duplicate Guard")
                    .setMessage("Dokumen '$currentFileName' sudah pernah dicetak pada ${sdf.format(Date(dup.timestamp))}. Tetap cetak ulang?")
                    .setPositiveButton("Cetak Ulang") { _, _ -> executePrintJob(printer) }
                    .setNegativeButton("Batal", null)
                    .show()
                return
            }
        }
        executePrintJob(printer)
    }

    private fun executePrintJob(printer: PrinterDevice) {
        val paper = PaperPreset.entries[spinnerPaper.selectedItemPosition]
        val lang = PrinterLanguage.entries[spinnerLanguage.selectedItemPosition]
        val copies = etCopies.text.toString().toIntOrNull()?.coerceIn(1, 50) ?: 1
        val indices = parsePageRange(etPageRange.text.toString(), loadedPages.size)

        val job = PrintJobItem(
            id = UUID.randomUUID().toString(),
            fileName = currentFileName,
            pageCount = indices.size,
            printerName = printer.name,
            status = JobStatus.PRINTING
        )
        printQueue.add(0, job)
        Toast.makeText(this, "Mengirim ${indices.size} halaman ke ${printer.name}...", Toast.LENGTH_SHORT).show()

        Thread {
            try {
                for (idx in indices) {
                    val processed = ImageProcessor.processForPrinter(
                        source = loadedPages[idx],
                        targetWidth = paper.dotWidth,
                        autoRotate = cbAutoRotate.isChecked,
                        applyThreshold = cbThreshold.isChecked,
                        thresholdValue = seekThreshold.progress.coerceIn(40, 220)
                    )
                    val payload = PrinterEngine.buildPrintPayload(processed, lang, paper, copies)
                    PrinterConnectionManager.sendPayload(this, printer, payload)
                }
                job.status = JobStatus.SUCCESS
                storage.addHistory(PrintHistoryItem(System.currentTimeMillis(), currentFileName, indices.size, printer.name, true))
                storage.addLog("Sukses cetak $currentFileName ke ${printer.name}")
                runOnUiThread {
                    Toast.makeText(this, "Cetak Selesai!", Toast.LENGTH_SHORT).show()
                    refreshAllViews()
                }
            } catch (e: Exception) {
                job.status = JobStatus.FAILED
                storage.addHistory(PrintHistoryItem(System.currentTimeMillis(), currentFileName, indices.size, printer.name, false))
                storage.addLog("Gagal cetak: ${e.message}")
                runOnUiThread {
                    Toast.makeText(this, "Gagal cetak: ${e.message}", Toast.LENGTH_LONG).show()
                    refreshAllViews()
                }
            }
        }.start()
    }

    private fun runTestPrint() {
        val printer = storage.getPrimaryPrinter()
        if (printer == null) {
            Toast.makeText(this, "Belum ada printer utama. Tambahkan di tab Printer.", Toast.LENGTH_SHORT).show()
            bottomNav.selectedItemId = R.id.nav_printers
            return
        }
        val testBmp = Bitmap.createBitmap(384, 120, Bitmap.Config.ARGB_8888)
        testBmp.eraseColor(Color.WHITE)
        val canvas = android.graphics.Canvas(testBmp)
        val paint = android.graphics.Paint().apply { color = Color.BLACK; textSize = 26f; isFakeBoldText = true }
        canvas.drawText("SRF PRINT PRO - TES OK", 20f, 50f, paint)
        canvas.drawText("Printer: ${printer.name}", 20f, 90f, paint)

        Thread {
            try {
                val payload = PrinterEngine.buildPrintPayload(testBmp, printer.language, PaperPreset.PAPER_58MM, 1)
                PrinterConnectionManager.sendPayload(this, printer, payload)
                runOnUiThread { Toast.makeText(this, "Tes cetak berhasil!", Toast.LENGTH_SHORT).show() }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Tes gagal: ${e.message}", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    @SuppressLint("MissingPermission")
    private fun showBluetoothPickerDialog() {
        val manager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        val adapter = manager.adapter
        if (adapter == null || !adapter.isEnabled) {
            Toast.makeText(this, "Aktifkan Bluetooth dulu", Toast.LENGTH_SHORT).show()
            return
        }
        val bonded = adapter.bondedDevices.toList()
        if (bonded.isEmpty()) {
            Toast.makeText(this, "Belum ada printer di-pair di Pengaturan HP", Toast.LENGTH_LONG).show()
            return
        }
        val names = bonded.map { "${it.name ?: "Printer"} (${it.address})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Pilih Printer Bluetooth")
            .setItems(names) { _, which ->
                val d = bonded[which]
                val list = storage.getPrinters().map { it.copy(isPrimary = false) }.toMutableList()
                list.add(PrinterDevice(UUID.randomUUID().toString(), d.name ?: "BT Printer", d.address, ConnectionType.BLUETOOTH_CLASSIC, PrinterLanguage.ESC_POS, true))
                storage.savePrinters(list)
                refreshAllViews()
            }
            .show()
    }

    private fun showAddWifiDialog() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 20, 40, 10) }
        val etName = EditText(this).apply { hint = "Nama Printer (misal: Gudang LAN)" }
        val etIp = EditText(this).apply { hint = "IP:Port (misal: 192.168.1.100:9100)" }
        layout.addView(etName)
        layout.addView(etIp)

        AlertDialog.Builder(this)
            .setTitle("Tambah Printer Wi-Fi / LAN")
            .setView(layout)
            .setPositiveButton("Simpan") { _, _ ->
                val ip = etIp.text.toString().trim()
                if (ip.isNotEmpty()) {
                    val list = storage.getPrinters().map { it.copy(isPrimary = false) }.toMutableList()
                    list.add(PrinterDevice(UUID.randomUUID().toString(), etName.text.toString().ifBlank { "Wi-Fi Printer" }, ip, ConnectionType.WIFI_LAN, PrinterLanguage.ESC_POS, true))
                    storage.savePrinters(list)
                    refreshAllViews()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun scanUsbPrinters() {
        val usbManager = getSystemService(USB_SERVICE) as UsbManager
        val devices = usbManager.deviceList.values.toList()
        if (devices.isEmpty()) {
            Toast.makeText(this, "Tidak ada printer USB OTG terdeteksi", Toast.LENGTH_SHORT).show()
            return
        }
        val names = devices.map { "${it.productName ?: "USB Printer"} (${it.deviceName})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Pilih Printer USB OTG")
            .setItems(names) { _, which ->
                val d = devices[which]
                val list = storage.getPrinters().map { it.copy(isPrimary = false) }.toMutableList()
                list.add(PrinterDevice(UUID.randomUUID().toString(), d.productName ?: "USB Printer", d.deviceName, ConnectionType.USB_OTG, PrinterLanguage.TSPL, true))
                storage.savePrinters(list)
                refreshAllViews()
            }
            .show()
    }

    private fun showLicenseDialog() {
        val etKey = EditText(this).apply { hint = "Masukkan kode lisensi (cth: SRF-PRO-2026)" }
        AlertDialog.Builder(this)
            .setTitle("Aktivasi Lisensi Premium")
            .setView(etKey)
            .setPositiveButton("Aktifkan") { _, _ ->
                if (etKey.text.toString().trim().startsWith("SRF-PRO")) {
                    storage.isPremiumActive = true
                    Toast.makeText(this, "Lisensi Premium Aktif!", Toast.LENGTH_SHORT).show()
                    refreshAllViews()
                } else {
                    Toast.makeText(this, "Kode tidak valid", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun refreshAllViews() {
        val (today, week, total) = storage.getStats()
        tvStatToday.text = today.toString()
        tvStatWeek.text = week.toString()
        tvStatTotal.text = total.toString()

        val primary = storage.getPrimaryPrinter()
        tvActivePrinter.text = if (primary != null) "${primary.name} (${primary.connectionType.name} - ${primary.address})" else "Belum ada printer dipilih"

        llPrinterList.removeAllViews()
        val printers = storage.getPrinters()
        printers.forEachIndexed { idx, p ->
            val tv = TextView(this).apply {
                text = "${if (p.isPrimary) "[UTAMA] " else ""}${p.name}\n${p.connectionType.name} - ${p.address}"
                setPadding(24, 20, 24, 20)
                setOnClickListener {
                    val updated = printers.mapIndexed { i, item -> item.copy(isPrimary = i == idx) }
                    storage.savePrinters(updated)
                    refreshAllViews()
                }
            }
            llPrinterList.addView(tv)
        }

        llQueueList.removeAllViews()
        if (printQueue.isEmpty()) {
            llQueueList.addView(TextView(this).apply { text = "Tidak ada antrean aktif." })
        } else {
            printQueue.forEach { j ->
                llQueueList.addView(TextView(this).apply {
                    text = "[${j.status.name}] ${j.fileName} (${j.pageCount} hal) -> ${j.printerName}"
                    setPadding(0, 6, 0, 6)
                })
            }
        }

        refreshHistoryList()
        tvLogViewer.text = storage.getLogs()
        tvLicenseStatus.text = if (storage.isPremiumActive) "Status Lisensi: PREMIUM AKTIF" else "Status Lisensi: Free Edition"
    }

    private fun refreshHistoryList() {
        llHistoryList.removeAllViews()
        val query = etSearchHistory.text.toString().lowercase()
        val sdf = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
        val items = storage.getHistory().filter {
            query.isBlank() || it.fileName.lowercase().contains(query) || sdf.format(Date(it.timestamp)).contains(query)
        }
        if (items.isEmpty()) {
            llHistoryList.addView(TextView(this).apply { text = "Belum ada riwayat cetak." })
        } else {
            items.take(30).forEach { h ->
                llHistoryList.addView(TextView(this).apply {
                    val st = if (h.success) "OK" else "GAGAL"
                    text = "[$st] ${sdf.format(Date(h.timestamp))} - ${h.fileName} (${h.pageCount} hal)"
                    setPadding(0, 8, 0, 8)
                })
            }
        }
    }

    private fun parsePageRange(range: String, maxPages: Int): List<Int> {
        val clean = range.trim().lowercase()
        if (clean.isEmpty() || clean == "all") return (0 until maxPages).toList()
        val parts = clean.split("-")
        return if (parts.size == 2) {
            val start = (parts[0].toIntOrNull() ?: 1).coerceIn(1, maxPages) - 1
            val end = (parts[1].toIntOrNull() ?: maxPages).coerceIn(1, maxPages) - 1
            (start..end).toList()
        } else {
            val single = (clean.toIntOrNull() ?: 1).coerceIn(1, maxPages) - 1
            listOf(single)
        }
    }

    private fun getFileName(uri: Uri): String {
        var name = "Dokumen"
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && idx >= 0) name = cursor.getString(idx)
        }
        return name
    }

    private fun copyToClipboard(label: String, text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun requestNeededPermissions() {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms.add(Manifest.permission.BLUETOOTH_CONNECT)
            perms.add(Manifest.permission.BLUETOOTH_SCAN)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.READ_MEDIA_IMAGES)
        }
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
    }
}
