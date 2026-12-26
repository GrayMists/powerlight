package com.example.data.model

data class OblenergoRegion(
    val id: String,
    val nameUk: String,
    val shortNameUk: String,
    val providerNameUk: String,
    val officialUrl: String,
    val citiesUk: List<String>,
    val yasnoRegionId: Int? = null,
    val yasnoDsoId: Int? = null,
    val lvivApiUrl: String? = null,
    val toeApiUrl: String? = null,
    val jsonFeedUrls: List<String> = emptyList(),
    val availableQueues: List<String> = STANDARD_QUEUES
) {
    fun matchesQuery(query: String): Boolean {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return true
        return nameUk.lowercase().contains(q) ||
            shortNameUk.lowercase().contains(q) ||
            providerNameUk.lowercase().contains(q) ||
            citiesUk.any { it.lowercase().contains(q) }
    }

    fun matchedCityForQuery(query: String): String? {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return null
        return citiesUk.firstOrNull { it.lowercase().contains(q) }
    }
}

val STANDARD_QUEUES = listOf(
    "1.1", "1.2",
    "2.1", "2.2",
    "3.1", "3.2",
    "4.1", "4.2",
    "5.1", "5.2",
    "6.1", "6.2"
)

private const val OE_BASE = "https://raw.githubusercontent.com/yaroslav2901/OE_OUTAGE_DATA/main/data"
private const val DTEK_BASE = "https://raw.githubusercontent.com/Baskerville42/outage-data-ua/main/data"
private const val KAKTUZ_BASE = "https://raw.githubusercontent.com/mrkaktuz/outages-data/data"

object OblenergoCatalog {
    val regions: List<OblenergoRegion> = listOf(
        OblenergoRegion(
            id = "kyiv",
            nameUk = "м. Київ",
            shortNameUk = "Київ",
            providerNameUk = "ДТЕК Київські електромережі / YASNO",
            officialUrl = "https://www.dtek-kem.com.ua/ua/shutdowns",
            citiesUk = listOf("Київ", "Kyiv"),
            yasnoRegionId = 25,
            yasnoDsoId = 902,
            jsonFeedUrls = listOf(
                "$DTEK_BASE/kyiv.json",
                "$KAKTUZ_BASE/dtek-kem.json"
            )
        ),
        OblenergoRegion(
            id = "kyiv_region",
            nameUk = "Київська область",
            shortNameUk = "Київщина",
            providerNameUk = "ДТЕК Київські регіональні електромережі",
            officialUrl = "https://www.dtek-krem.com.ua/ua/shutdowns",
            citiesUk = listOf(
                "Біла Церква", "Бровари", "Бориспіль", "Ірпінь", "Буча",
                "Вишневе", "Фастів", "Васильків", "Обухів", "Вишгород",
                "Переяслав", "Боярка", "Славутич", "Яготин", "Гостомель"
            ),
            jsonFeedUrls = listOf(
                "$DTEK_BASE/kyiv-region.json",
                "$KAKTUZ_BASE/dtek-krem.json"
            )
        ),
        OblenergoRegion(
            id = "ternopil",
            nameUk = "Тернопільська область",
            shortNameUk = "Тернопіль",
            providerNameUk = "АТ «Тернопільобленерго»",
            officialUrl = "https://poweron.toe.com.ua/",
            citiesUk = listOf(
                "Тернопіль", "Чортків", "Кременець", "Бережани",
                "Збараж", "Теребовля", "Бучач", "Борщів", "Заліщики",
                "Ланівці", "Зборів", "Копичинці", "Хоростків", "Ternopil"
            ),
            toeApiUrl = "https://api-poweron.toe.com.ua/api/a_gpv_g",
            jsonFeedUrls = listOf(
                "$OE_BASE/Ternopiloblenerho.json"
            )
        ),
        OblenergoRegion(
            id = "lviv",
            nameUk = "Львівська область",
            shortNameUk = "Львів",
            providerNameUk = "ПрАТ «Львівобленерго»",
            officialUrl = "https://poweron.loe.lviv.ua/",
            citiesUk = listOf(
                "Львів", "Дрогобич", "Шептицький", "Червоноград", "Стрий",
                "Самбір", "Борислав", "Трускавець", "Новояворівськ", "Броди",
                "Золочів", "Сокаль", "Lviv"
            ),
            lvivApiUrl = "https://api-poweron.loe.lviv.ua/api/menus?page=1&type=photo-grafic",
            jsonFeedUrls = listOf(
                "$OE_BASE/Lvivoblenerho.json"
            )
        ),
        OblenergoRegion(
            id = "dnipro_dtek",
            nameUk = "Дніпропетровська область (ДТЕК)",
            shortNameUk = "Дніпро",
            providerNameUk = "ДТЕК Дніпровські електромережі / YASNO",
            officialUrl = "https://www.dtek-dnem.com.ua/ua/shutdowns",
            citiesUk = listOf(
                "Дніпро", "Кривий Ріг", "Кам'янське", "Нікополь",
                "Павлоград", "Самар", "Новомосковськ", "Жовті Води",
                "Марганець", "Покров", "Синельникове", "Dnipro"
            ),
            yasnoRegionId = 3,
            yasnoDsoId = 301,
            jsonFeedUrls = listOf(
                "$DTEK_BASE/dnipro.json",
                "$KAKTUZ_BASE/dtek-dnem.json"
            )
        ),
        OblenergoRegion(
            id = "dnipro_cek",
            nameUk = "Дніпропетровська область (ЦЕК)",
            shortNameUk = "Дніпро (ЦЕК)",
            providerNameUk = "ПрАТ «ПЕЕМ «ЦЕК» / YASNO",
            officialUrl = "https://cek.dp.ua/index.php/cpojivaham/vidkliuchennia.html",
            citiesUk = listOf("Дніпро", "Кривий Ріг", "Жовті Води", "Вільногірськ", "Павлоград"),
            yasnoRegionId = 3,
            yasnoDsoId = 303
        ),
        OblenergoRegion(
            id = "odesa",
            nameUk = "Одеська область",
            shortNameUk = "Одеса",
            providerNameUk = "ДТЕК Одеські електромережі",
            officialUrl = "https://www.dtek-oem.com.ua/ua/shutdowns",
            citiesUk = listOf(
                "Одеса", "Ізмаїл", "Чорноморськ", "Білгород-Дністровський",
                "Подільськ", "Південне", "Южне", "Кілія", "Рені", "Odesa"
            ),
            jsonFeedUrls = listOf(
                "$DTEK_BASE/odesa.json",
                "$KAKTUZ_BASE/dtek-oem.json"
            )
        ),
        OblenergoRegion(
            id = "khmelnytskyi",
            nameUk = "Хмельницька область",
            shortNameUk = "Хмельницький",
            providerNameUk = "АТ «Хмельницькобленерго»",
            officialUrl = "https://hoe.com.ua/page/pogodinni-vidkljuchennja",
            citiesUk = listOf("Хмельницький", "Кам'янець-Подільський", "Шепетівка", "Нетішин", "Славута", "Старокостянтинів"),
            jsonFeedUrls = listOf(
                "$OE_BASE/Khmelnytskoblenerho.json"
            )
        ),
        OblenergoRegion(
            id = "ivano_frankivsk",
            nameUk = "Івано-Франківська область",
            shortNameUk = "Ів.-Франківськ",
            providerNameUk = "АТ «Прикарпаттяобленерго»",
            officialUrl = "https://svitlo.oe.if.ua/",
            citiesUk = listOf("Івано-Франківськ", "Калуш", "Коломия", "Надвірна", "Долина", "Бурштин", "Яремче"),
            jsonFeedUrls = listOf(
                "$OE_BASE/Prykarpattiaoblenerho.json"
            )
        ),
        OblenergoRegion(
            id = "zakarpattia",
            nameUk = "Закарпатська область",
            shortNameUk = "Закарпаття",
            providerNameUk = "ПрАТ «Закарпаттяобленерго»",
            officialUrl = "https://zakarpat.energy/customers/break-in-electricity-supply/schedule/",
            citiesUk = listOf("Ужгород", "Мукачево", "Хуст", "Виноградів", "Берегове", "Свалява", "Рахів", "Тячів"),
            jsonFeedUrls = listOf(
                "$OE_BASE/Zakarpattiaoblenerho.json"
            )
        ),
        OblenergoRegion(
            id = "chernivtsi",
            nameUk = "Чернівецька область",
            shortNameUk = "Чернівці",
            providerNameUk = "АТ «Чернівціобленерго»",
            officialUrl = "https://oblenergo.cv.ua/shutdowns/",
            citiesUk = listOf("Чернівці", "Сторожинець", "Новодністровськ", "Хотин", "Сокиряни", "Вижниця"),
            jsonFeedUrls = listOf(
                "$OE_BASE/Chernivtsioblenerho.json"
            )
        ),
        OblenergoRegion(
            id = "rivne",
            nameUk = "Рівненська область",
            shortNameUk = "Рівне",
            providerNameUk = "ПрАТ «Рівнеобленерго»",
            officialUrl = "https://www.roe.vsei.ua/disconnections",
            citiesUk = listOf("Рівне", "Вараш", "Дубно", "Костопіль", "Сарни", "Здолбунів", "Острог"),
            jsonFeedUrls = listOf(
                "$OE_BASE/Rivneoblenerho.json"
            )
        ),
        OblenergoRegion(
            id = "volyn",
            nameUk = "Волинська область",
            shortNameUk = "Волинь",
            providerNameUk = "ПрАТ «Волиньобленерго»",
            officialUrl = "https://energy.volyn.ua/spozhyvacham/perervy-u-elektropostachanni/hrafik-vidkliuchen/",
            citiesUk = listOf("Луцьк", "Ковель", "Нововолинськ", "Володимир", "Ківерці", "Рожище", "Камінь-Каширський"),
            jsonFeedUrls = listOf(
                "$OE_BASE/Volynoblenerho.json"
            )
        ),
        OblenergoRegion(
            id = "vinnytsia",
            nameUk = "Вінницька область",
            shortNameUk = "Вінниця",
            providerNameUk = "АТ «Вінницяобленерго»",
            officialUrl = "https://www.voe.com.ua/disconnection/detailed",
            citiesUk = listOf("Вінниця", "Жмеринка", "Могилів-Подільський", "Хмільник", "Гайсин", "Козятин", "Ладижин"),
            jsonFeedUrls = listOf(
                "https://raw.githubusercontent.com/olnet93/gpv-voe-vinnytsia/main/data/Vinnytsiaoblenerho.json",
                "https://raw.githubusercontent.com/vn-progr/gpv-voe-vinnytsia/main/data/Vinnytsiaoblenerho.json",
                "$OE_BASE/Vinnytsiaoblenerho.json"
            )
        ),
        OblenergoRegion(
            id = "zhytomyr",
            nameUk = "Житомирська область",
            shortNameUk = "Житомир",
            providerNameUk = "АТ «Житомиробленерго»",
            officialUrl = "https://www.ztoe.com.ua/unhooking-search.php",
            citiesUk = listOf("Житомир", "Бердичів", "Коростень", "Звягель", "Малин", "Коростишів", "Овруч"),
            jsonFeedUrls = listOf(
                "$OE_BASE/Zhytomyroblenerho.json",
                "$KAKTUZ_BASE/ztoe.json"
            )
        ),
        OblenergoRegion(
            id = "poltava",
            nameUk = "Полтавська область",
            shortNameUk = "Полтава",
            providerNameUk = "АТ «Полтаваобленерго»",
            officialUrl = "https://www.poe.pl.ua/disconnection/power-outages/",
            citiesUk = listOf("Полтава", "Кременчук", "Горішні Плавні", "Лубни", "Миргород", "Гадяч", "Пирятин"),
            jsonFeedUrls = listOf(
                "$OE_BASE/Poltavaoblenerho.json"
            )
        ),
        OblenergoRegion(
            id = "cherkasy",
            nameUk = "Черкаська область",
            shortNameUk = "Черкаси",
            providerNameUk = "ПАТ «Черкасиобленерго»",
            officialUrl = "https://cherkasyoblenergo.com/static/perelik-gpv",
            citiesUk = listOf("Черкаси", "Умань", "Сміла", "Золотоноша", "Канів", "Корсунь-Шевченківський", "Звенигородка"),
            jsonFeedUrls = listOf(
                "$OE_BASE/Cherkasyoblenerho.json"
            )
        ),
        OblenergoRegion(
            id = "chernihiv",
            nameUk = "Чернігівська область",
            shortNameUk = "Чернігів",
            providerNameUk = "АТ «Чернігівобленерго»",
            officialUrl = "https://chernihivoblenergo.com.ua/blackouts",
            citiesUk = listOf("Чернігів", "Ніжин", "Прилуки", "Бахмач", "Носівка", "Новгород-Сіверський", "Корюківка"),
            jsonFeedUrls = listOf(
                "$OE_BASE/Chernihivoblenerho.json"
            )
        ),
        OblenergoRegion(
            id = "sumy",
            nameUk = "Сумська область",
            shortNameUk = "Суми",
            providerNameUk = "АТ «Сумиобленерго»",
            officialUrl = "https://www.soe.com.ua/spozhivacham/vidklyuchennya",
            citiesUk = listOf("Суми", "Конотоп", "Шостка", "Охтирка", "Ромни", "Глухів", "Лебедин", "Тростянець"),
            jsonFeedUrls = listOf(
                "$OE_BASE/Sumyoblenerho.json"
            )
        ),
        OblenergoRegion(
            id = "kharkiv",
            nameUk = "Харківська область",
            shortNameUk = "Харків",
            providerNameUk = "АТ «Харківобленерго»",
            officialUrl = "https://www.oblenergo.kharkov.ua/consumers/grafik-pogodinnyh-vidklyuchen",
            citiesUk = listOf("Харків", "Лозова", "Ізюм", "Чугуїв", "Златопіль", "Балаклія", "Пісочин", "Kharkiv"),
            jsonFeedUrls = listOf(
                "$OE_BASE/Kharkivoblenerho.json"
            )
        ),
        OblenergoRegion(
            id = "zaporizhzhia",
            nameUk = "Запорізька область",
            shortNameUk = "Запоріжжя",
            providerNameUk = "ПАТ «Запоріжжяобленерго»",
            officialUrl = "https://www.zoe.com.ua/",
            citiesUk = listOf("Запоріжжя", "Вільнянськ", "Оріхів", "Гуляйполе", "Zaporizhzhia"),
            jsonFeedUrls = listOf(
                "$OE_BASE/Zaporizhzhiaoblenerho.json"
            )
        ),
        OblenergoRegion(
            id = "mykolaiv",
            nameUk = "Миколаївська область",
            shortNameUk = "Миколаїв",
            providerNameUk = "АТ «Миколаївобленерго»",
            officialUrl = "https://off.energy.mk.ua/",
            citiesUk = listOf("Миколаїв", "Первомайськ", "Південноукраїнськ", "Южноукраїнськ", "Вознесенськ", "Новий Буг"),
            jsonFeedUrls = listOf(
                "$OE_BASE/Mykolaivoblenerho.json",
                "$KAKTUZ_BASE/mykolaiv.json"
            )
        ),
        OblenergoRegion(
            id = "kirovohrad",
            nameUk = "Кіровоградська область",
            shortNameUk = "Кропивницький",
            providerNameUk = "ПрАТ «Кіровоградобленерго»",
            officialUrl = "https://kiroe.com.ua/electricity-blackout",
            citiesUk = listOf("Кропивницький", "Олександрія", "Світловодськ", "Знам'янка", "Долинська", "Новоукраїнка"),
            jsonFeedUrls = listOf(
                "$OE_BASE/Kirovohradoblenerho.json"
            )
        ),
        OblenergoRegion(
            id = "donetsk",
            nameUk = "Донецька область",
            shortNameUk = "Донеччина",
            providerNameUk = "ДТЕК Донецькі електромережі",
            officialUrl = "https://www.dtek-dem.com.ua/ua/shutdowns",
            citiesUk = listOf("Краматорськ", "Слов'янськ", "Дружківка", "Костянтинівка", "Добропілля", "Покровськ"),
            jsonFeedUrls = listOf(
                "$DTEK_BASE/donetsk.json"
            )
        )
    )

    fun findById(id: String): OblenergoRegion =
        regions.firstOrNull { it.id == id } ?: regions.first()

    fun search(query: String): List<OblenergoRegion> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return regions
        return regions.filter { it.matchesQuery(trimmed) }
    }
}
