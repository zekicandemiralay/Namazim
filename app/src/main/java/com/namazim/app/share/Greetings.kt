package com.namazim.app.share

/** What to wish people on the days worth a greeting. */
object Greetings {
    const val FRIDAY = "Hayırlı Cumalar"
    const val MORNING = "Hayırlı Sabahlar"
    const val EVENING = "Hayırlı Akşamlar"

    /** For a religious day, by the name the calendar gives it. */
    fun forDay(name: String): String = when {
        name.startsWith("Ramazan Bayramı Arefesi") || name.startsWith("Kurban Bayramı Arefesi") -> "Hayırlı Arefeler"
        name.startsWith("Ramazan Bayramı") -> "Ramazan Bayramınız mübarek olsun"
        name.startsWith("Kurban Bayramı") -> "Kurban Bayramınız mübarek olsun"
        name.endsWith("Kandili") -> "${name.removeSuffix("Kandili")}Kandiliniz mübarek olsun"
        name == "Kadir Gecesi" -> "Kadir Geceniz mübarek olsun"
        name == "Ramazan Başlangıcı" -> "Hayırlı Ramazanlar"
        name == "Üç Ayların Başlangıcı" -> "Üç aylarınız mübarek olsun"
        name == "Aşure Günü" -> "Aşure Gününüz mübarek olsun"
        name == "Hicri Yılbaşı" -> "Hicri yılınız mübarek olsun"
        else -> "$name mübarek olsun"
    }
}
