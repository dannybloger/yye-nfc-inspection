package com.yye.inspection

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** 伺服器回傳的錯誤（訊息已是泰文 / 中文） */
class ApiException(val code: String, message: String) : Exception(message)

/**
 * 與 Google Apps Script 溝通。
 * Apps Script 收到 POST 後會回 302 轉址，必須改用 GET 讀取結果。
 * 網路不通時丟出 IOException，呼叫端據此切換離線模式。
 */
object Api {

    suspend fun call(serverUrl: String, body: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        if (serverUrl.isBlank()) throw ApiException("NO_SERVER", "ยังไม่ได้ตั้งค่าเซิร์ฟเวอร์ / 尚未設定伺服器網址")
        var conn = (URL(serverUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            instanceFollowRedirects = false
            connectTimeout = 15000
            readTimeout = 90000
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        var status = conn.responseCode
        var hops = 0
        while (status in 300..399 && hops < 5) {
            val location = conn.getHeaderField("Location") ?: break
            conn.disconnect()
            conn = (URL(location).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 15000
                readTimeout = 90000
            }
            status = conn.responseCode
            hops++
        }
        val stream = if (status in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        conn.disconnect()

        val json = try {
            JSONObject(text)
        } catch (e: Exception) {
            if (status >= 500) throw IOException("HTTP $status")
            throw ApiException("BAD_RESPONSE", "เซิร์ฟเวอร์ตอบกลับไม่ถูกต้อง / 伺服器回應錯誤（$status），請確認網址")
        }
        if (!json.optBoolean("ok")) {
            throw ApiException(json.optString("code"), json.optString("error", "未知錯誤"))
        }
        json.optJSONObject("data") ?: JSONObject()
    }
}
