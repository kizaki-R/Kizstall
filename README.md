<p align="center"><img src="docs/images/banner.png" alt="Kizstall — Every package, one tap." width="720"></p>

# Kizstall

**Kizstall — XAPK/APKS Installer**,by KizakiWorks。

Android split-package 安裝器。在檔案管理器點開 `.apk` / `.apks` / `.xapk` / `.apkm` / `.zip` 時,可以直接用本 App 安裝。

## 下載

到 [Releases](https://github.com/kizaki-R/Kizstall/releases/latest) 下載簽章好的 APK,需要 Android 8.0 以上。

## 核心設計

**內容偵測,不信副檔名。** 任何檔案一律當 ZIP 打開,由內容物判斷格式。判定邏輯抽在 [`ArchiveFormatDetector`](app/src/main/java/com/kizakiworks/kizstall/core/ArchiveFormatDetector.kt),是純函式,因此「內容決定格式」這條核心規則有單元測試守著,不需要裝置也不需要真實檔案:

| 內容物 | 判定 |
|---|---|
| `AndroidManifest.xml`(根目錄) | 檔案本身就是單一 APK |
| `BundleConfig.pb` | `.aab` 上架格式 → 明確告知無法直接安裝 |
| `manifest.json` | XAPK(APKPure) |
| `info.json` | APKM(APKMirror;加密版會偵測並拒絕) |
| `toc.pb` / `meta.sai_v*.json` | APKS(bundletool / SAI) |
| 其他含 `*.apk` 的 zip | 通用 split 包 |

**不解壓。** 透過 `ContentResolver.openFileDescriptor()` 拿 seekable channel,用 commons-compress 隨機存取 zip,entry 直接串流進安裝工作階段。大型 XAPK 不需要先解壓出一份暫存。Provider 只給 pipe 時才退回複製到 cache。

**自己讀 binary manifest。** [`AxmlParser`](app/src/main/java/com/kizakiworks/kizstall/core/AxmlParser.kt) 直接解析 base APK 的 `AndroidManifest.xml`(Android 二進位 XML),取得 package / versionCode / minSdk。`PackageManager.getPackageArchiveInfo()` 需要真實檔案路徑,那等於要先解壓,正是本 App 要避免的事。通用 ZIP 沒有 metadata JSON,這也是唯一的識別來源。

**給人看的名稱。** 單一 APK 的 App 名稱由 [`ResourceTable`](app/src/main/java/com/kizakiworks/kizstall/core/ResourceTable.kt) 從資源表讀出;讀不到時 [`PackageTitle`](app/src/main/java/com/kizakiworks/kizstall/core/PackageTitle.kt) 把檔名裡的版本號、雜湊、處理器與網站標籤去掉當標題,原始檔名以小字放在下方。部分分包 App 的在地化名稱放在語言分包裡,安裝前可能顯示英文。

**安裝前預檢。** [`Preflight`](app/src/main/java/com/kizakiworks/kizstall/core/Preflight.kt) 在建立 session 前檢查簽名、minSdk、版本降級、系統 App、可用空間(APK 要兩倍,OBB 一倍),以人話呈現;簽名不符、SDK 不足、空間不足會停用安裝鈕。

簽名比對靠 [`ApkSignature`](app/src/main/java/com/kizakiworks/kizstall/core/ApkSignature.kt) 直接解析 APK Signing Block(v2/v3)。它緊接在中央目錄之前,有隨機存取就只要讀幾 KB,不必掃過整個 base APK。比對對象是已安裝 App 的**簽名輪替歷史**,所以正當換過金鑰的 App 不會被誤判。讀不到時(僅 v1 簽名、或容器內的 base APK 是壓縮存放)就跳過,仍在失敗後翻譯。

**Split 智慧勾選。** 依名稱慣例(`split_config.arm64_v8a` / bundletool 的 `base-arm64_v8a`)分類為 Base / ABI / 密度 / 語言 / 功能模組,自動依裝置 ABI、螢幕密度、系統語言預勾。手動勾選的語言會被記住,下次自動帶入。安裝前後都會顯示版本號與實際會裝進去的處理器版本(例如「64 位元 · arm64-v8a」),本機跑不動的架構會警告。

**零網路權限。** Manifest 完全不聲明 INTERNET。

**不參與系統備份。** `allowBackup="false"`,Android 12 以上另用
[`data_extraction_rules.xml`](app/src/main/res/xml/data_extraction_rules.xml) 排除雲端備份與換機轉移,
偏好設定與安裝紀錄只留在手機上。

## 安裝流程

**前景服務。** [`InstallService`](app/src/main/java/com/kizakiworks/kizstall/install/InstallService.kt) 自行重新開啟壓縮檔,不依賴 UI 存活 —— 大型安裝包寫入途中切換 App 不會中斷。每個安裝工作持有自己的來源檔,每個事件帶 request 編號,所以同時開著兩個畫面也不會收到彼此的結果。

**進度。** 數字由 [`ProgressPacer`](app/src/main/java/com/kizakiworks/kizstall/core/ProgressPacer.kt) 逐步累加:0–90% 是實際寫入量;系統安裝階段不回報進度,90–99% 是慢速估算,系統回報成功才到 100%。進度與結果是同一頁,完成後上移並顯示該 App 的圖示。

**標準引擎的確認視窗。** 由發起安裝的畫面開啟,離開再回來仍在。視窗不見時可以「重新顯示」或「取消」;等超過 15 分鐘會放棄該工作並回報。安裝中按返回是讓 App 退到背景。

**批次安裝。** 一次選多個檔案(或從別的 App 分享多個檔案)就進入佇列,逐一安裝並顯示「已完成 n／N」。本機沒有可用原生程式庫的套件會略過並說明。取消只影響目前這一項。有項目失敗時按鈕變成「重試失敗項目」,只重跑沒裝成功的那些。服務會留在前景等下一項,資料檔複製完才換下一個。

**失敗說明。** [`FailureText`](app/src/main/java/com/kizakiworks/kizstall/core/FailureText.kt) 把 `INSTALL_FAILED_*` 翻成可以照著處理的句子,安裝紀錄(最近 200 筆)存的也是翻譯後的文字。

## 安裝引擎

| 引擎 | 說明 |
|---|---|
| 標準(預設) | `PackageInstaller` session,安裝與解除安裝由系統跳確認視窗 |
| Shizuku | 以 Shizuku 提供的身分執行 `pm install-create/write/commit`。需要 Shizuku App 正在執行並授權 |
| Root | 同一套指令,改由 `su` 執行。需要 Magisk / KernelSU 系 / APatch 已授權本 App |

兩個特權引擎的差別只有「誰執行」,指令字串完全相同,所以它們共用
[`ShellInstaller`](app/src/main/java/com/kizakiworks/kizstall/install/ShellInstaller.kt),
由 [`PrivilegedShell`](app/src/main/java/com/kizakiworks/kizstall/install/PrivilegedShell.kt)
提供行程。多一種引擎不該是多抄一份安裝流程。

特權引擎解除安裝前,Kizstall 自己會先跳確認,列出所有會被移除的 App。

**靜默安裝不保證沒有確認畫面。** Android 把 root 與 shell 建立的安裝工作視為來自電腦,部分廠商
(以及 Google Play 安全防護)會因此攔下來。設定頁提供依手機廠牌的檢查步驟,安裝被擋下時結果頁
也會提示。Root 引擎另有「以系統身分安裝」:用 `su 1000` 建立工作,避開針對電腦安裝的掃描。
這等於略過廠商的一道檢查,預設關閉。

**進階選項**(僅 Shizuku 與 Root):允許降級、授予全部權限、允許測試專用安裝包、略過低 target
SDK 封鎖(Android 14 起)、回報的安裝來源(不指定或 Google Play)、以系統身分安裝(僅 Root)。

**Root 只在需要時探測。** 兩大管理器家族的失敗方式相反,而且都會懲罰「順手探測一下」:
Magisk 會彈出授權視窗並卡住直到使用者回答,KernelSU 系則對未授權的呼叫端直接把 `su` 藏起來。
所以只有用到 Root 的人才會被探測:引擎是 Root 時開啟 App 會確認一次、切換到 Root 引擎、
按下「檢查」、或切換「預設安裝器」。判定依據是 `su -c id` 回報的身分而不是結束碼 ——
有些管理器拒絕之後仍然回傳 0。

分不出「沒有 root」與「有 root 但沒授權本 App」會讓錯誤訊息毫無用處,所以會找 Root 管理器:
先查已知套件名(manifest 的 `<queries>`),再從桌面入口的 App 裡找名稱或標籤像管理器的
(`Root.looksLikeRootManager`),新出的管理器不必等 App 更新。**這份名單從不決定 Root 引擎能不能
用**,它只影響訊息和「開啟 Root 管理器」按鈕。改用隨機套件名的管理器找不到,
會落到「沒有取得 Root」那句,因此那句話的措辭必須同時涵蓋兩種情況。

## 「開啟方式」註冊策略(AndroidManifest.xml)

1. `application/vnd.android.package-archive` — 標準 APK MIME
2. `ACTION_INSTALL_PACKAGE` — 舊檔案管理器
3. 已知 bundle MIME(`application/xapk-package-archive`、`application/vnd.apkm`)
4. 副檔名比對:`pathPattern`(含 multi-dot workaround)+ `pathSuffix`(API 31+),各做「有 MIME」與「無 MIME」兩版 filter
5. `ACTION_SEND` / `SEND_MULTIPLE`(分享到)
6. `.ZipOpenAlias` activity-alias:承接 `application/zip` / `octet-stream`(路徑不含檔名的 content URI 只能靠這個)。設定頁可關閉

**預設安裝器(需要 Root)。** 設定頁的開關透過 `app_process` 以系統身分呼叫
`addPersistentPreferredActivity`([`DefaultInstallerTool`](app/src/main/java/com/kizakiworks/kizstall/root/DefaultInstallerTool.kt)),
讓安裝包的開啟與安裝請求固定由 Kizstall 接手,關掉即還原。自己呼叫系統安裝工作階段的 App
(商店、瀏覽器)不受影響;沒帶檔案類型的舊式安裝請求仍由系統接手。
**部分廠商的系統會忽略這項設定**:OPPO(ColorOS 17)實測,指令成功、系統也收下,
但開 APK 時仍固定交給自己的安裝器,App 無從更改。此時開關會維持關閉,說明系統實際會用誰,
並提示這類系統需要搭配針對該系統的模組(例如 LSPosed 模組),在安裝請求送出時改寫目的地。
**解除安裝 Kizstall 前請先關掉。**

## 已安裝 App

底部導航列的獨立分頁,列出可啟動的套件(透過 manifest 已宣告的 LAUNCHER query 取得,**不使用 `QUERY_ALL_PACKAGES`** —— 那是 Play 高度審查的敏感權限,而沒有啟動器入口的套件本來也沒人要匯出)。支援搜尋與下拉刷新;清單顯示的大小只算安裝檔(APK 與分包),不含資料與快取。

- **長按預覽** —— 版本、處理器版本、SDK、權限數、安裝來源、安裝與更新時間、分包、路徑,以及開啟、匯出、系統資訊、解除安裝
- **多選** —— 右上角按鈕進入,可全選、反選(不會自動勾到 Kizstall 本身),批次解除安裝
- **匯出成 `.apks`** —— base + 全部 split 打包,附 `meta.sai_v2.json`,格式與 SAI 相容。走 SAF 讓使用者選存檔位置,寫入跑在前景服務;失敗會刪掉半成品,避免留下一個看似成功的壞檔

## OBB 資料檔

XAPK 常帶 `Android/obb/<pkg>/*.obb`。[`ObbInstaller`](app/src/main/java/com/kizakiworks/kizstall/install/ObbInstaller.kt) 在 APK 安裝成功後才放置它們(資料檔要有對應的套件才有意義),依序嘗試:

1. **Direct I/O** —— 只在 Android 10 以下可行,而且會實際做一次寫入探測而非單看 API 等級(各家 ROM 兩個方向的例外都有)
2. **特權 shell(Shizuku 或 Root)** —— `mkdir -p` + `chmod 755` + `cat >` + `chmod 644`。Android 11 封鎖了其他 App 的 `Android/obb`,Android 13 連 SAF 選擇器的後門也關掉,所以現代裝置上這是唯一的路
3. 兩者都不行時,結果頁明確說明需要特權引擎,而不是靜靜失敗

複製完會比對檔案大小,不符就回報失敗;安裝要等資料檔放完才算完成。

> 兩個 `chmod` 都是承重牆,而且**目錄那個是實機測出來才補上的**。OBB 的擁有者 App
> 既不是特權 shell 建立的目錄的擁有者,也不在 `ext_obb_rw` 群組裡,所以它手上只剩 other 這組位元。
> 目錄預設是 `751` —— 有 x 沒有 r:用完整路徑開檔沒問題,`getObbDir().listFiles()` 卻是空的,
> 會列目錄的遊戲就此找不到資料檔。另外全新安裝時 OBB 是在套件剛裝好的瞬間寫入的,FUSE 還
> 沒認得新套件,目錄會落成 root/shell 所有而不是 App 所有 —— 也就是說權限最緊的情況正好
> 發生在最常見的路徑上。

> 兩個引擎都走 `/storage/emulated/0` 這條 FUSE 路徑。Root 其實可以更快地直接寫
> `/data/media/0`,但那是 FUSE 底下的原始儲存區:檔案會留著 root 的擁有者與 SELinux 標籤,
> 而之後要讀它的遊戲沒有。走 FUSE 才能讓平台把兩者都蓋對。

> 套件名與檔名會進到 shell 指令,因此採**白名單驗證而非跳脫**。要求開頭為英數字正是用來擋掉 `.` 與 `..` —— 它們全由合法字元組成,否則精心構造的壓縮檔就能寫到 OBB 目錄之外。這條規則有單元測試守著。

## 介面

深色單一主題,四個主題色(青、鈷藍、紫、珊瑚橘),桌面圖示跟著換色。繁體中文、English、簡體中文;首頁與引導畫面可直接切換中英,Android 13 以上也能用系統的 App 語言設定。直向與橫向各有版面。

## 建置

Android Studio 開啟即可,或:

```
gradlew.bat assembleDebug
gradlew.bat testDebugUnitTest    # 90 個測試
gradlew.bat assembleRelease
```

AGP 9.2.0 / Kotlin 2.2.10 / Gradle 9.4.1 / compileSdk 36 / targetSdk 36 / minSdk 26。

Release 版啟用 R8 + resource shrinking,約 1.7 MB。簽章金鑰不在 repo 內,release 建置從環境變數
`KIZSTALL_KEYSTORE_PATH`、`KIZSTALL_KEYSTORE_PASSWORD`、`KIZSTALL_KEY_ALIAS`、
`KIZSTALL_KEY_PASSWORD` 讀取;四個變數沒有設齊時,release 會退回未簽章輸出,所以全新 clone 依然建置得起來。

## 隱私權政策

[`docs/privacy.html`](docs/privacy.html) — Play 強制要求(尚未 host)。

## 定位

競品分析(2026-09)顯示,功能最全的安裝器(Universal Installer)為了 VirusTotal 掃描、遠端下載與區網分享,必須聲明 `INTERNET`、相機、生物辨識等權限;最強的特權安裝器(InstallerX Revived)專注於取代系統安裝器。**沒有人守「零網路」這塊。**

Kizstall 的產品定位因此是:**本機能做的全部做到最好,需要連網的一律不做。**

## Roadmap

- [ ] SAF 授權路徑(僅 API 30–32 需要,且要在流程中插入資料夾授權)
- [ ] 安裝設定檔(把旗標、引擎、split 偏好存成具名情境)
- [ ] 簽名閘門與套件黑名單 —— 本機版的「掃毒」
- [ ] 以 Root 啟動的 Shizuku 也能用系統身分安裝
- [ ] HyperOS 純淨模式的引導

刻意不做:

- 任何需要 `INTERNET` 的功能(VirusTotal、遠端 URL 安裝、區網伺服器)—— 這是定位,不是待辦
- 安裝完成後刪除來源檔 —— destructive,且 SAF 刪除在各檔案管理器行為不一,要做得先實測
- 加密版 APKM —— 偵測並說明清楚即可
- 自動掃描下載資料夾 —— Android 13 起這需要 `MANAGE_EXTERNAL_STORAGE`。那是 Play 高度審查的權限,
  而且直接牴觸本專案「權限越少越好」的定位。從檔案管理器點開已經夠用了

## 授權

以 [Apache License 2.0](LICENSE) 授權。依授權條款第 4(d) 節,衍生作品與分支必須保留 [NOTICE](NOTICE) 中的出處標示。
第三方元件與字型的授權列在 NOTICE 與 `third_party/`。
