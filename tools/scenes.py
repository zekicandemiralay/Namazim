"""Builds the wallpaper scenes: one photo each that never changes, plus a mask of its sky so the
app can paint the hour and the weather onto it.

    python tools/scenes.py <download-cache-dir> [id ...]

With ids, only those pictures are made again; the others stay as they are in the app.

Reads tools/scenes.json (hand-written per photo: which Wikimedia Commons file, how to tell its sky
apart, where the water and the night lights are) and writes
    app/src/main/assets/scenes/<id>.webp        the photo
    app/src/main/assets/scenes/<id>_sky.png     white where the sky is (in the alpha channel)
    app/src/main/assets/scenes.json             what the app needs, with author and licence
Needs ffmpeg on PATH or in FFMPEG. Only freely licensed files are accepted.
Set SSL_CERT_FILE if your Python has no certificate bundle.

All coordinates in tools/scenes.json are fractions of the finished (cropped) photo.
"""
import html
import json
import os
import re
import shutil
import subprocess
import sys
import time
import urllib.parse
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
API = "https://commons.wikimedia.org/w/api.php"
UA = "generic-photo-build-script/1.0"
FFMPEG = os.environ.get("FFMPEG") or shutil.which("ffmpeg") or "C:/ffmpeg-7.0.1/bin/ffmpeg.exe"
FREE = re.compile(r"^(CC0|Public domain|CC BY(-SA)? [0-9.]+( [a-z]{2})?)$", re.I)
HEIGHT = 2400
MAX_ASPECT = 0.62  # width / height
MASK_WIDTH = 900


def get(url, tries=5):
    for i in range(tries):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": UA}), timeout=120) as r:
                return r.read()
        except Exception:
            if i == tries - 1:
                raise
            time.sleep(8 * (i + 1))


def plain(s):
    return re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", " ", s or ""))).strip()


def info(title):
    base = {"action": "query", "format": "json", "titles": title, "prop": "imageinfo", "iiprop": "url|size|extmetadata"}
    page = next(iter(json.loads(get(API + "?" + urllib.parse.urlencode(base)))["query"]["pages"].values()))
    ii = page["imageinfo"][0]
    # Wikimedia only serves a few standard thumbnail widths.
    want = 3840 if ii["width"] > ii["height"] else 1920
    url = ii["url"]
    if ii["width"] > want:
        sized = {**base, "iiprop": "url", "iiurlwidth": str(want)}
        p2 = next(iter(json.loads(get(API + "?" + urllib.parse.urlencode(sized)))["query"]["pages"].values()))
        url = p2["imageinfo"][0]["thumburl"]
    meta = ii.get("extmetadata", {})
    return {
        "url": url,
        "page": ii["descriptionurl"],
        "license": plain(meta.get("LicenseShortName", {}).get("value")),
        "licenseUrl": plain(meta.get("LicenseUrl", {}).get("value")),
        "artist": plain(meta.get("Artist", {}).get("value"))[:80],
    }


def run(args, **kw):
    return subprocess.run([FFMPEG, "-loglevel", "error", "-y", *args], check=True, **kw)


def dimensions(path):
    probe = os.path.join(os.path.dirname(FFMPEG), "ffprobe" + os.path.splitext(FFMPEG)[1])
    out = subprocess.run([probe, "-v", "error", "-select_streams", "v:0", "-show_entries", "stream=width,height",
                          "-of", "csv=p=0", path], check=True, capture_output=True, text=True).stdout.strip()
    w, h = out.split(",")[:2]
    return int(w), int(h)


def smooth(low, high, v):
    if v <= low:
        return 0.0
    if v >= high:
        return 1.0
    t = (v - low) / (high - low)
    return t * t * (3 - 2 * t)


def spans(polygon, y):
    """The x ranges a polygon covers at height y (all as fractions)."""
    xs = []
    for (x1, y1), (x2, y2) in zip(polygon, polygon[1:] + polygon[:1]):
        if (y1 <= y < y2) or (y2 <= y < y1):
            xs.append(x1 + (y - y1) * (x2 - x1) / (y2 - y1))
    xs.sort()
    return list(zip(xs[::2], xs[1::2]))


def sky_mask(photo, rule):
    """Alpha 0..255 per pixel: how much this pixel is sky."""
    w = MASK_WIDTH
    raw = run(["-i", photo, "-vf", f"scale={w}:-2", "-f", "rawvideo", "-pix_fmt", "rgb24", "-"], capture_output=True).stdout
    h = len(raw) // (3 * w)
    blue = rule.get("blue")  # [low, high]: how much bluer than red the sky is
    pale = rule.get("pale")  # clouds / haze: [brightness low, high, blue-red low, high]
    mask = bytearray(w * h)
    for row in range(h):
        y = (row + 0.5) / h
        if y >= rule["limit"]:
            break
        blocked = bytearray(w)
        for polygon in rule.get("exclude", []):
            for a, b in spans([tuple(p) for p in polygon], y):
                for x in range(max(int(a * w), 0), min(int(b * w + 1), w)):
                    blocked[x] = 1
        base = row * w
        for x in range(w):
            if blocked[x]:
                continue
            i = (base + x) * 3
            r, g, b = raw[i], raw[i + 1], raw[i + 2]
            a = smooth(blue[0], blue[1], b - r) if blue else 0.0
            if pale and a < 1.0:
                a = max(a, smooth(pale[0], pale[1], (r + g + b) / 3) * smooth(pale[2], pale[3], b - r))
            if a > 0:
                mask[base + x] = int(a * 255 + 0.5)
    if rule.get("connected", True):
        drop_islands(mask, w, h, rule.get("keepArea", 4000))
    return soften(mask, w, h), w, h


def drop_islands(mask, w, h, keep_area):
    """Clears patches that don't touch the top edge and are small: blue windows, tiles, flags."""
    seen = bytearray(w * h)
    for start in range(w * h):
        if mask[start] < 40 or seen[start]:
            continue
        seen[start] = 1
        stack, patch, top = [start], [start], False
        while stack:
            p = stack.pop()
            x = p % w
            if p < w:
                top = True
            for q in (p - w if p >= w else -1, p + w if p + w < w * h else -1,
                      p - 1 if x > 0 else -1, p + 1 if x < w - 1 else -1):
                if q >= 0 and not seen[q] and mask[q] >= 40:
                    seen[q] = 1
                    stack.append(q)
                    patch.append(q)
        if not top and len(patch) < keep_area:
            for p in patch:
                mask[p] = 0


def soften(mask, w, h):
    """A 3x3 average, then a little gain: the edge gets smooth and covers the old sky's blue fringe."""
    out = bytearray(w * h)
    for row in range(h):
        up, down = max(row - 1, 0) * w, min(row + 1, h - 1) * w
        base = row * w
        for x in range(w):
            l, r = max(x - 1, 0), min(x + 1, w - 1)
            total = (mask[up + l] + mask[up + x] + mask[up + r] + mask[base + l] + mask[base + x] + mask[base + r]
                     + mask[down + l] + mask[down + x] + mask[down + r])
            out[base + x] = min(255, total * 13 // 90)
    return out


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    cache = sys.argv[1]
    os.makedirs(cache, exist_ok=True)
    scenes = json.load(open(os.path.join(ROOT, "tools", "scenes.json"), encoding="utf-8"))
    outdir = os.path.join(ASSETS, "scenes")
    os.makedirs(outdir, exist_ok=True)
    only = set(sys.argv[2:])
    manifest_path = os.path.join(ASSETS, "scenes.json")
    kept = {e["id"]: e for e in json.load(open(manifest_path, encoding="utf-8"))} if only and os.path.exists(manifest_path) else {}
    manifest = []
    for s in scenes:
        if only and s["id"] not in only:
            if s["id"] in kept:
                manifest.append(kept[s["id"]])
            continue
        meta_file = os.path.join(cache, s["source"] + ".json")
        raw = os.path.join(cache, s["source"] + ".src.jpg")
        if os.path.exists(meta_file) and os.path.exists(raw):
            meta = json.load(open(meta_file, encoding="utf-8"))
        else:
            meta = info(s["file"])
            time.sleep(2)
            open(raw, "wb").write(get(meta["url"]))
            json.dump(meta, open(meta_file, "w", encoding="utf-8"), ensure_ascii=False)
            time.sleep(4)
        if not FREE.match(meta["license"]):
            sys.exit(f"{s['file']}: licence '{meta['license']}' is not a free licence")

        w, h = dimensions(raw)
        cw, ch = (round(h * MAX_ASPECT), h) if w / h > MAX_ASPECT else (w, h)
        x = min(max(round(s.get("fx", 0.5) * w - cw / 2), 0), w - cw)
        photo = os.path.join(outdir, s["id"] + ".webp")
        run(["-i", raw, "-vf", f"crop={cw}:{ch}:{x}:0,scale=-2:{min(HEIGHT, ch)}:flags=lanczos", "-frames:v", "1",
             "-c:v", "libwebp", "-quality", "82", "-compression_level", "6", "-map_metadata", "-1", photo])

        mask, mw, mh = sky_mask(photo, s["sky"])
        rgba = bytearray(b"\xff" * (mw * mh * 4))
        rgba[3::4] = mask
        run(["-f", "rawvideo", "-pix_fmt", "rgba", "-s", f"{mw}x{mh}", "-i", "-", "-frames:v", "1",
             "-compression_level", "9", os.path.join(outdir, s["id"] + "_sky.png")], input=bytes(rgba))

        entry = {k: s[k] for k in ("id", "title", "focusY", "horizon", "sun", "moon") if k in s}
        entry.update({
            "water": s.get("water"), "floods": s.get("floods", []), "lamps": s.get("lamps", []),
            "artist": re.sub(r"^User:", "", meta["artist"]) or "Bilinmiyor", "license": meta["license"],
            "licenseUrl": meta["licenseUrl"], "source": meta["page"],
        })
        manifest.append(entry)
        sky = sum(1 for a in mask if a > 127) / len(mask)
        print(f"{s['id']:14s} {os.path.getsize(photo) // 1024} KB photo, sky {sky:.0%}  {meta['license']}  {meta['artist'][:40]}")
    with open(os.path.join(ASSETS, "scenes.json"), "w", encoding="utf-8", newline="\n") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=1)
    print(len(manifest), "scenes")


main()
