// Executor adapter. Another host implements these methods returning the same
// shapes; those shapes are the contract, not the raw upstream API.
import type {
  CommitMeta,
  Comparison,
  DockerState,
  FetchFn,
  PullRequest,
  RemoteRead,
  RunHandle,
  RunRecord,
  Runner,
  RuntimeSpec,
  ServerPerformance,
  SparkMetrics,
} from "../types.ts";

export interface Provider {
  readonly label: string;
  fetch: FetchFn;
  refSha(ref: string): Promise<string>;
  packVersion(ref: string): Promise<string>;
  commitMeta(sha: string): Promise<CommitMeta>;
  listRuns(limit?: number): Promise<RunRecord[]>;
  listRunners(): Promise<Runner[]>;
  runtimeLocal(container: string): Promise<[DockerState | null, string | null]>;
  runtimeRemote(
    markerPath: string,
    failurePath: string,
    container: string,
    sshHost: string,
  ): Promise<RemoteRead>;
  playerCount(runtime: RuntimeSpec): Promise<[number | null, number | null, string | null]>;
  serverLog(runtime: RuntimeSpec, tail?: number): Promise<[boolean, string]>;
  /** Live health metrics (tps/mspt/cpu/entities/log stalls) for one runtime. */
  serverMetrics(runtime: RuntimeSpec): Promise<ServerPerformance>;
  /** Spark's rolling TPS/tick/CPU windows via the console (slow-polled). */
  sparkMetrics(runtime: RuntimeSpec): Promise<SparkMetrics>;
  runLogs(runId: string): Promise<[boolean, string]>;
  rerun(runId: string): Promise<RunHandle>;
  dispatch(workflow: string, ref: string, inputs: Record<string, string>): Promise<RunHandle>;
  compare(base: string, head: string): Promise<Comparison>;
  /** Move a branch to `sha`; force=false must reject a non fast-forward. */
  updateRef(branch: string, sha: string, force?: boolean): Promise<void>;
  listOpenPrs(): Promise<PullRequest[]>;
  /** Submit an approving review on a PR. */
  approvePr(number: number): Promise<void>;
  /** Squash-merge a PR and delete its branch. */
  mergePr(number: number): Promise<void>;
}
