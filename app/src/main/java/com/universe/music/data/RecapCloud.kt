package com.universe.music.data

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Riwayat Recap cloud per UID. Firestore SDK mengelola cache offline persisten.
 * Riwayat lama listens.tsv sengaja tidak dimigrasikan otomatis karena belum terikat akun.
 */
object RecapCloud {
    /** Alasan penulisan terakhir gagal, untuk ditampilkan di halaman Recap (null = tidak ada masalah). */
    var lastWriteError by mutableStateOf<String?>(null)
        private set

    private fun codeOf(e: Throwable?): FirebaseFirestoreException.Code? =
        generateSequence(e) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()?.code

    /** Penjelasan yang bisa ditindaklanjuti, bukan pesan teknis. */
    fun explain(e: Throwable): String = when (codeOf(e)) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            "Firestore menolak akses ke users/{uid}/listens. Buka Firebase Console → Firestore Database → Rules, " +
                "tempel isi firestore.rules dari repo, lalu tekan Publish."
        FirebaseFirestoreException.Code.NOT_FOUND ->
            "Database Firestore \"(default)\" belum ada. Buat di Firebase Console → Firestore Database → Create database " +
                "(ID database harus (default))."
        FirebaseFirestoreException.Code.UNAUTHENTICATED -> "Sesi Firebase tidak valid. Keluar lalu login lagi."
        FirebaseFirestoreException.Code.UNAVAILABLE, FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
            "Belum bisa terhubung ke Firestore. Periksa koneksi internet."
        else -> e.message ?: e.javaClass.simpleName
    }

    private fun isConfigProblem(e: Throwable) = codeOf(e) in setOf(
        FirebaseFirestoreException.Code.PERMISSION_DENIED,
        FirebaseFirestoreException.Code.NOT_FOUND,
        FirebaseFirestoreException.Code.UNAUTHENTICATED,
    )

    private fun listens(uid: String) =
        FirebaseFirestore.getInstance().collection("users").document(uid).collection("listens")

    suspend fun append(listen: Listen, expectedUid: String) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
            ?: throw IllegalStateException("Firebase Authentication SDK belum memiliki sesi login. Keluar lalu login kembali.")
        if (uid != expectedUid) {
            throw IllegalStateException("UID Firebase berbeda dari akun aplikasi. Keluar lalu login kembali.")
        }
        withContext(Dispatchers.IO) {
            val fields = hashMapOf<String, Any>(
                "at" to listen.at,
                "ms" to listen.ms,
                "key" to listen.key,
                "id" to listen.id,
                "title" to listen.title,
                "artist" to listen.artist,
            )
            listen.thumb?.let { fields["thumb"] = it }
            // Deterministic ID avoids duplicate records when the same segment is retried.
            Log.i("RecapCloud", "Mengantrekan riwayat lagu: uid=$uid, title=${listen.title}, ms=${listen.ms}")
            listens(uid).document("${listen.at}_${listen.key}").set(fields)
                .addOnSuccessListener {
                    Log.i("RecapCloud", "Riwayat lagu terkonfirmasi tersimpan: uid=$uid, title=${listen.title}")
                    lastWriteError = null
                }
                .addOnFailureListener { error ->
                    Log.e("RecapCloud", "Gagal menyimpan riwayat untuk UID $uid", error)
                    lastWriteError = explain(error)
                }
        }
    }

    suspend fun readAll(): List<Listen> {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return emptyList()
        return withContext(Dispatchers.IO) {
            val snapshot = try {
                Tasks.await(listens(uid).get(), 20, TimeUnit.SECONDS)
            } catch (e: Exception) {
                // Masalah Rules/database harus terlihat, jangan disamarkan sebagai "kosong".
                if (isConfigProblem(e)) throw IllegalStateException(explain(e), e)
                // When offline, explicitly use previously synchronized Firestore cache.
                Tasks.await(listens(uid).get(Source.CACHE))
            }
            snapshot.documents.mapNotNull { doc ->
                val at = doc.getLong("at") ?: return@mapNotNull null
                val ms = doc.getLong("ms") ?: return@mapNotNull null
                val key = doc.getLong("key") ?: return@mapNotNull null
                val id = doc.getString("id") ?: return@mapNotNull null
                val title = doc.getString("title") ?: return@mapNotNull null
                val artist = doc.getString("artist") ?: return@mapNotNull null
                Listen(at, ms, key, id, title, artist, doc.getString("thumb"))
            }.sortedBy { it.at }
        }
    }

    /** Tulis, baca dari server, lalu hapus satu dokumen uji; hasilnya berupa kalimat siap tampil. */
    suspend fun selfTest(): String {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
            ?: return "Firebase belum punya sesi login. Keluar lalu login lagi."
        return withContext(Dispatchers.IO) {
            try {
                val doc = listens(uid).document("_check")
                Tasks.await(doc.set(mapOf("check" to System.currentTimeMillis())), 15, TimeUnit.SECONDS)
                Tasks.await(doc.get(Source.SERVER), 15, TimeUnit.SECONDS)
                Tasks.await(doc.delete(), 15, TimeUnit.SECONDS)
                lastWriteError = null
                "Koneksi Recap OK: menulis, membaca, dan menghapus di server berhasil."
            } catch (e: TimeoutException) {
                "Tidak ada jawaban dari server dalam 15 detik. Periksa internet, atau database (default) belum dibuat."
            } catch (e: Exception) {
                explain(e)
            }
        }
    }

    /**
     * Returns true only when every delete batch is acknowledged by Firestore.
     * The server read prevents an offline cache from being mistaken for the full account history.
     * If connectivity drops during a commit, Firestore may keep that write queued locally;
     * false tells the UI not to claim that server deletion is already complete.
     */
    suspend fun clearCurrentAccount(): Boolean {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
            ?: throw IllegalStateException("Login diperlukan untuk menghapus Recap.")
        return withContext(Dispatchers.IO) {
            val collection = listens(uid)
            val docs = Tasks.await(collection.get(Source.SERVER))
            var allConfirmed = true
            docs.documents.chunked(400).forEach { chunk ->
                val batch = FirebaseFirestore.getInstance().batch()
                chunk.forEach { batch.delete(it.reference) }
                try {
                    Tasks.await(batch.commit(), 15, TimeUnit.SECONDS)
                } catch (e: TimeoutException) {
                    // The SDK may still sync this queued write after this timeout.
                    allConfirmed = false
                }
            }
            allConfirmed
        }
    }
}
