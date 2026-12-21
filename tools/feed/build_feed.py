#!/usr/bin/env python3
"""Himoyachi tahdidlar bazasini yig'ish va imzolash.

Manbalar:
  1. data/threats/domains.txt, data/threats/sha256.txt — jamoa tekshirgan
     mahalliy ro'yxatlar (UZCERT, banklar, foydalanuvchi shikoyatlari).
  2. abuse.ch URLhaus — zararli fayl tarqatayotgan domenlar (ABUSECH_AUTH_KEY bo'lsa).
  3. abuse.ch MalwareBazaar — so'nggi Android (APK) zararli fayllar xeshlari
     (ABUSECH_AUTH_KEY bo'lsa).
  4. Phishing.Database (MIT) — faol fishing domenlari. Ular juda ko'p bo'lgani uchun
     alohida Bloom filtri faylida (phish.bloom) beriladi; uning SHA-256 xeshi
     imzolangan bazaga yoziladi. Filtr kuniga bir marta qayta quriladi (--prev).
  5. AssoEchap Stalkerware Indicators (CC-BY 4.0) — kuzatuv dasturlarining paket nomlari,
     imzo sertifikatlari, fayl xeshlari va boshqaruv serverlari domenlari.
abuse.ch ma'lumotlari CC0 litsenziyasi ostida, kalit bepul: https://auth.abuse.ch/

Natija (--out papkasida):
  feed.txt.gz — siqilgan baza;   feed.sig — uning ECDSA P-256 imzosi (DER);
  phish.bloom — fishing domenlari Bloom filtri.

Foydalanish:
  python build_feed.py --out public/              # FEED_SIGNING_KEY muhit o'zgaruvchisida PEM
  python build_feed.py --generate-key             # yangi kalit juftligi
"""
import argparse
import csv
import datetime as dt
import gzip
import hashlib
import math
import struct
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


STALKER_BASE = "https://raw.githubusercontent.com/AssoEchap/stalkerware-indicators/master/"
PACKAGE_RE = re.compile(r"^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+$")
CERT_RE = re.compile(r"^[0-9A-F]{40}$")


def stalkerware(stats: dict) -> tuple[dict, dict, set, set]:
    """(paket → nom, sertifikat → nom, xeshlar, boshqaruv domenlari)."""
    import yaml
    iocs = yaml.safe_load(http(STALKER_BASE + "ioc.yaml", timeout=60))
    packages, certs, domains = {}, {}, set()
    for e in iocs:
        if e.get("type") != "stalkerware":
            continue  # "watchware" — ochiq, qonuniy kuzatuv vositalari: belgilamaymiz
        name = str(e.get("name", "?")).replace("\t", " ").strip()[:60]
        for p in e.get("packages") or []:
            if PACKAGE_RE.match(str(p)):
                packages[str(p)] = name
        for c in e.get("certificates") or []:
            c = str(c).upper()
            if CERT_RE.match(c):
                certs[c] = name
        for d in (e.get("c2") or {}).get("domains") or []:
            domains.add(normalize(str(d)))
    hashes_ = set()
    rows = csv.reader(http(STALKER_BASE + "samples.csv", timeout=60).decode("utf-8", "replace").splitlines())
    next(rows, None)
    for row in rows:
        if row and SHA_RE.match(row[0].lower()):
            hashes_.add(row[0].lower())
    stats.update(stalker_packages=len(packages), stalker_certs=len(certs), stalker_sha256=len(hashes_), stalker_c2=len(domains))
    return packages, certs, hashes_, domains


PHISHING_DB = "https://raw.githubusercontent.com/mitchellkrogza/Phishing.Database/master/phishing-domains-ACTIVE.txt"
BLOOM_FP = 1e-6
BLOOM_MAX_AGE_H = 23


def normalize(domain: str) -> str:
    """core/PhishingDetector.normalize bilan bir xil bo'lishi shart."""
    d = domain.strip().lower().rstrip(".")
    return d[4:] if d.startswith("www.") else d


def bloom_build(domains: list[str], p: float = BLOOM_FP) -> bytes:
    """core/DomainBloom.kt bilan bayt-bayt mos Bloom filtri."""
    n = max(len(domains), 1)
    m = max(8, math.ceil(-n * math.log(p) / (math.log(2) ** 2)))
    k = min(32, max(1, round(m / n * math.log(2))))
    bits = bytearray((m + 7) // 8)
    mask = (1 << 64) - 1
    for d in domains:
        h = hashlib.sha256(normalize(d).encode()).digest()
        h1, h2 = struct.unpack(">QQ", h[:16])
        for i in range(k):
            j = ((h1 + i * h2) & mask) % m
            bits[j >> 3] |= 1 << (j & 7)
    return b"HBLM" + struct.pack(">BBIQ", 1, k, len(domains), m) + bytes(bits)


def bloom_contains(blob: bytes, domain: str) -> bool:
    _, k, _, m = struct.unpack(">BBIQ", blob[4:18])
    bits = blob[18:]
    h1, h2 = struct.unpack(">QQ", hashlib.sha256(normalize(domain).encode()).digest()[:16])
    mask = (1 << 64) - 1
    return all(bits[(j := ((h1 + i * h2) & mask) % m) >> 3] & (1 << (j & 7)) for i in range(k))


def phishing_bloom(allow: set[str], prev: Path | None, stats: dict) -> tuple[bytes, int] | None:
    """Yangi filtr yoki (24 soat ichida qurilgan bo'lsa) avvalgisini qaytaradi.

    Filtr kamdan-kam o'zgarsa, telefonlar uni har 6 soatda emas, kuniga bir marta yuklaydi.
    """
    if prev and (prev / "phish.bloom").exists() and (prev / "feed-info.json").exists():
        info = json.loads((prev / "feed-info.json").read_text())
        built = info.get("bloom_built")
        if built and (dt.datetime.now(dt.timezone.utc) - dt.datetime.fromisoformat(built)).total_seconds() < BLOOM_MAX_AGE_H * 3600:
            stats.update(bloom_built=built, bloom_reused=True)
            return (prev / "phish.bloom").read_bytes(), int(info.get("bloom_count", 0))
    try:
        raw = http(PHISHING_DB, timeout=120).decode("utf-8", "replace")
    except Exception as e:
        log(f"OGOHLANTIRISH: Phishing.Database yuklanmadi: {type(e).__name__}: {e}")
        return None
    domains = sorted({normalize(x) for x in raw.splitlines() if x.strip() and not x.startswith("#")})
    before = len(domains)
    domains = [d for d in domains if DOMAIN_RE.match(d) and not allowed(d, allow)]
    stats.update(bloom_source=before, bloom_dropped=before - len(domains),
                 bloom_built=dt.datetime.now(dt.timezone.utc).isoformat(timespec="seconds"), bloom_reused=False)
    return bloom_build(domains), len(domains)


HOSTING: set[str] = set()


def allowed(domain: str, allow: set[str]) -> bool:
    """To'sib bo'lmaydigan domenmi.

    allowlist.txt — domen va BARCHA subdomenlari himoyalangan (ishonchli tashkilotlar);
    hosting.txt  — faqat domenning o'zi (foydalanuvchi subdomenlari to'silishi mumkin).
    """
    if domain in HOSTING:
        return True
    parts = domain.split(".")
    return any(".".join(parts[i:]) in allow for i in range(len(parts)))


def build(out: Path, key_pem: bytes, abuse_key: str | None, prev: Path | None = None, with_bloom: bool = True) -> dict:
    allow = set(read_list(DATA / "allowlist.txt"))
    HOSTING.update(read_list(DATA / "hosting.txt"))
    domains = set(read_list(DATA / "domains.txt"))
    hashes_ = set(read_list(DATA / "sha256.txt"))
    phones = {p.replace(" ", "").replace("-", "") for p in read_list(DATA / "phones.txt")}
    phones = {p for p in phones if re.fullmatch(r"\+\d{8,15}", p)}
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

    stalker_pk, stalker_cert = {}, {}
    try:
        stalker_pk, stalker_cert, s_hashes, s_domains = stalkerware(stats)
        hashes_ |= s_hashes
        domains |= s_domains
    except Exception as e:
        log(f"OGOHLANTIRISH: stalkerware ko'rsatkichlari yuklanmadi: {type(e).__name__}: {e}")

    before = len(domains)
    domains = {d for d in domains if DOMAIN_RE.match(d) and not allowed(d, allow)}
    stats["dropped_allowlisted_or_invalid"] = before - len(domains)
    hashes_ = {h for h in hashes_ if SHA_RE.match(h)}

    out.mkdir(parents=True, exist_ok=True)
    bloom_lines = []
    bloom = phishing_bloom(allow, prev, stats) if with_bloom else None
    if bloom:
        blob, count = bloom
        (out / "phish.bloom").write_bytes(blob)
        bloom_lines = [f"bloom-sha256: {hashlib.sha256(blob).hexdigest()}", f"bloom-count: {count}"]
        stats.update(bloom_count=count, bloom_bytes=len(blob))

    now = dt.datetime.now(dt.timezone.utc)
    version = int(now.strftime("%Y%m%d%H%M"))
    text = "\n".join([
        MAGIC, f"version: {version}", f"created: {now.strftime('%Y-%m-%dT%H:%M:%SZ')}", *bloom_lines,
        "[domains]", *sorted(domains), "[sha256]", *sorted(hashes_),
        "[allow]", *sorted(a for a in allow if DOMAIN_RE.match(a)),
        "[allow-exact]", *sorted(h for h in HOSTING if DOMAIN_RE.match(h)),
        "[phones]", *sorted(phones),
        "[stalkerware-packages]", *(f"{k}\t{v}" for k, v in sorted(stalker_pk.items())),
        "[stalkerware-certs]", *(f"{k}\t{v}" for k, v in sorted(stalker_cert.items())), "",
    ])
    gz = gzip.compress(text.encode(), mtime=0)

    key = serialization.load_pem_private_key(key_pem, password=None)
    if not isinstance(key, ec.EllipticCurvePrivateKey) or key.curve.name != "secp256r1":
        raise SystemExit("Imzo kaliti ECDSA P-256 bo'lishi kerak")
    sig = key.sign(gz, ec.ECDSA(hashes.SHA256()))

    (out / "feed.txt.gz").write_bytes(gz)
    (out / "feed.sig").write_bytes(sig)
    stats.update(version=version, domains=len(domains), sha256=len(hashes_), phones=len(phones), gz_bytes=len(gz))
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
    ap.add_argument("--prev", type=Path, help="Avvalgi e'lon qilingan baza papkasi (Bloom filtrini qayta ishlatish uchun)")
    ap.add_argument("--no-bloom", action="store_true", help="Phishing.Database'siz (testlar uchun)")
    a = ap.parse_args()
    if a.generate_key:
        return generate_key()
    if not a.out:
        ap.error("--out kerak")
    pem = a.key_file.read_bytes() if a.key_file else os.environ.get("FEED_SIGNING_KEY", "").encode()
    if not pem.strip():
        raise SystemExit("Imzo kaliti yo'q: FEED_SIGNING_KEY secret'ini qo'shing (README'ga qarang)")
    stats = build(a.out, pem, os.environ.get("ABUSECH_AUTH_KEY", "").strip() or None, a.prev, not a.no_bloom)
    print(json.dumps(stats, ensure_ascii=False))


if __name__ == "__main__":
    main()
