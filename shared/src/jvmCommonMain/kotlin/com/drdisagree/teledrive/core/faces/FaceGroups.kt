package com.drdisagree.teledrive.core.faces


/** Puts faces of the same person together. The newest faces of a group stand for it, as people change. */
class FaceGroups(known: List<Pair<Long, FloatArray>>) {

    private val faces = HashMap<Long, ArrayDeque<FloatArray>>()

    init {
        known.forEach { (group, print) -> add(group, print) }
    }

    fun add(group: Long, print: FloatArray) {
        val row = faces.getOrPut(group) { ArrayDeque() }
        row.addLast(print)
        if (row.size > KEPT) row.removeFirst()
    }

    /** The group whose best faces are most like this one, or null for someone new. */
    fun find(print: FloatArray): Long? = faces.entries
        .map { (group, prints) ->
            val best = prints.map { FaceFinder.likeness(it, print) }.sortedDescending().take(VOTES)
            group to best.average().toFloat()
        }
        .maxByOrNull { it.second }?.takeIf { it.second >= SAME }?.first

    fun merge(from: Long, into: Long) {
        faces.remove(from)?.forEach { add(into, it) }
    }

    private companion object {
        /** Chosen so that different people are practically never mixed; one person may start as two groups. */
        const val SAME = 0.46f
        const val VOTES = 3
        const val KEPT = 40
    }
}
