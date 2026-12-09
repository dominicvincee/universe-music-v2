package com.universe.music.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universe.music.data.Cloud
import com.universe.music.data.Store
import com.universe.music.data.Tiers
import androidx.compose.material3.AlertDialog

@Composable
fun LoginScreen(vm: AppViewModel) {
    var creating by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    // Password sengaja tidak disimpan ke saved state.
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val field = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        TopBar(vm, if (creating) "Create account" else "Sign in")
        Logo(Modifier.padding(16.dp))
        if (!Cloud.configured) {
            Text(
                "Online accounts aren't set up in this build yet. The app owner needs to add the Firebase settings (see docs/FIREBASE.md).",
                color = Dim,
                modifier = Modifier.padding(24.dp),
            )
            return@Column
        }
        if (creating) {
            OutlinedTextField(name, { name = it.take(80) }, field, label = { Text("Display name") }, singleLine = true, shape = Chamfer)
        }
        OutlinedTextField(
            email, { email = it }, field,
            label = { Text("Email") }, singleLine = true, shape = Chamfer,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        )
        OutlinedTextField(
            password, { password = it }, field,
            label = { Text("Password") }, singleLine = true, shape = Chamfer,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = { TextButton({ visible = !visible }) { Text(if (visible) "Hide" else "Show", fontSize = 12.sp) } },
        )
        if (vm.busy) {
            CircularProgressIndicator(Modifier.padding(16.dp))
        } else {
            Button(
                { if (creating) vm.signUp(name, email, password) else vm.signIn(email, password) },
                enabled = email.isNotBlank() && password.length >= 6 && (!creating || name.isNotBlank()),
                modifier = field,
                shape = Chamfer,
            ) { Text(if (creating) "Create account" else "Sign in") }
        }
        TextButton({ creating = !creating }) {
            Text(if (creating) "I already have an account" else "Create a new account")
        }
        if (!creating) {
            TextButton({ vm.resetPassword(email) }, enabled = email.isNotBlank() && !vm.busy) { Text("Forgot password?") }
        }
    }
}

@Composable
fun SharedScreen(vm: AppViewModel, code: String, public: Boolean = false) {
    LaunchedEffect(code) { vm.loadShared(code, public) }
    val state = vm.shared
    val playlist = state.playlist?.takeIf { it.code == code }
    var reporting by rememberSaveable { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            TopBar(vm, playlist?.name ?: "Shared playlist")
            StateNotice(Loadable(loading = state.loading, error = state.error)) { vm.loadShared(code, public) }
            if (playlist != null) {
                val ownerId = if (public) code.substringBefore('_') else ""
                LaunchedEffect(ownerId) { vm.loadInfo(ownerId) }
                val info = vm.infoFor(ownerId)
                Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("By ", color = Dim)
                    NameTag(
                        playlist.ownerName,
                        info?.role,
                        info?.let { Tiers.shown(it.monthMs ?: 0L, it.yearMs ?: 0L) },
                        fontSize = 14.sp,
                        iconSize = 24.dp,
                    )
                    Text(" • ${playlist.tracks.size} songs", color = Dim)
                }
                if (info != null) BadgeRow(info.badges, Modifier.padding(start = 20.dp, top = 6.dp))
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button({ vm.play(playlist.tracks) }, enabled = playlist.tracks.isNotEmpty()) { Text("Play") }
                    OutlinedButton({
                        Store.importPlaylist(playlist.name, playlist.tracks)
                        vm.message = "Saved to your library"
                    }) { Text("Save to library") }
                    if (public) TextButton({ reporting = true }) { Text("Report", color = Dim) }
                }
                if (reporting) {
                    AlertDialog(
                        onDismissRequest = { reporting = false },
                        title = { Text("Report this playlist") },
                        text = {
                            Column {
                                listOf("Inappropriate name or content", "Spam", "Copyright concern", "Something else").forEach { reason ->
                                    TextButton({
                                        reporting = false
                                        vm.report(code, reason)
                                    }) { Text(reason) }
                                }
                            }
                        },
                        confirmButton = {},
                        dismissButton = { TextButton({ reporting = false }) { Text("Cancel") } },
                    )
                }
            }
        }
        itemsIndexed(playlist?.tracks.orEmpty()) { i, track ->
            TrackRow(
                track,
                active = vm.current?.id == track.id,
                onClick = { vm.play(playlist?.tracks.orEmpty(), i) },
                onMenu = { vm.sheet = Sheet.TrackMenu(track) },
                onQueue = { vm.enqueue(track) },
            )
        }
    }
}

fun sharePlaylistText(context: Context, name: String, code: String) {
    val intent = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(
            Intent.EXTRA_TEXT,
            "Listen to my playlist \"$name\" on Universe Music.\nLibrary > Playlists > Open a friend's playlist, then enter: $code",
        )
    context.startActivity(Intent.createChooser(intent, "Share playlist"))
}
