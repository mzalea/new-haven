/**
 * Referral attribution by invite-count diffing — the standard Discord technique.
 * We cache each invite code's use-count; when a member joins, whichever code's
 * count went up (or a newly-vanished single-use code) is the one they used.
 *
 * Attribution ONLY — there is deliberately no reward to the inviter.
 */

export type InviteUses = Map<string, number>;

/**
 * Given the cached use-counts and a fresh snapshot, return the code that was
 * most likely just consumed, or null if it can't be determined unambiguously.
 *
 * A single-use invite disappears from the API list once consumed, so we treat a
 * code that was present before and is now gone as "used" too.
 */
export function diffUsedCode(before: InviteUses, after: InviteUses): string | null {
  const candidates: string[] = [];

  for (const [code, uses] of after) {
    const prev = before.get(code) ?? 0;
    if (uses > prev) candidates.push(code);
  }
  // Single-use codes vanish on use: present before, absent now.
  for (const [code] of before) {
    if (!after.has(code)) candidates.push(code);
  }

  // Only trust an unambiguous single-candidate result. Concurrent joins are rare
  // on a word-of-mouth server; ambiguity yields null (unattributed) rather than a
  // wrong guess.
  return candidates.length === 1 ? candidates[0]! : null;
}

/** Build a use-count map from a collection of {code, uses} pairs. */
export function toUses(invites: Iterable<{ code: string; uses: number | null }>): InviteUses {
  const m: InviteUses = new Map();
  for (const inv of invites) m.set(inv.code, inv.uses ?? 0);
  return m;
}
