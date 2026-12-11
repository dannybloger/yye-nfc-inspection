package com.yye.inspection

import android.content.Context
import org.json.JSONObject
import java.io.File

/** 存在手機裡的資料：伺服器網址、登入狀態、離線設定、待上傳佇列 */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("yye", Context.MODE_PRIVATE)
    private val queueDir = File(context.filesDir, "queue").apply { mkdirs() }
    private val failedDir = File(context.filesDir, "queue_failed").apply { mkdirs() }

    var serverUrl: String
        get() = prefs.getString("serverUrl", null) ?: BuildConfig.DEFAULT_SERVER_URL
        set(v) = prefs.edit().putString("serverUrl", v.trim()).apply()

    var sessionToken: String?
        get() = prefs.getString("session", null)
        set(v) = prefs.edit().putString("session", v).apply()

    var staff: Staff?
        get() = prefs.getString("staff", null)?.let { Staff.from(JSONObject(it)) }
        set(v) = prefs.edit().putString("staff", v?.toJson()?.toString()).apply()

    var shift: Shift?
        get() = prefs.getString("shift", null)?.let { Shift.from(JSONObject(it)) }
        set(v) = prefs.edit().putString("shift", v?.toJson()?.toString()).apply()

    var configJson: JSONObject?
        get() = prefs.getString("config", null)?.let { JSONObject(it) }
        set(v) = prefs.edit().putString("config", v?.toString()).apply()

    fun clearSession() {
        prefs.edit().remove("session").remove("staff").remove("shift").apply()
    }

    // ---------- 待上傳佇列 ----------

    fun enqueue(payload: JSONObject) {
        val f = File(queueDir, "${System.currentTimeMillis()}.json")
        f.writeText(payload.toString())
    }

    fun queued(): List<File> = queueDir.listFiles()?.sortedBy { it.name } ?: emptyList()

    fun moveToFailed(f: File) {
        f.renameTo(File(failedDir, f.name))
    }

    fun failedCount(): Int = failedDir.listFiles()?.size ?: 0
}
