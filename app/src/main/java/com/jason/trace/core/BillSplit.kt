package com.jason.trace.core

/**
 * Slice 7: bill splitting (spec: custom amounts or an in-app
 * calculator) plus the recommended extra — remembering who owes
 * whom until they settle up.
 *
 * All money is paise (Long), never floating point. Equal splits
 * distribute the remainder paise one each to the first people, so
 * shares always add up exactly to the total.
 */
object BillSplit {

    data class Share(val personName: String, val amountPaise: Long)

    /**
     * Equal split of [totalPaise] between you and [people].
     * Returns your share plus each person's share.
     */
    fun equalSplit(
        totalPaise: Long,
        people: List<String>
    ): Pair<Long, List<Share>> {
        require(totalPaise > 0) { "Total must be positive" }
        require(people.isNotEmpty()) { "Add at least one person" }
        val names = people.map { it.trim() }.filter { it.isNotEmpty() }
        require(names.size == people.size) { "Names cannot be blank" }
        val count = names.size + 1 // including you
        val base = totalPaise / count
        var remainder = (totalPaise % count).toInt()
        fun nextShare(): Long {
            val extra = if (remainder > 0) 1L else 0L
            if (remainder > 0) remainder--
            return base + extra
        }
        val yourShare = nextShare()
        val shares = names.map { Share(it, nextShare()) }
        return yourShare to shares
    }

    /**
     * Custom split: you enter each person's amount; your share is
     * whatever is left. Fails if the custom amounts exceed the total.
     */
    fun customSplit(
        totalPaise: Long,
        shares: List<Share>
    ): Pair<Long, List<Share>> {
        require(totalPaise > 0) { "Total must be positive" }
        require(shares.isNotEmpty()) { "Add at least one person" }
        shares.forEach {
            require(it.personName.isNotBlank()) { "Names cannot be blank" }
            require(it.amountPaise >= 0) { "Amounts cannot be negative" }
        }
        val othersTotal = shares.sumOf { it.amountPaise }
        require(othersTotal <= totalPaise) {
            "Custom amounts add up to more than the total"
        }
        return (totalPaise - othersTotal) to shares
    }

    /**
     * Net unsettled balance per person across all splits.
     * Positive = they owe you. Settled shares are excluded.
     */
    fun balances(
        shares: List<Share>,
        settled: List<Boolean>
    ): Map<String, Long> {
        require(shares.size == settled.size)
        val result = linkedMapOf<String, Long>()
        shares.forEachIndexed { index, share ->
            if (!settled[index] && share.amountPaise != 0L) {
                // Case/space-insensitive grouping, first display
                // name kept: Rahul / rahul / " Rahul " are one person.
                val display = share.personName.trim()
                    .replace(Regex("\\s+"), " ")
                val key = result.keys.firstOrNull {
                    it.equals(display, ignoreCase = true)
                } ?: display
                result[key] = (result[key] ?: 0L) + share.amountPaise
            }
        }
        return result.filterValues { it != 0L }
    }
}
