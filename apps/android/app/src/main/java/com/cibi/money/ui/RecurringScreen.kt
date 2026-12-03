@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cibi.money.data.Account
import com.cibi.money.data.Card
import com.cibi.money.data.Category
import com.cibi.money.data.Debt
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.RecurringDecision
import com.cibi.money.data.RecurringTemplate
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.occurrenceId
import com.cibi.money.data.occurrences
import java.time.LocalDate

@Composable
fun RecurringScreen(
    ownerId: String,
    templates: List<RecurringTemplate>,
    decisions: List<RecurringDecision>,
    accounts: List<Account>,
    categories: List<Category>,
    debts: List<Debt>,
    cards: List<Card>,
    repository: MoneyRepository,
    submit: (suspend () -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<RecurringTemplate?>(null) }
    var deleting by remember { mutableStateOf<RecurringTemplate?>(null) }
    var confirming by remember { mutableStateOf<Pair<RecurringTemplate, String>?>(null) }
    val schedules = templates.filter { !it.deleted || it.conflict }
    val today = LocalDate.now()
    val decided = decisions.map { it.id }.toSet()
    val pending =
        templates
            .filter { !it.archived }
            .flatMap { template ->
                occurrences(template, today)
                    .filter { occurrenceId(template.id, it.toString()) !in decided }
                    .map { template to it.toString() }
            }.sortedBy { it.second }
    Page("Recurring bills", "Bills, income and payments that repeat.", onBack = onBack, onAdd = { creating = true }) {
        item { SectionHeader("Needs review", trailing = pending.size.toString()) }
        if (pending.isEmpty()) item { InsetGroup { NoteRow("Nothing due yet.") } }
        items(pending, key = { "${it.first.id}:${it.second}" }) { (template, date) ->
            val overdue = date < today.toString()
            InsetGroup {
                ValueRow(
                    template.name,
                    value = formatAmountMinor(template.amountMinor),
                    detail = (if (overdue) "Overdue · " else "Due ") + readableDate(date),
                    detailColor = if (overdue) Apple.colors.red else Apple.colors.secondaryLabel,
                )
                CellDivider()
                ActionCell("Confirm", { confirming = template to date })
                CellDivider()
                ActionCell("Skip", { submit { repository.phaseFour.decide(template, date, null) } })
            }
            Spacer(Modifier.height(12.dp))
        }
        item { SectionHeader("Schedules") }
        if (schedules.isEmpty()) {
            item { InsetGroup { NoteRow("Add a bill, subscription, income, transfer or payment schedule.") } }
        }
        items(schedules, key = { it.id }) { template ->
            val next =
                occurrences(template, today.plusYears(2))
                    .firstOrNull { it.isAfter(today) && occurrenceId(template.id, it.toString()) !in decided }
            InsetGroup {
                ValueRow(
                    template.name,
                    value = formatAmountMinor(template.amountMinor),
                    detail =
                        "${template.cadence.replaceFirstChar { it.uppercase() }} ${template.kind.replace('_', ' ')} · " +
                            "from ${readableDate(template.startOn)}" +
                            (template.endOn?.let { " to ${readableDate(it)}" } ?: "") +
                            when {
                                template.deleted -> " · Deleted"
                                template.archived -> " · Archived"
                                else -> ""
                            },
                    chevron = true,
                    onClick = { editing = template },
                )
                if (next != null) {
                    CellDivider()
                    ValueRow("Next", readableDate(next.toString()))
                    CellDivider()
                    ActionCell("Skip next", { submit { repository.phaseFour.decide(template, next.toString(), null) } })
                }
                SyncRows(
                    template.pending,
                    template.conflict,
                    onKeepMine = { submit { repository.resolveConflict(ownerId, "recurring_template", template.id, true) } },
                    onUseCloud = { submit { repository.resolveConflict(ownerId, "recurring_template", template.id, false) } },
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        if (decisions.isNotEmpty()) {
            item {
                SectionHeader("Recent decisions")
                InsetGroup {
                    decisions.take(30).forEachIndexed { index, decision ->
                        if (index > 0) CellDivider()
                        ValueRow(
                            templates.firstOrNull { it.id == decision.templateId }?.name ?: "Recurring item",
                            value = decision.status.replaceFirstChar { it.uppercase() },
                            detail = readableDate(decision.scheduledOn),
                        )
                        SyncRows(
                            pending = false,
                            conflict = decision.conflict,
                            onKeepMine = null,
                            onUseCloud = {
                                submit { repository.resolveConflict(ownerId, "recurring_decision", decision.id, false) }
                            },
                            useCloudLabel = "Use cloud decision",
                        )
                    }
                }
            }
        }
        item { SectionFooter("Confirm the real amount and account when each item happens. Skipped items never change balances.") }
    }
    if (creating) {
        RecurringTemplateEditor(ownerId, null, accounts, categories, debts, cards, onDismiss = { creating = false }, onSave = {
            submit { repository.phaseFour.saveTemplate(it) }
            creating = false
        })
    }
    editing?.let { template ->
        RecurringTemplateEditor(ownerId, template, accounts, categories, debts, cards, onDismiss = { editing = null }, onSave = {
            submit { repository.phaseFour.saveTemplate(it) }
            editing = null
        }, onDelete = {
            editing = null
            deleting = template
        })
    }
    deleting?.let { template ->
        ConfirmDeleteDialog(
            "Delete ${template.name}?",
            "It stops coming up. Entries you already confirmed stay.",
            onDismiss = { deleting = null },
            onConfirm = { submit { repository.deletion.template(template) } },
        )
    }
    confirming?.let { (template, date) ->
        RecurringConfirmEditor(
            repository.phaseFour.confirmedOperation(template, date),
            accounts,
            categories,
            onDismiss = { confirming = null },
            onSave = {
                submit { repository.phaseFour.decide(template, date, it) }
                confirming = null
            },
        )
    }
}
