#!/usr/bin/env python3
"""Compile-time Java stubs of the Sony classes the app uses, generated from OpenMemories-Framework's Jasmin
signatures (their assembler is not packaged by Debian). Nothing generated here goes into the APK."""
import sys, os, re, glob
src,dst=sys.argv[1:3]
WANT=['com/sony/scalar/hardware/CameraEx','com/sony/scalar/hardware/CameraSequence','com/sony/scalar/hardware/DeviceMemory','com/sony/scalar/hardware/DeviceBuffer','com/sony/scalar/hardware/avio/DisplayManager','com/sony/wifi/direct/DirectManager','com/sony/wifi/direct/DirectConfiguration','com/sony/scalar/sysutil/ScalarInput','com/sony/scalar/sysutil/KeyStatus','com/sony/scalar/sysutil/didep/Gpelibrary']
C={}
for w in WANT:
    for f in glob.glob(src+'/'+w+'.j')+glob.glob(src+'/'+glob.escape(w)+'$*.j'):
        t=open(f).read(); n=f[len(src)+1:-2]; C[n]=t
P=dict(Z='boolean',I='int',V='void',J='long',B='byte',S='short',F='float',D='double',C='char')
def ty(s):
    a=0
    while s[0]=='[': a+=1; s=s[1:]
    if s[0]=='L':
        n=s[1:-1]
        if not (n in C or n.startswith(('java/','android/'))) or n=='android/net/wifi/IWifiManager': raise KeyError(n)          # hidden in the SDK
        b=n.replace('/','.').replace('$','.')
    else: b=P[s]
    return b+'[]'*a
def emit(n,top):
    t=C[n]; iface=re.search(r'^\.interface|^\.class.* interface ',t,re.M); body=[]
    for m in re.finditer(r'^\.field public (static )?(final )?(?:enum )?(\S+) (\S+)(?: = (.*))?$',t,re.M):
        st,fi,name,d,v=m.groups()
        try: tt=ty(d)
        except KeyError: continue
        if fi and v is None: v='null' if d[0] in 'L[' else 'false' if d=='Z' else '0'
        if v is not None and d=='I': v=str(int(v)) if re.fullmatch(r'-?\d+',v.strip()) else '0'
        if v is not None and d not in('I','Ljava/lang/String;') : v='null' if d[0] in 'L[' else 'false' if d=='Z' else '0'
        body.append('public %s%s%s %s%s;'%('static ' if st else '','final ' if fi else '',tt,name,' = '+v if v is not None else ''))
    for m in re.finditer(r'^\.method public ((?:\w+ )*)(\w+|<init>)\((.*?)\)(\S+)$',t,re.M):
        mod,name,a,r=m.groups()
        try: args=[ty(x) for x in re.findall(r'\[*(?:L[^;]+;|[ZIVJBSFDC])',a)]; ret=ty(r)
        except KeyError: continue
        al=', '.join('%s a%d'%(x,i) for i,x in enumerate(args)); mod=' '.join(x for x in mod.split() if x in('static','abstract','final'))
        if name=='<init>': body.append('public %s(%s) {}'%(n.split('/')[-1].split('$')[-1],al))
        elif iface: body.append('%s %s(%s);'%(ret,name,al))
        else: body.append('public %s %s %s(%s) { throw new RuntimeException(); }'%(mod.replace('abstract',''),ret,name,al))
    kids=[k for k in C if k.startswith(n+'$') and '$' not in k[len(n)+1:]]
    up=re.search(r'^\.super (\S+)',t,re.M); up=' extends '+up.group(1).replace('/','.').replace('$','.') if up and up.group(1) in C else ''
    return 'public %s%s %s%s {\n%s\n%s}\n'%('' if top else 'static ','interface' if iface else 'class',n.split('/')[-1].split('$')[-1],up,'\n'.join(dict.fromkeys(body)),''.join(emit(k,False) for k in kids))
for w in WANT:
    if w not in C: continue
    p=os.path.join(dst,w+'.java'); os.makedirs(os.path.dirname(p),exist_ok=True)
    open(p,'w').write('package %s;\n%s'%(os.path.dirname(w).replace('/','.'),emit(w,True)))
