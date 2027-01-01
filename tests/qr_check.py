#!/usr/bin/env python3
"""The app's QR codes (out/qr_*.txt) against those of the qrcode library: same version, level and mask, so every module must agree."""
import sys, qrcode
from qrcode.util import QRData, MODE_8BIT_BYTE
T={'join':'WIFI:T:WPA;S:DIRECT-aBcD\\:ILCE-7S;P:s3cr\\;t!x;;','url':'http://192.168.122.1:8080','long':'0123456789 The quick brown fox jumps over the lazy dog; ライブスタック 0123456789 abcdefg','short':'HELLO','full':'0123456789'*10+'012345'}
def reference(t,mask,v):
    c=qrcode.QRCode(version=v,error_correction=qrcode.constants.ERROR_CORRECT_L,mask_pattern=mask,border=0); c.add_data(QRData(t.encode(),mode=MODE_8BIT_BYTE)); c.make(fit=False)
    return [[int(x) for x in r] for r in c.get_matrix()]
bad=0
for n,t in T.items():
    a=[[int(c) for c in l.strip()] for l in open('out/qr_%s.txt'%n)]; same=[m for m in range(8) if a==reference(t,m,(len(a)-17)//4)]
    bad+=not same; print('ok  ' if same else 'FAIL','QR code "%s", %d modules%s'%(n,len(a),', mask %d'%same[0] if same else ''))
sys.exit(bad)
