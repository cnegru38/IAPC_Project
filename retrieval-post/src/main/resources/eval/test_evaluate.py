import unittest

from evaluate import key, metrics


def candidate(index):

    return {

        "metadata": {

            "doc_id": "pdf1",

            "source": "pdf1.pdf",

            "version": 1,

            "checksum": "test-only",

            "chunk_index": index
        }
    }


class EvaluationMetricsTest(unittest.TestCase):

    def test_baseline_and_reranked(self):

        relevant = {

            key(candidate(3)),

            key(candidate(4))
        }

        self.assertEqual(

            (1 / 3, 0.5),

            metrics(
                [
                    candidate(1),
                    candidate(2),
                    candidate(3)
                ],
                relevant,
                3
            )
        )

        self.assertEqual(

            (1.0, 1.0),

            metrics(
                [
                    candidate(3),
                    candidate(4),
                    candidate(1)
                ],
                relevant,
                3
            )
        )

    def test_empty(self):

        self.assertEqual(

            (0.0, 0.0),

            metrics(
                [],
                {key(candidate(1))},
                5
            )
        )

    def test_cutoff(self):

        self.assertEqual(

            (0.0, 0.0),

            metrics(
                [
                    candidate(2),
                    candidate(1)
                ],
                {key(candidate(1))},
                1
            )
        )


if __name__ == "__main__":

    unittest.main()