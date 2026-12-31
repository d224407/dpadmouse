package app.dpadmouse

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

/** Code access to the texts in res/values*, in the language picked in the app. */
object Strings {
    class Language(val code: String, val name: String)

    /** Follow the language of the device. */
    const val SYSTEM = "system"

    /** Selectable UI languages (each name is shown in its own language). */
    val languages
        get() = listOf(
            Language(SYSTEM, s(R.string.language_system)),
            Language("en", "English"),
            Language("vi", "Tiếng Việt")
        )

    private var base: Context? = null
    private var chosen: Resources? = null

    /** [SYSTEM] or a code from [languages]. */
    var lang: String = SYSTEM
        set(value) {
            field = value
            apply()
        }

    fun init(context: Context, language: String) {
        base = context.applicationContext
        lang = language
    }

    private fun apply() {
        val context = base ?: return
        chosen = if (lang == SYSTEM) {
            null // the application resources already follow the device, also after it changes
        } else {
            val config = Configuration(context.resources.configuration)
            config.setLocale(Locale.forLanguageTag(lang))
            context.createConfigurationContext(config).resources
        }
    }

    /** Empty before [init], which only happens in JVM unit tests. */
    private fun s(id: Int, vararg args: Any): String {
        val res = chosen ?: base?.resources ?: return ""
        return if (args.isEmpty()) res.getString(id) else res.getString(id, *args)
    }

    val appTitle get() = "Dpad Mouse"

    // --- Language selection
    val languageRowName get() = s(R.string.language_row_name)
    val languageButtonLabel get() = s(R.string.language_prefix) + (languages.firstOrNull { it.code == lang }?.name ?: "")

    // --- Common buttons
    val okBtn get() = s(R.string.ok_btn)
    val cancelBtn get() = s(R.string.cancel_btn)

    // --- Home
    val masterDescDefault get() = s(R.string.master_desc_default)
    fun sectionReady(ok: Int, total: Int) = s(R.string.section_ready, ok, total)
    val sectionAdvanced get() = s(R.string.section_advanced)
    val connectionRowName get() = s(R.string.connection_row_name)
    val connectionAdbAuto get() = s(R.string.connection_adb_auto)
    fun connectionAdbManual(host: String, port: Int, tls: Boolean) =
        "ADB $host:$port (" + (if (tls) "TLS" else "TCP") + ")"
    val connectionShizuku get() = "Shizuku"
    val modeAccessibilityDesc get() = s(R.string.mode_accessibility_desc)
    val modeGrabDesc get() = s(R.string.mode_grab_desc)

    // --- Ready check
    val checkShell get() = s(R.string.check_shell)
    fun checkShellOk(label: String) = s(R.string.check_shell_ok, label)
    val checkKeys get() = s(R.string.check_keys)
    val a11yReady get() = s(R.string.a11y_ready)
    val a11yNeedsGrant get() = s(R.string.a11y_needs_grant)
    val checkBackground get() = s(R.string.check_background)
    val backgroundOk get() = s(R.string.background_ok)
    val backgroundNo get() = s(R.string.background_no)
    val checkToggle get() = s(R.string.check_toggle)
    val toggleNotSet get() = s(R.string.toggle_not_set)

    // --- Setup
    val setupTitle get() = s(R.string.setup_title)
    val methodAdb get() = "ADB"
    val methodAdbDesc get() = s(R.string.method_adb_desc)
    val methodShizuku get() = "Shizuku"
    val methodShizukuDesc get() = s(R.string.method_shizuku_desc)
    val adbDetecting get() = s(R.string.adb_detecting)
    val adbAllow get() = s(R.string.adb_allow)
    val adbNotFound get() = s(R.string.adb_not_found)
    val adbConnected get() = s(R.string.adb_connected)
    val pairingRequired get() = s(R.string.pairing_required)
    val sectionPair get() = s(R.string.section_pair)
    val pairCodeRow get() = s(R.string.pair_code_row)
    val pairCodeDesc get() = s(R.string.pair_code_desc)
    val pairPortRow get() = s(R.string.pair_port_row)
    val pairPortAuto get() = s(R.string.pair_port_auto)
    val pairPortManual get() = s(R.string.pair_port_manual)
    val pairBtn get() = s(R.string.pair_btn)
    val pairingBusy get() = s(R.string.pairing_busy)
    val pairInputError get() = s(R.string.pair_input_error)
    val pairReaderRow get() = s(R.string.pair_reader_row)
    val pairReaderDesc get() = s(R.string.pair_reader_desc)
    val pairReaderNoSettings get() = s(R.string.pair_reader_no_settings)
    val pairedToast get() = s(R.string.paired_toast)
    fun pairFailedToast(msg: String) = s(R.string.pair_failed_toast, msg)
    val sectionManual get() = s(R.string.section_manual)
    val autoRowName get() = s(R.string.auto_row_name)
    val autoRowDesc get() = s(R.string.auto_row_desc)
    val protocolRowName get() = s(R.string.protocol_row_name)
    val protocolRowDesc get() = s(R.string.protocol_row_desc)
    val addressRowDesc get() = s(R.string.address_row_desc)
    val portRowDesc get() = s(R.string.port_row_desc)
    val shizukuMissing get() = s(R.string.shizuku_missing)
    val shizukuStopped get() = s(R.string.shizuku_stopped)
    val shizukuAsk get() = s(R.string.shizuku_ask)
    val shizukuDenied get() = s(R.string.shizuku_denied)
    val shizukuNotReady get() = s(R.string.shizuku_not_ready)
    val openShizuku get() = s(R.string.open_shizuku)
    val grantPermission get() = s(R.string.grant_permission)

    // --- Virtual mouse section
    val mouseModeRow get() = s(R.string.mouse_mode_row)
    val subtitleOn get() = s(R.string.subtitle_on)
    val subtitleOff get() = s(R.string.subtitle_off)

    // --- Local ADB section
    val statusRowName get() = s(R.string.status_row_name)
    val addressRowName get() = s(R.string.address_row_name)
    val portRowName get() = s(R.string.port_row_name)
    val invalidPortToast get() = s(R.string.invalid_port_toast)

    // --- Control section
    val sensitivityRowName get() = s(R.string.sensitivity_row_name)
    val accelerationRowName get() = s(R.string.acceleration_row_name)
    val scrollSpeedRowName get() = s(R.string.scroll_speed_row_name)
    fun sliderDesc(v: Int) = s(R.string.slider_desc, v)
    val mapKeysRowName get() = s(R.string.map_keys_row_name)

    // --- Accessibility section
    val mouseOnNotification get() = s(R.string.mouse_on_notification)
    val grabRunning get() = s(R.string.grab_running)

    // --- Debug section
    val sectionDebug get() = s(R.string.section_debug)
    fun storageRowName(dir: String) = s(R.string.storage_row_name, dir)
    val nudgeRightRowName get() = s(R.string.nudge_right_row_name)
    val nudgeRightRowDesc get() = s(R.string.nudge_right_row_desc)
    val nudgeDownRowName get() = s(R.string.nudge_down_row_name)
    val nudgeDownRowDesc get() = s(R.string.nudge_down_row_desc)
    val testClickRowName get() = s(R.string.test_click_row_name)
    val testClickRowDesc get() = s(R.string.test_click_row_desc)
    val diagnoseRowName get() = s(R.string.diagnose_row_name)
    val diagnoseRowDesc get() = s(R.string.diagnose_row_desc)
    val grabTestRowName get() = s(R.string.grab_test_row_name)
    val grabTestRowDesc get() = s(R.string.grab_test_row_desc)
    val diagnosticsSaved get() = s(R.string.diagnostics_saved)
    val diagnosticsFailed get() = s(R.string.diagnostics_failed)
    val openLogRowName get() = s(R.string.open_log_row_name)
    val openLogRowDesc get() = s(R.string.open_log_row_desc)

    // --- Toasts / status
    val connectingToast get() = s(R.string.connecting_toast)
    val mouseOnToast get() = s(R.string.mouse_on_toast)
    val mouseOffToast get() = s(R.string.mouse_off_toast)
    fun connectErrorToast(msg: String) = s(R.string.connect_error_toast, msg)
    fun lostConnectionToast(label: String) = s(R.string.lost_connection_toast, label)
    fun writeErrorToast(msg: String) = s(R.string.write_error_toast, msg)
    fun a11yFailedToast(msg: String) = s(R.string.a11y_failed_toast, msg)
    val notConnectedToast get() = s(R.string.not_connected_toast)
    val masterDescOn get() = s(R.string.master_desc_on)
    val masterDescConnecting get() = s(R.string.master_desc_connecting)
    val statusDisconnected get() = s(R.string.status_disconnected)
    val statusConnecting get() = s(R.string.status_connecting)
    val a11yRunning get() = s(R.string.a11y_running)
    val updateTitle get() = s(R.string.update_title)
    fun updateMessage(v: String) = s(R.string.update_message, v)
    val updateBtn get() = s(R.string.update_btn)
    val updateDownloading get() = s(R.string.update_downloading)
    fun updateFailed(msg: String) = s(R.string.update_failed, msg)
    val mapKeyFirst get() = s(R.string.map_key_first)
    fun grabFailed(msg: String) = s(R.string.grab_failed, msg)
    fun keyProtectedToast(k: String) = s(R.string.key_protected_toast, k)
    val whitelistRowName get() = s(R.string.whitelist_row_name)
    fun whitelistDesc(n: Int) = s(R.string.whitelist_desc, n)
    val whitelistAddBtn get() = s(R.string.whitelist_add_btn)
    val closeBtn get() = s(R.string.close_btn)
    val modeRowName get() = s(R.string.mode_row_name)
    val modeAccessibility get() = s(R.string.mode_accessibility)
    val modeGrab get() = s(R.string.mode_grab)
    val skipBtn get() = s(R.string.skip_btn)
    val grabNotRunning get() = s(R.string.grab_not_running)
    val a11yEnablingToast get() = s(R.string.a11y_enabling_toast)
    val storageGranted get() = s(R.string.storage_granted)
    val storageNotGranted get() = s(R.string.storage_not_granted)
    val diagnosePrefix get() = s(R.string.diagnose_prefix)
    val diagnoseErrorPrefix get() = s(R.string.diagnose_error_prefix)

    // --- Map keys page
    val mapKeysTitle get() = s(R.string.map_keys_title)
    val toggleCannotBeOk get() = s(R.string.toggle_cannot_be_ok)
    fun keyUsedByToggle(key: String) = s(R.string.key_used_by_toggle, key)
    val holdRowName get() = s(R.string.hold_row_name)
    val holdRowDesc get() = s(R.string.hold_row_desc)
    val backLabel get() = s(R.string.back_label)
    val saveLabel get() = s(R.string.save_label)
    val copyLabel get() = s(R.string.copy_label)
    val clearLabel get() = s(R.string.clear_label)
    val tabHome get() = s(R.string.tab_home)
    val tabKeys get() = s(R.string.tab_keys)
    val tabSettings get() = s(R.string.tab_settings)
    val sectionCursor get() = s(R.string.section_cursor)
    val sectionMouseKeys get() = s(R.string.section_mouse_keys)
    val sectionSystemKeys get() = s(R.string.section_system_keys)
    val sectionApp get() = s(R.string.section_app)
    val slotToggleTitle get() = s(R.string.slot_toggle_title)
    val slotToggleDesc get() = s(R.string.slot_toggle_desc)
    val slotLeftClickTitle get() = s(R.string.slot_left_click_title)
    val slotLeftClickDesc get() = s(R.string.slot_left_click_desc)
    val slotRightClickTitle get() = s(R.string.slot_right_click_title)
    val slotRightClickDesc get() = s(R.string.slot_right_click_desc)
    val slotMiddleClickTitle get() = s(R.string.slot_middle_click_title)
    val slotMiddleClickDesc get() = s(R.string.slot_middle_click_desc)
    val slotScrollUpTitle get() = s(R.string.slot_scroll_up_title)
    val slotScrollUpDesc get() = s(R.string.slot_scroll_up_desc)
    val slotScrollDownTitle get() = s(R.string.slot_scroll_down_title)
    val slotScrollDownDesc get() = s(R.string.slot_scroll_down_desc)
    val slotScrollLeftTitle get() = s(R.string.slot_scroll_left_title)
    val slotScrollLeftDesc get() = s(R.string.slot_scroll_left_desc)
    val slotScrollRightTitle get() = s(R.string.slot_scroll_right_title)
    val slotBackTitle get() = s(R.string.slot_back_title)
    val slotBackDesc get() = s(R.string.slot_back_desc)
    val slotHomeTitle get() = s(R.string.slot_home_title)
    val slotHomeDesc get() = s(R.string.slot_home_desc)
    val slotRecentsTitle get() = s(R.string.slot_recents_title)
    val slotRecentsDesc get() = s(R.string.slot_recents_desc)
    val slotVolumeUpTitle get() = s(R.string.slot_volume_up_title)
    val slotVolumeUpDesc get() = s(R.string.slot_volume_up_desc)
    val slotVolumeDownTitle get() = s(R.string.slot_volume_down_title)
    val slotVolumeDownDesc get() = s(R.string.slot_volume_down_desc)
    val slotScreenshotTitle get() = s(R.string.slot_screenshot_title)
    val slotScreenshotDesc get() = s(R.string.slot_screenshot_desc)
    val slotDragLockTitle get() = s(R.string.slot_drag_lock_title)
    val slotDragLockDesc get() = s(R.string.slot_drag_lock_desc)
    val autoUpdateRowName get() = s(R.string.auto_update_row_name)
    val autoUpdateRowDesc get() = s(R.string.auto_update_row_desc)
    val slotPrecisionTitle get() = s(R.string.slot_precision_title)
    val slotPrecisionDesc get() = s(R.string.slot_precision_desc)
    val slotScrollRightDesc get() = s(R.string.slot_scroll_right_desc)
    val resetDefaultsBtn get() = s(R.string.reset_defaults_btn)
    fun keyClearedToast(title: String) = s(R.string.key_cleared_toast, title)

    // --- Learn key dialog
    val learnMessage get() = s(R.string.learn_message)
    val dontUseKeyBtn get() = s(R.string.dont_use_key_btn)
    val notUsedKeyName get() = s(R.string.not_used_key_name)

    // --- Log page (debug)
    val logTitle get() = s(R.string.log_title)
    val logSavedPrefix get() = s(R.string.log_saved_prefix)
    val logCopiedToast get() = s(R.string.log_copied_toast)
}
