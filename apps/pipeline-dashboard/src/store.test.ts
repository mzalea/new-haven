import { test } from "node:test";
import assert from "node:assert/strict";
import type { ServerPerformance, SparkMetrics } from "./types.ts";
import { performanceError, sparkError } from "./evaluate.ts";
import { toSample } from "./store.ts";

const perfWith = (mspt: number | null, tps: number | null): ServerPerformance => ({
  ...performanceError("x"),
  mspt,
  tps,
});

const sparkWith = (): SparkMetrics => ({
  ...sparkError("x"),
  tps: { s5: 19.9, s10: 19.9, m1: 20, m5: 20, m15: 20 },
  tick10s: { min: 0.1, med: 1.2, p95: 49.9, max: 50.1 },
  cpuProcess: { s10: 30, m1: 40, m15: 37 },
  error: null,
});

test("toSample prefers spark's rolling windows over the instant numbers", () => {
  const sample = toSample(perfWith(7.7, 20), sparkWith());
  assert.ok(sample);
  assert.equal(sample.tps, 20); // spark 1m TPS
  assert.equal(sample.med, 1.2); // spark 10s median tick
  assert.equal(sample.p95, 49.9); // spark 10s p95
  assert.equal(sample.cpu, 40); // spark 1m process CPU
  assert.equal(typeof sample.t, "string");
});

test("toSample falls back to instant neoforge numbers before spark replies", () => {
  const sample = toSample(perfWith(7.7, 20), null);
  assert.ok(sample);
  assert.equal(sample.tps, 20);
  assert.equal(sample.med, 7.7);
  assert.equal(sample.p95, null);
  assert.equal(sample.cpu, null);
});

test("toSample returns null when there is nothing to record", () => {
  assert.equal(toSample(perfWith(null, null), sparkError("down")), null);
  assert.equal(toSample(undefined, null), null);
});
