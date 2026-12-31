#!/usr/bin/env python3
"""Aggregate AV news articles from the 5 configured info sites into docs/news.json."""
from __future__ import annotations

import html as html_lib
import json
import re
import ssl
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from datetime import datetime, timezone
from pathlib import Path

from bs4 import BeautifulSoup

OUT_PATH = Path("docs/news.json")

SOURCES = [
    {
        "id": "avno1tw",
        "name": "AVNo1台灣",
        "homeUrl": "https://avno1tw.com/",
        "wpApiUrls": ["https://avno1tw.com/wp-json/wp/v2/posts?per_page=15&_embed"],
        "rssUrls": ["https://avno1tw.com/feed/"],
        "htmlUrls": ["https://avno1tw.com/"],
    },
    {
        "id": "playno1",
        "name": "PlayNo1",
        "homeUrl": "http://www.playno1.com/portal.php?mod=list&catid=3",
        "wpApiUrls": [],
        "rssUrls": [
            "http://www.playno1.com/portal.php?mod=rss&catid=3",
            "https://www.playno1.com/portal.php?mod=rss&catid=3",
        ],
        "htmlUrls": [
            "http://www.playno1.com/portal.php?mod=list&catid=3",
            "https://www.playno1.com/portal.php?mod=list&catid=3",
            "http://www.playno1.com/",
        ],
        "cookie": "playno1_age=1; isadult=1; over18=1; playno1=1; playno1_enter=1; r18=1",
    },
    {
        "id": "clickme",
        "name": "ClickMe R18",
        "homeUrl": "https://r18.clickme.net/",
        "wpApiUrls": [],
        "rssUrls": [
            "https://r18.clickme.net/rss",
            "https://r18.clickme.net/c/r18/rss",
            "https://clickme.net/c/r18/rss",
        ],
        "htmlUrls": [
            "https://r18.clickme.net/",
            "https://r18.clickme.net/c/r18",
            "https://r18.clickme.net/c/av",
            "https://clickme.net/c/r18",
            "https://clickme.net/r18",
        ],
        "cookie": "r18=1; over18=1; age_verified=1; is_r18=1",
    },
    {
        "id": "idolblog",
        "name": "Idol-Blog",
        "homeUrl": "https://m.idol-blog.com/category/av-actress",
        "wpCategorySlug": "av-actress",
        "wpApiBase": "https://m.idol-blog.com/wp-json/wp/v2",
        "wpApiUrls": ["https://m.idol-blog.com/wp-json/wp/v2/posts?per_page=15&_embed"],
        "rssUrls": [
            "https://m.idol-blog.com/category/av-actress/feed/",
            "https://m.idol-blog.com/feed/",
        ],
        "htmlUrls": ["https://m.idol-blog.com/category/av-actress"],
    },
    {
        "id": "avshuju",
        "name": "AV数据",
        "homeUrl": "https://avshuju.com/",
        "wpApiUrls": ["https://avshuju.com/wp-json/wp/v2/posts?per_page=15&_embed"],
        "rssUrls": ["https://avshuju.com/feed/"],
        "htmlUrls": ["https://avshuju.com/"],
    },
]

CODE_RE = re.compile(r"\b([A-Z]{2,6}-\d{2,5})\b", re.I)
DATE_RE = re.compile(r"\b((?:19|20)\d{2})[-/.年](0?[1-9]|1[0-2])[-/.月](0?[1-9]|[12]\d|3[01])")
RFC822_RE = re.compile(r"(\d{1,2})\s+([A-Za-z]{3})\s+((?:19|20)\d{2})")
CHARSET_RE = re.compile(r"charset\s*=\s*[\"']?([A-Za-z0-9_\-]+)", re.I)

NOISE_PREFIXES = {
    "XS", "SM", "MD", "LG", "XL", "COL", "ROW", "BTN", "NAV", "TAB", "BOX",
    "IMG", "SVG", "PNG", "JPG", "GIF", "CSS", "UTF", "ISO", "SHA", "RGB",
    "HSL", "URL", "URI", "API", "APP", "WEB", "NET", "COM", "ORG", "HTTP",
    "HTML", "FONT", "LINE", "TEXT", "FLEX", "GRID", "AUTO", "NONE", "LEFT",
    "SIZE", "BASE", "ICON", "MENU", "ITEM", "LIST", "PAGE", "CARD", "FORM",
    "ARIA", "DATA", "META", "HEAD", "BODY", "MAIN", "FOOT", "WRAP", "WP",
}

MONTHS = {
    "jan": "01", "feb": "02", "mar": "03", "apr": "04",
    "may": "05", "jun": "06", "jul": "07", "aug": "08",
    "sep": "09", "oct": "10", "nov": "11", "dec": "12",
}


def fetch_text(url: str, timeout: int = 15, cookie: str = "", desktop_ua: bool = False) -> str:
    ctx = ssl.create_default_context()
    ctx.check_hostname = False
    ctx.verify_mode = ssl.CERT_NONE
    ua = (
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
        "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        if desktop_ua
        else "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 "
        "(KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    )
    parsed = urllib.parse.urlparse(url)
    referer = f"{parsed.scheme}://{parsed.netloc}/"
    headers = {
        "User-Agent": ua,
        "Accept": "application/json,application/rss+xml,application/xml,text/html,*/*;q=0.8",
        "Accept-Language": "zh-TW,zh-CN;q=0.9,ja;q=0.8,en;q=0.7",
        "Referer": referer,
    }
    if cookie:
        headers["Cookie"] = cookie
    req = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(req, timeout=timeout, context=ctx) as resp:
        raw = resp.read()
        ct = resp.headers.get("Content-Type", "")
    m = CHARSET_RE.search(ct) or CHARSET_RE.search(raw[:2048].decode("latin1", errors="ignore"))
    enc = m.group(1) if m else "utf-8"
    try:
        return raw.decode(enc, errors="replace")
    except LookupError:
        return raw.decode("utf-8", errors="replace")


def clean_text(raw: str) -> str:
    if not raw:
        return ""
    txt = BeautifulSoup(html_lib.unescape(raw), "html.parser").get_text(" ", strip=True)
    return re.sub(r"\s+", " ", txt).strip()


def normalize_date(raw: str) -> str:
    if not raw:
        return ""
    m = DATE_RE.search(raw)
    if m:
        return f"{m.group(1)}-{int(m.group(2)):02d}-{int(m.group(3)):02d}"
    m2 = RFC822_RE.search(raw)
    if m2 and m2.group(2).lower() in MONTHS:
        return f"{m2.group(3)}-{MONTHS[m2.group(2).lower()]}-{int(m2.group(1)):02d}"
    return ""


def extract_codes(text: str) -> list[str]:
    seen: list[str] = []
    for m in CODE_RE.finditer(text.upper()):
        code = m.group(1)
        prefix = code.split("-", 1)[0]
        if prefix in NOISE_PREFIXES:
            continue
        if code not in seen:
            seen.append(code)
        if len(seen) >= 8:
            break
    return seen


def is_valid_image(url: str) -> bool:
    u = (url or "").strip()
    if not u.startswith(("http://", "https://")):
        return False
    low = u.lower()
    bad = (".svg", ".ico", "gravatar", "avatar", "emoji", "logo", "smiley", "loading", "pixel", "blank.gif", "spacer")
    return not any(b in low for b in bad)


def first_image_from_soup(node, base_url: str) -> str:
    for img in node.select("img"):
        for attr in ("data-src", "data-original", "data-lazy-src", "data-actualsrc", "file", "src"):
            val = (img.get(attr) or "").strip()
            if not val:
                continue
            full = urllib.parse.urljoin(base_url, val)
            if is_valid_image(full):
                return full
    return ""


def is_article_url(url: str, source: dict) -> bool:
    if not url.startswith(("http://", "https://")):
        return False
    low = url.lower()
    home = source["homeUrl"].lower().rstrip("/")
    if low.rstrip("/") == home:
        return False
    skip = ("#", "javascript:", "/tag/", "/page/", "/author/", "/wp-login", "mod=list", "member.php", "search.php")
    if any(s in low for s in skip):
        return False
    src_host = urllib.parse.urlparse(source["homeUrl"]).netloc.lower().removeprefix("www.").removeprefix("m.")
    lnk_host = urllib.parse.urlparse(url).netloc.lower().removeprefix("www.").removeprefix("m.")
    # Allow clickme.net <-> r18.clickme.net
    base_domain = ".".join(src_host.split(".")[-2:])
    if base_domain and not (lnk_host == base_domain or lnk_host.endswith("." + base_domain)):
        return False
    if source["id"] == "playno1":
        return any(k in low for k in ("article-", "mod=view", "thread-", "viewthread"))
    if source["id"] == "clickme":
        return any(k in low for k in ("/r/", "/c/", "/article")) or bool(re.search(r"/\d{4,}", low))
    path = urllib.parse.urlparse(url).path.strip("/")
    return bool(path) and not path.startswith("category/")


def extract_wp_cover(item: dict, content_raw: str, link: str) -> str:
    # 1. _embedded featuredmedia
    embedded = item.get("_embedded") or {}
    media = embedded.get("wp:featuredmedia") or []
    if isinstance(media, list) and media and isinstance(media[0], dict):
        u = str(media[0].get("source_url") or "").strip()
        if is_valid_image(u):
            return u
    # 2. jetpack / yoast / common theme fields
    for k in ("jetpack_featured_media_url", "featured_image_url", "fimg_url"):
        u = str(item.get(k) or "").strip()
        if is_valid_image(u):
            return u
    yoast = item.get("yoast_head_json") or {}
    og_imgs = yoast.get("og_image") or []
    if isinstance(og_imgs, list) and og_imgs and isinstance(og_imgs[0], dict):
        u = str(og_imgs[0].get("url") or "").strip()
        if is_valid_image(u):
            return u
    # 3. First <img> in rendered HTML content
    if content_raw:
        return first_image_from_soup(BeautifulSoup(content_raw, "html.parser"), link)
    return ""


def parse_wp_api(raw: str, source: dict) -> list[dict]:
    data = json.loads(raw)
    if not isinstance(data, list):
        return []
    out = []
    for item in data[:15]:
        if not isinstance(item, dict):
            continue
        link = str(item.get("link") or "").strip()
        title = clean_text((item.get("title") or {}).get("rendered", ""))
        if not title or not link.startswith("http"):
            continue
        excerpt_raw = (item.get("excerpt") or {}).get("rendered", "")
        content_raw = (item.get("content") or {}).get("rendered", "")
        summary = clean_text(excerpt_raw or content_raw)[:180]
        cover = extract_wp_cover(item, content_raw, link)
        date = normalize_date(str(item.get("date") or ""))
        out.append({
            "id": f"{source['id']}_{item.get('id', abs(hash(link)))}",
            "sourceId": source["id"],
            "sourceName": source["name"],
            "title": title,
            "summary": summary,
            "url": link,
            "coverUrl": cover,
            "publishedAt": date,
            "codes": extract_codes(f"{title} {summary}"),
        })
    return out


def parse_rss(raw: str, source: dict) -> list[dict]:
    root = ET.fromstring(raw.strip())
    out = []
    seen = set()
    items = root.findall(".//item") or root.findall(".//{http://www.w3.org/2005/Atom}entry")
    for el in items:
        def child_text(*names: str) -> str:
            for child in el:
                tag = child.tag.split("}")[-1].lower()
                if tag in names:
                    if tag == "link" and child.attrib.get("href"):
                        return child.attrib["href"]
                    if child.text:
                        return child.text
            return ""

        title = clean_text(child_text("title"))
        link = child_text("link").strip()
        if len(title) < 4 or not link.startswith("http") or link in seen:
            continue
        seen.add(link)
        desc_raw = child_text("encoded", "description", "summary", "content")
        summary = clean_text(desc_raw)[:180]
        cover = ""
        for child in el:
            tag = child.tag.split("}")[-1].lower()
            if tag in ("thumbnail", "content", "enclosure"):
                u = child.attrib.get("url", "").strip()
                if is_valid_image(u):
                    cover = u
                    break
        if not cover and desc_raw:
            cover = first_image_from_soup(BeautifulSoup(desc_raw, "html.parser"), link)
        date = normalize_date(child_text("pubdate", "published", "updated", "date"))
        out.append({
            "id": f"{source['id']}_{abs(hash(link)) % 10**10}",
            "sourceId": source["id"],
            "sourceName": source["name"],
            "title": title,
            "summary": summary,
            "url": link,
            "coverUrl": cover,
            "publishedAt": date,
            "codes": extract_codes(f"{title} {summary}"),
        })
        if len(out) >= 20:
            break
    return out


def parse_html(raw: str, base_url: str, source: dict) -> list[dict]:
    soup = BeautifulSoup(raw, "html.parser")
    if source["id"] == "playno1":
        selectors = [
            ".fire_float",
            ".fire_all",
            ".xld dl",
            ".bm_c .bbda",
            "dl.bbda",
            ".portal_list li",
            "article",
        ]
    elif source["id"] == "clickme":
        selectors = ["article", ".article-item", ".list-item", ".post-item", ".card", "div.item", "li.item"]
    else:
        selectors = ["article", ".post", ".entry", ".article-item", ".post-item", ".list-item", ".news-item"]

    containers = []
    for sel in selectors:
        found = soup.select(sel)
        if len(found) >= 2:
            containers = found
            break

    out = []
    seen = set()
    for box in containers:
        anchor = box.select_one(
            "h3 a[href], h2 a[href], dt.xs2 a[href], .entry-title a[href], "
            ".post-title a[href], .title a[href], a[href*='article-'], a[href*='mod=view'], a[href]"
        )
        if not anchor:
            continue
        href = urllib.parse.urljoin(base_url, (anchor.get("href") or "").strip())
        if not is_article_url(href, source) or href in seen:
            continue
        seen.add(href)

        title = clean_text(anchor.get("title") or anchor.get_text(" ", strip=True))
        if len(title) < 4:
            continue
        sum_el = box.select_one("dd.xs2, .fire_p, .entry-summary, .excerpt, .summary, .desc, p")
        summary = clean_text(sum_el.get_text(" ", strip=True))[:180] if sum_el else ""
        if summary == title:
            summary = ""
        cover = first_image_from_soup(box, base_url)
        time_el = box.select_one("time")
        date_src = " ".join(filter(None, [
            (time_el.get("datetime") if time_el else ""),
            box.get_text(" ", strip=True),
        ]))
        date = normalize_date(date_src)
        out.append({
            "id": f"{source['id']}_{abs(hash(href)) % 10**10}",
            "sourceId": source["id"],
            "sourceName": source["name"],
            "title": title,
            "summary": summary,
            "url": href,
            "coverUrl": cover,
            "publishedAt": date,
            "codes": extract_codes(f"{title} {summary}"),
        })
        if len(out) >= 20:
            break

    if not out:
        for a in soup.select("a[href]"):
            href = urllib.parse.urljoin(base_url, (a.get("href") or "").strip())
            if not is_article_url(href, source) or href in seen:
                continue
            title = clean_text(a.get("title") or a.get_text(" ", strip=True))
            if len(title) < 6 or len(title) > 140:
                continue
            seen.add(href)
            parent = a.parent
            cover = first_image_from_soup(a, base_url) or (first_image_from_soup(parent, base_url) if parent else "")
            date = normalize_date(parent.get_text(" ", strip=True) if parent else "")
            out.append({
                "id": f"{source['id']}_{abs(hash(href)) % 10**10}",
                "sourceId": source["id"],
                "sourceName": source["name"],
                "title": title,
                "summary": "",
                "url": href,
                "coverUrl": cover,
                "publishedAt": date,
                "codes": extract_codes(title),
            })
            if len(out) >= 15:
                break
    return out


def fetch_source(source: dict) -> tuple[list[dict], str]:
    cookie = source.get("cookie", "")

    # 0. Category-filtered WordPress REST API if wpCategorySlug is specified
    if source.get("wpCategorySlug") and source.get("wpApiBase"):
        try:
            cat_url = f"{source['wpApiBase']}/categories?slug={urllib.parse.quote(source['wpCategorySlug'])}"
            cats = json.loads(fetch_text(cat_url))
            if isinstance(cats, list) and cats and isinstance(cats[0], dict) and cats[0].get("id"):
                cat_id = cats[0]["id"]
                posts_url = f"{source['wpApiBase']}/posts?categories={cat_id}&per_page=15&_embed"
                items = parse_wp_api(fetch_text(posts_url), source)
                if items:
                    return items, f"wp-cat-api ({len(items)})"
        except Exception as exc:
            print(f"[WARN] {source['id']} wp-cat-api failed: {exc}")

    # 1. Standard WP REST API
    for u in source.get("wpApiUrls", []):
        try:
            raw = fetch_text(u, cookie=cookie)
            items = parse_wp_api(raw, source)
            if items:
                return items, f"wp-api ({len(items)})"
        except Exception as exc:
            print(f"[WARN] {source['id']} wp-api {u} failed: {exc}")

    # 2. RSS / Atom feeds
    for u in source.get("rssUrls", []):
        try:
            raw = fetch_text(u, cookie=cookie, desktop_ua=True)
            if "<rss" in raw.lower() or "<feed" in raw.lower() or "<item" in raw.lower():
                items = parse_rss(raw, source)
                if items:
                    return items, f"rss ({len(items)})"
        except Exception as exc:
            print(f"[WARN] {source['id']} rss {u} failed: {exc}")

    # 3. HTML pages (try desktop UA for forums/portals)
    for u in source.get("htmlUrls", []):
        try:
            raw = fetch_text(u, cookie=cookie, desktop_ua=True)
            items = parse_html(raw, u, source)
            if items:
                return items, f"html ({len(items)})"
            soup = BeautifulSoup(raw, "html.parser")
            page_title = soup.title.get_text(strip=True) if soup.title else ""
            sample_links = [a.get("href") for a in soup.select("a[href]")[:8]]
            print(f"[DIAG] {source['id']} {u} returned 0 items; len={len(raw)}, title={page_title!r}, sample_links={sample_links}")
        except Exception as exc:
            print(f"[WARN] {source['id']} html {u} failed: {exc}")

    return [], "failed"


def main() -> None:
    existing_by_source: dict[str, list[dict]] = {}
    if OUT_PATH.exists():
        try:
            prev = json.loads(OUT_PATH.read_text(encoding="utf-8"))
            for art in prev.get("articles", []):
                sid = art.get("sourceId", "")
                if sid:
                    existing_by_source.setdefault(sid, []).append(art)
        except Exception:
            pass

    all_articles: list[dict] = []
    source_status: dict[str, str] = {}

    for src in SOURCES:
        items, note = fetch_source(src)
        if items:
            all_articles.extend(items)
            source_status[src["id"]] = note
        elif existing_by_source.get(src["id"]):
            kept = existing_by_source[src["id"]][:15]
            all_articles.extend(kept)
            source_status[src["id"]] = f"cached ({len(kept)})"
        else:
            source_status[src["id"]] = "empty"
        print(f"[INFO] {src['name']} ({src['id']}): {source_status[src['id']]}")

    payload = {
        "updatedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "sourceStatus": source_status,
        "total": len(all_articles),
        "articles": all_articles,
    }
    OUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OUT_PATH.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"Wrote {OUT_PATH} with {len(all_articles)} total articles")


if __name__ == "__main__":
    main()
