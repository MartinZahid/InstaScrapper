package com.example.igfollowers.data

import com.example.igfollowers.model.ComparisonResult
import com.example.igfollowers.model.InstagramUser
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

class InstagramClient {
    private var httpClient: OkHttpClient? = null
    private var selfPk: Long? = null

    private val BASE = "https://i.instagram.com/api/v1"
    private val USER_AGENT =
        "Instagram 276.0.0.26.124 Android (28/9; 420dpi; 1080x1920; Xiaomi; MI 8; dipper; qcom; en_US; 387096344)"
    private val IG_APP_ID = "567067343352427"

    suspend fun login(username: String, password: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val guid = UUID.randomUUID().toString()
            val phoneId = UUID.randomUUID().toString()
            val deviceId = "android-" + md5Hex(username + password).substring(0, 16)

            val store = MutableCookieJar()
            val client = OkHttpClient.Builder()
                .cookieJar(store)
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .followRedirects(false)
                .build()

            fetchCsrfToken(client, guid, store)

            val ts = System.currentTimeMillis() / 1000
            val body = FormBody.Builder()
                .add("username", username)
                .add("enc_password", "#PWD_INSTAGRAM:0:$ts:$password")
                .add("device_id", deviceId)
                .add("guid", guid)
                .add("phone_id", phoneId)
                .add("_csrftoken", store.get("csrftoken") ?: "")
                .add("login_attempt_count", "0")
                .build()

            val req = Request.Builder()
                .url("$BASE/accounts/login/")
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "en-US")
                .header("X-IG-App-ID", IG_APP_ID)
                .post(body)
                .build()

            val resp = client.newCall(req).execute()
            val raw = resp.body?.string() ?: ""

            if (!resp.isSuccessful) {
                return@withContext Result.failure(
                    InstagramException("HTTP ${resp.code}: ${extractMessage(raw)}")
                )
            }

            val json = JsonParser.parseString(raw).asJsonObject
            when (json.get("status")?.asString) {
                "ok" -> {
                    val user = json.getAsJsonObject("logged_in_user")
                    selfPk = user.get("pk").asLong
                    httpClient = client
                    Result.success(Unit)
                }
                "fail" -> Result.failure(InstagramException(extractMessage(raw)))
                else -> Result.failure(InstagramException("Login failed: $raw"))
            }
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    private fun fetchCsrfToken(client: OkHttpClient, guid: String, store: MutableCookieJar) {
        val req = Request.Builder()
            .url("$BASE/si/fetch_headers/?challenge_type=signup&guid=$guid")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        val resp = client.newCall(req).execute()
        for (h in resp.headers("Set-Cookie")) {
            val parts = h.split(";".toRegex(), 2)
            if (parts.size >= 2) {
                val kv = parts[0].split("=", limit = 2)
                if (kv.size == 2) store.set(kv[0], kv[1])
            }
        }
        resp.close()
    }

    private fun urlFollowers(pk: Long, next: String?): String {
        val base = "$BASE/friendships/$pk/followers/"
        return if (next != null) "$base?max_id=$next" else base
    }

    private fun urlFollowing(pk: Long, next: String?): String {
        val base = "$BASE/friendships/$pk/following/"
        return if (next != null) "$base?max_id=$next" else base
    }

    private data class Page(val users: List<InstagramUser>, val nextMaxId: String?)

    private fun fetchPage(url: String): Page {
        val c = httpClient ?: throw IllegalStateException("Not logged in")
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", "en-US")
            .header("X-IG-App-ID", IG_APP_ID)
            .get()
            .build()
        val resp = c.newCall(req).execute()
        val raw = resp.body?.string() ?: "{}"
        val json = JsonParser.parseString(raw).asJsonObject
        val users = json.getAsJsonArray("users")?.map { el ->
            val o = el.asJsonObject
            InstagramUser(
                pk = o.get("pk").asLong,
                username = o.get("username")?.asString ?: "",
                fullName = o.get("full_name")?.asString ?: "",
                profilePicUrl = o.get("profile_pic_url")?.asString ?: ""
            )
        } ?: emptyList()
        val next = json.get("next_max_id")?.asString
        return Page(users, next)
    }

    private suspend fun fetchAll(urlFn: (String?) -> String): Result<List<InstagramUser>> =
        withContext(Dispatchers.IO) {
            try {
                val all = mutableListOf<InstagramUser>()
                var cursor: String? = null
                do {
                    val page = fetchPage(urlFn(cursor))
                    all.addAll(page.users)
                    cursor = page.nextMaxId
                    if (cursor != null && all.size >= 5000) cursor = null
                } while (cursor != null)
                Result.success(all)
            } catch (e: Throwable) {
                Result.failure(e)
            }
        }

    suspend fun compare(): Result<ComparisonResult> = withContext(Dispatchers.IO) {
        val pk = selfPk ?: return@withContext Result.failure(InstagramException("Not logged in"))
        try {
            val f1 = fetchAll { urlFollowers(pk, it) }
            val f2 = fetchAll { urlFollowing(pk, it) }
            if (f1.isFailure) return@withContext Result.failure(f1.exceptionOrNull()!!)
            if (f2.isFailure) return@withContext Result.failure(f2.exceptionOrNull()!!)

            val followers = f1.getOrThrow()
            val following = f2.getOrThrow()

            val followerSet = followers.map { it.username }.toSet()
            val followingSet = following.map { it.username }.toSet()

            Result.success(
                ComparisonResult(
                    followers = followers,
                    following = following,
                    notFollowingBack = following.filter { it.username !in followerSet },
                    notFollowedBy = followers.filter { it.username !in followingSet }
                )
            )
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    private fun md5Hex(s: String): String {
        val digest = MessageDigest.getInstance("MD5")
        return digest.digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun extractMessage(raw: String): String {
        return try {
            val o = JsonParser.parseString(raw).asJsonObject
            o.get("message")?.asString ?: o.get("error_type")?.asString ?: raw.take(200)
        } catch (_: Exception) {
            raw.take(200)
        }
    }

    class InstagramException(message: String) : Exception(message)
}

class MutableCookieJar : CookieJar {
    private val map = mutableMapOf<String, String>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        for (c in cookies) map[c.name] = c.value
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        return map.map { Cookie.Builder().name(it.key).value(it.value).domain(url.host).build() }
    }

    fun get(name: String): String? = map[name]
    fun set(name: String, value: String) { map[name] = value }
}
