@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.cibi.money.data.Account
import com.cibi.money.data.Card
import com.cibi.money.data.Category
import com.cibi.money.data.CsvMapping
import com.cibi.money.data.ImportChoice
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.Operation
import com.cibi.money.data.csvRecords
import com.cibi.money.data.importFingerprint
import com.cibi.money.data.operationForImport
import com.cibi.money.data.statementLines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
fun StatementImportScreen(
    ownerId: String,
    accounts: List<Account>,
    cards: List<Card>,
    categories: List<Category>,
    operations: List<Operation>,
    repository: MoneyRepository,
    submit: (suspend () -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var records by remember { mutableStateOf<List<List<String>>?>(null) }
    var mapping by remember { mutableStateOf(CsvMapping(0, 1, 2, 3)) }
    var defaultSource by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                scope.launch {
                    try {
                        val csv =
                            withContext(Dispatchers.IO) {
                                context.contentResolver.openInputStream(uri)?.use { input ->
                                    val bytes = ByteArrayOutputStream()
                                    val buffer = ByteArray(8192)
                                    while (true) {
                                        val count = input.read(buffer)
                                        if (count < 0) break
                                        require(bytes.size() + count <= 10_000_000) { "Choose a CSV file under 10 MB." }
                                        bytes.write(buffer, 0, count)
                                    }
                                    bytes.toString(Charsets.UTF_8.name())
                                } ?: throw IllegalStateException("Could not open CSV file.")
                            }
                        val parsed = csvRecords(csv)
                        require(parsed.size > 1) { "CSV needs a header and at least one transaction." }
                        require(parsed.size <= 10_001) { "Review up to 10,000 rows at a time." }
                        val headers = parsed.first().map { it.lowercase().trim() }

                        fun column(
                            vararg names: String,
                            fallback: Int,
                        ) = headers.indexOfFirst { header -> names.any { header.contains(it) } }.takeIf { it >= 0 } ?: fallback
                        mapping =
                            CsvMapping(
                                column("date", fallback = 0),
                                column("description", "narration", "details", fallback = 1),
                                column("debit", "withdrawal", fallback = -1),
                                column("credit", "deposit", fallback = -1),
                                column("balance", fallback = -1),
                            )
                        records = parsed
                        error = null
                    } catch (failure: Exception) {
                        error = failure.message ?: "Could not read CSV."
                    }
                }
            }
        }
    val headers = records?.firstOrNull().orEmpty()
    val lines = remember(records, mapping) { records?.let { statementLines(it, mapping) }.orEmpty() }
    val choices =
        remember(lines, defaultSource) {
            mutableStateMapOf<Int, ImportChoice>().apply {
                lines.forEach { line ->
                    val incoming = (line.amountMinor ?: 0) > 0
                    val isCard = defaultSource?.startsWith("card:") == true
                    val kind =
                        when {
                            isCard && incoming -> "card_refund"
                            isCard -> "card_purchase"
                            incoming -> "income"
                            else -> "expense"
                        }
                    put(
                        line.lineNumber,
                        ImportChoice(kind, defaultSource.orEmpty()),
                    )
                }
            }
        }
    val selectedCount = choices.values.count { it.selected }
    val selectedCandidates =
        lines.mapNotNull { line ->
            choices[line.lineNumber]?.takeIf { it.selected }?.let { choice ->
                operationForImport(ownerId, line, choice)?.let { line.lineNumber to it }
            }
        }
    val existingKeys = remember(operations) { operations.filter { !it.deleted }.map(::importFingerprint).toSet() }
    val selectedKeyCounts = selectedCandidates.groupingBy { importFingerprint(it.second) }.eachCount()
    val blockedDuplicates =
        selectedCandidates.any { (lineNumber, candidate) ->
            val key = importFingerprint(candidate)
            (key in existingKeys || (selectedKeyCounts[key] ?: 0) > 1) && choices[lineNumber]?.overrideDuplicate != true
        }
    Page("Import statement", "From a bank or card CSV.", onBack = onBack) {
        item {
            InsetGroup {
                ActionCell(if (records == null) "Choose CSV" else "Choose another CSV", { launcher.launch(arrayOf("*/*")) })
            }
            SectionFooter("The CSV stays on this phone. Match its columns, check each row, then import the ones you pick.")
            error?.let { SectionFooter(it, color = Apple.colors.red) }
        }
        if (records != null) {
            val columnOptions = headers.mapIndexed { index, header -> index.toString() to "${index + 1}: $header" }
            val optional = listOf("-1" to "None") + columnOptions
            item {
                SectionHeader("Columns")
                InsetGroup {
                    ChoiceField("Date", mapping.date.toString(), columnOptions) { mapping = mapping.copy(date = it.toInt()) }
                    CellDivider()
                    ChoiceField("Description", mapping.description.toString(), columnOptions) {
                        mapping = mapping.copy(description = it.toInt())
                    }
                    CellDivider()
                    ChoiceField("Debit", mapping.debit.toString(), optional) { mapping = mapping.copy(debit = it.toInt()) }
                    CellDivider()
                    ChoiceField("Credit", mapping.credit.toString(), optional) { mapping = mapping.copy(credit = it.toInt()) }
                    CellDivider()
                    ChoiceField("Balance (preview)", mapping.balance.toString(), optional) {
                        mapping = mapping.copy(balance = it.toInt())
                    }
                    CellDivider()
                    ChoiceField(
                        "Date format",
                        mapping.dateFormat,
                        listOf("DMY" to "Day / month / year", "MDY" to "Month / day / year", "ISO" to "Year / month / day"),
                    ) { mapping = mapping.copy(dateFormat = it) }
                    CellDivider()
                    val sources =
                        accounts.filter { it.archivedAt == null }.map { "account:${it.id}" to it.name } +
                            cards.filter { !it.deleted }.map { "card:${it.id}" to "Card: ${it.name}" }
                    ChoiceField("Default account", defaultSource, sources) { defaultSource = it }
                }
                SectionFooter(
                    "Preview: ${lines.take(3).joinToString(" | ") { "${it.date ?: "?"} ${it.description} ${it.amountMinor ?: "?"}" }}",
                )
                SectionHeader("Rows")
            }
            items(lines, key = { it.lineNumber }) { line ->
                val candidate = choices[line.lineNumber]?.let { operationForImport(ownerId, line, it) }
                val key = candidate?.let(::importFingerprint)
                val duplicate =
                    key != null &&
                        (key in existingKeys || (selectedKeyCounts[key] ?: 0) > if (choices[line.lineNumber]?.selected == true) 1 else 0)
                ImportReviewRow(
                    ownerId,
                    line,
                    requireNotNull(
                        choices[line.lineNumber],
                    ),
                    accounts,
                    cards,
                    categories,
                    duplicate,
                    onChange = {
                        choices[line.lineNumber] =
                            it
                    },
                )
            }
            item {
                PrimaryButton(onClick = {
                    val selected =
                        lines.mapNotNull { line ->
                            val choice = choices[line.lineNumber] ?: return@mapNotNull null
                            if (!choice.selected) {
                                null
                            } else {
                                operationForImport(
                                    ownerId,
                                    line,
                                    choice,
                                )?.let { it to choice.overrideDuplicate }
                            }
                        }
                    submit {
                        repository.importOperations(selected)
                        records = null
                    }
                }, enabled = selectedCount > 0 && !blockedDuplicates, modifier = Modifier.fillMaxWidth()) {
                    Text("Import $selectedCount selected rows")
                }
            }
        }
    }
}
