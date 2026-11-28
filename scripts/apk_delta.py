#!/usr/bin/env python3
"""VMD1 exact binary delta: reuse identical compressed ZIP entry payloads."""
import hashlib, io, json, pathlib, struct, sys, zipfile
MAGIC=b'VMD1'
def sha(b): return hashlib.sha256(b).hexdigest()
def spans(b):
    with zipfile.ZipFile(io.BytesIO(b)) as z:
        for e in z.infolist():
            p=e.header_offset
            if b[p:p+4]!=b'PK\x03\x04': raise ValueError('Invalid ZIP local header')
            n,x=struct.unpack_from('<HH',b,p+26); start=p+30+n+x; end=start+e.compress_size
            if end>len(b): raise ValueError('Invalid ZIP payload')
            if e.compress_size>=256: yield start,end

def make(old,new):
    index={}
    for s,e in spans(old): index[(e-s,sha(old[s:e]))]=s
    out=io.BytesIO(); out.write(MAGIC+struct.pack('>Q',len(new))); cursor=0
    def literal(a,b):
        if b>a: out.write(b'\x01'+struct.pack('>I',b-a)+new[a:b])
    for s,e in sorted(spans(new)):
        if s<cursor: raise ValueError('Overlapping ZIP payloads')
        offset=index.get((e-s,sha(new[s:e])))
        if offset is None: continue
        literal(cursor,s);out.write(b'\x00'+struct.pack('>QI',offset,e-s));cursor=e
    literal(cursor,len(new));out.write(b'\xff');return out.getvalue()
def apply(old,patch):
    inp=io.BytesIO(patch)
    def read(n):
        b=inp.read(n)
        if len(b)!=n: raise ValueError('Truncated patch')
        return b
    if read(4)!=MAGIC: raise ValueError('Bad header')
    size=struct.unpack('>Q',read(8))[0];out=bytearray()
    while True:
        op=read(1)
        if op==b'\xff': break
        if op==b'\x00':
            off,n=struct.unpack('>QI',read(12));
            if off+n>len(old) or len(out)+n>size or n==0: raise ValueError('Bad copy')
            out.extend(old[off:off+n])
        elif op==b'\x01':
            n=struct.unpack('>I',read(4))[0]
            if not n or len(out)+n>size: raise ValueError('Bad literal')
            out.extend(read(n))
        else: raise ValueError('Bad operation')
    if len(out)!=size or inp.read(1): raise ValueError('Bad output size')
    return bytes(out)
if __name__=='__main__':
    old,new,out=map(pathlib.Path,sys.argv[1:]); a,b=old.read_bytes(),new.read_bytes(); p=make(a,b)
    if apply(a,p)!=b: raise RuntimeError('Patch verification failed')
    if len(p)<len(b)*0.9: out.write_bytes(p)
