import numpy as np
def bins(a,B=4):
    a=a[8:8+2832,8:8+4240].astype(np.int64); h,w=2832//B*B,4240//B*B; a=a[:h,:w]
    f=lambda p:p.reshape(h//B,B//2,w//B,B//2).mean((1,3))*4
    return np.stack([f(a[0::2,0::2]),(f(a[0::2,1::2])+f(a[1::2,0::2]))/2,f(a[1::2,1::2])])
ref=bins(np.load('out/sim/libraw.npy')); d=open('out/bin.dat','rb').read(); w,h=np.frombuffer(d,'<i4',4)[1:3]
m=np.frombuffer(d[16:],'<u2').reshape(3,h,w).astype(int); e=np.abs(m-ref); assert np.median(e)<=1 and (e>8).mean()<.01; print('bin size',w,h,' |native-LibRaw| median %.2f p95 %.2f, cells >8: %.3f%% (hot pixels)'%(np.median(e),np.percentile(e,95),100*(e>8).mean()))
