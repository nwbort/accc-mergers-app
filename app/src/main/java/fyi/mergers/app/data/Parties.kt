package fyi.mergers.app.data

import kotlinx.serialization.Serializable

/** The site's own page for a party, for sharing and opening in a browser. */
fun partyPageUrl(id: String) = "$SITE/parties/$id"

// ---- parties/shard-{nn}.json ------------------------------------------------

/**
 * One of the 256 files the site packs its party records into, keyed by party
 * id. See the site's CLAUDE.md, "Parties are sharded".
 */
@Serializable
data class PartyShardFile(
    val shard: Int? = null,
    val shard_count: Int? = null,
    val parties: Map<String, PartyRecord> = emptyMap(),
)

/** A party (one company, or a canonical group of them) and every merger it's named in. */
@Serializable
data class PartyRecord(
    val id: String = "",
    val canonical_name: String = "",
    /** What the business is, written by hand: only the major parties have one. */
    val description: String? = null,
    val members: List<PartyMember> = emptyList(),
    val mergers: PartyMergers = PartyMergers(),
    val merger_count: Int = 0,
    val phase_1_count: Int = 0,
    val phase_2_count: Int = 0,
    val waiver_count: Int = 0,
    val active_count: Int = 0,
) {
    /**
     * The other names it's filed under, once each and not the party's own:
     * the record keeps one member per (name, identifier) pair seen on a filing,
     * so the same company recurs in capitals and with each of its numbers.
     */
    val otherNames: List<String>
        get() = members.map { it.name.trim() }
            .filter { it.isNotEmpty() && !it.equals(canonical_name.trim(), ignoreCase = true) }
            .distinctBy { it.lowercase() }
}

@Serializable
data class PartyMember(val name: String = "", val identifier: String? = null, val identifier_type: String? = null)

/** The party's mergers by the part it played, in the site's order. */
@Serializable
data class PartyMergers(
    val acquirer: List<IndustryMerger> = emptyList(),
    val target: List<IndustryMerger> = emptyList(),
    val other: List<IndustryMerger> = emptyList(),
) {
    /** Each role with its heading, as the site's PartyDetail, leaving out the empty ones. */
    val byRole: List<Pair<String, List<IndustryMerger>>>
        get() = listOf("As acquirer" to acquirer, "As target" to target, "As other party" to other)
            .filter { it.second.isNotEmpty() }
}

/**
 * Which file under parties/ holds a party. A port of the site's
 * utils/shard.js (and scripts/shard.py, which writes the files): FNV-1a over
 * the id's UTF-8 bytes, modulo 256. If this disagrees, the app asks for the
 * wrong file and the party isn't found. The test suite checks it against the
 * site's golden fixture.
 */
object PartyShards {
    const val COUNT = 256

    fun shard(id: String): Int {
        var h = 0x811C9DC5.toInt()
        for (b in id.toByteArray(Charsets.UTF_8)) {
            h = h xor (b.toInt() and 0xFF)
            h *= 0x01000193
        }
        return ((h.toLong() and 0xFFFFFFFFL) % COUNT).toInt()
    }

    fun path(id: String): String = "parties/shard-%02x.json".format(java.util.Locale.ROOT, shard(id))
}
