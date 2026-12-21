"""Builds the ezan recordings the app can play as its notification sound.

    python tools/ezan.py <download-cache-dir>

Writes app/src/main/res/raw/ezan_<voice>[_sabah].ogg: one mono Ogg Vorbis file per recording, silence
trimmed from both ends, loudness evened out, a short fade at both ends. The credits shown in the app
(`notify/Ezan.kt`) must match the sources below.

Only freely licensed recordings are accepted. For a Wikimedia Commons file the licence is read from
Commons and anything but CC0, public domain, CC BY or CC BY-SA is refused. The Khalaf recordings come from
a GitHub repository whose README says they are the author's own, under CC BY 4.0; the script reads that
sentence at the pinned commit and stops if it is gone. Famous müezzins' recordings (Alafasy, Özcan, ...) are
copyrighted and the Islamic Network's terms give no permission to use them, so they are not here.
Needs ffmpeg with libvorbis on PATH or in FFMPEG. Set SSL_CERT_FILE if your Python has no certificate bundle.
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
RAW = os.path.join(ROOT, "app", "src", "main", "res", "raw")
API = "https://commons.wikimedia.org/w/api.php"
UA = "generic-audio-build-script/1.0"
FFMPEG = os.environ.get("FFMPEG") or shutil.which("ffmpeg") or "C:/ffmpeg-7.0.1/bin/ffmpeg.exe"
FFPROBE = os.path.join(os.path.dirname(FFMPEG), "ffprobe" + os.path.splitext(FFMPEG)[1])
FREE = re.compile(r"^(CC0|Public domain|CC BY(-SA)? [0-9.]+)$", re.I)

KHALAF = "https://raw.githubusercontent.com/nandxorandor/Athan/ad2bf1799add51cca4aaf1f123b1c212378c7786/"
KHALAF_LICENCE = "The three `Developer_Athan-*` recordings are mine, under CC BY 4.0."

# file name (without .ogg) -> where it comes from
SOURCES = {
    "ezan_khalaf": ("github", KHALAF + "app/src/main/assets/athan/developer/Developer_Athan-1.mp3"),
    "ezan_khalaf_sabah": ("github", KHALAF + "app/src/main/assets/athan/fajr/Developer_Athan-3_Fajr.mp3"),
    "ezan_adam": ("commons", "File:Beautiful adhan.ogg"),
    "ezan_aaqib": ("commons", "File:The Adhan - Muslim Call to Prayer - Aaqib Azeez.mp3"),
    "ezan_medine": ("commons", "File:33937 ejaz215 call-to-prayer-from-the-prophet-s-mo.ogg"),
}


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


def commons(title):
    q = {"action": "query", "format": "json", "titles": title, "prop": "imageinfo", "iiprop": "url|extmetadata"}
    page = next(iter(json.loads(get(API + "?" + urllib.parse.urlencode(q)))["query"]["pages"].values()))
    ii = page["imageinfo"][0]
    meta = ii["extmetadata"]
    licence = plain(meta["LicenseShortName"]["value"])
    if not FREE.match(licence):
        sys.exit(f"{title}: licence {licence!r} is not free enough")
    print(f"  {title}: {licence}, {plain(meta['Artist']['value'])}")
    return ii["url"].split("?")[0]


def run(*args):
    return subprocess.run([FFMPEG, "-loglevel", "error", "-y", *args], check=True)


def seconds(path):
    out = subprocess.run([FFPROBE, "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", path],
                         check=True, capture_output=True, text=True).stdout
    return float(out)


def make(name, source, cache):
    kind, where = source
    if kind == "commons":
        where = commons(where)
    raw = os.path.join(cache, os.path.basename(urllib.parse.urlparse(where).path))
    if not os.path.exists(raw):
        with open(raw, "wb") as f:
            f.write(get(where))
    trim = "silenceremove=start_periods=1:start_threshold=-50dB"
    # Trimming the end is trimming the start of the reversed sound.
    wav = os.path.join(cache, name + ".wav")
    run("-i", raw, "-vn", "-ac", "1", "-ar", "44100",
        "-af", f"{trim},areverse,{trim},areverse,loudnorm=I=-16:TP=-1.5:LRA=11", wav)
    length = seconds(wav)
    os.makedirs(RAW, exist_ok=True)
    out = os.path.join(RAW, name + ".ogg")
    run("-i", wav, "-af", f"afade=t=in:d=0.3,afade=t=out:st={length - 1.5:.2f}:d=1.5",
        "-c:a", "libvorbis", "-q:a", "1", "-map_metadata", "-1", out)
    print(f"  {name}.ogg: {length:.0f} s, {os.path.getsize(out) // 1024} KB")


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    cache = sys.argv[1]
    os.makedirs(cache, exist_ok=True)
    readme = get(KHALAF + "README.md").decode("utf-8")
    if KHALAF_LICENCE not in readme:
        sys.exit("The Khalaf licence sentence is no longer in the README at the pinned commit.")
    for name, source in SOURCES.items():
        make(name, source, cache)


if __name__ == "__main__":
    main()
