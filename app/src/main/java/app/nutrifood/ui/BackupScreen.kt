package app.nutrifood.ui

import androidx.compose.ui.Alignment
import androidx.compose.material3.Switch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nutrifood.data.BackupFormat
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Sauvegarder toutes mes données dans un fichier ou un dossier, et les restaurer. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(vm: AppViewModel) {
    val c = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val backup = vm.app.backup
    @Suppress("UNUSED_VARIABLE") val rev = vm.revision // relire le dossier et la date après chaque action
    var pending by remember { mutableStateOf<BackupFormat.Content?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let { vm.exportBackup(it) } }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { vm.readBackup(uri).onSuccess { pending = it }.onFailure { vm.say(it.message ?: "Fichier illisible") } }
    }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) runCatching { vm.setBackupFolder(uri) }.onFailure { vm.say("Dossier inaccessible : ${it.message}") }
    }
    val when_ = DateTimeFormatter.ofPattern("d MMMM yyyy 'à' HH:mm", Locale.FRENCH)

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Sauvegarde") }, navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text("Tout ce que tu as saisi : journal (depuis le début), courses, placard, semaine, produits scannés, pesées, tes recettes, favoris, profil et objectifs. " +
                "Un seul fichier .json, lisible, à garder où tu veux (dossier du téléphone, carte SD, Nextcloud, Proton Drive…).", fontSize = 14.sp)

            Head("Sauvegarde automatique")
            Text("Comment ça marche :\n" +
                "• Un fichier par jour, rangé dans le dossier choisi par année, mois et semaine (2026 › 12 - Décembre › Semaine 49…).\n" +
                "• Toutes les 6 heures, même Nutrifood fermée, l'appli regarde si tu as changé quelque chose (repas, pesée, courses…). Si oui, le fichier du jour est remplacé par une version à jour ; sinon, rien n'est écrit (pas de batterie gaspillée).\n" +
                "• Le fichier du jour est toujours créé, même si tu n'as rien noté.\n" +
                "• Chaque fichier contient tout ton journal, et chaque repas garde son jour : un repas d'hier noté aujourd'hui compte bien pour hier, et un jour sans sauvegarde (téléphone éteint) ne fait rien perdre.\n" +
                "• Les 14 derniers fichiers sont gardés, les plus anciens effacés.",
                fontSize = 14.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
            val dir = backup.folder
            if (dir == null) {
                Button(onClick = { folder.launch(null) }, modifier = Modifier.padding(top = 8.dp)) { Text("Choisir un dossier") }
            } else {
                Text("Dossier : ${backup.folderName() ?: "choisi"}", fontWeight = FontWeight.Medium)
                Text(if (backup.lastAuto > 0) "Dernière sauvegarde : " + when_.format(Instant.ofEpochMilli(backup.lastAuto).atZone(ZoneId.systemDefault()))
                    else "Pas encore de sauvegarde", fontSize = 14.sp, color = c.onSurfaceVariant)
                backup.lastError?.let { Text("Dernier essai raté : $it", fontSize = 14.sp, color = c.error) }
                Text("Fichier d'aujourd'hui : ${BackupFormat.fileName(LocalDate.now())}", fontSize = 13.sp, color = c.onSurfaceVariant)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.backupNow() }, modifier = Modifier.weight(1f)) { Text("Sauvegarder maintenant") }
                    OutlinedButton(onClick = { folder.launch(dir) }, modifier = Modifier.weight(1f)) { Text("Changer") }
                }
                val ctx = androidx.compose.ui.platform.LocalContext.current
                var evening by remember { mutableStateOf(app.nutrifood.data.Freshness.eveningEnabled(ctx)) }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Vérifier aussi vers 23 h 50", fontWeight = FontWeight.Medium)
                        Text("Pour que les repas du soir soient dans la sauvegarde du jour", fontSize = 13.sp, color = c.onSurfaceVariant)
                    }
                    Switch(evening, { evening = it; app.nutrifood.data.Freshness.setEvening(ctx, it, app.nutrifood.data.EveningReceiver::class.java) })
                }
                TextButton(onClick = { vm.setBackupFolder(null) }) { Text("Arrêter la sauvegarde automatique", color = c.error) }
            }

            Head("Sauvegarde à la main")
            OutlinedButton(onClick = { save.launch(BackupFormat.fileName(LocalDate.now())) }, modifier = Modifier.fillMaxWidth()) { Text("Enregistrer une sauvegarde…") }

            Head("Restaurer")
            Text("Remplace les données de Nutrifood par celles d'une sauvegarde (par exemple sur un nouveau téléphone). Tu verras d'abord ce qu'elle contient.",
                fontSize = 14.sp, color = c.onSurfaceVariant)
            OutlinedButton(onClick = { open.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("Restaurer une sauvegarde…")
            }
            Text("Les recettes incluses, les photos et les valeurs calculées ne sont pas dans la sauvegarde : elles viennent avec l'appli.",
                fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp, bottom = 24.dp))
        }
    }
    pending?.let { p ->
        val date = runCatching { java.time.LocalDateTime.parse(p.created).format(when_) }.getOrDefault(p.created)
        AlertDialog(onDismissRequest = { pending = null }, title = { Text("Restaurer cette sauvegarde ?") },
            text = {
                Column {
                    Text("Faite le $date", fontWeight = FontWeight.Medium)
                    Text(BackupFormat.summary(p), modifier = Modifier.padding(top = 6.dp))
                    Text("Tes données actuelles seront remplacées (une copie est gardée dans l'appli).", color = c.error, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
                }
            },
            confirmButton = { TextButton(onClick = { vm.restoreBackup(p); pending = null }) { Text("Restaurer") } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Annuler") } })
    }
}

@Composable
private fun Head(t: String) = Text(t, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(top = 22.dp, bottom = 6.dp))
