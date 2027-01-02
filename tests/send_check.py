"""What the engine sends to a computer, against LibRaw's reading of the same file: send_check.py a.ARW harness lib"""
import base64, re, subprocess, sys
import numpy as np, rawpy
arw, harness, lib = sys.argv[1:4]
raw = rawpy.imread(arw); full = raw.raw_image
def send(bin_, x, y, w, h, cap):
    o = subprocess.run([*harness.split(), lib, "send", arw, str(bin_), *map(str, (x, y, w, h)), "out/send.txt", str(cap)], capture_output=True, text=True).stdout
    assert re.search(r"end 0 ", o), o
    d = base64.b64decode(open("out/send.txt", "rb").read(), validate=True); n = int(re.search(r"begin (\d+)", o)[1]); assert len(d) == n, (len(d), n)
    return d, list(map(int, re.search(r"size 0 (\d+) (\d+)", o).groups()))
def pixels(d, *shape): assert len(d) % 2880 == 0 and d[:2880] == b"H" * 2880; return np.frombuffer(d, ">i2", int(np.prod(shape)), 2880).reshape(shape).astype(int) + 32768
_, (W, H) = send(0, 0, 0, 0, 0, 65536)
y0, x0 = [(a - b) // 2 for a, b in zip(full.shape, (H, W))]; full = np.minimum(full[y0:y0 + H, x0:x0 + W], 16383)
for x, y, w, h, cap in ((0, 0, W, H, 65536), (100, 50, 641, 77, 5000), (W - 2, H - 2, 2, 2, 2880)):
    a = pixels(send(1, x, y, w, h, cap)[0], h, w); b = full[y:y + h, x:x + w].astype(int)
    assert abs(a - b).max() <= 1, abs(a - b).max()
d = send(0, 0, 0, 0, 0, 4096)[0]; assert d == open(arw, "rb").read()
for b in (2, 4, 8):
    w, h = W // b // (4 // min(b, 4)) * (4 // min(b, 4)), H // b; a = pixels(send(b, 0, 0, W // b, H // b, 30000)[0], 3, H // b, W // b); p = pixels(send(b, 10, 20, 100, 60, 30000)[0], 3, 60, 100)
    assert (p == a[:, 20:80, 10:110]).all()
    m = [full[:H // b * b, :W // b * b].astype(float)[k // 2::2, k % 2::2].mean() * 4 for k in (0, 1, 3)]; g = [a[c].mean() - 4096 + 2048 for c in range(3)]
    assert all(abs(u - v) < .02 * u + 4 for u, v in zip(m, g)), (b, m, g)
print("sent to a computer: the sensor's pixels, parts of them, binned 2, 4 and 8, and the file itself, %dx%d" % (W, H))
