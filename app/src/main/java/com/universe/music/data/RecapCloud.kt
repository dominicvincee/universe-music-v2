package com.universe.music.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Riwayat Recap cloud per UID. Firestore SDK mengelola cache offline persisten.
 * Riwayat lama listens.tsv sengaja tidak dimigrasikan otomatis karena belum terikat akun.
 */
object RecapCloud {
    private fun listens(uid: String) =
        FirebaseFirestore.getInstance().collection("users").document(uid).collection("listens")

    suspend fun append(listen: Listen, expectedUid: String) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        if (uid != expectedUid) return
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
            listens(uid).document("${listen.at}_${listen.key}").set(fields)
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

    suspend fun clearCurrentAccount() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
            ?: throw IllegalStateException("Login diperlukan untuk menghapus Recap.")
        withContext(Dispatchers.IO) {
            val collection = listens(uid)
            val docs = try {
                Tasks.await(collection.get())
            } catch (e: Exception) {
                Tasks.await(collection.get(Source.CACHE))
            }
            docs.documents.chunked(400).forEach { chunk ->
                val batch = FirebaseFirestore.getInstance().batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit()
            }
        }
    }
}
