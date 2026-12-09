package com.universe.music.data

import android.content.Context
import android.content.SharedPreferences
import com.google.firebase.auth.FirebaseAuth
import com.google.android.gms.tasks.Tasks
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.universe.music.R
import com.universe.music.source.Track
import java.io.IOException
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class Account(val uid: String, val email: String, val name: String)

/** Isi pustaka (playlist dan folder) di akun, tersimpan sebagai teks JSON. */
data class CloudLibrary(
    val playlists: String,
    val folders: String,
    val deleted: String,
    val liked: String = "",
    val profileName: String = "",
    val nameAt: Long = 0L,
)

/** Ringkasan playlist publik untuk hasil pencarian. */
data class PublicPlaylist(
    val id: String,
    val ownerId: String,
    val ownerName: String,
    val name: String,
    val trackCount: Int,
    val cover: String?,
)

/** Info publik seseorang: peran (dari server), badge yang dipasang, dan total dengar periode ini kalau ikut Top Listener. */
data class PublicInfo(val role: Role?, val badges: List<String>, val monthMs: Long?, val yearMs: Long?)

data class LeaderEntry(val uid: String, val name: String, val ms: Long, val cover: String?)

data class SharedPlaylist(val code: String, val ownerName: String, val name: String, val tracks: List<Track>)

/** Pesan errornya aman ditampilkan ke pengguna. */
class CloudException(message: String) : IOException(message)

/** Akun (Firebase Authentication) dan playlist bersama (Firestore) lewat REST API. */
object Cloud {
    private lateinit var prefs: SharedPreferences
    private var apiKey = ""
    private var projectId = ""
    private val client = OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build()

    var account by mutableStateOf<Account?>(null)
        private set

    val configured get() = apiKey.isNotBlank() && projectId.isNotBlank()

    @Volatile private var idToken = ""
    @Volatile private var expiresAt = 0L

    fun init(context: Context) {
        apiKey = context.getString(R.string.firebase_api_key).trim()
        projectId = context.getString(R.string.firebase_project_id).trim()
        prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)
        val uid = prefs.getString("uid", null) ?: return
        // Firebase SDK session must match the REST session before account-scoped Recap is enabled.
        if (FirebaseAuth.getInstance().currentUser?.uid != uid) return
        account = Account(uid, prefs.getString("email", "").orEmpty(), prefs.getString("name", "").orEmpty())
    }

    suspend fun signIn(email: String, password: String) {
        val result = auth("signInWithPassword", credentials(email, password))
        signInSdk(email, password, result.getString("localId"))
        start(result, email, result.optString("displayName"))
    }

    suspend fun signUp(name: String, email: String, password: String) {
        val result = auth("signUp", credentials(email, password))
        signInSdk(email, password, result.getString("localId"))
        start(result, email, name)
        // Akun sudah jadi; kegagalan menyimpan nama tidak membatalkan pendaftaran.
        runCatching { auth("update", JSONObject().put("idToken", idToken).put("displayName", name)) }
    }

    private suspend fun signInSdk(email: String, password: String, expectedUid: String) {
        val user = withContext(Dispatchers.IO) {
            try {
                Tasks.await(FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password)).user
            } catch (e: Exception) {
                throw CloudException("Could not initialize the secure Recap session. Please try signing in again.")
            }
        }
        if (user?.uid != expectedUid) {
            FirebaseAuth.getInstance().signOut()
            throw CloudException("The account session did not match. Please sign in again.")
        }
    }

    suspend fun resetPassword(email: String) {
        auth("sendOobCode", JSONObject().put("requestType", "PASSWORD_RESET").put("email", email))
    }

    fun signOut() {
        runCatching { FirebaseAuth.getInstance().signOut() }
        idToken = ""
        expiresAt = 0
        account = null
        prefs.edit().clear().apply()
    }

    fun newShareCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = SecureRandom()
        return String(CharArray(12) { alphabet[random.nextInt(alphabet.length)] })
    }

    /** Membuat atau memperbarui salinan online playlist. */
    suspend fun publish(code: String, playlist: Playlist) {
        val user = account ?: throw CloudException("Sign in first")
        val tracks = JSONArray(
            playlist.tracks.filterNot { LocalMusic.isLocal(it.id) }.map {
                JSONObject().put("id", it.id).put("title", it.title).put("artist", it.artist)
                    .put("thumb", it.thumbnailUrl.orEmpty())
            },
        ).toString()
        if (tracks.length > 200_000) throw CloudException("This playlist is too large to share")
        val fields = JSONObject()
            .put("ownerId", string(user.uid))
            .put("ownerName", string(Store.name.ifBlank { Store.DEFAULT_NAME }.take(80)))
            .put("name", string(playlist.name.take(120)))
            .put("tracks", string(tracks))
        val body = JSONObject().put("fields", fields).toString().toRequestBody(JSON)
        send(authorized(code).patch(body).build())
    }

    suspend fun fetch(code: String): SharedPlaylist {
        val fields = send(authorized(code).get().build()).getJSONObject("fields")
        fun value(key: String) = fields.getJSONObject(key).getString("stringValue")
        val array = JSONArray(value("tracks"))
        val tracks = List(array.length()) {
            val t = array.getJSONObject(it)
            Track(t.getString("id"), t.getString("title"), t.getString("artist"), t.optString("thumb").ifEmpty { null })
        }
        return SharedPlaylist(code, value("ownerName"), value("name"), tracks)
    }

    suspend fun unpublish(code: String) {
        send(authorized(code).delete().build())
    }

    private fun string(value: String) = JSONObject().put("stringValue", value)

    private fun integer(value: Long) = JSONObject().put("integerValue", value.toString())

    private suspend fun docRequest(path: String): Request.Builder = Request.Builder()
        .url("https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents/$path")
        .header("Authorization", "Bearer ${token()}")

    private fun fail(code: Int, json: JSONObject): Nothing =
        throw CloudException(describe(code, json.optJSONObject("error")?.optString("message").orEmpty()))

    /** Pustaka milik akun ini, atau null kalau belum pernah disimpan. */
    suspend fun getLibrary(): CloudLibrary? {
        val user = account ?: throw CloudException("Sign in first")
        val (code, text) = call(docRequest("libraries/${user.uid}").get().build())
        val json = runCatching { JSONObject(text.ifBlank { "{}" }) }.getOrDefault(JSONObject())
        if (code == 404) return null
        if (code !in 200..299) fail(code, json)
        val fields = json.optJSONObject("fields") ?: return null
        fun value(key: String) = fields.optJSONObject(key)?.optString("stringValue").orEmpty()
        val stamp = fields.optJSONObject("nameAt")?.optString("integerValue")?.toLongOrNull() ?: 0L
        return CloudLibrary(value("playlists"), value("folders"), value("deleted"), value("liked"), value("profileName"), stamp)
    }

    suspend fun putLibrary(library: CloudLibrary) {
        val user = account ?: throw CloudException("Sign in first")
        if (library.playlists.length + library.folders.length + library.deleted.length + library.liked.length > 900_000) {
            throw CloudException("Your library is too large to sync")
        }
        val fields = JSONObject()
            .put("playlists", string(library.playlists))
            .put("folders", string(library.folders))
            .put("deleted", string(library.deleted))
            .put("liked", string(library.liked))
            .put("profileName", string(library.profileName.take(80)))
            .put("nameAt", integer(library.nameAt))
            .put("updatedAt", integer(System.currentTimeMillis()))
        val body = JSONObject().put("fields", fields).toString().toRequestBody(JSON)
        send(docRequest("libraries/${user.uid}").patch(body).build())
    }

    /** Membuat atau memperbarui playlist publik; id dokumen diawali uid pemilik. */
    suspend fun publishPublic(playlist: Playlist, ownerName: String) {
        val user = account ?: throw CloudException("Sign in first")
        val shared = playlist.tracks.filterNot { LocalMusic.isLocal(it.id) }
        val tracks = JSONArray(
            shared.map {
                JSONObject().put("id", it.id).put("title", it.title).put("artist", it.artist)
                    .put("thumb", it.thumbnailUrl.orEmpty())
            },
        ).toString()
        if (tracks.length > 200_000) throw CloudException("This playlist is too large to make public")
        val fields = JSONObject()
            .put("ownerId", string(user.uid))
            .put("ownerName", string(ownerName.ifBlank { Store.DEFAULT_NAME }.take(80)))
            .put("name", string(playlist.name.take(120)))
            .put("nameLower", string(playlist.name.take(120).lowercase(Locale.ROOT)))
            .put("keywords", JSONObject().put("arrayValue", JSONObject().put("values", JSONArray(keywords(playlist.name).map { string(it) }))))
            .put("trackCount", integer(shared.size.toLong()))
            .put("cover", string(shared.firstOrNull()?.thumbnailUrl.orEmpty().take(500)))
            .put("tracks", string(tracks))
            .put("updatedAt", integer(System.currentTimeMillis()))
        val body = JSONObject().put("fields", fields).toString().toRequestBody(JSON)
        send(docRequest("publicPlaylists/${user.uid}_${playlist.id}").patch(body).build())
    }

    suspend fun unpublishPublic(playlistId: String) {
        val user = account ?: throw CloudException("Sign in first")
        val (code, text) = call(docRequest("publicPlaylists/${user.uid}_$playlistId").delete().build())
        if (code == 404 || code in 200..299) return
        fail(code, runCatching { JSONObject(text) }.getOrDefault(JSONObject()))
    }

    /** Kata kunci pencarian: awalan (minimal 2 huruf) dari tiap kata judul, maksimal 120 entri. */
    fun keywords(name: String): List<String> {
        val out = LinkedHashSet<String>()
        for (word in name.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.take(10)) {
            val w = word.take(30)
            for (n in 2..w.length) out.add(w.substring(0, n))
            if (w.length == 1) out.add(w)
        }
        return out.take(120).toList()
    }

    /** Cari playlist publik: tiap kata di judul bisa dicari dari awalnya (tanpa membedakan huruf besar/kecil). */
    suspend fun searchPublic(query: String): List<PublicPlaylist> {
        val q = query.trim().lowercase(Locale.ROOT).take(100)
        if (q.isEmpty()) return emptyList()
        val tokens = q.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        val key = tokens.maxByOrNull { it.length }?.take(30) ?: return emptyList()
        val byKeyword = runPublicQuery(
            JSONObject().put(
                "fieldFilter",
                JSONObject().put("field", JSONObject().put("fieldPath", "keywords")).put("op", "ARRAY_CONTAINS").put("value", string(key)),
            ),
        )
        val byPrefix = runPublicQuery(
            JSONObject().put(
                "compositeFilter",
                JSONObject().put("op", "AND").put(
                    "filters",
                    JSONArray()
                        .put(JSONObject().put("fieldFilter", JSONObject().put("field", JSONObject().put("fieldPath", "nameLower")).put("op", "GREATER_THAN_OR_EQUAL").put("value", string(q))))
                        .put(JSONObject().put("fieldFilter", JSONObject().put("field", JSONObject().put("fieldPath", "nameLower")).put("op", "LESS_THAN_OR_EQUAL").put("value", string(q + "\uf8ff")))),
                ),
            ),
        )
        val seen = HashSet<String>()
        // Semua kata yang diketik harus ada (sebagai awalan kata) di judul.
        return (byPrefix + byKeyword).filter { seen.add(it.id) }.filter { p ->
            val words = p.name.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+"))
            tokens.all { t -> words.any { it.startsWith(t) } } || p.name.lowercase(Locale.ROOT).startsWith(q)
        }.take(20)
    }

    private suspend fun runPublicQuery(where: JSONObject): List<PublicPlaylist> {
        val structured = JSONObject()
            .put("from", JSONArray().put(JSONObject().put("collectionId", "publicPlaylists")))
            .put("where", where)
            .put("limit", 20)
        val body = JSONObject().put("structuredQuery", structured).toString().toRequestBody(JSON)
        val request = Request.Builder()
            .url("https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents:runQuery")
            .header("Authorization", "Bearer ${token()}")
            .post(body)
            .build()
        val (code, text) = call(request)
        if (code !in 200..299) fail(code, runCatching { JSONObject(text.trim().removePrefix("[").removeSuffix("]")) }.getOrDefault(JSONObject()))
        val array = runCatching { JSONArray(text) }.getOrDefault(JSONArray())
        val me = account?.uid
        return (0 until array.length()).mapNotNull { i ->
            val doc = array.getJSONObject(i).optJSONObject("document") ?: return@mapNotNull null
            val f = doc.optJSONObject("fields") ?: return@mapNotNull null
            fun s(k: String) = f.optJSONObject(k)?.optString("stringValue").orEmpty()
            val owner = s("ownerId")
            if (owner == me) return@mapNotNull null
            PublicPlaylist(
                id = doc.getString("name").substringAfterLast('/'),
                ownerId = owner,
                ownerName = s("ownerName").ifBlank { Store.DEFAULT_NAME },
                name = s("name"),
                trackCount = f.optJSONObject("trackCount")?.optString("integerValue")?.toIntOrNull() ?: 0,
                cover = s("cover").ifEmpty { null },
            )
        }
    }

    private fun strField(fields: JSONObject?, key: String) = fields?.optJSONObject(key)?.optString("stringValue").orEmpty()

    private suspend fun getFields(path: String): JSONObject? {
        val (code, text) = call(docRequest(path).get().build())
        if (code == 404) return null
        val json = runCatching { JSONObject(text.ifBlank { "{}" }) }.getOrDefault(JSONObject())
        if (code !in 200..299) fail(code, json)
        return json.optJSONObject("fields") ?: JSONObject()
    }

    /** Peran sendiri atau orang lain; null = user biasa. Hanya bisa diubah lewat Firebase Console. */
    suspend fun getRole(uid: String): Role? = Role.parse(strField(getFields("roles/$uid"), "role"))

    /** Badge khusus yang diberikan pemilik (koleksi badges, diubah lewat Console). */
    suspend fun getGrantedBadges(uid: String): List<String> =
        strField(getFields("badges/$uid"), "ids").split(',').map { it.trim() }.filter { it.isNotEmpty() }

    // ---- Panel admin (Owner dan Developer; dijaga Firestore Rules) ----

    /** Penyesuaian waktu dengar per periode (milidetik, bisa negatif), mis. {"m-2026-12": 18000000}. */
    suspend fun getOffsets(uid: String): Map<String, Long> {
        val o = runCatching { JSONObject(strField(getFields("adjustments/$uid"), "offsets").ifEmpty { "{}" }) }.getOrNull() ?: return emptyMap()
        return o.keys().asSequence().associateWith { o.optLong(it) }
    }

    suspend fun putOffsets(uid: String, offsets: Map<String, Long>) {
        val me = account ?: throw CloudException("Sign in first")
        val fields = JSONObject()
            .put("offsets", string(JSONObject(offsets.toMap()).toString()))
            .put("by", string(me.uid))
            .put("updatedAt", integer(System.currentTimeMillis()))
        send(docRequest("adjustments/$uid").patch(JSONObject().put("fields", fields).toString().toRequestBody(JSON)).build())
    }

    suspend fun putGrantedBadges(uid: String, ids: List<String>) {
        val fields = JSONObject().put("ids", string(ids.joinToString(",").take(200)))
        send(docRequest("badges/$uid").patch(JSONObject().put("fields", fields).toString().toRequestBody(JSON)).build())
    }

    suspend fun logAdmin(action: String, target: String, detail: String) {
        val me = account ?: throw CloudException("Sign in first")
        val fields = JSONObject()
            .put("by", string(me.uid))
            .put("target", string(target))
            .put("action", string(action.take(40)))
            .put("detail", string(detail.take(200)))
            .put("at", integer(System.currentTimeMillis()))
        send(docRequest("adminLog").post(JSONObject().put("fields", fields).toString().toRequestBody(JSON)).build())
    }

    suspend fun putEquippedBadges(ids: List<String>) {
        val user = account ?: throw CloudException("Sign in first")
        val fields = JSONObject()
            .put("badges", string(ids.joinToString(",").take(80)))
            .put("updatedAt", integer(System.currentTimeMillis()))
        send(docRequest("publicProfiles/${user.uid}").patch(JSONObject().put("fields", fields).toString().toRequestBody(JSON)).build())
    }

    private val infoCache = HashMap<String, Pair<Long, PublicInfo>>()

    /** Peran, badge, dan total dengar seseorang untuk ditampilkan di samping namanya (disimpan 5 menit). */
    suspend fun publicInfo(uid: String, monthPeriod: String, yearPeriod: String): PublicInfo {
        val now = System.currentTimeMillis()
        infoCache[uid]?.let { (at, info) -> if (now - at < 300_000) return info }
        fun ms(f: JSONObject?) = f?.optJSONObject("ms")?.optString("integerValue")?.toLongOrNull()
        val info = PublicInfo(
            role = runCatching { getRole(uid) }.getOrNull(),
            badges = runCatching { strField(getFields("publicProfiles/$uid"), "badges") }.getOrDefault("")
                .split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(3),
            monthMs = runCatching { ms(getFields("leaderboards/$monthPeriod/entries/$uid")) }.getOrNull(),
            yearMs = runCatching { ms(getFields("leaderboards/$yearPeriod/entries/$uid")) }.getOrNull(),
        )
        infoCache[uid] = now to info
        return info
    }

    /** Menyetor total dengar periode ini ke papan Top Listener (hanya kalau pengguna memilih ikut). */
    suspend fun putEntry(period: String, name: String, ms: Long, cover: String?) {
        val user = account ?: throw CloudException("Sign in first")
        val fields = JSONObject()
            .put("ownerName", string(name.ifBlank { Store.DEFAULT_NAME }.take(80)))
            .put("ms", integer(ms))
            .put("cover", string(cover.orEmpty().take(500)))
            .put("updatedAt", integer(System.currentTimeMillis()))
        send(docRequest("leaderboards/$period/entries/${user.uid}").patch(JSONObject().put("fields", fields).toString().toRequestBody(JSON)).build())
    }

    suspend fun deleteEntry(period: String) {
        val user = account ?: return
        val (code, text) = call(docRequest("leaderboards/$period/entries/${user.uid}").delete().build())
        if (code == 404 || code in 200..299) return
        fail(code, runCatching { JSONObject(text) }.getOrDefault(JSONObject()))
    }

    /** Peringkat teratas sebuah periode. */
    suspend fun topEntries(period: String, limit: Int = 5): List<LeaderEntry> {
        val structured = JSONObject()
            .put("from", JSONArray().put(JSONObject().put("collectionId", "entries")))
            .put("orderBy", JSONArray().put(JSONObject().put("field", JSONObject().put("fieldPath", "ms")).put("direction", "DESCENDING")))
            .put("limit", limit)
        val request = Request.Builder()
            .url("https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents/leaderboards/$period:runQuery")
            .header("Authorization", "Bearer ${token()}")
            .post(JSONObject().put("structuredQuery", structured).toString().toRequestBody(JSON))
            .build()
        val (code, text) = call(request)
        if (code !in 200..299) fail(code, runCatching { JSONObject(text.trim().removePrefix("[").removeSuffix("]")) }.getOrDefault(JSONObject()))
        val array = runCatching { JSONArray(text) }.getOrDefault(JSONArray())
        return (0 until array.length()).mapNotNull { i ->
            val doc = array.getJSONObject(i).optJSONObject("document") ?: return@mapNotNull null
            val f = doc.optJSONObject("fields") ?: return@mapNotNull null
            LeaderEntry(
                uid = doc.getString("name").substringAfterLast('/'),
                name = strField(f, "ownerName").ifBlank { Store.DEFAULT_NAME },
                ms = f.optJSONObject("ms")?.optString("integerValue")?.toLongOrNull() ?: 0L,
                cover = strField(f, "cover").ifEmpty { null },
            )
        }
    }

    /** Laporan playlist publik; satu laporan per pelapor per playlist (mengirim lagi menimpa yang lama). */
    suspend fun report(publicId: String, reason: String) {
        val user = account ?: throw CloudException("Sign in first")
        val fields = JSONObject()
            .put("reporterId", string(user.uid))
            .put("playlistId", string(publicId))
            .put("reason", string(reason.take(200)))
            .put("createdAt", integer(System.currentTimeMillis()))
        send(docRequest("reports/${user.uid}_$publicId").patch(JSONObject().put("fields", fields).toString().toRequestBody(JSON)).build())
    }

    suspend fun fetchPublic(id: String): SharedPlaylist {
        val fields = send(docRequest("publicPlaylists/$id").get().build()).getJSONObject("fields")
        fun value(key: String) = fields.getJSONObject(key).getString("stringValue")
        val array = JSONArray(value("tracks"))
        val tracks = List(array.length()) {
            val t = array.getJSONObject(it)
            Track(t.getString("id"), t.getString("title"), t.getString("artist"), t.optString("thumb").ifEmpty { null })
        }
        return SharedPlaylist(id, value("ownerName"), value("name"), tracks)
    }

    private suspend fun authorized(code: String): Request.Builder {
        if (!code.matches(Regex("[A-Z0-9]{12}"))) throw CloudException("That code isn't valid")
        val token = token()
        return Request.Builder()
            .url("https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents/sharedPlaylists/$code")
            .header("Authorization", "Bearer $token")
    }

    private suspend fun token(): String {
        if (idToken.isNotEmpty() && System.currentTimeMillis() < expiresAt) return idToken
        val refresh = prefs.getString("refresh", null) ?: throw CloudException("Sign in first")
        val request = Request.Builder()
            .url("https://securetoken.googleapis.com/v1/token?key=$apiKey")
            .post(FormBody.Builder().add("grant_type", "refresh_token").add("refresh_token", refresh).build())
            .build()
        val result = try {
            send(request)
        } catch (e: CloudException) {
            // Token dicabut (ganti password, akun dihapus): minta login ulang.
            if (e.message == SESSION_EXPIRED) signOut()
            throw e
        }
        keep(result.getString("id_token"), result.getString("expires_in"))
        prefs.edit().putString("refresh", result.getString("refresh_token")).apply()
        return idToken
    }

    private fun credentials(email: String, password: String) =
        JSONObject().put("email", email).put("password", password).put("returnSecureToken", true)

    private suspend fun auth(action: String, body: JSONObject): JSONObject = send(
        Request.Builder()
            .url("https://identitytoolkit.googleapis.com/v1/accounts:$action?key=$apiKey")
            .post(body.toString().toRequestBody(JSON))
            .build(),
    )

    private fun start(result: JSONObject, email: String, name: String) {
        val user = Account(result.getString("localId"), email, name)
        keep(result.getString("idToken"), result.getString("expiresIn"))
        prefs.edit()
            .putString("uid", user.uid)
            .putString("email", email)
            .putString("name", name)
            .putString("refresh", result.getString("refreshToken"))
            .apply()
        account = user
    }

    private fun keep(token: String, seconds: String) {
        idToken = token
        expiresAt = System.currentTimeMillis() + (seconds.toLong() - 60) * 1000
    }

    /** Mengirim permintaan; hanya gagal kalau tidak ada koneksi. Kode HTTP diperiksa pemanggil. */
    private suspend fun call(request: Request): Pair<Int, String> {
        if (!configured) throw CloudException("Online accounts aren't set up yet")
        return withContext(Dispatchers.IO) {
            try {
                client.newCall(request).execute().use { it.code to it.body.string() }
            } catch (e: IOException) {
                throw CloudException("No connection. Try again.")
            }
        }
    }

    private suspend fun send(request: Request): JSONObject {
        val (code, text) = call(request)
        val json = runCatching { JSONObject(text.ifBlank { "{}" }) }.getOrDefault(JSONObject())
        if (code in 200..299) return json
        throw CloudException(describe(code, json.optJSONObject("error")?.optString("message").orEmpty()))
    }

    private fun describe(code: Int, reason: String): String = when {
        reason.startsWith("EMAIL_EXISTS") -> "That email is already registered"
        reason.startsWith("INVALID_LOGIN_CREDENTIALS") || reason.startsWith("INVALID_PASSWORD") ||
            reason.startsWith("EMAIL_NOT_FOUND") -> "Wrong email or password"
        reason.startsWith("INVALID_EMAIL") -> "That email address isn't valid"
        reason.startsWith("WEAK_PASSWORD") -> "Password needs at least 6 characters"
        reason.startsWith("TOO_MANY_ATTEMPTS") -> "Too many attempts. Try again later."
        reason.startsWith("TOKEN_EXPIRED") || reason.startsWith("INVALID_REFRESH_TOKEN") ||
            reason.startsWith("USER_NOT_FOUND") || reason.startsWith("USER_DISABLED") -> SESSION_EXPIRED
        code == 400 && (reason.contains("too large", true) || reason.contains("exceeds", true)) -> "Your library is too large to sync"
        code == 404 -> "Playlist not found"
        code == 403 -> "Access denied. Check the Firestore rules."
        else -> "Server error ($code)"
    }

    private val JSON = "application/json".toMediaType()
    private const val SESSION_EXPIRED = "Your session ended. Sign in again."
}
