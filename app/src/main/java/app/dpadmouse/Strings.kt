package app.dpadmouse

/**
 * All user-facing text for the main UI, in English and Vietnamese.
 * Set [lang] once (from [Prefs.language]) before building the UI; every
 * property below reflects the current value of [lang].
 */
object Strings {
    class Language(val code: String, val name: String)

    /** Selectable UI languages (each name is shown in its own language). */
    val languages = listOf(
        Language("en", "English"),
        Language("vi", "Tiếng Việt")
    )

    /** Language code, one of [languages]. */
    var lang: String = "en"

    private fun t(en: String, vi: String): String = if (lang == "vi") vi else en

    val appTitle get() = "Dpad Mouse"

    // --- Language selection
    val languageRowName get() = t("Language", "Ngôn ngữ")
    val languageButtonLabel get() = t("Language: ", "Ngôn ngữ: ") + (languages.firstOrNull { it.code == lang }?.name ?: "")

    // --- Common buttons
    val okBtn get() = t("OK", "OK")
    val cancelBtn get() = t("Cancel", "Huỷ")

    // --- Home
    val masterDescDefault get() = t("Turning on connects automatically", "Bật sẽ tự kết nối")
    fun sectionReady(ok: Int, total: Int) = t("Ready check  $ok/$total", "Kiểm tra sẵn sàng  $ok/$total")
    val sectionAdvanced get() = t("Advanced", "Nâng cao")
    val connectionRowName get() = t("Connection", "Kết nối")
    val connectionAdbAuto get() = t("ADB, automatic", "ADB, tự động")
    fun connectionAdbManual(host: String, port: Int, tls: Boolean) =
        "ADB $host:$port (" + (if (tls) "TLS" else "TCP") + ")"
    val connectionShizuku get() = "Shizuku"
    val modeAccessibilityDesc get() = t("Blocks the mouse keys through the accessibility service", "Chặn phím chuột bằng dịch vụ trợ năng")
    val modeGrabDesc get() = t("No accessibility service, only the mouse keys are blocked", "Không dùng dịch vụ trợ năng, chỉ chặn phím chuột")

    // --- Ready check
    val checkShell get() = t("Shell access", "Quyền shell")
    fun checkShellOk(label: String) = t("Connected via $label", "Đã kết nối qua $label")
    val checkKeys get() = t("Key capture", "Bắt phím")
    val a11yReady get() = t("Ready, starts with mouse mode", "Sẵn sàng, chạy cùng chế độ chuột")
    val a11yNeedsGrant get() = t("Connect once to allow auto-enable", "Kết nối một lần để cho phép tự bật")
    val checkBackground get() = t("Run in background", "Chạy nền")
    val backgroundOk get() = t("Allowed", "Đã cho phép")
    val backgroundNo get() = t("Not allowed, select to fix", "Chưa cho phép, chọn để sửa")
    val checkToggle get() = t("On/off key", "Phím bật/tắt")
    val toggleNotSet get() = t("Not set, select to map", "Chưa gán, chọn để gán")

    // --- Setup
    val setupTitle get() = t("Setup", "Thiết lập")
    val methodAdb get() = "ADB"
    val methodAdbDesc get() = t("Auto detect, pairing code or manual", "Tự dò, nhập mã ghép đôi hoặc nhập tay")
    val methodShizuku get() = "Shizuku"
    val methodShizukuDesc get() = t("Only needs Shizuku permission", "Chỉ cần cấp quyền Shizuku")
    val adbDetecting get() = t("Detecting local ADB…", "Đang dò ADB cục bộ…")
    val adbAllow get() = t("Allow USB debugging on the screen", "Hãy cho phép gỡ lỗi USB trên màn hình")
    val adbNotFound get() = t("Local ADB not found", "Không tìm thấy ADB cục bộ")
    val adbConnected get() = t("Connected", "Đã kết nối")
    val pairingRequired get() = t("Pairing required", "Cần ghép đôi")
    val sectionPair get() = t("Pair with code", "Ghép đôi bằng mã")
    val pairCodeRow get() = t("Pairing code", "Mã ghép đôi")
    val pairCodeDesc get() = t("6 digits from Wireless debugging", "6 số trong Gỡ lỗi không dây")
    val pairPortRow get() = t("Pairing port", "Cổng ghép đôi")
    val pairPortAuto get() = t("Detected automatically", "Tự phát hiện")
    val pairPortManual get() = t("Select to enter", "Chọn để nhập")
    val pairBtn get() = t("Pair", "Ghép đôi")
    val pairingBusy get() = t("Pairing…", "Đang ghép đôi…")
    val pairInputError get() = t("Enter the 6-digit code and the port", "Nhập mã 6 số và cổng")
    val pairReaderRow get() = t("Read code automatically (experimental)", "Tự đọc mã (thử nghiệm)")
    val pairReaderDesc get() = t("Turn on the accessibility service, then open the pairing dialog", "Bật dịch vụ trợ năng rồi mở hộp thoại ghép đôi")
    val pairReaderNoSettings get() = t("Cannot open accessibility settings", "Không mở được cài đặt trợ năng")
    val pairedToast get() = t("Paired", "Đã ghép đôi")
    fun pairFailedToast(msg: String) = t("Pairing failed: $msg", "Ghép đôi lỗi: $msg")
    val sectionManual get() = t("Manual", "Thủ công")
    val autoRowName get() = t("Auto detect", "Tự dò")
    val autoRowDesc get() = t("Finds local ADB and asks for permission", "Tự tìm ADB cục bộ và xin quyền")
    val protocolRowName get() = t("Protocol", "Giao thức")
    val protocolRowDesc get() = t("TCP: adb tcpip. TLS: Wireless debugging", "TCP: adb tcpip. TLS: Gỡ lỗi không dây")
    val addressRowDesc get() = t("Default 127.0.0.1", "Mặc định 127.0.0.1")
    val portRowDesc get() = t("Default 5555", "Mặc định 5555")
    val shizukuMissing get() = t("Shizuku is not installed", "Chưa cài Shizuku")
    val shizukuStopped get() = t("Shizuku is not running", "Shizuku chưa chạy")
    val shizukuAsk get() = t("Waiting for permission", "Đang chờ cấp quyền")
    val shizukuDenied get() = t("Permission denied. Allow it in Shizuku", "Quyền bị từ chối. Hãy cho phép trong Shizuku")
    val shizukuNotReady get() = t("Shizuku is not ready", "Shizuku chưa sẵn sàng")
    val openShizuku get() = t("Open Shizuku", "Mở Shizuku")
    val grantPermission get() = t("Grant permission", "Cấp quyền")

    // --- Virtual mouse section
    val mouseModeRow get() = t("Mouse mode", "Chế độ chuột")
    val subtitleOn get() = t("Mouse mode is ON", "Chế độ chuột đang BẬT")
    val subtitleOff get() = t("Cursor moves with controller keys", "Con trỏ chuột bằng phím điều khiển")

    // --- Local ADB section
    val statusRowName get() = t("Status", "Trạng thái")
    val addressRowName get() = t("Address", "Địa chỉ")
    val portRowName get() = t("Port", "Cổng")
    val invalidPortToast get() = t("Port must be 1-65535", "Cổng phải từ 1-65535")

    // --- Control section
    val sensitivityRowName get() = t("Sensitivity", "Độ nhạy")
    val accelerationRowName get() = t("Acceleration", "Gia tốc")
    val scrollSpeedRowName get() = t("Scroll speed", "Tốc độ cuộn")
    fun sliderDesc(v: Int) = t("$v / 100  -  press Left / Right to adjust", "$v / 100  -  bấm Trái / Phải để chỉnh")
    val mapKeysRowName get() = t("Map keys", "Gán phím")

    // --- Accessibility section
    val mouseOnNotification get() = t("Mouse mode is on", "Chế độ chuột đang bật")
    val grabRunning get() = t("Helper running", "Helper đang chạy")

    // --- Debug section
    val sectionDebug get() = t("Debug", "Gỡ lỗi")
    fun storageRowName(dir: String) = t("Write access $dir", "Quyền ghi $dir")
    val nudgeRightRowName get() = t("Nudge cursor right", "Nhích chuột sang phải")
    val nudgeRightRowDesc get() = t("Try sending an HID report, no accessibility needed", "Thử gửi report HID, không cần trợ năng")
    val nudgeDownRowName get() = t("Nudge cursor down", "Nhích chuột xuống")
    val nudgeDownRowDesc get() = t("Test the vertical axis", "Thử trục dọc")
    val testClickRowName get() = t("Test click", "Click thử")
    val testClickRowDesc get() = t("Left button press and release", "Nút trái nhấn rồi nhả")
    val diagnoseRowName get() = t("Diagnose environment", "Chẩn đoán môi trường")
    val diagnoseRowDesc get() = t("uid, Android version, hid command", "uid, phiên bản Android, lệnh hid")
    val openLogRowName get() = t("Open log", "Mở log")
    val openLogRowDesc get() = t("View, copy or save the debug log", "Xem, sao chép hoặc lưu log gỡ lỗi")

    // --- Toasts / status
    val connectingToast get() = t("Connecting to shell…", "Đang kết nối shell…")
    val mouseOnToast get() = t("Mouse: ON", "Chuột: BẬT")
    val mouseOffToast get() = t("Mouse: OFF", "Chuột: TẮT")
    fun connectErrorToast(msg: String) = t("Error: $msg", "Lỗi: $msg")
    fun lostConnectionToast(label: String) = t("Lost connection to $label", "Mất kết nối tới $label")
    fun writeErrorToast(msg: String) = t("Write error: $msg", "Lỗi ghi: $msg")
    fun a11yFailedToast(msg: String) = t("Accessibility: $msg", "Trợ năng: $msg")
    val notConnectedToast get() = t("Not connected", "Chưa kết nối")
    val masterDescOn get() = t("On: arrows move, OK clicks", "Đang bật: mũi tên di chuyển, OK để click")
    val masterDescConnecting get() = t("Connecting…", "Đang kết nối…")
    val statusDisconnected get() = t("Not connected", "Chưa kết nối")
    val statusConnecting get() = t("Connecting…", "Đang kết nối…")
    val a11yRunning get() = t("Running", "Đang chạy")
    val updateTitle get() = t("Update available", "Có bản cập nhật")
    fun updateMessage(v: String) = t("Version $v is ready to install", "Đã có phiên bản $v để cài đặt")
    val updateBtn get() = t("Update", "Cập nhật")
    val updateDownloading get() = t("Downloading update…", "Đang tải bản cập nhật…")
    fun updateFailed(msg: String) = t("Update failed: $msg", "Cập nhật lỗi: $msg")
    val mapKeyFirst get() = t("Map a key first to choose the remote", "Hãy gán một phím trước để chọn điều khiển")
    fun grabFailed(msg: String) = t("EVIOCGRAB: $msg", "EVIOCGRAB: $msg")
    fun keyProtectedToast(k: String) = t("$k is protected and cannot be used", "$k được bảo vệ, không thể dùng")
    val whitelistRowName get() = t("Protected keys", "Phím được bảo vệ")
    fun whitelistDesc(n: Int) = t("Never blocked. Custom keys: $n", "Không bao giờ bị chặn. Phím thêm: $n")
    val whitelistAddBtn get() = t("Add key", "Thêm phím")
    val closeBtn get() = t("Close", "Đóng")
    val modeRowName get() = t("Operating mode", "Chế độ hoạt động")
    val modeAccessibility get() = t("Accessibility service", "Dịch vụ trợ năng")
    val modeGrab get() = "EVIOCGRAB"
    val skipBtn get() = t("Skip", "Bỏ qua")
    val grabNotRunning get() = t("EVIOCGRAB is not running. Turn mouse mode on to start it", "EVIOCGRAB chưa chạy. Bật chế độ chuột để khởi động")
    val a11yEnablingToast get() = t("Enabling accessibility service…", "Đang bật dịch vụ trợ năng…")
    val storageGranted get() = t("Granted", "Đã cấp")
    val storageNotGranted get() = t("Not granted, select to request", "Chưa cấp, chọn để xin quyền")
    val diagnosePrefix get() = t("Diagnosis:\n", "Chẩn đoán:\n")
    val diagnoseErrorPrefix get() = t("ERROR: ", "LỖI: ")

    // --- Map keys page
    val mapKeysTitle get() = t("Map keys", "Gán phím")
    val toggleCannotBeOk get() = t("OK cannot be the on/off key", "Không thể dùng OK làm phím bật/tắt")
    fun keyUsedByToggle(key: String) = t("$key is the on/off key", "$key đang là phím bật/tắt")
    val holdRowName get() = t("Hold to toggle", "Giữ để bật/tắt")
    val holdRowDesc get() = t("A short press of the on/off key works as usual", "Bấm ngắn phím bật/tắt vẫn dùng như thường")
    val backLabel get() = t("Back", "Quay lại")
    val saveLabel get() = t("Save log", "Lưu nhật ký")
    val copyLabel get() = t("Copy log", "Sao chép nhật ký")
    val clearLabel get() = t("Clear log", "Xoá nhật ký")
    val tabHome get() = t("Home", "Trang chính")
    val tabKeys get() = t("Keys", "Gán phím")
    val tabSettings get() = t("Settings", "Cài đặt")
    val sectionCursor get() = t("Cursor", "Con trỏ")
    val sectionMouseKeys get() = t("Mouse", "Chuột")
    val sectionSystemKeys get() = t("System", "Hệ thống")
    val sectionApp get() = t("App", "Ứng dụng")
    val slotToggleTitle get() = t("Mouse on/off", "Bật / tắt chuột")
    val slotToggleDesc get() = t("Always captured, even while the mouse is off", "Luôn được bắt, kể cả khi chuột đang tắt")
    val slotLeftClickTitle get() = t("Left click", "Click trái")
    val slotLeftClickDesc get() = t("Hold to drag", "Giữ để kéo thả")
    val slotRightClickTitle get() = t("Right click", "Click phải")
    val slotRightClickDesc get() = t("Leave unset: the Back key still works normally", "Để trống: phím Back vẫn hoạt động bình thường")
    val slotMiddleClickTitle get() = t("Middle click", "Click giữa")
    val slotMiddleClickDesc get() = t("Unset by default", "Mặc định để trống")
    val slotScrollUpTitle get() = t("Scroll up", "Cuộn lên")
    val slotScrollUpDesc get() = t("Hold to scroll continuously", "Giữ để cuộn liên tục")
    val slotScrollDownTitle get() = t("Scroll down", "Cuộn xuống")
    val slotScrollDownDesc get() = t("Hold to scroll continuously", "Giữ để cuộn liên tục")
    val slotScrollLeftTitle get() = t("Scroll left", "Cuộn trái")
    val slotScrollLeftDesc get() = t("Horizontal scroll. Unset by default", "Cuộn ngang. Mặc định để trống")
    val slotScrollRightTitle get() = t("Scroll right", "Cuộn phải")
    val slotBackTitle get() = t("Back", "Quay lại")
    val slotBackDesc get() = t("Sends Back while mouse mode is on", "Gửi phím Back khi chế độ chuột bật")
    val slotHomeTitle get() = t("Home", "Màn hình chính")
    val slotHomeDesc get() = t("Sends Home while mouse mode is on", "Gửi phím Home khi chế độ chuột bật")
    val slotRecentsTitle get() = t("Recent apps", "Ứng dụng gần đây")
    val slotRecentsDesc get() = t("Opens the app switcher", "Mở danh sách ứng dụng")
    val slotVolumeUpTitle get() = t("Volume up", "Tăng âm lượng")
    val slotVolumeUpDesc get() = t("One step per press", "Mỗi lần bấm một mức")
    val slotVolumeDownTitle get() = t("Volume down", "Giảm âm lượng")
    val slotVolumeDownDesc get() = t("One step per press", "Mỗi lần bấm một mức")
    val slotScreenshotTitle get() = t("Screenshot", "Chụp màn hình")
    val slotScreenshotDesc get() = t("Takes a screenshot", "Chụp ảnh màn hình")
    val slotDragLockTitle get() = t("Drag lock", "Khoá kéo")
    val slotDragLockDesc get() = t("Press to hold the left button, press again to release", "Bấm để giữ chuột trái, bấm lại để thả")
    val autoUpdateRowName get() = t("Check for updates on start", "Kiểm tra cập nhật khi mở app")
    val autoUpdateRowDesc get() = t("Off: never checks and never shows updates", "Tắt: không kiểm tra và không hiện cập nhật")
    val slotPrecisionTitle get() = t("Slow cursor", "Con trỏ chậm")
    val slotPrecisionDesc get() = t("Press for small targets, press again for normal speed", "Bấm để chọn mục nhỏ, bấm lại để về tốc độ thường")
    val slotScrollRightDesc get() = t("Horizontal scroll. Unset by default", "Cuộn ngang. Mặc định để trống")
    val resetDefaultsBtn get() = t("Restore defaults", "Khôi phục mặc định")
    fun keyClearedToast(title: String) = t("$title: key cleared", "$title: đã xoá phím")

    // --- Learn key dialog
    val learnMessage get() = t(
        "Press the key you want to use on the controller.\nPress Back to cancel.",
        "Bấm phím muốn dùng trên điều khiển.\nBấm Back để huỷ."
    )
    val dontUseKeyBtn get() = t("Don't use a key", "Không dùng phím này")
    val notUsedKeyName get() = t("Not used", "Không dùng")

    // --- Log page (debug)
    val logTitle get() = t("Log", "Log")
    val logSavedPrefix get() = t("Log saved: ", "Đã ghi log: ")
    val logCopiedToast get() = t("Log copied", "Đã sao chép log")
}
