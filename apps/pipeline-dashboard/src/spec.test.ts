import { test } from "node:test";
import assert from "node:assert/strict";
import {
  PIPELINE_SPEC,
  clientSpecView,
  controlBearingSteps,
  deriveControls,
  triggerDecision,
} from "./spec.ts";

test("deriveControls yields the five canonical controls in order", () => {
  const controls = deriveControls(PIPELINE_SPEC);
  assert.deepEqual(Object.keys(controls), [
    "ci",
    "deploy-beta",
    "publish-beta-client",
    "deploy-prod",
    "publish-prod-client",
  ]);
  assert.deepEqual(controls["deploy-beta"], { label: "Deploy Beta", requiredLabels: ["self-hosted", "nh-beta"] });
  assert.deepEqual(controls["ci"]!.requiredLabels, ["self-hosted", "nh-build"]);
});

test("control-bearing steps reproduce the flat stage order", () => {
  const tuples: Array<[string, string, string]> = [];
  for (const lane of PIPELINE_SPEC.lanes) {
    for (const step of controlBearingSteps(lane)) {
      tuples.push([step.display!, step.workflow!, lane.desired.branch]);
    }
  }
  assert.deepEqual(tuples, [
    ["CI", "CI", "main"],
    ["Beta Handoff: Client", "Deploy Beta", "main"],
    ["Beta Handoff: Server", "Deploy Beta", "main"],
    ["Prod Handoff: Client", "Deploy Prod", "release/prod"],
    ["Prod Handoff: Server", "Deploy Prod", "release/prod"],
  ]);
});

test("clientSpecView omits infrastructure but keeps what the renderer needs", () => {
  const view = JSON.stringify(clientSpecView(PIPELINE_SPEC));
  for (const secret of ["sshHost", "container", "markerPath", "failurePath", "progressPath", "mzalea-mc", "new-haven-beta", "workflow"]) {
    assert.equal(view.includes(secret), false, `must not leak ${secret}`);
  }
  for (const needed of ["beta", "prod", "Client pack", "publish-beta-client", "promotion"]) {
    assert.equal(view.includes(needed), true, `must expose ${needed}`);
  }
});

test("triggerDecision gates prod but allows build and beta", () => {
  for (const control of ["ci", "deploy-beta", "publish-beta-client"]) {
    const decision = triggerDecision(PIPELINE_SPEC, control);
    assert.equal(decision.allowed, true, control);
    assert.equal(decision.status, 200);
  }
  for (const control of ["deploy-prod", "publish-prod-client"]) {
    const decision = triggerDecision(PIPELINE_SPEC, control);
    assert.equal(decision.allowed, false, control);
    assert.equal(decision.status, 403);
    assert.equal(decision.error?.includes(control), true);
  }
  const unknown = triggerDecision(PIPELINE_SPEC, "nonsense");
  assert.equal(unknown.allowed, false);
  assert.equal(unknown.status, 404);
});
