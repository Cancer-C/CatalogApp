#!/usr/bin/env python3
"""Crawl live rankings (100 per board/period), categories (100+ each), and actresses into docs/rankings.json."""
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
FC2_ORIGIN = "https://adult.contents.fc2.com"
SUKEBEI_ORIGIN = "https://sukebei.nyaa.si"

CODE_RE = re.compile(r"\b([A-Z]{2,6}-?\d{2,5}|FC2-?PPV-?\d{5,8})\b", re.I)
FC2_STRICT_RE = re.compile(r"\bFC2[-_ ]?PPV[-_ ]?(\d{5,8})\b", re.I)
DATE_RE = re.compile(r"\b((?:19|20)\d{2})[-/.](0?[1-9]|1[0-2])[-/.](0?[1-9]|[12]\d|3[01])\b")

NOISE_PREFIXES = {
    "XS", "SM", "MD", "LG", "XL", "COL", "ROW", "BTN", "NAV", "TAB", "BOX",
    "IMG", "SVG", "PNG", "JPG", "GIF", "CSS", "UTF", "ISO", "SHA", "RGB",
    "HSL", "URL", "URI", "API", "APP", "WEB", "NET", "COM", "ORG", "HTTP",
    "HTML", "FONT", "LINE", "TEXT", "FLEX", "GRID", "AUTO", "NONE", "LEFT",
    "SIZE", "BASE", "ICON", "MENU", "ITEM", "LIST", "PAGE", "CARD", "FORM",
    "ARIA", "DATA", "META", "HEAD", "BODY", "MAIN", "FOOT", "WRAP", "WP",
}

ACTRESS_BADGE_RE = re.compile(
    r"(?:\s+(?:有碼|無碼|有码|无码|歐美|欧美|高清|字幕|單體|单体|HD|SUB))+$",
    re.I,
)

# Expanded list of well-known Western actresses (katakana for proxy /searchstar/)
WESTERN_STAR_KEYWORDS = [
    "メロディー", "エヴァ", "ラナ", "ライリー", "アンジェラ", "アベラ",
    "サーシャ", "ブランド", "リサ", "エミリー", "ミア", "スウィーティー",
    "アドリアナ", "ニコール", "マディソン", "アレクシス", "トリ", "レキシー",
    "ダニー", "エルサ", "パイパー", "ヴァレンティナ", "ジナ", "カーリー",
    "ギャビー", "ケンドラ", "チェリー", "ナタリー", "ジェシカ", "アシュリー",
    "クリスティ", "ティファニー", "ブリトニー", "サマンサ", "白人", "金髪", "外国",
]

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
    ("ミア・マルコヴァ", "Mia Malkova / 米婭馬爾科娃"),
    ("アドリアナ・チェチック", "Adriana Chechik / 阿德里亞娜"),
    ("ケンドラ・ラスト", "Kendra Lust / 肯德拉"),
    ("コリー・チェイス", "Cory Chase / 科里蔡斯"),
    ("シェリー・デヴィル", "Cherie DeVille / 雪莉"),
    ("ニコール・アニストン", "Nicole Aniston / 妮可安尼斯頓"),
    ("マディソン・アイヴィ", "Madison Ivy / 麥迪遜艾薇"),
    ("アレクシス・テキサス", "Alexis Texas / 亞歷克西斯"),
    ("トリ・ブラック", "Tori Black / 托麗布萊克"),
    ("ストーヤ", "Stoya / 斯托婭"),
    ("レキシー・ベル", "Lexi Belle / 萊克西貝爾"),
    ("ダニー・ダニエルズ", "Dani Daniels / 丹妮丹尼爾斯"),
    ("ジャニス・グリフィス", "Janice Griffith / 珍妮絲"),
    ("エルサ・ジーン", "Elsa Jean / 艾爾莎珍"),
    ("パイパー・ペリ", "Piper Perri / 派珀佩里"),
    ("ジーナ・ヴァレンティナ", "Gina Valentina / 吉娜"),
    ("ヴァレンティナ・ナッピ", "Valentina Nappi / 瓦倫蒂娜"),
    ("カーリー・グレイ", "Karlee Grey / 卡莉格雷"),
    ("ギャビー・カーター", "Gabbie Carter / 蓋比卡特"),
    ("オータム・フォールズ", "Autumn Falls / 奧特姆"),
    ("ルル・チュー", "Lulu Chu / 露露朱"),
    ("ジア・リッサ", "Jia Lissa / 嘉麗莎"),
    ("リヤ・シルバー", "Liya Silver / 莉亞西爾弗"),
    ("リトル・カプリス", "Little Caprice / 小卡普里斯"),
    ("ヴァナ・バルドー", "Vanna Bardot / 瓦娜"),
    ("ブレイク・ブロッサム", "Blake Blossom / 布萊克"),
    ("ヴァイオレット・マイヤーズ", "Violet Myers / 紫羅蘭"),
    ("サバンナ・ボンド", "Savannah Bond / 薩凡納"),
    ("レナ・ポール", "Lena Paul / 莉娜保羅"),
    ("ディリオン・ハーパー", "Dillion Harper / 迪莉翁"),
    ("オーガスト・エイムズ", "August Ames / 奧古斯特"),
    ("アヴァ・アダムズ", "Ava Addams / 艾娃亞當斯"),
    ("フェニックス・マリー", "Phoenix Marie / 菲尼克斯"),
    ("ジュリア・アン", "Julia Ann / 朱莉婭安"),
    ("サラ・ジェイ", "Sara Jay / 薩拉傑伊"),
    ("アニッサ・ケイト", "Anissa Kate / 安妮莎凱特"),
    ("アリーナ・ロペス", "Alina Lopez / 阿麗娜"),
    ("キラ・ノワール", "Kira Noir / 基拉諾爾"),
    ("スカイ・ブルー", "Skye Blue / 斯凱布魯"),
    ("ジャンナ・マイケルズ", "Gianna Michaels / 吉安娜"),
]

_HTML_CACHE: dict[str, str] = {}


def fetch_html(url: str, cookie: str = "", timeout: int = 12, use_cache: bool = True) -> str:
    if use_cache and url in _HTML_CACHE:
        return _HTML_CACHE[url]
    ctx = ssl.create_default_context()
    ctx.check_hostname = False
    ctx.verify_mode = ssl.CERT_NONE
    parsed = urllib.parse.urlparse(url)
    referer = f"{parsed.scheme}://{parsed.netloc}/"
    headers = {
        "User-Agent": (
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        ),
        "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
        "Accept-Language": "ja,zh-TW;q=0.9,zh-CN;q=0.8,en;q=0.7",
        "Referer": referer,
    }
    if cookie:
        headers["Cookie"] = cookie
    req = urllib.request.Request(url, headers=headers)
    for attempt in range(3):
        try:
            with urllib.request.urlopen(req, timeout=timeout, context=ctx) as resp:
                html = resp.read().decode("utf-8", errors="ignore")
            if use_cache and "error code: 1015" not in html.lower():
                _HTML_CACHE[url] = html
            return html
        except urllib.error.HTTPError as exc:
            if exc.code in (429, 503) and attempt < 2:
                time.sleep(2.5 * (attempt + 1))
                continue
            raise
    return ""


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
    if re.match(r"^FC2-PPV-\d{5,8}$", up):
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
    if u.startswith("//"):
        u = "https:" + u
    else:
        u = urllib.parse.urljoin(base_url, u)
    marker = "/img?u="
    idx = u.rfind(marker)
    if idx != -1:
        inner = u[idx + len(marker):].split("&", 1)[0]
        decoded = urllib.parse.unquote(inner)
        if decoded.startswith(("http://", "https://")):
            u = decoded
    if u.lower().endswith(".svg") or "no_image_profile" in u.lower():
        return ""
    return u if u.startswith(("http://", "https://")) else ""


def is_valid_portrait(url: str) -> bool:
    u = (url or "").lower()
    if not u.startswith(("http://", "https://")):
        return False
    bad_markers = (
        "/pics/thumb/", "/imgs/thumbs/", "/pics/cover/",
        "nowprinting", "noimage", "no_image_profile", ".svg",
    )
    return not any(m in u for m in bad_markers)


def extract_date(text: str) -> str:
    m = DATE_RE.search(text or "")
    if not m:
        return ""
    return f"{m.group(1)}-{int(m.group(2)):02d}-{int(m.group(3)):02d}"


def clean_actress_name(raw: str) -> str:
    collapsed = re.sub(r"\s+", " ", raw or "").strip()
    if not collapsed:
        return ""
    return ACTRESS_BADGE_RE.sub("", collapsed).strip()


def parse_javbus_movies(html: str, base_url: str, category: str, limit: int = 120) -> list[dict]:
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

        tag_text = " ".join(t.get_text(" ", strip=True) for t in el.select(".item-tag button, .btn, .tag"))
        cats = [c.strip() for c in category.split(",") if c.strip()]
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


def parse_fc2_official_ranking(html: str, base_url: str, category: str = "FC2,無碼") -> tuple[list[dict], list[dict]]:
    soup = BeautifulSoup(html, "html.parser")
    items: list[dict] = []
    creators: list[dict] = []
    seen_codes: set[str] = set()
    seen_creators: set[str] = set()

    for a in soup.select("a[href*='/article_search.php?id=']"):
        href = (a.get("href") or "").strip()
        m = re.search(r"id=(\d{5,8})", href)
        if not m:
            continue
        fid = m.group(1)
        code = f"FC2-PPV-{fid}"
        if code in seen_codes:
            continue

        card = a.find_parent(class_=re.compile(r"c-ranklist-110|item|card", re.I)) or a.parent
        img = card.select_one("img[src*='contents-thumbnail']") if card else None
        raw_cover = (img.get("src") or img.get("data-src") or "") if img else ""
        cover_url = unwrap_cover(raw_cover, base_url)

        title_el = card.select_one("h3 a, .title a") if card else None
        title = re.sub(r"\s+", " ", (title_el.get_text(" ", strip=True) if title_el else "") or a.get_text(" ", strip=True)).strip()
        if not title:
            continue

        seller_name = ""
        if card:
            own = card.select_one(".c-ranklist-110_own")
            if own:
                user_links = own.select("a[href*='/users/']")
                for ul in user_links:
                    nm = re.sub(r"\s+", " ", ul.get_text(" ", strip=True)).strip()
                    if nm:
                        seller_name = nm
                        u_href = urllib.parse.urljoin(base_url, (ul.get("href") or "").strip())
                        u_img = own.select_one("img")
                        u_avatar = unwrap_cover((u_img.get("src") or "") if u_img else "", base_url)
                        if seller_name not in seen_creators:
                            seen_creators.add(seller_name)
                            creators.append({
                                "name": seller_name,
                                "isAmateur": True,
                                "tags": "FC2,FC2賣家",
                                "sourceSite": u_href or f"{FC2_ORIGIN}/ranking/writer/",
                                "avatarUrl": u_avatar,
                                "notes": "FC2 官方榜單賣家 / 創作者",
                            })
                        break

        seen_codes.add(code)
        items.append({
            "rank": len(items) + 1,
            "code": code,
            "title": f"{title} {code}",
            "actressName": seller_name,
            "category": category,
            "coverUrl": cover_url,
            "detailUrl": urllib.parse.urljoin(base_url, href),
            "sourceSite": base_url,
        })
    return items, creators


def parse_fc2_official_writers(html: str, base_url: str, tags: str = "FC2,FC2賣家") -> list[dict]:
    soup = BeautifulSoup(html, "html.parser")
    seen: set[str] = set()
    writers: list[dict] = []
    for a in soup.select("a[href*='/users/']"):
        name = re.sub(r"\s+", " ", a.get_text(" ", strip=True)).strip()
        if not name or len(name) < 2 or len(name) > 40 or name in seen:
            continue
        href = urllib.parse.urljoin(base_url, (a.get("href") or "").strip())
        container = a.find_parent(class_=re.compile(r"c-ranklist|item|card", re.I)) or a.parent
        img = container.select_one("img") if container else None
        avatar = unwrap_cover((img.get("src") or img.get("data-src") or "") if img else "", base_url)
        seen.add(name)
        writers.append({
            "name": name,
            "isAmateur": True,
            "tags": tags,
            "sourceSite": href,
            "avatarUrl": avatar if is_valid_portrait(avatar) else "",
            "notes": "FC2 官方創作者榜",
        })
    return writers


def parse_sukebei_fc2(html: str, category: str = "FC2,無碼", limit: int = 120) -> list[dict]:
    soup = BeautifulSoup(html, "html.parser")
    seen: set[str] = set()
    items: list[dict] = []
    for row in soup.select("table.torrent-list tbody tr"):
        links = row.select("td:nth-of-type(2) a")
        title_a = links[-1] if links else None
        if not title_a:
            continue
        raw_title = re.sub(r"\s+", " ", title_a.get_text(" ", strip=True)).strip()
        m = FC2_STRICT_RE.search(raw_title)
        if not m:
            continue
        fid = m.group(1)
        code = f"FC2-PPV-{fid}"
        if code in seen:
            continue
        seen.add(code)

        date_td = row.select_one("td[data-timestamp]") or row.select_one("td:nth-of-type(5)")
        date_text = date_td.get_text(" ", strip=True) if date_td else ""
        rel_date = extract_date(date_text)
        href = urllib.parse.urljoin(SUKEBEI_ORIGIN, (title_a.get("href") or "").strip())

        clean_title = raw_title
        if rel_date and not extract_date(clean_title):
            clean_title = f"{clean_title} / {rel_date}"

        items.append({
            "rank": len(items) + 1,
            "code": code,
            "title": clean_title,
            "actressName": "",
            "category": category,
            "coverUrl": "",
            "detailUrl": f"{FC2_ORIGIN}/article_search.php?id={fid}" if not href else href,
            "sourceSite": SUKEBEI_ORIGIN,
        })
        if len(items) >= limit:
            break
    return items


def parse_javbus_stars(html: str, base_url: str, tags: str, limit: int = 100) -> list[dict]:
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
            "avatarUrl": avatar_url if is_valid_portrait(avatar_url) else "",
            "notes": f"來源：{tags}",
        })
        if len(actors) >= limit:
            break
    return actors


def parse_avleague_stars(html: str, base_url: str, tags: str, limit: int = 80) -> list[dict]:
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
            "avatarUrl": avatar if is_valid_portrait(avatar) else "",
            "notes": "AV-League 人氣女優榜",
        })
        if len(actors) >= limit:
            break
    return actors


def safe_crawl_movies(urls: list[str], category: str, cookie: str, limit: int = 100) -> list[dict]:
    merged: dict[str, dict] = {}
    for u in urls:
        if len(merged) >= limit:
            break
        try:
            html = fetch_html(u, cookie=cookie)
            parsed = parse_javbus_movies(html, u, category=category, limit=limit)
            for item in parsed:
                if item["code"] not in merged:
                    merged[item["code"]] = item
            time.sleep(0.15)
        except Exception as exc:
            print(f"[WARN] movies {category} {u} failed: {exc}")
    result = list(merged.values())[:limit]
    for idx, it in enumerate(result, start=1):
        it["rank"] = idx
    return result


def safe_crawl_stars(urls: list[str], tags: str, cookie: str, limit: int = 200) -> list[dict]:
    merged: dict[str, dict] = {}
    for u in urls:
        if len(merged) >= limit:
            break
        try:
            html = fetch_html(u, cookie=cookie)
            parsed = parse_avleague_stars(html, u, tags, limit) if "av-league.com" in u else parse_javbus_stars(html, u, tags, limit)
            for a in parsed:
                key = a["name"]
                if key not in merged:
                    merged[key] = a
                else:
                    old_tags = [t.strip() for t in str(merged[key].get("tags", "")).split(",") if t.strip()]
                    for nt in tags.split(","):
                        nt = nt.strip()
                        if nt and nt not in old_tags:
                            old_tags.append(nt)
                    merged[key]["tags"] = ",".join(old_tags)
                    if not merged[key].get("avatarUrl") and a.get("avatarUrl"):
                        merged[key]["avatarUrl"] = a["avatarUrl"]
            time.sleep(0.15)
        except Exception as exc:
            print(f"[WARN] stars {tags} {u} failed: {exc}")
    return list(merged.values())[:limit]


def kw_pages(keyword: str, pages: int = 4) -> list[str]:
    q = urllib.parse.quote(keyword)
    return [f"{PROXY_ORIGIN}/search/{q}"] + [f"{PROXY_ORIGIN}/search/{q}/{p}" for p in range(2, pages + 1)]


def crawl_fc2_items_and_creators(cookie: str) -> tuple[dict[str, list[dict]], list[dict]]:
    fc2_creators_map: dict[str, dict] = {}

    def record_creators(cs: list[dict]) -> None:
        for c in cs:
            nm = c.get("name", "").strip()
            if not nm:
                continue
            if nm not in fc2_creators_map:
                fc2_creators_map[nm] = c
            elif not fc2_creators_map[nm].get("avatarUrl") and c.get("avatarUrl"):
                fc2_creators_map[nm]["avatarUrl"] = c["avatarUrl"]

    official_by_period: dict[str, list[dict]] = {"日榜": [], "周榜": [], "月榜": []}
    for period, path in [
        ("日榜", "/ranking/article/daily"),
        ("周榜", "/ranking/article/weekly"),
        ("月榜", "/ranking/article/monthly"),
    ]:
        try:
            html = fetch_html(f"{FC2_ORIGIN}{path}", cookie=cookie, timeout=14)
            items, creators = parse_fc2_official_ranking(html, f"{FC2_ORIGIN}{path}")
            official_by_period[period] = items
            record_creators(creators)
            time.sleep(0.2)
        except Exception as exc:
            print(f"[WARN] fc2 official {period} failed: {exc}")

    # Also crawl realtime & yearly for extra real FC2 official covers
    extra_official: list[dict] = []
    for path in ["/ranking/article/realtime", "/ranking/article/yearly"]:
        try:
            html = fetch_html(f"{FC2_ORIGIN}{path}", cookie=cookie, timeout=14)
            items, creators = parse_fc2_official_ranking(html, f"{FC2_ORIGIN}{path}")
            extra_official.extend(items)
            record_creators(creators)
            time.sleep(0.2)
        except Exception as exc:
            print(f"[WARN] fc2 official {path} failed: {exc}")

    # Crawl official FC2 writer/creator rankings
    for path in ["/ranking/writer/", "/ranking/writer/monthly", "/ranking/writer/weekly", "/ranking/newface/"]:
        try:
            html = fetch_html(f"{FC2_ORIGIN}{path}", cookie=cookie, timeout=14)
            record_creators(parse_fc2_official_writers(html, f"{FC2_ORIGIN}{path}"))
            time.sleep(0.2)
        except Exception as exc:
            print(f"[WARN] fc2 writer {path} failed: {exc}")

    # Supplement with sukebei.nyaa.si FC2-PPV listings (distinct sort/pages per period)
    def fill_fc2(period_items: list[dict], extra_urls: list[str], limit: int = 100) -> list[dict]:
        merged: dict[str, dict] = {}
        for it in period_items + extra_official:
            if it["code"] not in merged:
                merged[it["code"]] = dict(it)
        for u in extra_urls:
            if len(merged) >= limit:
                break
            try:
                html = fetch_html(u, timeout=14)
                for it in parse_sukebei_fc2(html, category="FC2,無碼", limit=limit):
                    if it["code"] not in merged:
                        merged[it["code"]] = it
                time.sleep(0.2)
            except Exception as exc:
                print(f"[WARN] sukebei fc2 {u} failed: {exc}")
        out = list(merged.values())[:limit]
        for idx, it in enumerate(out, start=1):
            it["rank"] = idx
        return out

    fc2_boards = {
        "FC2|日榜": fill_fc2(
            official_by_period["日榜"],
            [f"{SUKEBEI_ORIGIN}/?f=0&c=2_2&q=FC2-PPV&s=id&o=desc&p={p}" for p in range(1, 5)],
            limit=100,
        ),
        "FC2|周榜": fill_fc2(
            official_by_period["周榜"],
            [f"{SUKEBEI_ORIGIN}/?f=0&c=2_2&q=FC2-PPV&s=seeders&o=desc&p={p}" for p in range(1, 5)],
            limit=100,
        ),
        "FC2|月榜": fill_fc2(
            official_by_period["月榜"],
            [f"{SUKEBEI_ORIGIN}/?f=0&c=2_2&q=FC2-PPV&s=downloads&o=desc&p={p}" for p in range(1, 5)],
            limit=100,
        ),
    }
    return fc2_boards, list(fc2_creators_map.values())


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
    TARGET_LIMIT = 100

    # 1. Crawl Rankings Boards: ALL 6 domains x 3 periods = 18 boards, 100 items each
    board_sources: list[tuple[str, list[str], str]] = [
        ("有碼|日榜", [f"{PROXY_ORIGIN}/page/{p}" for p in range(1, 6)], "有碼"),
        ("有碼|周榜", [f"{PROXY_ORIGIN}/page/{p}" for p in range(6, 11)], "有碼"),
        ("有碼|月榜", [f"{PROXY_ORIGIN}/page/{p}" for p in range(11, 16)], "有碼"),
        ("TOP250|日榜", kw_pages("BEST", 3) + kw_pages("1080p", 2) + [f"{PROXY_ORIGIN}/genre/sub"], "TOP250,字幕"),
        ("TOP250|周榜", kw_pages("合集", 3) + kw_pages("4K", 3), "TOP250,精選"),
        ("TOP250|月榜", kw_pages("8時間", 2) + kw_pages("ベスト", 3) + kw_pages("4時間", 2), "TOP250,合集"),
        ("看熱播|日榜", kw_pages("字幕", 4) + [f"{PROXY_ORIGIN}/genre/sub/{p}" for p in range(2, 5)], "熱播,字幕"),
        ("看熱播|周榜", kw_pages("新人", 3) + kw_pages("巨乳", 3), "熱播,人氣"),
        ("看熱播|月榜", kw_pages("人妻", 3) + kw_pages("素人", 3), "熱播,熱門"),
        ("無碼|日榜", [f"{PROXY_ORIGIN}/uncensored/page/{p}" for p in range(1, 6)], "無碼"),
        ("無碼|周榜", [f"{PROXY_ORIGIN}/uncensored/page/{p}" for p in range(6, 11)], "無碼"),
        ("無碼|月榜", [f"{PROXY_ORIGIN}/uncensored/page/{p}" for p in range(11, 16)], "無碼"),
        ("歐美|日榜", kw_pages("白人", 3) + kw_pages("金髪", 2) + kw_pages("外国", 2), "歐美"),
        ("歐美|周榜", kw_pages("欧米", 3) + kw_pages("ハーフ", 2) + kw_pages("アメリカ", 2), "歐美"),
        ("歐美|月榜", kw_pages("ロシア", 2) + kw_pages("ヨーロッパ", 2) + kw_pages("洋物", 2) + kw_pages("外人", 2) + kw_pages("Melody", 1), "歐美"),
    ]

    boards: dict[str, list[dict]] = {}
    for key, urls, cat in board_sources:
        items = safe_crawl_movies(urls, category=cat, cookie=cookie, limit=TARGET_LIMIT)
        boards[key] = items if items else prev_boards.get(key, [])
        print(f"[INFO] board {key}: {len(boards[key])} items")

    # FC2 official rankings + sukebei FC2-PPV + real FC2 creators
    fc2_boards, fc2_creators = crawl_fc2_items_and_creators(cookie)
    for k, v in fc2_boards.items():
        boards[k] = v if v else prev_boards.get(k, [])
        print(f"[INFO] board {k}: {len(boards[k])} items")

    # 2. Crawl Categories: ALL 9 categories, 100+ items each
    category_sources: list[tuple[str, list[str], str]] = [
        ("動漫", kw_pages("COS", 3) + kw_pages("VR", 3) + kw_pages("アニメ", 2), "動漫"),
        ("字幕", [f"{PROXY_ORIGIN}/genre/sub/{p}" for p in range(1, 5)] + kw_pages("字幕", 3), "有碼,字幕"),
        ("巨乳", kw_pages("巨乳", 5), "有碼,巨乳"),
        ("人妻", kw_pages("人妻", 5), "有碼,人妻"),
        ("素人", kw_pages("素人", 5), "有碼,素人"),
    ]

    categories: dict[str, list[dict]] = {
        "有碼": boards.get("有碼|日榜", [])[:TARGET_LIMIT],
        "無碼": boards.get("無碼|日榜", [])[:TARGET_LIMIT],
        "歐美": boards.get("歐美|日榜", [])[:TARGET_LIMIT],
        "FC2": boards.get("FC2|日榜", [])[:TARGET_LIMIT],
    }
    for cat_key, urls, tag in category_sources:
        items = safe_crawl_movies(urls, category=tag, cookie=cookie, limit=TARGET_LIMIT)
        categories[cat_key] = items if items else prev_cats.get(cat_key, [])
    for k, v in categories.items():
        print(f"[INFO] category {k}: {len(v)} items")

    # 3. Crawl Actresses (NO male actors; expand Western & add real FC2 creators)
    actor_map: dict[str, dict] = {}

    def merge_actors(actor_list: list[dict]) -> None:
        for a in actor_list:
            tags_str = str(a.get("tags") or "")
            # Drop male actors as requested by user
            if "男優" in tags_str or "有碼(男)" in tags_str:
                continue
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
                for nt in tags_str.split(","):
                    nt = nt.strip()
                    if nt and nt not in old_tags:
                        old_tags.append(nt)
                actor_map[name]["tags"] = ",".join(old_tags)
                if not actor_map[name].get("avatarUrl") and avatar:
                    actor_map[name]["avatarUrl"] = avatar
                if not actor_map[name].get("sourceSite") and a.get("sourceSite"):
                    actor_map[name]["sourceSite"] = a["sourceSite"]

    # Censored & Recommended actresses: pages 1..8 + AV-League pages 1..2
    censored_urls = (
        [f"{PROXY_ORIGIN}/actresses"]
        + [f"{PROXY_ORIGIN}/actresses/{p}" for p in range(2, 9)]
        + [
            "https://www.av-league.com/zh-hant/actress-list/ctag/10_all_default_1.html",
            "https://www.av-league.com/zh-hant/actress-list/ctag/10_all_default_2.html",
        ]
    )
    merge_actors(safe_crawl_stars(censored_urls, tags="推薦,有碼(女)", cookie=cookie, limit=240))

    # Uncensored actresses: pages 1..5
    uncensored_urls = [f"{PROXY_ORIGIN}/uncensored/actresses"] + [f"{PROXY_ORIGIN}/uncensored/actresses/{p}" for p in range(2, 6)]
    merge_actors(safe_crawl_stars(uncensored_urls, tags="無碼", cookie=cookie, limit=150))

    # Western actresses: broad katakana /searchstar/ crawl + curated list
    western_urls = [f"{PROXY_ORIGIN}/searchstar/{urllib.parse.quote(kw)}" for kw in WESTERN_STAR_KEYWORDS]
    merge_actors(safe_crawl_stars(western_urls, tags="歐美,歐美(女)", cookie=cookie, limit=200))

    for jp_name, note in CURATED_WESTERN_ACTRESSES:
        en_first = note.split("/")[0].strip()
        if any(en_first.lower() in k.lower() or jp_name in k for k in actor_map):
            continue
        merge_actors([{
            "name": en_first,
            "isAmateur": False,
            "tags": "歐美,歐美(女)",
            "sourceSite": f"{PROXY_ORIGIN}/search/{urllib.parse.quote(en_first.split()[0])}",
            "avatarUrl": "",
            "notes": f"{jp_name} / {note}",
        }])

    # Real FC2 creators/sellers (ONLY tagged FC2, never mixing mainstream censored actresses!)
    merge_actors(fc2_creators)

    # Preserve non-male previous actresses so we don't lose valid portraits
    merge_actors(prev_actors)

    actresses = list(actor_map.values())
    for idx, a in enumerate(actresses, start=1):
        a["id"] = idx
    western_cnt = sum(1 for a in actresses if "歐美" in str(a.get("tags", "")))
    fc2_cnt = sum(1 for a in actresses if "FC2" in str(a.get("tags", "")))
    print(f"[INFO] actresses total={len(actresses)}, portrait={sum(1 for a in actresses if a.get('avatarUrl'))}, western={western_cnt}, fc2={fc2_cnt}")

    # 4. Keep/harvest studios, series, directors
    prev_studios = existing.get("studios", []) if isinstance(existing.get("studios"), list) else []
    prev_series = existing.get("series", []) if isinstance(existing.get("series"), list) else []
    prev_directors = existing.get("directors", []) if isinstance(existing.get("directors"), list) else []

    studios_map = {str(x.get("name", "")).strip(): dict(x) for x in prev_studios if isinstance(x, dict) and x.get("name")}
    series_map = {str(x.get("name", "")).strip(): dict(x) for x in prev_series if isinstance(x, dict) and x.get("name")}
    directors_map = {str(x.get("name", "")).strip(): dict(x) for x in prev_directors if isinstance(x, dict) and x.get("name")}

    sample_movies = boards.get("有碼|日榜", [])[:12] + boards.get("無碼|日榜", [])[:6]
    seen_detail: set[str] = set()
    for mv in sample_movies:
        d_url = (mv.get("detailUrl") or "").strip()
        if not d_url or d_url in seen_detail:
            continue
        seen_detail.add(d_url)
        try:
            d_html = fetch_html(d_url, cookie=cookie, timeout=10)
            if "error code: 1015" in d_html.lower():
                break
            dsoup = BeautifulSoup(d_html, "html.parser")
            for a in dsoup.select("a[href*='/studio/']"):
                name = re.sub(r"\s+", " ", a.get_text(" ", strip=True)).strip()
                href = urllib.parse.urljoin(d_url, (a.get("href") or "").strip())
                if name and href and name not in studios_map:
                    studios_map[name] = {"id": href.rstrip("/").split("/")[-1], "name": name, "url": href, "type": "片商", "note": f"代表作：{mv.get('code', '')}"}
            for a in dsoup.select("a[href*='/series/']"):
                name = re.sub(r"\s+", " ", a.get_text(" ", strip=True)).strip()
                href = urllib.parse.urljoin(d_url, (a.get("href") or "").strip())
                if name and href and name not in series_map:
                    series_map[name] = {"id": href.rstrip("/").split("/")[-1], "name": name, "url": href, "type": "系列", "note": f"代表作：{mv.get('code', '')}"}
            for a in dsoup.select("a[href*='/director/']"):
                name = re.sub(r"\s+", " ", a.get_text(" ", strip=True)).strip()
                href = urllib.parse.urljoin(d_url, (a.get("href") or "").strip())
                if name and href and name not in directors_map:
                    directors_map[name] = {"id": href.rstrip("/").split("/")[-1], "name": name, "url": href, "type": "導演", "note": f"代表作：{mv.get('code', '')}"}
            time.sleep(0.15)
        except Exception as exc:
            print(f"[WARN] detail meta {d_url} failed: {exc}")

    studios = list(studios_map.values())[:60]
    series = list(series_map.values())[:60]
    directors = list(directors_map.values())[:60]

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
