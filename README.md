<p align="center"><img src="docs/images/banner.png" alt="Kizstall — Every package, one tap." width="720"></p>

# Kizstall

**Kizstall — XAPK/APKS Installer**，by KizakiWorks。

Android 分包安裝器，支援 `.apk`、`.apks`、`.xapk`、`.apkm` 以及內含 APK 的 `.zip`。可從檔案管理器直接開啟，也可在 App 內選擇檔案。所有處理都在手機上完成，App 不聲明網路權限。

## 下載

前往 [Releases](https://github.com/kizaki-R/Kizstall/releases/latest) 下載已簽章的 APK。需要 Android 8.0 以上。

## 功能

**安裝**

- 依檔案內容判斷格式，不受副檔名影響
- 依裝置的處理器架構、螢幕密度與系統語言自動勾選分包，也可手動調整
- 大型安裝包不需先解壓
- 安裝前檢查簽章、系統版本需求、版本降級與可用空間
- 批次安裝多個檔案，失敗項目可單獨重試
- 安裝失敗時以文字說明原因與處理方式，並保留安裝紀錄
- 支援 XAPK 附帶的 OBB 資料檔

**已安裝 App 管理**

- 搜尋 App，長按檢視版本、SDK、權限數、安裝來源與分包等資訊
- 匯出為 `.apks`（與 SAI 格式相容）
- 批次解除安裝

**介面**

- 深色主題，提供青、鈷藍、紫、珊瑚橘四種主題色
- 繁體中文、English、簡體中文
- 支援直向與橫向版面

## 安裝引擎

| 引擎 | 需求 | 確認畫面 |
|---|---|---|
| 標準（預設） | 無 | 由系統顯示 |
| Shizuku | Shizuku 執行中並已授權 | 一般不顯示 |
| Root | Magisk、KernelSU 系或 APatch 已授權 | 一般不顯示 |

部分手機廠商或 Google Play 安全防護仍可能攔截 Shizuku 與 Root 的安裝。設定頁提供依手機品牌整理的檢查步驟。

Shizuku 與 Root 引擎另提供進階選項：允許降級、授予全部權限、允許測試專用安裝包、略過低 target SDK 限制（Android 14 起），以及指定回報的安裝來源。Root 引擎還可「以系統身分安裝」，此選項會略過廠商的部分檢查，預設為關閉。

## 預設安裝器

具備 Root 權限時，可在設定頁將 Kizstall 設為預設安裝器，關閉後即還原。解除安裝 Kizstall 前請先關閉此設定。

直接使用系統安裝介面的 App（例如應用程式商店）不受影響。

## 權限與隱私

Kizstall 不聲明 `INTERNET` 權限，不蒐集也不上傳任何資料。偏好設定與安裝紀錄只儲存在裝置上，不納入雲端備份與換機轉移。

| 權限 | 用途 |
|---|---|
| 安裝與解除安裝應用程式 | 核心功能 |
| 前景服務 | 切換到其他 App 時，安裝與匯出仍可繼續 |
| 通知 | 顯示安裝進度與等待確認的提醒 |
| 讀取儲存空間（僅 Android 12L 以下） | 開啟安裝包 |
| Shizuku | 使用 Shizuku 引擎 |

完整內容見[隱私權政策](docs/privacy.html)。

## 已知限制

- 不支援加密版 APKM
- Android 11 以上放置 OBB 資料檔需要 Shizuku 或 Root
- 部分分包 App 在安裝前可能只顯示英文名稱
- OPPO、Realme 的系統不接受「設為預設安裝器」。需要 Root、LSPosed 與可接管安裝器的模組；已在 OPPO（ColorOS 17）以 OShin 16.14.2921 的「安裝與卸載 → 安裝程式接管」測試可用，作用域為 `android` 與 `com.android.packageinstaller`。Realme 尚未測試此模組

## Roadmap

- 在 Android 11–12L 上透過系統的資料夾授權放置 OBB，不需要 Shizuku 或 Root
- 安裝設定檔：將安裝引擎、進階選項與分包偏好儲存成可切換的組合
- 安裝前依簽章與套件名稱攔截（自訂黑名單）
- 以 Root 啟動的 Shizuku 支援「以系統身分安裝」
- HyperOS 純淨模式的操作引導

## 不在規劃內

| 功能 | 原因 |
|---|---|
| 線上掃毒、從網址安裝、區網傳檔 | 需要網路權限 |
| 自動掃描下載資料夾 | 需要「管理所有檔案」權限；由檔案管理器開啟即可 |
| 安裝後自動刪除來源檔 | 刪除無法復原，且各檔案管理器的行為不一致 |
| 加密版 APKM | 不支援；Kizstall 會辨識並說明原因 |

## 建置

以 Android Studio 開啟專案，或使用命令列：

```
gradlew.bat assembleDebug
gradlew.bat testDebugUnitTest
gradlew.bat assembleRelease
```

建置環境：AGP 9.2.0、Kotlin 2.2.10、Gradle 9.4.1、compileSdk 36、targetSdk 36、minSdk 26。

Release 版啟用 R8 與資源壓縮。簽章金鑰不包含在 repo 內；release 建置從環境變數 `KIZSTALL_KEYSTORE_PATH`、`KIZSTALL_KEYSTORE_PASSWORD`、`KIZSTALL_KEY_ALIAS`、`KIZSTALL_KEY_PASSWORD` 讀取。四個變數未全部設定時，會輸出未簽章的 APK。

技術設計見[架構說明](docs/ARCHITECTURE.md)。

## 授權

以 [Apache License 2.0](LICENSE) 授權。依授權條款第 4(d) 節，衍生作品與分支必須保留 [NOTICE](NOTICE) 中的出處標示。第三方元件與字型的授權列於 NOTICE 與 `third_party/`。
