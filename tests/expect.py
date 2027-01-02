"""The harness log against what make_arw.py drew: drift, rotation, a satellite (6), a cloud (8), a meridian flip (15), no stars (16)."""
import re,sys
import numpy as np
T=np.load('out/sim/truth.npy'); bad=0; last=None
if not re.search('reload wrong tag -5, right tag 0$',open(sys.argv[1]).read(),re.M): sys.exit('the dark does not come back')
rows=[l for l in open(sys.argv[1]) if ' load ' in l and ' stack ' in l]
if len(rows)!=16: sys.exit('expected 16 frames, got %d'%len(rows))
for l in rows:
    n=[float(x) for x in re.findall(r'-?\d+\.?\d*',l)]; i=int(n[0]); res=int(n[2]); want={8:(10,12),16:(10,)}.get(i,(0,))
    dx,dy,rot=n[9],n[10],n[11]; ang,tx,ty=T[i-1]
    ok=res in want
    if want==(0,) and i<15: ok=ok and abs(dx-tx)<1.5 and abs(dy-ty)<1.5 and abs(rot-ang)<.05
    if i==15: ok=ok and abs(rot-ang)<.05
    bad+=not ok
    if not ok: print('WRONG',l.strip(),'| true',ang,tx,ty)
print('%d frames, %d wrong'%(len(rows),bad)); sys.exit(bad>0)
