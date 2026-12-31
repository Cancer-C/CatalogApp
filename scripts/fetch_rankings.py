#!/usr/bin/env python3
"""Crawl live rankings, categories, and actresses into docs/rankings.json."""
from __future__ import annotations

import json
import os
import re
import ssl
import time
import urllib.parse
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

from bs4 import BeautifulSoup

OUT_PATH = Path("docs/rankings.json")
PROXY_ORIGIN = "https://av.xuchen520.vip"

CODE_RE = re.compile(r"\b([A-Z]{2,6}-?\d{2,5}|FC2-?PPV-?\d{5,8})\b", re.I)
DATE_RE = re.compile(r"\b((?:19|20)\d{2})[-/.](0?[1-9]|1[0-2])[-/.](0?[1-9]|[12]\d|3[01])\b")

NOISE_PREFIXES = {
    "XS", "SM", "MD", "LG", "XL", "COL", "ROW", "BTN", "NAV", "TAB", "BOX",
    "IMG", "SVG", "PNG", "JPG", "GIF", "CSS", "UTF", "ISO", "SHA", "RGB",
    "HSL", "URL", "URI", "API", "APP", "WEB", "NET", "COM", "ORG", "HTTP",
    "HTML", "FONT", "LINE", "TEXT", "FLEX", "GRID", "AUTO", "NONE", "LEFT",
    "SIZE", "BASE", "ICON", "MENU", "ITEM", "LIST", "PAGE", "CARD", "FORM",
    "ARIA", "DATA", "META", "HEAD", "BODY", "MAIN", "FOOT", "WRAP", "WP",
}

CURATED_WESTERN_ACTRESSES = [
    ("メロディー・雛・マークス", "Melody Marks / 梅洛迪"),
    ("エヴァ・エルフィー", "Eva Elfie / 伊娃"),
    ("ラナ・ローデス", "Lana Rhoades / 拉娜羅茲"),
    ("ライリー・リード", "Riley Reid / 萊莉里德"),
    ("スウィーティー・フォックス", "Sweetie Fox / 甜心狐狸"),
    ("ミア・ハリファ", "Mia Khalifa / 米婭哈利法"),
    ("アンジェラ・ホワイト", "Angela White / 安吉拉懷特"),
    ("アベラ・デンジャー", "Abella Danger / 阿貝拉丹杰"),
    ("サーシャ・グレイ", "Sasha Grey / 薩莎格雷"),
    ("ブランド・ラブ", "Brandi Love / 布蘭迪樂芙"),
    ("リサ・アン", "Lisa Ann / 麗莎安"),
    ("エミリー・ウィリス", "Emily Willis / 艾米麗威利斯"),
]

CURATED_MALE_ACTORS = [
    ("しみけん", "清水健 / Shimiken"),
    ("トニー大木", "東尼大木 / Tony Oki"),
    ("加藤鷹", "加藤鷹 / Taka Kato"),
    ("結城結弦", "結城結弦 / Yuzuru Yuki"),
    ("黒田悠斗", "黑田悠斗 / Yuto Kuroda"),
    ("森林原人", "森林原人 / Genjin Moribayashi"),
    ("吉村卓", "吉村卓 / Taku Yoshimura"),
    ("沢井亮", "澤井亮 / Ryo Sawai"),
    ("小田切ジュン", "小田切潤 / Jun Odagiri"),
    ("有馬芳彦", "有馬芳彥 / Yoshihiko Arima"),
    ("貞松大輔", "貞松大輔 / Daisuke Sadamatsu"),
    ("鮫島", "鮫島 / Samejima"),
]


def fetch_html(url: str, cookie: str = "", timeout: int = 15) -> str:
    ctx = ssl.create_default_context()
    ctx.check_hostname = False
    ctx.verify_mode = ssl.CERT_NONE
    parsed = urllib.parse.urlparse(url)
    referer = f"{parsed.scheme}://{parsed.netloc}/"
    headers = {
        "User-Agent": (
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 "
            "(KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        ),
        "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
        "Accept-Language": "zh-TW,zh-CN;q=0.9,ja;q=0.8,en;q=0.7",
        "Referer": referer,
    }
    if cookie:
        headers["Cookie"] = cookie
    req = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(req, timeout=timeout, context=ctx) as resp:
        return resp.read().decode("utf-8", errors="ignore")


def normalize_code(raw: str) -> str:
    up = raw.strip().upper()
    if up.startswith("FC2"):
        digits = re.sub(r"\D", "", up[3:])
        return f"FC2-PPV-{digits}" if digits else up
    if "-" in up or len(up) < 4:
        return up
    letters = "".join(ch for ch in up if ch.isalpha())
    digits = up[len(letters):]
    return f"{letters}-{digits}" if letters and digits else up


def is_likely_code(code: str) -> bool:
    up = code.strip().upper()
    if up.startswith("FC2-PPV-"):
        return True
    parts = up.split("-", 1)
    if len(parts) != 2:
        return False
    prefix, digits = parts
    return 2 <= len(prefix) <= 6 and 2 <= len(digits) <= 5 and digits.isdigit() and prefix not in NOISE_PREFIXES


def unwrap_cover(raw: str, base_url: str) -> str:
    u = (raw or "").strip()
    if not u:
        return ""
    u = urllib.parse.urljoin(base_url, u)
    marker = "/img?u="
    idx = u.rfind(marker)
    if idx != -1:
        inner = u[idx + len(marker):].split("&", 1)[0]
        decoded = urllib.parse.unquote(inner)
        if decoded.startswith(("http://", "https://")):
            u = decoded
    if u.lower().endswith(".svg"):
        return ""
    return u if u.startswith(("http://", "https://")) else ""


def extract_date(text: str) -> str:
    m = DATE_RE.search(text or "")
    if not m:
        return ""
    return f"{m.group(1)}-{int(m.group(2)):02d}-{int(m.group(3)):02d}"


def parse_javbus_movies(html: str, base_url: str, category: str, limit: int = 30) -> list[dict]:
    if "error code: 1015" in html.lower() or "rate limited" in html.lower():
        return []
    soup = BeautifulSoup(html, "html.parser")
    boxes = soup.select("a.movie-box, .movie-list .item, .grid-item, .movie-item")
    seen: set[str] = set()
    items: list[dict] = []

    for el in boxes:
        link_el = el if el.name == "a" else el.select_one("a[href]")
        href = (link_el.get("href") or "").strip() if link_el else ""
        detail_url = urllib.parse.urljoin(base_url, href) if href else ""

        img = el.select_one("img")
        raw_cover = ""
        if img:
            for attr in ("data-src", "data-original", "src"):
                val = (img.get(attr) or "").strip()
                if val and not val.lower().endswith(".svg"):
                    raw_cover = val
                    break
        cover_url = unwrap_cover(raw_cover, base_url)

        date_tags = el.select("date")
        date_texts = " ".join(d.get_text(" ", strip=True) for d in date_tags)
        raw_text = " ".join(filter(None, [
            date_texts,
            (img.get("alt") if img else ""),
            el.get_text(" ", strip=True),
        ]))

        code = ""
        for m in CODE_RE.finditer(raw_text.upper()):
            cand = normalize_code(m.group(1))
            if is_likely_code(cand):
                code = cand
                break
        if not code or code in seen:
            continue
        seen.add(code)

        span_el = el.select_one(".photo-info span, .video-title, .title")
        raw_title = (span_el.get_text(" ", strip=True) if span_el else "") or ((img.get("title") or img.get("alt") or "") if img else "")
        raw_title = re.sub(r"\s+", " ", raw_title).strip()

        rel_date = extract_date(date_texts) or extract_date(raw_text)
        if rel_date and not extract_date(raw_title):
            title = f"{raw_title} {code} / {rel_date}".strip() if raw_title else f"{code} / {rel_date}"
        else:
            title = raw_title or code

        # Detect subtitle / category hints from item tags
        tag_text = " ".join(t.get_text(" ", strip=True) for t in el.select(".item-tag button, .btn, .tag"))
        cats = [c for c in [category] if c]
        if "字幕" in tag_text and "字幕" not in cats:
            cats.append("字幕")
        if "高清" in tag_text and "高清" not in cats:
            cats.append("高清")

        items.append({
            "rank": len(items) + 1,
            "code": code,
            "title": title,
            "actressName": "",
            "category": ",".join(cats),
            "coverUrl": cover_url,
            "detailUrl": detail_url or f"{PROXY_ORIGIN}/{code}",
            "sourceSite": base_url,
        })
        if len(items) >= limit:
            break
    return items


ACTRESS_BADGE_RE = re.compile(
    r"(?:\s+(?:有碼|無碼|有码|无码|歐美|欧美|高清|字幕|單體|单体|HD|SUB))+$",
    re.I,
)


def clean_actress_name(raw: str) -> str:
    collapsed = re.sub(r"\s+", " ", raw or "").strip()
    if not collapsed:
        return ""
    return ACTRESS_BADGE_RE.sub("", collapsed).strip()


def parse_javbus_stars(html: str, base_url: str, tags: str, limit: int = 40) -> list[dict]:
    if "error code: 1015" in html.lower() or "rate limited" in html.lower():
        return []
    soup = BeautifulSoup(html, "html.parser")
    anchors = soup.select("a.avatar-box[href*='/star/'], a[href*='/star/']")
    seen: set[str] = set()
    actors: list[dict] = []

    for a in anchors:
        href = (a.get("href") or "").strip()
        if not href:
            continue
        star_url = urllib.parse.urljoin(base_url, href)
        star_url = re.sub(r"/(?:en|ja|ko)/uncensored/star/", "/uncensored/star/", star_url, flags=re.I)
        star_url = re.sub(r"/(?:en|ja|ko)/star/", "/star/", star_url, flags=re.I)

        img = a.select_one("img")
        name_el = a.select_one(".photo-info span")
        candidates = [
            (img.get("title") if img else "") or "",
            (img.get("alt") if img else "") or "",
            (name_el.get_text(" ", strip=True) if name_el else ""),
            a.get_text(" ", strip=True),
        ]
        name = next((clean_actress_name(c) for c in candidates if clean_actress_name(c)), "")
        if not name or name in seen:
            continue
        seen.add(name)

        avatar_raw = ""
        if img:
            for attr in ("data-src", "data-original", "src"):
                val = (img.get(attr) or "").strip()
                if val and not val.lower().endswith(".svg"):
                    avatar_raw = val
                    break
        avatar_url = unwrap_cover(avatar_raw, base_url)
        actors.append({
            "name": name,
            "isAmateur": False,
            "tags": tags,
            "sourceSite": star_url,
            "avatarUrl": avatar_url,
            "notes": f"來源：{tags}",
        })
        if len(actors) >= limit:
            break
    return actors


def parse_avleague_stars(html: str, base_url: str, tags: str, limit: int = 36) -> list[dict]:
    soup = BeautifulSoup(html, "html.parser")
    seen: set[str] = set()
    actors: list[dict] = []
    for a in soup.select("a[href*='/actress/']"):
        href = urllib.parse.urljoin(base_url, (a.get("href") or "").strip())
        parent = a.parent
        grand = parent.parent if parent else None
        container = grand or parent or a
        img = a.select_one("img") or container.select_one("img")
        name = ""
        for cand in (a.get("title") or "", (img.get("alt") if img else "") or "", a.get_text(" ", strip=True)):
            cand = re.sub(r"\s+", " ", cand).strip()
            if 2 <= len(cand) <= 30:
                name = cand
                break
        if not name or name in seen:
            continue
        seen.add(name)
        avatar = ""
        if img:
            for attr in ("data-src", "data-original", "src"):
                val = (img.get(attr) or "").strip()
                if val and not val.lower().endswith(".svg"):
                    avatar = unwrap_cover(val, base_url)
                    break
        actors.append({
            "name": name,
            "isAmateur": False,
            "tags": tags,
            "sourceSite": href,
            "avatarUrl": avatar,
            "notes": "AV-League 人氣女優榜",
        })
        if len(actors) >= limit:
            break
    return actors


def safe_crawl_movies(urls: list[str], category: str, cookie: str, limit: int = 30) -> list[dict]:
    merged: dict[str, dict] = {}
    for u in urls:
        try:
            html = fetch_html(u, cookie=cookie)
            parsed = parse_javbus_movies(html, u, category=category, limit=limit)
            for item in parsed:
                if item["code"] not in merged:
                    merged[item["code"]] = item
            time.sleep(0.35)
            if len(merged) >= limit:
                break
        except Exception as exc:
            print(f"[WARN] movies {category} {u} failed: {exc}")
    result = list(merged.values())[:limit]
    for idx, it in enumerate(result, start=1):
        it["rank"] = idx
    return result


def safe_crawl_stars(urls: list[str], tags: str, cookie: str, limit: int = 40) -> list[dict]:
    merged: dict[str, dict] = {}
    for u in urls:
        try:
            html = fetch_html(u, cookie=cookie)
            parsed = parse_avleague_stars(html, u, tags, limit) if "av-league.com" in u else parse_javbus_stars(html, u, tags, limit)
            for a in parsed:
                key = a["name"]
                if key not in merged:
                    merged[key] = a
                else:
                    # Merge tags & fill missing avatar
                    old_tags = [t.strip() for t in merged[key]["tags"].split(",") if t.strip()]
                    for nt in tags.split(","):
                        nt = nt.strip()
                        if nt and nt not in old_tags:
                            old_tags.append(nt)
                    merged[key]["tags"] = ",".join(old_tags)
                    if not merged[key]["avatarUrl"] and a["avatarUrl"]:
                        merged[key]["avatarUrl"] = a["avatarUrl"]
            time.sleep(0.35)
            if len(merged) >= limit:
                break
        except Exception as exc:
            print(f"[WARN] stars {tags} {u} failed: {exc}")
    return list(merged.values())[:limit]


def main() -> None:
    OUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    existing = {}
    if OUT_PATH.exists():
        try:
            existing = json.loads(OUT_PATH.read_text(encoding="utf-8"))
        except Exception:
            existing = {}

    prev_boards = existing.get("boards", {}) if isinstance(existing.get("boards"), dict) else {}
    prev_cats = existing.get("categories", {}) if isinstance(existing.get("categories"), dict) else {}
    prev_actors = existing.get("actresses", []) if isinstance(existing.get("actresses"), list) else []

    cookie = os.environ.get("RANKING_COOKIE", "").strip()

    # 1. Crawl Rankings Boards with DISTINCT real sources per board
    def filter_fc2(items: list[dict]) -> list[dict]:
        out = [it for it in items if "FC2" in it.get("code", "").upper() or "FC2" in it.get("title", "").upper() or "PPV" in it.get("title", "").upper()]
        for idx, it in enumerate(out, start=1):
            it["rank"] = idx
        return out

    def filter_western(items: list[dict]) -> list[dict]:
        jp_prefixes = {
            "SSIS", "SONE", "MIDV", "MIDA", "MIDE", "IPZZ", "IPX", "STARS", "START", "ABF", "ABW",
            "JUR", "JUQ", "FSDSS", "EBWH", "EBOD", "CAWD", "CAWB", "PRED", "PPPE", "JUFE", "DASS",
            "HMN", "MEYD", "WAAA", "ADN", "RBK", "SSNI", "SNIS", "SDDE", "HEYZO", "FC2", "MIAA",
            "MIAB", "MIRD", "MIMK", "ROE", "VENX", "CJOD", "BF", "SDJS", "NPJS", "GVH",
        }
        western_hints = (
            "melody", "marks", "eva", "elfie", "lana", "rhoades", "riley", "reid", "angela", "white",
            "abella", "danger", "sasha", "grey", "brandi", "love", "lisa", "ann", "mia", "khalifa",
            "sweetie", "fox", "emily", "willis", "歐美", "欧美", "金髪", "金发", "白人", "外国", "外國", "洋",
        )
        out = []
        for it in items:
            code = it.get("code", "").upper()
            prefix = code.split("-", 1)[0]
            title_low = it.get("title", "").lower()
            has_hint = any(h in title_low for h in western_hints)
            if has_hint or prefix not in jp_prefixes:
                out.append(it)
        for idx, it in enumerate(out, start=1):
            it["rank"] = idx
        return out

    board_sources: list[tuple[str, list[str], str]] = [
        ("有碼|日榜", [f"{PROXY_ORIGIN}/", f"{PROXY_ORIGIN}/page/1"], "有碼"),
        ("有碼|周榜", [f"{PROXY_ORIGIN}/page/2", f"{PROXY_ORIGIN}/page/3"], "有碼"),
        ("有碼|月榜", [f"{PROXY_ORIGIN}/page/4", f"{PROXY_ORIGIN}/page/5"], "有碼"),
        ("TOP250|日榜", [f"{PROXY_ORIGIN}/search/BEST", f"{PROXY_ORIGIN}/search/1080p", f"{PROXY_ORIGIN}/genre/sub"], "TOP250,字幕"),
        ("TOP250|周榜", [f"{PROXY_ORIGIN}/search/%E5%90%88%E9%9B%86", f"{PROXY_ORIGIN}/search/4K"], "TOP250,精選"),
        ("TOP250|月榜", [f"{PROXY_ORIGIN}/search/8%E6%99%82%E9%96%93", f"{PROXY_ORIGIN}/search/BEST"], "TOP250,合集"),
        ("看熱播|日榜", [f"{PROXY_ORIGIN}/search/%E5%AD%97%E5%B9%95", f"{PROXY_ORIGIN}/genre/sub/2"], "熱播,字幕"),
        ("看熱播|周榜", [f"{PROXY_ORIGIN}/search/%E6%96%B0%E4%BA%BA", f"{PROXY_ORIGIN}/search/%E5%B7%A8%E4%B9%B3"], "熱播,人氣"),
        ("看熱播|月榜", [f"{PROXY_ORIGIN}/search/%E4%BA%BA%E5%A6%BB", f"{PROXY_ORIGIN}/search/%E7%B4%A0%E4%BA%BA"], "熱播,熱門"),
        ("無碼|日榜", [f"{PROXY_ORIGIN}/uncensored", f"{PROXY_ORIGIN}/uncensored/page/1"], "無碼"),
        ("無碼|周榜", [f"{PROXY_ORIGIN}/uncensored/page/2"], "無碼"),
        ("無碼|月榜", [f"{PROXY_ORIGIN}/uncensored/page/3", f"{PROXY_ORIGIN}/uncensored/page/4"], "無碼"),
        ("歐美|日榜", [
            f"{PROXY_ORIGIN}/search/Melody+Marks",
            f"{PROXY_ORIGIN}/search/Eva+Elfie",
            f"{PROXY_ORIGIN}/search/Angela+White",
            f"{PROXY_ORIGIN}/search/Riley+Reid",
            f"{PROXY_ORIGIN}/search/Lana+Rhoades",
            f"{PROXY_ORIGIN}/search/Brandi+Love",
            f"{PROXY_ORIGIN}/search/Abella+Danger",
        ], "歐美"),
        ("FC2|日榜", [
            f"{PROXY_ORIGIN}/search/FC2-PPV",
            f"{PROXY_ORIGIN}/search/FC2",
        ], "FC2,無碼"),
    ]

    boards: dict[str, list[dict]] = {}
    for key, urls, cat in board_sources:
        items = safe_crawl_movies(urls, category=cat, cookie=cookie, limit=36)
        if key.startswith("FC2"):
            items = filter_fc2(items)[:30]
        elif key.startswith("歐美"):
            items = filter_western(items)[:30]
        else:
            items = items[:30]
        boards[key] = items if items else prev_boards.get(key, [])
        print(f"[INFO] board {key}: {len(boards[key])} items")

    # 2. Crawl Categories (all 5 domains + popular genres)
    category_sources: list[tuple[str, list[str], str]] = [
        ("有碼", [f"{PROXY_ORIGIN}/", f"{PROXY_ORIGIN}/page/2"], "有碼"),
        ("無碼", [f"{PROXY_ORIGIN}/uncensored", f"{PROXY_ORIGIN}/uncensored/page/2"], "無碼"),
        ("歐美", [
            f"{PROXY_ORIGIN}/search/Melody+Marks",
            f"{PROXY_ORIGIN}/search/Eva+Elfie",
            f"{PROXY_ORIGIN}/search/Angela+White",
            f"{PROXY_ORIGIN}/search/Riley+Reid",
        ], "歐美"),
        ("FC2", [f"{PROXY_ORIGIN}/search/FC2-PPV", f"{PROXY_ORIGIN}/search/FC2"], "FC2,無碼"),
        ("動漫", [f"{PROXY_ORIGIN}/search/COS", f"{PROXY_ORIGIN}/search/VR", f"{PROXY_ORIGIN}/search/%E5%8B%95%E6%BC%AB"], "動漫"),
        ("字幕", [f"{PROXY_ORIGIN}/genre/sub", f"{PROXY_ORIGIN}/search/%E5%AD%97%E5%B9%95"], "有碼,字幕"),
        ("巨乳", [f"{PROXY_ORIGIN}/search/%E5%B7%A8%E4%B9%B3"], "有碼,巨乳"),
        ("人妻", [f"{PROXY_ORIGIN}/search/%E4%BA%BA%E5%A6%BB"], "有碼,人妻"),
        ("素人", [f"{PROXY_ORIGIN}/search/%E7%B4%A0%E4%BA%BA"], "有碼,素人"),
    ]

    categories: dict[str, list[dict]] = {}
    for cat_key, urls, tag in category_sources:
        if cat_key == "有碼" and boards.get("有碼|日榜"):
            items = boards["有碼|日榜"]
        elif cat_key == "無碼" and boards.get("無碼|日榜"):
            items = boards["無碼|日榜"]
        elif cat_key == "歐美" and boards.get("歐美|日榜"):
            items = boards["歐美|日榜"]
        elif cat_key == "FC2" and boards.get("FC2|日榜"):
            items = boards["FC2|日榜"]
        elif cat_key == "字幕" and boards.get("看熱播|日榜"):
            items = boards["看熱播|日榜"]
        else:
            items = safe_crawl_movies(urls, category=tag, cookie=cookie, limit=28)
            if cat_key == "FC2":
                items = filter_fc2(items)
            elif cat_key == "歐美":
                items = filter_western(items)
        categories[cat_key] = items[:28] if items else prev_cats.get(cat_key, [])
        print(f"[INFO] category {cat_key}: {len(categories[cat_key])} items")

    # 3. Crawl Actresses MUCH more thoroughly (portrait-only avatars, clean names)
    def is_valid_portrait(url: str) -> bool:
        u = (url or "").lower()
        if not u.startswith(("http://", "https://")):
            return False
        bad_markers = ("/pics/thumb/", "/imgs/thumbs/", "/pics/cover/", "nowprinting", "noimage", ".svg")
        return not any(m in u for m in bad_markers)

    actor_map: dict[str, dict] = {}

    def merge_actors(actor_list: list[dict]) -> None:
        for a in actor_list:
            name = clean_actress_name(str(a.get("name") or ""))
            if not name:
                continue
            avatar = str(a.get("avatarUrl") or "").strip()
            if avatar and not is_valid_portrait(avatar):
                avatar = ""
            if name not in actor_map:
                copy_a = dict(a)
                copy_a["name"] = name
                copy_a["avatarUrl"] = avatar
                actor_map[name] = copy_a
            else:
                old_tags = [t.strip() for t in str(actor_map[name].get("tags", "")).split(",") if t.strip()]
                for nt in str(a.get("tags", "")).split(","):
                    nt = nt.strip()
                    if nt and nt not in old_tags:
                        old_tags.append(nt)
                actor_map[name]["tags"] = ",".join(old_tags)
                if not actor_map[name].get("avatarUrl") and avatar:
                    actor_map[name]["avatarUrl"] = avatar
                if not actor_map[name].get("sourceSite") and a.get("sourceSite"):
                    actor_map[name]["sourceSite"] = a["sourceSite"]

    # Censored & Recommended actresses: pages 1..6 + AV-League
    censored_urls = [f"{PROXY_ORIGIN}/actresses"] + [f"{PROXY_ORIGIN}/actresses/{p}" for p in range(2, 7)] + [
        "https://www.av-league.com/zh-hant/actress-list/ctag/10_all_default_1.html",
        "https://www.av-league.com/zh-hant/actress-list/ctag/10_all_default_2.html",
    ]
    censored_actors = safe_crawl_stars(censored_urls, tags="推薦,有碼(女)", cookie=cookie, limit=180)
    merge_actors(censored_actors)

    # Uncensored actresses: pages 1..4
    uncensored_urls = [f"{PROXY_ORIGIN}/uncensored/actresses"] + [f"{PROXY_ORIGIN}/uncensored/actresses/{p}" for p in range(2, 5)]
    uncensored_actors = safe_crawl_stars(uncensored_urls, tags="無碼", cookie=cookie, limit=120)
    merge_actors(uncensored_actors)

    # Western actresses (use /searchstar/ without /en/ to avoid proxy 403)
    for jp_name, note in CURATED_WESTERN_ACTRESSES:
        en_first = note.split("/")[0].strip()
        found = safe_crawl_stars(
            [
                f"{PROXY_ORIGIN}/searchstar/{urllib.parse.quote(jp_name)}",
                f"{PROXY_ORIGIN}/searchstar/{urllib.parse.quote(en_first)}",
            ],
            tags="歐美,歐美(女)",
            cookie=cookie,
            limit=1,
        )
        if found:
            found[0]["notes"] = note
            merge_actors(found)
        else:
            merge_actors([{
                "name": en_first,
                "isAmateur": False,
                "tags": "歐美,歐美(女)",
                "sourceSite": f"{PROXY_ORIGIN}/search/{urllib.parse.quote(en_first)}",
                "avatarUrl": "",
                "notes": f"{jp_name} / {note}",
            }])

    # Male actors
    for jp_name, note in CURATED_MALE_ACTORS:
        merge_actors([{
            "name": jp_name,
            "isAmateur": False,
            "tags": "男優,有碼(男)",
            "sourceSite": f"{PROXY_ORIGIN}/search/{urllib.parse.quote(jp_name)}",
            "avatarUrl": "",
            "notes": note,
        }])

    actresses = list(actor_map.values())
    if len(actresses) < len(prev_actors):
        merge_actors(prev_actors)
        actresses = list(actor_map.values())
    for idx, a in enumerate(actresses, start=1):
        a["id"] = idx
    print(f"[INFO] actresses total: {len(actresses)} (with portrait: {sum(1 for a in actresses if a.get('avatarUrl'))})")

    # 4. Harvest real studios, series, and directors from live movie detail pages
    prev_studios = existing.get("studios", []) if isinstance(existing.get("studios"), list) else []
    prev_series = existing.get("series", []) if isinstance(existing.get("series"), list) else []
    prev_directors = existing.get("directors", []) if isinstance(existing.get("directors"), list) else []

    studios_map: dict[str, dict] = {
        str(x.get("name", "")).strip(): dict(x) for x in prev_studios if isinstance(x, dict) and x.get("name")
    }
    series_map: dict[str, dict] = {
        str(x.get("name", "")).strip(): dict(x) for x in prev_series if isinstance(x, dict) and x.get("name")
    }
    directors_map: dict[str, dict] = {
        str(x.get("name", "")).strip(): dict(x) for x in prev_directors if isinstance(x, dict) and x.get("name")
    }

    sample_movies = (
        boards.get("有碼|日榜", [])[:14]
        + boards.get("有碼|周榜", [])[:8]
        + boards.get("無碼|日榜", [])[:6]
    )
    seen_detail: set[str] = set()
    for mv in sample_movies:
        d_url = (mv.get("detailUrl") or "").strip()
        if not d_url or d_url in seen_detail:
            continue
        seen_detail.add(d_url)
        try:
            d_html = fetch_html(d_url, cookie=cookie, timeout=12)
            if "error code: 1015" in d_html.lower():
                break
            dsoup = BeautifulSoup(d_html, "html.parser")
            for a in dsoup.select("a[href*='/studio/']"):
                name = re.sub(r"\s+", " ", a.get_text(" ", strip=True)).strip()
                href = urllib.parse.urljoin(d_url, (a.get("href") or "").strip())
                if name and href and name not in studios_map:
                    studios_map[name] = {
                        "id": href.rstrip("/").split("/")[-1],
                        "name": name,
                        "url": href,
                        "type": "片商",
                        "note": f"代表作：{mv.get('code', '')}",
                    }
            for a in dsoup.select("a[href*='/series/']"):
                name = re.sub(r"\s+", " ", a.get_text(" ", strip=True)).strip()
                href = urllib.parse.urljoin(d_url, (a.get("href") or "").strip())
                if name and href and name not in series_map:
                    series_map[name] = {
                        "id": href.rstrip("/").split("/")[-1],
                        "name": name,
                        "url": href,
                        "type": "系列",
                        "note": f"代表作：{mv.get('code', '')}",
                    }
            for a in dsoup.select("a[href*='/director/']"):
                name = re.sub(r"\s+", " ", a.get_text(" ", strip=True)).strip()
                href = urllib.parse.urljoin(d_url, (a.get("href") or "").strip())
                if name and href and name not in directors_map:
                    directors_map[name] = {
                        "id": href.rstrip("/").split("/")[-1],
                        "name": name,
                        "url": href,
                        "type": "導演",
                        "note": f"代表作：{mv.get('code', '')}",
                    }
            time.sleep(0.25)
        except Exception as exc:
            print(f"[WARN] detail meta {d_url} failed: {exc}")

    studios = list(studios_map.values())[:60]
    series = list(series_map.values())[:60]
    directors = list(directors_map.values())[:60]
    print(f"[INFO] directories: studios={len(studios)}, series={len(series)}, directors={len(directors)}")

    payload = {
        "updatedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "boards": boards,
        "categories": categories,
        "actresses": actresses,
        "studios": studios,
        "series": series,
        "directors": directors,
    }
    OUT_PATH.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(
        f"Wrote {OUT_PATH}: boards={sum(len(v) for v in boards.values())}, "
        f"categories={sum(len(v) for v in categories.values())}, actresses={len(actresses)}, "
        f"studios={len(studios)}, series={len(series)}, directors={len(directors)}"
    )


if __name__ == "__main__":
    main()
