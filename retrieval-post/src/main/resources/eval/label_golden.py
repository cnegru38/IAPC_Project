import argparse
import csv
import json

from pathlib import Path


HERE = Path(__file__).parent

FIELDS = (
    "doc_id",
    "source",
    "version",
    "checksum",
    "chunk_index"
)


def main():

    parser = argparse.ArgumentParser()

    parser.add_argument(
        "--chunks",
        default=str(HERE / "chunks.csv")
    )

    parser.add_argument(
        "--questions",
        default=str(HERE / "golden-questions.json")
    )

    parser.add_argument(
        "--output",
        default=str(HERE / "golden-set.json")
    )

    args = parser.parse_args()

    with open(
        args.chunks,
        encoding="utf-8-sig",
        newline=""
    ) as handle:

        chunks = list(csv.DictReader(handle))

    if not chunks or any(
        not row.get(field)
        for row in chunks
        for field in FIELDS
    ):

        raise SystemExit(
            "No valid stored chunks."
        )

    questions = json.loads(
        Path(args.questions).read_text(
            encoding="utf-8"
        )
    )

    print(
        f"Loaded {len(chunks)} stored chunks."
    )

    def display(ids):

        for i in ids:

            row = chunks[i - 1]

            print(
                f"\n[{i}] "
                f"{row['source']} | "
                f"version {row['version']} | "
                f"chunk_index={row['chunk_index']}"
            )

            print(row["content"])

    golden = []

    for question in questions:

        print(
            "\nQUESTION:",
            question["query"]
        )

        print(
            "Evidence to look for:",
            question["expectedEvidence"]
        )

        terms = [
            x.casefold()
            for x in question.get(
                "suggestionTerms", []
            )
        ]

        suggested = [

            i

            for i, row in enumerate(chunks, 1)

            if any(
                term in " ".join(
                    row["content"].casefold().split()
                )
                for term in terms
            )
        ]

        print(
            "Suggested chunks:",
            suggested
        )

        display(suggested)

        while True:

            choice = input(
                "Relevant chunk numbers "
                "(e.g. 2,4), "
                "'all', 'view 3', or 'skip': "
            ).strip()

            if choice.lower() == "all":

                display(
                    range(1, len(chunks) + 1)
                )

                continue

            if choice.lower().startswith("view "):

                try:

                    indexes = [
                        int(x)
                        for x in choice[5:]
                        .replace(",", " ")
                        .split()
                    ]

                    if (
                        not indexes
                        or any(
                            i < 1 or i > len(chunks)
                            for i in indexes
                        )
                    ):

                        raise ValueError()

                    display(indexes)

                except ValueError:

                    print("Invalid chunk numbers.")

                continue

            if choice.lower() == "skip":

                break

            try:

                indexes = list(
                    dict.fromkeys(
                        int(x)
                        for x in choice
                        .replace(",", " ")
                        .split()
                    )
                )

                if (
                    not indexes
                    or any(
                        i < 1 or i > len(chunks)
                        for i in indexes
                    )
                ):

                    raise ValueError()

            except ValueError:

                print(
                    "Enter valid chunk numbers."
                )

                continue

            labels = []

            for i in indexes:

                metadata = {
                    field: chunks[i - 1][field]
                    for field in FIELDS
                }

                metadata["chunk_index"] = int(
                    metadata["chunk_index"]
                )

                labels.append(metadata)

            golden.append({
                "query": question["query"],
                "relevantChunks": labels
            })

            break

        Path(args.output).write_text(
            json.dumps(
                golden,
                ensure_ascii=False,
                indent=2
            ) + "\n",
            encoding="utf-8"
        )

    print(
        f"Saved {len(golden)} questions "
        f"to {args.output}"
    )


if __name__ == "__main__":

    main()