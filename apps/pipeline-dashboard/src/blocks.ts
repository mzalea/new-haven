// Pipeline block state: written here, read by scripts/check-pipeline-block.py.
// On-disk shape: { schema_version: 1, blocks: { <control>: { blocked, reason, updated_at } } }.
import { chmodSync, existsSync, mkdirSync, readFileSync, renameSync, writeFileSync } from "node:fs";
import { dirname } from "node:path";
import type { BlockEntry, Spec } from "./types.ts";
import { BLOCKS_PATH } from "./config.ts";
import { deriveControls, PIPELINE_SPEC } from "./spec.ts";
import { nowUtc } from "./evaluate.ts";

export function loadPipelineBlocks(path = BLOCKS_PATH): Record<string, BlockEntry> {
  if (!existsSync(path)) return {};
  let payload: unknown;
  try {
    payload = JSON.parse(readFileSync(path, "utf-8"));
  } catch (err) {
    throw new Error(`cannot read pipeline block state: ${err instanceof Error ? err.message : String(err)}`);
  }
  const blocks =
    payload && typeof payload === "object" ? (payload as { blocks?: unknown }).blocks : null;
  if (!blocks || typeof blocks !== "object") {
    throw new Error("pipeline block state has no blocks object");
  }
  return blocks as Record<string, BlockEntry>;
}

/** Set/clear a stage block, written atomically. Rejects unknown control ids. */
export function setPipelineBlock(
  stage: string,
  blocked: boolean,
  reason: string,
  path = BLOCKS_PATH,
  spec: Spec = PIPELINE_SPEC,
): BlockEntry {
  if (!(stage in deriveControls(spec))) throw new Error(`unknown pipeline stage: ${stage}`);
  const blocks = loadPipelineBlocks(path);
  const entry: BlockEntry = {
    blocked,
    reason: blocked ? reason.trim() : "",
    updated_at: nowUtc(),
  };
  blocks[stage] = entry;
  mkdirSync(dirname(path), { recursive: true });
  const tmp = `${path}.tmp`;
  writeFileSync(tmp, `${JSON.stringify({ schema_version: 1, blocks }, null, 2)}\n`, { encoding: "utf-8", mode: 0o600 });
  chmodSync(tmp, 0o600);
  renameSync(tmp, path);
  return entry;
}
