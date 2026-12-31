import argparse
import json
import urllib.parse
from collections import Counter
from datetime import datetime, timezone
from pathlib import Path

STATS_PATH = Path("docs/stats.json")
SEED_CANDIDATES = [
    Path("scripts/seed_stats.json"),
    Path("docs/stats_seed.json"),
]
PROXY_ORIGIN = "https://av.xuchen520.vip"


def normalize_cover_url(raw: str) -> str:
    url = str(raw or "").strip()
    if not url:
        return ""
    marker = "/img?u="
    idx = url.rfind(marker)
    if idx != -1:
        inner = url[idx + len(marker) :].split("&", 1)[0]
        decoded = urllib.parse.unquote(inner)
        if decoded.startswith(("http://", "https://")):
            url = decoded
    if url.startswith(("http://", "https://")):
        return f"{PROXY_ORIGIN}/img?u={urllib.parse.quote(url, safe='')}"
    return url


def load_json_safe(path: Path) -> dict | None:
    if not path.exists():
        return None
    try:
        obj = json.loads(path.read_text(encoding="utf-8"))
        return obj if isinstance(obj, dict) else None
    except Exception:
        return None


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--force", action="store_true", help="即使为空也强制写入")
    args = parser.parse_args()

    data = load_json_safe(STATS_PATH) or {"actresses": [], "codes": []}
    actresses = data.get("actresses") if isinstance(data.get("actresses"), list) else []
    codes = data.get("codes") if isinstance(data.get("codes"), list) else []

    # 若当前为空，尝试从种子文件恢复，避免把线上 stats.json 刷成 0 条
    if not actresses and not codes:
        for seed_path in SEED_CANDIDATES:
            seed = load_json_safe(seed_path)
            if seed:
                s_act = seed.get("actresses") if isinstance(seed.get("actresses"), list) else []
                s_cod = seed.get("codes") if isinstance(seed.get("codes"), list) else []
                if s_act or s_cod:
                    actresses = s_act
                    codes = s_cod
                    break

    if not actresses and not codes and not args.force:
        print("docs/stats.json 与种子均为空，跳过覆盖以保护现有数据。")
        return

    for a in actresses:
        if isinstance(a, dict):
            raw_avatar = a.get("avatarUrl") or a.get("avatar") or ""
            if raw_avatar:
                a["avatarUrl"] = normalize_cover_url(raw_avatar)

    for c in codes:
        if isinstance(c, dict):
            raw_cover = c.get("coverUrl") or c.get("cover") or ""
            if raw_cover:
                c["coverUrl"] = normalize_cover_url(raw_cover)

    actress_tags = Counter()
    for a in actresses:
        if not isinstance(a, dict):
            continue
        for t in str(a.get("tags", "")).split(","):
            t = t.strip()
            if t:
                actress_tags[t] += 1

    code_tags = Counter()
    for c in codes:
        if not isinstance(c, dict):
            continue
        for t in str(c.get("category", "")).split(","):
            t = t.strip()
            if t:
                code_tags[t] += 1

    payload = {
        "updatedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "actressTotal": len(actresses),
        "amateurTotal": sum(1 for a in actresses if isinstance(a, dict) and a.get("isAmateur")),
        "codeTotal": len(codes),
        "actressTagCounts": dict(actress_tags.most_common()),
        "codeTagCounts": dict(code_tags.most_common()),
        "actresses": actresses,
        "codes": codes,
    }

    STATS_PATH.parent.mkdir(parents=True, exist_ok=True)
    STATS_PATH.write_text(
        json.dumps(payload, ensure_ascii=False, indent=2),
        encoding="utf-8",
    )
    print(f"已更新 {STATS_PATH}: actresses={len(actresses)}, codes={len(codes)}")


if __name__ == "__main__":
    main()
