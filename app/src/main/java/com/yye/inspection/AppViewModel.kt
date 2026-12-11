package com.yye.inspection

import android.annotation.SuppressLint
import android.app.Application
import android.nfc.Tag
import android.os.Build
import android.provider.Settings.Secure
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class Screen { SETUP, LOGIN, HOME, FORM, DONE, REGISTER }
enum class Tab { SCAN, HISTORY, ME }

/** 彈出訊息：泰文 + 中文已合併在 text 裡 */
data class Notice(val title: String, val text: String, val isError: Boolean = true)

data class DoneInfo(val deviceCode: String, val deviceName: String, val shift: String, val time: String,
                    val total: Int, val normal: Int, val abnormal: Int, val queued: Boolean)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val store = Store(app)
    private val tz: TimeZone = TimeZone.getTimeZone("Asia/Bangkok")

    var screen by mutableStateOf(Screen.LOGIN)
    var tab by mutableStateOf(Tab.SCAN)
    var busy by mutableStateOf(false)
    var notice by mutableStateOf<Notice?>(null)

    var staff by mutableStateOf(store.staff)
    var shift by mutableStateOf(store.shift)
    var config by mutableStateOf(store.configJson?.let { AppConfig(it) })
    var serverUrl by mutableStateOf(store.serverUrl)

    var inspection by mutableStateOf<Inspection?>(null)
    val answers = mutableStateMapOf<String, AnswerState>()
    var done by mutableStateOf<DoneInfo?>(null)

    val history = mutableStateListOf<HistoryRecord>()
    var pendingCount by mutableStateOf(0)
    var failedCount by mutableStateOf(0)

    var registerDevice by mutableStateOf<Device?>(null)
    var registerProtect by mutableStateOf(true)
    var registerResult by mutableStateOf<String?>(null)

    @SuppressLint("HardwareIds")
    val phoneId: String = Secure.getString(app.contentResolver, Secure.ANDROID_ID)?.uppercase() ?: "UNKNOWN"
    val phoneModel: String = "${Build.MANUFACTURER} ${Build.MODEL}"
    val appVersion: String = BuildConfig.VERSION_NAME

    init {
        screen = when {
            store.serverUrl.isBlank() -> Screen.SETUP
            sessionValid() -> Screen.HOME
            else -> Screen.LOGIN
        }
        refreshCounts()
        if (screen == Screen.HOME) {
            refreshConfig(silent = true)
            flushQueue()
        }
    }

    private fun sessionValid(): Boolean {
        val s = store.shift ?: return false
        return store.sessionToken != null && System.currentTimeMillis() < s.endsAt
    }

    /** App 回到前景時呼叫：班次結束就自動登出 */
    fun onResume() {
        if ((screen == Screen.HOME || screen == Screen.REGISTER) && !sessionValid()) {
            logout()
            notice = Notice("หมดกะแล้ว / 班次已結束", "กรุณาเข้าสู่ระบบใหม่\n請下一班人員重新登入", false)
        } else if (screen == Screen.HOME) {
            flushQueue()
        }
    }

    // ---------------- 伺服器網址 ----------------

    fun saveServerUrl(url: String) {
        val u = url.trim()
        if (!u.startsWith("https://")) {
            notice = Notice("網址錯誤", "ที่อยู่ต้องขึ้นต้นด้วย https://\n網址必須以 https:// 開頭")
            return
        }
        launchBusy {
            Api.call(u, JSONObject().put("action", "ping"))
            store.serverUrl = u
            serverUrl = u
            notice = Notice("เชื่อมต่อสำเร็จ / 連線成功", "", false)
            screen = if (sessionValid()) Screen.HOME else Screen.LOGIN
        }
    }

    fun openServerSetup() {
        screen = Screen.SETUP
    }

    fun cancelServerSetup() {
        screen = if (sessionValid()) Screen.HOME else Screen.LOGIN
    }

    // ---------------- 登入 / 登出 ----------------

    fun login(id: String, pw: String) {
        if (id.isBlank() || pw.isBlank()) {
            notice = Notice("กรอกไม่ครบ / 資料不完整", "กรุณากรอกรหัสพนักงานและรหัสผ่าน\n請輸入員工編號和密碼")
            return
        }
        launchBusy {
            val d = Api.call(store.serverUrl, JSONObject()
                .put("action", "login").put("staffId", id.trim()).put("password", pw)
                .put("phoneId", phoneId).put("phoneModel", phoneModel))
            store.sessionToken = d.getString("sessionToken")
            store.staff = Staff.from(d.getJSONObject("staff"))
            store.shift = Shift.from(d.getJSONObject("shift"))
            staff = store.staff
            shift = store.shift
            tab = Tab.SCAN
            screen = Screen.HOME
            refreshConfig(silent = true)
            flushQueue()
        }
    }

    fun logout() {
        store.clearSession()
        staff = null
        shift = null
        inspection = null
        answers.clear()
        history.clear()
        screen = Screen.LOGIN
    }

    fun refreshConfig(silent: Boolean = false) {
        viewModelScope.launch {
            try {
                val d = Api.call(store.serverUrl, JSONObject().put("action", "config").put("sessionToken", store.sessionToken))
                store.configJson = d
                config = AppConfig(d)
                d.optJSONObject("shift")?.let { /* 伺服器時間為準，僅供顯示 */ }
            } catch (e: ApiException) {
                if (e.code == "SESSION_EXPIRED" || e.code == "SESSION_INVALID") {
                    logout()
                    notice = Notice("กรุณาเข้าสู่ระบบใหม่ / 請重新登入", e.message ?: "")
                } else if (!silent) notice = Notice("錯誤", e.message ?: "")
            } catch (e: IOException) {
                if (!silent) notice = offlineNotice()
            }
        }
    }

    // ---------------- 感應 ----------------

    /** NFC 讀到標籤 */
    fun onTag(tag: Tag) {
        if (busy) return
        when (screen) {
            Screen.HOME -> if (tab == Tab.SCAN) scan(TagWriter.uidHex(tag)) else {
                tab = Tab.SCAN
                scan(TagWriter.uidHex(tag))
            }
            Screen.REGISTER -> registerTag(tag)
            else -> Unit // 填表中不接受新的感應
        }
    }

    private fun scan(uid: String) {
        if (!sessionValid()) {
            logout()
            notice = Notice("หมดกะแล้ว / 班次已結束", "กรุณาเข้าสู่ระบบใหม่\n請重新登入")
            return
        }
        launchBusy(onOffline = { offlineScan(uid) }) {
            val d = Api.call(store.serverUrl, JSONObject()
                .put("action", "scan").put("sessionToken", store.sessionToken)
                .put("uid", uid).put("phoneId", phoneId).put("phoneModel", phoneModel))
            val weekly = d.optJSONObject("weekly")
            openForm(Inspection(
                scanToken = d.getString("scanToken"),
                scanTime = d.getLong("scanTime"),
                expiresAt = d.getLong("expiresAt"),
                device = Device.from(d.getJSONObject("device")),
                shift = Shift.from(d.getJSONObject("shift")),
                weeklyDue = weekly?.optBoolean("due") ?: false,
                overdueDays = weekly?.optInt("overdueDays") ?: 0,
                items = d.optJSONArray("items").objects().map { Item.from(it) },
                offline = false,
                uid = uid
            ))
        }
    }

    /** 沒網路：用手機裡存的設定打開表單，提交後先存手機 */
    private fun offlineScan(uid: String) {
        val cfg = config
        if (cfg == null) {
            notice = Notice("ไม่มีอินเทอร์เน็ต / 沒有網路", "ยังไม่มีข้อมูลในเครื่อง กรุณาเชื่อมต่ออินเทอร์เน็ตครั้งแรก\n手機裡還沒有設備資料，請先連上網路一次")
            return
        }
        val device = cfg.devices.firstOrNull { it.uid == uid }
        if (device == null) {
            notice = Notice("แท็กไม่ถูกต้อง / 標籤未登記", "แท็กนี้ยังไม่ได้ลงทะเบียน\n此標籤尚未登記，請通知主管")
            return
        }
        val now = System.currentTimeMillis()
        val localShift = computeShift(now, cfg.settings)
        val weeklyDue = weekday(now) == cfg.settings.weeklyDay
        val items = cfg.items.filter { it.template == device.template && (!it.isWeekly || weeklyDue) }
        openForm(Inspection(
            scanToken = null, scanTime = now, expiresAt = now + cfg.settings.submitMinutes * 60_000L,
            device = device, shift = localShift, weeklyDue = weeklyDue, overdueDays = 0,
            items = items, offline = true, uid = uid
        ))
    }

    private fun openForm(i: Inspection) {
        answers.clear()
        i.items.forEach { answers[it.no] = AnswerState() }
        inspection = i
        screen = Screen.FORM
    }

    fun cancelForm() {
        inspection?.let { cleanupPhotos() }
        inspection = null
        answers.clear()
        screen = Screen.HOME
    }

    // ---------------- 提交 ----------------

    fun isAbnormal(item: Item): Boolean {
        val a = answers[item.no] ?: return false
        return if (item.isNumber) item.isOutOfRange(a.value) == true else a.result == "異常"
    }

    /** 還沒完成的項目數（含異常未填說明或未拍照） */
    fun missingCount(): Int {
        val i = inspection ?: return 0
        return i.items.count { item ->
            val a = answers[item.no] ?: return@count true
            val filled = if (item.isNumber) a.value.trim().toDoubleOrNull() != null else a.result.isNotEmpty()
            !filled || (isAbnormal(item) && (a.note.isBlank() || a.photos.isEmpty()))
        }
    }

    fun submit() {
        val i = inspection ?: return
        if (System.currentTimeMillis() > i.expiresAt) {
            notice = Notice("หมดเวลา / 已超過時限", "กรุณาแตะแท็กใหม่\n請重新感應標籤")
            return
        }
        val missing = missingCount()
        if (missing > 0) {
            notice = Notice("ยังกรอกไม่ครบ / 尚未完成", "ยังเหลือ $missing รายการ\n還有 $missing 項未完成（異常項目需填說明並拍照）")
            return
        }
        launchBusy {
            val payload = withContext(Dispatchers.IO) { buildPayload(i) }
            val total = i.items.size
            val abnormal = i.items.count { isAbnormal(it) }
            var queued = false
            if (i.offline) {
                store.enqueue(payload)
                queued = true
            } else {
                try {
                    Api.call(store.serverUrl, payload)
                } catch (e: IOException) {
                    // 送出時剛好斷線：改成離線資料
                    payload.remove("scanToken")
                    payload.put("offline", JSONObject().put("uid", i.uid).put("scanTime", i.scanTime)
                        .put("submitTime", payload.getJSONObject("offline_meta").getLong("submitTime")))
                    store.enqueue(payload)
                    queued = true
                }
            }
            cleanupPhotos()
            refreshCounts()
            done = DoneInfo(i.device.code, i.device.name, "${i.shift.th} · ${i.shift.zh}", fmtTime(System.currentTimeMillis()),
                total, total - abnormal, abnormal, queued)
            inspection = null
            answers.clear()
            screen = Screen.DONE
        }
    }

    private fun buildPayload(i: Inspection): JSONObject {
        val arr = JSONArray()
        i.items.forEach { item ->
            val a = answers[item.no] ?: AnswerState()
            val o = JSONObject().put("itemNo", item.no)
            if (item.isNumber) o.put("value", a.value.trim()) else o.put("result", a.result)
            if (isAbnormal(item)) {
                o.put("note", a.note.trim())
                o.put("photos", JSONArray(a.photos.map { ImageUtil.toBase64(File(it)) }))
            }
            arr.put(o)
        }
        val submitTime = System.currentTimeMillis()
        val p = JSONObject()
            .put("action", "submit")
            .put("sessionToken", store.sessionToken)
            .put("includeWeekly", i.items.any { it.isWeekly })
            .put("answers", arr)
            .put("phoneId", phoneId)
            .put("phoneModel", phoneModel)
            .put("appVersion", appVersion)
            .put("offline_meta", JSONObject().put("submitTime", submitTime))
        if (i.offline) {
            p.put("offline", JSONObject().put("uid", i.uid).put("scanTime", i.scanTime).put("submitTime", submitTime))
        } else {
            p.put("scanToken", i.scanToken)
        }
        return p
    }

    fun backHome() {
        done = null
        tab = Tab.SCAN
        screen = if (sessionValid()) Screen.HOME else Screen.LOGIN
        flushQueue()
    }

    // ---------------- 照片 ----------------

    private val photoDir get() = File(getApplication<Application>().filesDir, "photos").apply { mkdirs() }

    /** 相機拍完後呼叫：壓縮後加到該項目 */
    fun addPhoto(itemNo: String, raw: File) {
        viewModelScope.launch {
            val dest = File(photoDir, "${itemNo}_${System.currentTimeMillis()}.jpg")
            val ok = withContext(Dispatchers.IO) { ImageUtil.compress(raw, dest, ImageUtil.nowStamp()) }
            raw.delete()
            if (ok) answers[itemNo]?.photos?.add(dest.absolutePath)
            else notice = Notice("ถ่ายรูปไม่สำเร็จ / 拍照失敗", "請再拍一次")
        }
    }

    fun removePhoto(itemNo: String, path: String) {
        answers[itemNo]?.photos?.remove(path)
        File(path).delete()
    }

    private fun cleanupPhotos() {
        photoDir.listFiles()?.forEach { it.delete() }
    }

    // ---------------- 離線佇列 ----------------

    private var flushing = false

    fun flushQueue() {
        if (flushing) return
        flushing = true
        viewModelScope.launch {
            try {
                for (f in store.queued()) {
                    val payload = withContext(Dispatchers.IO) { JSONObject(f.readText()) }
                    try {
                        Api.call(store.serverUrl, payload)
                        f.delete()
                    } catch (e: ApiException) {
                        if (e.code == "ALREADY_DONE") f.delete() else store.moveToFailed(f)
                    } catch (e: IOException) {
                        break // 還是沒網路，下次再試
                    }
                }
            } finally {
                flushing = false
                refreshCounts()
            }
        }
    }

    private fun refreshCounts() {
        pendingCount = store.queued().size
        failedCount = store.failedCount()
    }

    // ---------------- 記錄 ----------------

    fun loadHistory() {
        launchBusy {
            val d = Api.call(store.serverUrl, JSONObject().put("action", "history")
                .put("sessionToken", store.sessionToken).put("days", 7))
            history.clear()
            history.addAll(d.optJSONArray("records").objects().map { HistoryRecord.from(it) })
        }
    }

    // ---------------- 主管：登記標籤 ----------------

    fun openRegister() {
        registerDevice = null
        registerResult = null
        screen = Screen.REGISTER
        refreshConfig(silent = true)
    }

    fun closeRegister() {
        screen = Screen.HOME
        tab = Tab.ME
    }

    private fun registerTag(tag: Tag) {
        val dev = registerDevice
        if (dev == null) {
            notice = Notice("เลือกเครื่องก่อน / 請先選擇設備", "請先在清單選擇要登記的設備，再感應標籤")
            return
        }
        val uid = TagWriter.uidHex(tag)
        val pkg = getApplication<Application>().packageName
        launchBusy {
            val r = withContext(Dispatchers.IO) { TagWriter.write(tag, dev.code, pkg, registerProtect) }
            Api.call(store.serverUrl, JSONObject().put("action", "registerTag")
                .put("sessionToken", store.sessionToken).put("uid", uid).put("deviceCode", dev.code))
            registerResult = "${dev.code} ← $uid" + if (r.protected) "（已設密碼保護）" else ""
            refreshConfig(silent = true)
        }
    }

    // ---------------- 工具 ----------------

    private fun offlineNotice() = Notice("ไม่มีอินเทอร์เน็ต / 沒有網路", "กรุณาตรวจสอบการเชื่อมต่อ\n請檢查網路連線")

    private fun launchBusy(onOffline: (() -> Unit)? = null, block: suspend () -> Unit) {
        busy = true
        viewModelScope.launch {
            try {
                block()
            } catch (e: ApiException) {
                if (e.code == "SESSION_EXPIRED" || e.code == "SESSION_INVALID") {
                    logout()
                }
                notice = Notice(errorTitle(e.code), e.message ?: "")
            } catch (e: IOException) {
                if (onOffline != null) onOffline() else notice = Notice("錯誤 / Error", e.message ?: offlineNotice().text)
            } catch (e: Exception) {
                notice = Notice("錯誤 / Error", e.message ?: e.toString())
            } finally {
                busy = false
            }
        }
    }

    private fun errorTitle(code: String) = when (code) {
        "ALREADY_DONE" -> "ตรวจแล้ว / 已檢查過"
        "TAG_UNKNOWN" -> "แท็กไม่ถูกต้อง / 標籤未登記"
        "LOGIN_FAILED" -> "เข้าสู่ระบบไม่สำเร็จ / 登入失敗"
        "SCAN_EXPIRED" -> "หมดเวลา / 已超過時限"
        else -> "แจ้งเตือน / 提示"
    }

    fun fmtTime(ms: Long): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = tz }.format(Date(ms))

    private fun weekday(ms: Long): Int {
        val c = Calendar.getInstance(tz).apply { timeInMillis = ms }
        val d = c.get(Calendar.DAY_OF_WEEK) // 1=星期日
        return if (d == Calendar.SUNDAY) 7 else d - 1
    }

    /** 與伺服器相同的班次規則（離線用） */
    private fun computeShift(ms: Long, s: Settings): Shift {
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
        val hm = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = tz }.format(Date(ms))
        val today = day.format(Date(ms))
        val yesterday = day.format(Date(ms - 86_400_000L))
        val tomorrow = day.format(Date(ms + 86_400_000L))
        fun at(d: String, t: String): Long =
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = tz }.parse("$d $t")?.time ?: 0L
        return when {
            hm >= s.dayStart && hm < s.nightStart -> Shift(today, "D", "日班", "กะเช้า", at(today, s.nightStart))
            hm >= s.nightStart -> Shift(today, "N", "夜班", "กะดึก", at(tomorrow, s.dayStart))
            else -> Shift(yesterday, "N", "夜班", "กะดึก", at(today, s.dayStart))
        }
    }
}
