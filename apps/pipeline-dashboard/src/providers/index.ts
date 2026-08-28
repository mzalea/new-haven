import type { Provider } from "./provider.ts";
import { GitHubActionsProvider } from "./github.ts";

export function makeProvider(kind = "github-actions"): Provider {
  if (kind === "github-actions") return new GitHubActionsProvider();
  throw new Error(`unknown provider: ${kind}`);
}

export type { Provider };
export { GitHubActionsProvider };
