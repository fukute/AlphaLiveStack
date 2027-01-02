"""How a stack is drawn. tone.py make a.ARW | check harness engine a.ARW : a milky way in the light of a city, four times as bright at one
edge as at the other, which an α7S at night really sees, with a red and a blue nebula. It may not go white, and the sliders may not change a colour"""
import sys, subprocess, colorsys, numpy as np
sys.path.insert(0, "tests")
SPOT = ((.3, .35), (.7, .4))
if sys.argv[1] == "make":
    import make_arw
    H, W = make_arw.H, make_arw.W; r = np.random.default_rng(8); Y, X = np.mgrid[0:H, 0:W].astype(np.float32); x, y = X / W, Y / H
    sky = (500 + 1500 * y) * (1 - .5 * ((x - .5) ** 2 + (y - .5) ** 2)); sky += 250 * np.exp(-((x - y * .4 - .35) / .12) ** 2)
    c = (Y.astype(int) & 1) * 2 + (X.astype(int) & 1); wb = np.array([1024 / 2350, 1, 1, 1024 / 1620])[c]; img = sky * wb
    for (sx, sy), t in zip(SPOT, ((700, 250, 250, 300), (250, 300, 300, 700))): img += np.array(t)[c] * wb * np.exp(-(((x - sx) / .05) ** 2 + ((y - sy) / .07) ** 2))
    for k in range(700):
        cx, cy, a = r.uniform(20, W - 20), r.uniform(20, H - 20), 400 * r.pareto(1.2) + 300; i, j = int(cx), int(cy); b, d = np.mgrid[j - 9:j + 10, i - 9:i + 10]
        img[j - 9:j + 10, i - 9:i + 10] += a * np.exp(-((d - cx) ** 2 + (b - cy) ** 2) / 2 / 1.3 ** 2) * wb[j - 9:j + 10, i - 9:i + 10]
    make_arw.write_arw(sys.argv[2], np.clip(img + r.normal(0, 1, img.shape) * np.sqrt(img) * 1.5 + make_arw.BLACK, 0, 16383))
    sys.exit()
def view(bg, low=0, mid=50, high=100, n=3, W=640, H=427):
    from PIL import Image
    subprocess.run([sys.argv[2], sys.argv[3], "files", "2", "out/tone.ppm", str(W), str(H), "6 5 4 100 100 %d 0 0 512 512 0 1 0 %d %d %d 0 1 2" % (bg, low, mid, high)] + [sys.argv[4]] * n, check=True, stdout=subprocess.DEVNULL)
    return np.array(Image.open("out/tone.ppm").convert("RGB")).astype(float)
def spots(v): return [np.median(v[int(y * v.shape[0]) - 9:int(y * v.shape[0]) + 9, int(x * v.shape[1]) - 9:int(x * v.shape[1]) + 9].reshape(-1, 3), axis=0) for x, y in SPOT]
hue = lambda p: colorsys.rgb_to_hsv(*(p / 255))[0] * 360
for bg in 1, 2:
    v = view(bg); l = v.max(2); print("background %d: median %d, %.1f%% white, %.1f%% black" % (bg, np.median(l), 100 * (l > 235).mean(), 100 * (l < 3).mean()))
    assert 15 < np.median(l) < 125 and (l > 235).mean() < .04 and (l < 3).mean() < (.25 if bg == 1 else .05), "a bright sky is drawn too hard"
plain = spots(view(2)); assert plain[0][0] > 1.15 * plain[0][2] and plain[1][2] > 1.15 * plain[1][0], "no red and blue: %s" % plain
for s in (20, 46, 76), (0, 50, 70), (10, 30, 100), (0, 70, 100):
    for p, q in zip(plain, spots(view(2, *s))): d = abs((hue(p) - hue(q) + 180) % 360 - 180); assert d < 12, "the sliders at %s turn %s into %s, %d degrees" % (s, p, q, d)
print("the sliders keep the colours")
