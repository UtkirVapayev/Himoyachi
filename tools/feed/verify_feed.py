#!/usr/bin/env python3
"""Chiqqan bazani ilovadagi OCHIQ kalit bilan tekshiradi.

Maxfiy kalit (GitHub Secret) va ilovaga yozilgan ochiq kalit bir juft
ekanini e'lon qilishdan oldin kafolatlaydi: aks holda telefonlar bazani rad etadi.
"""
import base64, re, sys
from pathlib import Path
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec

root = Path(__file__).resolve().parents[2]
out = Path(sys.argv[1])
gradle = (root / "app" / "build.gradle.kts").read_text()
pub_b64 = re.search(r'"FEED_PUBLIC_KEY",\s*"\\"([A-Za-z0-9+/=]+)\\""', gradle).group(1)
pub = serialization.load_der_public_key(base64.b64decode(pub_b64))
try:
    pub.verify((out / "feed.sig").read_bytes(), (out / "feed.txt.gz").read_bytes(), ec.ECDSA(hashes.SHA256()))
except Exception:
    sys.exit("XATO: imzo ilovadagi ochiq kalitga mos emas. FEED_SIGNING_KEY secret'ini tekshiring.")
print("Imzo ilovadagi kalit bilan tasdiqlandi")
