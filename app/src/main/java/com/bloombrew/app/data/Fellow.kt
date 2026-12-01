package com.bloombrew.app.data

import com.bloombrew.core.AidenProfile
import com.bloombrew.core.EspressoProfile
import com.bloombrew.core.Machine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

class FellowException(message: String) : IOException(message)

/** A profile already on one of your machines (from Fellow, a Drop, or made by you). */
data class MachineProfile(val id: String, val title: String, val roaster: String, val folder: String, val raw: JsonObject)

/**
 * Fellow's cloud, the same one the Fellow app talks to. Fellow publishes no API: these routes
 * come from the community projects `fellow-aiden` (Aiden) and `curvia` (Espresso Series 1, which
 * Fellow calls "Solo"). Logging in uses your Fellow email and password from the [Vault]; the
 * short-lived token is kept in memory only.
 *
 *  - Aiden: `/v1/devices/{FB_id}/profiles` (create) and `.../{pid}/share` → `https://brew.link/p/<code>`
 *  - Series 1: `/v2/solo/devices/{FS_id}/profiles` (create, with `settingsVersion`) and
 *    `.../{pid}/share` → `https://brew.link/p/<code>/espresso`
 *  - Reading a shared link needs no login: `/v1/shared/{code}` and `/v2/shared/{code}/espresso`.
 */
class Fellow(private val http: OkHttpClient, private val email: () -> String?, private val password: () -> String?) {
    private val host = "https://l8qtmnc692.execute-api.us-west-2.amazonaws.com"
    private val ua = "Fellow/5 CFNetwork/1568.300.101 Darwin/24.2.0"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = true; coerceInputValues = true }
    private val lock = Mutex()
    private var token: String? = null
    private var devices: List<JsonObject>? = null

    val configured: Boolean get() = !email().isNullOrBlank() && !password().isNullOrBlank()

    fun forget() { token = null; devices = null }

    private suspend fun login(): String = lock.withLock {
        token?.let { return it }
        val e = email(); val p = password()
        if (e.isNullOrBlank() || p.isNullOrBlank()) throw FellowException("Add your Fellow login in Settings first.")
        val body = buildJsonObject { put("email", e); put("password", p) }.toString()
        val text = try {
            raw("POST", "/v1/auth/login", body, auth = false)
        } catch (_: Unauthorized) {
            throw FellowException("Fellow didn't accept that email and password.")
        }
        val t = (json.parseToJsonElement(text) as? JsonObject)?.str("accessToken")
            ?: throw FellowException("Fellow didn't accept that login.")
        token = t
        t
    }

    private suspend fun raw(method: String, path: String, body: String?, auth: Boolean = true): String = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(host + path).header("User-Agent", ua)
        if (auth) token?.let { b.header("Authorization", "Bearer $it") }
        val rb = body?.toRequestBody(JSON)
        when (method) {
            "GET" -> b.get()
            "POST" -> b.post(rb ?: ByteArray(0).toRequestBody(null))
            "PATCH" -> b.patch(rb!!)
            "DELETE" -> if (rb != null) b.delete(rb) else b.delete()
        }
        http.newCall(b.build()).execute().use { r ->
            val text = r.body?.string().orEmpty()
            when {
                r.isSuccessful -> text
                r.code == 401 -> throw Unauthorized()
                else -> throw FellowException("Fellow said ${r.code} for ${path.substringBefore('?').replace(Regex("[A-Z]{2}_[A-Za-z0-9]+"), "{device}")}: ${friendly(text)}")
            }
        }
    }

    private class Unauthorized : IOException("unauthorized")

    /** Calls with the token, logging in (again) when it's missing or expired. */
    private suspend fun authed(method: String, path: String, body: String? = null): String {
        if (token == null) login()
        return try {
            raw(method, path, body)
        } catch (_: Unauthorized) {
            token = null
            login()
            try { raw(method, path, body) } catch (_: Unauthorized) { throw FellowException("Fellow refused the login. Check it in Settings.") }
        }
    }

    private suspend fun allDevices(): List<JsonObject> {
        devices?.let { return it }
        val text = authed("GET", "/v2/devices?dataType=real")
        val list = (json.parseToJsonElement(text) as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
        devices = list
        return list
    }

    suspend fun deviceId(machine: Machine): String? = allDevices().firstOrNull { d ->
        val id = d.str("id").orEmpty()
        when (machine) {
            Machine.AIDEN -> id.startsWith("FB_")
            Machine.ESPRESSO -> id.startsWith("FS_") || d.str("deviceType") == "Solo"
        }
    }?.str("id")

    /** Which machines your account has, e.g. "Aiden ✓ · Series 1 ✓". */
    suspend fun describe(): String {
        val a = deviceId(Machine.AIDEN) != null
        val e = deviceId(Machine.ESPRESSO) != null
        return "Aiden ${if (a) "found" else "not found"} · Series 1 ${if (e) "found" else "not found"}"
    }

    private suspend fun requireDevice(machine: Machine): String = deviceId(machine)
        ?: throw FellowException(if (machine == Machine.AIDEN) "No Aiden on this Fellow account." else "No Espresso Series 1 on this Fellow account.")

    /** Saves the profile on your Aiden and returns (profile id, brew.link). */
    suspend fun saveAiden(profile: AidenProfile): Pair<String, String> {
        val id = requireDevice(Machine.AIDEN)
        val body = json.encodeToString(AidenProfile.serializer(), profile.sanitized())
        val created = json.parseToJsonElement(authed("POST", "/v1/devices/$id/profiles", body)).jsonObject
        val pid = created.str("id") ?: throw FellowException("The Aiden didn't return a profile id (is it full? It holds a limited number).")
        val link = shareLink(authed("POST", "/v1/devices/$id/profiles/$pid/share"))
        return pid to link
    }

    /** Saves the shot profile on your Series 1 and returns (profile id, brew.link). */
    suspend fun saveEspresso(profile: EspressoProfile): Pair<String, String> {
        val id = requireDevice(Machine.ESPRESSO)
        val dto = json.encodeToJsonElement(EspressoProfile.serializer(), profile.sanitized()).jsonObject.toMutableMap()
        dto["settingsVersion"] = JsonPrimitive(System.currentTimeMillis() / 1000)
        // Unset text fields are left out rather than sent as null.
        listOf("roasterName", "notes").forEach { k -> if (dto[k] is kotlinx.serialization.json.JsonNull) dto.remove(k) }
        val created = json.parseToJsonElement(authed("POST", "/v2/solo/devices/$id/profiles", JsonObject(dto).toString())).jsonObject
        val pid = created.str("id") ?: throw FellowException("The Series 1 didn't return a profile id.")
        val link = shareLink(authed("POST", "/v2/solo/devices/$id/profiles/$pid/share"))
        return pid to link
    }

    /** Shares a profile that's already on a machine (e.g. a Fellow Drop) and returns its brew.link. */
    suspend fun share(machine: Machine, profileId: String): String {
        val id = requireDevice(machine)
        val path = if (machine == Machine.AIDEN) "/v1/devices/$id/profiles/$profileId/share" else "/v2/solo/devices/$id/profiles/$profileId/share"
        return shareLink(authed("POST", path))
    }

    /** Profiles on a machine. On the Series 1 this includes Fellow Drops (folder "drops"). */
    suspend fun profiles(machine: Machine): List<MachineProfile> {
        val id = deviceId(machine) ?: return emptyList()
        val path = if (machine == Machine.AIDEN) "/v1/devices/$id/profiles" else "/v2/solo/devices/$id/profiles"
        val arr = json.parseToJsonElement(authed("GET", path)) as? JsonArray ?: return emptyList()
        return arr.mapNotNull { it as? JsonObject }.map {
            MachineProfile(it.str("id").orEmpty(), it.str("title").orEmpty(), it.str("roasterName").orEmpty(), it.str("folder").orEmpty(), it)
        }
    }

    fun aidenFrom(raw: JsonObject): AidenProfile? = runCatching { json.decodeFromJsonElement(AidenProfile.serializer(), raw) }.getOrNull()
    fun espressoFrom(raw: JsonObject): EspressoProfile? = runCatching { json.decodeFromJsonElement(EspressoProfile.serializer(), raw) }.getOrNull()

    /** Reads a public brew.link (no login needed) into a profile. */
    suspend fun resolveAiden(code: String): AidenProfile? = runCatching {
        aidenFrom(json.parseToJsonElement(raw("GET", "/v1/shared/$code", null, auth = false)).jsonObject)
    }.getOrNull()

    suspend fun resolveEspresso(code: String): EspressoProfile? = runCatching {
        espressoFrom(json.parseToJsonElement(raw("GET", "/v2/shared/$code/espresso", null, auth = false)).jsonObject)
    }.getOrNull()

    private fun shareLink(text: String): String =
        (json.parseToJsonElement(text) as? JsonObject)?.str("link") ?: throw FellowException("Fellow didn't return a share link.")

    private fun friendly(text: String): String {
        val msg = runCatching {
            when (val m = (json.parseToJsonElement(text) as? JsonObject)?.get("message")) {
                is JsonArray -> m.joinToString("; ") { (it as? JsonPrimitive)?.contentOrNull.orEmpty() }
                is JsonPrimitive -> m.contentOrNull
                else -> null
            }
        }.getOrNull()
        return (msg ?: text).take(200)
    }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    companion object {
        private val JSON = "application/json".toMediaType()
    }
}

@Suppress("unused")
private fun JsonElement.isNull() = this is JsonPrimitive && this.contentOrNull == null
