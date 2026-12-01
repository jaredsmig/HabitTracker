package com.bloombrew.app.data

import com.bloombrew.core.BottomlessCoffee
import com.bloombrew.core.BottomlessOrders
import com.bloombrew.core.FellowBlog
import com.bloombrew.core.FellowDropPost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * Your Bottomless orders. Bottomless has no public API; this uses the routes its web app and the
 * community `drewvolz/bottomless` client use: log in with email and password (a session cookie,
 * kept in memory only), then read `/api/orders`.
 */
class Bottomless(base: OkHttpClient, private val email: () -> String?, private val password: () -> String?) {
    private val jar = MemoryCookies()
    private val http = base.newBuilder().cookieJar(jar).build()
    private val api = "https://app.bottomless.com/api"
    private var loggedIn = false

    val configured: Boolean get() = !email().isNullOrBlank() && !password().isNullOrBlank()

    private suspend fun post(url: String, body: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        http.newCall(Request.Builder().url(url).post(body.toRequestBody(JSON)).header("Accept", "application/json").build())
            .execute().use { it.code to it.body?.string().orEmpty() }
    }

    private suspend fun get(url: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        http.newCall(Request.Builder().url(url).get().header("Accept", "application/json").build())
            .execute().use { it.code to it.body?.string().orEmpty() }
    }

    private suspend fun login() {
        val e = email(); val p = password()
        if (e.isNullOrBlank() || p.isNullOrBlank()) throw IOException("Add your Bottomless login in Settings first.")
        val (code, _) = post("$api/auth/login", buildJsonObject { put("email", e); put("password", p) }.toString())
        if (code !in 200..299) throw IOException("Bottomless didn't accept that login ($code).")
        loggedIn = true
    }

    /** Your orders, newest first: past ones and whatever is on its way. */
    suspend fun recentCoffees(): List<BottomlessCoffee> {
        if (!loggedIn) login()
        var (code, text) = get("$api/orders")
        if (code == 401 || code == 403) { login(); val again = get("$api/orders"); code = again.first; text = again.second }
        if (code !in 200..299) throw IOException("Bottomless orders failed ($code).")
        val past = BottomlessOrders.parse(text)
        val coming = runCatching { get("$api/orders/in-transition").let { if (it.first in 200..299) BottomlessOrders.parse(it.second) else emptyList() } }
            .getOrDefault(emptyList())
        return (coming + past).distinctBy { it.orderId }
    }

    private class MemoryCookies : CookieJar {
        private val cookies = mutableListOf<Cookie>()
        @Synchronized override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            this.cookies.removeAll { c -> cookies.any { it.name == c.name && it.domain == c.domain } }
            this.cookies += cookies
        }
        @Synchronized override fun loadForRequest(url: HttpUrl): List<Cookie> = cookies.filter { it.matches(url) }
    }

    companion object {
        private val JSON = "application/json".toMediaType()
    }
}

/** Fellow's own recipes for Fellow Drop coffees, from the Brew Talks blog feed. Public, no login. */
class FellowDrops(private val http: OkHttpClient) {
    private var cache: List<FellowDropPost>? = null

    suspend fun posts(): List<FellowDropPost> {
        cache?.let { return it }
        val all = mutableListOf<FellowDropPost>()
        for (page in 1..4) {
            val xml = withContext(Dispatchers.IO) {
                runCatching {
                    http.newCall(Request.Builder().url("https://fellowproducts.com/blogs/brew-talks.atom?page=$page").get().build())
                        .execute().use { if (it.isSuccessful) it.body?.string() else null }
                }.getOrNull()
            } ?: break
            val found = FellowBlog.parseAtom(xml)
            all += found
            if (!xml.contains("<entry")) break
        }
        cache = all
        return all
    }

    suspend fun match(roaster: String, coffee: String): FellowDropPost? = FellowBlog.match(posts(), roaster, coffee)

    /** Posts whose coffee or roaster contains the words you typed. */
    suspend fun search(query: String): List<FellowDropPost> {
        val q = query.trim()
        if (q.isEmpty()) return posts().take(30)
        return posts().filter { p ->
            com.bloombrew.core.Names.similarity(q, "${p.coffee} ${p.roaster}") >= 0.5 ||
                p.title.contains(q, ignoreCase = true)
        }
    }
}
