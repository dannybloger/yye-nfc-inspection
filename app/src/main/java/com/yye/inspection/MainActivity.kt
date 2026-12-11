package com.yye.inspection

import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.FileProvider
import com.yye.inspection.ui.AppRoot
import java.io.File

class MainActivity : ComponentActivity() {

    private val vm: AppViewModel by viewModels()
    private var nfc: NfcAdapter? = null
    val nfcEnabled = mutableStateOf(true)

    private var pendingPhotoItem: String? = null
    private var pendingPhotoFile: File? = null

    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val item = pendingPhotoItem
        val file = pendingPhotoFile
        pendingPhotoItem = null
        pendingPhotoFile = null
        if (ok && item != null && file != null && file.length() > 0) vm.addPhoto(item, file) else file?.delete()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nfc = NfcAdapter.getDefaultAdapter(this)
        pendingPhotoItem = savedInstanceState?.getString("photoItem")
        pendingPhotoFile = savedInstanceState?.getString("photoFile")?.let { File(it) }
        setContent {
            AppRoot(vm = vm, nfcAvailable = nfc != null, nfcEnabled = nfcEnabled.value, takePhoto = ::takePhoto)
        }
        handleTagIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pendingPhotoItem?.let { outState.putString("photoItem", it) }
        pendingPhotoFile?.let { outState.putString("photoFile", it.absolutePath) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleTagIntent(intent)
    }

    /** 由標籤啟動 App 時，直接處理那次感應 */
    private fun handleTagIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        if (action != NfcAdapter.ACTION_NDEF_DISCOVERED && action != NfcAdapter.ACTION_TAG_DISCOVERED &&
            action != NfcAdapter.ACTION_TECH_DISCOVERED) return
        val tag: Tag? = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
        } else {
            @Suppress("DEPRECATION") intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
        }
        if (tag != null) vm.onTag(tag)
        setIntent(Intent(this, MainActivity::class.java))
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
        val adapter = nfc ?: return
        nfcEnabled.value = adapter.isEnabled
        // App 在前景時由 App 自己接收感應，不跳出系統選單
        adapter.enableReaderMode(
            this,
            { tag -> runOnUiThread { vm.onTag(tag) } },
            NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
                NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V,
            Bundle().apply { putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, 250) }
        )
    }

    override fun onPause() {
        super.onPause()
        nfc?.disableReaderMode(this)
    }

    /** 只開相機，不能從相簿選 */
    private fun takePhoto(itemNo: String) {
        val dir = File(cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "raw_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
        pendingPhotoItem = itemNo
        pendingPhotoFile = file
        try {
            takePicture.launch(uri)
        } catch (e: Exception) {
            pendingPhotoItem = null
            pendingPhotoFile = null
            vm.notice = Notice("ไม่พบกล้อง / 找不到相機", e.message ?: "")
        }
    }
}
