package com.yye.inspection.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yye.inspection.AppViewModel
import com.yye.inspection.Item
import com.yye.inspection.Screen
import com.yye.inspection.Tab
import com.yye.inspection.isOutOfRange
import kotlinx.coroutines.delay

/* ======================== 外框 ======================== */

@Composable
fun AppRoot(vm: AppViewModel, nfcAvailable: Boolean, nfcEnabled: Boolean, takePhoto: (String) -> Unit) {
    YyeTheme {
        Box(Modifier.fillMaxSize().background(C.Bg)) {
            when (vm.screen) {
                Screen.SETUP -> SetupScreen(vm)
                Screen.LOGIN -> LoginScreen(vm)
                Screen.HOME -> HomeScreen(vm, nfcAvailable, nfcEnabled)
                Screen.FORM -> FormScreen(vm, takePhoto)
                Screen.DONE -> DoneScreen(vm)
                Screen.REGISTER -> RegisterScreen(vm)
            }
            if (vm.busy) {
                Box(
                    Modifier.fillMaxSize().background(Color(0x66000000)).clickable(enabled = true) {},
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator(color = Color.White) }
            }
            vm.notice?.let { n ->
                AlertDialog(
                    onDismissRequest = { vm.notice = null },
                    confirmButton = { TextButton(onClick = { vm.notice = null }) { Text("ตกลง / 確定") } },
                    title = { Text(n.title, color = if (n.isError) C.Red else C.Navy, fontWeight = FontWeight.Bold) },
                    text = { if (n.text.isNotEmpty()) Text(n.text, color = C.Text, lineHeight = 22.sp) }
                )
            }
        }
    }
}

@Composable
private fun NavyHeader(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(C.Navy).padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
private fun Card(
    modifier: Modifier = Modifier,
    border: Color = C.Border,
    bg: Color = Color.White,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg)
            .border(1.dp, border, RoundedCornerShape(14.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

@Composable
private fun BigButton(th: String, zh: String, onClick: () -> Unit, color: Color = C.Navy, enabled: Boolean = true) {
    Button(
        onClick = onClick, enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(58.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, disabledContainerColor = Color(0xFF8A9BB5))
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(th, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(zh, fontSize = 12.sp, color = Color.White)
        }
    }
}

@Composable
private fun Field(
    value: String, onChange: (String) -> Unit, th: String, zh: String,
    password: Boolean = false, keyboard: KeyboardType = KeyboardType.Text, modifier: Modifier = Modifier
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(th, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = C.Text)
            Spacer(Modifier.width(6.dp))
            Text(zh, fontSize = 12.sp, color = C.Muted)
        }
        OutlinedTextField(
            value = value, onValueChange = onChange, singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = C.Blue, unfocusedBorderColor = C.Border)
        )
    }
}

/* ======================== 伺服器設定 ======================== */

@Composable
fun SetupScreen(vm: AppViewModel) {
    var url by remember { mutableStateOf(vm.serverUrl) }
    Column(Modifier.fillMaxSize().background(Color.White).imePadding().verticalScroll(rememberScrollState())) {
        NavyHeader {
            Bi("ตั้งค่าเซิร์ฟเวอร์", "伺服器設定", thColor = Color.White, zhColor = C.OnNavy, thSize = 22.sp, bold = true)
        }
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                "วางที่อยู่ Google Apps Script (ลงท้ายด้วย /exec)\n貼上 Google Apps Script 網頁應用程式網址（結尾是 /exec）",
                fontSize = 13.sp, color = C.Muted, lineHeight = 20.sp
            )
            Field(url, { url = it }, "ที่อยู่เซิร์ฟเวอร์", "網址", keyboard = KeyboardType.Uri)
            BigButton("ทดสอบและบันทึก", "測試連線並儲存", { vm.saveServerUrl(url) })
            if (vm.staff != null || vm.serverUrl.isNotBlank()) {
                OutlinedButton(onClick = { vm.cancelServerSetup() }, modifier = Modifier.fillMaxWidth()) {
                    Text("ยกเลิก · 取消", color = C.Muted)
                }
            }
        }
    }
}

/* ======================== 登入 ======================== */

@Composable
fun LoginScreen(vm: AppViewModel) {
    var id by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Color.White).imePadding().verticalScroll(rememberScrollState())) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                .background(C.Navy).padding(top = 48.dp, bottom = 36.dp, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                Modifier.size(width = 140.dp, height = 60.dp).clip(RoundedCornerShape(14.dp)).background(Color.White),
                contentAlignment = Alignment.Center
            ) { Text("YYE", color = C.Navy, fontSize = 28.sp, fontWeight = FontWeight.Bold) }
            Text("YUEN YONG ENTERPRISES CO.,LTD.", color = C.OnNavy, fontSize = 12.sp, letterSpacing = 1.sp)
            Bi("ระบบตรวจเช็คเครื่องจักร Utility", "Utility 設備巡檢系統",
                thColor = Color.White, zhColor = C.OnNavy, thSize = 22.sp, zhSize = 15.sp, bold = true, center = true)
        }
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Field(id, { id = it.uppercase() }, "รหัสพนักงาน", "員工編號")
            Field(pw, { pw = it }, "รหัสผ่าน", "密碼", password = true, keyboard = KeyboardType.Password)
            BigButton("เข้าสู่ระบบ", "登入", { vm.login(id, pw) })
            Text(
                "ล็อกอินได้ถึงหมดกะ แล้วระบบจะออกจากระบบอัตโนมัติ\n登入有效到本班結束，之後自動登出，換下一班人員登入",
                fontSize = 12.sp, color = C.Muted, textAlign = TextAlign.Center, lineHeight = 19.sp,
                modifier = Modifier.fillMaxWidth()
            )
            TextButton(onClick = { vm.openServerSetup() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("ตั้งค่าเซิร์ฟเวอร์ · 伺服器設定", fontSize = 12.sp, color = C.Muted)
            }
            Text("v${vm.appVersion} · ${vm.phoneModel}", fontSize = 11.sp, color = C.Muted,
                modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

/* ======================== 主畫面（三個分頁） ======================== */

@Composable
fun HomeScreen(vm: AppViewModel, nfcAvailable: Boolean, nfcEnabled: Boolean) {
    Column(Modifier.fillMaxSize()) {
        NavyHeader {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Color.White),
                    contentAlignment = Alignment.Center
                ) { Text("YYE", color = C.Navy, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
                Spacer(Modifier.width(10.dp))
                Bi("ระบบตรวจเช็ค Utility", "Utility 巡檢系統", Modifier.weight(1f),
                    thColor = Color.White, zhColor = C.OnNavy, thSize = 15.sp, zhSize = 12.sp, bold = true)
                Column(horizontalAlignment = Alignment.End) {
                    Text(vm.staff?.name ?: "", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(vm.staff?.id ?: "", color = C.OnNavy, fontSize = 12.sp)
                }
            }
            vm.shift?.let { s ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color(0x1FFFFFFF))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("วันที่ของกะ · 班別日期", color = C.OnNavy, fontSize = 11.sp)
                        Text(s.date, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                    Column(
                        Modifier.clip(RoundedCornerShape(10.dp)).background(Color.White)
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text("กะ · 班次", color = C.Muted, fontSize = 11.sp)
                        Text("${s.th} · ${s.zh}", color = C.Navy, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Box(Modifier.weight(1f)) {
            when (vm.tab) {
                Tab.SCAN -> ScanTab(vm, nfcAvailable, nfcEnabled)
                Tab.HISTORY -> HistoryTab(vm)
                Tab.ME -> MeTab(vm)
            }
        }
        Row(
            Modifier.fillMaxWidth().height(68.dp).background(Color.White).border(1.dp, C.Border),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TabButton("ตรวจเช็ค", "巡檢", vm.tab == Tab.SCAN, Modifier.weight(1f)) { vm.tab = Tab.SCAN }
            TabButton("ประวัติ", "記錄", vm.tab == Tab.HISTORY, Modifier.weight(1f)) { vm.tab = Tab.HISTORY }
            TabButton("บัญชี", "我的", vm.tab == Tab.ME, Modifier.weight(1f)) { vm.tab = Tab.ME }
        }
    }
}

@Composable
private fun TabButton(th: String, zh: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.fillMaxSize().clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.size(width = 28.dp, height = 4.dp).clip(RoundedCornerShape(2.dp))
            .background(if (selected) C.Navy else Color.Transparent))
        Spacer(Modifier.height(6.dp))
        Text("$th · $zh", fontSize = 12.sp, color = if (selected) C.Navy else C.Muted,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun NfcIcon(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val sw = w * 0.07f
        drawRoundRect(color, topLeft = Offset(w * 0.3f, w * 0.12f), size = Size(w * 0.4f, w * 0.76f),
            cornerRadius = CornerRadius(w * 0.08f), style = Stroke(sw))
        drawLine(color, Offset(w * 0.43f, w * 0.76f), Offset(w * 0.57f, w * 0.76f), sw, StrokeCap.Round)
        drawArc(color, 120f, 120f, false, topLeft = Offset(w * 0.02f, w * 0.32f), size = Size(w * 0.36f, w * 0.36f), style = Stroke(sw, cap = StrokeCap.Round))
        drawArc(color, -60f, 120f, false, topLeft = Offset(w * 0.62f, w * 0.32f), size = Size(w * 0.36f, w * 0.36f), style = Stroke(sw, cap = StrokeCap.Round))
    }
}

@Composable
private fun ScanTab(vm: AppViewModel, nfcAvailable: Boolean, nfcEnabled: Boolean) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (!nfcAvailable) {
            Card(border = C.Red, bg = C.RedSoft) { Bi("โทรศัพท์นี้ไม่มี NFC", "這支手機沒有 NFC，無法使用", thColor = C.Red, bold = true) }
        } else if (!nfcEnabled) {
            Card(border = C.Red, bg = C.RedSoft) { Bi("กรุณาเปิด NFC ในการตั้งค่า", "請到手機設定開啟 NFC", thColor = C.Red, bold = true) }
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White)
                .border(1.dp, C.Border, RoundedCornerShape(20.dp)).padding(vertical = 30.dp, horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(Modifier.size(150.dp).clip(CircleShape).background(C.Soft), contentAlignment = Alignment.Center) {
                Box(Modifier.size(108.dp).clip(CircleShape).background(C.Blue), contentAlignment = Alignment.Center) {
                    NfcIcon(60.dp, Color.White)
                }
            }
            Bi("กรุณาแตะโทรศัพท์ที่แท็ก NFC ของเครื่องจักร", "請用手機感應設備上的 NFC 標籤",
                thSize = 20.sp, zhSize = 16.sp, zhColor = C.Navy, bold = true, center = true)
            Text(
                "แบบฟอร์มจะเปิดหลังแตะแท็กเท่านั้น\n感應後才會打開該設備的檢查表",
                fontSize = 12.sp, color = C.Muted, textAlign = TextAlign.Center, lineHeight = 19.sp
            )
        }
        if (vm.pendingCount > 0) {
            Card(border = Color(0xFFF2C58C), bg = C.OrangeSoft) {
                Bi("มีข้อมูลรอส่ง ${vm.pendingCount} รายการ", "有 ${vm.pendingCount} 筆離線資料等待上傳，連上網路會自動上傳",
                    thColor = C.Orange, bold = true)
                TextButton(onClick = { vm.flushQueue() }) { Text("ส่งตอนนี้ · 立即上傳", color = C.Orange) }
            }
        }
        if (vm.failedCount > 0) {
            Card(border = C.Red, bg = C.RedSoft) {
                Bi("มีข้อมูลส่งไม่สำเร็จ ${vm.failedCount} รายการ", "${vm.failedCount} 筆離線資料被伺服器拒收（例如超過時限），請通知主管",
                    thColor = C.Red, bold = true)
            }
        }
    }
}

@Composable
private fun HistoryTab(vm: AppViewModel) {
    LaunchedEffect(Unit) { vm.loadHistory() }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bi("ประวัติ 7 วันล่าสุด", "最近 7 天的記錄（只能查看）", Modifier.weight(1f), bold = true)
            TextButton(onClick = { vm.loadHistory() }) { Text("รีเฟรช · 重新整理", color = C.Blue) }
        }
        if (vm.history.isEmpty()) {
            Text("ยังไม่มีข้อมูล\n還沒有記錄", color = C.Muted, fontSize = 13.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(24.dp))
        }
        vm.history.forEach { r ->
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${r.device} · ${r.deviceName}", fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        color = C.Text, modifier = Modifier.weight(1f))
                    val bad = r.abnormal > 0
                    Text(
                        if (bad) "ผิดปกติ ${r.abnormal} · 異常" else "ปกติ · 正常",
                        fontSize = 12.sp, color = if (bad) Color.White else C.Navy,
                        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(if (bad) C.Red else C.Soft)
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
                Text("${r.date} ${r.shift} ｜ ${r.scanTime.takeLast(8)} → ${r.submitTime.takeLast(8)}", fontSize = 12.sp, color = C.Muted)
                if (r.weekly) Text("含每週項目 · รวมรายการประจำสัปดาห์", fontSize = 12.sp, color = C.Muted)
            }
        }
    }
}

@Composable
private fun MeTab(vm: AppViewModel) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card {
            Text(vm.staff?.name ?: "", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = C.Text)
            Text("${vm.staff?.id ?: ""} · ${vm.staff?.role ?: ""}", fontSize = 13.sp, color = C.Muted)
            vm.shift?.let {
                Text("กะ · 班次：${it.th} · ${it.zh}（${it.date}）\nออกจากระบบอัตโนมัติ · 自動登出：${vm.fmtTime(it.endsAt).take(16)}",
                    fontSize = 13.sp, color = C.Text, lineHeight = 20.sp)
            }
        }
        BigButton("เปลี่ยนผู้ใช้ / ออกจากระบบ", "換人 / 登出", { vm.logout() }, color = C.Blue)
        Card {
            Bi("ข้อมูลรอส่ง", "離線待上傳：${vm.pendingCount} 筆　被拒收：${vm.failedCount} 筆", bold = true)
            TextButton(onClick = { vm.flushQueue() }) { Text("ส่งตอนนี้ · 立即上傳", color = C.Blue) }
        }
        if (vm.staff?.isSupervisor == true) {
            Text("สำหรับหัวหน้า · 主管功能", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = C.Muted)
            BigButton("ลงทะเบียนแท็ก NFC", "登記 NFC 標籤", { vm.openRegister() })
            OutlinedButton(onClick = { vm.openServerSetup() }, modifier = Modifier.fillMaxWidth()) {
                Text("ตั้งค่าเซิร์ฟเวอร์ · 伺服器設定", color = C.Navy)
            }
            OutlinedButton(onClick = { vm.refreshConfig() }, modifier = Modifier.fillMaxWidth()) {
                Text("อัปเดตข้อมูลเครื่อง · 更新設備與項目資料", color = C.Navy)
            }
        }
        Text("App v${vm.appVersion} · ${vm.phoneModel} · ID ${vm.phoneId.takeLast(8)}", fontSize = 11.sp, color = C.Muted)
    }
}

/* ======================== 檢查表 ======================== */

@Composable
fun FormScreen(vm: AppViewModel, takePhoto: (String) -> Unit) {
    val insp = vm.inspection ?: return
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var confirmExit by remember { mutableStateOf(false) }
    LaunchedEffect(insp.scanTime) {
        while (true) { now = System.currentTimeMillis(); delay(1000) }
    }
    BackHandler { confirmExit = true }

    val remain = ((insp.expiresAt - now) / 1000L).coerceAtLeast(0L)
    val expired = remain <= 0
    val daily = insp.items.filter { !it.isWeekly }
    val weekly = insp.items.filter { it.isWeekly }
    val missing = vm.missingCount()

    Column(Modifier.fillMaxSize().imePadding()) {
        NavyHeader {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (insp.offline) "ออฟไลน์ · 離線模式" else "${insp.shift.th} · ${insp.shift.zh}",
                    color = Color.White, fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(20.dp))
                        .background(if (insp.offline) C.Orange else Color(0x24FFFFFF)).padding(horizontal = 10.dp, vertical = 4.dp)
                )
                Spacer(Modifier.weight(1f))
                Text(
                    if (expired) "หมดเวลา · 已逾時" else "เหลือ · 剩餘 %02d:%02d".format(remain / 60, remain % 60),
                    color = if (expired) Color.White else C.Navy, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(if (expired) C.Red else Color.White)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Text(insp.device.code, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(insp.device.name, color = C.OnNavy, fontSize = 13.sp)
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 自動記錄、不可修改
            Card(bg = C.Locked, border = C.Locked) {
                Text("🔒 บันทึกอัตโนมัติ แก้ไขไม่ได้ · 自動記錄，不可修改", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3D4E68))
                InfoRow("เวลาแตะแท็ก · 感應時間", vm.fmtTime(insp.scanTime))
                InfoRow("ผู้ตรวจเช็ค · 巡檢人員", "${vm.staff?.name ?: ""}（${vm.staff?.id ?: ""}）")
                InfoRow("โทรศัพท์ · 使用手機", "${vm.phoneModel}\nID ${vm.phoneId.takeLast(8)}")
                InfoRow("แท็ก NFC · 標籤序號", insp.uid)
            }

            SectionTitle("รายการประจำกะ (${daily.size})", "每班檢查項目")
            daily.forEach { ItemCard(vm, it, takePhoto) }

            if (weekly.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                SectionTitle("รายการประจำสัปดาห์ (${weekly.size})", "每週檢查項目")
                if (insp.overdueDays > 0) {
                    Card(border = Color(0xFFF2C58C), bg = C.OrangeSoft) {
                        Bi("ยังไม่ได้ทำรายการประจำสัปดาห์ (ช้า ${insp.overdueDays} วัน)",
                            "本週的每週項目還沒做（已延遲 ${insp.overdueDays} 天），請一起補做", thColor = C.Orange, bold = true, thSize = 14.sp)
                    }
                }
                weekly.forEach { ItemCard(vm, it, takePhoto) }
            }

            Spacer(Modifier.height(6.dp))
            BigButton(
                if (expired) "หมดเวลา กรุณาแตะแท็กใหม่" else if (missing > 0) "ยังไม่ได้กรอก $missing รายการ" else "ส่งผลการตรวจ",
                if (expired) "已超過時限，請放棄後重新感應" else if (missing > 0) "還有 $missing 項未完成" else "提交檢查結果",
                { vm.submit() },
                enabled = !expired && missing == 0
            )
            TextButton(onClick = { confirmExit = true }, modifier = Modifier.fillMaxWidth()) {
                Text("ยกเลิก · 放棄（不儲存）", color = C.Muted)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("ยกเลิกการตรวจ? / 放棄這次檢查？", fontWeight = FontWeight.Bold) },
            text = { Text("ข้อมูลที่กรอกจะไม่ถูกบันทึก\n已填寫的內容不會儲存") },
            confirmButton = { TextButton(onClick = { confirmExit = false; vm.cancelForm() }) { Text("ยกเลิก · 放棄", color = C.Red) } },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("กลับไปกรอก · 繼續填寫") } }
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row {
        Text(label, fontSize = 12.sp, color = Color(0xFF4A5B75), modifier = Modifier.width(140.dp), lineHeight = 17.sp)
        Text(value, fontSize = 12.sp, color = C.Text, fontWeight = FontWeight.Medium, lineHeight = 17.sp)
    }
}

@Composable
private fun SectionTitle(th: String, zh: String) {
    Bi(th, zh, Modifier.padding(start = 4.dp, top = 6.dp), bold = true)
}

@Composable
private fun ItemCard(vm: AppViewModel, item: Item, takePhoto: (String) -> Unit) {
    val a = vm.answers[item.no] ?: return
    val abnormal = vm.isAbnormal(item)
    Card(border = if (abnormal) C.Red else C.Border) {
        Row {
            Box(Modifier.size(26.dp).clip(CircleShape).background(C.Soft), contentAlignment = Alignment.Center) {
                Text(item.no, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = C.Navy)
            }
            Spacer(Modifier.width(10.dp))
            Bi(item.th, item.zh, Modifier.weight(1f), thSize = 14.sp, zhSize = 12.sp)
        }
        Text(
            "เกณฑ์ · 標準：${item.criterion}", fontSize = 12.sp, color = Color(0xFF3D4E68),
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(C.Bg).padding(horizontal = 8.dp, vertical = 4.dp)
        )
        if (item.isNumber) {
            val out = item.isOutOfRange(a.value)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = a.value,
                    onValueChange = { v -> a.value = v.filter { it.isDigit() || it == '.' || it == '-' }.take(8) },
                    singleLine = true,
                    placeholder = { Text("กรอกค่า · 輸入讀數", fontSize = 14.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = C.Text),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = when (out) { true -> C.Red; false -> C.Blue; null -> C.Blue },
                        unfocusedBorderColor = when (out) { true -> C.Red; false -> C.Blue; null -> C.Border }
                    )
                )
                Spacer(Modifier.width(10.dp))
                Text(item.unit, fontSize = 14.sp, color = Color(0xFF3D4E68), modifier = Modifier.width(64.dp))
            }
            Text(
                when (out) {
                    true -> "✕ เกินเกณฑ์ ระบบบันทึกเป็นผิดปกติ · 超出範圍，已自動標記異常"
                    false -> "✓ อยู่ในเกณฑ์ · 在範圍內"
                    null -> "ยังไม่ได้กรอก · 尚未填寫"
                },
                fontSize = 12.sp, fontWeight = FontWeight.Medium,
                color = when (out) { true -> C.Red; false -> C.Blue; null -> C.Muted }
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceButton("✓ ปกติ · 正常", a.result == "正常", C.Blue, Modifier.weight(1f)) { a.result = "正常" }
                ChoiceButton("✕ ผิดปกติ · 異常", a.result == "異常", C.Red, Modifier.weight(1f)) { a.result = "異常" }
            }
        }
        if (abnormal) AbnormalBox(vm, item.no, a, takePhoto)
    }
}

@Composable
private fun ChoiceButton(label: String, selected: Boolean, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(50.dp).clip(RoundedCornerShape(10.dp))
            .background(if (selected) color else Color.White)
            .border(2.dp, color, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) Color.White else color, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

/** 異常時：必填說明 + 相機拍照 */
@Composable
private fun AbnormalBox(vm: AppViewModel, itemNo: String, a: com.yye.inspection.AnswerState, takePhoto: (String) -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.RedSoft).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("รายละเอียดความผิดปกติ * · 異常說明（必填）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = C.Red)
        OutlinedTextField(
            value = a.note, onValueChange = { a.note = it.take(300) },
            modifier = Modifier.fillMaxWidth(), minLines = 2,
            placeholder = { Text("เช่น ระดับน้ำมันต่ำ · 例：油位偏低", fontSize = 13.sp) },
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
                focusedBorderColor = C.Red, unfocusedBorderColor = Color(0xFFF3B5B5)
            )
        )
        Text("ถ่ายรูปหน้างาน * · 現場拍照（必填，只能用相機）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = C.Red)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            a.photos.forEach { path ->
                val bmp = remember(path) {
                    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 8 })?.asImageBitmap()
                }
                Box(Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)).background(Color.DarkGray)) {
                    if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Text(
                        "✕", color = Color.White, fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.TopEnd).clip(CircleShape).background(Color(0x99000000))
                            .clickable { vm.removePhoto(itemNo, path) }.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            if (a.photos.size < 3) {
                Box(
                    Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)).background(Color.White)
                        .border(2.dp, C.Blue, RoundedCornerShape(8.dp)).clickable { takePhoto(itemNo) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("📷\nถ่ายรูป\n拍照", color = C.Blue, fontSize = 11.sp, textAlign = TextAlign.Center, lineHeight = 14.sp)
                }
            }
        }
        Text("แจ้งหัวหน้าและผู้จัดการหลังส่ง · 提交後組長、經理可在異常記錄查看", fontSize = 11.sp, color = C.Muted)
    }
}

/* ======================== 提交完成 ======================== */

@Composable
fun DoneScreen(vm: AppViewModel) {
    val d = vm.done
    LaunchedEffect(d) {
        delay(if (d?.queued == true) 4000 else 2500)
        vm.backHome()
    }
    Column(
        Modifier.fillMaxSize().background(C.Navy).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically)
    ) {
        Box(Modifier.size(120.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            Text("✓", color = C.Blue, fontSize = 64.sp, fontWeight = FontWeight.Bold)
        }
        if (d?.queued == true) {
            Bi("บันทึกในเครื่องแล้ว", "已暫存在手機，有網路後自動上傳",
                thColor = Color.White, zhColor = C.OnNavy, thSize = 26.sp, zhSize = 16.sp, bold = true, center = true)
        } else {
            Bi("ส่งผลเรียบร้อย", "已提交成功",
                thColor = Color.White, zhColor = C.OnNavy, thSize = 26.sp, zhSize = 17.sp, bold = true, center = true)
        }
        if (d != null) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x1AFFFFFF)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DoneRow("เครื่อง · 設備", "${d.deviceCode}")
                DoneRow("กะ · 班次", d.shift)
                DoneRow("เวลาส่ง · 提交時間", d.time)
                DoneRow("ทั้งหมด / ปกติ / ผิดปกติ", "${d.total} / ${d.normal} / ${d.abnormal}")
            }
        }
        Text("ปิดอัตโนมัติ · 自動關閉，回到感應畫面", color = C.OnNavy, fontSize = 13.sp)
    }
}

@Composable
private fun DoneRow(label: String, value: String) {
    Row {
        Text(label, color = C.OnNavy, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

/* ======================== 主管：登記標籤 ======================== */

@Composable
fun RegisterScreen(vm: AppViewModel) {
    BackHandler { vm.closeRegister() }
    val devices = vm.config?.allDevices ?: emptyList()
    Column(Modifier.fillMaxSize()) {
        NavyHeader {
            TextButton(onClick = { vm.closeRegister() }) { Text("‹ กลับ · 返回", color = Color.White) }
            Bi("ลงทะเบียนแท็ก NFC", "登記 NFC 標籤", thColor = Color.White, zhColor = C.OnNavy, thSize = 22.sp, bold = true)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("① เลือกเครื่อง · 選擇設備　② แตะแท็กค้างไว้ 2 วินาที · 讓手機貼住標籤約 2 秒",
                fontSize = 13.sp, color = C.Text, lineHeight = 20.sp)
            if (devices.isEmpty()) {
                Text("ไม่มีข้อมูลเครื่อง · 沒有設備資料，請確認網路後按「更新設備與項目資料」", color = C.Muted, fontSize = 13.sp)
            }
            devices.forEach { d ->
                val sel = vm.registerDevice?.code == d.code
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (sel) C.Soft else Color.White)
                        .border(2.dp, if (sel) C.Blue else C.Border, RoundedCornerShape(12.dp))
                        .clickable { vm.registerDevice = d; vm.registerResult = null }.padding(12.dp)
                ) {
                    Text("${d.code} · ${d.name}", fontWeight = FontWeight.Bold, color = C.Text, fontSize = 14.sp)
                    Text(
                        if (d.uid.isBlank()) "ยังไม่มีแท็ก · 尚未登記" else "แท็กปัจจุบัน · 目前標籤：${d.uid}",
                        fontSize = 12.sp, color = if (d.uid.isBlank()) C.Orange else C.Muted
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = vm.registerProtect, onCheckedChange = { vm.registerProtect = it })
                Text("ตั้งรหัสป้องกันการเขียนทับ · 設定寫入密碼（建議）", fontSize = 13.sp, color = C.Text)
            }
            vm.registerDevice?.let {
                Card(border = C.Blue, bg = C.Soft) {
                    Bi("แตะแท็กสำหรับ ${it.code} ตอนนี้", "現在請感應要貼在 ${it.code} 的標籤", thColor = C.Navy, bold = true)
                }
            }
            vm.registerResult?.let {
                Card(border = C.Blue) { Bi("ลงทะเบียนสำเร็จ", "登記成功：$it", thColor = C.Blue, bold = true) }
            }
        }
    }
}
