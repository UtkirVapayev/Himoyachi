#!/usr/bin/env python3
"""Himoyachi tahdidlar bazasini yig'ish va imzolash.

Manbalar:
  1. data/threats/domains.txt, data/threats/sha256.txt — jamoa tekshirgan
     mahalliy ro'yxatlar (UZCERT, banklar, foydalanuvchi shikoyatlari).
  2. abuse.ch URLhaus — zararli fayl tarqatayotgan domenlar (ABUSECH_AUTH_KEY bo'lsa).
  3. abuse.ch MalwareBazaar — so'nggi Android (APK) zararli fayllar xeshlari
     (ABUSECH_AUTH_KEY bo'lsa).
abuse.ch ma'lumotlari CC0 litsenziyasi ostida, kalit bepul: https://auth.abuse.ch/

Natija (--out papkasida):
  feed.txt.gz — siqilgan baza;   feed.sig — uning ECDSA P-256 imzosi (DER).

Foydalanish:
  python build_feed.py --out public/              # FEED_SIGNING_KEY muhit o'zgaruvchisida PEM
  python build_feed.py --generate-key             # yangi kalit juftligi
"""
import argparse
import csv
import datetime as dt
import gzip
import io
import ipaddress
import json
import os
import re
import sys
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec

ROOT = Path(__file__).resolve().parents[2]
DATA = ROOT / "data" / "threats"
MAGIC = "HIMOYACHI-FEED 1"
DOMAIN_RE = re.compile(r"^(?=.{4,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z][a-z0-9-]{0,61}[a-z0-9]$")
SHA_RE = re.compile(r"^[0-9a-f]{64}$")
UA = {"User-Agent": "Himoyachi-feed-builder/1.0"}


def log(msg):
    print(msg, file=sys.stderr)


def read_list(path: Path) -> list[str]:
    if not path.exists():
        return []
    out = []
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.split("#", 1)[0].strip().lower()
        if line:
            out.append(line)
    return out


def http(url: str, data: bytes | None = None, headers: dict | None = None, timeout=60) -> bytes:
    req = urllib.request.Request(url, data=data, headers={**UA, **(headers or {})})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read()


def host_ok(host: str) -> bool:
    try:
        ipaddress.ip_address(host)
        return False  # IP manzillarni DNS orqali to'sib bo'lmaydi
    except ValueError:
        return bool(host)


def urlhaus_domains(key: str) -> set[str]:
    """Hozir ishlayotgan (online) zararli URL'lar domenlari.

    Avval to'liq eksport (recent.csv), ishlamasa — API'ning so'nggi 1000 URL'i.
    """
    try:
        return urlhaus_export(key)
    except Exception as e:
        detail = f"HTTP {e.code}" if isinstance(e, urllib.error.HTTPError) else type(e).__name__
        log(f"URLhaus eksporti ishlamadi ({detail}), API'ga o'tamiz")
    resp = json.loads(http("https://urlhaus-api.abuse.ch/v1/urls/recent/limit/1000/", headers={"Auth-Key": key}))
    if resp.get("query_status") != "ok":
        raise RuntimeError(f"URLhaus API: {resp.get('query_status')}")
    out = set()
    for u in resp.get("urls", []):
        if u.get("url_status") != "online":
            continue
        host = (urllib.parse.urlsplit(u.get("url", "")).hostname or "").lower()
        if host_ok(host):
            out.add(host)
    return out


def urlhaus_export(key: str) -> set[str]:
    raw = http(f"https://urlhaus-api.abuse.ch/v2/files/exports/{key}/recent.csv")
    if raw[:2] == b"PK":  # ba'zan zip ichida keladi
        import zipfile
        with zipfile.ZipFile(io.BytesIO(raw)) as z:
            raw = z.read(z.namelist()[0])
    rows = csv.reader(line for line in raw.decode("utf-8", "replace").splitlines() if not line.startswith("#"))
    out = set()
    for row in rows:
        if len(row) < 4 or row[3] != "online":
            continue
        host = (urllib.parse.urlsplit(row[2]).hostname or "").lower()
        if host_ok(host):
            out.add(host)
    return out


def bazaar_apk_hashes(key: str, limit: int = 1000) -> set[str]:
    body = urllib.parse.urlencode({"query": "get_file_type", "file_type": "apk", "limit": str(limit)}).encode()
    resp = json.loads(http("https://mb-api.abuse.ch/api/v1/", data=body, headers={"Auth-Key": key}))
    if resp.get("query_status") != "ok":
        raise RuntimeError(f"MalwareBazaar: {resp.get('query_status')}")
    return {e["sha256_hash"].lower() for e in resp.get("data", []) if e.get("sha256_hash")}


def allowed(domain: str, allow: set[str]) -> bool:
    """Domen yoki uning ota-domeni oq ro'yxatda bo'lsa True (to'sib bo'lmaydi)."""
    parts = domain.split(".")
    return any(".".join(parts[i:]) in allow for i in range(len(parts)))


def build(out: Path, key_pem: bytes, abuse_key: str | None) -> dict:
    allow = set(read_list(DATA / "allowlist.txt"))
    domains = set(read_list(DATA / "domains.txt"))
    hashes_ = set(read_list(DATA / "sha256.txt"))
    stats = {"local_domains": len(domains), "local_sha256": len(hashes_)}

    if abuse_key:
        for name, fn, target in (("urlhaus_domains", urlhaus_domains, domains),
                                 ("bazaar_sha256", bazaar_apk_hashes, hashes_)):
            try:
                got = fn(abuse_key)
                target |= got
                stats[name] = len(got)
            except Exception as e:  # bitta manba ishlamasa ham baza chiqadi
                log(f"OGOHLANTIRISH: {name} yuklanmadi: {type(e).__name__}: {e}")
                stats[name] = f"xato: {type(e).__name__}"
    else:
        log("ABUSECH_AUTH_KEY yo'q: faqat mahalliy ro'yxatlar ishlatiladi")

    before = len(domains)
    domains = {d for d in domains if DOMAIN_RE.match(d) and not allowed(d, allow)}
    stats["dropped_allowlisted_or_invalid"] = before - len(domains)
    hashes_ = {h for h in hashes_ if SHA_RE.match(h)}

    now = dt.datetime.now(dt.timezone.utc)
    version = int(now.strftime("%Y%m%d%H%M"))
    text = "\n".join([
        MAGIC, f"version: {version}", f"created: {now.strftime('%Y-%m-%dT%H:%M:%SZ')}",
        "[domains]", *sorted(domains), "[sha256]", *sorted(hashes_), "",
    ])
    gz = gzip.compress(text.encode(), mtime=0)

    key = serialization.load_pem_private_key(key_pem, password=None)
    if not isinstance(key, ec.EllipticCurvePrivateKey) or key.curve.name != "secp256r1":
        raise SystemExit("Imzo kaliti ECDSA P-256 bo'lishi kerak")
    sig = key.sign(gz, ec.ECDSA(hashes.SHA256()))

    out.mkdir(parents=True, exist_ok=True)
    (out / "feed.txt.gz").write_bytes(gz)
    (out / "feed.sig").write_bytes(sig)
    stats.update(version=version, domains=len(domains), sha256=len(hashes_), gz_bytes=len(gz))
    (out / "feed-info.json").write_text(json.dumps(stats, ensure_ascii=False, indent=2))
    return stats


def generate_key():
    key = ec.generate_private_key(ec.SECP256R1())
    pem = key.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8,
                            serialization.NoEncryption()).decode()
    pub = key.public_key().public_bytes(serialization.Encoding.DER,
                                        serialization.PublicFormat.SubjectPublicKeyInfo)
    import base64
    print("# MAXFIY kalit — GitHub Secrets'ga FEED_SIGNING_KEY sifatida qo'ying, hech qayerga commit qilmang:")
    print(pem)
    print("# Ochiq kalit — app/build.gradle.kts dagi FEED_PUBLIC_KEY ga:")
    print(base64.b64encode(pub).decode())


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", type=Path)
    ap.add_argument("--generate-key", action="store_true")
    ap.add_argument("--key-file", type=Path, help="PEM fayl (yo'q bo'lsa FEED_SIGNING_KEY o'zgaruvchisi)")
    a = ap.parse_args()
    if a.generate_key:
        return generate_key()
    if not a.out:
        ap.error("--out kerak")
    pem = a.key_file.read_bytes() if a.key_file else os.environ.get("FEED_SIGNING_KEY", "").encode()
    if not pem.strip():
        raise SystemExit("Imzo kaliti yo'q: FEED_SIGNING_KEY secret'ini qo'shing (README'ga qarang)")
    stats = build(a.out, pem, os.environ.get("ABUSECH_AUTH_KEY", "").strip() or None)
    print(json.dumps(stats, ensure_ascii=False))


if __name__ == "__main__":
    main()
