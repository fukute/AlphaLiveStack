"""Colour of small things. colour.py make a.ARW | check out.fit view.ppm : white stars on a dark sky, drawn on the sensor's pixels at random places, one of them burnt out"""
import sys, numpy as np
sys.path.insert(0, "tests")
W, H, N = 4240, 2832, 400
def places(): r = np.random.default_rng(5); return r.uniform(40, W - 40, N), r.uniform(40, H - 40, N)
if sys.argv[1] == "make":
    import make_arw
    x, y = places(); img = np.full((make_arw.H, make_arw.W), 40.0); r = np.random.default_rng(6)
    wb = np.array([1024 / 2350, 1, 1, 1024 / 1620])              # what a white star gives in the red, green and blue pixels
    for k in range(N):
        cx, cy, a = x[k] + make_arw.CX, y[k] + make_arw.CY, 90000 if k < 6 else 5000
        xa, ya = int(cx) - 9, int(cy) - 9; Y, X = np.mgrid[ya:ya + 20, xa:xa + 20]
        img[ya:ya + 20, xa:xa + 20] += a * np.exp(-((X - cx) ** 2 + (Y - cy) ** 2) / 2 / 1.1 ** 2) * wb[(Y & 1) * 2 + (X & 1)]
    img = img + r.normal(0, 1, img.shape) * np.sqrt(img) * 1.2
    make_arw.write_arw(sys.argv[2], np.clip(img + make_arw.BLACK, 0, 16383))
else:
    b = open(sys.argv[2], "rb").read(); w, h = (int(b[b.find(k) + 10:][:20]) for k in (b"NAXIS1", b"NAXIS2")); s = W // w
    a = np.frombuffer(b, ">i2", 3 * w * h, 2880).reshape(3, h, w) + 32768.0 - 4096; a -= np.median(a, axis=(1, 2), keepdims=True)
    x, y = places(); d = []
    for k in range(6, N):
        cx, cy = (x[k] + .5) / s - .5, (y[k] + .5) / s - .5; i, j = int(round(cx)), int(round(cy)); q = []
        if min(i, j) < 4 or i > w - 5 or j > h - 5: continue
        for c in range(3): p = a[c, j - 3:j + 4, i - 3:i + 4]; q += [(p * np.arange(-3, 4)).sum() / p.sum(), (p * np.arange(-3, 4)[:, None]).sum() / p.sum()]
        d.append([q[0] - q[2], q[1] - q[3], q[4] - q[2], q[5] - q[3]])
    m = np.median(d, axis=0); assert abs(m).max() < .03, "red and blue beside green: %s" % m
    from PIL import Image
    v = np.array(Image.open(sys.argv[3]).convert("RGB")).astype(int); worst = 0
    for k in range(6):                                            # around a burnt-out white star nothing may be coloured
        i, j = int(x[k] / s), int(y[k] / s); p = v[max(0, j - 7):j + 8, max(0, i - 7):i + 8]; worst = max(worst, np.percentile(p.max(2) - p.min(2), 90)); assert p.max() > 240
    assert worst < 60, "colour around burnt-out stars: %d" % worst
    print("colour: red and blue within %.3f pixels of green, %d of 255 around burnt-out stars" % (abs(m).max(), worst))
