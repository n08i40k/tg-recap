package ru.n08i40k.recap.cache

object DialogFingerprintReader {
    private val QUERIES = listOf(
        "SELECT uid, COUNT(*), MAX(date), MAX(mid) FROM messages_v2 GROUP BY uid",
        "SELECT uid, COUNT(*), MAX(date), MAX(mid) FROM messages_topics GROUP BY uid",
        "SELECT uid, COUNT(*), SUM(start), SUM(end) FROM messages_holes GROUP BY uid"
    )

    suspend fun read(database: CacheDatabase): Map<Long, String> {
        val parts = HashMap<Long, MutableList<String>>()

        QUERIES.forEachIndexed { index, query ->
            database.query(query) { cursor ->
                val values = (1..3).joinToString(",") { cursor.longValue(it).toString() }

                parts.getOrPut(cursor.longValue(0)) { ArrayList() }.add("$index:$values")
            }
        }

        return parts.mapValues { (_, values) -> values.joinToString(";") }
    }
}
