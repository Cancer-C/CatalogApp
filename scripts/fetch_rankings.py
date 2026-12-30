import json
import os
import re
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

OUT_PATH = Path("docs/rankings.json")
BOARD_KEYS = [
    ("TOP250", "日榜"),
    ("看熱播", "日榜"),
    ("有碼", "日榜"),
    ("有碼", "周榜"),
    ("有碼", "月榜"),
    ("無碼", "日榜"),
    ("歐美", "日榜"),
    ("FC2", "日榜"),
]

CODE_RE = re.compile(r"\b[A-Z]{2,6}-?\d{2,5}\b", re.I)


def fetch_html(url: str, cookie: str = "") -> str:
    req = urllib.request.Request(
        url,
        headers={
            "User-Agent": "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0.0.0 Mobile Safari/537.36",
            "Accept": "text/html,application/xhtml+xml,*/*;q=0.8",
            **({"Cookie": cookie} if cookie else {}),
        },
    )
    with urllib.request.urlopen(req, timeout=15) as resp:
        return resp.read().decode("utf-8", errors="ignore")


def normalize_code(raw: str) -> str:
    up = raw.upper()
    if "-" in up or len(up) < 4:
        return up
    letters = "".join(ch for ch in up if ch.isalpha())
    digits = up[len(letters):]
    return f"{letters}-{digits}" if letters and digits else up


def parse_items_from_template(template: str, cookie: str, limit: int = 30) -> list[dict]:
    if not template:
        return []
    html = fetch_html(template, cookie)
    hrefs = re.findall(r'href=["\']([^"\']*(?:/v/|/movie/)[^"\']*)["\']', html, re.I)
    seen = set()
    items = []
    for href in hrefs:
        m = CODE_RE.search(href)
        if not m:
            continue
        code = normalize_code(m.group(0))
        if code in seen:
            continue
        seen.add(code)
        full_url = href if href.startswith("http") else f"https://javdb.com{href}"
        items.append({
            "rank": len(items) + 1,
            "code": code,
            "title": code,
            "actressName": "",
            "category": "有碼",
            "coverUrl": "",
            "detailUrl": full_url,
            "sourceSite": template,
        })
        if len(items) >= limit:
            break
    return items


def main() -> None:
    OUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    existing = {}
    if OUT_PATH.exists():
        try:
            existing = json.loads(OUT_PATH.read_text(encoding="utf-8")).get("boards", {})
        except Exception:
            existing = {}

    cookie = os.environ.get("RANKING_COOKIE", "").strip()
    source_map_raw = os.environ.get("RANKING_URLS_JSON", "{}")
    try:
        source_map = json.loads(source_map_raw)
    except Exception:
        source_map = {}

    boards = {}
    for domain, period in BOARD_KEYS:
        key = f"{domain}|{period}"
        tpl = source_map.get(key, "")
        parsed = []
        if tpl:
            try:
                parsed = parse_items_from_template(tpl, cookie)
            except Exception as exc:
                print(f"[WARN] {key} failed: {exc}")
        boards[key] = parsed if parsed else existing.get(key, [])

    payload = {
        "updatedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "boards": boards,
    }
    OUT_PATH.write_text(json.dumps(payload, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"Wrote {OUT_PATH} with {sum(len(v) for v in boards.values())} entries")


if __name__ == "__main__":
    main()
