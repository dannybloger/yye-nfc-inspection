package com.yye.inspection

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

data class Staff(val id: String, val name: String, val role: String) {
    val isSupervisor get() = role == "主管"
    fun toJson() = JSONObject().put("id", id).put("name", name).put("role", role)

    companion object {
        fun from(o: JSONObject) = Staff(o.optString("id"), o.optString("name"), o.optString("role"))
    }
}

data class Shift(val date: String, val code: String, val zh: String, val th: String, val endsAt: Long) {
    fun toJson() = JSONObject().put("date", date).put("code", code).put("zh", zh).put("th", th).put("endsAt", endsAt)

    companion object {
        fun from(o: JSONObject) = Shift(
            o.optString("date"), o.optString("code"), o.optString("zh"), o.optString("th"), o.optLong("endsAt")
        )
    }
}

data class Device(val code: String, val name: String, val template: String, val uid: String) {
    companion object {
        fun from(o: JSONObject) = Device(o.optString("code"), o.optString("name"), o.optString("template"), o.optString("uid"))
    }
}

data class Item(
    val template: String,
    val no: String,
    val th: String,
    val zh: String,
    val frequency: String,
    val input: String,
    val min: Double?,
    val max: Double?,
    val unit: String,
    val criterion: String
) {
    val isNumber get() = input == "數值"
    val isWeekly get() = frequency == "每週"

    companion object {
        fun from(o: JSONObject) = Item(
            o.optString("template"), o.optString("no"), o.optString("th"), o.optString("zh"),
            o.optString("frequency"), o.optString("input"),
            if (o.isNull("min")) null else o.optDouble("min"),
            if (o.isNull("max")) null else o.optDouble("max"),
            o.optString("unit"), o.optString("criterion")
        )
    }
}

data class Settings(
    val dayStart: String,
    val nightStart: String,
    val submitMinutes: Int,
    val weeklyDay: Int,
    val offlineHours: Int
) {
    companion object {
        fun from(o: JSONObject?) = Settings(
            o?.optString("dayStart", "08:00") ?: "08:00",
            o?.optString("nightStart", "20:00") ?: "20:00",
            o?.optInt("submitMinutes", 15) ?: 15,
            o?.optInt("weeklyDay", 1) ?: 1,
            o?.optInt("offlineHours", 24) ?: 24
        )
    }
}

/** 從伺服器取得、存在手機裡的設定（離線時使用） */
class AppConfig(val json: JSONObject) {
    val settings = Settings.from(json.optJSONObject("settings"))
    val devices = json.optJSONArray("devices").objects().map { Device.from(it) }
    val allDevices = json.optJSONArray("allDevices").objects().map { Device.from(it) }
    val items = json.optJSONArray("items").objects().map { Item.from(it) }
}

/** 一次感應後打開的檢查表 */
data class Inspection(
    val scanToken: String?,
    val scanTime: Long,
    val expiresAt: Long,
    val device: Device,
    val shift: Shift,
    val weeklyDue: Boolean,
    val overdueDays: Int,
    val items: List<Item>,
    val offline: Boolean,
    val uid: String
)

/** 單一項目的填寫狀態 */
class AnswerState {
    var value by mutableStateOf("")
    var result by mutableStateOf("") // "正常" / "異常"
    var note by mutableStateOf("")
    val photos = mutableStateListOf<String>() // 手機上的照片檔路徑
}

data class HistoryRecord(
    val recordId: String,
    val date: String,
    val shift: String,
    val device: String,
    val deviceName: String,
    val scanTime: String,
    val submitTime: String,
    val weekly: Boolean,
    val normal: Int,
    val abnormal: Int
) {
    companion object {
        fun from(o: JSONObject) = HistoryRecord(
            o.optString("recordId"), o.optString("date"), o.optString("shift"),
            o.optString("device"), o.optString("deviceName"),
            o.optString("scanTime"), o.optString("submitTime"),
            o.optBoolean("weekly"), o.optInt("normal"), o.optInt("abnormal")
        )
    }
}

fun JSONArray?.objects(): List<JSONObject> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { optJSONObject(it) }
}

/** 數值是否超出範圍 */
fun Item.isOutOfRange(text: String): Boolean? {
    val n = text.trim().toDoubleOrNull() ?: return null
    if (min != null && n < min) return true
    if (max != null && n > max) return true
    return false
}
