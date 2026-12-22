"""Draws the Play Store icon (512x512) and feature graphic (1024x500) with headless Edge.

    python store/play/graphics.py
"""
import pathlib, re, subprocess, tempfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
OUT = ROOT / "store" / "play"
RES = ROOT / "app" / "src" / "main" / "res" / "drawable"
EDGE = r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"


def icon_svg():
    xml = (RES / "ic_launcher_foreground.xml").read_text(encoding="utf-8")
    paths = "".join(
        f'<path fill="#{c[2:]}" d="{d}"/>'
        for c, d in re.findall(r'fillColor="#([0-9A-Fa-f]{8})"\s+android:pathData="([^"]+)"', xml)
    )
    return (
        '<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="18 18 72 72">'
        '<linearGradient id="g" gradientUnits="userSpaceOnUse" x1="54" y1="0" x2="54" y2="108">'
        '<stop offset="0" stop-color="#0B2F45"/><stop offset=".6" stop-color="#0F5C46"/>'
        '<stop offset="1" stop-color="#0A3D2F"/></linearGradient>'
        f'<rect width="108" height="108" fill="url(#g)"/>{paths}</svg>'
    )


def feature_html():
    photo = (ROOT / "app/src/main/assets/scenes/ortakoy.webp").as_uri()
    return f"""<meta charset="utf-8"><style>
body{{margin:0;width:1024px;height:500px;overflow:hidden;font-family:'Segoe UI',sans-serif;color:#fff;
background:url('{photo}') center 46%/cover}}
.s{{position:absolute;inset:0;background:linear-gradient(90deg,rgba(8,40,32,.94) 0,rgba(8,40,32,.75) 42%,rgba(8,40,32,0) 72%)}}
.t{{position:absolute;left:64px;top:128px}}
h1{{margin:0;font-size:104px;line-height:1.1;color:#E9C873}}
p{{margin:12px 0 0;font-size:34px;line-height:1.45}}
.c{{position:absolute;right:12px;bottom:8px;font-size:14px;text-shadow:0 1px 3px #000}}
</style><div class="s"></div><div class="t"><h1>Namazım</h1>
<p>Namaz vakitleri · Kur'an<br>Namaz takibi · Kıble</p></div>
<div class="c">Fotoğraf: Jakub Hałun, CC BY 4.0, kırpıldı</div>"""


def shoot(source, name, width, height):
    with tempfile.TemporaryDirectory() as tmp:
        page = pathlib.Path(tmp) / "page.html"
        page.write_text(source, encoding="utf-8")
        subprocess.run(
            [EDGE, "--headless", "--disable-gpu", "--hide-scrollbars", "--allow-file-access-from-files",
             "--force-device-scale-factor=1", f"--user-data-dir={tmp}/profile",
             f"--window-size={width},{height}", f"--screenshot={OUT / name}", page.as_uri()],
            check=True, capture_output=True, timeout=60,
        )


shoot('<meta charset="utf-8"><style>body{margin:0}svg{display:block}</style>' + icon_svg(), "icon-512.png", 512, 512)
shoot(feature_html(), "feature-1024x500.png", 1024, 500)
