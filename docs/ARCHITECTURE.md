# Kizstall 架構說明

本文件說明主要的技術設計與取捨。功能與使用方式見 [README](../README.md)。

原始碼位於 [`app/src/main/java/com/kizakiworks/kizstall/`](../app/src/main/java/com/kizakiworks/kizstall/)。

## 安裝包解析

### 格式判斷

所有檔案一律以 ZIP 開啟，依內容物判斷格式，不依賴副檔名。判斷邏輯位於 [`ArchiveFormatDetector`](../app/src/main/java/com/kizakiworks/kizstall/core/ArchiveFormatDetector.kt)，為純函式，可在沒有裝置與實際檔案的情況下進行單元測試。

| 內容物 | 判定 |
|---|---|
| 根目錄的 `AndroidManifest.xml` | 單一 APK |
| `BundleConfig.pb` | `.aab` 上架格式，提示無法直接安裝 |
| `manifest.json` | XAPK（APKPure） |
| `info.json` | APKM（APKMirror）；加密版會偵測並拒絕 |
| `toc.pb`、`meta.sai_v*.json` | APKS（bundletool、SAI） |
| 其他含 `*.apk` 的 ZIP | 通用分包 |

### 串流讀取

透過 `ContentResolver.openFileDescriptor()` 取得可隨機存取的 channel，以 commons-compress 讀取 ZIP，entry 直接串流寫入安裝工作階段，因此大型 XAPK 不需解壓成暫存檔。僅在 provider 只提供 pipe 時，才改為複製到 cache。

### Manifest 與名稱

[`AxmlParser`](../app/src/main/java/com/kizakiworks/kizstall/core/AxmlParser.kt) 直接解析 base APK 的二進位 `AndroidManifest.xml`，取得 package、versionCode 與 minSdk。未使用 `PackageManager.getPackageArchiveInfo()`，因為它需要實體檔案路徑，等同必須先解壓。通用 ZIP 沒有 metadata JSON，manifest 是唯一的識別來源。

單一 APK 的 App 名稱由 [`ResourceTable`](../app/src/main/java/com/kizakiworks/kizstall/core/ResourceTable.kt) 從資源表讀取。讀取失敗時，[`PackageTitle`](../app/src/main/java/com/kizakiworks/kizstall/core/PackageTitle.kt) 會移除檔名中的版本號、雜湊、處理器與網站標籤作為標題，並在下方顯示原始檔名。部分分包 App 的在地化名稱位於語言分包，安裝前可能顯示英文。

### 分包分類

依命名慣例（`split_config.arm64_v8a`、bundletool 的 `base-arm64_v8a`）分為 Base、ABI、密度、語言與功能模組，再依裝置 ABI、螢幕密度與系統語言預先勾選。手動選擇的語言會保留到下次。安裝前後都顯示版本號與實際安裝的處理器版本；裝置無法執行的架構會顯示警告。

### 安裝前預檢

[`Preflight`](../app/src/main/java/com/kizakiworks/kizstall/core/Preflight.kt) 在建立工作階段前檢查簽章、minSdk、版本降級、系統 App 與可用空間（APK 需兩倍大小，OBB 需一倍）。簽章不符、SDK 版本不足或空間不足時停用安裝按鈕。

### 簽章比對

[`ApkSignature`](../app/src/main/java/com/kizakiworks/kizstall/core/ApkSignature.kt) 直接解析 APK Signing Block（v2、v3）。該區塊緊鄰中央目錄之前，透過隨機存取只需讀取數 KB。比對對象包含已安裝 App 的簽章輪替歷史，避免誤判正常更換過金鑰的 App。無法讀取時（僅有 v1 簽章，或容器內的 base APK 經過壓縮）略過預檢，改在安裝失敗後說明原因。

## 安裝流程

### 前景服務

[`InstallService`](../app/src/main/java/com/kizakiworks/kizstall/install/InstallService.kt) 自行重新開啟壓縮檔，不依賴 UI 存活，寫入途中切換 App 不會中斷。每個安裝工作持有自己的來源檔，每個事件帶有 request 編號，同時開啟的兩個畫面不會收到彼此的結果。

### 進度

[`ProgressPacer`](../app/src/main/java/com/kizakiworks/kizstall/core/ProgressPacer.kt) 負責進度數值：0–90% 對應實際寫入量；系統安裝階段不回報進度，90–99% 為緩慢遞增的估計值；系統回報成功後才顯示 100%。

### 確認視窗

標準引擎的系統確認視窗由發起安裝的畫面開啟，離開後返回仍然存在。視窗消失時可重新顯示或取消；等待超過 15 分鐘會放棄該工作並回報。安裝中按返回鍵會讓 App 移到背景。

### 批次安裝

選取或分享多個檔案後進入佇列，逐一安裝。裝置沒有相容原生程式庫的套件會略過並說明。取消只影響目前項目；失敗項目可單獨重試。服務在項目之間維持前景狀態，OBB 複製完成後才進行下一項。

### 失敗訊息

[`FailureText`](../app/src/main/java/com/kizakiworks/kizstall/core/FailureText.kt) 將 `INSTALL_FAILED_*` 轉為可據以處理的說明。安裝紀錄（最近 200 筆）儲存轉換後的文字。

## 安裝引擎

| 引擎 | 實作 |
|---|---|
| 標準 | `PackageInstaller` session |
| Shizuku | 以 Shizuku 提供的身分執行 `pm install-create`、`install-write`、`install-commit` |
| Root | 相同指令，改由 `su` 執行 |

Shizuku 與 Root 的指令完全相同，差異只在執行身分，因此共用 [`ShellInstaller`](../app/src/main/java/com/kizakiworks/kizstall/install/ShellInstaller.kt)，由 [`PrivilegedShell`](../app/src/main/java/com/kizakiworks/kizstall/install/PrivilegedShell.kt) 提供行程。這兩種引擎解除安裝前，由 Kizstall 顯示確認清單。

Android 將 root 與 shell 建立的安裝工作視為來自電腦，部分廠商與 Google Play 安全防護會因此攔截。「以系統身分安裝」以 `su 1000` 建立工作，避開針對電腦安裝的掃描。

### Root 偵測

主要的 Root 管理器對偵測行為的反應不同：Magisk 會彈出授權視窗並等待回應，KernelSU 系則對未授權的呼叫端隱藏 `su`。因此只在需要時偵測：以 Root 引擎開啟 App、切換到 Root 引擎、按下「檢查」，或切換「預設安裝器」。判定依據是 `su -c id` 回報的身分，而非結束碼，因為部分管理器拒絕授權後仍回傳 0。

為了區分「沒有 Root」與「尚未授權」，App 會尋找 Root 管理器：先比對已知套件名（manifest 的 `<queries>`），再依名稱與標籤比對有桌面入口的 App（`Root.looksLikeRootManager`）。比對結果只影響提示訊息與「開啟 Root 管理器」按鈕，不影響 Root 引擎能否使用。使用隨機套件名的管理器無法辨識，此時顯示的訊息需同時涵蓋兩種情況。

## 系統整合

### 「開啟方式」註冊

`AndroidManifest.xml` 宣告下列 filter：

1. `application/vnd.android.package-archive`：標準 APK MIME
2. `ACTION_INSTALL_PACKAGE`：舊式檔案管理器
3. 已知的分包 MIME：`application/xapk-package-archive`、`application/vnd.apkm`
4. 副檔名比對：`pathPattern`（含多個句點的處理）與 `pathSuffix`（API 31+），各有帶 MIME 與不帶 MIME 兩種版本
5. `ACTION_SEND`、`ACTION_SEND_MULTIPLE`：分享
6. `.ZipOpenAlias`：接收 `application/zip` 與 `application/octet-stream`，用於路徑不含檔名的 content URI，可在設定頁關閉

### 預設安裝器

透過 `app_process` 以系統身分呼叫 `addPersistentPreferredActivity`（[`DefaultInstallerTool`](../app/src/main/java/com/kizakiworks/kizstall/root/DefaultInstallerTool.kt)）。直接使用系統安裝工作階段的 App 不受影響；未帶檔案類型的舊式安裝請求仍由系統處理。

部分系統會忽略此設定。在 OPPO（ColorOS 17）上，指令執行成功，開啟 APK 時仍交給原廠安裝器。此時開關維持關閉，並顯示系統實際使用的安裝器。

## 已安裝 App 清單與匯出

清單透過 manifest 宣告的 LAUNCHER query 取得，不使用 `QUERY_ALL_PACKAGES`，因此只列出有桌面入口的 App。顯示的大小為 APK 與分包，不含資料與快取。

匯出的 `.apks` 包含 base、全部分包與 `meta.sai_v2.json`。儲存位置經由系統檔案選擇器（SAF）指定，寫入在前景服務進行；失敗時刪除未完成的檔案。

## OBB 資料檔

[`ObbInstaller`](../app/src/main/java/com/kizakiworks/kizstall/install/ObbInstaller.kt) 在 APK 安裝成功後放置 `Android/obb/<pkg>/*.obb`，依序嘗試：

1. **Direct I/O**：僅適用 Android 10 以下。以實際寫入測試判斷，不只看 API 等級，因各家 ROM 的行為不一
2. **Shizuku 或 Root**：`mkdir -p`、`chmod 755`、`cat >`、`chmod 644`。Android 11 起限制存取其他 App 的 `Android/obb`，Android 13 起也無法透過 SAF 授權
3. 兩者皆不可行時，結果頁說明需要 Shizuku 或 Root

複製完成後比對檔案大小，不符即回報失敗。OBB 放置完成後安裝才算結束。

### 目錄與檔案權限

兩個 `chmod` 都不可省略。擁有 OBB 的 App 不是該目錄的擁有者，也不在 `ext_obb_rw` 群組，只能使用 other 權限位元。特權 shell 建立的目錄預設為 `751`，App 能以完整路徑開檔，但 `getObbDir().listFiles()` 會回傳空清單，依賴列目錄的遊戲將找不到資料檔。全新安裝時，FUSE 尚未登記新套件，目錄的擁有者會是 root 或 shell，正是此情況最常出現的時機。

### 寫入路徑

Shizuku 與 Root 都經由 `/storage/emulated/0`（FUSE）寫入。直接寫入 `/data/media/0` 雖然較快，但檔案會保留 root 的擁有者與 SELinux 標籤，導致 App 無法讀取。

### 輸入驗證

套件名與檔名會組入 shell 指令，因此採白名單驗證而非跳脫。名稱必須以英數字開頭，藉此排除 `.` 與 `..`，避免惡意壓縮檔寫到 OBB 目錄之外。此規則有單元測試涵蓋。
