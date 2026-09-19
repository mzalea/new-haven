import { test } from "node:test";
import assert from "node:assert/strict";
import { collectDesiredAndPipeline, collectPromotion } from "./collect.ts";
import { GitHubActionsProvider } from "./github.ts";
import { PIPELINE_SPEC } from "./spec.ts";
import type { DesiredRef } from "./types.ts";

const ref = (sha: string | null, treeSha: string | null): DesiredRef =>
  ({ sha, treeSha, version: "1", title: "release", committedAt: null });
const staged = [{ sha: "abcd1234", pr: 1, title: "real new change" }];

test("identical trees clear the squash-history count and already-shipped list", async () => {
  const promotion = await collectPromotion(ref("main", "a".repeat(40)), ref("squash", "a".repeat(40)), {
    compare: async () => { assert.fail("identical trees should not query history"); },
  });
  assert.deepEqual(promotion, { behindBy: 0, inSync: true, status: "identical", error: null, staged: [] });
});

test("same commit is in sync even when tree metadata is unavailable", async () => {
  assert.equal((await collectPromotion(ref("same", null), ref("same", null), {
    compare: async () => { assert.fail("same SHA needs no comparison"); },
  })).inSync, true);
});

test("different trees retain genuine forward changes", async () => {
  const promotion = await collectPromotion(ref("main", "a".repeat(40)), ref("prod", "b".repeat(40)), {
    compare: async (base, head) => {
      assert.equal(base, "prod");
      assert.equal(head, "main");
      return { status: "ahead", aheadBy: 1, commits: staged };
    },
  });
  assert.equal(promotion.inSync, false);
  assert.equal(promotion.behindBy, 1);
  assert.deepEqual(promotion.staged, staged);
});

test("divergence does not relabel old ancestry as pending release content", async () => {
  const promotion = await collectPromotion(ref("main", "a".repeat(40)), ref("prod", "b".repeat(40)), {
    compare: async () => ({ status: "diverged", aheadBy: 28, commits: staged }),
  });
  assert.equal(promotion.inSync, false);
  assert.equal(promotion.status, "diverged");
  assert.deepEqual(promotion.staged, []);
});

test("zero ahead and missing trees do not falsely prove matching content", async () => {
  const promotion = await collectPromotion(ref("main", null), ref("prod", null), {
    compare: async () => ({ status: "behind", aheadBy: 0 }),
  });
  assert.equal(promotion.inSync, false);
});

test("missing refs and comparison failures remain unverified", async () => {
  const provider = { compare: async () => { throw new Error("GitHub unavailable"); } };
  const absent = await collectPromotion(ref(null, null), ref("prod", null), provider);
  assert.equal(absent.inSync, null);
  const failed = await collectPromotion(ref("main", null), ref("prod", null), provider);
  assert.equal(failed.inSync, null);
  assert.equal(failed.error, "GitHub unavailable");
});

test("desired-state collection carries GitHub tree metadata into promotion evaluation", async () => {
  class Provider extends GitHubActionsProvider {
    override async refSha(value: string): Promise<string> { return value; }
    override async packVersion(): Promise<string> { return "1"; }
    override async commitMeta() { return { title: "release", date: null, treeSha: "a".repeat(40) }; }
    override async listRuns() { return []; }
  }
  const [desired, , errors] = await collectDesiredAndPipeline(PIPELINE_SPEC, new Provider());
  assert.deepEqual(errors, []);
  for (const lane of PIPELINE_SPEC.lanes) {
    assert.equal(desired[lane.desiredKey]!.treeSha, "a".repeat(40));
  }
});
