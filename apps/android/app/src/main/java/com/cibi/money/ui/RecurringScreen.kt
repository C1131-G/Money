@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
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
) {
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<RecurringTemplate?>(null) }
    var confirming by remember { mutableStateOf<Pair<RecurringTemplate, String>?>(null) }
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
    LazyColumn(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Recurring bills", style = MaterialTheme.typography.headlineMedium)
                TintedButton(onClick = { creating = true }) { Text("Add") }
            }
            Text(
                "Confirm the real amount and account when each item happens. Skipped items never affect balances.",
                color = Apple.colors.secondaryLabel,
            )
        }
        item { Text("Needs review (${pending.size})", style = MaterialTheme.typography.titleMedium) }
        if (pending.isEmpty()) item { Text("Nothing due yet.") }
        items(pending, key = { "${it.first.id}:${it.second}" }) { (template, date) ->
            Column {
                Text("${template.name} · $date · ${formatAmountMinor(template.amountMinor)}")
                if (date < today.toString()) Text("Overdue", color = Apple.colors.red)
                Row {
                    TextButton(onClick = { confirming = template to date }) { Text("Confirm") }
                    TextButton(onClick = { submit { repository.phaseFour.decide(template, date, null) } }) { Text("Skip") }
                }
                HorizontalDivider()
            }
        }
        item { Text("Templates", style = MaterialTheme.typography.titleMedium) }
        if (templates.isEmpty()) item { Text("Add a bill, subscription, income, transfer, or payment schedule.") }
        items(templates, key = { it.id }) { template ->
            Column {
                val next =
                    occurrences(template, today.plusYears(2))
                        .firstOrNull { it.isAfter(today) && occurrenceId(template.id, it.toString()) !in decided }
                Text(template.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${template.cadence.replaceFirstChar { it.uppercase() }} · ${template.kind.replace(
                        '_',
                        ' ',
                    )} · ${formatAmountMinor(template.amountMinor)}",
                )
                Text(
                    "Starts ${template.startOn}${template.endOn?.let {
                        " · Ends $it"
                    } ?: ""}${if (template.archived) " · Archived" else ""}",
                    color = Apple.colors.secondaryLabel,
                )
                if (template.pending) Text(if (template.conflict) "Sync conflict" else "Pending sync", color = Apple.colors.secondaryLabel)
                if (next != null) {
                    Text("Next expected $next", color = Apple.colors.secondaryLabel)
                    TextButton(onClick = { submit { repository.phaseFour.decide(template, next.toString(), null) } }) { Text("Skip next") }
                }
                TextButton(onClick = { editing = template }) { Text("Edit or set end date") }
                if (template.conflict) {
                    Row {
                        TextButton(
                            onClick = { submit { repository.resolveConflict(ownerId, "recurring_template", template.id, true) } },
                        ) { Text("Keep mine") }
                        TextButton(
                            onClick = { submit { repository.resolveConflict(ownerId, "recurring_template", template.id, false) } },
                        ) { Text("Use cloud") }
                    }
                }
                HorizontalDivider()
            }
        }
        item { Text("Recent decisions", style = MaterialTheme.typography.titleMedium) }
        items(decisions.take(30), key = { it.id }) { decision ->
            Column {
                Text(
                    "${templates
                        .firstOrNull {
                            it.id == decision.templateId
                        }?.name ?: "Recurring item"} · ${decision.scheduledOn} · ${decision.status}",
                )
                if (decision.conflict) {
                    Row {
                        TextButton(
                            onClick = { submit { repository.resolveConflict(ownerId, "recurring_decision", decision.id, false) } },
                        ) { Text("Use cloud decision") }
                    }
                }
            }
        }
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
        })
    }
    confirming?.let { (template, date) ->
        RecurringConfirmEditor(repository.phaseFour.confirmedOperation(template, date), accounts, categories, onDismiss = {
            confirming =
                null
        }, onSave = {
            submit { repository.phaseFour.decide(template, date, it) }
            confirming = null
        })
    }
}
