/**
 * Mojang profile lookup. Outbound-only HTTPS; no key, no state.
 *
 * The public API returns an undashed UUID. Minecraft's whitelist.json stores a
 * dashed UUID, so we expose both forms — the bot whitelists by name but confirms
 * by the dashed UUID that appears in whitelist.json.
 */

export interface MojangProfile {
  /** Canonical Mojang capitalization of the name. */
  name: string;
  /** Undashed 32-char UUID as returned by the API. */
  uuid: string;
  /** Dashed 36-char UUID as written into whitelist.json. */
  dashedUuid: string;
}

const PROFILE_URL = 'https://api.mojang.com/users/profiles/minecraft/';

/** Insert dashes into an undashed 32-char UUID (8-4-4-4-12). */
export function dashUuid(undashed: string): string {
  const s = undashed.replace(/-/g, '').toLowerCase();
  if (!/^[0-9a-f]{32}$/.test(s)) {
    throw new Error(`Not a 32-char hex UUID: ${undashed}`);
  }
  return `${s.slice(0, 8)}-${s.slice(8, 12)}-${s.slice(12, 16)}-${s.slice(16, 20)}-${s.slice(20)}`;
}

/** Basic client-side sanity check before we spend an HTTP call. */
export function isPlausibleName(name: string): boolean {
  return /^[A-Za-z0-9_]{3,16}$/.test(name);
}

/**
 * Resolve a Minecraft name to its profile. Returns null when Mojang has no such
 * player (HTTP 404 / 204). Throws on transport or unexpected-status errors so the
 * caller can distinguish "no such player" (tell the user) from "try again later".
 */
export async function resolveProfile(
  name: string,
  fetchImpl: typeof fetch = fetch,
): Promise<MojangProfile | null> {
  const res = await fetchImpl(PROFILE_URL + encodeURIComponent(name));
  if (res.status === 404 || res.status === 204) return null;
  if (!res.ok) {
    throw new Error(`Mojang lookup failed for "${name}": HTTP ${res.status}`);
  }
  const body = (await res.json()) as { id?: string; name?: string };
  if (!body.id || !body.name) {
    throw new Error(`Mojang returned an unexpected body for "${name}"`);
  }
  return { name: body.name, uuid: body.id, dashedUuid: dashUuid(body.id) };
}
