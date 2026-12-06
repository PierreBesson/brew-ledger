#!/usr/bin/env python3
"""
Scrape coffees currently listed on https://www.substancecafe.com/boutique/
and update app/src/main/assets/substance_coffees.json while preserving and
auditing multilingual (EN / FR / ZH) translations.

Usage:
    python3 scripts/update_substance_coffees.py
    python3 scripts/update_substance_coffees.py --check-translations
"""

from __future__ import annotations

import argparse
import html
import json
import re
import sys
import urllib.parse
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

BOUTIQUE_URL = "https://www.substancecafe.com/boutique/"
STORE_API_URL = "https://www.substancecafe.com/wp-json/wc/store/v1/products"
USER_AGENT = "Mozilla/5.0 (compatible; BrewLogUpdater/2.0)"
OUTPUT_PATH = Path(__file__).resolve().parent.parent / "app" / "src" / "main" / "assets" / "substance_coffees.json"

SUPPORTED_LOCALES = ("fr", "zh")


def fetch_text(url: str) -> str:
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=20) as resp:
        return resp.read().decode("utf-8", errors="replace")


def strip_html(raw: str) -> str:
    text = re.sub(r"<br\s*/?>", "\n", raw, flags=re.IGNORECASE)
    text = re.sub(r"</(p|li|div|h\d)>", "\n", text, flags=re.IGNORECASE)
    text = re.sub(r"<[^>]+>", "", text)
    text = html.unescape(text).replace("\xa0", " ")
    lines = [re.sub(r"\s+", " ", line).strip() for line in text.splitlines()]
    return "\n".join(line for line in lines if line)


def extract_boutique_slugs(boutique_html: str) -> list[str]:
    pattern = re.compile(
        r'href="https://www\.substancecafe\.com/product/([^/"?]+)/?"[^>]*class="[^"]*woocommerce-LoopProduct-link',
        re.IGNORECASE,
    )
    slugs = pattern.findall(boutique_html)
    if not slugs:
        fallback = re.compile(
            r'class="[^"]*woocommerce-LoopProduct-link[^"]*"[^>]*href="https://www\.substancecafe\.com/product/([^/"?]+)/?"',
            re.IGNORECASE,
        )
        slugs = fallback.findall(boutique_html)
    seen: set[str] = set()
    ordered: list[str] = []
    for slug in slugs:
        if slug not in seen:
            seen.add(slug)
            ordered.append(slug)
    return ordered


def extract_field(lines: list[str], prefixes: tuple[str, ...]) -> str:
    for line in lines:
        for prefix in prefixes:
            m = re.match(rf"^{re.escape(prefix)}\s*[:\-]\s*(.+)$", line, flags=re.IGNORECASE)
            if m:
                return m.group(1).strip()
    return ""


def parse_roast_date_iso(text: str) -> str | None:
    m = re.search(r"Roasted\s+on\s+(\d{1,2})/(\d{1,2})/(\d{4})", text, flags=re.IGNORECASE)
    if not m:
        return None
    day, month, year = int(m.group(1)), int(m.group(2)), int(m.group(3))
    try:
        return datetime(year, month, day).strftime("%Y-%m-%d")
    except ValueError:
        return None


def parse_tasting_notes(description_html: str) -> str:
    items = re.findall(r"<li[^>]*>(.*?)</li>", description_html, flags=re.IGNORECASE | re.DOTALL)
    cleaned: list[str] = []
    for item in items:
        line = strip_html(item).replace("\n", " ").strip()
        if line:
            cleaned.append(line)
    return " | ".join(cleaned[:3])


def parse_bag_weight(short_text: str) -> str:
    m = re.search(r"\b(\d{2,4}\s*g)\b", short_text, flags=re.IGNORECASE)
    return m.group(1).replace(" ", "") if m else ""


def format_price(prices: dict) -> str:
    raw_price = prices.get("price")
    minor_unit = int(prices.get("currency_minor_unit", 2))
    symbol = html.unescape(prices.get("currency_symbol", "€"))
    if not raw_price:
        return ""
    value = int(raw_price) / (10 ** minor_unit)
    if value.is_integer():
        return f"{symbol}{int(value)}"
    return f"{symbol}{value:.2f}"


def load_existing_i18n(path: Path) -> tuple[dict[str, dict], dict[str, dict]]:
    """Load existing i18n blocks indexed by product URL and normalized English name."""
    by_url: dict[str, dict] = {}
    by_name: dict[str, dict] = {}
    if not path.exists():
        return by_url, by_name
    try:
        existing = json.loads(path.read_text(encoding="utf-8"))
        for coffee in existing.get("coffees", []):
            i18n = coffee.get("i18n")
            if not isinstance(i18n, dict):
                continue
            url = (coffee.get("url") or "").strip().rstrip("/")
            name = (coffee.get("name") or "").strip().lower()
            if url:
                by_url[url] = i18n
            if name:
                by_name[name] = i18n
    except Exception as exc:
        print(f"Warning: could not read existing translations: {exc}", file=sys.stderr)
    return by_url, by_name


def default_i18n_scaffold(name: str, origin: str, tasting_notes: str) -> dict:
    return {
        locale: {
            "name": name,
            "origin": origin,
            "tastingNotes": tasting_notes,
            "needsTranslation": True,
        }
        for locale in SUPPORTED_LOCALES
    }


def scrape_substance_coffees() -> tuple[dict, list[str]]:
    existing_by_url, existing_by_name = load_existing_i18n(OUTPUT_PATH)
    print(f"Fetching {BOUTIQUE_URL} ...")
    boutique_html = fetch_text(BOUTIQUE_URL)
    slugs = extract_boutique_slugs(boutique_html)
    if not slugs:
        raise RuntimeError("No product links found on Substance Café boutique page.")

    coffees: list[dict] = []
    needs_translation: list[str] = []

    for slug in slugs:
        api_url = f"{STORE_API_URL}?slug={urllib.parse.quote(slug)}"
        products = json.loads(fetch_text(api_url))
        if not products:
            continue
        product = products[0]
        categories = [html.unescape(c.get("name", "")) for c in product.get("categories", [])]
        if "Coffee" not in categories:
            continue

        name = html.unescape(product.get("name", "")).strip()
        short_html = product.get("short_description", "")
        desc_html = product.get("description", "")
        short_text = strip_html(short_html)
        desc_lines = strip_html(desc_html).splitlines()

        country = extract_field(desc_lines, ("Country", "Origin"))
        region = extract_field(desc_lines, ("Region", "Terroir"))
        origin = " — ".join(p for p in (country, region) if p)
        if not origin and " " in name:
            origin = name.split(" ", 1)[0]

        altitude = extract_field(desc_lines, ("Altitude", "Elevation"))
        variety = extract_field(desc_lines, ("Variety", "Varietal", "Varieties"))
        process = extract_field(desc_lines, ("Process", "Processing"))
        producer = extract_field(desc_lines, ("Producers", "Producer", "Farm"))
        roast_date = parse_roast_date_iso(short_text) or parse_roast_date_iso("\n".join(desc_lines))
        tasting_notes = parse_tasting_notes(desc_html)
        bag_weight = parse_bag_weight(short_text)
        price = format_price(product.get("prices", {}))
        permalink = product.get("permalink", f"https://www.substancecafe.com/product/{slug}/")

        comment_parts = [p for p in (price, bag_weight, f"Producer: {producer}" if producer else "") if p]
        comments = " • ".join(comment_parts)
        if permalink:
            comments = f"{comments}\n{permalink}" if comments else permalink

        # Preserve existing FR/ZH translations when coffee already exists; scaffold for new lots
        url_key = permalink.strip().rstrip("/")
        i18n = existing_by_url.get(url_key) or existing_by_name.get(name.lower())
        if i18n is None:
            i18n = default_i18n_scaffold(name, origin, tasting_notes)
            needs_translation.append(name)
            status = "[NEW — NEEDS FR/ZH TRANSLATION]"
        else:
            missing = [loc for loc in SUPPORTED_LOCALES if loc not in i18n or i18n[loc].get("needsTranslation")]
            if missing:
                needs_translation.append(f"{name} ({', '.join(missing)})")
                status = f"[MISSING: {', '.join(missing)}]"
            else:
                status = "[FR/ZH OK]"

        coffees.append(
            {
                "name": name,
                "roaster": "Substance Café",
                "origin": origin,
                "altitude": altitude,
                "roastLevel": "ULTRA_LIGHT",
                "roastDate": roast_date,
                "variety": variety,
                "process": process,
                "tastingNotes": tasting_notes,
                "comments": comments,
                "price": price,
                "bagWeight": bag_weight,
                "url": permalink,
                "i18n": i18n,
            }
        )
        print(f"  ✓ {name} ({price} {bag_weight}) {status}".strip())

    return {
        "source": BOUTIQUE_URL,
        "section": "Substance roasted coffees",
        "updatedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "coffees": coffees,
    }, needs_translation


def infer_process_category(process: str, name: str = "") -> str:
    text = f"{process} {name}".lower()
    if any(k in text for k in ("honey", "miel")):
        return "honey"
    if any(k in text for k in ("hybrid", "hybride", "carbonic", "anaerobic", "anaérobie", "thermal", "experimental", "cm")):
        return "hybrid"
    if any(k in text for k in ("natural", "nature", "umbra", "shade dried", "日晒")):
        return "natural"
    if any(k in text for k in ("washed", "lavé", "lave", "crd", "drd", "水洗")):
        return "washed"
    return ""


def infer_flavor_profile(tasting_notes: str) -> str:
    text = tasting_notes.lower()
    if not text.strip():
        return ""
    scores = {
        "floral": sum(text.count(k) for k in ("floral", "jasmine", "jasmin", "violet", "rose", "blossom", "flower", "bergamot", "bergamote", "earl grey", "fleur", "茉莉", "花香")),
        "fruity": sum(text.count(k) for k in ("fruit", "peach", "pêche", "mango", "mangue", "berry", "berries", "strawberry", "fraise", "blueberry", "myrtille", "passion", "lychee", "litchi", "orange", "papaya", "guava", "cherry", "grapefruit", "nectarine", "jackfruit", "果香", "白桃", "芒果", "草莓")),
        "chocolate": sum(text.count(k) for k in ("chocolate", "chocolat", "cocoa", "cacao", "caramel", "hazelnut", "noisette", "praline", "nutty", "toffee", "可可", "巧克力", "焦糖")),
    }
    best_key, best_score = max(scores.items(), key=lambda kv: kv[1])
    return best_key if best_score > 0 else ""


def enrich_metadata(path: Path) -> int:
    data = json.loads(path.read_text(encoding="utf-8"))
    for coffee in data.get("coffees", []):
        coffee["processCategory"] = infer_process_category(
            coffee.get("process", ""),
            coffee.get("name", ""),
        )
        coffee["flavorProfile"] = infer_flavor_profile(coffee.get("tastingNotes", ""))
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"Enriched processCategory & flavorProfile for {len(data.get('coffees', []))} coffees.")
    return 0


def check_translations(path: Path) -> int:
    data = json.loads(path.read_text(encoding="utf-8"))
    missing_entries: list[str] = []
    for coffee in data.get("coffees", []):
        name = coffee.get("name", "<unknown>")
        i18n = coffee.get("i18n") or {}
        for loc in SUPPORTED_LOCALES:
            block = i18n.get(loc)
            if not isinstance(block, dict) or not block.get("name") or block.get("needsTranslation"):
                missing_entries.append(f"{name} [{loc}]")
    if missing_entries:
        print("Coffees missing FR/ZH translations:")
        for entry in missing_entries:
            print(f"  - {entry}")
        return 1
    print(f"All {len(data.get('coffees', []))} coffees have complete EN/FR/ZH translations.")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="Update Substance Café coffee catalog with EN/FR/ZH support.")
    parser.add_argument(
        "--check-translations",
        action="store_true",
        help="Verify that all coffees in substance_coffees.json have complete FR/ZH translations.",
    )
    parser.add_argument(
        "--enrich-meta",
        action="store_true",
        help="Recompute processCategory and flavorProfile metadata for existing substance_coffees.json.",
    )
    args = parser.parse_args()

    if args.check_translations:
        return check_translations(OUTPUT_PATH)
    if args.enrich_meta:
        return enrich_metadata(OUTPUT_PATH)

    data, needs_translation = scrape_substance_coffees()
    for coffee in data.get("coffees", []):
        coffee["processCategory"] = infer_process_category(coffee.get("process", ""), coffee.get("name", ""))
        coffee["flavorProfile"] = infer_flavor_profile(coffee.get("tastingNotes", ""))
    OUTPUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT_PATH.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"\nWrote {len(data['coffees'])} coffees to {OUTPUT_PATH}")
    if needs_translation:
        print("\nAction required — translate the following new/updated coffees in substance_coffees.json:")
        for item in needs_translation:
            print(f"  - {item}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
