package com.namazim.app.share

/**
 * What to wish people on the days worth a greeting, and the short wishes to put under it when no verse or
 * hadith is wanted. The wishes are everyday Turkish greetings, written by hand: none of them quotes or
 * imitates a verse, a hadith or an Arabic dua (those come only from the library, with their source).
 */
object Greetings {
    const val FRIDAY = "Hayırlı Cumalar"
    const val MORNING = "Hayırlı Sabahlar"
    const val EVENING = "Hayırlı Akşamlar"
    const val NIGHT = "Hayırlı Geceler"
    const val THANKS = "Allah razı olsun"
    const val RECOVERY = "Geçmiş olsun"
    const val CONDOLENCE = "Başınız sağ olsun"
    const val CONGRATS = "Hayırlı olsun"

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

    private const val JOY_BAYRAM = "Bayram sevincimiz hiç eksik olmasın; evinize huzur, sofranıza bereket gelsin."
    private const val NICE_BAYRAMS = "Bayramınız mübarek olsun, nice bayramlara sağlık ve huzur içinde ulaşmak dileğiyle."
    private const val FAMILY_BAYRAM = "Sevdiklerinizle birlikte sağlıklı, huzurlu ve neşeli bir bayram geçirmenizi dilerim."

    /** Short wishes for a religious day, by the name the calendar gives it. */
    fun wishesForDay(name: String): List<String> = when {
        name.contains("Arefesi") -> listOf(
            "Arefe gününüz hayırlı olsun, dualarınız kabul olsun.",
            "Bu mübarek gün size huzur ve bereket getirsin.",
            "Yarın bayram; sağlık ve huzur içinde bayrama ulaşmak dileğiyle.",
        )
        name.startsWith("Ramazan Bayramı") -> listOf(
            NICE_BAYRAMS,
            "Allah tuttuğunuz oruçları ve ibadetlerinizi kabul etsin, bayramınız mübarek olsun.",
            JOY_BAYRAM,
            FAMILY_BAYRAM,
        )
        name.startsWith("Kurban Bayramı") -> listOf(
            NICE_BAYRAMS,
            "Allah kurbanlarınızı ve ibadetlerinizi kabul etsin, bayramınız mübarek olsun.",
            JOY_BAYRAM,
            FAMILY_BAYRAM,
        )
        name.endsWith("Kandili") -> listOf(
            "${name.removeSuffix("Kandili")}Kandiliniz mübarek olsun, dualarınız kabul olsun.",
            "Bu mübarek gece rahmet ve mağfiret getirsin.",
            "Bu gece gönüllerimize huzur, dünyaya barış getirsin.",
            "Bu mübarek gece size ve sevdiklerinize hayırlar getirsin.",
        )
        name == "Kadir Gecesi" -> listOf(
            "Kadir geceniz mübarek olsun, dualarınız kabul olsun.",
            "Bu mübarek gecenin bereketi üzerinize olsun.",
            "Kadir gecesinde yapılan dualar ve ibadetler kabul olsun.",
            "Bu gece gönüllerimize huzur, dünyaya barış getirsin.",
        )
        name == "Ramazan Başlangıcı" -> listOf(
            "Ramazan ayınız mübarek olsun, tuttuğunuz oruçlar kabul olsun.",
            "Ramazan size ve sevdiklerinize sağlık, huzur ve bereket getirsin.",
            "Allah bu ayı hayırlı ve bereketli kılsın.",
            "Sağlık ve huzur içinde nice Ramazanlara ulaşmak dileğiyle.",
        )
        name == "Üç Ayların Başlangıcı" -> listOf(
            "Üç aylarınız mübarek olsun; Recep, Şaban ve Ramazan'a sağlıkla ulaşmak dileğiyle.",
            "Allah bu mübarek ayları hayırlı ve bereketli kılsın.",
            "Bu aylar gönlünüze huzur, evinize bereket getirsin.",
        )
        name == "Aşure Günü" -> listOf(
            "Aşure gününüz mübarek olsun, sofranız bereketli olsun.",
            "Aşurenin bereketi evinizden, paylaşmanın sevinci gönlünüzden eksik olmasın.",
            "Allah bu günün hayır ve bereketini hepimize nasip etsin.",
        )
        name == "Hicri Yılbaşı" -> listOf(
            "Hicri yılbaşınız mübarek olsun.",
            "Yeni yıl size ve sevdiklerinize sağlık, huzur ve bereket getirsin.",
            "Allah yeni yılı hayırlı ve bereketli kılsın.",
        )
        else -> listOf(
            "$name mübarek olsun.",
            "Dualarınız kabul olsun, gününüz hayırlı olsun.",
            "Allah bu günü hayırlı ve bereketli kılsın.",
        )
    }

    /** The greetings for any day, each with its wishes; the day's own come before these on the screen. */
    val EVERYDAY: Map<String, List<String>> = linkedMapOf(
        FRIDAY to listOf(
            "Cumanız mübarek olsun.",
            "Bu mübarek günün hayır ve bereketi üzerinize olsun.",
            "Allah dualarınızı kabul etsin, gününüz hayırlı olsun.",
            "Cuma gönlünüze huzur, evinize bereket getirsin.",
            "Sağlık ve huzur içinde nice Cumalara ulaşmak dileğiyle.",
        ),
        MORNING to listOf(
            "Güne hayırla ve huzurla başlamanızı dilerim.",
            "Allah bu günü size ve sevdiklerinize hayırlı kılsın.",
            "Sabahınız huzurlu, gününüz bereketli olsun.",
            "Allah güne sağlık ve afiyetle başlamayı nasip etsin.",
        ),
        EVENING to listOf(
            "Akşamınız huzurlu, geceniz hayırlı olsun.",
            "Allah günün yorgunluğunu alsın, akşamınız hayırlı olsun.",
            "Bu akşam evinize huzur, gönlünüze sükûnet gelsin.",
            "Allah akşamınızı ve gecenizi hayırlı kılsın.",
        ),
        NIGHT to listOf(
            "Geceniz huzurlu ve hayırlı olsun.",
            "Allah güzel bir gece ve rahat bir uyku nasip etsin.",
            "Tatlı rüyalar, huzurlu bir uyku dilerim.",
        ),
        THANKS to listOf(
            "Allah razı olsun, çok teşekkür ederim.",
            "Allah sizden razı olsun, emeğinize sağlık.",
            "Allah razı olsun, yaptığınız iyilik kabul olsun.",
        ),
        RECOVERY to listOf(
            "Geçmiş olsun, Allah acil şifalar versin.",
            "Allah size sağlık ve afiyet versin.",
            "Geçmiş olsun, bir an önce sağlığınıza kavuşmanızı dilerim.",
        ),
        CONDOLENCE to listOf(
            "Başınız sağ olsun. Allah rahmet eylesin, mekânı cennet olsun.",
            "Allah ailenize ve yakınlarınıza sabırlar versin.",
            "Acınızı paylaşıyor, Allah'tan rahmet ve sabır diliyoruz.",
        ),
        CONGRATS to listOf(
            "Hayırlı olsun, Allah mübarek etsin.",
            "Allah hayırlara vesile kılsın.",
            "Allah bereket versin, nice güzel günlere.",
        ),
    )

    /** Wishes with no heading above them. */
    val GENERAL = listOf(
        "Allah ibadetlerinizi kabul etsin.",
        "Allah sizi ve sevdiklerinizi korusun.",
        "Gününüz hayırlı, gönlünüz huzurlu olsun.",
        "Allah gönlünüze huzur, evinize bereket versin.",
        "Dualarınızda bizi de unutmayın.",
    )
}
