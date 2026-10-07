"""Decode a Dynamic Trees JoCode and measure the tree it describes.

A JoCode is base64; each character holds two 3-bit instructions. 0 to 5 step one block
(down, up, north, south, west, east) and place a branch, 6 starts a fork, 7 returns to
where the fork started. The walk begins on the root soil, so the first step up is the
trunk's first block.
"""
import math

BASE64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
STEP = ((0, -1, 0), (0, 1, 0), (0, 0, -1), (0, 0, 1), (-1, 0, 0), (1, 0, 0))
FORK, RETURN = 6, 7


def instructions(code):
    out = []
    for ch in code:
        i = BASE64.index(ch)          # ValueError on a character outside the alphabet
        out += [i >> 3, i & 7]
    return out


def decode(code):
    """Branch blocks as {(x, y, z): parent position}, with the soil at (0, 0, 0)."""
    instr = instructions(code)
    parent = {}

    def run(cp, pos):
        while cp < len(instr):
            c = instr[cp]
            if c == FORK:
                cp = run(cp + 1, pos)
            elif c == RETURN:
                return cp + 1
            else:
                nxt = (pos[0] + STEP[c][0], pos[1] + STEP[c][1], pos[2] + STEP[c][2])
                parent.setdefault(nxt, pos)
                pos = nxt
                cp += 1
        return cp

    run(0, (0, 0, 0))
    parent.pop((0, 0, 0), None)
    return parent


def measure(code, tapering=0.3, max_radius=8, secondary=2):
    """height: top branch block above the soil. reach: furthest branch from the trunk line,
    in blocks. path: longest walk from the soil to a tip (must fit the family's signal depth).
    tips: branch ends (each one gets a leaf cluster). base_radius: trunk radius the worldgen
    pipe model gives at the base, 8 = one block wide, 24 = three."""
    parent = decode(code)
    if not parent:
        return dict(height=0, reach=0, path=0, tips=0, blocks=0, base_radius=0)
    children = {}
    for p, q in parent.items():
        children.setdefault(q, []).append(p)
    depth, radius = {}, {}
    order = sorted(parent, key=lambda p: -_depth(p, parent, depth))      # tips first
    for p in order:
        kids = children.get(p, [])
        if not kids:
            radius[p] = 1.0
        else:
            r = math.sqrt(sum(radius[k] ** 2 for k in kids)) + tapering * 1.5
            in_trunk = p[0] == 0 and p[2] == 0
            radius[p] = max(secondary, min(r, max_radius if in_trunk else min(max_radius, 8)))
    return dict(height=max(p[1] for p in parent),
                reach=max(max(abs(p[0]), abs(p[2])) for p in parent),
                path=max(depth.values()),
                tips=sum(1 for p in parent if p not in children),
                blocks=len(parent),
                base_radius=int(radius.get((0, 1, 0), 0)))


def _depth(p, parent, memo):
    chain = []
    while p not in memo and p in parent:
        chain.append(p); p = parent[p]
    d = memo.get(p, 0)
    for q in reversed(chain):
        d += 1; memo[q] = d
    return memo.get(chain[0], d) if chain else d
