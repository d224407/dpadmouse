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

    // --- Common buttons
    val cancelBtn get() = t("Cancel", "Huỷ")

    // --- Virtual mouse section
    val mouseModeRow get() = t("Mouse mode", "Chế độ chuột")

    // --- Local ADB section
    val statusRowName get() = t("Status", "Trạng thái")
    val disconnectBtn get() = t("Disconnect", "Ngắt kết nối")

    // --- Control section
    val sectionControl get() = t("Control", "Điều khiển")
    val sensitivityRowName get() = t("Sensitivity", "Độ nhạy")
    val mapKeysRowName get() = t("Map keys", "Gán phím")

    // --- Accessibility section
    val mouseOnNotification get() = t("Mouse mode is on", "Chế độ chuột đang bật")
    val sectionDiagnostic get() = t("Diagnostic", "Chẩn đoán")
    val a11yNotUsed get() = t("Not used (EVIOCGRAB mode)", "Không dùng (chế độ EVIOCGRAB)")
    val a11yServiceRowName get() = t("Accessibility service", "Dịch vụ trợ năng")

    // --- Debug section
    val sectionDebug get() = t("Debug", "Gỡ lỗi")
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
    val masterDescOn get() = t("On: arrows move, OK clicks", "Đang bật: mũi tên di chuyển, OK để click")
    val masterDescConnectedOff get() = t("Virtual mouse created, turning off", "Đã tạo chuột ảo, đang tắt")
    val masterDescConnecting get() = t("Connecting…", "Đang kết nối…")
    val masterDescDefault get() = t("Turning on connects ADB automatically", "Bật sẽ tự kết nối ADB")
    val statusDisconnected get() = t("Not connected", "Chưa kết nối")
    val statusConnecting get() = t("Connecting…", "Đang kết nối…")
    val statusConnected get() = t("Connected, virtual mouse active", "Đã kết nối, chuột ảo đang hoạt động")
    fun errorSuffix(msg: String) = t("\nError: $msg", "\nLỗi: $msg")
    val a11yRunning get() = t("Running", "Đang chạy")
    val a11yNotEnabled get() = t(
        "Not running. Turned on automatically with mouse mode; select to retry now",
        "Chưa chạy. Tự bật cùng chế độ chuột; chọn để thử lại ngay"
    )
    val updateTitle get() = t("Update available", "Có bản cập nhật")
    fun updateMessage(v: String) = t("Version $v is ready to install", "Đã có phiên bản $v để cài đặt")
    val updateDownloading get() = t("Downloading update…", "Đang tải bản cập nhật…")
    fun updateFailed(msg: String) = t("Update failed: $msg", "Cập nhật lỗi: $msg")
    val mapKeyFirst get() = t("Map a key first to choose the remote", "Hãy gán một phím trước để chọn điều khiển")
    fun grabFailed(msg: String) = t("EVIOCGRAB: $msg", "EVIOCGRAB: $msg")
    fun keyProtectedToast(k: String) = t("$k is protected and cannot be used", "$k được bảo vệ, không thể dùng")
    val whitelistRowName get() = t("Protected keys", "Phím được bảo vệ")
    fun whitelistDesc(n: Int) = t("Never blocked. Custom keys: $n", "Không bao giờ bị chặn. Phím thêm: $n")
    val whitelistAddBtn get() = t("Add key", "Thêm phím")
    val closeBtn get() = t("Close", "Đóng")
    val grabOnlyRowName get() = t("Block keys with EVIOCGRAB only", "Chỉ chặn phím bằng EVIOCGRAB")
    val a11yEnablingToast get() = t("Enabling accessibility service…", "Đang bật dịch vụ trợ năng…")
    fun toggleDesc(keyName: String) = t("On/off key: $keyName", "Bật/tắt: $keyName")
    val diagnosePrefix get() = t("Diagnosis:\n", "Chẩn đoán:\n")
    val diagnoseErrorPrefix get() = t("ERROR: ", "LỖI: ")

    // --- Map keys page
    val mapKeysTitle get() = t("Map keys", "Gán phím")
    val slotToggleTitle get() = t("Mouse on/off", "Bật / tắt chuột")
    val slotLeftClickTitle get() = t("Left click", "Click trái")
    val slotRightClickTitle get() = t("Right click", "Click phải")
    val slotMiddleClickTitle get() = t("Middle click", "Click giữa")
    val slotScrollUpTitle get() = t("Scroll up", "Cuộn lên")
    val slotScrollDownTitle get() = t("Scroll down", "Cuộn xuống")
    val slotScrollLeftTitle get() = t("Scroll left", "Cuộn trái")
    val slotScrollRightTitle get() = t("Scroll right", "Cuộn phải")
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

    // --- Diagnostic (extra checks)
    val keyCaptureRowName get() = t("Key capture", "Bắt phím")
    val keyCaptureViaA11y get() = t("Active via accessibility service", "Đang chạy qua dịch vụ trợ năng")
    val keyCaptureViaGrab get() = t("Active via EVIOCGRAB helper", "Đang chạy qua EVIOCGRAB helper")
    val keyCaptureInactive get() = t("Not active", "Chưa hoạt động")
    val remoteRowName get() = t("Remote in use", "Điều khiển đang dùng")
    val remoteNone get() = t("None yet. Map a key to choose it", "Chưa có. Hãy gán một phím để chọn")
    val backgroundRowName get() = t("Background activity", "Chạy nền")
    val backgroundAllowed get() = t("Unrestricted, battery optimization is off", "Không hạn chế, đã tắt tối ưu pin")
    val backgroundRestricted get() = t(
        "Limited by battery optimization. Select to allow (uses ADB)",
        "Bị tối ưu pin hạn chế. Chọn để cho phép (dùng ADB)"
    )
    val backgroundAllowing get() = t("Allowing…", "Đang cho phép…")
    val keepAliveRowName get() = t("Keep-alive service", "Dịch vụ giữ nền")
    val keepAliveRunning get() = t("Running, the cursor stays smooth in other apps", "Đang chạy, con trỏ mượt khi dùng app khác")
    val keepAliveStopped get() = t("Stopped. Starts with mouse mode", "Đã dừng. Chạy cùng chế độ chuột")
    val secureRowName get() = t("Secure settings permission", "Quyền cài đặt bảo mật")
    val secureGranted get() = t("Granted, accessibility repairs itself without ADB", "Đã cấp, trợ năng tự sửa không cần ADB")
    val secureNotGranted get() = t("Not granted. Select to connect and grant it", "Chưa cấp. Chọn để kết nối và cấp")
    val versionRowName get() = t("Version", "Phiên bản")
    val deviceRowName get() = t("Device", "Thiết bị")
    val protectedBuiltin get() = t(
        "Power, Home, Back and Volume keys are always protected.",
        "Phím Nguồn, Home, Back và Âm lượng luôn được bảo vệ."
    )

    // --- Setup / connection
    val sectionConnection get() = t("Connection", "Kết nối")
    val connectionRowName get() = t("Connection", "Kết nối")
    val sectionAbout get() = t("About", "Giới thiệu")
    val setupTitle get() = t("Set up", "Thiết lập")
    val setupAdbDesc get() = t(
        "Finds this device's ADB by itself. Allow the debugging request on the screen.",
        "Tự tìm ADB của thiết bị này. Hãy cho phép yêu cầu gỡ lỗi trên màn hình."
    )
    val setupShizukuDesc get() = t("Allow the Shizuku permission request.", "Cho phép yêu cầu quyền Shizuku.")
    val stepShizuku get() = t("Waiting for Shizuku permission…", "Đang chờ quyền Shizuku…")
    val stepAdb get() = t("Connecting to local ADB. Allow the request on the screen.", "Đang kết nối ADB cục bộ. Hãy cho phép yêu cầu trên màn hình.")
    val retryBtn get() = t("Try again", "Thử lại")
    val pairingWaiting get() = t("Waiting for the pairing dialog\u2026", "Đang chờ hộp thoại ghép nối\u2026")
    fun pairingFound(port: Int) = t("Pairing port $port. Type the code below.", "Cổng ghép nối $port. Nhập mã bên dưới.")
    val pairingBadCode get() = t("The code has 6 digits", "Mã gồm 6 chữ số")
    val pairWithCodeTitle get() = t("Pair with code", "Ghép nối bằng mã")
    val pairWithCodeDesc get() = t(
        "Wireless debugging: pair this app using the 6-digit code.",
        "Gỡ lỗi không dây: ghép nối ứng dụng bằng mã 6 chữ số."
    )
    val pairingServiceRow get() = t("Pairing service", "Dịch vụ ghép nối")
    val pairingNotFound get() = t("Not found yet. Open the pairing dialog.", "Chưa thấy. Hãy mở hộp thoại ghép nối.")
    fun pairingPortFound(port: String) = t("Found, port $port", "Đã thấy, cổng $port")
    val openDevSettingsBtn get() = t("Developer options", "Tùy chọn nhà phát triển")
    val pairFromNotificationBtn get() = t("Enter code in notification", "Nhập mã trong thông báo")
    val notificationDeniedToast get() = t("Notification permission is needed", "Cần quyền thông báo")
    val backspaceDesc get() = t("Delete", "Xoá")
    val updateNowBtn get() = t("Install", "Cài đặt")
    val enabledState get() = t("On", "Bật")
    val disabledState get() = t("Off", "Tắt")
    val pairingTitle get() = t("Wireless debugging pairing", "Ghép nối gỡ lỗi không dây")
    val pairingDesc get() = t(
        "Open Developer options > Wireless debugging > Pair device with pairing code, then enter the port and code shown there.",
        "Mở Tùy chọn nhà phát triển > Gỡ lỗi không dây > Ghép nối bằng mã, rồi nhập cổng và mã hiển thị ở đó."
    )
    val pairingPort get() = t("Pairing port", "Cổng ghép nối")
    val pairingCode get() = t("Pairing code", "Mã ghép nối")
    val pairBtn get() = t("Pair", "Ghép nối")
    val pairedToast get() = t("Paired", "Đã ghép nối")
    val methodAdb get() = t("Local ADB", "ADB cục bộ")
    val methodShizuku get() = "Shizuku"
    val shizukuNotRunning get() = t("Shizuku is not running", "Shizuku chưa chạy")
    val shizukuDenied get() = t("Shizuku permission was denied", "Quyền Shizuku bị từ chối")
    val removeBtn get() = t("Remove", "Xoá")
    val keyUnreadableToast get() = t("Could not read this key", "Không đọc được phím này")
    val logCopyBtn get() = t("Copy", "Sao chép")
    val logSaveBtn get() = t("Save", "Lưu")
    val logClearBtn get() = t("Clear", "Xoá")
}
