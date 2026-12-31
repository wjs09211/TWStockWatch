# TW Stock Watch

在 JetBrains IDE 裡看台股報價的插件，支援 2024.3 以上版本（PyCharm、GoLand、RubyMine、IntelliJ IDEA 等）。

## 功能

- 加權指數、櫃買指數
- 自選股清單：新增、移除、排序，支援上市與上櫃，所有專案共用並自動儲存
- 個股明細：開高低收、漲跌停、最佳五檔
- 盤中約每 5 秒更新，其他時間每分鐘；視窗收起來就不查詢
- 台股慣例的紅漲綠跌，支援深色與淺色主題

## 安裝

1. 取得 zip：自行打包（見下方），產物在 `build/distributions/`。
2. IDE 開啟 **Settings → Plugins → ⚙️ → Install Plugin from Disk...**，選擇 zip，不要解壓縮。
3. 點右側邊欄的 **TW Stock** 圖示，輸入代號（例如 `2330`）按 Enter 加入自選股。

## 開發

需要 JDK 17 以上來執行 Gradle；編譯用的 JDK 21 和 IntelliJ 平台會自動下載（約 1 GB）。

| 指令 | 用途 |
|---|---|
| `./gradlew test` | 單元測試 |
| `./gradlew buildPlugin` | 打包 zip |
| `./gradlew runPyCharm` | 用本機的 PyCharm 開獨立的測試 IDE |
| `python3 dev/simulate_market.py open` | 用假資料模擬盤中 |

`runPyCharm` 預設使用 `/Applications/PyCharm.app`，其他位置請加 `-PpyCharmPath=<路徑>`。

### 省下平台下載

本機若已裝有 **2024.3** 的 JetBrains IDE，可以直接拿來編譯。在 `~/.gradle/gradle.properties` 加入（以 macOS 的 RubyMine 為例，路徑要寫完整）：

```properties
localIdePath=/Users/<你的帳號>/Applications/RubyMine.app
org.gradle.java.installations.paths=/Users/<你的帳號>/Applications/RubyMine.app/Contents/jbr/Contents/Home
```

### 模擬盤中

不用等開盤也能測試。腳本會啟動本機的假報價伺服器，並調整插件的時鐘（需要 Python 3.9 以上）：

| 情境 | 內容 |
|---|---|
| `open` | 08:59:30 開始，經歷開盤與漲停 |
| `close` | 13:34:30 開始，經歷收盤 |
| `holiday` | 平日休市 |
| `blocked` | 盤中斷線 60 秒，模擬 IP 被擋 |

## 資料來源與限制

報價來自[證交所基本市況報導](https://mis.twse.com.tw/)網站使用的介面。它不是有正式文件的 API，格式可能變動，請求太頻繁也可能被封鎖 IP。插件因此限制整個 IDE 至少間隔 5 秒才查詢一次，失敗後會逐步拉長到 5 分鐘。

報價僅供參考，不構成投資建議。

## 授權

[MIT + Commons Clause](LICENSE.md)：可以自由使用（包含上班時使用）、修改和分享，但**不得販售**本軟體，或以它的功能為主的付費產品與服務。轉發時請附上授權條款與著作權聲明。
