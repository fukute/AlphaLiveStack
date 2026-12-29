#!/usr/bin/env python3
"""jni/matrix.inc: white-balanced camera RGB -> linear sRGB (Q10) for the ILCE-7S.
XYZ(D65)->camera coefficients are the ones dcraw/LibRaw list for this body."""
import numpy as np, os
XYZ2CAM = np.array([[5838,-1430,-246],[-3497,11477,2297],[-748,1885,5778]])/10000.
RGB2XYZ = np.array([[.412453,.357580,.180423],[.212671,.715160,.072169],[.019334,.119193,.950227]])
rgb2cam = XYZ2CAM @ RGB2XYZ
rgb2cam /= rgb2cam.sum(1, keepdims=True)       # white stays white after white balance
m = np.round(np.linalg.inv(rgb2cam)*1024).astype(int)
for r in m: r[np.argmax(r)] += 1024 - r.sum()
open(os.path.join(os.path.dirname(__file__),'..','..','jni','matrix.inc'),'w').write(''.join('    { %d, %d, %d },\n'%tuple(r) for r in m))
print(m)
