#!/usr/bin/env python3
"""jni/srgb.inc: 8-bit sRGB to linear light, full scale 7679 (an eighth of the engine's 61439)."""
import os
v=[i/255 for i in range(256)]; t=[round(7679*(x/12.92 if x<=.04045 else ((x+.055)/1.055)**2.4)) for x in v]
p=os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','..','jni','srgb.inc')
open(p,'w').write(',\n'.join(', '.join(map(str,t[i:i+16])) for i in range(0,256,16))+'\n')
