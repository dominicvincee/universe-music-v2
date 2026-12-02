package com.universe.music.data

import android.util.Log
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
                }
                .addOnFailureListener { error ->
                    Log.e("RecapCloud", "Gagal menyimpan riwayat untuk UID $uid", error)
                }
        }
    }

    suspend fun readAll(): List<Listen> {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return emptyList()
        return withContext(Dispatchers.IO) {
            val snapshot = try {
                Tasks.await(listens(uid).get())
            } catch (e: Exception) {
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
