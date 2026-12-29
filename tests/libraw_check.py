import rawpy, numpy as np, sys
r=rawpy.imread('out/sim/DSC00001.ARW'); a=r.raw_image.astype(int); f=np.load('out/sim/first.npy').astype(int)
assert np.allclose(r.rgb_xyz_matrix[:3],np.array([[5838,-1430,-246],[-3497,11477,2297],[-748,1885,5778]])/1e4)   # tools/dev/matrix.py
h=min(a.shape[0],f.shape[0]); w=min(a.shape[1],f.shape[1]); d=np.abs(a[:h,:w]-f[:h,:w]); print('LibRaw decode vs source: median',np.median(d),'p99',np.percentile(d,99),'max',d.max())
assert np.median(d)<=2
np.save('out/sim/libraw.npy',a.astype(np.uint16))
