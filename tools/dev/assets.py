#!/usr/bin/env python3
"""assets/font.ttf (VL Gothic, only the characters the app writes) and the icon."""
import glob, os, subprocess, numpy as np
from PIL import Image, ImageDraw
R=os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','..'); os.chdir(R)
t=''.join(open(f,encoding='utf-8').read() for f in glob.glob('src/com/junkski/livestack/*.java'))
t+=''.join(open(f,encoding='utf-8').read() for f in glob.glob('assets/lang/*.txt'))
c=''.join(sorted((set(t)|set(map(chr,range(32,127)))|set(map(chr,range(0xa0,0x180))))-{'\n'}))   # accented Latin letters too, for more languages
subprocess.check_call(['pyftsubset','/usr/share/fonts/truetype/vlgothic/VL-PGothic-Regular.ttf','--text='+c,'--output-file=assets/font.ttf','--no-hinting','--layout-features=','--drop-tables+=GSUB,GPOS,vhea,vmtx,VORG'])
os.makedirs('res/drawable',exist_ok=True); S=288; im=Image.new('RGB',(S,S),(14,18,34)); d=ImageDraw.Draw(im)
for i,(o,a) in enumerate(((44,70),(22,130),(0,255))): d.rounded_rectangle((40+o,84-o,40+o+164,84-o+132),12,fill=(20+i*4,28+i*6,56+i*14),outline=(a,a,min(255,a+20)),width=6)
x,y=122,150
for r,cc in ((34,(110,40,70)),(22,(190,70,100)),(9,(255,235,225))): d.ellipse((x-r*1.5,y-r,x+r*1.5,y+r),fill=cc)
for sx,sy,r in ((66,112,4),(178,118,5),(84,190,3),(172,188,4)): d.ellipse((sx-r,sy-r,sx+r,sy+r),fill=(255,255,255))
im.resize((72,72),Image.LANCZOS).save('res/drawable/icon.png'); print(len(c),'chars',os.path.getsize('assets/font.ttf'),'bytes')
