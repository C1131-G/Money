@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cibi.money.data.Account
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.Operation
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.holdings
import com.cibi.money.data.invested
import com.cibi.money.data.investmentKind
import com.cibi.money.data.investmentKinds
import com.cibi.money.data.investmentType
import com.cibi.money.data.investmentTypes
import com.cibi.money.data.parseAmountMinor
import com.cibi.money.data.withdrawKinds
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

private const val NO_ACCOUNT = "none"
private const val SHOWN_HISTORY = 20

/** How the investment sheet opens, so adding to a holding needs only the amount. */
data class InvestStart(
    val takingOut: Boolean = false,
    val type: String? = null,
    val name: String = "",
)

@Composable
fun InvestmentsScreen(
    ownerId: String,
    accounts: List<Account>,
    operations: List<Operation>,
    repository: MoneyRepository,
    submit: (suspend () -> Unit) -> Unit,
) {
    var adding by remember { mutableStateOf<InvestStart?>(null) }
    var editing by remember { mutableStateOf<Operation?>(null) }
    var deleting by remember { mutableStateOf<Operation?>(null) }
    val history =
        operations
            .filter { !it.deleted && it.kind in investmentKinds }
            .sortedWith(compareByDescending<Operation> { it.entryDate }.thenByDescending { it.createdAt })
    Page("Invest", "What you have put in.") {
        item {
            InsetGroup { ValueRow("Total invested", formatAmountMinor(invested(operations))) }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(onClick = { adding = InvestStart() }, modifier = Modifier.weight(1f)) { Text("Invest") }
                TintedButton(
                    onClick = { adding = InvestStart(takingOut = true) },
                    modifier = Modifier.weight(1f).height(52.dp),
                    enabled = invested(operations) > 0,
                ) { Text("Take out") }
            }
        }
        investmentTypes.forEach { (type, title) ->
            val held = holdings(operations, type)
            if (held.isNotEmpty()) {
                item {
                    SectionHeader(title, trailing = formatAmountMinor(invested(operations, type)))
                    InsetGroup {
                        held.forEachIndexed { index, (name, amount) ->
                            if (index > 0) CellDivider()
                            ValueRow(name, formatAmountMinor(amount), chevron = true, onClick = {
                                adding = InvestStart(type = type, name = name.takeIf { it != "Unnamed" }.orEmpty())
                            })
                        }
                    }
                }
            }
        }
        if (history.isNotEmpty()) {
            item {
                SectionHeader("History")
                InsetGroup {
                    history.take(SHOWN_HISTORY).forEachIndexed { index, entry ->
                        if (index > 0) CellDivider()
                        ValueRow(
                            entry.note.ifBlank { entryTitle(entry.kind) },
                            value = formatAmountMinor(entry.amountMinor),
                            detail = "${entryTitle(entry.kind)} · ${readableDate(entry.entryDate)}",
                            chevron = true,
                            onClick = { editing = entry },
                        )
                    }
                }
                if (history.size > SHOWN_HISTORY) SectionFooter("Older records are under Entries, Investments.")
            }
        }
        item { SectionFooter("Amounts you invested, not market value. Tap a holding to add to it.") }
    }
    adding?.let { start ->
        InvestmentEditor(ownerId, accounts, operations, null, onDismiss = { adding = null }, onSave = {
            submit { repository.saveOperation(it) }
        }, start = start)
    }
    editing?.let { entry ->
        InvestmentEditor(ownerId, accounts, operations, entry, onDismiss = { editing = null }, onSave = {
            submit { repository.saveOperation(it) }
        }, onDelete = {
            editing = null
            deleting = entry
        })
    }
    deleting?.let { entry ->
        ConfirmDeleteDialog(
            "Delete entry?",
            "This removes it from your invested total and account balances.",
            onDismiss = { deleting = null },
            onConfirm = { submit { repository.deleteOperation(entry) } },
        )
    }
}

@Composable
fun InvestmentEditor(
    ownerId: String,
    accounts: List<Account>,
    operations: List<Operation>,
    existing: Operation?,
    onDismiss: () -> Unit,
    onSave: (Operation) -> Unit,
    start: InvestStart = InvestStart(),
    onDelete: (() -> Unit)? = null,
    extra: @Composable () -> Unit = {},
) {
    val latest = operations.filter { !it.deleted && it.kind in investmentKinds }.maxByOrNull { it.createdAt }
    var takingOut by remember(existing?.id) { mutableStateOf(existing?.let { it.kind in withdrawKinds } ?: start.takingOut) }
    var type by remember(existing?.id) {
        val remembered = latest?.let { investmentType(it.kind) }
        mutableStateOf(existing?.let { investmentType(it.kind) } ?: start.type ?: remembered ?: "equity")
    }
    var amount by remember(existing?.id) { mutableStateOf(existing?.let { amountInput(it.amountMinor) } ?: "") }
    var picked by remember(existing?.id) { mutableStateOf(existing?.let { it.fromAccountId ?: it.toAccountId ?: NO_ACCOUNT }) }
    var date by remember(existing?.id) { mutableStateOf(existing?.entryDate ?: LocalDate.now().toString()) }
    var name by remember(existing?.id) { mutableStateOf(existing?.note ?: start.name) }

    val own = accountPicks(accounts, setOfNotNull(existing?.fromAccountId, existing?.toAccountId))
    val last = latest?.let { it.fromAccountId ?: it.toAccountId ?: NO_ACCOUNT }
    val accountId =
        picked ?: last?.takeIf { value -> value == NO_ACCOUNT || own.any { it.value == value } }
            ?: own.firstOrNull()?.value ?: NO_ACCOUNT
    val account = accounts.firstOrNull { it.id == accountId }
    val amountMinor = parseAmountMinor(amount.removeSuffix("."))
    val parsedDate = runCatching { LocalDate.parse(date) }.getOrNull()
    val available = invested(operations.filter { it.id != existing?.id }, type)
    val tooMuch = takingOut && amountMinor != null && amountMinor > available
    val tooEarly = account != null && date < account.openedOn
    val valid =
        amountMinor != null &&
            !tooMuch &&
            !tooEarly &&
            parsedDate != null &&
            !parsedDate.isAfter(LocalDate.now()) &&
            name.length <= 500
    // Names already used for this type, to pick instead of typing again.
    val names = holdings(operations, type).map { it.first }.filter { it != "Unnamed" }

    EditSheet(
        title = if (existing == null) "Investment" else "Edit investment",
        saveEnabled = valid,
        saveLabel =
            when {
                amountMinor == null -> "Enter an amount"
                tooMuch -> "Only ${formatAmountMinor(available)} is invested here"
                else -> "${if (takingOut) "Take out" else "Invest"} · ${formatAmountMinor(amountMinor)}"
            },
        onDismiss = onDismiss,
        onDelete = onDelete,
        onSave = {
            onSave(
                Operation(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    ownerId = ownerId,
                    kind = investmentKind(type, takingOut),
                    amountMinor = requireNotNull(amountMinor),
                    fromAccountId = if (takingOut) null else account?.id,
                    toAccountId = if (takingOut) account?.id else null,
                    categoryId = null,
                    paymentMethod = null,
                    note = name.trim(),
                    entryDate = date,
                    createdAt = existing?.createdAt ?: Instant.now().toString(),
                    revision = existing?.revision ?: 1,
                ),
            )
            onDismiss()
        },
    ) {
        SegmentedControl(listOf("Invest", "Take out"), if (takingOut) 1 else 0, { takingOut = it == 1 })
        AmountField(amount, { amount = it }, autoFocus = existing == null)
        InsetGroup {
            PickRow("Type", investmentTypes.map { Pick(it.first, it.second) }, type) { type = it }
            CellDivider()
            if (names.isNotEmpty()) {
                PickRow("Your holdings", names.map { Pick(it, it) }, name) { name = it }
                CellDivider()
            }
            PickRow(
                if (takingOut) "Into" else "From",
                own + Pick(NO_ACCOUNT, "No account", "Older money"),
                accountId,
            ) { picked = it }
            CellDivider()
            DateField("Date", date, { date = it }, upToToday = true)
        }
        SheetField(name, { name = it }, "Name, e.g. a company, fund or bond")
        if (tooMuch) SectionFooter("Record any profit as income.", color = Apple.colors.red)
        if (tooEarly) {
            SectionFooter("${account?.name} starts on ${readableDate(account?.openedOn.orEmpty())}.", color = Apple.colors.red)
        }
        extra()
    }
}
