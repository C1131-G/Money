@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import com.cibi.money.data.Account
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.Operation
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.holdings
import com.cibi.money.data.invested
import com.cibi.money.data.investmentKind
import com.cibi.money.data.investmentType
import com.cibi.money.data.investmentTypes
import com.cibi.money.data.parseAmountMinor
import com.cibi.money.data.withdrawKinds
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@Composable
fun InvestmentsScreen(
    ownerId: String,
    accounts: List<Account>,
    operations: List<Operation>,
    repository: MoneyRepository,
    submit: (suspend () -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    var adding by remember { mutableStateOf(false) }
    Page("Investments", "What you have put in.", onBack = onBack, onAdd = { adding = true }, addDescription = "Add investment") {
        item { InsetGroup { ValueRow("Total invested", formatAmountMinor(invested(operations))) } }
        investmentTypes.forEach { (type, title) ->
            item {
                SectionHeader(title, trailing = formatAmountMinor(invested(operations, type)))
                InsetGroup {
                    val held = holdings(operations, type)
                    if (held.isEmpty()) NoteRow("Nothing invested yet.")
                    held.forEachIndexed { index, (name, amount) ->
                        if (index > 0) CellDivider()
                        ValueRow(name, formatAmountMinor(amount))
                    }
                }
            }
        }
        item { SectionFooter("Amounts you invested, not market value. Edit or delete single records under Entries.") }
    }
    if (adding) {
        InvestmentEditor(ownerId, accounts, operations, null, onDismiss = { adding = false }, onSave = {
            submit { repository.saveOperation(it) }
        })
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
) {
    var takingOut by remember(existing?.id) { mutableStateOf(existing?.kind in withdrawKinds) }
    var type by remember(existing?.id) { mutableStateOf(existing?.let { investmentType(it.kind) } ?: "equity") }
    var amount by remember(existing?.id) { mutableStateOf(existing?.let { BigDecimal.valueOf(it.amountMinor, 2).toPlainString() } ?: "") }
    var accountId by remember(existing?.id) { mutableStateOf(existing?.fromAccountId ?: existing?.toAccountId ?: "none") }
    var date by remember(existing?.id) { mutableStateOf(existing?.entryDate ?: LocalDate.now().toString()) }
    var name by remember(existing?.id) { mutableStateOf(existing?.note ?: "") }
    val amountMinor = parseAmountMinor(amount)
    val parsedDate = runCatching { LocalDate.parse(date) }.getOrNull()
    val account = accounts.firstOrNull { it.id == accountId }
    val available = invested(operations.filter { it.id != existing?.id }, type)
    val tooMuch = takingOut && amountMinor != null && amountMinor > available
    val valid =
        amountMinor != null &&
            !tooMuch &&
            parsedDate != null &&
            !parsedDate.isAfter(LocalDate.now()) &&
            (account == null || parsedDate.toString() >= account.openedOn) &&
            name.length <= 500
    EditSheet(
        title = if (existing == null) "New investment" else "Edit investment",
        saveEnabled = valid,
        onDismiss = onDismiss,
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
        SheetField(name, { name = it }, "Name, e.g. a company, fund or bond")
        SheetField(amount, { amount = it }, "Amount (₹)", KeyboardType.Decimal)
        InsetGroup {
            ChoiceField("Action", if (takingOut) "out" else "in", listOf("in" to "Invest", "out" to "Take out")) {
                takingOut = it == "out"
            }
            CellDivider()
            ChoiceField("Type", type, investmentTypes) { type = it }
            CellDivider()
            ChoiceField(
                if (takingOut) "Into account" else "From account",
                accountId,
                listOf("none" to "No account") +
                    accounts.filter { it.archivedAt == null || it.id == accountId }.map { it.id to it.name },
            ) { accountId = it }
            CellDivider()
            DateField("Date", date, { date = it })
        }
        if (tooMuch) {
            SectionFooter(
                "Only ${formatAmountMinor(available)} is invested here. Record any profit as income.",
                color = Apple.colors.red,
            )
        } else {
            SectionFooter("Choose No account for money invested before you started tracking. It isn't counted as spending.")
        }
        if (parsedDate == null || parsedDate.isAfter(LocalDate.now())) {
            SectionFooter("Choose a date up to today.", color = Apple.colors.red)
        }
    }
}
