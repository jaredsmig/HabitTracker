package com.bloombrew.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A coffee from a Bottomless order. */
data class BottomlessCoffee(
    val orderId: String,
    val productId: String,
    val name: String,
    val roaster: String,
    val imageUrl: String?,
    val orderedAt: String,
)

/**
 * Reads the Bottomless orders response (`GET app.bottomless.com/api/orders`). There is no
 * published API, so this is lenient on purpose: it accepts `{data:[...]}` or a bare list, and the
 * product under `subproduct_id.product` (what you got) or `product_id.product`.
 */
object BottomlessOrders {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(text: String): List<BottomlessCoffee> {
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull() ?: return emptyList()
        val list = when (root) {
            is JsonArray -> root
            is JsonObject -> (root["data"] as? JsonArray) ?: (root["orders"] as? JsonArray) ?: JsonArray(emptyList())
            else -> JsonArray(emptyList())
        }
        return list.mapNotNull { (it as? JsonObject)?.let(::order) }
            .distinctBy { it.orderId }
            .sortedByDescending { it.orderedAt }
    }

    private fun order(o: JsonObject): BottomlessCoffee? {
        val product = productOf(o["subproduct_id"]) ?: productOf(o["product_id"]) ?: productOf(o["product"]) ?: return null
        val name = product.str("name") ?: return null
        val roaster = product.str("vendor_name") ?: (product["vendor_id"] as? JsonObject)?.str("name") ?: ""
        val orderedAt = listOf("date_initiated", "created_at", "createdAt", "date_fulfilled", "shipping_date", "updated_at")
            .firstNotNullOfOrNull { o.str(it) }.orEmpty()
        return BottomlessCoffee(
            orderId = o.str("_id") ?: o.str("id") ?: "${roaster}-$name",
            productId = product.str("_id").orEmpty(),
            name = name.trim(),
            roaster = roaster.trim(),
            imageUrl = product.str("small_image_src") ?: product.str("image_src"),
            orderedAt = orderedAt,
        )
    }

    private fun productOf(e: JsonElement?): JsonObject? {
        val o = e as? JsonObject ?: return null
        return (o["product"] as? JsonObject) ?: o.takeIf { it.containsKey("name") }
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }
}

/** A brew.link share link, sorted by machine. Espresso links end in `/espresso`. */
data class BrewLink(val url: String, val code: String, val machine: Machine) {
    companion object {
        private val pattern = Regex("""https?://(?:www\.)?brew\.link/p/([A-Za-z0-9]+)(/espresso)?""")

        fun find(text: String): List<BrewLink> = pattern.findAll(text).map {
            val code = it.groupValues[1]
            val espresso = it.groupValues[2].isNotEmpty()
            BrewLink(
                url = "https://brew.link/p/$code" + if (espresso) "/espresso" else "",
                code = code,
                machine = if (espresso) Machine.ESPRESSO else Machine.AIDEN,
            )
        }.distinctBy { it.url }.toList()

        fun parse(text: String): BrewLink? = find(text.trim()).firstOrNull()
    }
}

/** One "Fellow's Take on <coffee> by <roaster>" post from Fellow's Brew Talks blog. */
data class FellowDropPost(
    val title: String,
    val url: String,
    val coffee: String,
    val roaster: String,
    val links: List<BrewLink>,
    val text: String,
) {
    val aidenLink: BrewLink? get() = links.firstOrNull { it.machine == Machine.AIDEN }
    val espressoLink: BrewLink? get() = links.firstOrNull { it.machine == Machine.ESPRESSO }
}

/**
 * Fellow posts a recipe for each Fellow Drop coffee on its Shopify blog, as
 * "Fellow's Take on <Coffee> by <Roaster> | Brew Recipe". This reads the blog's Atom feed
 * (`fellowproducts.com/blogs/brew-talks.atom`) and keeps the posts that are recipes.
 */
object FellowBlog {
    private val entry = Regex("""<entry>(.*?)</entry>""", RegexOption.DOT_MATCHES_ALL)
    private val titleTag = Regex("""<title[^>]*>(.*?)</title>""", RegexOption.DOT_MATCHES_ALL)
    private val linkTag = Regex("""<link[^>]*href="([^"]+)"""")
    private val content = Regex("""<content[^>]*>(.*?)</content>""", RegexOption.DOT_MATCHES_ALL)
    private val take = Regex("""(?i)fellow.?s take on (.+?) by (.+?)(?:\s*[|:–-]\s*brew (?:recipe|guide).*)?$""")

    fun parseAtom(xml: String): List<FellowDropPost> = entry.findAll(xml).mapNotNull { m ->
        val body = m.groupValues[1]
        val title = unescape(titleTag.find(body)?.groupValues?.get(1).orEmpty()).trim()
        val url = linkTag.find(body)?.groupValues?.get(1).orEmpty()
        val html = unescape(content.find(body)?.groupValues?.get(1).orEmpty())
        post(title, url, html)
    }.toList()

    /** Also usable on a single post page's HTML. */
    fun post(title: String, url: String, html: String): FellowDropPost? {
        val t = take.find(title.replace("’", "'")) ?: return null
        val text = html.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
        return FellowDropPost(
            title = title,
            url = url,
            coffee = t.groupValues[1].trim(),
            roaster = t.groupValues[2].trim(),
            links = BrewLink.find(html),
            text = text,
        )
    }

    /** The post that best matches a coffee, if it's a confident match. */
    fun match(posts: List<FellowDropPost>, roaster: String, coffee: String): FellowDropPost? =
        posts.map { it to score(it, roaster, coffee) }
            .filter { it.second >= 0.75 }
            .maxByOrNull { it.second }?.first

    fun score(post: FellowDropPost, roaster: String, coffee: String): Double {
        val c = Names.similarity(post.coffee, coffee)
        if (c < 0.5) return 0.0
        val r = if (roaster.isBlank()) 0.5 else Names.similarity(post.roaster, roaster)
        return c * 0.7 + r * 0.3 + if (r >= 0.5) 0.1 else 0.0
    }

    private fun unescape(s: String) = s
        .replace("<![CDATA[", "").replace("]]>", "")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&#39;", "'").replace("&#x27;", "'").replace("&rsquo;", "'").replace("&amp;", "&")
}
