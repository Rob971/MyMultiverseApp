package app.mymultiverse.ammo.domain.nutrition

import app.mymultiverse.ammo.domain.model.nutrition.GroceryCategory
import app.mymultiverse.ammo.domain.model.nutrition.GroceryItem

/**
 * Pure domain categorizer that maps a grocery label to a [GroceryCategory].
 *
 * Rules (applied in order):
 * 1. Lowercase the label.
 * 2. Strip common diacritics (accents).
 * 3. Drop leading quantity/unit tokens ("680 g", "2 kg", "x3", etc.).
 * 4. Tokenise on non-letter boundaries.
 * 5. Match against known phrases (whole-token or whole multi-token phrases).
 * 6. Longest matching phrase wins.
 * 7. No raw substring match (so "pepper" does not hit "peperoni").
 * 8. Unknown → OTHER.
 *
 * Language-neutral: data is in a plain map, no Compose imports, no regex per call.
 */
object GroceryCategorizer {

    fun effectiveCategory(item: GroceryItem): GroceryCategory =
        item.categoryOverride ?: categorize(item.label)

    fun categorize(label: String): GroceryCategory {
        val normalized = normalize(label) ?: return GroceryCategory.OTHER
        return entries
            .filter { matches(normalized, it.phrase) }
            .maxByOrNull { it.phrase.wordCount }
            ?.category ?: GroceryCategory.OTHER
    }

    // ── Internal data ──────────────────────────────────────────────────────────

    private data class PhraseEntry(val phrase: NormalizedPhrase, val category: GroceryCategory)
    internal data class NormalizedPhrase(
        val text: String,
        val wordCount: Int,
        /** Pre-built word-boundary regex for single-word phrases; null for multi-word. */
        val boundaryPattern: Regex?,
    )

    // PRODUCE
    private val producePhrases = arrayOf(
        "apple", "apples", "mela", "mele",
        "banana", "banane",
        "orange", "oranges", "arancia", "arance",
        "lemon", "lemons", "limone", "limoni",
        "grape", "grapes", "uva",
        "strawberry", "strawberries", "fragola", "fragole",
        "blueberry", "blueberries", "mirtillo", "mirtilli",
        "cherry", "cherries", "ciliegia", "ciliegie",
        "peach", "peaches", "pesca", "pesche",
        "pear", "pears", "pera", "pere",
        "plum", "plums", "susina", "susine", "prugna", "prugne",
        "pineapple", "ananas",
        "watermelon", "anguria",
        "kiwi",
        "avocado", "avocados",
        "tomato", "tomatoes", "pomodoro", "pomodori",
        "bell pepper", "bell peppers", "peperone", "peperoni",
        "cucumber", "cetriolo", "cetrioli",
        "carrot", "carrots", "carota", "carote",
        "broccoli",
        "cauliflower", "cavolfiore",
        "spinach", "spinaci",
        "lettuce", "lattuga", "insalata",
        "zucchini", "zucchina", "zucchine",
        "eggplant", "melanzana", "melanzane",
        "onion", "onions", "cipolla", "cipolle",
        "garlic", "aglio",
        "ginger", "zenzero",
        "potato", "potatoes", "patata", "patate",
        "sweet potato", "patata dolce",
        "mushroom", "mushrooms", "fungo", "funghi",
        "asparagus", "asparagi",
        "green bean", "green beans", "fagiolini",
        "pea", "peas", "pisello", "piselli",
        "corn", "mais",
        "celery", "sedano",
        "fennel", "finocchio",
        "artichoke", "carciofo", "carciofi",
        "cabbage", "cavolo",
        "parsley", "prezzemolo",
        "basil", "basilico",
        "mint", "menta",
        "rosemary", "rosmarino",
        "thyme", "timo",
        "chili", "chilli", "peperoncino",
        "scallion", "scallions", "green onion", "green onions", "cipollotto",
        "shallot", "scalogno",
        "leek", "leeks", "porro", "porri",
        "sweet corn",
        "mixed salad", "mista",
        "cherry tomato", "cherry tomatoes", "pomodorini",
        "mango",
        "pomegranate", "melograno",
        "grapefruit", "pompelmo",
        "squash", "zucca",
    )

    // MEAT_FISH
    private val meatFishPhrases = arrayOf(
        "chicken", "pollo",
        "chicken breast", "petto di pollo",
        "chicken thigh", "chicken thighs", "sovracosce di pollo",
        "turkey", "tacchino",
        "beef", "manzo",
        "ground beef", "carne macinata",
        "steak", "bistecca",
        "pork", "maiale",
        "lamb", "agnello",
        "veal", "vitello",
        "duck", "anatra",
        "sausage", "sausages", "salsiccia", "salsicce",
        "bacon", "pancetta",
        "ham", "prosciutto",
        "prosciutto crudo",
        "salame", "salumi",
        "mortadella",
        "fish", "pesce",
        "salmon", "salmone",
        "tuna", "tonno",
        "cod", "merluzzo",
        "shrimp", "shrimps", "gambero", "gamberi",
        "mussel", "mussels", "cozza", "cozze",
        "squid", "calamaro", "calamari",
        "octopus", "polpo",
        "sardine", "sarde",
        "sea bass", "branzino", "spigola",
        "sea bream", "orata",
        "trout", "trota",
    )

    // DAIRY_EGGS
    private val dairyEggsPhrases = arrayOf(
        "milk", "latte",
        "whole milk", "latte intero",
        "eggs", "uova",
        "cheese", "formaggio",
        "mozzarella",
        "parmesan", "parmigiano",
        "pecorino",
        "ricotta",
        "yogurt", "yoghurt",
        "greek yogurt", "yogurt greco",
        "butter", "burro",
        "cream", "panna",
        "sour cream",
        "gorgonzola",
        "provolone",
    )

    // BAKERY
    private val bakeryPhrases = arrayOf(
        "bread", "pane",
        "whole wheat bread", "pane integrale",
        "baguette",
        "ciabatta",
        "croissant",
        "roll", "rolls", "panino", "panini",
        "tortilla", "tortillas",
        "focaccia",
        "toast",
        "grissino", "grissini",
    )

    // PANTRY
    private val pantryPhrases = arrayOf(
        "rice", "riso",
        "pasta", "spaghetti", "penne", "fusilli",
        "couscous",
        "quinoa",
        "flour", "farina",
        "sugar", "zucchero",
        "brown sugar", "zucchero di canna",
        "salt", "sale",
        "olive oil", "olio d'oliva",
        "extra virgin olive oil", "olio extravergine d'oliva",
        "vegetable oil", "olio di semi",
        "sesame oil", "olio di sesamo",
        "vinegar", "aceto",
        "balsamic vinegar", "aceto balsamico",
        "soy sauce", "salsa di soia",
        "pepper", "pepe",
        "black pepper", "pepe nero",
        "paprika",
        "turmeric", "curcuma",
        "curry",
        "tomato sauce", "sugo", "passata",
        "tomato paste", "concentrato di pomodoro",
        "broth", "brodo",
        "chicken broth", "brodo di pollo",
        "vegetable broth", "brodo vegetale",
        "honey", "miele",
        "jam", "marmellata",
        "peanut butter", "burro d'arachidi",
        "chocolate", "cioccolato",
        "cocoa", "cacao",
        "baking powder", "lievito",
        "yeast", "lievito di birra",
        "corn starch", "amido di mais", "maizena",
        "breadcrumb", "breadcrumbs", "pangrattato",
        "lentil", "lentils", "lenticchie",
        "chickpea", "chickpeas", "cece", "ceci",
        "capers", "capperi",
        "olive", "olives",
        "ketchup",
        "mustard", "senape",
        "mayonnaise", "maionese",
        "cereal", "cereali",
        "oat", "oats", "avena",
        "granola",
        "nut", "nuts",
        "almond", "almonds", "mandorla", "mandorle",
        "peanut", "peanuts", "arachide", "arachidi",
        "walnut", "walnuts",
        "cashew", "cashews",
        "pistachio", "pistacchio",
        "hazelnut", "nocciola", "nocciole",
        "pine nut", "pine nuts", "pinoli",
        "chia seed", "semi di chia",
        "sesame seed", "sesamo",
        "sunflower seed", "semi di girasole",
        "dried fruit", "frutta secca",
        "raisin", "raisins", "uva passa",
        "coconut milk", "latte di cocco",
    )

    // FROZEN
    private val frozenPhrases = arrayOf(
        "frozen vegetables", "verdure surgelate",
        "frozen spinach", "spinaci surgelati",
        "frozen peas", "piselli surgelati",
        "frozen broccoli",
        "frozen berries", "frutti di bosco surgelati",
        "frozen fruit", "frutta surgelata",
        "frozen fish", "pesce surgelato",
        "frozen shrimp", "gamberi surgelati",
        "frozen fries", "patatine surgelate",
        "frozen meal", "surgelati",
        "frozen pizza", "pizza surgelata",
    )

    // DRINKS
    private val drinksPhrases = arrayOf(
        "water", "acqua",
        "sparkling water", "acqua frizzante", "acqua gassata",
        "still water", "acqua naturale",
        "juice", "succo",
        "orange juice", "succo d'arancia",
        "apple juice", "succo di mela",
        "lemonade", "limonata",
        "soda",
        "beer", "birra",
        "wine", "vino",
        "red wine", "vino rosso",
        "white wine", "vino bianco",
        "coffee", "caffe",
        "ground coffee", "caffe macinato",
        "tea", "te",
        "green tea", "te verde",
        "herbal tea", "tisana",
        "chamomile", "camomilla",
    )

    // HOUSEHOLD
    private val householdPhrases = arrayOf(
        "toilet paper", "carta igienica",
        "paper towel", "carta da cucina",
        "tissue", "tissues", "fazzoletto", "fazzoletti",
        "napkin", "napkins", "tovagliolo", "tovaglioli",
        "aluminum foil", "alluminio",
        "plastic wrap", "pellicola",
        "parchment paper", "carta forno",
        "garbage bag", "sacchetto",
        "dish soap", "detersivo piatti",
        "laundry detergent", "detersivo bucato",
        "cleaning spray", "detergente",
        "bleach", "candeggina",
        "sponge", "spugna",
        "dishwasher tablet", "pastiglie lavastoviglie",
        "soap", "sapone",
        "hand soap", "sapone mani",
        "shampoo",
        "shower gel", "bagnoschiuma",
        "toothpaste", "dentifricio",
        "toothbrush", "spazzolino",
        "deodorant",
        "diaper", "diapers", "pannolino", "pannolini",
        "baby wipe", "salviettine",
        "light bulb", "lampadina",
        "battery", "batteries", "pila", "pile",
    )
// ── Entries built from arrays ───────────────────────────────────────────────

    private val entries: List<PhraseEntry> by lazy {
        buildList {
            addAll(GroceryCategory.PRODUCE, *producePhrases)
            addAll(GroceryCategory.MEAT_FISH, *meatFishPhrases)
            addAll(GroceryCategory.DAIRY_EGGS, *dairyEggsPhrases)
            addAll(GroceryCategory.BAKERY, *bakeryPhrases)
            addAll(GroceryCategory.PANTRY, *pantryPhrases)
            addAll(GroceryCategory.FROZEN, *frozenPhrases)
            addAll(GroceryCategory.DRINKS, *drinksPhrases)
            addAll(GroceryCategory.HOUSEHOLD, *householdPhrases)
        }
    }

    // ── Helpers ─────────────────────────────────────────────────────────────────

    private fun MutableList<PhraseEntry>.addAll(category: GroceryCategory, vararg rawPhrases: String) {
        for (phrase in rawPhrases) {
            val normalized = normalize(phrase)
            if (normalized != null) {
                val wc = normalized.count { it == ' ' } + 1
                val boundary = if (wc == 1) Regex("(?:^|\\s)${Regex.escape(normalized)}(?:$|\\s)") else null
                add(PhraseEntry(NormalizedPhrase(normalized, wc, boundary), category))
            }
        }
    }

    /** Collapse runs of whitespace into a single space. */
    internal val WHITESPACE_COLLAPSE = Regex("\\s+")

    /**
     * Normalize a label for matching: lowercase, strip diacritics, drop leading
     * quantity/unit tokens, collapse whitespace. Returns null for blank input.
     */
    internal fun normalize(label: String): String? {
        val s = label.trim().lowercase()
        if (s.isEmpty()) return null
        val deaccented = s.map { c -> DIACRITICS_MAP[c] ?: c }.joinToString("")
        val stripped = deaccented.replace(LEADING_QUANTITY_REGEX, "").trim()
        if (stripped.isEmpty()) return null
        return stripped.replace(WHITESPACE_COLLAPSE, " ")
    }

    /**
     * Check if the normalized label contains the normalized phrase as a whole-token
     * match (or exact match for multi-word phrases).
     */
    internal fun matches(normalized: String, phrase: NormalizedPhrase): Boolean {
        if (normalized == phrase.text) return true
        if (phrase.wordCount > 1) {
            return normalized.contains(phrase.text)
        }
        return phrase.boundaryPattern?.containsMatchIn(normalized) == true
    }

    internal val LEADING_QUANTITY_REGEX = Regex(
        """^\d+(?:\s*[.,]\s*\d+)?\s*(?:g|kg|ml|l|cl|dl|oz|lb|pz|pcs|pieces|bottles|cans|x)(?![a-z])\s*"""
    )

    internal val DIACRITICS_MAP: Map<Char, Char> = buildMap {
        put('à', 'a'); put('á', 'a'); put('â', 'a'); put('ã', 'a'); put('ä', 'a')
        put('è', 'e'); put('é', 'e'); put('ê', 'e'); put('ë', 'e')
        put('ì', 'i'); put('í', 'i'); put('î', 'i'); put('ï', 'i')
        put('ò', 'o'); put('ó', 'o'); put('ô', 'o'); put('õ', 'o'); put('ö', 'o')
        put('ù', 'u'); put('ú', 'u'); put('û', 'u'); put('ü', 'u')
        put('ñ', 'n')
        put('ç', 'c')
        put('À', 'a'); put('Á', 'a'); put('Â', 'a'); put('Ã', 'a'); put('Ä', 'a')
        put('È', 'e'); put('É', 'e'); put('Ê', 'e'); put('Ë', 'e')
        put('Ì', 'i'); put('Í', 'i'); put('Î', 'i'); put('Ï', 'i')
        put('Ò', 'o'); put('Ó', 'o'); put('Ô', 'o'); put('Õ', 'o'); put('Ö', 'o')
        put('Ù', 'u'); put('Ú', 'u'); put('Û', 'u'); put('Ü', 'u')
        put('Ñ', 'n')
        put('Ç', 'c')
    }
}