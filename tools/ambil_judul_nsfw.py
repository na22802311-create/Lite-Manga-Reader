#!/usr/bin/env python3
"""
MangaDex NSFW title exporter
Exports manga titles and alternate titles rated erotica or pornographic.
Requires: pip install requests
Run from the repo root: python tools/ambil_judul_nsfw.py
Writes app/src/main/assets/nsfw_titles.txt, which the app reads offline.
"""
import time
import requests

API = "https://api.mangadex.org/manga"
OUTPUT = "app/src/main/assets/nsfw_titles.txt"
LIMIT = 100
RATINGS = ("erotica", "pornographic")
LANGUAGE_PRIORITY = ("en", "ja-ro", "ja", "ko", "zh", "id")

session = requests.Session()
session.headers.update({
    "User-Agent": "NSFWTitleBlocklistExporter/1.0 (personal content-filter project)"
})

def clean_title(value):
    if not isinstance(value, str):
        return ""
    return " ".join(value.replace("\r", " ").replace("\n", " ").split()).strip()

def title_values(attributes):
    values = []
    main = attributes.get("title") or {}
    # Prefer English when available, otherwise retain all localized titles.
    if isinstance(main, dict):
        preferred = next((main[k] for k in LANGUAGE_PRIORITY if main.get(k)), None)
        if preferred:
            values.append(preferred)
        values.extend(main.values())

    for item in attributes.get("altTitles") or []:
        if isinstance(item, dict):
            preferred = next((item[k] for k in LANGUAGE_PRIORITY if item.get(k)), None)
            if preferred:
                values.append(preferred)
            values.extend(item.values())

    seen = set()
    result = []
    for value in values:
        value = clean_title(value)
        key = value.casefold()
        if value and key not in seen:
            seen.add(key)
            result.append(value)
    return result

def get_page(offset, since=None):
    params = [
        ("limit", LIMIT),
        ("offset", offset),
        ("contentRating[]", RATINGS[0]),
        ("contentRating[]", RATINGS[1]),
        ("order[createdAt]", "asc"),
    ]
    if since:
        params.append(("createdAtSince", since))
    for attempt in range(6):
        try:
            response = session.get(API, params=params, timeout=30)
            if response.status_code == 429 or response.status_code >= 500:
                wait = min(60, 2 ** attempt)
                print(f"HTTP {response.status_code}; menunggu {wait} detik...")
                time.sleep(wait)
                continue
            response.raise_for_status()
            return response.json()
        except (requests.RequestException, ValueError) as exc:
            wait = min(60, 2 ** attempt)
            print(f"Gagal mengambil halaman: {exc}; coba lagi dalam {wait} detik...")
            time.sleep(wait)
    raise RuntimeError(f"Gagal mengambil data pada offset {offset}")

MAX_WINDOW = 10000  # MangaDex rejects offset + limit > 10000, so read the list in time windows

def main():
    titles = {}
    seen_ids = set()
    manga_count = 0
    since = None  # createdAtSince of the current window (None = from the start)

    while True:
        offset = 0
        last_created = None
        window_done = False
        while True:
            payload = get_page(offset, since)
            data = payload.get("data", [])
            total = payload.get("total", 0)

            for manga in data:
                attrs = manga.get("attributes") or {}
                last_created = attrs.get("createdAt") or last_created
                if attrs.get("contentRating", "") not in RATINGS or manga.get("id") in seen_ids:
                    continue
                seen_ids.add(manga.get("id"))
                manga_count += 1
                for title in title_values(attrs):
                    titles.setdefault(title.casefold(), title)

            offset += len(data)
            print(f"Jendela {since or 'awal'}: {min(offset, total)} dari {total}; "
                  f"{manga_count} manga dewasa; {len(titles)} variasi judul unik.")
            if not data or offset >= total:
                window_done = True
                break
            if offset + LIMIT > MAX_WINDOW:
                break  # window exhausted: continue from the last createdAt
            time.sleep(1.1)  # be respectful of the public API rate limit

        if window_done:
            break
        nxt = (last_created or "")[:19]  # API wants YYYY-MM-DDTHH:MM:SS
        if not nxt or nxt == since:  # no progress (>10000 entries in one second): step forward
            from datetime import datetime, timedelta
            nxt = (datetime.fromisoformat(since or nxt) + timedelta(seconds=1)).strftime("%Y-%m-%dT%H:%M:%S")
        since = nxt
        time.sleep(1.1)

    with open(OUTPUT, "w", encoding="utf-8") as file:
        file.write("# Sumber: MangaDex API\n")
        file.write("# Filter: contentRating erotica dan pornographic\n")
        file.write("# Satu variasi judul per baris; bukan daftar seluruh komik dunia.\n\n")
        for title in sorted(titles.values(), key=str.casefold):
            file.write(title + "\n")

    print(f"\nSelesai: {OUTPUT}")
    print(f"Jumlah manga terambil: {manga_count}")
    print(f"Jumlah judul/alias unik: {len(titles)}")

if __name__ == "__main__":
    main()
