"""Minimal read-only reader for Minecraft region (.mca) files."""
import gzip
import struct
import zlib

import numpy as np


def parse_nbt(buf):
    """Parse one uncompressed NBT document. Long arrays come back as numpy
    arrays; int and byte arrays, floats and doubles are skipped (None)."""
    pos = 0

    def payload(t):
        nonlocal pos
        if t == 1: v = buf[pos]; pos += 1; return v
        if t == 2: v = struct.unpack_from('>h', buf, pos)[0]; pos += 2; return v
        if t == 3: v = struct.unpack_from('>i', buf, pos)[0]; pos += 4; return v
        if t == 4: v = struct.unpack_from('>q', buf, pos)[0]; pos += 8; return v
        if t == 5: pos += 4; return None
        if t == 6: pos += 8; return None
        if t == 7:
            n = struct.unpack_from('>i', buf, pos)[0]; pos += 4 + n; return None
        if t == 8:
            n = struct.unpack_from('>H', buf, pos)[0]; pos += 2
            v = buf[pos:pos + n].decode('utf-8', 'replace'); pos += n; return v
        if t == 9:
            et = buf[pos]; n = struct.unpack_from('>i', buf, pos + 1)[0]; pos += 5
            return [payload(et) for _ in range(n)]
        if t == 10:
            d = {}
            while True:
                tt = buf[pos]; pos += 1
                if tt == 0: return d
                n = struct.unpack_from('>H', buf, pos)[0]; pos += 2
                name = buf[pos:pos + n].decode('utf-8', 'replace'); pos += n
                d[name] = payload(tt)
        if t == 11:
            n = struct.unpack_from('>i', buf, pos)[0]; pos += 4 + 4 * n; return None
        if t == 12:
            n = struct.unpack_from('>i', buf, pos)[0]; pos += 4
            v = np.frombuffer(buf, dtype='>u8', count=n, offset=pos); pos += 8 * n; return v
        raise ValueError('unknown NBT tag %d' % t)

    t = buf[0]; n = struct.unpack_from('>H', buf, 1)[0]; pos = 3 + n
    return payload(t)


def unpack(longs, bits, count):
    """Unpack a 1.16+ packed long array (entries do not span longs)."""
    per = 64 // bits
    a = longs.astype(np.uint64)
    shifts = np.arange(per, dtype=np.uint64) * np.uint64(bits)
    out = (a[:, None] >> shifts[None, :]) & np.uint64((1 << bits) - 1)
    return out.reshape(-1)[:count].astype(np.int64)


def section_blocks(sec):
    """(palette names, 4096 indices or None when the section is one block)."""
    bs = sec.get('block_states')
    if not bs: return None, None
    names = [p['Name'] for p in bs.get('palette') or []]
    data = bs.get('data')
    if data is None or len(names) == 1: return names, None
    return names, unpack(data, max(4, (len(names) - 1).bit_length()), 4096)


def section_biomes(sec):
    """(palette, 64 indices or None when the section is one biome)."""
    b = sec.get('biomes')
    if not b: return ['?'], None
    pal = b.get('palette') or ['?']
    data = b.get('data')
    if data is None or len(pal) == 1: return pal, None
    return pal, unpack(data, max(1, (len(pal) - 1).bit_length()), 64)


def iter_chunks(path):
    """Yield (chunk_nbt, None) per readable chunk and (None, reason) per
    unreadable one, so callers can count failures instead of hiding them."""
    with open(path, 'rb') as f:
        raw = f.read()
    if len(raw) < 8192: return
    for i in range(1024):
        off = struct.unpack_from('>I', raw, i * 4)[0]
        if off >> 8 == 0: continue
        p = (off >> 8) * 4096
        try:
            ln, comp = struct.unpack_from('>IB', raw, p)
            body = raw[p + 5:p + 4 + ln]
            if comp & 0x80: yield None, 'external .mcc chunk'; continue
            if comp == 2: d = zlib.decompress(body)
            elif comp == 1: d = gzip.decompress(body)
            elif comp == 3: d = body
            else: yield None, 'compression %d' % comp; continue
            yield parse_nbt(d), None
        except (struct.error, zlib.error, OSError, ValueError, IndexError, KeyError) as e:
            yield None, '%s: %s' % (type(e).__name__, e)
