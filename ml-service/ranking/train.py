"""Offline only. Pair features and labels are inputs, never private report content."""
import argparse
from collections import defaultdict
import hashlib
import json
from pathlib import Path
import random

import joblib
import numpy as np
import sklearn
from sklearn.ensemble import RandomForestClassifier
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import confusion_matrix, precision_recall_curve, precision_recall_fscore_support
from sklearn.pipeline import make_pipeline
from sklearn.preprocessing import StandardScaler

SEED = 904
FIELDS = ("image", "text", "distance", "hours", "brand", "colour", "category", "attributes")
VERSION = "pair-v1"


def split(group):
    bucket = int(hashlib.sha256(("lostlink-v1:" + group).encode()).hexdigest(), 16) % 10
    return "train" if bucket < 6 else "validation" if bucket < 8 else "test"


def synthetic():
    """Simulated hard negatives and noisy similarities. No real photos or embedding calls."""
    rng = random.Random(SEED)
    pools = defaultdict(list)
    for i in range(600):
        pools[split(str(i))].append(str(i))
    for groups in pools.values():
        for a in groups:
            candidates = [a] + rng.sample([b for b in groups if b != a], 11)
            rng.shuffle(candidates)
            for b in candidates:
                label = int(a == b)
                hard = label or rng.random() < .22
                def sim(mean):
                    return min(1., max(0., rng.gauss(mean, .19)))
                features = dict(
                    image=None if rng.random() < .4 else sim(.49 + .16 * hard + .1 * label),
                    text=sim(.45 + .15 * hard + .12 * label),
                    distance=rng.expovariate(1 / (4 if label else 13)),
                    hours=rng.gauss(25, 35 if label else 150),
                    category=int(rng.random() < (.93 if hard else .6)),
                    attributes=sim(.37 + .2 * hard + .1 * label))
                for key in ("brand", "colour"):
                    features[key] = None if rng.random() < .25 else int(rng.random() < (.78 if label else .43))
                yield dict(query="L"+a, candidate="F"+b, left=a, right=b, features=features,
                           label=label, origin="synthetic")


def prepare(rows):
    output = defaultdict(list)
    seen, groups = set(), {}
    dropped = 0
    for row in rows:
        q, c, a, b = (row[k] for k in ("query", "candidate", "left", "right"))
        if not all(isinstance(x, str) and x.strip() for x in (q, c, a, b)):
            raise ValueError("Missing object or report key")
        if q == c or (q, c) in seen or row["label"] not in (0, 1) or row["label"] != int(a == b):
            raise ValueError("Duplicate pair or inconsistent physical object label")
        seen.add((q, c))
        for report, group in ((q, a), (c, b)):
            if groups.setdefault(report, group) != group:
                raise ValueError("Report assigned to multiple physical objects")
        f = row["features"]
        if set(f) != set(FIELDS):
            raise ValueError("Unexpected feature schema")
        for k, x in f.items():
            if x is None:
                continue
            if type(x) not in (float, int) or not np.isfinite(x):
                raise ValueError("Invalid numeric feature")
            if (k == "distance" and x < 0) or (k not in ("distance", "hours") and not 0 <= x <= 1):
                raise ValueError("Feature outside domain")
            if k in ("brand", "colour", "category") and x not in (0, 1):
                raise ValueError("Invalid equality flag")
        if not any(f[k] is not None for k in ("image", "text", "distance", "hours", "attributes")):
            raise ValueError("No weighted signal")
        if split(a) != split(b):
            dropped += 1
            continue
        output[split(a)].append(row)
    for name in ("train", "validation", "test"):
        if {r["label"] for r in output[name]} != {0, 1}:
            raise ValueError("Need positive and negative labels in every split")
    return output, dropped


def vector(f):
    base = [f[k] if f[k] is not None else 0. for k in FIELDS]
    base[2] = np.log1p(base[2])
    base[3] = np.sign(base[3]) * np.log1p(abs(base[3]))
    return base + [int(f[k] is None) for k in FIELDS]


def weighted(f):
    d, h = f["distance"], f["hours"]
    location = None if d is None else np.exp(-d / 5)
    time = None if h is None else np.exp(-abs(h) / 168) * (.35 if h < -6 else 1)
    components = zip((f["image"], f["text"], location, f["attributes"], time), (.4, .25, .15, .1, .1))
    values = [(x, w) for x, w in components if x is not None]
    return sum(x*w for x, w in values) / sum(w for _, w in values)


def rank_metrics(rows, scores, k=3):
    queries = defaultdict(list)
    for row, score in zip(rows, scores, strict=True):
        queries[row["query"]].append((-score, row["candidate"], row["label"]))
    values = []
    for items in queries.values():
        labels = [x[2] for x in sorted(items)]
        if sum(labels) and len(labels) >= k:
            hits = sum(labels[:k])
            values.append([hits/k, hits/sum(labels), 1/(1+labels.index(1))])
    if not values:
        raise ValueError("Need test queries with positive labels and at least three candidates")
    p, r, mrr = np.mean(values, axis=0)
    return {"queries": len(values), "p@3": p, "r@3": r, "mrr": mrr}


def evaluate(validation, test, val_scores, scores, path):
    precision, recall, thresholds = precision_recall_curve([r["label"] for r in validation], val_scores)
    f1 = 2*precision*recall / np.maximum(precision+recall, 1e-12)
    cutoff = thresholds[np.argmax(f1[:-1])]
    y = [r["label"] for r in test]
    predictions = np.array(scores) >= cutoff
    p, r, f, _ = precision_recall_fscore_support(y, predictions, average="binary", zero_division=0)
    pr, rc, t = precision_recall_curve(y, scores)
    np.savetxt(path, np.column_stack((t, pr[:-1], rc[:-1])), delimiter=",", header="threshold,precision,recall")
    return dict(threshold=float(cutoff), precision=p, recall=r, f1=f,
                confusion=confusion_matrix(y, predictions).tolist(), **rank_metrics(test, scores))


def run(rows, out, source):
    parts, dropped = prepare(rows)
    out.mkdir(parents=True, exist_ok=True)
    train, validation, test = (parts[k] for k in ("train", "validation", "test"))
    meta = dict(version=VERSION, source=source, seed=SEED, sklearn=sklearn.__version__, excluded=dropped,
                counts={k: [len(v), sum(r["label"] for r in v)] for k, v in parts.items()},
                dataset=hashlib.sha256(json.dumps(parts, sort_keys=True).encode()).hexdigest())
    results = {}
    def compare(name, fn):
        results[name] = evaluate(validation, test, fn(validation), fn(test), out / (name+"-pr.csv"))
    for key in ("text", "image"):
        compare(key, lambda rows: [r["features"][key] or 0. for r in rows])
    compare("weighted", lambda rows: [weighted(r["features"]) for r in rows])
    models = {
        "logistic": make_pipeline(StandardScaler(), LogisticRegression(class_weight="balanced", max_iter=1000)),
        "forest": RandomForestClassifier(n_estimators=120, min_samples_leaf=5, class_weight="balanced",
                                         random_state=SEED, n_jobs=1)}
    def matrix(rows):
        return np.array([vector(r["features"]) for r in rows])
    for name, model in models.items():
        model.fit(matrix(train), [r["label"] for r in train])
        compare(name, lambda rows: model.predict_proba(matrix(rows))[:, 1])
        path = out / (name+"-"+VERSION+".joblib")
        joblib.dump(dict(meta=meta, fields=FIELDS, estimator=model, threshold=results[name]["threshold"]), path)
        np.testing.assert_allclose(joblib.load(path)["estimator"].predict_proba(matrix(test)),
                                   model.predict_proba(matrix(test)))
    report = json.dumps(dict(meta=meta, results=results), indent=2, allow_nan=False)
    (out / "evaluation.json").write_text(report)
    print(report)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument("--synthetic", action="store_true")
    mode.add_argument("--input", type=Path)
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    records = synthetic() if args.synthetic else map(json.loads, args.input.read_text().splitlines())
    run(records, args.out, "synthetic" if args.synthetic else "reviewed")
