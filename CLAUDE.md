# CLAUDE.md

JetBrains 插件（Kotlin），在工具視窗顯示台股報價。使用說明見 README.md。

## 指令

```bash
./gradlew test                              # 單元測試
./gradlew test --tests '*PollScheduleTest'  # 單一測試
./gradlew buildPlugin                       # 打包到 build/distributions/
./gradlew runPyCharm                        # 開獨立的測試 IDE
python3 dev/simulate_market.py open         # 模擬盤中：open|close|holiday|blocked
```

- 省下平台下載要設 `localIdePath`，見 README。未寫進 `~/.gradle/gradle.properties` 時，每個指令都要帶 `-P` 參數。
- 用 `runPyCharm`，不要用 `runIde`：以 RubyMine 為平台時，後者開不進專案，疑似卡在授權畫面。

## 架構

資料流：`TwseClient` → `QuoteService` → `StockPanel`

- `QuoteService`：App 層級，**唯一可以發出報價請求的地方**，所有視窗共用結果。狀態只在 EDT 存取，網路在背景執行緒。
- `PollSchedule`：查詢間隔與失敗退避。`MarketSession`：開盤、收盤、休市判斷。兩者都是純邏輯，改動要補單元測試。
- `TwseClient`：組網址與解析 JSON，會阻塞。
- `WatchlistService`：自選股，存於 IDE 設定的 `twStock.xml`。一律透過它的方法修改，才會通知所有視窗。
- `ui/`：畫面。

## 規則

- **不要對證交所做壓力測試或縮短 5 秒間隔**，IP 可能被封鎖。測頻率或盤中行為請用 `dev/simulate_market.py`。
- 新增股票不能增加請求數：一次請求查完整批（實測單次可帶 100 檔）。
- 報價欄位：`z` 成交價，盤中常是 `"-"`，改用 `trade.z`；`pz` 看起來是試撮價，不可當成交價；`y` 昨收，`d` 交易日，`a`/`f` 賣價與量，`b`/`g` 買價與量。
- 國定假日用報價日期判斷，不維護假日表。
- 紅漲綠跌，顏色用 `ui/Format.kt` 的 `trendColor`。版面要在約 280px 寬時仍看得完整。
- 只用 2024.3 就有的平台 API，不用內部 API。
- `plugin.xml` 的 `<id>` 上架後不能改；目前仍是 `com.twstock.helloworld`，首次上架前要決定正式名稱。
- 使用者看得到的文字和註解用繁體中文。

## Git

初期開發直接提交到 `master`，不開分支。訊息用英文，格式 `feat: xxx`。只在使用者要求時才 commit。
