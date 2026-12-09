package com.universe.music.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universe.music.data.Badges
import com.universe.music.data.Standing
import java.time.LocalDate

/** Hanya untuk Owner dan Developer; yang sebenarnya menjaga adalah Firestore Rules. */
@Composable
fun AdminScreen(vm: AppViewModel) {
    var uid by rememberSaveable { mutableStateOf("") }
    var monthHours by rememberSaveable { mutableStateOf("") }
    var yearHours by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopBar(vm, "Admin panel")
        if (!Standing.isAdmin) {
            Text("Admin only.", color = Dim, modifier = Modifier.padding(20.dp))
            return@Column
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(uid, { uid = it.trim() }, singleLine = true, label = { Text("UID pengguna") }, modifier = Modifier.fillMaxWidth())
            Button({ vm.adminLoad(uid) }, enabled = !vm.busy && uid.isNotBlank()) { Text("Buka") }

            val target = vm.admin
            if (target != null) {
                Text("UID: ${target.uid}", color = Dim, fontSize = 12.sp)
                Text("Peran: ${target.role?.label ?: "User"}", color = Dim, fontSize = 12.sp)

                Text("Badge", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(top = 8.dp))
                Badges.all.forEach { badge ->
                    val on = badge.id in target.granted
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(badge.name, Modifier.weight(1f))
                        TextButton({ vm.adminToggleBadge(badge.id) }, enabled = !vm.busy) { Text(if (on) "Cabut" else "Beri") }
                    }
                }

                Text("Waktu dengar", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(top = 8.dp))
                val today = LocalDate.now()
                val currentMonth = (target.offsets[Standing.monthPeriod(today)] ?: 0L) / 3_600_000.0
                val currentYear = (target.offsets[Standing.yearPeriod(today)] ?: 0L) / 3_600_000.0
                Text(
                    "Penyesuaian sekarang: bulan ini ${"%.1f".format(currentMonth)} jam, tahun ini ${"%.1f".format(currentYear)} jam",
                    color = Dim, fontSize = 12.sp,
                )
                OutlinedTextField(
                    monthHours, { monthHours = it }, singleLine = true,
                    label = { Text("Tambah/kurang jam bulan ini (mis. 5 atau -2.5)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    yearHours, { yearHours = it }, singleLine = true,
                    label = { Text("Tambah/kurang jam tahun ini") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        {
                            val m = monthHours.replace(',', '.').toDoubleOrNull() ?: 0.0
                            val y = yearHours.replace(',', '.').toDoubleOrNull() ?: 0.0
                            vm.adminAdjust(m, y)
                            monthHours = ""
                            yearHours = ""
                        },
                        enabled = !vm.busy,
                    ) { Text("Terapkan") }
                    OutlinedButton({ vm.adminResetTime() }, enabled = !vm.busy) { Text("Hapus semua") }
                }
                Text(
                    "Berlaku untuk tier, badge, dan Top Listener bulan dan tahun berjalan. Recap tetap memakai data asli. Setiap aksi tercatat.",
                    color = Dim, fontSize = 12.sp, modifier = Modifier.padding(bottom = 24.dp),
                )
            }
        }
    }
}
