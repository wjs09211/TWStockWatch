#!/usr/bin/env python3
"""模擬台股盤中：啟動假的報價伺服器，並用調整過的時鐘開啟測試 IDE。資料全是假的。

用法：python3 dev/simulate_market.py [情境] [-PidePath=<IDE 路徑>] [其他 gradle 參數...]
  open     08:59:30 開始，經歷開盤（預設）
  close    13:34:30 開始，經歷收盤
  holiday  平日休市，只有前一個交易日的報價
  blocked  盤中，30 秒後開始斷線 60 秒，模擬 IP 被擋

沒指定 idePath 時，用編譯時的平台開啟。
"""
import json
import random
import subprocess
import sys
import threading
import time
from datetime import datetime, timedelta
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlparse

STARTS = {"open": "08:59:30", "close": "13:34:30", "holiday": "10:00:00", "blocked": "10:00:00"}
TODAY, LAST_DAY = "20270104", "20261231"
STOCKS = {  # 代號: (交易所, 名稱, 昨收)
    "t00": ("tse", "發行量加權股價指數", 38835.27), "o00": ("otc", "櫃買指數", 302.22),
    "2330": ("tse", "台積電", 2150), "0050": ("tse", "元大台灣50", 90.9),
    "2317": ("tse", "鴻海", 224.5), "2454": ("tse", "聯發科", 3740),
    "6488": ("otc", "環球晶", 604), "2603": ("tse", "長榮", 200),
}
LIMIT_UP = "2317"  # 開盤後一路漲到漲停，鎖住後沒有賣單


class Market:
    def __init__(self, scenario):
        self.scenario = scenario
        self.start = datetime.strptime(f"{TODAY} {STARTS[scenario]}", "%Y%m%d %H:%M:%S")
        self.began = None  # 第一次查詢才開始計時，和 IDE 的時鐘對齊
        self.lock = threading.Lock()
        self.state = {}

    def elapsed(self):
        self.began = self.began or time.monotonic()
        return time.monotonic() - self.began

    def now(self):
        return self.start + timedelta(seconds=self.elapsed())

    def blocked(self):
        return self.scenario == "blocked" and 30 <= self.elapsed() < 90

    def quote(self, exchange, code):
        market, name, prev = STOCKS.get(code, ("tse", f"模擬{code}", 100.0))
        if market != exchange:
            return None
        now, index = self.now(), code in ("t00", "o00")
        q = {"c": code, "n": name, "ex": exchange, "y": f"{prev:.4f}"}
        opened = now.strftime("%H:%M:%S") >= "09:00:00"
        if self.scenario == "holiday" or (index and not opened):
            return q | {"d": LAST_DAY, "t": "13:30:00", "z": f"{prev:.4f}", "o": f"{prev:.4f}",
                        "h": f"{prev:.4f}", "l": f"{prev:.4f}", "v": "1000"}
        up, down = prev * 1.1, prev * 0.9
        q |= {"d": TODAY, "t": min(now.strftime("%H:%M:%S"), "13:30:00")}
        if not index:
            q |= {"u": f"{up:.4f}", "w": f"{down:.4f}"}
        if not opened:  # 試撮：只有 pz，沒有成交
            return q | {"z": "-", "o": "-", "h": "-", "l": "-", "v": "-", "pz": f"{prev * 1.02:.4f}"}
        s = self.state.setdefault(code, {"p": prev, "o": None, "h": 0, "l": 1e9, "v": 0})
        if now.strftime("%H:%M:%S") < "13:30:00":
            step = 0.02 if code == LIMIT_UP else random.gauss(0, 0.0005 if index else 0.002)
            s["p"] = min(up, max(down, s["p"] * (1 + step)))
            s["v"] += random.randint(1, 500)
        p = s["p"]
        s["o"] = s["o"] or p
        s["h"], s["l"] = max(s["h"], p), min(s["l"], p)
        q |= {k: f"{s[k]:.4f}" for k in "ohl"} | {"v": str(s["v"])}
        # 約一半的回應落在兩次撮合之間，z 會是 "-"
        q["z"] = f"{p:.4f}" if index or random.random() < 0.5 else "-"
        if not index:
            q["trade"] = {"z": f"{p:.4f}"}
            tick = p * 0.001
            q["b"] = "_".join(f"{p - tick * i:.4f}" for i in range(5)) + "_"
            q["g"] = "_".join(str(random.randint(1, 900)) for _ in range(5)) + "_"
            locked = p >= up
            q["a"] = "-" if locked else "_".join(f"{p + tick * (i + 1):.4f}" for i in range(5)) + "_"
            q["f"] = "-" if locked else "_".join(str(random.randint(1, 900)) for _ in range(5)) + "_"
        return q


def handler(market):
    class Handler(BaseHTTPRequestHandler):
        def do_GET(self):
            stamp = market.now().strftime("%H:%M:%S")
            if market.blocked():
                print(f"[模擬 {stamp}] 斷線", flush=True)
                self.close_connection = True
                return
            channels = parse_qs(urlparse(self.path).query).get("ex_ch", [""])[0].split("|")
            with market.lock:
                quotes = [market.quote(*c.removesuffix(".tw").split("_", 1)) for c in channels if "_" in c]
            body = json.dumps({"rtcode": "0000", "msgArray": [q for q in quotes if q]}).encode()
            self.send_response(200)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
            print(f"[模擬 {stamp}] 查詢 {len(channels)} 檔", flush=True)

        def log_message(self, *args):
            pass

    return Handler


def main():
    args = sys.argv[1:]
    scenario = args.pop(0) if args and not args[0].startswith("-") else "open"
    if scenario not in STARTS:
        sys.exit(__doc__)
    root = Path(__file__).resolve().parent.parent
    # 先編譯好再起算時間，免得編譯時就過了開盤
    subprocess.run(["./gradlew", "buildPlugin", *args], cwd=root, check=True)
    market = Market(scenario)
    server = ThreadingHTTPServer(("127.0.0.1", 0), handler(market))
    threading.Thread(target=server.serve_forever, daemon=True).start()
    url = f"http://127.0.0.1:{server.server_port}/stock/api/getStockInfo.jsp"
    demo = root / "build" / "demo"
    demo.mkdir(parents=True, exist_ok=True)
    subprocess.run(["./gradlew", "runLocalIde", f"-PtwstockApiUrl={url}",
                    f"-PtwstockNow={market.start.isoformat()}", f"--args={demo}", *args], cwd=root)


if __name__ == "__main__":
    main()
