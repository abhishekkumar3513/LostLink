import unittest
from train import synthetic, prepare, vector, weighted


class Training(unittest.TestCase):
    def test_split(self):
        data, _ = prepare(synthetic())
        groups = [{r[k] for r in rows for k in ("left", "right")} for rows in data.values()]
        self.assertEqual(sum(map(len, groups)), len(set.union(*groups)))
        self.assertEqual(len(set.union(*groups)), 600)

    def test_validation(self):
        row = next(synthetic())
        with self.assertRaisesRegex(ValueError, "Duplicate"):
            prepare([row, row])
        row["features"]["image"] = float("nan")
        with self.assertRaisesRegex(ValueError, "numeric"):
            prepare([row])

    def test_missing(self):
        features = dict.fromkeys(next(synthetic())["features"])
        features["text"] = .6
        self.assertAlmostEqual(weighted(features), .6)
        self.assertNotEqual(vector(features), vector(dict(features, image=0)))
