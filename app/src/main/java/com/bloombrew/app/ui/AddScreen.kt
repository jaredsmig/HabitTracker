package com.bloombrew.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.bloombrew.app.MainViewModel
import com.bloombrew.core.CoffeeEntry
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val roasts = listOf("light", "medium-light", "medium", "medium-dark", "dark")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddScreen(vm: MainViewModel) {
    val context = LocalContext.current
    var roaster by remember { mutableStateOf("") }
    var name by remember { mutableStateOf(vm.sharedText) }
    var roast by remember { mutableStateOf("") }
    var process by remember { mutableStateOf("") }
    var origin by remember { mutableStateOf("") }
    var variety by remember { mutableStateOf("") }
    var altitude by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var decaf by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val photo = vm.sharedPhoto

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { vm.sharedPhoto = shrink(context, it) }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) cameraUri?.let { vm.sharedPhoto = shrink(context, it) }
    }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Add a coffee", style = MaterialTheme.typography.headlineSmall)
        Text("Type what's on the bag, snap the label, or both. Claude fills the gaps and designs the profiles; Fellow Drops get Fellow's own recipe right away.",
            style = MaterialTheme.typography.bodyMedium)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val uri = newPhotoUri(context); cameraUri = uri; camera.launch(uri)
            }) { Text("Take photo") }
            OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Choose photo") }
        }
        if (photo != null) {
            val bmp = remember(photo) { BitmapFactory.decodeByteArray(photo, 0, photo.size) }
            if (bmp != null) Image(bmp.asImageBitmap(), "Bag photo", Modifier.fillMaxWidth().height(200.dp))
            Text("Photo attached. Claude reads the label on its next run.", style = MaterialTheme.typography.bodySmall)
        }

        OutlinedTextField(roaster, { roaster = it }, Modifier.fillMaxWidth(), label = { Text("Roaster") }, singleLine = true)
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Coffee name") }, singleLine = true)
        Text("Roast", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            roasts.forEach { r -> FilterChip(selected = roast == r, onClick = { roast = if (roast == r) "" else r }, label = { Text(r) }) }
        }
        OutlinedTextField(process, { process = it }, Modifier.fillMaxWidth(), label = { Text("Process (washed, natural, honey…)") }, singleLine = true)
        OutlinedTextField(origin, { origin = it }, Modifier.fillMaxWidth(), label = { Text("Origin") }, singleLine = true)
        OutlinedTextField(variety, { variety = it }, Modifier.fillMaxWidth(), label = { Text("Variety") }, singleLine = true)
        OutlinedTextField(altitude, { altitude = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), label = { Text("Altitude (m)") },
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        OutlinedTextField(notes, { notes = it }, Modifier.fillMaxWidth(), label = { Text("Tasting notes on the bag") })
        OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Anything for Claude? (\"for lattes\", \"I like it bright\")") })
        Row(verticalAlignment = Alignment.CenterVertically) { Switch(decaf, { decaf = it }); Text("  Decaf") }

        val canAdd = name.isNotBlank() || photo != null
        Button(
            enabled = canAdd && (vm.github.configured || name.isNotBlank()),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val id = if (name.isNotBlank()) CoffeeEntry.idFor(roaster, name)
                else "photo-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
                vm.add(
                    CoffeeEntry(
                        id = id, via = if (photo != null && name.isBlank()) "photo" else "manual",
                        roaster = roaster.trim(), name = name.trim(), roastLevel = roast, process = process.trim(),
                        origin = origin.trim(), variety = variety.trim(), altitudeMasl = altitude.toIntOrNull(),
                        tastingNotes = notes.trim(), note = note.trim(), isDecaf = decaf,
                    ),
                    photo,
                )
            },
        ) { Text("Add coffee") }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text("Search Fellow Drops", style = MaterialTheme.typography.titleMedium)
        Text("Fellow posts a recipe for every Drop. Find yours here to use Fellow's own profiles.", style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(query, { query = it }, Modifier.weight(1f), label = { Text("Coffee or roaster") }, singleLine = true)
            Button(onClick = { vm.searchDrops(query) }) { Text("Search") }
        }
        vm.dropResults.forEach { post ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(post.coffee, style = MaterialTheme.typography.titleSmall)
                    Text("by ${post.roaster}", style = MaterialTheme.typography.bodySmall)
                    Text(listOfNotNull(post.aidenLink?.let { "Aiden profile" }, post.espressoLink?.let { "Series 1 profile" })
                        .ifEmpty { listOf("No profile links found in the post") }.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = {
                        vm.add(CoffeeEntry(id = CoffeeEntry.idFor(post.roaster, post.coffee), via = "search", roaster = post.roaster, name = post.coffee), null)
                    }) { Text("Add this coffee") }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun newPhotoUri(context: Context): Uri {
    val dir = File(context.cacheDir, "photos").apply { mkdirs() }
    val file = File(dir, "bag-${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
}

/** A bag photo, scaled so its long side is at most 1600 px and saved as JPEG (well under 1 MB). */
fun shrink(context: Context, uri: Uri): ByteArray? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1600) sample *= 2
    val bmp = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val scale = 1600f / maxOf(bmp.width, bmp.height)
    val sized = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
    ByteArrayOutputStream().use { out -> sized.compress(Bitmap.CompressFormat.JPEG, 85, out); out.toByteArray() }
}.getOrNull()
