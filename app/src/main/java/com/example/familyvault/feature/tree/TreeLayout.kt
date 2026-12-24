package com.example.familyvault.feature.tree

/**
 * Works out where every person sits in the family tree and which lines to draw.
 * Plain Kotlin (no Android), so it can be unit-tested.
 *
 * Rows are generations: a child is always at least one row below its parents and
 * a husband and wife share a row. Within a row, each couple is centred above its children.
 * All units are dp.
 */
object TreeLayout {
    const val CARD_W = 132f
    const val CARD_H = 150f
    const val COUPLE_GAP = 28f   // space between husband and wife (the marriage line sits here)
    const val SIBLING_GAP = 24f  // space between families on the same row
    const val ROW_GAP = 76f      // vertical space between generations
    const val MARGIN = 32f

    data class Person(val id: String, val sortKey: String = "")
    enum class LinkType { PARENT, SPOUSE }
    /** PARENT: from = parent, to = child. SPOUSE: either order. */
    data class Link(val type: LinkType, val from: String, val to: String)

    data class Card(val id: String, val x: Float, val y: Float) {
        val centerX get() = x + CARD_W / 2
        val centerY get() = y + CARD_H / 2
    }
    data class Line(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val couple: Boolean = false)

    data class Result(
        val cards: Map<String, Card>,
        val lines: List<Line>,
        val width: Float,
        val height: Float,
        /** People with no relationships yet; shown in a list under the tree. */
        val unconnected: List<String>,
    )

    private class Unit(val members: List<String>, val children: List<Unit>) {
        var width = 0f
    }

    fun compute(people: List<Person>, links: List<Link>): Result {
        val ids = people.map { it.id }.toSet()
        val sortKey = people.associate { it.id to it.sortKey }
        val parents = HashMap<String, MutableSet<String>>()
        val children = HashMap<String, MutableSet<String>>()
        val spouses = HashMap<String, MutableSet<String>>()
        for (l in links) {
            if (l.from !in ids || l.to !in ids || l.from == l.to) continue
            when (l.type) {
                LinkType.PARENT -> {
                    parents.getOrPut(l.to) { linkedSetOf() }.add(l.from)
                    children.getOrPut(l.from) { linkedSetOf() }.add(l.to)
                }
                LinkType.SPOUSE -> {
                    spouses.getOrPut(l.from) { linkedSetOf() }.add(l.to)
                    spouses.getOrPut(l.to) { linkedSetOf() }.add(l.from)
                }
            }
        }
        fun parentsOf(id: String) = parents[id].orEmpty()
        fun childrenOf(id: String) = children[id].orEmpty()
        fun spousesOf(id: String) = spouses[id].orEmpty()

        val connected = people.map { it.id }.filter { parentsOf(it).isNotEmpty() || childrenOf(it).isNotEmpty() || spousesOf(it).isNotEmpty() }
        val unconnected = people.map { it.id }.filter { it !in connected.toSet() }

        // ---- 1. Generation (row) for each person
        val depth = HashMap<String, Int>()
        connected.forEach { depth[it] = 0 }
        // Relax until stable: child = deepest parent + 1, husband/wife share the deeper row.
        repeat(connected.size * 2 + 4) {
            var changed = false
            for (id in connected) {
                val fromParents = parentsOf(id).maxOfOrNull { (depth[it] ?: 0) + 1 } ?: 0
                val fromSpouses = spousesOf(id).maxOfOrNull { depth[it] ?: 0 } ?: 0
                val d = maxOf(depth[id] ?: 0, fromParents, fromSpouses)
                if (d != depth[id] && d < 200) { depth[id] = d; changed = true } // cap guards against bad data loops
            }
            if (!changed) return@repeat
        }

        // ---- 2. Build family units (a person + their husband/wife) with their children below
        val visited = HashSet<String>()
        fun byAge(a: String, b: String) = sortKey[a].orEmpty().ifEmpty { "~" }.compareTo(sortKey[b].orEmpty().ifEmpty { "~" })

        fun build(id: String): Unit {
            visited += id
            val partners = spousesOf(id).filter { it !in visited && depth[it] == depth[id] }
            visited += partners
            val members = listOf(id) + partners
            val kids = members.flatMap { childrenOf(it) }.distinct().filter { it !in visited }.sortedWith(::byAge)
            val childUnits = kids.mapNotNull { if (it in visited) null else build(it) }
            return Unit(members, childUnits)
        }

        // Start from the oldest generation. Someone who married into a family with
        // parents in the tree is placed next to their partner instead of as a separate root.
        val rootOrder = connected.sortedWith(compareBy<String> { depth[it] ?: 0 }.thenComparator { a, b -> byAge(a, b) })
        val roots = ArrayList<Unit>()
        for (id in rootOrder) {
            if (id in visited) continue
            val marriedIn = parentsOf(id).isEmpty() && spousesOf(id).any { parentsOf(it).isNotEmpty() }
            if (parentsOf(id).isEmpty() && !marriedIn) roots += build(id)
        }
        for (id in rootOrder) if (id !in visited) roots += build(id) // anything left over

        // ---- 3. Widths, then positions
        fun unitOwnWidth(u: Unit) = u.members.size * CARD_W + (u.members.size - 1) * COUPLE_GAP
        fun measure(u: Unit): Float {
            val kidsWidth = if (u.children.isEmpty()) 0f
            else u.children.sumOf { measure(it).toDouble() }.toFloat() + (u.children.size - 1) * SIBLING_GAP
            u.width = maxOf(unitOwnWidth(u), kidsWidth)
            return u.width
        }
        val rowY = { id: String -> MARGIN + (depth[id] ?: 0) * (CARD_H + ROW_GAP) }
        val cards = LinkedHashMap<String, Card>()

        fun place(u: Unit, left: Float) {
            val own = unitOwnWidth(u)
            var x = left + (u.width - own) / 2
            for (m in u.members) {
                cards[m] = Card(m, x, rowY(m))
                x += CARD_W + COUPLE_GAP
            }
            val kidsWidth = if (u.children.isEmpty()) 0f else u.children.sumOf { it.width.toDouble() }.toFloat() + (u.children.size - 1) * SIBLING_GAP
            var cx = left + (u.width - kidsWidth) / 2
            for (c in u.children) {
                place(c, cx)
                cx += c.width + SIBLING_GAP
            }
        }

        var cursor = MARGIN
        for (r in roots) {
            measure(r)
            place(r, cursor)
            cursor += r.width + SIBLING_GAP * 2
        }

        // ---- 4. Lines
        val lines = ArrayList<Line>()
        // Marriage lines
        val drawnCouples = HashSet<Pair<String, String>>()
        for ((a, set) in spouses) for (b in set) {
            val key = if (a < b) a to b else b to a
            if (!drawnCouples.add(key)) continue
            val ca = cards[a] ?: continue
            val cb = cards[b] ?: continue
            val (left, right) = if (ca.x <= cb.x) ca to cb else cb to ca
            if (left.y == right.y) lines += Line(left.x + CARD_W, left.centerY, right.x, right.centerY, couple = true)
        }
        // Parent -> children: group children who share exactly the same parents.
        val groups = LinkedHashMap<List<String>, MutableList<String>>()
        for (id in connected) {
            val ps = parentsOf(id).filter { it in cards }.sorted()
            if (ps.isNotEmpty() && id in cards) groups.getOrPut(ps) { ArrayList() } += id
        }
        for ((ps, kids) in groups) {
            val pCards = ps.mapNotNull { cards[it] }
            val kCards = kids.mapNotNull { cards[it] }
            if (pCards.isEmpty() || kCards.isEmpty()) continue
            val startX = pCards.map { it.centerX }.average().toFloat()
            // Two parents on the same row: the line starts from the middle of the marriage line.
            val startY = if (pCards.size == 2 && pCards[0].y == pCards[1].y) pCards[0].centerY else pCards.maxOf { it.y } + CARD_H
            val childTop = kCards.minOf { it.y }
            val busY = childTop - ROW_GAP / 2
            lines += Line(startX, startY, startX, busY)
            val minX = minOf(startX, kCards.minOf { it.centerX })
            val maxX = maxOf(startX, kCards.maxOf { it.centerX })
            if (maxX > minX) lines += Line(minX, busY, maxX, busY)
            for (k in kCards) lines += Line(k.centerX, busY, k.centerX, k.y)
        }

        val width = (cards.values.maxOfOrNull { it.x + CARD_W } ?: 0f) + MARGIN
        val height = (cards.values.maxOfOrNull { it.y + CARD_H } ?: 0f) + MARGIN
        return Result(cards, lines, width, height, unconnected)
    }
}
