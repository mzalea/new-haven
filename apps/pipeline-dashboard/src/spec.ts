// The pipeline definition and the pure functions that derive controls, the
// client view, and trigger authorization from it.
import type { ClientSpec, ControlConfig, Lane, Spec, Step } from "./types.ts";
import {
  BETA_CONTAINER,
  GH_REPO,
  PACK_HOST,
  PROD_CONTAINER,
  PROD_SSH_HOST,
} from "./config.ts";

export const PIPELINE_SPEC: Spec = {
  repo: GH_REPO,
  packHost: PACK_HOST,
  lanes: [
    {
      id: "beta",
      title: "Beta",
      refName: "automatic from main",
      desiredKey: "main",
      desired: { ref: "main", branch: "main" },
      runtime: {
        kind: "local",
        container: BETA_CONTAINER,
        markerPath: "server/beta/data/.newhaven-deploy.json",
        failurePath: "server/beta/data/.newhaven-handoff-failure.json",
        progressPath: "server/beta/data/.newhaven-handoff-progress.json",
      },
      client: { baseUrl: `${PACK_HOST}/beta` },
      steps: [
        { kind: "source", title: "Source" },
        {
          kind: "stage", role: "check", title: "Checks", display: "CI",
          control: "ci", controlLabel: "CI",
          requiredLabels: ["self-hosted", "nh-build"], workflow: "CI",
        },
        {
          kind: "stage", role: "server", title: "Deploy", display: "Beta Handoff: Server",
          control: "deploy-beta", controlLabel: "Deploy Beta",
          requiredLabels: ["self-hosted", "nh-beta"], workflow: "Deploy Beta",
        },
        { kind: "server", title: "Server" },
        {
          kind: "client", role: "client", title: "Client pack", display: "Beta Handoff: Client",
          control: "publish-beta-client", controlLabel: "Publish Beta Client",
          requiredLabels: ["self-hosted", "nh-beta"], workflow: "Deploy Beta",
        },
      ],
    },
    {
      id: "prod",
      title: "Production",
      refName: "promoted to release/prod",
      desiredKey: "prod",
      desired: { ref: "release/prod", branch: "release/prod" },
      runtime: {
        kind: "remote",
        sshHost: PROD_SSH_HOST,
        container: PROD_CONTAINER,
        markerPath: "/opt/new-haven/server/data/.newhaven-deploy.json",
        failurePath: "/opt/new-haven/server/data/.newhaven-handoff-failure.json",
        progressPath: "/opt/new-haven/server/data/.newhaven-handoff-progress.json",
      },
      client: { baseUrl: PACK_HOST },
      steps: [
        { kind: "source", title: "Source" },
        {
          kind: "stage", role: "server", title: "Deploy", display: "Prod Handoff: Server",
          control: "deploy-prod", controlLabel: "Deploy Prod",
          requiredLabels: ["self-hosted", "nh-prod"], workflow: "Deploy Prod",
        },
        { kind: "server", title: "Server" },
        {
          kind: "client", role: "client", title: "Client pack", display: "Prod Handoff: Client",
          control: "publish-prod-client", controlLabel: "Publish Prod Client",
          requiredLabels: ["self-hosted", "nh-prod"], workflow: "Deploy Prod",
        },
        { kind: "players", title: "Players" },
      ],
    },
  ],
  promotion: { label: "Captain promotes the approved main commit" },
  // Controls the trigger route rejects; prod reaches production only via Promote.
  triggerDenylist: ["deploy-prod", "publish-prod-client"],
};

// Flat pipeline.stages order per lane: check, client, server.
export const STAGE_ROLE_RANK: Record<string, number> = { check: 0, client: 1, server: 2 };

export function controlBearingSteps(lane: Lane): Step[] {
  return lane.steps
    .filter((step) => step.control)
    .sort((a, b) => (STAGE_ROLE_RANK[a.role ?? ""] ?? 99) - (STAGE_ROLE_RANK[b.role ?? ""] ?? 99));
}

/** {controlId: {label, requiredLabels}} for the block gate and runner-health checks. */
export function deriveControls(spec: Spec): Record<string, ControlConfig> {
  const controls: Record<string, ControlConfig> = {};
  for (const lane of spec.lanes) {
    for (const step of lane.steps) {
      if (step.control) {
        controls[step.control] = {
          label: step.controlLabel ?? step.control,
          requiredLabels: [...(step.requiredLabels ?? [])],
        };
      }
    }
  }
  return controls;
}

export function controlWorkflow(spec: Spec, control: string): string | null {
  for (const lane of spec.lanes) {
    for (const step of lane.steps) {
      if (step.control === control) return step.workflow ?? null;
    }
  }
  return null;
}

export function controlBranch(spec: Spec, control: string): string | null {
  for (const lane of spec.lanes) {
    for (const step of lane.steps) {
      if (step.control === control) return lane.desired.branch;
    }
  }
  return null;
}

export interface TriggerDecision {
  allowed: boolean;
  status: number;
  error: string | null;
}
/** Authorize a UI trigger. Unknown -> 404; denylisted (prod) -> 403. */
export function triggerDecision(spec: Spec, control: string): TriggerDecision {
  if (!(control in deriveControls(spec))) return { allowed: false, status: 404, error: "unknown control" };
  if (spec.triggerDenylist.includes(control)) {
    return { allowed: false, status: 403, error: `${control} is not triggerable from the dashboard` };
  }
  return { allowed: true, status: 200, error: null };
}

/** Trimmed spec for the page; omits infra. */
export function clientSpecView(spec: Spec): ClientSpec {
  return {
    lanes: spec.lanes.map((lane) => ({
      id: lane.id,
      title: lane.title,
      refName: lane.refName,
      desiredKey: lane.desiredKey,
      ref: lane.desired.ref,
      steps: lane.steps.map((step) => {
        const view: ClientSpec["lanes"][number]["steps"][number] = { kind: step.kind, title: step.title };
        if (step.display !== undefined) view.display = step.display;
        if (step.control !== undefined) view.control = step.control;
        if (step.role !== undefined) view.role = step.role;
        return view;
      }),
    })),
    promotion: spec.promotion,
    triggerDenylist: [...spec.triggerDenylist],
  };
}
