package com.yye.inspection

import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.Tag
import android.nfc.tech.NfcA
import java.io.IOException

/**
 * 主管登記標籤時使用（NTAG213 / 215 / 216）：
 * 1. 寫入「設備編號」與「自動開啟本 App」的記錄
 * 2. 設定寫入密碼，避免別人用手機改掉標籤內容（讀取不受影響）
 *
 * 判斷是哪一台設備靠的是標籤出廠序號（UID），不是這裡寫的內容。
 */
object TagWriter {

    // 標籤寫入密碼（4 bytes）與確認碼（2 bytes）。改了之後，舊標籤要用舊密碼才能重寫。
    private val PWD = byteArrayOf(0x59, 0x59, 0x45, 0x31) // "YYE1"
    private val PACK = byteArrayOf(0x4E, 0x46)            // "NF"
    private const val FIRST_USER_PAGE = 4

    class Result(val protected: Boolean)

    fun uidHex(tag: Tag): String = tag.id.joinToString("") { "%02X".format(it) }

    fun write(tag: Tag, deviceCode: String, packageName: String, protect: Boolean): Result {
        val nfcA = NfcA.get(tag) ?: throw IOException("ไม่รองรับแท็กนี้ / 不支援此標籤（需要 NTAG213/215/216）")
        nfcA.connect()
        try {
            nfcA.timeout = 1000
            val cfgPage = configPage(nfcA)
            nfcA.close(); nfcA.connect() // GET_VERSION 失敗時標籤可能已重置，重新連線

            if (cfgPage > 0) {
                // 若標籤已用本系統密碼保護，先驗證才能寫入
                try {
                    nfcA.transceive(byteArrayOf(0x1B) + PWD)
                } catch (e: IOException) {
                    nfcA.close(); nfcA.connect()
                }
            }

            val message = NdefMessage(
                arrayOf(
                    NdefRecord.createTextRecord("en", "YYE:$deviceCode"),
                    NdefRecord.createApplicationRecord(packageName)
                )
            )
            writeNdef(nfcA, message.toByteArray(), cfgPage)

            var protectedOk = false
            if (protect && cfgPage > 0) {
                writePage(nfcA, cfgPage + 2, PWD)
                writePage(nfcA, cfgPage + 3, PACK + byteArrayOf(0, 0))
                val cfg = nfcA.transceive(byteArrayOf(0x30, cfgPage.toByte())) // 讀出 4 頁 (16 bytes)
                val page = cfg.copyOfRange(0, 4)
                page[3] = FIRST_USER_PAGE.toByte() // AUTH0：從第 4 頁起需要密碼才能寫入
                writePage(nfcA, cfgPage, page)
                protectedOk = true
            }
            return Result(protectedOk)
        } catch (e: IOException) {
            throw IOException("เขียนแท็กไม่สำเร็จ กรุณาแตะค้างไว้ / 寫入失敗，請讓手機貼住標籤不要移動後再試（${e.message ?: "IO"}）")
        } finally {
            try { nfcA.close() } catch (_: Exception) {}
        }
    }

    /** NTAG213 = 0x29, NTAG215 = 0x83, NTAG216 = 0xE3；其他標籤回傳 -1（只寫內容、不設密碼） */
    private fun configPage(nfcA: NfcA): Int {
        return try {
            val v = nfcA.transceive(byteArrayOf(0x60))
            when (v.getOrNull(6)?.toInt()) {
                0x0F -> 0x29
                0x11 -> 0x83
                0x13 -> 0xE3
                else -> -1
            }
        } catch (e: IOException) {
            -1
        }
    }

    private fun writeNdef(nfcA: NfcA, ndef: ByteArray, cfgPage: Int) {
        // TLV：03 長度 內容 FE
        val tlv = if (ndef.size < 0xFF) {
            byteArrayOf(0x03, ndef.size.toByte()) + ndef + byteArrayOf(0xFE.toByte())
        } else {
            throw IOException("內容太長")
        }
        val padded = tlv + ByteArray((4 - tlv.size % 4) % 4)
        val lastUserPage = if (cfgPage > 0) cfgPage - 2 else 0x27
        val pages = padded.size / 4
        if (FIRST_USER_PAGE + pages - 1 > lastUserPage) throw IOException("標籤容量不足")
        for (i in 0 until pages) {
            writePage(nfcA, FIRST_USER_PAGE + i, padded.copyOfRange(i * 4, i * 4 + 4))
        }
    }

    private fun writePage(nfcA: NfcA, page: Int, data: ByteArray) {
        nfcA.transceive(byteArrayOf(0xA2.toByte(), page.toByte()) + data)
    }
}
