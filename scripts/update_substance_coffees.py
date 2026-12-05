#!/usr/bin/env python3
"""
Scrape coffees currently listed on https://www.substancecafe.com/boutique/
and update app/src/main/assets/substance_coffees.json.

Usage:
    python3 scripts/update_substance_coffees.py
"""

from __future__ import annotations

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
USER_AGENT = "Mozilla/5.0 (compatible; BrewLedgerUpdater/1.0)"
OUTPUT_PATH = Path(__file__).resolve().parent.parent / "app" / "src" / "main" / "assets" / "substance_coffees.json"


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
        # Fallback if class attribute appears before href
        fallback = re.compile(
            r'class="[^"]*woocommerce-LoopProduct-link[^"]*"[^>]*href="https://www\.substancecafe\.com/product/([^/"?]+)/?"',
            re.IGNORECASE,
        )
        slugs = fallback.findall(boutique_html)
    # Deduplicate while preserving boutique display order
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


def scrape_substance_coffees() -> dict:
    print(f"Fetching {BOUTIQUE_URL} ...")
    boutique_html = fetch_text(BOUTIQUE_URL)
    slugs = extract_boutique_slugs(boutique_html)
    if not slugs:
        raise RuntimeError("No product links found on Substance Café boutique page.")

    coffees: list[dict] = []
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
            }
        )
        print(f"  ✓ {name} ({price} {bag_weight})".strip())

    return {
        "source": BOUTIQUE_URL,
        "section": "Substance roasted coffees",
        "updatedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "coffees": coffees,
    }


def main() -> int:
    data = scrape_substance_coffees()
    OUTPUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT_PATH.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"\nWrote {len(data['coffees'])} coffees to {OUTPUT_PATH}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
