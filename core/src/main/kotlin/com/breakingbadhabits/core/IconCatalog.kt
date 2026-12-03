package com.breakingbadhabits.core

import java.util.Locale

/**
 * Every icon the app offers for a quest, with the words that call it up. It drives three things:
 * the guess from a quest's name ("Buy tickets" → 🎟️), the suggestions shown as you type, and the
 * search box in the icon picker. Any emoji from the keyboard can still be used ([customIcon]).
 *
 * A word written with a leading `~` is a weak word: usually a verb like "buy" or "call", or a
 * vague one like "appointment". A name's strong words win over its weak ones, so "Buy tickets"
 * picks 🎟️ first and 🛒 second.
 */
object IconCatalog {
    const val DEFAULT = "✅"

    class Section(val title: String, val entries: List<Entry>)

    class Entry(val icon: String, words: String) {
        /** Normalized keywords (each may be several words), and whether each is weak. */
        internal val keys: List<Pair<String, Boolean>> = words.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            .map { w -> normalize(w.removePrefix("~")) to w.startsWith("~") }
        /** Every single word in the keywords, for prefix search. */
        internal val tokens: Set<String> = keys.flatMap { it.first.split(" ") }.toSet()
    }

    private fun e(icon: String, words: String) = Entry(icon, words)

    val sections: List<Section> = listOf(
        Section("Errands", listOf(
            e("✅", "done, check, task, todo, to do, finish"),
            e("🛒", "~buy, ~shop, shopping, ~order, ~pick up, ~purchase, cart, grocery, supermarket"),
            e("🛍️", "mall, store, boutique, clothes shopping"),
            e("📦", "package, parcel, delivery, ~ship, ~return, box, amazon"),
            e("📞", "~call, phone, ~ring, voicemail"),
            e("💬", "~text, message, ~reply, chat"),
            e("✉️", "~email, mail, letter, ~send, inbox"),
            e("📮", "post office, postcard, stamp"),
            e("📬", "mailbox"),
            e("🎁", "gift, present, ~wrap"),
            e("📝", "note, list, errand, ~write, draft, essay"),
            e("🔍", "research, ~search, ~find, ~look up, ~look for, ~figure out, compare"),
            e("💭", "~think, ~decide, decision, ~reflect, idea list"),
            e("📌", "~remember, important, pin"),
            e("⏰", "alarm, reminder, deadline, early, wake up"),
            e("📅", "~book, ~schedule, ~reserve, reservation, calendar, ~appointment, ~plan"),
            e("🏷️", "label, price, sale, ~sell, ebay, marketplace, yard sale"),
            e("✂️", "cut, scissors, trim, coupon"),
            e("🖨️", "print, printer, scan"),
            e("📄", "document, form, paperwork"),
            e("🖊️", "pen, signature, ~sign"),
            e("📁", "folder, file, archive"),
            e("🗂️", "~organize, ~sort"),
            e("📎", "attach, attachment, clip"),
            e("🪪", "id, license, driver license, ~renew"),
            e("🛂", "passport, visa"),
            e("🗳️", "vote, election, ballot"),
            e("🏛️", "dmv, city hall, government, permit"),
        )),
        Section("Home", listOf(
            e("🏠", "home, house, rent, mortgage, landlord"),
            e("🧹", "~clean, ~tidy, ~sweep, broom, declutter, chore"),
            e("🧽", "sponge, dish, dishwasher, ~scrub, ~wipe"),
            e("🧼", "soap, ~wash, sanitize"),
            e("🧺", "laundry, basket, ~fold, picnic"),
            e("🗑️", "trash, garbage, bin, ~empty, ~throw out, ~take out"),
            e("♻️", "recycle, recycling, compost"),
            e("🔧", "~fix, ~repair, wrench, maintenance"),
            e("🔨", "hammer, ~build, ~hang, ~assemble, shelf"),
            e("🪛", "screw, screwdriver, ~install"),
            e("🧰", "toolbox, tool, project, diy"),
            e("🪜", "ladder, gutter, roof, attic"),
            e("🚰", "faucet, sink, plumber, plumbing, leak"),
            e("🌡️", "thermostat, temperature, hvac, furnace, filter"),
            e("🧊", "ice, freezer, fridge, defrost"),
            e("💡", "light, bulb, lamp, idea"),
            e("🔌", "~charge, charger, plug, outlet, electric"),
            e("🔋", "battery"),
            e("🔑", "key, lock, locksmith, spare key"),
            e("🚪", "door, gate, garage"),
            e("🪟", "window, blind, curtain"),
            e("🛏️", "bed, sheet, mattress, pillow, ~make bed"),
            e("🛋️", "couch, sofa, living room, furniture"),
            e("🪑", "chair, table, desk"),
            e("🖼️", "picture, frame, poster, wall"),
            e("🛁", "bath, bathtub, bathroom"),
            e("🚿", "shower"),
            e("🚽", "toilet"),
            e("🧻", "toilet paper, paper towel, tissue"),
            e("🪴", "houseplant, repot, pot"),
            e("🌱", "plant, garden, seed, ~grow, weed"),
            e("🍂", "rake, autumn, yard"),
            e("❄️", "snow, ~shovel, winter"),
            e("🔥", "fire, fireplace, firewood, streak"),
            e("🕯️", "candle"),
            e("🧯", "smoke detector, fire alarm, extinguisher"),
            e("🐜", "ant, pest, exterminator"),
            e("🏘️", "neighbor, neighborhood, hoa"),
            e("🚚", "~move, moving, truck, haul, u haul"),
        )),
        Section("Food", listOf(
            e("🍽️", "dinner, meal, ~eat, restaurant, dining"),
            e("🍳", "breakfast, egg, ~cook, cooking, kitchen"),
            e("🥪", "lunch, sandwich"),
            e("🍱", "lunchbox, pack lunch, bento"),
            e("🍲", "soup, meal prep, stew, crockpot"),
            e("🥗", "salad, healthy"),
            e("🥦", "vegetable, veggie, broccoli, greens"),
            e("🍎", "fruit, apple"),
            e("🍌", "banana"),
            e("🍓", "berry, strawberry"),
            e("🥑", "avocado"),
            e("🍋", "lemon"),
            e("🥕", "carrot"),
            e("🥩", "meat, steak, protein"),
            e("🍗", "chicken, wing"),
            e("🐟", "fish, salmon, tuna, seafood"),
            e("🍞", "bread, bakery, toast"),
            e("🥯", "bagel"),
            e("🥐", "croissant, pastry"),
            e("🥛", "milk, dairy"),
            e("🧀", "cheese"),
            e("🥜", "nut, peanut, almond"),
            e("🍕", "pizza"),
            e("🍔", "burger, fast food"),
            e("🌮", "taco, mexican"),
            e("🍜", "ramen, noodle, pho"),
            e("🍣", "sushi"),
            e("🍝", "pasta, spaghetti"),
            e("🥡", "takeout, leftover"),
            e("🍿", "popcorn, snack"),
            e("🍪", "cookie, biscuit"),
            e("🍩", "donut, doughnut"),
            e("🧁", "cupcake, ~bake, baking"),
            e("🍰", "cake, dessert"),
            e("🍦", "ice cream"),
            e("🍫", "chocolate, candy, sugar, sweet"),
            e("☕", "coffee, cafe, espresso, latte"),
            e("🍵", "tea, matcha"),
            e("🧋", "boba, bubble tea"),
            e("🧃", "juice"),
            e("🥤", "~drink, soda, smoothie, shake"),
            e("💧", "water, hydrate, hydration"),
            e("🍺", "beer, bar, pub, brewery"),
            e("🍷", "wine"),
            e("🥃", "alcohol, whiskey, liquor, booze, sober"),
        )),
        Section("Health", listOf(
            e("🩺", "doctor, ~appointment, checkup, physical, clinic"),
            e("🏥", "hospital, urgent care, surgery"),
            e("🦷", "dentist, teeth, tooth, floss"),
            e("🪥", "toothbrush, brush teeth"),
            e("👁️", "eye, eye doctor, optometrist, vision, contact, contact lens"),
            e("👓", "glasses"),
            e("💊", "pill, medicine, med, vitamin, prescription, pharmacy, refill, supplement"),
            e("💉", "shot, vaccine, flu shot"),
            e("🩸", "blood, blood test, donate blood, period"),
            e("🩹", "bandage, first aid, injury, wound"),
            e("🦴", "bone, physio, physical therapy, chiropractor, back"),
            e("🤒", "sick, cold, flu, fever"),
            e("🧠", "therapy, therapist, brain, mental health"),
            e("😴", "sleep, nap, bedtime, rest, tired"),
            e("🧘", "yoga, stretch, meditate, meditation, breathe, mindful, calm"),
            e("💆", "massage, spa, relax, self care"),
            e("🧖", "sauna, steam"),
            e("💇", "haircut, hair, barber, salon"),
            e("💅", "nail, manicure, pedicure"),
            e("🪒", "shave, razor"),
            e("🧴", "skincare, lotion, moisturize, sunscreen"),
            e("🧍", "posture, stand, standing"),
            e("⚖️", "weigh, weight, scale, lawyer, legal, court"),
            e("📏", "measure, measurement, tape"),
            e("🚭", "smoke, smoking, quit smoking, cigarette, vape, nicotine"),
            e("📵", "no phone, screen, screen time, social media, instagram, tiktok, doomscroll"),
            e("🚫", "~no, ~quit, ~avoid, ~stop, ~limit, ~cut back"),
        )),
        Section("Fitness", listOf(
            e("🏋️", "gym, lift, workout, weights, bench, squat, deadlift"),
            e("💪", "strength, strong, push up, pushup, pull up, plank, ab"),
            e("🏃", "run, jog, cardio, 5k, marathon"),
            e("🚶", "walk, step, stroll"),
            e("🥾", "hike, hiking, trail, boot"),
            e("🚲", "bike, bicycle, cycle, cycling, spin"),
            e("🏊", "swim, pool, lap"),
            e("🚣", "row, rowing, kayak, canoe"),
            e("🧗", "climb, climbing, boulder"),
            e("⛷️", "ski, skiing, snowboard"),
            e("⛸️", "skate, skating"),
            e("🏄", "surf, surfing"),
            e("⚽", "soccer"),
            e("🏀", "basketball"),
            e("🏈", "football"),
            e("⚾", "baseball, softball"),
            e("🎾", "tennis, pickleball"),
            e("🏓", "ping pong, table tennis"),
            e("🏸", "badminton"),
            e("🏐", "volleyball"),
            e("🏒", "hockey"),
            e("⛳", "golf"),
            e("🥊", "boxing, kickboxing, martial art, karate"),
            e("🎳", "bowling"),
            e("🥏", "frisbee"),
        )),
        Section("Money & work", listOf(
            e("💳", "~pay, bill, credit card, payment, subscription"),
            e("💵", "venmo, paypal, pay back, payback, tip, refund, ~reimburse"),
            e("💰", "money, cash, saving, ~save, budget"),
            e("🏦", "bank, deposit, atm, loan, ~transfer"),
            e("🧾", "receipt, invoice, expense"),
            e("🧮", "tax, accountant"),
            e("📈", "invest, investment, stock, 401k, ira, retirement"),
            e("🛡️", "insurance, warranty"),
            e("💼", "work, job, office, interview, career, resume, client"),
            e("💻", "computer, laptop, code, coding, website, software, ~backup"),
            e("📱", "app, iphone, android, phone case"),
            e("🌐", "internet, wifi, web, online"),
            e("☁️", "cloud, icloud"),
            e("🔒", "password, security"),
            e("⚙️", "setting, config, setup, ~set up"),
            e("🐛", "bug, debug"),
            e("📊", "report, spreadsheet, presentation, slide, data"),
            e("🤝", "~meet, meeting, network, ~catch up"),
            e("🚀", "launch, release"),
            e("📣", "announce, post, share"),
            e("📰", "news, newspaper, article"),
        )),
        Section("Learning", listOf(
            e("📚", "book, study, homework, library"),
            e("📖", "~read, reading, chapter, kindle"),
            e("🎓", "class, college, course, exam, graduation, lesson, university, degree"),
            e("🏫", "school, pickup, drop off, pta"),
            e("🎒", "backpack, school supplies"),
            e("✏️", "pencil, worksheet"),
            e("✍️", "writing, blog, author, novel"),
            e("📓", "journal, diary, notebook"),
            e("🔬", "science, lab"),
            e("🧪", "experiment, test"),
            e("🌍", "language, spanish, french, german, italian, japanese, duolingo, world"),
            e("🎧", "~listen, audiobook, headphone"),
            e("🎙️", "podcast, record, recording"),
            e("🔖", "bookmark, save for later"),
        )),
        Section("People", listOf(
            e("👨‍👩‍👧", "family, kid, child, children"),
            e("👶", "baby, diaper, daycare, nanny"),
            e("👵", "grandma, grandmother, grandpa, nana, mom, dad, parent"),
            e("👥", "friend, group, team, club"),
            e("👋", "visit, hello, say hi"),
            e("❤️", "love, date, date night, partner, wife, husband, heart"),
            e("💌", "card, thank you, valentine, love letter"),
            e("🎂", "birthday, bday, anniversary"),
            e("🎉", "party, celebrate, celebration, holiday"),
            e("🎄", "christmas, xmas, ornament"),
            e("🎃", "halloween, pumpkin, costume"),
            e("🦃", "thanksgiving, turkey"),
            e("💍", "wedding, ring, engagement, jewelry"),
            e("🙏", "pray, prayer, gratitude, grateful, ~thank"),
            e("⛪", "church, mass"),
            e("🕊️", "peace, forgive"),
            e("🙂", "mood, happy, smile"),
        )),
        Section("Fun", listOf(
            e("🎟️", "ticket, concert, show, event, admission, festival"),
            e("🎬", "movie, film, cinema"),
            e("📺", "tv, netflix, episode, series, ~watch"),
            e("🎭", "theater, theatre, musical, broadway"),
            e("🎮", "game, gaming, video game, xbox, playstation, nintendo, ~play"),
            e("🎲", "board game, dice, game night"),
            e("🧩", "puzzle, crossword, wordle"),
            e("♟️", "chess"),
            e("🎵", "music, song, playlist, spotify"),
            e("🎸", "guitar, bass, band"),
            e("🎹", "piano, keyboard"),
            e("🥁", "drum"),
            e("🎻", "violin"),
            e("🎤", "sing, karaoke, choir"),
            e("🎨", "paint, painting, art, draw, drawing, sketch"),
            e("📷", "photo, camera, photography"),
            e("🎥", "video, youtube, vlog"),
            e("🧶", "knit, knitting, crochet, yarn"),
            e("🧵", "sew, sewing, mend, stitch"),
            e("🎣", "fishing"),
            e("🧸", "toy"),
            e("🎈", "balloon"),
        )),
        Section("Travel", listOf(
            e("🚗", "car, ~drive, oil change, tire, parking, registration, car wash"),
            e("⛽", "gas, fuel, fill up"),
            e("🚌", "bus, commute"),
            e("🚆", "train, subway, metro"),
            e("✈️", "flight, ~fly, airport, plane, boarding"),
            e("🧳", "trip, travel, ~pack, packing, suitcase, luggage, vacation"),
            e("🏨", "hotel, airbnb, check in"),
            e("🗺️", "map, route, direction"),
            e("🏖️", "beach, sand"),
            e("⛺", "camp, camping, tent"),
            e("🏔️", "mountain"),
        )),
        Section("Nature & pets", listOf(
            e("🐶", "dog, puppy"),
            e("🐱", "cat, kitten, litter"),
            e("🐾", "pet, vet, groom, kennel"),
            e("🐠", "aquarium, fish tank"),
            e("🐦", "bird, feeder"),
            e("🐴", "horse"),
            e("🐔", "coop, hen"),
            e("🌳", "tree, park, forest"),
            e("🌸", "flower, spring, bloom"),
            e("☀️", "sun, sunshine, outside, outdoors"),
            e("🌧️", "rain, umbrella"),
            e("🌊", "ocean, sea, lake"),
            e("🌙", "night, evening, moon"),
            e("🌅", "morning, sunrise"),
        )),
        Section("Things", listOf(
            e("👕", "clothes, shirt, outfit, ~iron, ~wear"),
            e("👔", "dry cleaning, tie, suit"),
            e("👗", "dress, gown"),
            e("🧥", "coat, jacket"),
            e("👟", "shoe, sneaker"),
            e("🧦", "sock"),
            e("🧢", "hat, cap"),
            e("👜", "purse, bag, handbag"),
            e("🕶️", "sunglasses"),
            e("⌚", "smartwatch, wristwatch"),
            e("💎", "diamond, gem"),
            e("🪞", "mirror"),
        )),
        Section("Symbols", listOf(
            e("⭐", "star, favorite"),
            e("🎯", "goal, target, focus, aim"),
            e("🏆", "win, trophy, achievement, award"),
            e("⚡", "energy, quick, power"),
            e("🔁", "repeat, routine, habit, daily"),
            e("⏳", "timer, hourglass, wait"),
            e("🔔", "bell, notification"),
            e("❗", "urgent, asap"),
            e("❓", "question, ~ask"),
            e("💯", "hundred, perfect"),
            e("✨", "sparkle, fresh, shiny"),
            e("🌈", "rainbow"),
            e("🟢", "green"),
            e("🔴", "red"),
            e("🔵", "blue"),
            e("🟡", "yellow"),
        )),
    )

    val all: List<Entry> = sections.flatMap { it.entries }

    /** The icon a name most likely means ("Buy tickets" → 🎟️), or ✅ when nothing fits. */
    fun guess(name: String): String = suggest(name).firstOrNull() ?: DEFAULT

    /**
     * Icons that fit a name, best first. Strong words beat weak ones; among strong words, the
     * last one wins, since the thing a task is about tends to come last ("water the plants").
     */
    fun suggest(name: String, limit: Int = 6): List<String> {
        val words = words(name)
        if (words.isEmpty()) return emptyList()
        val text = " " + words.joinToString(" ") + " "
        val hits = all.flatMap { entry ->
            entry.keys.mapNotNull { (key, weak) ->
                val at = text.lastIndexOf(" $key ")
                if (at < 0) null else Hit(entry.icon, weak, at, at + key.length + 1)
            }
        }
        // A word inside a longer match doesn't count on its own: "credit card" isn't a "card".
        val kept = hits.filter { h -> hits.none { o -> o !== h && o.start <= h.start && o.end >= h.end && o.end - o.start > h.end - h.start } }
        return kept.sortedWith(compareBy<Hit> { it.weak }.thenByDescending { it.end })
            .map { it.icon }.distinct().take(limit)
    }

    private class Hit(val icon: String, val weak: Boolean, val start: Int, val end: Int)

    /**
     * The icon picker's search: every word typed must start one of an icon's words, or the name
     * of its section ("food"). Exact words rank first. A blank query matches nothing.
     */
    fun search(query: String): List<String> {
        val q = words(query)
        if (q.isEmpty()) return emptyList()
        val hits = sections.flatMap { section ->
            val title = words(section.title)
            section.entries.mapNotNull { entry ->
                val matches = q.all { w -> entry.tokens.any { it.startsWith(w) } || title.any { it.startsWith(w) } }
                if (!matches) null else entry to q.all { w -> w in entry.tokens }
            }
        }
        return hits.sortedByDescending { it.second }.map { it.first.icon }.distinct()
    }

    /**
     * Icons already on your quests, most used first: the custom ones you typed in come back here
     * without anything new being stored.
     */
    fun yours(used: List<String>, limit: Int = 12): List<String> =
        used.filter { it.isNotBlank() }.groupingBy { it }.eachCount().entries
            .sortedByDescending { it.value }.map { it.key }.take(limit)

    /**
     * What you typed into the picker's search box, as your own icon: its first emoji (with any
     * skin tone, joiners or flag pair kept whole). Null when it starts with a letter (that's a
     * search) or is blank.
     */
    fun customIcon(text: String): String? {
        val t = text.trim()
        if (t.isEmpty()) return null
        val first = t.codePointAt(0)
        if (Character.isLetter(first)) return null
        if (t.all { it.isDigit() || it.isWhitespace() }) return null
        return firstSymbol(t)
    }

    /** The first user-visible symbol of [text]: one emoji with its modifiers, joiners and pairs. */
    fun firstSymbol(text: String): String {
        if (text.isEmpty()) return text
        var i = Character.charCount(text.codePointAt(0))
        val firstCp = text.codePointAt(0)
        var regional = if (isRegional(firstCp)) 1 else 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val n = Character.charCount(cp)
            when {
                cp == 0xFE0E || cp == 0xFE0F || cp == 0x20E3 || cp in 0x1F3FB..0x1F3FF || cp in 0xE0020..0xE007F -> i += n
                cp == 0x200D && i + n < text.length -> i += n + Character.charCount(text.codePointAt(i + n))
                regional == 1 && isRegional(cp) -> { i += n; regional = 2 }
                else -> break
            }
        }
        return text.substring(0, i)
    }

    private fun isRegional(cp: Int) = cp in 0x1F1E6..0x1F1FF

    /** Lowercase words with simple plurals made singular: "Buy Tickets!" → [buy, ticket]. */
    internal fun words(text: String): List<String> =
        text.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.map(::singular)

    private fun normalize(phrase: String): String = words(phrase).joinToString(" ")

    private fun singular(w: String): String = when {
        w.length > 4 && w.endsWith("ies") -> w.dropLast(3) + "y"
        w.length > 4 && (w.endsWith("ches") || w.endsWith("shes") || w.endsWith("xes") || w.endsWith("sses")) -> w.dropLast(2)
        w.length > 3 && w.endsWith("s") && !w.endsWith("ss") && !w.endsWith("us") && !w.endsWith("is") -> w.dropLast(1)
        else -> w
    }
}
