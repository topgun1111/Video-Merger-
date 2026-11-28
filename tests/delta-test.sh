#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
python3 - "$tmp" <<'PY'
import pathlib,sys,zipfile,random
sys.path.insert(0,'scripts')
from apk_delta import make,apply
p=pathlib.Path(sys.argv[1]);r=random.Random(17);data=r.randbytes(300000)
for name,change in [('old',b'old'),('new',b'new content that shifts the ZIP entries')]:
 with zipfile.ZipFile(p/(name+'.apk'),'w') as z:
  z.writestr('classes.dex',change);z.writestr('lib/arm64-v8a/libffmpeg.so',data);z.writestr('assets/x',change*100)
a=(p/'old.apk').read_bytes();b=(p/'new.apk').read_bytes();delta=make(a,b);assert apply(a,delta)==b and len(delta)<len(b)/10
for invalid in (delta[:-1],delta+b'X',b'X'+delta[1:]):
 try:apply(a,invalid)
 except ValueError:pass
 else:raise AssertionError('Corrupt patch accepted')
(p/'patch.vmd').write_bytes(delta)
print('Python delta round trip and corrupt patch rejection passed; patch',len(delta),'bytes vs',len(b),'bytes')
PY
cat > "$tmp/DeltaTest.java" <<'JAVA'
import com.videomerge.android.ApkDelta;import java.io.*;import java.nio.file.*;
class DeltaTest{public static void main(String[] args)throws Exception{File d=new File(args[0]),a=new File(d,"old.apk"),b=new File(d,"new.apk"),p=new File(d,"patch.vmd"),o=new File(d,"result.apk");ApkDelta.apply(a,p,o,b.length());if(!ApkDelta.sha(b).equals(ApkDelta.sha(o)))throw new AssertionError("Mismatch");try{ApkDelta.apply(a,p,o,b.length()+1);throw new AssertionError("Wrong size accepted");}catch(IOException expected){}System.out.println("Java delta round trip and invalid length rejection passed");}}
JAVA
javac -d "$tmp" app/src/main/java/com/videomerge/android/ApkDelta.java "$tmp/DeltaTest.java"
java -cp "$tmp" DeltaTest "$tmp"
