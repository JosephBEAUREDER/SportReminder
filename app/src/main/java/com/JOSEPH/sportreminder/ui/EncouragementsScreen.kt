package com.JOSEPH.sportreminder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.JOSEPH.sportreminder.data.AppDatabase
import com.JOSEPH.sportreminder.data.Encouragement
import com.JOSEPH.sportreminder.ui.theme.SynthSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Liste éditable des textes d'encouragement affichés de façon aléatoire pendant les minuteurs
// (voir TimerScreen). Pas liés à un exercice précis, contrairement aux phrases de motivation
// des notifications.
@Composable
fun EncouragementsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var encouragements by remember { mutableStateOf<List<Encouragement>>(emptyList()) }
    var editingTarget by remember { mutableStateOf<Encouragement?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            encouragements = withContext(Dispatchers.IO) { AppDatabase.get(context).getEncouragements() }
        }
    }

    LaunchedEffect(Unit) { reload() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp)
    ) {
        TextButton(onClick = onBack) { Text("← Retour") }
        Spacer(Modifier.height(8.dp))
        Text("Mots d'encouragement", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.secondary)
        Spacer(Modifier.height(4.dp))
        Text(
            "Affichés au hasard pendant les minuteurs, environ 10 secondes toutes les 2 minutes.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(encouragements) { encouragement ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = SynthSurface)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            encouragement.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Row {
                            TextButton(onClick = { editingTarget = encouragement }) { Text("Modifier") }
                            TextButton(onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { AppDatabase.get(context).deleteEncouragement(encouragement.id) }
                                    reload()
                                }
                            }) { Text("Suppr.") }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Button(onClick = { showAddDialog = true }) { Text("Ajouter un mot d'encouragement") }
    }

    if (showAddDialog) {
        EncouragementDialog(
            initialText = "",
            title = "Nouveau mot d'encouragement",
            onDismiss = { showAddDialog = false },
            onConfirm = { text ->
                scope.launch {
                    withContext(Dispatchers.IO) { AppDatabase.get(context).insertEncouragement(text) }
                    showAddDialog = false
                    reload()
                }
            }
        )
    }

    editingTarget?.let { target ->
        EncouragementDialog(
            initialText = target.text,
            title = "Modifier",
            onDismiss = { editingTarget = null },
            onConfirm = { text ->
                scope.launch {
                    withContext(Dispatchers.IO) { AppDatabase.get(context).updateEncouragement(target.copy(text = text)) }
                    editingTarget = null
                    reload()
                }
            }
        )
    }
}

@Composable
private fun EncouragementDialog(initialText: String, title: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initialText) }

    Dialog(onDismissRequest = onDismiss) {
        Card {
            Column(Modifier.padding(20.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Texte") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onDismiss) { Text("Annuler") }
                    Button(enabled = text.isNotBlank(), onClick = { onConfirm(text.trim()) }) { Text("Enregistrer") }
                }
            }
        }
    }
}
