import { test } from "node:test";
import assert from "node:assert/strict";
import { mkdtempSync, readFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { loadPipelineBlocks, setPipelineBlock } from "./blocks.ts";

test("setPipelineBlock writes the gate-readable shape and round-trips", () => {
  const path = join(mkdtempSync(join(tmpdir(), "nh-blocks-")), "blocks.json");
  setPipelineBlock("deploy-prod", true, "hold for review", path);
  const parsed = JSON.parse(readFileSync(path, "utf-8")) as {
    schema_version: number;
    blocks: Record<string, { blocked: boolean; reason: string }>;
  };
  assert.equal(parsed.schema_version, 1);
  assert.equal(parsed.blocks["deploy-prod"]!.blocked, true);
  assert.equal(parsed.blocks["deploy-prod"]!.reason, "hold for review");
  assert.equal(loadPipelineBlocks(path)["deploy-prod"]!.blocked, true);

  setPipelineBlock("deploy-prod", false, "", path);
  assert.equal(loadPipelineBlocks(path)["deploy-prod"]!.blocked, false);
});

test("setPipelineBlock rejects an unknown stage", () => {
  const path = join(mkdtempSync(join(tmpdir(), "nh-blocks-")), "blocks.json");
  assert.throws(() => setPipelineBlock("nonsense", true, "x", path), /unknown pipeline stage/);
});
