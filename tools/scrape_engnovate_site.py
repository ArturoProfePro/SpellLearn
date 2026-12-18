#!/usr/bin/env python3
"""Fetches the public Engnovate Offline Library test pages + answer keys into a local cache.

The cache lives under external/engnovate/site (gitignored) with:
  reading/<slug>/page.html + answers.json
  listening/<slug>/page.html + answers.json
and external/engnovate/index.json with all reading/listening test slugs.
"""

from __future__ import annotations

import argparse
import asyncio
import json
import re
import sys
from pathlib import Path

import aiohttp

ROOT = Path(__file__).resolve().parents[1]
BASE = "https://engnovate-obliteration.vercel.app"
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36"


async def fetch(session: aiohttp.ClientSession, url: str, sem: asyncio.Semaphore, retries: int = 4) -> bytes:
    last = None
    for attempt in range(retries):
        try:
            async with sem:
                async with session.get(url, timeout=aiohttp.ClientTimeout(total=45), headers={"User-Agent": UA}) as r:
                    if r.status == 200:
                        return await r.read()
                    last = RuntimeError(f"HTTP {r.status} {url}")
        except Exception as e:  # noqa: BLE001
            last = e
        await asyncio.sleep(1.2 * (attempt + 1))
    raise RuntimeError(f"failed {url}: {last}")


async def scrape(out_dir: Path, concurrency: int, force: bool) -> int:
    sem = asyncio.Semaphore(concurrency)
    connector = aiohttp.TCPConnector(limit=concurrency + 4)
    async with aiohttp.ClientSession(connector=connector) as session:
        index_path = out_dir / "index.json"
        if index_path.exists() and not force:
            index = json.loads(index_path.read_text(encoding="utf-8"))
        else:
            raw = (await fetch(session, BASE + "/", sem)).decode("utf-8", "replace")
            links = sorted(
                set(
                    re.findall(
                        r'href="(/tests/(reading|listening)/[^"#?]+)"', raw
                    )
                )
            )
            seen = []
            for href, skill in links:
                slug = href.rsplit("/", 1)[-1]
                seen.append({"skill": skill, "slug": slug, "url": BASE + href})
            index = {"tests": seen}
            out_dir.mkdir(parents=True, exist_ok=True)
            index_path.write_text(json.dumps(index, indent=2), encoding="utf-8")
        tests = index["tests"]
        print("tests:", len(tests), "reading", sum(1 for t in tests if t["skill"] == "reading"), "listening", sum(1 for t in tests if t["skill"] == "listening"), flush=True)

        async def one(t: dict) -> str | None:
            skill, slug = t["skill"], t["slug"]
            folder = out_dir / "site" / skill / slug
            folder.mkdir(parents=True, exist_ok=True)
            page_path = folder / "page.html"
            ans_path = folder / "answers.json"
            try:
                if force or not page_path.exists() or page_path.stat().st_size < 5000:
                    page = await fetch(session, t["url"], sem)
                    page_path.write_bytes(page)
                if force or not ans_path.exists() or ans_path.stat().st_size < 100:
                    ans = await fetch(session, f"{BASE}/api/tests/{skill}/{slug}/answers", sem)
                    ans_path.write_bytes(ans)
                return None
            except Exception as e:  # noqa: BLE001
                return f"{skill}/{slug}: {e}"

        done = 0
        failed: list[str] = []
        pending = [asyncio.create_task(one(t)) for t in tests]
        for fut in asyncio.as_completed(pending):
            err = await fut
            done += 1
            if err:
                failed.append(err)
            if done % 25 == 0 or done == len(tests):
                print(f"progress {done}/{len(tests)} failed={len(failed)}", flush=True)
        if failed:
            print("FAILED:", len(failed), failed[:20], flush=True)
            return 1
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--out", type=Path, default=ROOT / "external/engnovate")
    ap.add_argument("--concurrency", type=int, default=8)
    ap.add_argument("--force", action="store_true")
    args = ap.parse_args()
    return asyncio.run(scrape(args.out, max(1, args.concurrency), args.force))


if __name__ == "__main__":
    raise SystemExit(main())
