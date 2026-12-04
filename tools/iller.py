"""Builds app/src/main/assets/iller.json: Turkey's 81 provinces with their centre coordinates,
looked up in the Open-Meteo geocoder. Set SSL_CERT_FILE if your Python has no certificate bundle.
"""
import json
import os
import sys
import time
import urllib.parse
import urllib.request

ILLER = """Adana Adıyaman Afyonkarahisar Ağrı Amasya Ankara Antalya Artvin Aydın Balıkesir Bilecik Bingöl Bitlis
Bolu Burdur Bursa Çanakkale Çankırı Çorum Denizli Diyarbakır Edirne Elazığ Erzincan Erzurum Eskişehir
Gaziantep Giresun Gümüşhane Hakkari Hatay Isparta Mersin İstanbul İzmir Kars Kastamonu Kayseri Kırklareli
Kırşehir Kocaeli Konya Kütahya Malatya Manisa Kahramanmaraş Mardin Muğla Muş Nevşehir Niğde Ordu Rize
Sakarya Samsun Siirt Sinop Sivas Tekirdağ Tokat Trabzon Tunceli Şanlıurfa Uşak Van Yozgat Zonguldak Aksaray
Bayburt Karaman Kırıkkale Batman Şırnak Bartın Ardahan Iğdır Yalova Karabük Kilis Osmaniye Düzce""".split()
# Provinces whose centre town carries another name.
SEARCH = {"Hatay": "Antakya", "Kocaeli": "İzmit", "Sakarya": "Adapazarı", "Afyonkarahisar": "Afyonkarahisar"}
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def search(name):
    url = "https://geocoding-api.open-meteo.com/v1/search?" + urllib.parse.urlencode(
        {"name": name, "count": 20, "language": "tr", "format": "json", "countryCode": "TR"})
    req = urllib.request.Request(url, headers={"User-Agent": "generic-build-script/1.0"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.load(r).get("results", [])


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    assert len(ILLER) == 81, len(ILLER)
    out, missing = [], []
    for il in ILLER:
        res = search(SEARCH.get(il, il))
        rank = {"PPLC": 0, "PPLA": 1, "PPLA2": 2, "PPL": 3}
        res = [r for r in res if r.get("feature_code") in rank]
        res.sort(key=lambda r: (rank[r["feature_code"]], -(r.get("population") or 0)))
        if not res:
            missing.append(il)
            continue
        r = res[0]
        out.append({"name": il, "lat": round(r["latitude"], 4), "lon": round(r["longitude"], 4)})
        print(f"{il:16s} {r['name']:18s} {r.get('feature_code'):6s} {r.get('admin1','')}: {r['latitude']:.3f},{r['longitude']:.3f}")
        time.sleep(0.2)
    if missing:
        sys.exit("not found: " + ", ".join(missing))
    # Turkey lies between 35.8–42.2 N and 25.6–44.9 E.
    for p in out:
        assert 35.8 <= p["lat"] <= 42.2 and 25.6 <= p["lon"] <= 44.9, p
    with open(os.path.join(ROOT, "app", "src", "main", "assets", "iller.json"), "w", encoding="utf-8", newline="\n") as f:
        json.dump(out, f, ensure_ascii=False, separators=(",", ":"))
    print(len(out), "provinces")


main()
