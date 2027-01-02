"""Corners a lens leaves dark. even.py make dir | check harness engine dir : a sky with a slope and a nebula, seen by a lens that lets a third
of the light into the corners, with dust on the sensor; shots of an evenly bright wall with the same lens, and two that are of no use"""
import sys, os, subprocess, numpy as np
sys.path.insert(0, "tests"); import make_arw
H, W = make_arw.H, make_arw.W; what = sys.argv[1]; d = sys.argv[-1]
def sky(x, y): return 700 * (1 + .5 * (x - .5) + .2 * (y - .5)) + 260 * np.exp(-((x - .5) ** 2 / .006 + (y - .48) ** 2 / .012))
if what == "make":
    os.makedirs(d, exist_ok=True); r = np.random.default_rng(4); Y, X = np.mgrid[0:H, 0:W].astype(np.float32); x, y = X / W, Y / H
    c = (Y.astype(int) & 1) * 2 + (X.astype(int) & 1); wb = np.array([1024 / 2350, 1, 1, 1024 / 1620])[c]; q = ((X - W / 2) ** 2 + (Y - H / 2) ** 2) / (W * W + H * H) * 4
    lens = 1 / (1 + 1.4 * q + .8 * q * q * np.array([1, 1, 1, 1.15])[c]) * (1 - .12 * np.exp(-(((X - .3 * W) ** 2 + (Y - .6 * H) ** 2) / 70 ** 2) ** 2))
    def shot(n, light, stars=0):
        img = light * wb * lens
        for k in range(stars):
            cx, cy, a = r.uniform(20, W - 20), r.uniform(20, H - 20), 400 * r.pareto(1.2) + 300; i, j = int(cx), int(cy); b, e = np.mgrid[j - 9:j + 10, i - 9:i + 10]; s = np.s_[j - 9:j + 10, i - 9:i + 10]
            img[s] += a * np.exp(-((e - cx) ** 2 + (b - cy) ** 2) / 2 / 1.3 ** 2) * wb[s] * lens[s]
        make_arw.write_arw(d + "/" + n, np.clip(img + r.normal(0, 1, img.shape) * np.sqrt(img) * 1.5 + make_arw.BLACK, 0, 16383))
    for i in range(3): shot("flat%d.ARW" % i, 6000 + 300 * i)
    shot("bright.ARW", 60000); shot("dim.ARW", 90); shot("low.ARW", 1800); shot("sky.ARW", sky(x, y), 500); sys.exit()
HOW = sys.argv[3].split() if sys.argv[2] == "qemu" else sys.argv[2:4]
def run(*a, **e): return subprocess.run(HOW + list(a), env=dict(os.environ, **e), stdout=subprocess.PIPE, universal_newlines=True).stdout
flats = ["%s/flat%d.ARW" % (d, i) for i in range(3)]; seen = set()
for bin in "842":
    for t in "124": run("flat", "out/flat.dat", *flats, THREADS=t, BIN=bin); seen.add((bin, open("out/flat.dat", "rb").read()))
assert len(seen) == 3, "another flat with more cores"
assert "flat -7" in run("flat", "out/none.dat", d + "/bright.ARW"), "a white wall is no flat"
assert "flat -8" in run("flat", "out/none.dat", d + "/dim.ARW"), "nor is a dark one"
def cells(**e):
    log = run("files", "2", "out/even.ppm", "640", "427", "6 5 4 100 100 1 0 0 512 512 0 1 0 0 50 100 0 1 2", *[d + "/sky.ARW"] * 2, **e); b = open("out/files.fit", "rb").read(); h = {b[k * 80:k * 80 + 8].decode().strip(): b[k * 80 + 10:k * 80 + 40].decode().strip() for k in range(36)}
    w, n = int(h["NAXIS1"]), int(h["NAXIS2"]); f = np.frombuffer(b, ">i2", 3 * w * n, 2880).reshape(3, n, w).astype(float) + 32768 - 4096; N = 24, 16; m = np.zeros((3, N[1], N[0]))
    for j in range(N[1]):
        for i in range(N[0]):
            s = np.s_[j * n // N[1]:(j + 1) * n // N[1], i * w // N[0]:(i + 1) * w // N[0]]; yy, xx = np.mgrid[s]; t = sky((xx + .5) / w, (yy + .5) / n)
            for c in range(3): m[c, j, i] = np.median(f[c][s] / t)
    return m / np.median(m[:, 6:10, 8:16], axis=(1, 2))[:, None, None], h.get("FLATCOR", ""), log
def corner(m): return np.array([m[c][[0, 0, -1, -1], [0, -1, 0, -1]].mean() for c in range(3)])
plain, a, _ = cells(); flat, b, log = cells(FLAT="out/flat.dat"); auto, c, _ = cells(EVEN="1")
print("corners: %.2f as they are; %.3f with a flat, everything within %.1f%%; %.2f corrected from the picture alone, the middle %.1f%% off" % (corner(plain)[1], corner(flat)[1], 100 * abs(flat - 1).max(), corner(auto)[1], 100 * abs(auto[:, 4:12, 6:18] - 1).max()))
assert corner(plain).max() < .5 and not a and "FLAT" in b and "AUTO" in c
assert "wrong tag -5, right tag 0" in log, log
assert abs(flat - 1).max() < .03, flat
assert abs(corner(auto) - 1).max() < .2 and abs(auto[:, 4:12, 6:18] - 1).max() < .12, auto
open("out/short.dat", "wb").write(open("out/flat.dat", "rb").read()[:5000]); assert "right tag 0" not in run("files", "2", "out/even.ppm", "64", "48", "6", d + "/sky.ARW", FLAT="out/short.dat"), "half a file is no flat"
