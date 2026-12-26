package app.mymultiverse.ammo.domain.nutrition

/**
 * Splits meal→grocery AI labels into shopping items vs pantry staples (E4-10).
 * Pantry staples stay in a separate "check if you have these" section by default.
 *
 * Multilingual, token-based matching using [GroceryCategorizer]'s normalisation
 * (lowercase, strip diacritics, whole-token/phrase match — NO raw substring `contains`).
 */
object MealGroceryPartition {

    data class Result(
        val shopping: List<String>,
        val pantryStaples: List<String>,
    )

    /** Normalized phrase + pre-built boundary pattern (null for multi-word). */
    private data class Entry(
        val phrase: GroceryCategorizer.NormalizedPhrase,
    )

    /** Phrases that look like a staple but should NOT match (e.g. "bell pepper" → not pepper). */
    private val exclusionEntries: List<Entry> by lazy {
        buildList {
            // Lookalikes for pepper
            addAll("bell pepper", "bell peppers", "peperone", "peperoni", "peperoncino")
            // Lookalikes for onion
            addAll("green onion", "green onions", "spring onion", "spring onions", "scallion", "scallions", "cipollotto")
            // Lookalikes for ginger
            addAll("ginger ale")
        }
    }

    private val pantryEntries: List<Entry> by lazy {
        buildList {
            // Salt — EN, FR, ES, DE, IT
            addAll("salt", "sale", "sel", "sal", "salz")
            // Pepper (NOT bell pepper / peperone / peperoncino-as-vegetable)
            addAll("pepper", "pepe", "poivre", "pimienta", "pfeffer")
            // Oil — covers olive oil, vegetable oil, etc. via token match
            addAll("oil", "olio", "huile", "aceite", "ol")
            // Garlic
            addAll("garlic", "aglio", "ail", "ajo", "knoblauch")
            // Onion (NOT scallion / cipollotto / spring onion)
            addAll("onion", "cipolla", "oignon", "cebolla", "zwiebel")
            // Butter
            addAll("butter", "burro", "beurre", "mantequilla", "butter")
            // Soy sauce
            addAll("soy sauce", "salsa di soia", "sauce soja", "salsa de soja", "sojasosse")
            // Vinegar
            addAll("vinegar", "aceto", "vinaigre", "vinagre", "essig")
            // Broth / stock
            addAll("broth", "stock", "brodo", "bouillon", "caldo", "brühe")
            // Honey
            addAll("honey", "miele", "miel", "honig")
            // Herbs (generic)
            addAll("herbs", "herbes", "erbe", "kräuter", "hierbas")
            // Dill
            addAll("dill", "aneto", "aneth", "eneldo", "dill")
            // Basil
            addAll("basil", "basilico", "basilic", "albahaca", "basilikum")
            // Cumin
            addAll("cumin", "cumino", "comino", "kümmel", "cumino")
            // Sesame oil
            addAll("sesame oil", "olio di sesamo", "huile de sésame", "aceite de sésamo")
            // Ginger (NOT ginger ale)
            addAll("ginger", "zenzero", "gingembre", "jengibre", "ingwer")
        }
    }

    private fun MutableList<Entry>.addAll(vararg rawPhrases: String) {
        for (phrase in rawPhrases) {
            val normalized = GroceryCategorizer.normalize(phrase)
            if (normalized != null) {
                val wc = normalized.count { it == ' ' } + 1
                val boundary = if (wc == 1) Regex("(?:^|\\s)${Regex.escape(normalized)}(?:$|\\s)") else null
                add(Entry(GroceryCategorizer.NormalizedPhrase(normalized, wc, boundary)))
            }
        }
    }

    fun partition(labels: List<String>): Result {
        val shopping = linkedSetOf<String>()
        val pantry = linkedSetOf<String>()
        labels.forEach { raw ->
            val label = raw.trim()
            if (label.isEmpty()) return@forEach
            if (isPantryStaple(label)) {
                pantry += label
            } else {
                shopping += label
            }
        }
        return Result(
            shopping = shopping.toList(),
            pantryStaples = pantry.toList(),
        )
    }

    /**
     * Returns true when [label] matches a known pantry-staple phrase using
     * [GroceryCategorizer]'s whole-token matching (no raw substring `contains`).
     */
    fun isPantryStaple(label: String): Boolean {
        val normalized = GroceryCategorizer.normalize(label) ?: return false
        // Check exclusions first — "bell pepper" should not match "pepper"
        if (exclusionEntries.any { GroceryCategorizer.matches(normalized, it.phrase) }) {
            return false
        }
        return pantryEntries.any { entry ->
            GroceryCategorizer.matches(normalized, entry.phrase)
        }
    }
}
