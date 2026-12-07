import argparse
import json
import statistics
import urllib.parse
import urllib.request

from pathlib import Path


def key(candidate):

    metadata = candidate["metadata"]

    return (
        str(metadata["doc_id"]),
        str(metadata["source"]),
        str(metadata["version"]),
        str(metadata["checksum"]),
        int(metadata["chunk_index"])
    )


def metrics(items, relevant, k):

    ranked = [
        key(candidate)
        for candidate in items[:k]
    ]

    reciprocal_rank = next(

        (
            1 / i

            for i, candidate
            in enumerate(ranked, 1)

            if candidate in relevant
        ),

        0.0
    )

    recall = (
        len(set(ranked) & relevant)
        / len(relevant)
    )

    return reciprocal_rank, recall


def main():

    parser = argparse.ArgumentParser()

    parser.add_argument(
        "--base-url",
        default="http://localhost:8084"
    )

    parser.add_argument(
        "--golden",
        default=str(
            Path(__file__).with_name(
                "golden-set.json"
            )
        )
    )

    parser.add_argument(
        "--output",
        default=str(
            Path(__file__).with_name(
                "evaluation-report.json"
            )
        )
    )

    parser.add_argument(
        "--k",
        type=int,
        default=5
    )

    args = parser.parse_args()

    if args.k < 1:

        raise SystemExit(
            "k must be positive"
        )

    cases = json.loads(
        Path(args.golden).read_text(
            encoding="utf-8"
        )
    )

    if not cases:

        raise SystemExit(
            "Golden set is empty."
        )

    rows = []

    for case in cases:

        relevant = {
            key({"metadata": metadata})
            for metadata
            in case["relevantChunks"]
        }

        if not relevant:

            raise SystemExit(
                "Each question must have relevance labels."
            )

        url = (
            args.base_url
            + "/api/retrieval-post/rerank?"
            + urllib.parse.urlencode({
                "query": case["query"]
            })
        )

        with urllib.request.urlopen(
            url,
            timeout=60
        ) as response:

            data = json.load(response)

        if (
            data["fallbackUsed"]
            or (
                data["retrievedCount"]
                and not data["rerankingApplied"]
            )
        ):

            raise SystemExit(
                "Reranker unavailable. "
                "Evaluation is invalid."
            )

        if len(data["candidates"]) < min(
            args.k,
            len(data["baselineCandidates"])
        ):

            raise SystemExit(
                "Evaluation cutoff exceeds top-k."
            )

        before = metrics(
            data["baselineCandidates"],
            relevant,
            args.k
        )

        after = metrics(

            [
                item["candidate"]
                for item in data["candidates"]
            ],

            relevant,

            args.k
        )

        rows.append({

            "query": case["query"],

            "baselineMRR": before[0],

            "baselineRecall": before[1],

            "rerankedMRR": after[0],

            "rerankedRecall": after[1],

            "latencyMs":
                data["rerankingLatencyMs"],

            "modelVersion":
                data["modelVersion"],

            "candidateCount":
                data["retrievedCount"],

            "relevantInPool": len(
                {
                    key(candidate)
                    for candidate
                    in data["baselineCandidates"]
                } & relevant
            )
        })

    def mean(field):

        return statistics.mean(
            row[field]
            for row in rows
        )

    report = {

        "k": args.k,

        "questions": len(rows),

        "baselineMRR":
            mean("baselineMRR"),

        "rerankedMRR":
            mean("rerankedMRR"),

        "baselineRecall":
            mean("baselineRecall"),

        "rerankedRecall":
            mean("rerankedRecall"),

        "meanAddedRerankingLatencyMs":
            mean("latencyMs"),

        "maxAddedRerankingLatencyMs":
            max(
                row["latencyMs"]
                for row in rows
            ),

        "modelVersion":
            rows[0]["modelVersion"],

        "details": rows
    }

    report["improvementMeasured"] = (

        report["rerankedMRR"]
        > report["baselineMRR"]

        or

        report["rerankedRecall"]
        > report["baselineRecall"]
    )

    Path(args.output).write_text(

        json.dumps(
            report,
            indent=2,
            ensure_ascii=False
        ) + "\n",

        encoding="utf-8"
    )

    print(
        json.dumps(
            {
                k: v
                for k, v in report.items()
                if k != "details"
            },
            indent=2
        )
    )

    if not report["improvementMeasured"]:

        raise SystemExit(
            "No improvement measured. "
            "Task 1 quality criterion not yet met."
        )


if __name__ == "__main__":

    main()