#!/usr/bin/env python3
# Self-contained (no deps) Minecraft region -> structure inventory scanner.
# Reads chunk NBT 'structures.starts', counts each structure + records rough block coords.
import sys, os, glob, zlib, gzip, struct, io, json
from collections import defaultdict

def read_nbt(b):
    p=[0]
    def u1(): v=b[p[0]]; p[0]+=1; return v
    def u2(): v=struct.unpack('>H',b[p[0]:p[0]+2])[0]; p[0]+=2; return v
    def i2(): v=struct.unpack('>h',b[p[0]:p[0]+2])[0]; p[0]+=2; return v
    def i4(): v=struct.unpack('>i',b[p[0]:p[0]+4])[0]; p[0]+=4; return v
    def i8(): v=struct.unpack('>q',b[p[0]:p[0]+8])[0]; p[0]+=8; return v
    def f4(): v=struct.unpack('>f',b[p[0]:p[0]+4])[0]; p[0]+=4; return v
    def f8(): v=struct.unpack('>d',b[p[0]:p[0]+8])[0]; p[0]+=8; return v
    def s():
        n=u2(); v=b[p[0]:p[0]+n].decode('utf-8','replace'); p[0]+=n; return v
    def payload(t):
        if t==1: return struct.unpack('>b',bytes([u1()]))[0]
        if t==2: return i2()
        if t==3: return i4()
        if t==4: return i8()
        if t==5: return f4()
        if t==6: return f8()
        if t==7: n=i4(); v=b[p[0]:p[0]+n]; p[0]+=n; return v
        if t==8: return s()
        if t==9:
            it=u1(); n=i4(); return [payload(it) for _ in range(n)]
        if t==10:
            d={}
            while True:
                tt=u1()
                if tt==0: break
                nm=s(); d[nm]=payload(tt)
            return d
        if t==11: n=i4(); v=[i4() for _ in range(n)]; return v
        if t==12: n=i4(); v=[i8() for _ in range(n)]; return v
        raise ValueError(f"tag {t}")
    t=u1(); s()  # root type + name
    return payload(t)

def scan_region(path, out):
    with open(path,'rb') as f: data=f.read()
    if len(data)<8192: return
    for i in range(1024):
        off,cnt=struct.unpack('>I',b'\0'+data[i*4:i*4+3])[0], data[i*4+3]
        if off==0: continue
        start=off*4096
        if start+5>len(data): continue
        ln=struct.unpack('>i',data[start:start+4])[0]; comp=data[start+4]
        raw=data[start+5:start+4+ln]
        try:
            if comp==1: raw=gzip.decompress(raw)
            elif comp==2: raw=zlib.decompress(raw)
        except Exception: continue
        try: nbt=read_nbt(raw)
        except Exception: continue
        st=nbt.get('structures') or {}
        starts=st.get('starts') or {}
        for sid,sd in starts.items():
            if not isinstance(sd,dict): continue
            if sd.get('id','minecraft:INVALID')=='minecraft:INVALID': continue
            cx=sd.get('ChunkX'); cz=sd.get('ChunkZ')
            if cx is None or cz is None: continue
            out[sid].append((cx*16, cz*16))

def main():
    regdir=sys.argv[1]
    out=defaultdict(list)
    regs=glob.glob(os.path.join(regdir,'*.mca'))
    for i,r in enumerate(regs):
        scan_region(r,out)
    total=sum(len(v) for v in out.values())
    print(f"# scanned {len(regs)} region files, {total} structures\n")
    for sid in sorted(out, key=lambda k:-len(out[k])):
        locs=out[sid]
        print(f"{len(locs):4d}  {sid}")
    # also dump json with locations
    json.dump({k:v for k,v in out.items()}, open('/tmp/struct_inventory.json','w'))
    print("\n# per-structure locations written to /tmp/struct_inventory.json")

main()
