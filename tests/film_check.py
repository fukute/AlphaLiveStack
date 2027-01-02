"""The films the app made: every picture where the index says, all of one size, and the times add up. film_check.py a.MOV ..."""
import io, struct, sys
from PIL import Image
def atoms(b, a, e):
    while a < e:
        n, t = struct.unpack_from(">I4s", b, a); assert 8 <= n <= e - a, (t, n); yield t, a + 8, a + n; a += n
def find(b, a, e, path):
    for t, x, y in atoms(b, a, e):
        if t == path[0]: return (x, y) if len(path) == 1 else find(b, x, y, path[1:])
    raise AssertionError(path)
for f in sys.argv[1:]:
    b = open(f, "rb").read(); kinds = [t for t, _, _ in atoms(b, 0, len(b))]; assert kinds[:3] == [b"ftyp", b"free", b"mdat"] and kinds[-2:] == [b"moov", b"free"] and set(kinds[2:-2]) <= {b"mdat", b"free"}, kinds
    stbl = [b"moov", b"trak", b"mdia", b"minf", b"stbl"]; tab = lambda t: find(b, 0, len(b), stbl + [t])[0]
    n = struct.unpack_from(">I", b, tab(b"stsz") + 8)[0]; size = struct.unpack_from(">%dI" % n, b, tab(b"stsz") + 12); m = struct.unpack_from(">I", b, tab(b"stco") + 4)[0]; at = struct.unpack_from(">%dI" % m, b, tab(b"stco") + 8)
    d = tab(b"stsd"); assert b[d + 12:d + 16] == b"jpeg"; w, h = struct.unpack_from(">HH", b, d + 8 + 32); cnt, dur = struct.unpack_from(">II", b, tab(b"stts") + 8)
    assert n == m == cnt > 0 and struct.unpack_from(">II", b, find(b, 0, len(b), [b"moov", b"mvhd"])[0] + 12) == (600, n * dur)
    for a, s in zip(at, size): i = Image.open(io.BytesIO(b[a:a + s])); i.load(); assert i.size == (w, h)
    assert len(kinds) - 4 - n in (0, 1); print("film %s: %d pictures of %dx%d, %.1f s" % (f.split("/")[-1], n, w, h, n * dur / 600))
