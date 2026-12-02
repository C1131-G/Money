@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cibi.money.data.Category
import com.cibi.money.data.MoneyRepository

@Composable
fun CategoriesScreen(
    ownerId: String,
    categories: List<Category>,
    repository: MoneyRepository,
    submit: (suspend () -> Unit) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Category?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Categories", style = MaterialTheme.typography.headlineMedium)
            TintedButton(onClick = { creating = true }) { Text("Add") }
        }
        listOf("expense", "income").forEach { kind ->
            Text(kind.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleLarge)
            categories.filter { it.kind == kind }.forEach { category ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(category.name)
                        if (category.archivedAt != null) Text("Archived", color = Apple.colors.secondaryLabel)
                        if (category.pending) {
                            Text(
                                if (category.conflict) "Sync conflict" else "Pending sync",
                                color = if (category.conflict) Apple.colors.red else Apple.colors.secondaryLabel,
                            )
                        }
                    }
                    TextButton(onClick = { editing = category }) { Text("Edit") }
                }
                if (category.conflict) {
                    Row {
                        TextButton(
                            onClick = { submit { repository.resolveConflict(ownerId, "category", category.id, true) } },
                        ) { Text("Keep mine") }
                        TextButton(
                            onClick = { submit { repository.resolveConflict(ownerId, "category", category.id, false) } },
                        ) { Text("Use cloud") }
                    }
                }
            }
        }
    }
    if (creating) {
        CategoryEditor(null, onDismiss = { creating = false }, onSave = {
            name,
            kind,
            ->
            submit { repository.addCategory(ownerId, name, kind) }
        })
    }
    editing?.let { category ->
        CategoryEditor(category, onDismiss = { editing = null }, onSave = { name, _ ->
            submit {
                repository.updateCategory(
                    category,
                    name,
                    category.archivedAt != null,
                )
            }
        }, onArchive = {
            submit { repository.updateCategory(category, category.name, category.archivedAt == null) }
            editing = null
        })
    }
}

@Composable
private fun CategoryEditor(
    existing: Category?,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    onArchive: (() -> Unit)? = null,
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var kind by remember(existing?.id) { mutableStateOf(existing?.kind ?: "expense") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add category" else "Edit category") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AppleTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (existing == null) ChoiceField("Type", kind, listOf("expense" to "Expense", "income" to "Income")) { kind = it }
            }
        },
        confirmButton = {
            TextButton(enabled = name.trim().length in 1..60, onClick = {
                onSave(name.trim(), kind)
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = {
            if (onArchive != null) TextButton(onClick = onArchive) { Text(if (existing?.archivedAt == null) "Archive" else "Restore") }
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
