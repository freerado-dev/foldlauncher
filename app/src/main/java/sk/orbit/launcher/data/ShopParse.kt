package sk.orbit.launcher.data

/** Rozpoznanie nákupnej udalosti a rozdelenie jej popisu na položky (bez závislosti na Androide). */
object ShopParse {
    private val COMMA = Regex(",\\s+(?![^()]*\\))")
    private val STORE = Regex("^([^:]{1,40}):(?:\\s+(.*))?$")

    /** „Orbit nákup“, „Nákupný zoznam“ (aj s dodatkom, napr. „Nákupný zoznam – DM“) alebo samotné „Nákup“. */
    fun isTitle(title: String?): Boolean {
        val t = java.text.Normalizer.normalize(title.orEmpty(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "").lowercase().replace(Regex("^[^a-z]+"), "").trim()
        return t.startsWith("orbit nakup") || t.startsWith("nakupny zoznam") || t == "nakup"
    }

    /** Položky sú oddelené riadkom alebo čiarkou (nie v zátvorke; „1,5 l“ ostane celé). „DM: sirup“ → „sirup · DM“. */
    fun items(plain: String): List<String> {
        val out = ArrayList<String>()
        var store: String? = null
        for (raw in plain.split('\n', '\r', '\u2028')) {
            val row = raw.trim().trimStart('-', '•', '*', '–').trim()
            if (row.isEmpty()) { store = null; continue }
            val m = STORE.find(row)
            val rest = if (m != null) m.groupValues[2].trim() else row
            val shop = if (m != null) m.groupValues[1].trim() else store
            // samotný nadpis „DM:“ platí pre riadky pod ním
            store = if (m != null && rest.isEmpty()) shop else if (m != null) null else store
            rest.split(COMMA).map { it.trim() }.filter { it.isNotEmpty() }
                .forEach { out += if (shop != null) "$it · $shop" else it }
        }
        return out.distinctBy { it.lowercase() }
    }
}
