#!/usr/bin/env python3
"""Rebuilds app/src/main/assets/livsmedel.tsv from Livsmedelsverket's open food database.

The app ships with this file so that Swedish foods and dishes can be searched offline.
Columns: number, Swedish name, English name, kcal per 100 g. Takes about a minute.
Source: Livsmedelsverkets livsmedelsdatabas, licensed CC BY 4.0.
"""
import json
import pathlib
import time
import urllib.request
from concurrent.futures import ThreadPoolExecutor

API = "https://dataportal.livsmedelsverket.se/livsmedel/api/v1/livsmedel"
TARGET = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/assets/livsmedel.tsv"


def get(url):
    request = urllib.request.Request(url, headers={"User-Agent": "AndroidCalorieDiary/0.3"})
    for attempt in range(4):
        try:
            with urllib.request.urlopen(request, timeout=20) as response:
                return json.load(response)
        except OSError:
            if attempt == 3:
                raise
            time.sleep(1 + attempt)


def names(language):
    found, offset = {}, 0
    while True:
        page = get(f"{API}?offset={offset}&limit=500&sprak={language}")
        for food in page["livsmedel"]:
            found[food["nummer"]] = " ".join(food["namn"].split())
        offset += 500
        if offset >= page["_meta"]["totalRecords"]:
            return found


def kcal(number):
    for value in get(f"{API}/{number}/naringsvarden?sprak=1"):
        if value["enhet"] == "kcal" and value["viktGram"] == 100:
            return round(value["varde"])
    return None


def main():
    swedish, english = names(1), names(2)
    numbers = sorted(swedish)
    with ThreadPoolExecutor(6) as pool:
        energy = dict(zip(numbers, pool.map(kcal, numbers)))
    missing = [n for n in numbers if energy[n] is None]
    TARGET.parent.mkdir(parents=True, exist_ok=True)
    with TARGET.open("w", encoding="utf-8") as out:
        for n in numbers:
            if energy[n] is not None:
                out.write(f"{n}\t{swedish[n]}\t{english.get(n) or swedish[n]}\t{energy[n]}\n")
    print(f"{len(numbers) - len(missing)} foods written, {len(missing)} without energy skipped: {missing[:10]}")


if __name__ == "__main__":
    main()
