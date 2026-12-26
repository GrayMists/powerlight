package com.example.data.remote

import org.json.JSONArray
import org.json.JSONObject

/**
 * An address picked on the official Ternopiloblenergo site.
 *
 * @param queueKey queue with its zone, for example "6.1#Пд"
 * @param siteEntry the site's own record of this search, used to give it back when the site forgets it
 */
data class ToeAddress(
    val address: String,
    val queueKey: String,
    val siteEntry: String? = null
) {
    val queueId: String get() = queueKey.substringBefore("#")

    /** "Чортків (Чортківська ОТГ), вул. Антонича" -> "Чортків, вул. Антонича" */
    val shortName: String get() = address.replace(Regex("""\s*\([^)]*ОТГ\)"""), "")
}

/** Up to [MAX_ADDRESSES] saved addresses, one of which is shown in the app, widgets and alerts. */
data class ToeAddressBook(
    val items: List<ToeAddress> = emptyList(),
    val activeAddress: String? = null
) {
    val active: ToeAddress? get() = items.firstOrNull { it.address == activeAddress }
    val isFull: Boolean get() = items.size >= MAX_ADDRESSES

    fun canSave(address: String): Boolean = !isFull || items.any { it.address == address }

    /** Adds the address, or updates it when it is already saved, and makes it active. */
    fun save(item: ToeAddress): ToeAddressBook {
        if (!canSave(item.address)) return this
        val index = items.indexOfFirst { it.address == item.address }
        val updated = if (index >= 0) items.toMutableList().also { it[index] = item } else items + item
        return ToeAddressBook(updated, item.address)
    }

    fun select(address: String): ToeAddressBook =
        if (items.any { it.address == address }) copy(activeAddress = address) else this

    fun remove(address: String): ToeAddressBook {
        val left = items.filter { it.address != address }
        return ToeAddressBook(left, if (activeAddress == address) left.firstOrNull()?.address else activeAddress)
    }

    fun toJson(): String = JSONObject()
        .put("active", activeAddress ?: "")
        .put(
            "items",
            JSONArray().also { array ->
                items.forEach {
                    array.put(
                        JSONObject()
                            .put("address", it.address)
                            .put("queue", it.queueKey)
                            .put("entry", it.siteEntry ?: "")
                    )
                }
            }
        )
        .toString()

    companion object {
        const val MAX_ADDRESSES = 3

        fun fromJson(json: String): ToeAddressBook = runCatching {
            val root = JSONObject(json)
            val array = root.getJSONArray("items")
            val items = (0 until array.length()).map { i ->
                val item = array.getJSONObject(i)
                ToeAddress(
                    address = item.getString("address"),
                    queueKey = item.getString("queue"),
                    siteEntry = item.optString("entry").takeIf { it.isNotEmpty() }
                )
            }
            ToeAddressBook(items, root.optString("active").takeIf { it.isNotEmpty() })
        }.getOrDefault(ToeAddressBook())
    }
}
