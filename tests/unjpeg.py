"""The reader for the JPEGs of the live view, against Pillow's. unjpeg.py harness engine"""
import io, subprocess, sys, numpy as np
from PIL import Image
def run(files, per="1", bin="1"): return subprocess.run([sys.argv[1], sys.argv[2], "livejpeg", per, bin, "out/unjpeg.ppm", "6"] + files, stdout=subprocess.PIPE, stderr=subprocess.PIPE, universal_newlines=True)
r = np.random.default_rng(3); H, W = 576, 1024; y, x = np.mgrid[0:H, 0:W] / H; im = np.stack([40 + 60 * x, 30 + 50 * y, 90 - 40 * x], -1)
for k in range(120): im += (r.uniform(20, 200) * np.exp(-((x - r.uniform(0, 1.8)) ** 2 + (y - r.uniform(0, 1)) ** 2) / 2 / .004 ** 2))[..., None] * r.uniform(.7, 1, 3)
im = Image.fromarray((im + r.normal(0, 5, im.shape)).clip(0, 255).astype(np.uint8))
def fits():
    b = open("out/live.fit", "rb").read(); h = {b[k * 80:k * 80 + 8].decode().strip(): b[k * 80 + 10:k * 80 + 40].decode().strip() for k in range(36)}; w, n = int(h["NAXIS1"]), int(h["NAXIS2"])
    return (np.frombuffer(b, ">i2", 3 * w * n, 2880).reshape(3, n, w).astype(float) + 32768 - 4096).transpose(1, 2, 0) / 61432
def levels(f): f = f.clip(0); return np.where(f <= .0031308, 12.92 * f, 1.055 * f ** (1 / 2.4) - .055) * 255
for sub, name in (0, "4:4:4"), (1, "4:2:2"), (2, "4:2:0"):
    for q in 50, 92:
        im.save("out/u.jpg", quality=q, subsampling=sub); p = run(["out/u.jpg"]); assert "jpeg 0" in p.stdout, p
        a = np.array(Image.open("out/u.jpg").convert("RGB")).astype(float); e = levels(fits()) - a; m = (a > 2).all(2) & (a < 250).all(2); e = e[m]
        print("%s quality %d: %.2f levels off in the mean, %.2f in the spread" % (name, q, e.mean(), e.std())); assert abs(e.mean()) < .25 and e.std() < (1.0 if sub == 0 else 2.0)
im.save("out/u.jpg", quality=50, subsampling=1); data = open("out/u.jpg", "rb").read(); run(["out/u.jpg"]); one = fits(); run(["out/u.jpg"], bin="2"); two = fits()
assert abs(two - one.reshape(H // 2, 2, W // 2, 2, 3).mean((1, 3))).max() < 2e-3, "2 by 2 is not the mean of them"
im.save("out/p.jpg", progressive=True); im.convert("L").save("out/g.jpg"); p = run(["out/p.jpg", "out/g.jpg"]); assert p.stdout.count("jpeg 0") == 0 and p.returncode == 0, p     # kinds the camera does not give
bad = []                                                  # whatever comes, nothing outside is read or written (the sanitizers look)
for i in range(300):
    b = bytearray(data); k = int(r.integers(0, 4))
    if k == 0: b = b[:int(r.integers(0, len(b)))]
    else:
        for _ in range(int(r.integers(1, 9))): b[int(r.integers(0, 700 if k == 1 else len(b)))] = int(r.integers(0, 256))
    bad.append("out/bad%03d.jpg" % i); open(bad[-1], "wb").write(b)
p = run(bad + ["out/u.jpg"]); assert p.returncode == 0, p.stderr[-3000:]
import os; [os.remove(f) for f in bad]; print("300 damaged ones do no harm")
