#!/usr/bin/env python3
import hashlib,json,os,pathlib,subprocess,sys,tempfile
from apk_delta import make,apply,sha
repo,tag,code,version,apk=sys.argv[1:];code=int(code);apk=pathlib.Path(apk);out=apk.parent;target=apk.read_bytes()
def gh(*args):return subprocess.check_output(['gh',*args],text=True)
def asset(path):return {'name':path.name,'size':path.stat().st_size,'sha256':sha(path.read_bytes())}
manifest={'schema':1,'versionCode':code,'versionName':version,'package':'com.videomerge.android','apk':asset(apk),'patches':[]}
releases=json.loads(gh('release','list','--repo',repo,'--limit','15','--json','tagName,isDraft,isPrerelease'))
for r in [r for r in releases if not r['isDraft'] and not r['isPrerelease'] and r['tagName']!=tag][:5]:
    with tempfile.TemporaryDirectory() as d:
        d=pathlib.Path(d)
        try:gh('release','download',r['tagName'],'--repo',repo,'--pattern','update.json','--pattern','VideoMerge.apk','--dir',str(d))
        except subprocess.CalledProcessError:continue
        meta=json.loads((d/'update.json').read_text());old=(d/'VideoMerge.apk').read_bytes()
        if meta.get('schema')!=1 or meta.get('package')!=manifest['package'] or meta['versionCode']>=code or sha(old)!=meta['apk']['sha256']:continue
        patch=make(old,target)
        if apply(old,patch)!=target:raise RuntimeError('Patch round trip failed')
        if len(patch)>=len(target)*0.9:continue
        p=out/f"from-{meta['versionCode']}-to-{code}.vmd";p.write_bytes(patch)
        manifest['patches'].append(dict(asset(p),baseVersionCode=meta['versionCode'],baseSha256=sha(old)))
(out/'update.json').write_text(json.dumps(manifest,indent=2)+'\n')
