# TW Stock Watch

在 JetBrains IDE 裡看台股報價的插件，支援 2024.3 以上版本。

本專案使用 [Claude Code](https://claude.com/claude-code) 開發。

![TW Stock 工具視窗：指數、自選股與最佳五檔](doc/tool-window.png)

## 功能

- 加權指數、櫃買指數
- 自選股清單：新增、移除、排序，支援上市與上櫃，最多 100 檔，所有專案共用並自動儲存
- 個股明細：開高低收、漲跌停、最佳五檔
- 盤中約每 5 秒更新，其他時間每分鐘；視窗收起來就不查詢
- 台股慣例的紅漲綠跌，支援深色與淺色主題

## 開發

需要 JDK 17 以上來執行 Gradle，編譯所需的 JDK 21 和 IntelliJ 平台會自動下載（約 1 GB）。

| 指令 | 用途 |
|---|---|
| `./gradlew test` | 單元測試 |
| `./gradlew runIde` | 開啟裝好插件的獨立測試 IDE |
| `./gradlew runLocalIde -PidePath=<IDE 路徑>` | 同上，改用本機已安裝的 IDE |
| `python3 dev/simulate_market.py open` | 用假資料模擬開盤，可加 `-PidePath` 指定 IDE |
| `./gradlew buildPlugin` | 打包 zip 到 `build/distributions/` |

模擬情境有 `open`（開盤）、`close`（收盤）、`holiday`（休市）和 `blocked`（斷線）。

## 資料來源與限制

報價來自[證交所基本市況報導](https://mis.twse.com.tw/)網站使用的介面。它不是有正式文件的 API，格式可能變動，請求太頻繁也可能被封鎖 IP。插件因此限制整個 IDE 至少間隔 5 秒才查詢一次，失敗後會逐步拉長到 5 分鐘。

報價僅供參考，不構成投資建議。
