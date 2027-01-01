#!/usr/bin/env python3
"""The focus meter on drawn live-view pictures: `make dir` writes them, `check dir log` looks at the engine's answers.
Stars (Gaussian, and the ring of a mirror telescope) and a printed page, each from blurred to sharp and out again."""
import os, re, sys
import numpy as np
W,H=640,360; BLUR=[6,4.5,3.3,2.4,1.7,1.2,.9,1.2,1.7,2.4,3.3,4.5,6]; D=sys.argv[2]
def gauss(im,s):
    r=int(4*s+1); k=np.exp(-np.arange(-r,r+1)**2/(2*s*s)); k/=k.sum()
    for a in (0,1): im=np.apply_along_axis(lambda v:np.convolve(np.pad(v,r,mode='edge'),k,'valid'),a,im)
    return im
def put(name,lin,rng):
    v=lin+rng.normal(0,1,lin.shape)*np.sqrt(2e-6+lin*4e-5); v=np.clip(v,0,1); s=np.where(v<.0031308,12.92*v,1.055*v**(1/2.4)-.055)
    o=np.full((H,W,4),255,np.uint8); o[...,:3]=np.round(s*255)[...,None]; o.tofile(os.path.join(D,name+'.rgba'))
if sys.argv[1]=='make':
    os.makedirs(D,exist_ok=True); r=np.random.default_rng(3); yy,xx=np.mgrid[0:H*4,0:W*4]/4.
    xs,ys,fl=r.uniform(30,W-30,26),r.uniform(30,H-30,26),.9*r.pareto(1.2,26)+.6
    page=np.zeros((H,W)); 
    for _ in range(260): x,y=r.integers(0,W-30),r.integers(0,H-8); page[y:y+r.integers(1,7),x:x+r.integers(2,28)]=1
    for i,b in enumerate(BLUR):
        im=np.full((H*4,W*4),.004)
        for x,y,f in zip(xs,ys,fl):
            ya,yb,xa,xb=[int(max(0,4*q)) for q in (y-26,y+26,x-26,x+26)]; d=np.hypot(xx[ya:yb,xa:xb]-x,yy[ya:yb,xa:xb]-y)
            im[ya:yb,xa:xb]+=f*np.exp(-d**2/(2*b*b))/(2*np.pi*b*b)
        put('star%02d'%i,im.reshape(H,4,W,4).mean((1,3)),r)
        put('page%02d'%i,.03+.3*gauss(page,b),r)
    put('empty',np.full((H,W),.004),r)
else:
    a=[tuple(map(float,re.search(r'focus 0 stars (\d+) size ([\d.]+) at (\d+),(\d+) sharp (\d+)',l).groups())) for l in open(sys.argv[3]) if l.startswith('focus')]; n=len(BLUR); ok=len(a)==2*n+1
    st,pg,no=a[:n],a[n:2*n],a[-1]; best=BLUR.index(min(BLUR)); bad=[]
    for b,s in zip(BLUR,st):
        want=2.507*np.hypot(b,.3)                               # twice the mean radius of a Gaussian, and of the pixel
        print('blur %.1f  stars %2d  size %5.2f (drawn %5.2f)   page %4d'%(b,s[0],s[1],want,pg[BLUR.index(b)][4]))
        if s[0]<3 or abs(s[1]-want)>.25*want+.25: bad.append('size at %.1f'%b)
    for v,name,sign in (([s[1] for s in st],'stars',1),([-s[4] for s in pg],'page',1)):
        if v.index(min(v))!=best or any(v[i]<=v[i+1] for i in range(best)) or any(v[i]>=v[i+1] for i in range(best,n-1)): bad.append(name+' do not run to one best value: %s'%v)
    if no[0]: bad.append('stars in an empty picture')
    if not ok or bad: sys.exit('FAIL focus: '+'; '.join(bad or ['answers missing']))
    print('focus: stars and a page both have their best value where they are sharpest')
