/**
 * YYE Utility 巡檢系統 — Google Apps Script 後端
 * 版本 1.0.1
 *
 * 使用方式（摘要，完整步驟見交付說明）：
 * 1. 在 Google 試算表：擴充功能 → Apps Script，貼上本檔案，儲存。
 * 2. 回到試算表重新整理，上方出現「巡檢系統」選單 → 「① 初始化」。
 * 3. Apps Script：部署 → 新增部署作業 → 網頁應用程式
 *    執行身分：我；誰可以存取：所有人 → 部署，複製網址給 App。
 * 4. 修改程式後：部署 → 管理部署作業 → 編輯 → 版本選「新版本」，網址不變。
 *
 * 日常維護全部在試算表裡做：
 * - 設定：班次時間、提交時限、每週檢查日
 * - 設備清單：設備編號、名稱、使用哪個檢查模板、NFC 序號（由主管在 App 登記）
 * - 檢查項目：每個模板的項目、頻率、輸入方式、上下限（誤差就在這裡改）
 * - 人員帳號：員工編號、姓名、密碼（輸入後自動加密）、角色（員工 / 主管）
 * - 巡檢記錄 / 檢查明細 / 異常記錄：App 自動寫入
 */

const APP_VERSION = '1.0.1';
const TZ = 'Asia/Bangkok';
const TZ_OFFSET = '+07:00'; // 泰國沒有夏令時間

const SHEETS = {
  SETTINGS: '設定',
  DEVICES: '設備清單',
  ITEMS: '檢查項目',
  STAFF: '人員帳號',
  RECORDS: '巡檢記錄',
  DETAILS: '檢查明細',
  ABNORMAL: '異常記錄'
};

const HEADERS = {
  SETTINGS: ['設定項目', '設定值', '說明'],
  DEVICES: ['設備編號', '設備名稱', '檢查模板', 'NFC序號', '啟用', '備註'],
  ITEMS: ['檢查模板', '項目序號', '項目（泰文）', '項目（中文）', '頻率', '輸入方式', '下限', '上限', '單位', '標準說明', '排序', '啟用'],
  STAFF: ['員工編號', '姓名', '密碼', '角色', '啟用'],
  RECORDS: ['記錄ID', '班別日期', '班次', '設備編號', '設備名稱', '員工編號', '姓名', '感應時間', '提交時間', '現場分鐘', '手機型號', '手機ID', 'NFC序號', '含每週項目', '正常項數', '異常項數', '離線提交', 'App版本', '主管審核'],
  DETAILS: ['記錄ID', '班別日期', '班次', '設備編號', '項目序號', '項目', '頻率', '數值/結果', '標準', '判定', '異常說明', '照片'],
  ABNORMAL: ['記錄ID', '發現時間', '班別日期', '班次', '設備編號', '項目序號', '項目', '數值/結果', '異常說明', '照片', '發現人員', '處理狀態', '處理說明', '處理人', '處理日期']
};

const DEFAULT_SETTINGS = [
  ['日班開始', '08:00', '日班開始時間（24 小時制，例 08:00）'],
  ['夜班開始', '20:00', '夜班開始時間；夜班跨過午夜，凌晨的資料算在前一天的夜班'],
  ['提交時限分鐘', 15, '感應標籤後必須在幾分鐘內提交'],
  ['每週檢查日', 1, '每週項目在星期幾做：1=星期一 … 7=星期日；沒做會在之後幾天提醒補做'],
  ['離線最長小時', 24, '手機沒網路時，資料最多可以晚幾小時上傳'],
  ['照片資料夾ID', '', '初始化時自動建立，請勿修改']
];

const DEFAULT_DEVICES = [
  ['ACP-01', 'Air Comp. Fusheng SA37A 37kW', 'AIR_COMP', '', '是', ''],
  ['ACP-02', 'Air Comp. Fusheng SA37A 37kW', 'AIR_COMP', '', '是', ''],
  ['ACP-03', 'Air Comp. Fusheng SA37A 37kW', 'AIR_COMP', '', '是', ''],
  ['ACP-04', 'Air Comp. Fusheng SA37A 37kW', 'AIR_COMP', '', '是', '']
];

const DEFAULT_ITEMS = [
  ['AIR_COMP', '1', 'ตรวจเช็คอุณหภูมิน้ำมันหล่อลื่น (Oil Discharge Temp.)', '潤滑油溫度（排氣油溫）', '每班', '數值', 70, 90, '°C', '70.0 - 90.0 °C', 1, '是'],
  ['AIR_COMP', '2', 'ตรวจเช็คการเปิด-ปิดวาล์วน้ำ, น้ำมัน, ลม', '水、油、氣閥門開關位置', '每班', '正常異常', '', '', '', 'ถูกต้อง พร้อมใช้งาน / 正確，可正常使用', 2, '是'],
  ['AIR_COMP', '3', 'ตรวจเช็คแรงดันลมจ่าย (Discharge Air Pressure)', '排氣壓力', '每班', '數值', 7.5, 8.5, 'kg/cm²', '7.5 - 8.5 kg/cm²', 3, '是'],
  ['AIR_COMP', '4', 'ตรวจเช็คจุดรั่วซึมของน้ำมันและระบบลมขณะทำงาน', '運轉時油路、氣路有無洩漏', '每班', '正常異常', '', '', '', 'ไม่มีจุดรั่วซึม / 無洩漏', 4, '是'],
  ['AIR_COMP', '5', 'ตรวจเช็คแรงดันน้ำมันหล่อลื่น / Differential Pressure', '潤滑油壓力 / 壓差', '每班', '數值', 4.5, 6.5, 'kg/cm²', '4.5 - 6.5 kg/cm²', 5, '是'],
  ['AIR_COMP', '6', 'ตรวจเช็คเสียงและการสั่นสะเทือนผิดปกติขณะทำงาน', '運轉時有無異常聲音、振動', '每班', '正常異常', '', '', '', 'ปกติ ไม่มีเสียงดังผิดปกติ / 正常，無異響', 6, '是'],
  ['AIR_COMP', '7', 'ตรวจเช็คสัญญาณเตือนไฟโชว์ (Alarm) ที่หน้าจอควบคุม', '控制面板有無警報', '每班', '正常異常', '', '', '', 'ไม่มีแจ้งเตือน / 無警報', 7, '是'],
  ['AIR_COMP', '8', '5S พื้นที่รอบเครื่องจักร', '機器周邊 5S', '每週', '正常異常', '', '', '', 'สะอาด / 乾淨', 8, '是'],
  ['AIR_COMP', '9', 'ตรวจเช็คระดับน้ำมันหล่อลื่น (Oil Sight Glass)', '潤滑油位（油位視窗）', '每週', '正常異常', '', '', '', 'อยู่ในระดับ Medium (Min-Max) / 在 Min–Max 之間', 9, '是'],
  ['AIR_COMP', '10', 'ตรวจเช็คและเป่าทำความสะอาด Air Filter ภายใน', '檢查並吹掃內部空氣濾芯', '每週', '正常異常', '', '', '', 'สะอาด ไม่อุดตัน / 乾淨，無堵塞', 10, '是'],
  ['AIR_COMP', '11', 'ตรวจเช็คและทำความสะอาดแผ่นกรองฝุ่นตู้ (Pre-filter)', '檢查並清潔機櫃防塵濾網', '每週', '正常異常', '', '', '', 'สะอาด ไม่อุดตัน / 乾淨，無堵塞', 11, '是'],
  ['AIR_COMP', '12', 'ตรวจเช็คการทำงานของ Auto Drain ถังพักลม', '儲氣罐自動排水器', '每週', '正常異常', '', '', '', 'Drain น้ำปกติ ไม่อุดตัน / 排水正常，無堵塞', 12, '是'],
  ['AIR_COMP', '13a', 'ระบบ Load / Unload – แรงดันตัด (Unload)', '加載 / 卸載 – 卸載壓力', '每週', '數值', 8.3, 8.7, 'kg/cm²', 'ตัด 8.5 kg/cm² / 卸載 8.5（誤差暫定 ±0.2）', 13, '是'],
  ['AIR_COMP', '13b', 'ระบบ Load / Unload – แรงดันต่อ (Load)', '加載 / 卸載 – 加載壓力', '每週', '數值', 7.3, 7.7, 'kg/cm²', 'ต่อ 7.5 kg/cm² / 加載 7.5（誤差暫定 ±0.2）', 14, '是'],
  ['AIR_COMP', '14', 'ตรวจเช็คสภาพสายพาน / Coupling และความได้ศูนย์', '皮帶 / 聯軸器狀況與對中', '每週', '正常異常', '', '', '', 'หมุนได้ Center ไม่ชำรุด/แตกร้าว / 對中，無損壞、裂痕', 15, '是']
];

const SHIFT_LABEL = {
  DAY: { code: 'D', zh: '日班', th: 'กะเช้า' },
  NIGHT: { code: 'N', zh: '夜班', th: 'กะดึก' }
};

/* ============================================================
 * 試算表選單與初始化
 * ============================================================ */

function onOpen() {
  SpreadsheetApp.getUi()
    .createMenu('巡檢系統')
    .addItem('① 初始化（第一次使用）', 'setup')
    .addItem('② 測試：模擬一次巡檢', 'selfTest')
    .addToUi();
}

function setup() {
  const ss = SpreadsheetApp.getActive();
  const props = PropertiesService.getScriptProperties();
  if (!props.getProperty('SECRET')) {
    props.setProperty('SECRET', Utilities.getUuid() + Utilities.getUuid());
  }

  const settings = ensureSheet_(ss, SHEETS.SETTINGS, HEADERS.SETTINGS);
  settings.getRange('B:B').setNumberFormat('@'); // 避免 08:00 被轉成時間格式
  if (settings.getLastRow() < 2) writeRows_(settings, DEFAULT_SETTINGS);

  const devices = ensureSheet_(ss, SHEETS.DEVICES, HEADERS.DEVICES);
  devices.getRange('D:D').setNumberFormat('@');
  if (devices.getLastRow() < 2) writeRows_(devices, DEFAULT_DEVICES);
  setDropdown_(devices, 5, ['是', '否']);

  const items = ensureSheet_(ss, SHEETS.ITEMS, HEADERS.ITEMS);
  items.getRange('B:B').setNumberFormat('@');
  if (items.getLastRow() < 2) writeRows_(items, DEFAULT_ITEMS);
  setDropdown_(items, 5, ['每班', '每週']);
  setDropdown_(items, 6, ['數值', '正常異常']);
  setDropdown_(items, 12, ['是', '否']);

  const staff = ensureSheet_(ss, SHEETS.STAFF, HEADERS.STAFF);
  staff.getRange('A:C').setNumberFormat('@');
  if (staff.getLastRow() < 2) {
    writeRows_(staff, [
      ['ADMIN', '主管（測試）', hashPassword_('1234'), '主管', '是'],
      ['EMP-001', '員工（測試）', hashPassword_('1234'), '員工', '是']
    ]);
  }
  setDropdown_(staff, 4, ['員工', '主管']);
  setDropdown_(staff, 5, ['是', '否']);

  const records = ensureSheet_(ss, SHEETS.RECORDS, HEADERS.RECORDS);
  records.getRange('S2:S').insertCheckboxes();
  ensureSheet_(ss, SHEETS.DETAILS, HEADERS.DETAILS);
  const abnormal = ensureSheet_(ss, SHEETS.ABNORMAL, HEADERS.ABNORMAL);
  setDropdown_(abnormal, 12, ['未處理', '處理中', '已完成']);

  // 照片資料夾
  const cfg = readSettings_();
  let folderId = cfg['照片資料夾ID'];
  let folderOk = false;
  if (folderId) {
    try { DriveApp.getFolderById(folderId); folderOk = true; } catch (err) { folderOk = false; }
  }
  if (!folderOk) {
    const folder = DriveApp.createFolder('YYE 巡檢照片');
    folderId = folder.getId();
    setSetting_('照片資料夾ID', folderId);
  }

  const def = ss.getSheetByName('工作表1') || ss.getSheetByName('Sheet1');
  if (def && def.getLastRow() === 0 && ss.getSheets().length > 1) ss.deleteSheet(def);

  SpreadsheetApp.getUi().alert(
    '初始化完成',
    '已建立所有分頁與「YYE 巡檢照片」資料夾。\n\n' +
    '測試帳號：\n主管 ADMIN / 1234\n員工 EMP-001 / 1234\n\n' +
    '正式使用前，請在「人員帳號」分頁直接改掉密碼（輸入後會自動加密）。\n\n' +
    '下一步：部署 → 新增部署作業 → 網頁應用程式。',
    SpreadsheetApp.getUi().ButtonSet.OK
  );
}

function ensureSheet_(ss, name, headers) {
  let sh = ss.getSheetByName(name);
  if (!sh) sh = ss.insertSheet(name);
  const first = sh.getRange(1, 1, 1, headers.length);
  if (String(sh.getRange(1, 1).getValue()) !== headers[0]) {
    first.setValues([headers]);
  }
  first.setFontWeight('bold').setBackground('#0B3A82').setFontColor('#FFFFFF');
  sh.setFrozenRows(1);
  return sh;
}

function writeRows_(sh, rows) {
  if (!rows.length) return;
  sh.getRange(sh.getLastRow() + 1, 1, rows.length, rows[0].length).setValues(rows);
}

function setDropdown_(sh, col, values) {
  const rule = SpreadsheetApp.newDataValidation().requireValueInList(values, true).setAllowInvalid(false).build();
  sh.getRange(2, col, Math.max(sh.getMaxRows() - 1, 1), 1).setDataValidation(rule);
}

/** 在「人員帳號」的密碼欄輸入密碼後，自動換成加密值 */
function onEdit(e) {
  if (!e || !e.range) return;
  const sh = e.range.getSheet();
  if (sh.getName() !== SHEETS.STAFF) return;
  const pwCol = HEADERS.STAFF.indexOf('密碼') + 1;
  const r = e.range;
  if (pwCol < r.getColumn() || pwCol > r.getLastColumn()) return;
  for (let row = r.getRow(); row <= r.getLastRow(); row++) {
    if (row === 1) continue;
    const cell = sh.getRange(row, pwCol);
    const v = String(cell.getValue() || '');
    if (v && v.indexOf('sha256:') !== 0) cell.setValue(hashPassword_(v));
  }
}

/* ============================================================
 * API 入口
 * App 以 POST 傳送 JSON：{ action: '...', ... }
 * 回傳：{ ok: true, data: {...} } 或 { ok: false, code: '...', error: '...' }
 * ============================================================ */

function doGet() {
  return json_({ ok: true, data: { service: 'YYE Utility 巡檢系統', version: APP_VERSION, serverTime: Date.now() } });
}

function doPost(e) {
  let req;
  try {
    req = JSON.parse(e && e.postData && e.postData.contents ? e.postData.contents : '{}');
  } catch (err) {
    return json_(fail_('BAD_JSON', '資料格式錯誤'));
  }
  try {
    return json_(handle_(req));
  } catch (err) {
    if (err && err.apiCode) return json_(fail_(err.apiCode, err.message));
    console.error(err && err.stack ? err.stack : err);
    return json_(fail_('SERVER_ERROR', '伺服器錯誤：' + (err && err.message ? err.message : err)));
  }
}

function handle_(req) {
  switch (req.action) {
    case 'ping': return ok_({ version: APP_VERSION, serverTime: Date.now() });
    case 'login': return apiLogin_(req);
    case 'config': return apiConfig_(req);
    case 'scan': return apiScan_(req);
    case 'submit': return apiSubmit_(req);
    case 'history': return apiHistory_(req);
    case 'registerTag': return apiRegisterTag_(req);
    default: throw apiError_('UNKNOWN_ACTION', '未知的操作：' + req.action);
  }
}

/* ---------- 登入 ---------- */

function apiLogin_(req) {
  const staffId = String(req.staffId || '').trim().toUpperCase();
  const pw = String(req.password || '');
  const staff = findStaff_(staffId);
  if (!staff || staff['啟用'] !== '是' || staff['密碼'] !== hashPassword_(pw)) {
    throw apiError_('LOGIN_FAILED', 'รหัสพนักงานหรือรหัสผ่านไม่ถูกต้อง / 員工編號或密碼錯誤');
  }
  const shift = shiftAt_(new Date());
  const session = signToken_({
    k: 'session',
    sid: staff['員工編號'],
    role: staff['角色'],
    exp: shift.endsAt
  });
  return ok_({
    sessionToken: session,
    staff: { id: staff['員工編號'], name: staff['姓名'], role: staff['角色'] },
    shift: shiftOut_(shift)
  });
}

/* ---------- 取得設定（App 離線快取用） ---------- */

function apiConfig_(req) {
  const s = requireSession_(req, false);
  const cfg = readSettings_();
  const devices = readTable_(SHEETS.DEVICES).rows
    .filter(function (d) { return d['啟用'] === '是' && d['NFC序號']; })
    .map(function (d) {
      return { code: d['設備編號'], name: d['設備名稱'], template: d['檢查模板'], uid: normUid_(d['NFC序號']) };
    });
  const items = readItems_();
  const isSupervisor = s.staff['角色'] === '主管';
  const allDevices = isSupervisor ? readTable_(SHEETS.DEVICES).rows
    .filter(function (d) { return d['啟用'] === '是'; })
    .map(function (d) {
      return { code: d['設備編號'], name: d['設備名稱'], template: d['檢查模板'], uid: normUid_(d['NFC序號']) };
    }) : [];
  return ok_({
    allDevices: allDevices,
    staff: { id: s.staff['員工編號'], name: s.staff['姓名'], role: s.staff['角色'] },
    shift: shiftOut_(shiftAt_(new Date())),
    settings: {
      dayStart: cfg['日班開始'], nightStart: cfg['夜班開始'],
      submitMinutes: Number(cfg['提交時限分鐘']) || 15,
      weeklyDay: Number(cfg['每週檢查日']) || 1,
      offlineHours: Number(cfg['離線最長小時']) || 24
    },
    devices: devices,
    items: items
  });
}

/* ---------- 感應標籤 ---------- */

function apiScan_(req) {
  const s = requireSession_(req, false);
  const uid = normUid_(req.uid);
  if (!uid) throw apiError_('NO_UID', 'อ่านแท็กไม่ได้ / 讀不到標籤序號');
  const device = findDeviceByUid_(uid);
  if (!device) throw apiError_('TAG_UNKNOWN', 'แท็กนี้ยังไม่ได้ลงทะเบียน / 此標籤尚未登記，請通知主管');

  const now = new Date();
  const shift = shiftAt_(now);
  const recordId = makeRecordId_(device['設備編號'], shift);
  if (recordExists_(recordId)) {
    throw apiError_('ALREADY_DONE', 'เครื่องนี้ตรวจแล้วในกะนี้ / 這台設備本班已經檢查過');
  }

  const cfg = readSettings_();
  const minutes = Number(cfg['提交時限分鐘']) || 15;
  const weekly = weeklyStatus_(device['設備編號'], shift);
  const items = readItems_().filter(function (it) {
    return it.template === device['檢查模板'] && (it.frequency === '每班' || weekly.due);
  });
  if (!items.length) throw apiError_('NO_ITEMS', '此設備沒有設定檢查項目，請通知主管');

  const scanToken = signToken_({
    k: 'scan',
    jti: Utilities.getUuid(),
    sid: s.staff['員工編號'],
    dev: device['設備編號'],
    uid: uid,
    st: now.getTime(),
    exp: now.getTime() + minutes * 60000
  });

  return ok_({
    scanToken: scanToken,
    scanTime: now.getTime(),
    expiresAt: now.getTime() + minutes * 60000,
    device: { code: device['設備編號'], name: device['設備名稱'], template: device['檢查模板'] },
    shift: shiftOut_(shift),
    weekly: weekly,
    items: items
  });
}

/* ---------- 提交 ---------- */

function apiSubmit_(req) {
  const cfg = readSettings_();
  const minutes = Number(cfg['提交時限分鐘']) || 15;
  const offlineHours = Number(cfg['離線最長小時']) || 24;
  const now = new Date();

  let deviceCode, uid, scanTime, offline = false, jti = null;
  let s;

  if (req.scanToken) {
    s = requireSession_(req, false);
    const t = verifyToken_(req.scanToken, 'scan');
    if (!t) throw apiError_('SCAN_INVALID', 'กรุณาแตะแท็กใหม่ / 感應資料無效，請重新感應');
    if (now.getTime() > t.exp) throw apiError_('SCAN_EXPIRED', 'หมดเวลา กรุณาแตะแท็กใหม่ / 已超過提交時限，請重新感應');
    if (t.sid !== s.staff['員工編號']) throw apiError_('SCAN_INVALID', '感應資料與登入人員不符');
    if (CacheService.getScriptCache().get('jti_' + t.jti)) throw apiError_('ALREADY_DONE', '這次感應已經提交過');
    deviceCode = t.dev; uid = t.uid; scanTime = t.st; jti = t.jti;
  } else if (req.offline) {
    // 離線：手機沒網路時先存在手機，之後上傳
    s = requireSession_(req, true, offlineHours);
    offline = true;
    uid = normUid_(req.offline.uid);
    scanTime = Number(req.offline.scanTime);
    const clientSubmit = Number(req.offline.submitTime);
    if (!uid || !scanTime || !clientSubmit) throw apiError_('BAD_REQUEST', '離線資料不完整');
    if (clientSubmit - scanTime > minutes * 60000 || clientSubmit < scanTime) {
      throw apiError_('SCAN_EXPIRED', '離線資料超過提交時限');
    }
    if (now.getTime() - scanTime > offlineHours * 3600000) {
      throw apiError_('OFFLINE_TOO_OLD', '離線資料已超過 ' + offlineHours + ' 小時，無法上傳');
    }
    if (scanTime > now.getTime() + 5 * 60000) throw apiError_('BAD_TIME', '手機時間不正確');
    const d = findDeviceByUid_(uid);
    if (!d) throw apiError_('TAG_UNKNOWN', '此標籤尚未登記');
    deviceCode = d['設備編號'];
  } else {
    throw apiError_('BAD_REQUEST', '缺少感應資料');
  }

  const device = findDevice_(deviceCode);
  if (!device || device['啟用'] !== '是') throw apiError_('DEVICE_DISABLED', '此設備已停用');
  if (normUid_(device['NFC序號']) !== uid) throw apiError_('TAG_CHANGED', '此設備的標籤已更換，請重新感應');

  const shift = shiftAt_(new Date(scanTime));
  const recordId = makeRecordId_(deviceCode, shift);
  const weekly = weeklyStatus_(deviceCode, shift);
  const includeWeekly = !!req.includeWeekly;
  if (!offline && weekly.due && !includeWeekly) {
    throw apiError_('WEEKLY_REQUIRED', 'ต้องตรวจรายการประจำสัปดาห์ด้วย / 本次需要一起完成每週項目');
  }

  const allItems = readItems_().filter(function (it) {
    return it.template === device['檢查模板'] && (it.frequency === '每班' || includeWeekly);
  });
  const answers = {};
  (req.answers || []).forEach(function (a) { answers[String(a.itemNo)] = a; });

  // 伺服器端重新判定，不信任手機的判斷
  const judged = allItems.map(function (it) {
    const a = answers[it.no];
    if (!a) throw apiError_('MISSING_ITEM', '項目 ' + it.no + ' 尚未填寫');
    let value, abnormal;
    if (it.input === '數值') {
      const n = parseFloat(a.value);
      if (isNaN(n)) throw apiError_('MISSING_ITEM', '項目 ' + it.no + ' 請輸入數字');
      value = n;
      abnormal = (it.min !== null && n < it.min) || (it.max !== null && n > it.max);
    } else {
      if (a.result !== '正常' && a.result !== '異常') throw apiError_('MISSING_ITEM', '項目 ' + it.no + ' 請選擇正常或異常');
      value = a.result;
      abnormal = a.result === '異常';
    }
    const note = String(a.note || '').trim();
    const photos = Array.isArray(a.photos) ? a.photos : [];
    if (abnormal && (!note || !photos.length)) {
      throw apiError_('MISSING_EVIDENCE', 'รายการ ' + it.no + ' ต้องกรอกรายละเอียดและถ่ายรูป / 項目 ' + it.no + ' 異常，需填寫說明並拍照');
    }
    return { item: it, value: value, abnormal: abnormal, note: note, photos: photos };
  });

  const lock = LockService.getScriptLock();
  lock.waitLock(30000);
  try {
    if (recordExists_(recordId)) throw apiError_('ALREADY_DONE', 'เครื่องนี้ตรวจแล้วในกะนี้ / 這台設備本班已經檢查過');

    const folder = photoFolder_(shift.date);
    const staff = s.staff;
    const detailRows = [];
    const abnormalRows = [];
    let normalCount = 0, abnormalCount = 0;

    judged.forEach(function (j) {
      let photoLinks = '';
      if (j.abnormal) {
        abnormalCount++;
        photoLinks = j.photos.slice(0, 5).map(function (b64, i) {
          const blob = Utilities.newBlob(Utilities.base64Decode(stripDataUrl_(b64)), 'image/jpeg',
            recordId + '_' + j.item.no + '_' + (i + 1) + '.jpg');
          return folder.createFile(blob).getUrl();
        }).join('\n');
      } else {
        normalCount++;
      }
      const title = j.item.zh + ' / ' + j.item.th;
      const verdict = j.abnormal ? '異常' : '正常';
      detailRows.push([recordId, shift.date, shift.label.zh, deviceCode, j.item.no, title, j.item.frequency,
        j.value, j.item.criterion, verdict, j.note, photoLinks]);
      if (j.abnormal) {
        abnormalRows.push([recordId, fmt_(new Date(scanTime)), shift.date, shift.label.zh, deviceCode, j.item.no, title,
          j.value, j.note, photoLinks, staff['姓名'] + '（' + staff['員工編號'] + '）', '未處理', '', '', '']);
      }
    });

    const ss = SpreadsheetApp.getActive();
    const stayMin = Math.round((now.getTime() - scanTime) / 600) / 100;
    ss.getSheetByName(SHEETS.RECORDS).appendRow([
      recordId, shift.date, shift.label.zh, deviceCode, device['設備名稱'],
      staff['員工編號'], staff['姓名'], fmt_(new Date(scanTime)), fmt_(now), offline ? '' : stayMin,
      String(req.phoneModel || ''), String(req.phoneId || ''), uid,
      includeWeekly ? '是' : '否', normalCount, abnormalCount, offline ? '是' : '否',
      String(req.appVersion || ''), false
    ]);
    appendRows_(SHEETS.DETAILS, detailRows);
    appendRows_(SHEETS.ABNORMAL, abnormalRows);

    if (jti) CacheService.getScriptCache().put('jti_' + jti, '1', 21600);

    return ok_({ recordId: recordId, normal: normalCount, abnormal: abnormalCount, shift: shiftOut_(shift) });
  } finally {
    lock.releaseLock();
  }
}

/* ---------- 我的記錄 ---------- */

function apiHistory_(req) {
  const s = requireSession_(req, false);
  const days = Math.min(Math.max(Number(req.days) || 7, 1), 31);
  const since = new Date(Date.now() - days * 86400000);
  const sinceStr = Utilities.formatDate(since, TZ, 'yyyy-MM-dd');
  const list = readTable_(SHEETS.RECORDS).rows
    .filter(function (r) { return r['員工編號'] === s.staff['員工編號'] && dateStr_(r['班別日期']) >= sinceStr; })
    .map(function (r) {
      return {
        recordId: r['記錄ID'], date: dateStr_(r['班別日期']), shift: r['班次'],
        device: r['設備編號'], deviceName: r['設備名稱'],
        scanTime: timeOut_(r['感應時間']), submitTime: timeOut_(r['提交時間']),
        weekly: r['含每週項目'] === '是', normal: Number(r['正常項數']), abnormal: Number(r['異常項數'])
      };
    })
    .reverse();
  return ok_({ records: list });
}

/* ---------- 主管：登記標籤 ---------- */

function apiRegisterTag_(req) {
  const s = requireSession_(req, false);
  if (s.staff['角色'] !== '主管') throw apiError_('FORBIDDEN', 'เฉพาะหัวหน้า / 只有主管可以登記標籤');
  const uid = normUid_(req.uid);
  const code = String(req.deviceCode || '').trim();
  if (!uid || !code) throw apiError_('BAD_REQUEST', '缺少標籤序號或設備編號');

  const lock = LockService.getScriptLock();
  lock.waitLock(30000);
  try {
    const table = readTable_(SHEETS.DEVICES);
    const uidCol = table.headers.indexOf('NFC序號') + 1;
    let targetRow = -1;
    table.rows.forEach(function (d, i) {
      if (normUid_(d['NFC序號']) === uid && d['設備編號'] !== code) {
        throw apiError_('TAG_IN_USE', '此標籤已登記給 ' + d['設備編號'] + '，請先在試算表清除');
      }
      if (d['設備編號'] === code) targetRow = i + 2;
    });
    if (targetRow < 0) throw apiError_('DEVICE_NOT_FOUND', '找不到設備 ' + code);
    table.sheet.getRange(targetRow, uidCol).setValue(uid);
    return ok_({ deviceCode: code, uid: uid });
  } finally {
    lock.releaseLock();
  }
}

/* ============================================================
 * 班次與每週項目
 * ============================================================ */

/** 依時間算出班次。夜班跨過午夜：凌晨的資料算前一天的夜班 */
function shiftAt_(date) {
  const cfg = readSettings_();
  const dayStart = timeStr_(cfg['日班開始'] || '08:00');
  const nightStart = timeStr_(cfg['夜班開始'] || '20:00');
  return computeShift_(date, dayStart, nightStart);
}

function computeShift_(date, dayStart, nightStart) {
  const today = Utilities.formatDate(date, TZ, 'yyyy-MM-dd');
  const hm = Utilities.formatDate(date, TZ, 'HH:mm');
  const yesterday = Utilities.formatDate(new Date(date.getTime() - 86400000), TZ, 'yyyy-MM-dd');
  const tomorrow = Utilities.formatDate(new Date(date.getTime() + 86400000), TZ, 'yyyy-MM-dd');
  if (hm >= dayStart && hm < nightStart) {
    return { date: today, label: SHIFT_LABEL.DAY, endsAt: at_(today, nightStart) };
  }
  if (hm >= nightStart) {
    return { date: today, label: SHIFT_LABEL.NIGHT, endsAt: at_(tomorrow, dayStart) };
  }
  return { date: yesterday, label: SHIFT_LABEL.NIGHT, endsAt: at_(today, dayStart) };
}

/** 本週的每週項目是否還沒做 */
function weeklyStatus_(deviceCode, shift) {
  const cfg = readSettings_();
  const checkDay = Number(cfg['每週檢查日']) || 1; // 1=星期一
  const d = parseDate_(shift.date);
  const dow = d.getUTCDay() || 7; // 曼谷中午 = UTC 同一天；1=星期一 … 7=星期日
  const back = (dow - checkDay + 7) % 7;
  const windowStart = Utilities.formatDate(new Date(d.getTime() - back * 86400000), TZ, 'yyyy-MM-dd');
  const done = readTable_(SHEETS.RECORDS).rows.some(function (r) {
    return r['設備編號'] === deviceCode && r['含每週項目'] === '是' && dateStr_(r['班別日期']) >= windowStart;
  });
  return { due: !done, overdueDays: done ? 0 : back, windowStart: windowStart };
}

/* ============================================================
 * 讀取資料
 * ============================================================ */

function readTable_(name) {
  const sheet = SpreadsheetApp.getActive().getSheetByName(name);
  if (!sheet) throw apiError_('NOT_SETUP', '尚未初始化，請在試算表執行「巡檢系統 → ① 初始化」');
  const values = sheet.getDataRange().getValues();
  const headers = values.shift().map(String);
  const rows = values
    .filter(function (r) { return r.some(function (c) { return c !== '' && c !== null; }); })
    .map(function (r) {
      const o = {};
      headers.forEach(function (h, i) { o[h] = typeof r[i] === 'string' ? r[i].trim() : r[i]; });
      return o;
    });
  return { sheet: sheet, headers: headers, rows: rows };
}

function readSettings_() {
  const sheet = SpreadsheetApp.getActive().getSheetByName(SHEETS.SETTINGS);
  if (!sheet) return {};
  const out = {};
  sheet.getDataRange().getValues().slice(1).forEach(function (r) {
    if (r[0]) out[String(r[0]).trim()] = r[1] instanceof Date ? Utilities.formatDate(r[1], TZ, 'HH:mm') : r[1];
  });
  return out;
}

function setSetting_(key, value) {
  const sheet = SpreadsheetApp.getActive().getSheetByName(SHEETS.SETTINGS);
  const values = sheet.getDataRange().getValues();
  for (let i = 1; i < values.length; i++) {
    if (String(values[i][0]).trim() === key) { sheet.getRange(i + 1, 2).setValue(value); return; }
  }
  sheet.appendRow([key, value, '']);
}

function readItems_() {
  return readTable_(SHEETS.ITEMS).rows
    .filter(function (r) { return r['啟用'] === '是'; })
    .map(function (r) {
      return {
        template: String(r['檢查模板']),
        no: String(r['項目序號']),
        th: String(r['項目（泰文）']),
        zh: String(r['項目（中文）']),
        frequency: String(r['頻率']),
        input: String(r['輸入方式']),
        min: numOrNull_(r['下限']),
        max: numOrNull_(r['上限']),
        unit: String(r['單位'] || ''),
        criterion: String(r['標準說明'] || ''),
        order: Number(r['排序']) || 0
      };
    })
    .sort(function (a, b) { return a.order - b.order; });
}

function findStaff_(id) {
  if (!id) return null;
  id = String(id).toUpperCase();
  return readTable_(SHEETS.STAFF).rows.find(function (r) { return String(r['員工編號']).toUpperCase() === id; }) || null;
}

function findDevice_(code) {
  return readTable_(SHEETS.DEVICES).rows.find(function (r) { return r['設備編號'] === code; }) || null;
}

function findDeviceByUid_(uid) {
  return readTable_(SHEETS.DEVICES).rows.find(function (r) {
    return r['啟用'] === '是' && normUid_(r['NFC序號']) === uid;
  }) || null;
}

function recordExists_(recordId) {
  const sheet = SpreadsheetApp.getActive().getSheetByName(SHEETS.RECORDS);
  if (sheet.getLastRow() < 2) return false;
  const found = sheet.getRange(2, 1, sheet.getLastRow() - 1, 1).createTextFinder(recordId).matchEntireCell(true).findNext();
  return !!found;
}

function appendRows_(name, rows) {
  if (!rows.length) return;
  const sheet = SpreadsheetApp.getActive().getSheetByName(name);
  sheet.getRange(sheet.getLastRow() + 1, 1, rows.length, rows[0].length).setValues(rows);
}

function photoFolder_(shiftDate) {
  const id = readSettings_()['照片資料夾ID'];
  if (!id) throw apiError_('NOT_SETUP', '照片資料夾未設定，請重新執行初始化');
  const root = DriveApp.getFolderById(id);
  const month = String(shiftDate).slice(0, 7);
  const it = root.getFoldersByName(month);
  return it.hasNext() ? it.next() : root.createFolder(month);
}

/* ============================================================
 * 登入憑證（HMAC 簽章，不需要另外存資料）
 * ============================================================ */

function requireSession_(req, allowExpired, graceHours) {
  const t = verifyToken_(req.sessionToken, 'session');
  if (!t) throw apiError_('SESSION_INVALID', 'กรุณาเข้าสู่ระบบใหม่ / 請重新登入');
  const grace = allowExpired ? (graceHours || 24) * 3600000 : 0;
  if (Date.now() > t.exp + grace) throw apiError_('SESSION_EXPIRED', 'หมดกะแล้ว กรุณาเข้าสู่ระบบใหม่ / 班次已結束，請重新登入');
  const staff = findStaff_(t.sid);
  if (!staff || staff['啟用'] !== '是') throw apiError_('SESSION_INVALID', '帳號已停用');
  return { token: t, staff: staff };
}

function signToken_(payload) {
  const body = Utilities.base64EncodeWebSafe(JSON.stringify(payload), Utilities.Charset.UTF_8);
  return body + '.' + hmac_(body);
}

function verifyToken_(token, kind) {
  if (!token || typeof token !== 'string') return null;
  const parts = token.split('.');
  if (parts.length !== 2 || hmac_(parts[0]) !== parts[1]) return null;
  try {
    const p = JSON.parse(Utilities.newBlob(Utilities.base64DecodeWebSafe(parts[0])).getDataAsString('UTF-8'));
    return p.k === kind ? p : null;
  } catch (err) {
    return null;
  }
}

function hmac_(text) {
  const secret = PropertiesService.getScriptProperties().getProperty('SECRET');
  if (!secret) throw apiError_('NOT_SETUP', '尚未初始化');
  return Utilities.base64EncodeWebSafe(Utilities.computeHmacSha256Signature(text, secret));
}

function hashPassword_(pw) {
  const secret = PropertiesService.getScriptProperties().getProperty('SECRET') || '';
  const bytes = Utilities.computeDigest(Utilities.DigestAlgorithm.SHA_256, secret + ':' + pw, Utilities.Charset.UTF_8);
  return 'sha256:' + bytes.map(function (b) { return ('0' + (b & 0xff).toString(16)).slice(-2); }).join('');
}

/* ============================================================
 * 小工具
 * ============================================================ */

function makeRecordId_(code, shift) {
  return code + '-' + shift.date.replace(/-/g, '') + '-' + shift.label.code;
}

function shiftOut_(shift) {
  return { date: shift.date, code: shift.label.code, zh: shift.label.zh, th: shift.label.th, endsAt: shift.endsAt };
}

function normUid_(v) {
  return String(v || '').toUpperCase().replace(/[^0-9A-F]/g, '');
}

function numOrNull_(v) {
  if (v === '' || v === null || v === undefined) return null;
  const n = Number(v);
  return isNaN(n) ? null : n;
}

function timeStr_(v) {
  const m = String(v).trim().match(/^(\d{1,2}):(\d{2})/);
  return m ? ('0' + m[1]).slice(-2) + ':' + m[2] : '08:00';
}

function at_(dateStr, hm) {
  return new Date(dateStr + 'T' + hm + ':00' + TZ_OFFSET).getTime();
}

function parseDate_(dateStr) {
  return new Date(dateStr + 'T12:00:00' + TZ_OFFSET);
}

function dateStr_(v) {
  return v instanceof Date ? Utilities.formatDate(v, TZ, 'yyyy-MM-dd') : String(v);
}

function timeOut_(v) {
  return v instanceof Date ? fmt_(v) : String(v);
}

function fmt_(d) {
  return Utilities.formatDate(d, TZ, 'yyyy-MM-dd HH:mm:ss');
}

function stripDataUrl_(s) {
  const str = String(s || '');
  const i = str.indexOf('base64,');
  return i >= 0 ? str.slice(i + 7) : str;
}

function ok_(data) { return { ok: true, data: data }; }
function fail_(code, msg) { return { ok: false, code: code, error: msg }; }
function apiError_(code, msg) { const e = new Error(msg); e.apiCode = code; return e; }

function json_(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}

/* ============================================================
 * 測試：不需要手機，在試算表裡模擬一次完整巡檢
 * 會把 ACP-01 的 NFC 序號暫時設為 TEST0001（若原本是空的），
 * 並寫入一筆測試記錄。測試完可直接刪除那幾列。
 * ============================================================ */

function selfTest() {
  const ui = SpreadsheetApp.getUi();
  const dev = findDevice_('ACP-01');
  if (!dev) { ui.alert('找不到 ACP-01，請先執行初始化'); return; }
  if (!dev['NFC序號']) {
    const table = readTable_(SHEETS.DEVICES);
    const row = table.rows.findIndex(function (r) { return r['設備編號'] === 'ACP-01'; }) + 2;
    table.sheet.getRange(row, table.headers.indexOf('NFC序號') + 1).setValue('TEST0001');
  }
  const uid = normUid_(findDevice_('ACP-01')['NFC序號']);

  const login = handle_({ action: 'login', staffId: 'EMP-001', password: '1234' });
  const session = login.data.sessionToken;
  let scan;
  try {
    scan = handle_({ action: 'scan', sessionToken: session, uid: uid });
  } catch (err) {
    ui.alert('感應測試結果', (err.apiCode || '') + '\n' + err.message, ui.ButtonSet.OK);
    return;
  }
  const answers = scan.data.items.map(function (it) {
    if (it.input === '數值') {
      const mid = it.min !== null && it.max !== null ? (it.min + it.max) / 2 : (it.min || it.max || 0);
      return { itemNo: it.no, value: String(Math.round(mid * 10) / 10) };
    }
    return { itemNo: it.no, result: '正常' };
  });
  const result = handle_({
    action: 'submit', sessionToken: session, scanToken: scan.data.scanToken,
    includeWeekly: scan.data.weekly.due, answers: answers,
    phoneModel: '測試', phoneId: 'SELFTEST', appVersion: 'selftest'
  });
  ui.alert('測試成功',
    '記錄ID：' + result.data.recordId + '\n班次：' + result.data.shift.zh +
    '\n項目數：' + scan.data.items.length + '（含每週：' + (scan.data.weekly.due ? '是' : '否') + '）' +
    '\n正常 ' + result.data.normal + '，異常 ' + result.data.abnormal +
    '\n\n請到「巡檢記錄」和「檢查明細」查看。測試資料可直接刪除。',
    ui.ButtonSet.OK);
}
