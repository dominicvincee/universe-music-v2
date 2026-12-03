package com.universe.music.data

import android.content.Context
import android.content.SharedPreferences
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
data class CloudLibrary(val playlists: String, val folders: String, val deleted: String)

/** Ringkasan playlist publik untuk hasil pencarian. */
data class PublicPlaylist(
    val id: String,
    val ownerId: String,
    val ownerName: String,
    val name: String,
    val trackCount: Int,
    val cover: String?,
)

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
        account = Account(uid, prefs.getString("email", "").orEmpty(), prefs.getString("name", "").orEmpty())
    }

    suspend fun signIn(email: String, password: String) {
        val result = auth("signInWithPassword", credentials(email, password))
        start(result, email, result.optString("displayName"))
    }

    suspend fun signUp(name: String, email: String, password: String) {
        val result = auth("signUp", credentials(email, password))
        start(result, email, name)
        // Akun sudah jadi; kegagalan menyimpan nama tidak membatalkan pendaftaran.
        runCatching { auth("update", JSONObject().put("idToken", idToken).put("displayName", name)) }
    }

    suspend fun resetPassword(email: String) {
        auth("sendOobCode", JSONObject().put("requestType", "PASSWORD_RESET").put("email", email))
    }

    fun signOut() {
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
            .put("ownerName", string(user.name.ifBlank { "Listener" }.take(80)))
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
        return CloudLibrary(value("playlists"), value("folders"), value("deleted"))
    }

    suspend fun putLibrary(library: CloudLibrary) {
        val user = account ?: throw CloudException("Sign in first")
        if (library.playlists.length + library.folders.length + library.deleted.length > 900_000) {
            throw CloudException("Your library is too large to sync")
        }
        val fields = JSONObject()
            .put("playlists", string(library.playlists))
            .put("folders", string(library.folders))
            .put("deleted", string(library.deleted))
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
            .put("ownerName", string(ownerName.ifBlank { "Listener" }.take(80)))
            .put("name", string(playlist.name.take(120)))
            .put("nameLower", string(playlist.name.take(120).lowercase(Locale.ROOT)))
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

    /** Cari playlist publik berdasarkan awal judul (tanpa membedakan huruf besar/kecil). */
    suspend fun searchPublic(query: String): List<PublicPlaylist> {
        val q = query.trim().lowercase(Locale.ROOT).take(100)
        if (q.isEmpty()) return emptyList()
        fun filter(op: String, value: String) = JSONObject().put(
            "fieldFilter",
            JSONObject().put("field", JSONObject().put("fieldPath", "nameLower")).put("op", op).put("value", string(value)),
        )
        val structured = JSONObject()
            .put("from", JSONArray().put(JSONObject().put("collectionId", "publicPlaylists")))
            .put(
                "where",
                JSONObject().put(
                    "compositeFilter",
                    JSONObject().put("op", "AND")
                        .put("filters", JSONArray().put(filter("GREATER_THAN_OR_EQUAL", q)).put(filter("LESS_THAN_OR_EQUAL", q + "\uf8ff"))),
                ),
            )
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
                ownerName = s("ownerName").ifBlank { "Listener" },
                name = s("name"),
                trackCount = f.optJSONObject("trackCount")?.optString("integerValue")?.toIntOrNull() ?: 0,
                cover = s("cover").ifEmpty { null },
            )
        }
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
        if (Store.name.isBlank() && name.isNotBlank()) Store.name = name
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
