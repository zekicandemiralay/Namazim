"""Builds the religious texts the app shows, ONLY from published sources, copied verbatim.

    python tools/content.py <dir with the downloads>

Downloads (put them in one folder):
  tr.diyanet.txt   https://tanzil.net/trans/tr.diyanet          Turkish meaning (Diyanet İşleri), non-commercial use
  tr.translit.txt  https://tanzil.net/trans/tr.transliteration  Turkish reading of the Arabic
  uthmani.json     cdn.jsdelivr.net/gh/fawazahmed0/quran-api@1/editions/ara-quranuthmanihaf.min.json
                   the Arabic: King Fahd Qur'an Complex's Hafs text (qurancomplex.gov.sa)
  tur-nawawi.json  cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/tur-nawawi.min.json  Nevevî's Forty Hadith
  tur-bukhari.json, tur-tirmidhi.json, tur-abudawud.json, tur-ibnmajah.json
                   cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/tur-<book>.json
  tr.vakfi.txt     https://tanzil.net/trans/tr.vakfi            Turkish meaning (Diyanet Vakfı), non-commercial use:
                   the meal of the whole-Qur'an reader, because it is the one the Turkish recording reads
  info.json        cdn.jsdelivr.net/gh/fawazahmed0/quran-api@1/info.json   where each surah was sent, juz borders

This script only SELECTS (which verses, which hadith, and for widgets an exact sentence cut
from a hadith; the hadith outside Nevevî are listed in hadis_secim.tsv by their first and last
words). It never writes or edits religious text; an excerpt that isn't a literal part of its
source stops the build. The only changes made to a source text:
  - hadith: runs of spaces and the invisible soft hyphens of the scan are removed, and the printed
    book's own apparatus after the report (cross references, grading notes, commentary) is left off;
  - Arabic: this copy of the King Fahd text has a stray space between an open tanween and the letter
    that carries it ("نُورࣰ ا" for "نُورࣰا"); that space, and nothing else, is closed (see `joined`).

The hadith source does not name the Turkish translator (except for Nevevî) and has typing
errors; they are shown as they are.
"""
import json
import os
import re
import sys
import unicodedata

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

# The ayets the app shows (sura:verses), in the order of the Mushaf.
AYETS = """
1:5 1:6-7 2:21 2:43 2:45-46 2:107 2:110 2:115 2:127 2:128 2:147 2:148 2:152 2:153 2:155 2:163 2:172 2:186
2:195 2:201 2:208 2:238 2:245 2:254 2:256 2:261 2:262 2:263 2:267 2:268 2:269 2:271 2:274 2:276 2:277 2:280
2:281 2:284 3:2 3:5 3:8 3:9 3:26 3:29 3:31 3:53 3:92 3:102 3:104 3:109 3:129 3:132 3:133 3:134 3:135 3:138
3:139 3:145 3:159 3:160 3:173 3:185 3:189 3:190 3:191 3:193 3:194 3:200 4:28 4:29 4:31 4:32 4:40 4:58 4:69
4:85 4:86 4:87 4:103 4:106 4:110 4:122 4:124 4:125 4:126 4:134 4:147 4:148 4:149 4:175 5:2 5:7 5:9 5:16 5:39
5:100 5:120 6:17 6:18 6:32 6:48 6:54 6:59 6:60 6:96 6:97 6:102 6:103 6:115 6:120 6:132 6:153 6:160 6:162 6:164
6:165 7:23 7:29 7:31 7:35 7:55 7:56 7:128 7:151 7:180 7:199 7:200 7:201 7:204 7:205 8:2-3 8:24 8:29 8:46 9:18
9:51 9:72 9:104 9:105 9:112 9:119 9:128 9:129 10:5 10:6 10:9 10:25 10:26 10:44 10:55 10:57 10:62-63 10:67
10:107 10:109 11:6 11:23 11:90 11:112 11:114 11:115 11:123 12:86 12:101 13:28 13:29 14:7 14:24-25 14:34 14:38
14:39 14:40 14:41 15:21 15:49-50 15:85 15:98-99 16:18 16:19 16:53 16:65 16:78 16:90 16:91 16:96 16:97 16:98-99
16:114 16:125 16:127 16:128 17:19 17:23 17:24 17:25 17:26 17:29 17:34 17:35 17:36 17:37 17:44 17:53 17:70
17:78 17:79 17:80 17:81 17:82 17:84 17:110 17:111 18:10 18:23-24 18:46 18:109 18:110 19:65 19:76 19:96 20:7
20:8 20:14 20:82 20:114 20:130 20:132 21:35 21:47 21:83 21:89 21:94 21:107 22:63 22:70 23:1-2 23:8-9 23:57-61
23:62 23:96 23:97-98 23:116 23:118 24:41 24:52 24:56 25:58 25:61-62 25:63 25:64 25:67 25:71 25:72 25:73 25:74
26:217-220 27:19 27:73 27:88 27:89 28:24 28:56 28:60 28:73 28:83 28:88 29:7 29:8 29:45 29:57 29:58-59 29:60
29:64 29:69 30:17-18 30:19 30:21 30:22 30:23 30:30 30:38 30:46 30:50 30:54 30:60 31:12 31:17 31:18 31:22 31:27
31:34 33:3 33:21 33:41-42 33:43 33:45-47 33:56 33:70-71 34:39 35:2 35:3 35:5 35:15 36:12 36:82-83 37:180-182
38:29 39:9 39:10 39:17-18 39:33-34 39:42 39:53 39:54 39:62 40:3 40:55 40:60 40:61 40:64 40:65 41:33 41:34
41:39 41:46 41:53 42:11 42:19 42:25-26 42:27 42:28 42:40 45:13 46:13 47:33 48:4 49:6 49:10 49:12 49:13 49:18
50:16 50:39-40 51:15-16 51:17-18 51:20-21 51:55 51:56 51:58 52:48-49 53:39-40 53:42 54:17 54:49 55:1-4 55:5-6
55:7-9 55:26-27 55:29 55:46 55:60 55:78 56:74 57:1-2 57:3 57:4 57:5-6 57:7 57:9 57:11 57:28 59:10 59:18 59:19
59:21 59:22 59:23 59:24 60:8 61:2-3 62:1 62:9 62:10 63:9 63:10 63:11 64:1 64:3 64:4 64:11 64:15 64:16 64:17
65:2-3 67:1-2 67:12 67:13-14 67:15 67:23 67:30 68:4 72:18 73:9 73:19 75:14-15 75:36 76:25-26 81:27-29 82:6-8
84:6 85:14-15 87:1-3 87:14-15 89:27-30 90:12-16 91:9-10 92:5-7 93:3-5 93:6-8 93:9-11 94:5-6 94:7-8 96:1-5
99:7-8 103:1-3 108:1-3 112:1-4 113:1-5 114:1-6
"""

# Shown at their time of day or week; everything else takes turns the rest of the time.
AYET_WHEN = {
    "sabah": "6:96 7:205 17:78 20:130 30:17-18 33:41-42 40:55 50:39-40 76:25-26 113:1-5",
    "gece": "3:190 6:60 10:67 17:79 25:64 28:73 30:23 39:9 39:42 40:61 51:17-18 52:48-49",
    "cuma": "7:31 9:18 33:56 62:1 62:9 62:10 72:18",
}

# Verses of prostration (Hanafi count): reading one calls for a prostration, so none is shown.
SAJDA = {(7, 206), (13, 15), (16, 50), (17, 109), (19, 58), (22, 18), (25, 60), (27, 26), (32, 15), (38, 24),
         (41, 38), (53, 62), (84, 21), (96, 19)}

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


# The collections hadis_secim.tsv takes from, and the name each is cited by.
COLLECTIONS = {"bukhari": "Buhârî", "tirmidhi": "Tirmizî", "abudawud": "Ebû Dâvûd", "ibnmajah": "İbn Mâce"}

# Where the printed book's own apparatus starts. Anything after it is not the report: Bukhari's
# entries, for one, can go on into a commentary that quotes sayings from other books.
APPARATUS = re.compile(
    r"Diğer\s*[Tt]ahri[cç]|Tahric|Tekrar(?:ı|ları)?\s*:|Tirm[iî]z[îi]\s*:|\(?Tirmiz[îi] dedi|Tirm[iî]z[îi] riv[âa]yet|"
    r"Bu [Hh]ad[îi]s|Ebu? Dav[uû]d dedi|Ebû Dâvûd dedi|Ebû Îsâ|Ebu İsa|"
    r"\((?:Buhar|Buhâr|Müslim|Ebû D|Ebu D|Nes|İbn|Tirmiz|Ahmed|Dârim|Darim|Ayrıca)|AÇIKLAMA|Fethu'?l-?\s*Bari|"
    r"İzah\s*:|Not\s*:|Bu konuda|Bu bâbda|Bu babda|Hadisin senedi|Müslim, zühd|Ayrıca bu had|"
    r"Ebu Fatime \(r\.a\.\)'in hadisini"
)

# Longest text a widget can show.
WIDGET_LIMIT = 230


def sound(book, grades):
    """Bukhari is accepted as a whole; the others only where graded sound or good by someone
    and weak by no one."""
    if book == "bukhari":
        return True
    words = " | ".join(g["grade"] for g in grades).lower()
    if re.search(r"daif|da'if|maudu|mawdu|munkar|shadh|batil|mursal|mudallas", words):
        return False
    return "sahih" in words or "hasan" in words


def selected_hadis(src):
    books, out, seen = {}, [], set()
    for line in open(os.path.join(ROOT, "tools", "hadis_secim.tsv"), encoding="utf-8"):
        book, number, when, first_words, last_words = line.rstrip("\r\n").split("\t")
        number = int(number)
        assert (book, number) not in seen and when in ("", "sabah", "gece", "cuma"), (book, number, when)
        seen.add((book, number))
        if book not in books:
            data = json.load(open(os.path.join(src, f"tur-{book}.json"), encoding="utf-8"))
            books[book] = {h["hadithnumber"]: h for h in data["hadiths"]}
        item = books[book][number]
        assert sound(book, item.get("grades", [])), (book, number, item.get("grades"))
        raw = " ".join(item["text"].replace("\u00ad", "").split())
        cut = APPARATUS.search(raw)
        text = (raw[: cut.start()] if cut else raw).strip().rstrip("(").strip()
        # Fails if the words are missing, or only appear after the report ends.
        start = text.index(first_words)
        short = text[start: text.index(last_words, start) + len(last_words)]
        assert len(short) <= WIDGET_LIMIT, (book, number, len(short))
        entry = {"no": number, "text": text, "short": short, "source": "", "ref": f"{COLLECTIONS[book]}, no. {number}"}
        if when:
            entry["when"] = when
        out.append(entry)
    return out


# Open fathatan or dammatan, a space, then the alef or alef maqsura that belongs to the same word.
SPLIT_WORD = re.compile("([\u08f0\u08f1]) (?=[\u0627\u0649])")


def joined(arabic):
    """The Arabic text without the source's stray spaces inside words."""
    fixed = SPLIT_WORD.sub(r"\1", arabic)
    # No word may be left that is only a bare alef or alef maqsura with its marks.
    for word in fixed.split():
        letters = [c for c in word if unicodedata.category(c) not in ("Mn", "Lm")]
        assert letters not in (["\u0627"], ["\u0649"]), (word, arabic)
    return fixed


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


def dump(name, data, say=True):
    with open(os.path.join(ASSETS, name), "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, ensure_ascii=False, indent=1)
    if say:
        print(name, len(data))


def whole_quran(src, arabic):
    """Every verse, one file a surah, and an index of the surahs, the juz and the verses of prostration."""
    meal = load_lines(os.path.join(src, "tr.vakfi.txt"))
    info = json.load(open(os.path.join(src, "info.json"), encoding="utf-8"))["chapters"]
    assert len(info) == 114

    os.makedirs(os.path.join(ASSETS, "quran"), exist_ok=True)
    suras, juz, count = [], [], 0
    for sura, chapter in enumerate(info, start=1):
        assert chapter["chapter"] == sura and chapter["revelation"] in ("Mecca", "Madina"), chapter["chapter"]
        verses = [v["verse"] for v in chapter["verses"]]
        assert verses == list(range(1, len(verses) + 1)) and (sura, len(verses) + 1) not in arabic, sura
        for v in chapter["verses"]:
            if v["juz"] != len(juz):
                assert v["juz"] == len(juz) + 1, (sura, v)
                juz.append([sura, v["verse"]])
        count += len(verses)
        suras.append({"name": SURAS[sura - 1], "verses": len(verses), "meccan": chapter["revelation"] == "Mecca"})
        dump(f"quran/{sura:03}.json", {"ar": [arabic[(sura, v)] for v in verses], "tr": [meal[(sura, v)] for v in verses]}, say=False)
    assert count == 6236 and len(juz) == 30, (count, len(juz))
    dump("quran/index.json", {"suras": suras, "juz": juz, "sajda": sorted(SAJDA)}, say=False)
    print("quran", len(suras), "surahs", count, "verses")


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    src = sys.argv[1]
    assert len(SURAS) == 114, len(SURAS)
    tr = load_lines(os.path.join(src, "tr.diyanet.txt"))
    reading = load_lines(os.path.join(src, "tr.translit.txt"))
    arabic = {(v["chapter"], v["verse"]): joined(v["text"]) for v in
              json.load(open(os.path.join(src, "uthmani.json"), encoding="utf-8"))["quran"]}
    assert len(arabic) == 6236

    os.makedirs(ASSETS, exist_ok=True)
    when = {token: tag for tag, tokens in AYET_WHEN.items() for token in tokens.split()}
    assert set(when) <= set(AYETS.split()), set(when) - set(AYETS.split())
    ayets, previous = [], (0, 0, 0)
    for token in AYETS.split():
        sura, verses = token.split(":")
        sura, bounds = int(sura), [int(v) for v in verses.split("-")]
        first, last, text = passage(tr, sura, bounds[0], bounds[-1])
        # In order, no verse twice, and none that calls for a prostration.
        assert (sura, first) > (previous[0], previous[2]), token
        assert not any((sura, v) in SAJDA for v in range(first, last + 1)), token
        previous = (sura, first, last)
        entry = {"ref": ref(sura, first, last), "tr": text,
                 "ar": " ".join(arabic[(sura, v)] for v in range(first, last + 1))}
        if token in when:
            entry["when"] = when[token]
        ayets.append(entry)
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
    dump("hadis.json", hadis + selected_hadis(src))

    whole_quran(src, arabic)


main()
