package com.androidwalesir.accuratemoneytracker.domain

/**
 * Everyday English words for the default categories (by `nameResKey`), so the rules can file
 * "lunch 350" or "uber 240" without an AI model. Renamed categories lose their key and these words.
 */
object CategoryKeywords {
    /** Other names for a whole category, so "vehicle" means all of Transport even if one entry mentions it. */
    val broad: Map<String, List<String>> = mapOf(
        "transport" to listOf("vehicle", "vehicles", "commute", "commuting", "car", "bike", "scooter", "conveyance", "gaadi", "gadi"),
        "fuel" to listOf("petrol", "diesel"), "taxi" to listOf("cab", "cabs", "taxis"), "public_transport" to listOf("buses", "trains"),
        "food" to listOf("khana", "khane", "eating", "meals", "eat"), "groceries" to listOf("ration", "sabzi", "grocery"),
        "health" to listOf("medical", "dawai", "dawa"), "clothing" to listOf("clothes", "kapde"), "bills" to listOf("bill"),
        "entertainment" to listOf("fun", "masti"), "travel" to listOf("trips", "vacation", "holidays"), "gifts" to listOf("presents"),
    )

    val byKey: Map<String, List<String>> = mapOf(
        "groceries" to listOf("grocery", "groceries", "vegetables", "veggies", "milk", "fruits", "supermarket", "kirana", "bigbasket", "blinkit", "zepto", "sabzi", "doodh", "atta", "rice", "dal", "bread", "egg", "eggs", "onion", "onions", "potato", "tomato", "paneer", "curd", "dahi", "oil", "sugar", "ration"),
        "restaurants" to listOf("lunch", "dinner", "breakfast", "brunch", "restaurant", "meal", "dosa", "pizza", "burger", "biryani", "thali", "sandwich", "puri", "panipuri", "golgappa", "golgappe", "momo", "momos", "samosa", "vada", "vadapav", "pav", "chaat", "bhel", "idli", "paratha", "maggi", "noodles", "shawarma", "bhature", "kachori", "snacks"),
        "coffee" to listOf("coffee", "tea", "chai", "cafe", "starbucks", "latte", "cappuccino"),
        "food_delivery" to listOf("swiggy", "zomato", "doordash", "ubereats", "delivery"),
        "food" to listOf("food", "eating", "snacks", "snack", "sweets", "icecream"),
        "fuel" to listOf("fuel", "petrol", "diesel", "gas", "cng"),
        "taxi" to listOf("uber", "ola", "lyft", "taxi", "cab", "rapido", "auto", "rickshaw"),
        "public_transport" to listOf("metro", "bus", "train", "subway", "tram", "local"),
        "transport" to listOf("parking", "toll", "transport", "fastag", "puncture"),
        "clothing" to listOf("clothes", "shirt", "jeans", "shoes", "dress", "tshirt", "chappal", "saree", "kurta", "tailor", "jacket", "socks"),
        "electronics" to listOf("phone", "laptop", "headphones", "charger", "electronics"),
        "shopping" to listOf("shopping", "amazon", "flipkart", "mall", "myntra"),
        "rent" to listOf("rent", "pg", "hostel"),
        "utilities" to listOf("electricity", "water", "gasbill", "utilities", "cylinder", "lpg"),
        "phone_internet" to listOf("recharge", "internet", "wifi", "broadband", "mobile"),
        "subscriptions" to listOf("netflix", "spotify", "prime", "hotstar", "youtube", "subscription"),
        "health" to listOf("medicine", "medicines", "doctor", "pharmacy", "hospital", "gym", "chemist", "clinic", "dettol", "bandage", "dentist", "checkup", "tablet", "tablets", "condom", "condoms", "dawai"),
        "entertainment" to listOf("movie", "movies", "cinema", "concert", "party"),
        "education" to listOf("books", "book", "course", "tuition", "fees", "school", "college"),
        "travel" to listOf("hotel", "flight", "trip", "airbnb", "travel", "holiday"),
        "gifts" to listOf("gift", "gifts", "present", "donation", "pooja", "puja", "shagun", "balloons", "flowers"),
        "personal_care" to listOf("haircut", "salon", "spa", "barber", "cosmetics", "shampoo", "soap", "shaving", "facewash", "parlour", "pads", "toothpaste"),
        "bills" to listOf("bill", "bills", "plumber", "electrician", "maid", "geyser", "repair", "carpenter"),
        "emi_loans" to listOf("emi", "loan"),
        "insurance" to listOf("insurance", "premium"),
        "salary" to listOf("salary", "paycheck", "wages", "stipend"),
        "business" to listOf("freelance", "client", "invoice", "business"),
        "interest" to listOf("interest", "dividend"),
        "refunds" to listOf("refund", "refunded", "cashback", "reimbursed", "reimbursement"),
        "gifts_received" to listOf("gifted"),
    )
}
