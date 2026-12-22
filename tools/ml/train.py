#!/usr/bin/env python3
"""Himoyachi AI modeli: ilova ruxsatlari bo'yicha zararli dasturni aniqlash.

Ma'lumot: NATICUSdroid (UCI ML Repository, id=722) — 29 333 ta ilova (2010–2019),
86 ta ruxsat belgisi, toza/zararli yorlig'i. Mathur va b., J. Inf. Secur. Appl., 2021.
DOI: 10.24432/C5FS64. Litsenziya: CC BY 4.0.

Model ataylab oddiy — logistik regressiya: telefonda bir necha mikrosoniyada ishlaydi,
qo'shimcha kutubxona kerak emas va har bir qarorni TUSHUNTIRISH mumkin
(qaysi ruxsatlar shubhani oshirgani).

Chiqish (--out papkasida):
  model.txt  — ilova o'qiydigan format (ostonalar + "ruxsat<TAB>og'irlik")
  report.md  — sinov natijalari (o'qitishda ishlatilmagan 30% ilovalarda)
"""
import argparse, datetime as dt, json, sys
from pathlib import Path

import numpy as np
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import roc_auc_score, confusion_matrix
from sklearn.model_selection import StratifiedKFold, cross_val_score, train_test_split
from ucimlrepo import fetch_ucirepo


# 2010–2019 ma'lumotlarida "xavfsiz" ko'ringan, lekin bugun zararli dasturlar faol ishlatadigan
# belgilar. Ularni o'rgatsak, model zamonaviy troyanlarni (masalan, Telegram orqali keladigan,
# qo'shimcha APK o'rnatuvchi "dropper"larni) xavfsiz deb o'ylashni o'rganadi.
ERA_BIASED = {
    "android.permission.REQUEST_INSTALL_PACKAGES",              # bugun: dropper'larning asosiy quroli
    "com.google.android.c2dm.permission.RECEIVE",               # bugun: troyanlar ham push-xabarlardan foydalanadi
    "com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE",
}


def threshold_for_fpr(scores_benign, fpr):
    """Toza ilovalarning ko'pi bilan `fpr` ulushi shu ostonadan oshadigan eng past chegara."""
    return float(np.quantile(scores_benign, 1 - fpr))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", type=Path, required=True)
    a = ap.parse_args()

    ds = fetch_ucirepo(id=722)
    X = ds.data.features.astype(int)
    X = X.drop(columns=[c for c in X.columns if c in ERA_BIASED])
    y_raw = ds.data.targets.iloc[:, 0]
    print("Yorliqlar:", y_raw.value_counts().to_dict(), file=sys.stderr)
    y = (y_raw.astype(int) == 1).astype(int).values  # 1 = zararli (UCI tavsifi)
    feats = list(X.columns)

    X_tr, X_te, y_tr, y_te = train_test_split(X.values, y, test_size=0.3, stratify=y, random_state=42)

    best_c, best_auc = None, -1
    for c in (0.03, 0.1, 0.3, 1.0, 3.0):
        m = LogisticRegression(C=c, max_iter=3000, class_weight="balanced")
        auc = cross_val_score(m, X_tr, y_tr, cv=StratifiedKFold(5, shuffle=True, random_state=1), scoring="roc_auc").mean()
        print(f"C={c}: CV AUC={auc:.4f}", file=sys.stderr)
        if auc > best_auc:
            best_c, best_auc = c, auc

    model = LogisticRegression(C=best_c, max_iter=3000, class_weight="balanced").fit(X_tr, y_tr)
    p_te = model.predict_proba(X_te)[:, 1]
    auc = roc_auc_score(y_te, p_te)

    # Ostonalar toza ilovalarda adashish ulushi bo'yicha tanlanadi (xato signal — eng katta xavf)
    benign_scores = model.predict_proba(X_tr[y_tr == 0])[:, 1]
    t_high = threshold_for_fpr(benign_scores, 0.01)
    t_med = threshold_for_fpr(benign_scores, 0.05)

    def stats(t):
        tn, fp, fn, tp = confusion_matrix(y_te, (p_te >= t).astype(int)).ravel()
        return {"threshold": round(t, 4), "detect": round(tp / (tp + fn), 4), "false_positive": round(fp / (fp + tn), 4),
                "precision": round(tp / max(tp + fp, 1), 4)}

    s_high, s_med = stats(t_high), stats(t_med)
    a.out.mkdir(parents=True, exist_ok=True)
    coef = model.coef_[0]
    lines = [
        "HIMOYACHI-ML 1",
        "model: logistic-regression (NATICUSdroid, CC BY 4.0, doi:10.24432/C5FS64)",
        f"trained: {dt.datetime.now(dt.timezone.utc).strftime('%Y-%m-%d')}",
        f"intercept: {model.intercept_[0]:.6f}",
        f"threshold-high: {t_high:.6f}",
        f"threshold-medium: {t_med:.6f}",
        f"test-auc: {auc:.4f}",
        "[weights]",
        *(f"{f}\t{w:.6f}" for f, w in sorted(zip(feats, coef), key=lambda x: -abs(x[1])) if abs(w) >= 1e-4),
    ]
    (a.out / "model.txt").write_text("\n".join(lines) + "\n")

    top_mal = sorted(zip(feats, coef), key=lambda x: -x[1])[:12]
    top_ben = sorted(zip(feats, coef), key=lambda x: x[1])[:8]
    report = [
        "# Himoyachi AI modeli — sinov hisoboti", "",
        f"- Ma'lumot: NATICUSdroid, {len(y)} ta ilova ({int(y.sum())} zararli, {int((1 - y).sum())} toza), 2010–2019",
        f"- Sinov: o'qitishda ishlatilmagan {len(y_te)} ta ilova (30%)",
        f"- Model: logistik regressiya, C={best_c} (5 karra kross-validatsiya AUC {best_auc:.4f})",
        f"- Chiqarib tashlangan eskirgan belgilar: {', '.join(sorted(ERA_BIASED))}",
        f"- **Sinov AUC: {auc:.4f}**", "",
        "| Daraja | Ostona | Zararlilarni aniqlash | Toza ilovani adashib belgilash | Aniqlik |",
        "|---|---|---|---|---|",
        f"| Yuqori (≤1% xato) | {s_high['threshold']} | {s_high['detect']:.1%} | {s_high['false_positive']:.1%} | {s_high['precision']:.1%} |",
        f"| O'rtacha (≤5% xato) | {s_med['threshold']} | {s_med['detect']:.1%} | {s_med['false_positive']:.1%} | {s_med['precision']:.1%} |",
        "", "## Shubhani eng ko'p oshiradigan ruxsatlar", "",
        *(f"- `{f}` (+{w:.2f})" for f, w in top_mal),
        "", "## Shubhani kamaytiradigan ruxsatlar", "",
        *(f"- `{f}` ({w:.2f})" for f, w in top_ben),
    ]
    (a.out / "report.md").write_text("\n".join(report) + "\n")
    print(json.dumps({"auc": auc, "high": s_high, "medium": s_med, "C": best_c}))


if __name__ == "__main__":
    main()
