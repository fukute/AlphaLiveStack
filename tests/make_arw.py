#!/usr/bin/env python3
"""Synthetic ILCE-7S ARW files (Sony cRAW) of a drifting, rotating star field, for testing without a camera."""
import numpy as np, struct, sys, os
W,H=4256,2848; CX,CY,CW,CH=8,8,4240,2832; BLACK=512
TC=[8000,10400,12900,14100]
def curve():
    k=[0]+[(t>>2)&0xfff for t in TC]+[4095]; c=np.zeros(4096,int)
    for i in range(5): c[k[i]+1:k[i+1]+1]=1<<i
    return np.minimum(np.cumsum(c),16383)
C11=curve()[::2]
def craw(img):
    idx=np.searchsorted(C11,np.clip(img,0,C11[-1])).clip(0,2047); lo=(idx-1).clip(0)
    idx=np.where(np.abs(C11[lo]-img)<=np.abs(C11[idx]-img),lo,idx)
    b=idx.reshape(H,W//32,16,2).transpose(0,1,3,2).reshape(-1,16)
    mx=b.max(1); mn=b.min(1); ix=b.argmax(1); inn=b.argmin(1); inn=np.where(inn==ix,(ix+1)%16,inn)
    d=mx-mn; sh=(d>=0x80).astype(int)+(d>=0x100)+(d>=0x200)+(d>=0x400)
    out=np.zeros((len(b),2),np.uint64); out[:,0]=(mx|(mn<<11)|(ix<<22)|(inn<<26)).astype(np.uint64)
    q=((b-mn[:,None])>>sh[:,None]).clip(0,127).astype(np.uint64); pos=np.full(len(b),30)
    for i in range(16):
        use=(i!=ix)&(i!=inn); v=np.where(use,q[:,i],np.uint64(0)).astype(np.uint64)
        w=pos>>6; s=(pos&63).astype(np.uint64); r=np.arange(len(b))
        ok=use; out[r[ok],w[ok]]|=(v<<s)[ok]
        sp=ok&((pos&63)>57); out[r[sp],1]|=v[sp]>>(np.uint64(64)-s[sp])
        pos=pos+7*use
    return out.astype('<u8').tobytes()
def ifd(entries,off,nxt=0):
    entries.sort(); n=len(entries); body=struct.pack('<H',n); extra=b''; eo=off+2+12*n+4
    for t,ty,vals in entries:
        f={2:'s',3:'H',4:'I',1:'B',8:'h',5:'I'}[ty]
        d=vals+b'\0' if ty==2 else struct.pack('<%d%s'%(len(vals),f),*vals); cnt=len(d) if ty==2 else len(vals)//(1+(ty==5))
        if len(d)<=4: v=d.ljust(4,b'\0')
        else: v=struct.pack('<I',eo+len(extra)); extra+=d+b'\0'*(len(d)&1)
        body+=struct.pack('<HHI',t,ty,cnt)+v
    return body+struct.pack('<I',nxt)+extra
def jpeg(img,w,h):
    """what the camera puts beside the RAW to look at"""
    import io; from PIL import Image
    a=img[:H//8*8,:W//8*8].reshape(H//8,4,2,W//8,4,2).mean((1,4)); a=np.stack([a[:,0,:,0],a[:,0,:,1],a[:,1,:,1]],-1)
    o=io.BytesIO(); Image.fromarray((np.clip((a-BLACK)/4000,0,1)**.45*255).astype(np.uint8)).resize((w,h)).save(o,'JPEG',quality=70); return o.getvalue()
ISO_AT=2034                                                      # where the two bytes of the ISO are, to change them
def write_arw(path,img,wb=(2350,1024,1024,1620),shot=(5,10,12800,0)):
    raw=craw(img); sub=400; exif=2000; small=2400; data=4096; n,d,iso,t=shot; p,q=jpeg(img,1616,1080),jpeg(img,160,120); at=data+len(raw)
    a=ifd([(254,4,[0]),(271,2,b'SONY'),(272,2,b'ILCE-7S'),(274,3,[1]),(330,4,[sub]),(0x201,4,[at]),(0x202,4,[len(p)]),(0x8769,4,[exif])],8,small)
    b=ifd([(254,4,[0]),(256,3,[W]),(257,3,[H]),(258,3,[8]),(259,3,[32767]),(262,3,[32803]),(273,4,[data]),(277,3,[1]),(278,3,[H]),(279,4,[len(raw)]),
      (33421,3,[2,2]),(33422,1,[0,1,1,2]),(0x7000,3,[2]),(0x7010,3,TC),(0x7310,3,[BLACK]*4),(0x7313,8,list(wb)),(0x74c7,4,[CX,CY]),(0x74c8,4,[CW,CH])],sub)
    e=ifd([(0x829a,5,[n,d]),(0x829d,5,[56,10]),(0x8827,3,[iso]),(0x9003,2,b'2027:01:02 03:%02d:%02d'%(t//60,t%60))],exif)
    f=b'II*\0'+struct.pack('<I',8)+a; assert len(f)<=sub; f=f.ljust(sub,b'\0')+b; assert len(f)<=exif; f=f.ljust(exif,b'\0')+e; assert len(f)<=small
    f=f.ljust(small,b'\0')+ifd([(0x201,4,[at+len(p)]),(0x202,4,[len(q)])],small); assert struct.unpack_from('<H',f,ISO_AT)[0]==iso
    open(path,'wb').write(f.ljust(data,b'\0')+raw+p+q)
class Sky:
    def __init__(s,seed=7,n=260):
        r=np.random.default_rng(seed); s.x=r.uniform(-200,CW+200,n); s.y=r.uniform(-200,CH+200,n)
        s.f=np.minimum(3000*(1/r.uniform(.004,1,n))**1.1,4e5); t=r.uniform(-1,1,n); s.col=np.stack([1/2.29*(1+.35*t),np.ones(n),1/1.58*(1-.35*t)],1)
        yy,xx=np.mgrid[0:CH//8,0:CW//8]*8.; dx,dy=(xx-2300)/520,(yy-1450)/420; R=np.hypot(dx,dy)
        s.neb=np.exp(-((R-.9)/.35)**2)+.5*np.exp(-(R/.6)**2)+.35*np.exp(-((R-1.5)/.5)**2)*(1+np.sin(3*np.arctan2(dy,dx)))/2
        s.neb2=np.exp(-(R/.75)**2)
        h=np.random.default_rng(99); s.hx=h.integers(0,W,2500); s.hy=h.integers(0,H,2500); s.hv=h.uniform(400,9000,2500)
    def frame(s,seed,ang=0.,tx=0.,ty=0.,fwhm=2.6,sky=260,noise=70,gain=6.,trans=1.,sat=False,stars=True,hot=True):
        r=np.random.default_rng(1000+seed); a=np.radians(ang); c0,c1=CW/2,CH/2
        img=np.zeros((H,W),np.float32); ca,sa=np.cos(a),np.sin(a)
        if stars:
            from numpy import ix_
            yy,xx=np.mgrid[0:H,0:W].astype(np.float32); X=xx-CX-tx-c0; Y=yy-CY-ty-c1; u=ca*X+sa*Y+c0; v=-sa*X+ca*Y+c1
            iu=np.clip(u/8,0,s.neb.shape[1]-1.01); iv=np.clip(v/8,0,s.neb.shape[0]-1.01)
            n1=s.neb[iv.astype(int),iu.astype(int)]; n2=s.neb2[iv.astype(int),iu.astype(int)]
            grad=1+.55*xx/W+.25*yy/H; R=sky*.55*grad+n1*62*trans; G=sky*1.*grad+(n1*16+n2*38)*trans; B=sky*.7*grad+(n1*10+n2*26)*trans
            img[0::2,0::2]=R[0::2,0::2]; img[0::2,1::2]=G[0::2,1::2]; img[1::2,0::2]=G[1::2,0::2]; img[1::2,1::2]=B[1::2,1::2]
            ch=np.zeros((H,W),int); ch[0::2,1::2]=1; ch[1::2,0::2]=1; ch[1::2,1::2]=2
            sg=fwhm/2.355
            for x,y,f,col in zip(s.x,s.y,s.f,s.col):
                px=ca*(x-c0)-sa*(y-c1)+c0+tx+CX; py=sa*(x-c0)+ca*(y-c1)+c1+ty+CY; ix,iy=int(round(px)),int(round(py)); K=12
                x0,x1,y0,y1=max(ix-K,0),min(ix+K+1,W),max(iy-K,0),min(iy+K+1,H)
                if x0>=x1 or y0>=y1: continue
                gx=np.exp(-(np.arange(x0,x1)-px)**2/2/sg**2); gy=np.exp(-(np.arange(y0,y1)-py)**2/2/sg**2)
                img[y0:y1,x0:x1]+=np.outer(gy,gx)*f*trans/(2*np.pi*sg*sg)*col[ch[y0:y1,x0:x1]]
        if sat:
            t=np.arange(0,W,.25); yl=(600+.35*t).astype(int); m=yl<H; 
            for d in (-1,0,1): np.maximum.at(img,(np.clip(yl[m]+d,0,H-1),t[m].astype(int)),2500)
        if hot: img[s.hy,s.hx]+=s.hv
        img+=r.standard_normal((H,W),np.float32)*np.sqrt(noise**2+gain*np.maximum(img,0))
        return np.clip(img+BLACK,0,16383)
if __name__=='__main__':
    out=sys.argv[1]; n=int(sys.argv[2]); os.makedirs(out,exist_ok=True); s=Sky(); truth=[]
    for i in range(n):
        ang,tx,ty=(.12*i,3.7*i,-2.3*i); kw={}
        if i==5: kw['sat']=True
        if i==7: kw['trans']=.1
        if n>10 and i==n-2: ang,tx,ty=(178.5,40.,-25.)     # meridian flip
        img=s.frame(i,ang,tx,ty,**kw); write_arw(f'{out}/DSC{i+1:05d}.ARW',img,shot=(5,10,12800,i)); truth.append((ang,tx,ty))
        if i==0: np.save(f'{out}/first.npy',img.astype(np.uint16))
    for i in range(3): write_arw(f'{out}/DARK{i+1:04d}.ARW',s.frame(500+i,stars=False))
    write_arw(f'{out}/CLOUD001.ARW',s.frame(900,trans=0.))
    np.save(f'{out}/truth.npy',np.array(truth))
