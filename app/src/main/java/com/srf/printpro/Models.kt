package com.srf.printpro

enum class ConnectionType {
    BLUETOOTH_CLASSIC,
    WIFI_LAN,
    USB_OTG
}

enum class PrinterLanguage(val label: String) {
    ESC_POS("ESC/POS (Thermal Receipt)"),
    TSPL("TSPL (Label 100x150 / Xprinter)"),
    ZPL("ZPL (Zebra Label)"),
    CPCL("CPCL (Mobile Label)")
}

enum class PaperPreset(val label: String, val widthMm: Int, val heightMm: Int, val dotWidth: Int) {
    PAPER_58MM("58 mm (Struk Kasir)", 58, 0, 384),
    PAPER_80MM("80 mm (Struk Lebar)", 80, 0, 576),
    LABEL_100X100("100 x 100 mm (Label)", 100, 100, 800),
    LABEL_100X150("100 x 150 mm (Resi A6)", 100, 150, 800)
}

enum class SellerProfile(val label: String, val defaultPaper: PaperPreset, val defaultLang: PrinterLanguage) {
    GENERAL("Umum / Custom", PaperPreset.PAPER_58MM, PrinterLanguage.ESC_POS),
    SHOPEE("Shopee (Resi A6)", PaperPreset.LABEL_100X150, PrinterLanguage.TSPL),
    TIKTOK("TikTok Shop (Resi A6)", PaperPreset.LABEL_100X150, PrinterLanguage.TSPL),
    TOKOPEDIA("Tokopedia (Resi/Struk)", PaperPreset.LABEL_100X150, PrinterLanguage.TSPL),
    LAZADA("Lazada (Resi A6)", PaperPreset.LABEL_100X150, PrinterLanguage.TSPL)
}

data class PrinterDevice(
    val id: String,
    val name: String,
    val address: String, // MAC address, IP:Port, or USB device name
    val connectionType: ConnectionType,
    val language: PrinterLanguage = PrinterLanguage.ESC_POS,
    val isPrimary: Boolean = false
)

enum class JobStatus {
    PENDING, PRINTING, SUCCESS, FAILED
}

data class PrintJobItem(
    val id: String,
    val fileName: String,
    val pageCount: Int,
    val printerName: String,
    var status: JobStatus
)

data class PrintHistoryItem(
    val timestamp: Long,
    val fileName: String,
    val pageCount: Int,
    val printerName: String,
    val success: Boolean
)
