package com.kyleken.kcalendar.data

import org.json.JSONArray
import org.json.JSONObject

/** One list as Kcalendar's GET /api/v1/lists returns it. */
data class ListSummary(
    val id: String,
    val name: String,
    val kind: String,
    val icon: String,
    val open: Int,
    val done: Int,
) {
    companion object {
        fun fromJson(o: JSONObject) = ListSummary(
            id = o.getString("id"),
            name = o.optString("name"),
            kind = o.optString("kind", "general"),
            icon = o.optString("icon", "📝"),
            open = o.optInt("open"),
            done = o.optInt("done"),
        )

        fun listFromJson(a: JSONArray) = (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
    }
}

/** One aisle heading and the items under it. */
data class AisleGroup(val id: String, val name: String, val items: List<ListItem>)

data class ListCategory(val id: String, val name: String, val sortOrder: Int)

data class ListItem(
    val id: String,
    val name: String,
    val quantity: Double?,
    val unit: String,
    val note: String,
    val categoryId: String?,
    val checked: Boolean,
    val createdAt: String,
) {
    /** "2 lb", "×3", or "" when no amount was given. Same as Kcalendar's formatAmount. */
    val amount: String
        get() {
            val q = quantity ?: return unit
            val r = Math.round(q * 100) / 100.0
            val n = if (r % 1.0 == 0.0) r.toLong().toString() else r.toString()
            return if (unit.isBlank()) "×$n" else "$n $unit"
        }

    /** What the widget and app show for the item, such as "Milk 2 gal" or "Eggs ×3". */
    val label: String
        get() = buildString {
            append(name)
            if (amount.isNotBlank()) append(" ").append(amount)
            if (note.isNotBlank()) append(" · ").append(note)
        }
}

/** One list with its items, as GET /api/v1/lists/:id returns it. */
data class ListDetail(
    val summary: ListSummary,
    val categories: List<ListCategory>,
    val items: List<ListItem>,
) {
    /**
     * Items still to get, grouped by aisle in store order, exactly as the wall display shows them:
     * each aisle's items oldest first, then anything without a known aisle under "Other".
     * A list without aisles is one group with no heading.
     */
    fun aisleGroups(): List<AisleGroup> {
        val open = sortLikeKcalendar(items.filter { !it.checked })
        if (categories.isEmpty()) return if (open.isEmpty()) emptyList() else listOf(AisleGroup("all", "", open))
        val known = categories.map { it.id }.toSet()
        val groups = categories.sortedBy { it.sortOrder }.map { c -> AisleGroup(c.id, c.name, open.filter { it.categoryId == c.id }) }
            .toMutableList()
        val rest = open.filter { it.categoryId == null || it.categoryId !in known }
        if (rest.isNotEmpty()) groups.add(AisleGroup("none", "Other", rest))
        return groups.filter { it.items.isNotEmpty() }
    }

    /** Ticked items, in the order the wall display's "In the cart" section shows them. */
    fun checkedItems(): List<ListItem> = sortLikeKcalendar(items.filter { it.checked }).reversed()

    /** This list with one item ticked or unticked, and the counts updated. */
    fun withChecked(itemId: String, checked: Boolean): ListDetail {
        var open = summary.open
        var done = summary.done
        val changed = items.map {
            if (it.id == itemId && it.checked != checked) {
                if (checked) { open--; done++ } else { open++; done-- }
                it.copy(checked = checked)
            } else it
        }
        return copy(summary = summary.copy(open = open.coerceAtLeast(0), done = done.coerceAtLeast(0)), items = changed)
    }

    /** Kcalendar's sortItems: aisle order, then when added, then name. */
    private fun sortLikeKcalendar(list: List<ListItem>): List<ListItem> {
        val order = categories.associate { it.id to it.sortOrder }
        return list.sortedWith(
            compareBy<ListItem>({ order[it.categoryId] ?: Int.MAX_VALUE }, { it.createdAt }, { it.name }),
        )
    }

    /** What the checked section is called: "In the cart" on a grocery list, like the display. */
    val checkedTitle: String
        get() = if (summary.kind == "grocery") "In the cart" else "Checked off"

    companion object {
        fun fromJson(raw: String): ListDetail = fromJson(JSONObject(raw))

        fun fromJson(o: JSONObject): ListDetail {
            val cats = o.optJSONArray("categories") ?: JSONArray()
            val items = o.optJSONArray("items") ?: JSONArray()
            return ListDetail(
                summary = ListSummary.fromJson(o),
                categories = (0 until cats.length()).map {
                    val c = cats.getJSONObject(it)
                    ListCategory(c.getString("id"), c.optString("name"), c.optInt("sortOrder"))
                },
                items = (0 until items.length()).map {
                    val i = items.getJSONObject(it)
                    ListItem(
                        id = i.getString("id"),
                        name = i.optString("name"),
                        quantity = if (i.isNull("quantity")) null else i.optDouble("quantity"),
                        unit = i.optString("unit"),
                        note = i.optString("note"),
                        categoryId = if (i.isNull("categoryId")) null else i.optString("categoryId"),
                        checked = i.optBoolean("checked"),
                        createdAt = i.optString("createdAt"),
                    )
                },
            )
        }

        /**
         * Ticks or unticks one item in a saved copy of the list, so the widget can show the change
         * at once while it is being sent to Kcalendar.
         */
        fun withChecked(raw: String, itemId: String, checked: Boolean): String {
            val o = JSONObject(raw)
            val items = o.optJSONArray("items") ?: return raw
            var open = o.optInt("open")
            var done = o.optInt("done")
            for (n in 0 until items.length()) {
                val i = items.getJSONObject(n)
                if (i.getString("id") == itemId && i.optBoolean("checked") != checked) {
                    i.put("checked", checked)
                    if (checked) { open--; done++ } else { open++; done-- }
                }
            }
            o.put("open", open.coerceAtLeast(0))
            o.put("done", done.coerceAtLeast(0))
            return o.toString()
        }
    }
}
