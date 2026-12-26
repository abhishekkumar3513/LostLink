# Offline pair ranking

The live recommendation service still uses the weighted Ranker. Version pair-v1 is an offline comparison. A vote never changes ownership, claim status or custody.

## Reproduce the synthetic experiment

From the repository root with the existing ML image run `powershell -NoProfile -ExecutionPolicy Bypass -File scripts/train.ps1`. The script runs three Python unit tests and a one-off Compose container using the ML runtime without downloading models. It writes evaluation.json, five precision-recall CSV files, logistic-pair-v1.joblib and forest-pair-v1.joblib to .local/ranking/synthetic. Each estimator is reloaded and predictions compared to its in-memory version. Only load trusted local joblib files. Standalone versions are pinned in ml-service/ranking/requirements.txt. Use Python 3.11.

Seed 904 creates 600 fictional physical objects. Each lost query has one paired positive and 11 distinct negative objects in its own partition. The generator simulates similarity features, including missing images and overlapping hard negatives. Its distributions depend on the generated label. It uses **no real photographs, human labels, real embedding calls or private account data**. The ranking task starts from these candidate sets, so the evaluation excludes retrieval failures.

## Prepare reviewed data

1. A report owner can choose Same item or Different item on a current recommendation. The server checks ownership, live eligibility, both revisions and the ranked list, then stores a numeric snapshot. One vote per actor, pair and version can be corrected. Conflicting votes are withheld. Unconfirmed suggestions and rejected claims supply no automatic negative label.
2. V9 also saves available pair signals on claim creation, before reservation removes the live vectors. A confirmed recovery linked to a lost report takes precedence over votes. Earlier recoveries without a snapshot cannot supply comparable features.
3. For an authorized local development dataset, run `powershell -NoProfile -ExecutionPolicy Bypass -File scripts/export-feedback.ps1`. The read-only export creates a uniquely named review file under .local/ranking/reviewed. It includes report identifiers, source, numeric features and proposed label. Keep it private. Do not publish or train on unreviewed votes.
4. Review candidate labels, including ambiguous same-model items. Exclude uncertain rows. Manually labeled pairs may use the same schema and origin manual. Assign stable physical-object identifiers to left and right. Use the same identifier across duplicate listings, relistings and any shared photographs. Remove ambiguous images or merge the object group before splitting. Do not reuse a report ID for a different object. Ensure positives share the physical ID and negatives have distinct IDs. The trainer checks declared groups but cannot detect undeclared duplicates without review.
5. Save curated UTF-8 JSON Lines as .local/ranking/reviewed/reviewed.jsonl. Example format only, excluded from the experiment.

```json
{"query":"L-a","candidate":"F-b","left":"bag-1","right":"bag-2","features":{"image":null,"text":0.72,"distance":2.6,"hours":12,"brand":1,"colour":0,"category":1,"attributes":0.5},"label":0,"origin":"manual"}
```

6. Run `powershell -NoProfile -ExecutionPolicy Bypass -File scripts/train.ps1 -Reviewed`. Outputs remain separate. Training rejects duplicates, inconsistent groups, invalid ranges and partitions lacking either class. Use enough examples for every split and ensure test queries have positives and at least three candidates. A real release needs representative hard negatives, verified labels, frozen groups and a fresh held-out evaluation.

## Protocol

A stable SHA-256 bucket of physical ID chooses train, validation or test with a 60/20/20 target. Cross-partition negatives are excluded and counted. Only the eight numeric fields and their missingness indicators enter fitting. Distance is approximate km and hours is signed found minus lost. The trainer applies log1p to distance and signed log1p to time, fills missing values with zero and appends a mask. Scaling is fit on training data for logistic regression. Both estimators use balanced class weights. Random forest uses 120 trees, minimum leaf size five and a fixed seed.

Text-only and image-only use zero for missing scores. Weighted scoring follows default Java coefficients and renormalizes available weights. Binary cutoffs maximize validation F1 independently. Test precision and recall are TP/(TP+FP) and TP/(TP+FN). F1 is their harmonic mean. Ranking sorts descending with candidate ID tie breaks. Precision@3 is relevant hits divided by three, Recall@3 divides by the number of positives, MRR averages reciprocal first relevant rank. These query averages include only queries with at least three candidates and a positive. There is one positive per synthetic query, so maximum Precision@3 is one third.

## Measured synthetic run · 26 December 2026

Training 4,104 pairs with 342 positives. Validation 1,704 with 142 positives. Test 1,392 with 116 positives. All 116 test queries qualified. [Full results and dataset fingerprint](benchmarks/phase9-synthetic.json).

| Method | Cutoff | Precision | Recall | F1 | P@3 | R@3 | MRR | TN, FP, FN, TP |
|---|---:|---:|---:|---:|---:|---:|---:|---|
| text | 0.7248 | 0.3081 | 0.5603 | 0.3976 | 0.2299 | 0.6897 | 0.5868 | 1130, 146, 51, 65 |
| image | 0.8021 | 0.2841 | 0.2155 | 0.2451 | 0.1523 | 0.4569 | 0.4307 | 1213, 63, 91, 25 |
| weighted | 0.6449 | 0.5455 | 0.6724 | 0.6023 | 0.3103 | 0.9310 | 0.7869 | 1211, 65, 38, 78 |
| logistic | 0.8028 | 0.5466 | 0.7586 | 0.6354 | 0.3190 | 0.9569 | 0.8132 | 1203, 73, 28, 88 |
| forest | 0.7020 | 0.7350 | 0.7414 | 0.7382 | 0.3247 | 0.9741 | 0.9141 | 1245, 31, 30, 86 |

Random forest scored highest in this simulation. It is sensitive to assumptions in the synthetic generator. No accuracy claim is made for actual user reports or images. Scores remain ranking information only.
