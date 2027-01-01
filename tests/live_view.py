#!/usr/bin/env python3
"""Simulated live view: 640x424, 8 bits, noisy, a sky that drifts and turns. `make dir [n]` draws it, `check log` compares the
engine's log and the stack it saved (out/live.fit) with what was drawn."""
import os, re, sys
import numpy as np
W,H,N=640,424,64
def truth(i): return .02*i, .11*i, -.06*i                      # degrees, pixels
def scene():
    r=np.random.default_rng(5); n=90
    return r.uniform(-60,W+60,n), r.uniform(-60,H+60,n), np.minimum(.9,.02*r.pareto(1.1,n)+.02), r.uniform(.6,1.3,(n,3))
def draw(i,st,noise=True,seed=0):
    xs,ys,fl,col=st; a,tx,ty=truth(i); a=np.radians(a); cx,cy=W/2,H/2
    x=np.cos(a)*(xs-cx)-np.sin(a)*(ys-cy)+cx+tx; y=np.sin(a)*(xs-cx)+np.cos(a)*(ys-cy)+cy+ty
    yy,xx=np.mgrid[0:H,0:W].astype(np.float32); im=np.full((H,W,3),.030,np.float32)
    im+=(.012*np.exp(-(((xx-300-tx)/60)**2+((yy-200-ty)/40)**2)))[...,None]*np.array([1.,.25,.35],np.float32)     # a faint red nebula, below the noise of one picture
    for k in range(len(xs)):
        x0,y0=int(x[k]),int(y[k])
        if -5<x0<W+5 and -5<y0<H+5:
            ya,yb,xa,xb=max(0,y0-5),max(0,min(H,y0+7)),max(0,x0-5),max(0,min(W,x0+7))
            im[ya:yb,xa:xb]+=(fl[k]*np.exp(-((xx[ya:yb,xa:xb]-x[k])**2+(yy[ya:yb,xa:xb]-y[k])**2)/2/1.1**2))[...,None]*col[k]
    if noise: r=np.random.default_rng(1000+i+seed); im=im+r.normal(0,1,im.shape)*np.sqrt(im.clip(0)*.004+.0001)
    im=im.clip(0,1); s=np.where(im<=.0031308,im*12.92,1.055*im**(1/2.4)-.055); return (s*255+.5).astype(np.uint8)
if sys.argv[1]=='make':
    d=sys.argv[2]; os.makedirs(d,exist_ok=True); st=scene(); jpg=len(sys.argv)>3
    for i in range(int(sys.argv[3]) if jpg else N):
        im=draw(i,st)
        if jpg:
            from PIL import Image
            Image.fromarray(im).save('%s/%03d.JPG'%(d,i),quality=92)
        else: np.dstack([im,np.full((H,W,1),255,np.uint8)]).tofile('%s/%03d.rgba'%(d,i))
elif sys.argv[1]=='burnt':      # a white lamp over a room that gets darker: must stay white (it once wrapped round to red and black)
    d=sys.argv[2]
    if sys.argv[3]=='make':
        os.makedirs(d,exist_ok=True)
        for i,v in enumerate((120,90,40,20)):
            im=np.random.default_rng(i).normal(v,6,(H,W,4)).clip(0,254).astype(np.uint8); im[150:260,220:420]=255; im.tofile('%s/%03d.rgba'%(d,i))
    else:
        b=open('out/live.ppm','rb').read(); p=np.frombuffer(b,np.uint8,640*480*3,len(b)-640*480*3).reshape(480,640,3)[200:260,250:390]
        print('burnt-out part shows as %s..%s'%(p.reshape(-1,3).min(0),p.reshape(-1,3).max(0))); sys.exit(int(p.min()<230))
else:
    rows=[l for l in open(sys.argv[2]) if l.startswith('live ')]; bad=0; per=N//len(rows)
    for l in rows:
        i=int(l.split()[1]); g=[float(v) for v in re.search(r' d (\S+?),(\S+) rot (\S+)',l).groups()]
        a0,x0,y0=truth((per-1)/2); a1,x1,y1=truth(i*per+(per-1)/2); res=int(re.search(r'stack (-?\d+)',l).group(1))
        ok=res==0 and abs(g[0]-(x1-x0))<.35 and abs(g[1]-(y1-y0))<.35 and abs(g[2]-(a1-a0))<.08
        bad+=not ok
        if not ok: print('WRONG',l.strip(),'| true %.2f,%.2f %.3f'%(x1-x0,y1-y0,a1-a0))
    b=open('out/live.fit','rb').read(); hd={b[k*80:k*80+8].decode().strip():b[k*80+10:k*80+40].decode().strip() for k in range(36)}
    f=(np.frombuffer(b,'>i2',3*H*W,2880).reshape(3,H,W).astype(float)+32768-4096)/61439
    st=scene(); im=draw((per-1)/2,st,False)/255.; lin=np.where(im<=.04045,im/12.92,((im+.055)/1.055)**2.4); m=(lin[...,1]<.04); m[:20]=m[-20:]=0; m[:,:20]=m[:,-20:]=0
    one=draw(0,st)/255.; one=np.where(one<=.04045,one/12.92,((one+.055)/1.055)**2.4)
    sn=np.std((one-lin)[m][:,1]); ss=np.std(f[1][m]-lin[...,1][m]); neb=f[0][185:215,280:320].mean()-f[0][20:60,20:120].mean()
    print('%d frames, %d wrong; %s pictures; noise %.4f of one picture -> %.4f of the stack (%.1f times less, sqrt(n) is %.1f); nebula %.4f, drawn %.4f'%(len(rows),bad,hd['STACKCNT'],sn,ss,sn/ss,N**.5,neb,.0115))
    sys.exit(int(bad>0 or hd['STACKCNT']!=str(N) or sn/ss<4.5 or abs(neb-.0115)>.0025))
