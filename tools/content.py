"""Builds the religious texts the app shows, ONLY from published sources, copied verbatim.

    python tools/content.py <dir with the downloads>

Downloads (put them in one folder):
  tr.diyanet.txt   https://tanzil.net/trans/tr.diyanet          Turkish meaning (Diyanet İşleri), non-commercial use
  tr.translit.txt  https://tanzil.net/trans/tr.transliteration  Turkish reading of the Arabic
  uthmani.json     cdn.jsdelivr.net/gh/fawazahmed0/quran-api@1/editions/ara-quranuthmanihaf.min.json
                   the Arabic: King Fahd Qur'an Complex's Hafs text (qurancomplex.gov.sa)
  tur-nawawi.json  cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/tur-nawawi.min.json  Nevevî's Forty Hadith

This script only SELECTS (which verses, which hadith, and for widgets an exact sentence cut
from a hadith). It never writes or edits religious text; an excerpt that isn't a literal part
of its source stops the build.
"""
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")

SURAS = (
    "Fâtiha Bakara Âl-i_İmrân Nisâ Mâide En'âm A'râf Enfâl Tevbe Yûnus Hûd Yûsuf Ra'd İbrâhîm Hicr Nahl İsrâ Kehf "
    "Meryem Tâhâ Enbiyâ Hac Mü'minûn Nûr Furkân Şuarâ Neml Kasas Ankebût Rûm Lokmân Secde Ahzâb Sebe' Fâtır Yâsîn "
    "Sâffât Sâd Zümer Mü'min Fussilet Şûrâ Zuhruf Duhân Câsiye Ahkâf Muhammed Fetih Hucurât Kâf Zâriyât Tûr Necm "
    "Kamer Rahmân Vâkıa Hadîd Mücâdele Haşr Mümtehine Saf Cuma Münâfikûn Tegâbün Talâk Tahrîm Mülk Kalem Hâkka "
    "Meâric Nûh Cin Müzzemmil Müddessir Kıyâme İnsân Mürselât Nebe' Nâziât Abese Tekvîr İnfitâr Mutaffifîn İnşikâk "
    "Bürûc Târık A'lâ Gâşiye Fecr Beled Şems Leyl Duhâ İnşirâh Tîn Alak Kadir Beyyine Zilzâl Âdiyât Kâria Tekâsür "
    "Asr Hümeze Fîl Kureyş Mâûn Kevser Kâfirûn Nasr Tebbet İhlâs Felak Nâs"
).replace("_", " ")
SURAS = re.findall(r"Âl-i İmrân|\S+", SURAS)

# (sura, first verse, last verse) shown as "ayet of the moment".
AYETS = [
    (2, 45, 45), (2, 152, 152), (2, 153, 153), (2, 186, 186), (2, 238, 238), (3, 139, 139), (3, 159, 159),
    (3, 200, 200), (4, 103, 103), (5, 2, 2), (6, 162, 162), (7, 56, 56), (7, 199, 199), (8, 46, 46), (9, 51, 51),
    (11, 114, 114), (11, 115, 115), (13, 28, 28), (14, 7, 7), (16, 90, 90), (16, 97, 97), (16, 127, 127),
    (17, 23, 23), (17, 78, 78), (20, 14, 14), (20, 130, 130), (25, 63, 63), (29, 45, 45), (29, 69, 69),
    (31, 17, 17), (31, 18, 18), (33, 41, 42), (33, 56, 56), (39, 53, 53), (40, 60, 60), (41, 34, 34),
    (49, 10, 10), (49, 12, 12), (49, 13, 13), (50, 16, 16), (51, 56, 56), (57, 4, 4), (59, 18, 18),
    (62, 10, 10), (64, 11, 11), (65, 3, 3), (87, 14, 15), (93, 3, 5), (94, 5, 6), (103, 1, 3),
]

# (id, title, sura, first, last, times to repeat). The first block is read in the morning.
DUAS = [
    ("ayetelkursi", "Âyetü'l-Kürsî", 2, 255, 255, 1),
    ("ihlas", "İhlâs Sûresi", 112, 1, 4, 3),
    ("felak", "Felak Sûresi", 113, 1, 5, 3),
    ("nas", "Nâs Sûresi", 114, 1, 6, 3),
    ("fatiha", "Fâtiha Sûresi", 1, 1, 7, 1),
    ("rabbena_atina", "Dünya ve ahiret iyiliği", 2, 201, 201, 1),
    ("kalp", "Kalbin doğru yolda kalması", 3, 8, 8, 1),
    ("namaz_14", "Namazda devamlılık", 14, 40, 41, 1),
    ("rahmet", "Rahmet ve kurtuluş", 18, 10, 10, 1),
    ("gonul", "Gönül ferahlığı ve kolaylık", 20, 25, 28, 1),
    ("ilim", "İlmin artması", 20, 114, 114, 1),
    ("yunus", "Yûnus peygamberin duası", 21, 87, 87, 1),
    ("bagislanma", "Bağışlanma ve merhamet", 23, 118, 118, 1),
    ("aile", "Aile için", 25, 74, 74, 1),
    ("hayir", "Hayra muhtaç olunca", 28, 24, 24, 1),
    ("kardesler", "Müminler için", 59, 10, 10, 1),
    ("adem", "Âdem ile Havvâ'nın duası", 7, 23, 23, 1),
    ("yuk", "Gücün yetmeyeceği yükten korunma", 2, 286, 286, 1),
    ("tevekkul", "Tevekkül", 9, 129, 129, 1),
    ("giris", "Bir işe doğrulukla başlama", 17, 80, 80, 1),
    ("sukur", "Şükür", 27, 19, 19, 1),
]

# Nevevî's Forty Hadith: number -> sentence for the widget (None = the whole text fits).
# Left out on purpose: legal or warlike reports that need a scholar's context, very long
# narrations, and entries with copying errors in this source (5, 29).
HADIS = {
    1: ("Ameller ancak niyetlere göredir", "niyet ettiği şey vardır."),
    3: ("İslam beş esas üzerine", "Ramazan orucunu tutmak."),
    7: ("Din nasihattir", "(samimiyettir)."),
    9: ("Size neyi yasakladıysam", "gücünüz yettiği ölçüde onu yapın."),
    11: ("Sana şüphe vereni", "vermeyene yönel."),
    12: ("Kişinin kendisini ilgilendirmeyen", "güzelliğindendir."),
    13: ("Sizden biriniz, kendisi için", "iman etmiş olmaz."),
    15: ("Allah’a ve ahiret gününe iman eden ya hayır", "ya da sussun."),
    16: None,
    18: ("Nerede olursan ol", "güzel ahlakla davran."),
    20: ("İnsanların peygamberlik sözlerinden", "dilediğini yap!"),
    21: ("Allah’a inandım de", "dosdoğru ol!"),
    22: None,
    23: ("Temizlik imanın yarısıdır.", "Temizlik imanın yarısıdır."),
    26: ("Güzel söz sadakadır.", "Güzel söz sadakadır."),
    27: ("İyilik (birr), güzel ahlaktır.", "insanların bilmesini istemediğin şeydir."),
    31: ("Dünyaya karşı zahit ol", "insanlar seni sevsin."),
    32: ("Zarar vermek de yoktur", "karşılık vermek de yoktur."),
    35: ("Müslüman Müslümanın kardeşidir.", "onu hor görmez."),
    36: ("Kim bir müminin dünyalık", "sıkıntılarından birini giderir."),
    37: None,
    40: ("Dünyada tıpkı bir yabancı", "yolcu gibi ol."),
    42: ("Ey Ademoğlu! Sen Bana dua ettiğin", "seni bağışlarım."),
}


def load_lines(path):
    out = {}
    for line in open(path, encoding="utf-8"):
        m = re.match(r"^(\d+)\|(\d+)\|(.*)$", line.rstrip("\r\n"))
        if m:
            out[(int(m[1]), int(m[2]))] = m[3].strip()
    assert len(out) == 6236, (path, len(out))
    return out


def passage(tr, sura, first, last):
    """The meaning of verses first..last. This translation renders some verses together (the same
    line is repeated for each), so the range grows to the whole group and repeats are dropped."""
    while (sura, first - 1) in tr and tr[(sura, first - 1)] == tr[(sura, first)]:
        first -= 1
    while (sura, last + 1) in tr and tr[(sura, last + 1)] == tr[(sura, last)]:
        last += 1
    parts = []
    for v in range(first, last + 1):
        if not parts or parts[-1] != tr[(sura, v)]:
            parts.append(tr[(sura, v)])
    return first, last, " ".join(parts)


def ref(sura, first, last):
    verses = str(first) if first == last else f"{first}-{last}"
    return f"{SURAS[sura - 1]} Sûresi, {sura}:{verses}"


def dump(name, data):
    with open(os.path.join(ASSETS, name), "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, ensure_ascii=False, indent=1)
    print(name, len(data))


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    src = sys.argv[1]
    assert len(SURAS) == 114, len(SURAS)
    tr = load_lines(os.path.join(src, "tr.diyanet.txt"))
    reading = load_lines(os.path.join(src, "tr.translit.txt"))
    arabic = {(v["chapter"], v["verse"]): v["text"] for v in
              json.load(open(os.path.join(src, "uthmani.json"), encoding="utf-8"))["quran"]}
    assert len(arabic) == 6236

    os.makedirs(ASSETS, exist_ok=True)
    ayets = []
    for sura, first, last in AYETS:
        first, last, text = passage(tr, sura, first, last)
        ayets.append({"ref": ref(sura, first, last), "tr": text,
                      "ar": " ".join(arabic[(sura, v)] for v in range(first, last + 1))})
    dump("ayet.json", ayets)

    duas = []
    for dua_id, title, sura, first, last, repeat in DUAS:
        first, last, text = passage(tr, sura, first, last)
        verses = range(first, last + 1)
        duas.append({"id": dua_id, "title": title, "ref": ref(sura, first, last), "repeat": repeat,
                     "ar": " ".join(arabic[(sura, v)] for v in verses),
                     "okunus": " ".join(reading[(sura, v)] for v in verses), "tr": text})
    dump("dua.json", duas)

    book = {h["hadithnumber"]: h["text"].strip() for h in
            json.load(open(os.path.join(src, "tur-nawawi.json"), encoding="utf-8"))["hadiths"]}
    hadis = []
    for number, cut in HADIS.items():
        text = book[number]
        m = re.search(r"\s*\[([^\[\]]+)\]\s*\.?\s*$", text)
        source = m[1] if m else ""
        body = text[: m.start()].strip() if m else text
        if cut is None:
            short = body
        else:
            start = body.index(cut[0])
            end = body.index(cut[1], start) + len(cut[1])
            short = body[start:end]
        assert short in text, (number, short)
        hadis.append({"no": number, "text": body, "short": short, "source": source,
                      "ref": f"Nevevî, Kırk Hadis, {number}"})
    dump("hadis.json", hadis)


main()
