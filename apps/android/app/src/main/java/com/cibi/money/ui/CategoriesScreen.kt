@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.cibi.money.data.Category
import com.cibi.money.data.MoneyRepository

@Composable
fun CategoriesScreen(
    ownerId: String,
    categories: List<Category>,
    repository: MoneyRepository,
    submit: (suspend () -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Category?>(null) }
    var deleting by remember { mutableStateOf<Category?>(null) }
    Page("Categories", "What your money is for.", onBack = onBack, onAdd = { creating = true }, addDescription = "Add category") {
        listOf("expense", "income").forEach { kind ->
            val group = categories.filter { it.kind == kind && (!it.deleted || it.conflict) }
            item {
                SectionHeader(kind.replaceFirstChar { it.uppercase() })
                InsetGroup {
                    if (group.isEmpty()) NoteRow("No categories yet. Tap + to add one.")
                    group.forEachIndexed { index, category ->
                        if (index > 0) CellDivider()
                        ValueRow(
                            category.name,
                            detail =
                                when {
                                    category.deleted -> "Deleted"
                                    category.archivedAt != null -> "Archived"
                                    else -> null
                                },
                            chevron = true,
                            onClick = { editing = category },
                        )
                        SyncRows(
                            category.pending,
                            category.conflict,
                            onKeepMine = { submit { repository.resolveConflict(ownerId, "category", category.id, true) } },
                            onUseCloud = { submit { repository.resolveConflict(ownerId, "category", category.id, false) } },
                        )
                    }
                }
            }
        }
    }
    if (creating) {
        CategoryEditor(null, onDismiss = { creating = false }, onSave = { name, kind ->
            submit { repository.addCategory(ownerId, name, kind) }
        })
    }
    editing?.let { category ->
        CategoryEditor(category, onDismiss = { editing = null }, onSave = { name, _ ->
            submit { repository.updateCategory(category, name, category.archivedAt != null) }
        }, onArchive = {
            submit { repository.updateCategory(category, category.name, category.archivedAt == null) }
            editing = null
        }, onDelete = {
            editing = null
            deleting = category
        })
    }
    deleting?.let { category ->
        ConfirmDeleteDialog(
            "Delete ${category.name}?",
            "Past entries keep this name. Its budgets and recurring items are deleted too.",
            onDismiss = { deleting = null },
            onConfirm = { submit { repository.deletion.category(category) } },
        )
    }
}

@Composable
private fun CategoryEditor(
    existing: Category?,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    onArchive: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var kind by remember(existing?.id) { mutableStateOf(existing?.kind ?: "expense") }
    EditSheet(
        title = if (existing == null) "Add category" else "Edit category",
        saveEnabled = name.trim().length in 1..60,
        onDismiss = onDismiss,
        onDelete = onDelete,
        onSave = {
            onSave(name.trim(), kind)
            onDismiss()
        },
    ) {
        SheetField(name, { name = it }, "Name")
        if (existing == null) {
            InsetGroup { ChoiceField("Type", kind, listOf("expense" to "Expense", "income" to "Income")) { kind = it } }
        }
        if (onArchive != null) {
            InsetGroup {
                ActionCell(if (existing?.archivedAt == null) "Archive category" else "Restore category", onArchive)
            }
        }
    }
}
