package com.namazim.app.core

/** The six daily times, in order. Güneş is not a prayer: it is where Sabah ends. */
enum class Vakit(val title: String) {
    IMSAK("İmsak"),
    GUNES("Güneş"),
    OGLE("Öğle"),
    IKINDI("İkindi"),
    AKSAM("Akşam"),
    YATSI("Yatsı");

    /** The prayer whose time starts here (none at Güneş). */
    val namaz: Namaz?
        get() = Namaz.entries.firstOrNull { it.start == this }
}

/** The five daily prayers. */
enum class Namaz(val title: String, val start: Vakit, val end: Vakit) {
    SABAH("Sabah", Vakit.IMSAK, Vakit.GUNES),
    OGLE("Öğle", Vakit.OGLE, Vakit.IKINDI),
    IKINDI("İkindi", Vakit.IKINDI, Vakit.AKSAM),
    AKSAM("Akşam", Vakit.AKSAM, Vakit.YATSI),

    /** Ends at the NEXT day's imsak. */
    YATSI("Yatsı", Vakit.YATSI, Vakit.IMSAK),
}
