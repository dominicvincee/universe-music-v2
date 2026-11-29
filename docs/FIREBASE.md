# Menyalakan login dan playlist bersama

1. Buka https://console.firebase.google.com, buat project baru (paket gratis Spark).
2. **Authentication** → Get started → Sign-in method → aktifkan **Email/Password**.
3. **Firestore Database** → Create database → mode production.
4. Tab **Rules**: tempel isi `firestore.rules` dari repo ini → **Publish**.
5. **Project settings** → General: salin **Project ID** dan **Web API Key**.
6. Isi keduanya di `app/src/main/res/values/firebase.xml`, lalu build ulang.

Web API Key memang ikut di dalam APK; data dilindungi oleh Rules, jadi jangan longgarkan Rules.
Jangan pernah memasukkan file *service account* ke repo atau aplikasi.
