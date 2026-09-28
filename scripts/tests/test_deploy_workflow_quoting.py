"""The prod handoff runs as a single-quoted argument to `bash -c`.

Run 35928159446 failed with `syntax error near unexpected token ')'` because a
comment inside that block contained the word "BlueMap's". The apostrophe closed
the quote and the rest of the block stopped being shell. Prod could not deploy
until it was fixed, so the shape of that block is worth a test.
"""
from __future__ import annotations

import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
WORKFLOW = ROOT / ".github" / "workflows" / "deploy-prod.yml"
OPENER = "client-server-handoff.sh prod bash -c '"


def handoff_blocks() -> list[list[str]]:
    """Every handoff block: the full deploy and the client-only publish."""
    lines = WORKFLOW.read_text(encoding="utf-8").splitlines()
    blocks = []
    for start, line in enumerate(lines):
        if OPENER in line:
            end = next(i for i in range(start + 1, len(lines)) if lines[i].strip() == "'")
            blocks.append(lines[start + 1:end])
    return blocks


def handoff_block() -> list[str]:
    return [line for block in handoff_blocks() for line in block]


class HandoffQuotingTests(unittest.TestCase):
    def test_no_apostrophes_in_comments(self) -> None:
        for offset, line in enumerate(handoff_block()):
            if line.strip().startswith("#"):
                self.assertNotIn(
                    "'", line,
                    f"apostrophe in a comment closes the bash -c quote "
                    f"(block line {offset + 1}): {line.strip()}")

    def test_quotes_in_the_block_are_balanced(self) -> None:
        # every legitimate use is the '...' re-quoting idiom, so the count is even
        total = sum(line.count("'") for line in handoff_block())
        self.assertEqual(total % 2, 0, "unbalanced single quotes in the handoff block")

    def test_both_handoffs_are_covered(self) -> None:
        self.assertEqual(len(handoff_blocks()), 2)

    def test_block_parses_as_shell(self) -> None:
        # reconstruct what the runner executes and let bash judge it, with the
        # commands stubbed so nothing can reach out
        for block in handoff_blocks():
            self._parses(block)

    def _parses(self, block: list[str]) -> None:
        body = "\n".join(block)
        script = "ssh() { :; }\nbash() { :; }\n" + body
        with tempfile.NamedTemporaryFile("w", suffix=".sh", delete=False) as handle:
            handle.write(script)
            path = handle.name
        try:
            result = subprocess.run(["bash", "-n", path], capture_output=True, text=True)
            self.assertEqual(result.returncode, 0,
                             f"handoff block is not valid shell: {result.stderr.strip()}")
        finally:
            Path(path).unlink()


if __name__ == "__main__":
    unittest.main()
