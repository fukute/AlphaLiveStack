#!/usr/bin/env python3
"""Is AlphaLiveStack.apk something Android 2.3.7 can load? Checks what a newer toolchain could silently change."""
import struct, sys, zipfile
z=zipfile.ZipFile(sys.argv[1] if len(sys.argv)>1 else 'AlphaLiveStack.apk'); names=z.namelist()
def need(ok,what):
    print(('ok   ' if ok else 'FAIL ')+what)
    if not ok: need.bad=True
need.bad=False
need(z.read('classes.dex')[:8]==b'dex\n035\0','dex format 035')
need({n for n in names if n.startswith('lib/')}=={'lib/armeabi/liblivestack.so'},'one library, in lib/armeabi')
need(any(n.startswith('META-INF/') and n.endswith('.RSA') for n in names),'signed with the v1 scheme')
b=z.read('lib/armeabi/liblivestack.so'); H=struct.unpack_from('<16sHHIIIIIHHHHHH',b)
need(b[:6]==b'\x7fELF\x01\x01' and H[2]==40 and not H[7]&0x400,'32-bit ARM, not the hard-float ABI')
ph=[struct.unpack_from('<8I',b,H[5]+i*H[9]) for i in range(H[10])]; load=[p for p in ph if p[0]==1]
need(len(load)==2 and load[0][2]==0 and all(p[7]==4096 for p in load),'two segments with 4 KB pages')
off=lambda v: next(v-p[2]+p[1] for p in load if p[2]<=v<p[2]+p[4])
dyn=next(p for p in ph if p[0]==2); D={}
for i in range(0,dyn[4],8):
    t,v=struct.unpack_from('<II',b,dyn[1]+i)
    if t==0: break
    D.setdefault(t,[]).append(v)
S=off(D[5][0]); st=lambda o: b[S+o:b.index(b'\0',S+o)].decode()
need([st(v) for v in D[1]]==['libc.so'],'needs libc.so only')
need(4 in D and not set(D)&{0x6ffffef5,36,22},'old hash table, no packed or text relocations')
types={struct.unpack_from('<II',b,off(D[a][0])+i)[1]&255 for a,n in ((17,18),(23,2)) if a in D for i in range(0,D[n][0],8)}
need(types<={2,21,22,23},'relocation types %s'%sorted(types))
nsym=struct.unpack_from('<II',b,off(D[4][0]))[1]; Y=off(D[6][0]); und=set(); jni=0
for i in range(1,nsym):
    n,v,s,info,o,sh=struct.unpack_from('<IIIBBH',b,Y+16*i)
    if sh==0: und.add(st(n))
    elif st(n).startswith('Java_com_junkski_livestack_Native_'): jni+=1
need(und<={'malloc','free','memset','memcpy','open','close','read','write','lseek','setpriority','syscall','pthread_create','pthread_mutex_lock','pthread_mutex_unlock','pthread_cond_wait','pthread_cond_broadcast'},'imports '+' '.join(sorted(und)))
src=open('src/com/junkski/livestack/Native.java',encoding='utf-8').read().count('static native '); need(jni==src,'%d of %d native methods'%(jni,src))
sys.exit(need.bad)
