@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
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
    LazyColumn(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Import statement", style = MaterialTheme.typography.headlineMedium)
            Text(
                "The CSV stays on this phone. Map columns, classify rows, review duplicates, then save selected entries.",
                color = Apple.colors.secondaryLabel,
            )
            TintedButton(onClick = { launcher.launch(arrayOf("*/*")) }) {
                Text(
                    if (records ==
                        null
                    ) {
                        "Choose CSV"
                    } else {
                        "Choose another CSV"
                    },
                )
            }
            error?.let { Text(it, color = Apple.colors.red) }
        }
        if (records != null) {
            val columnOptions = headers.mapIndexed { index, header -> index.toString() to "${index + 1}: $header" }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Column mapping", style = MaterialTheme.typography.titleMedium)
                    ChoiceField("Date", mapping.date.toString(), columnOptions) { mapping = mapping.copy(date = it.toInt()) }
                    ChoiceField("Description", mapping.description.toString(), columnOptions) {
                        mapping =
                            mapping.copy(description = it.toInt())
                    }
                    ChoiceField("Debit", mapping.debit.toString(), listOf("-1" to "None") + columnOptions) {
                        mapping =
                            mapping.copy(debit = it.toInt())
                    }
                    ChoiceField("Credit", mapping.credit.toString(), listOf("-1" to "None") + columnOptions) {
                        mapping =
                            mapping.copy(credit = it.toInt())
                    }
                    ChoiceField("Balance (preview only)", mapping.balance.toString(), listOf("-1" to "None") + columnOptions) {
                        mapping =
                            mapping.copy(balance = it.toInt())
                    }
                    ChoiceField(
                        "Date format",
                        mapping.dateFormat,
                        listOf(
                            "DMY" to "Day / month / year",
                            "MDY" to "Month / day / year",
                            "ISO" to "Year / month / day",
                        ),
                    ) { mapping = mapping.copy(dateFormat = it) }
                    val sources =
                        accounts.filter { it.archivedAt == null }.map { "account:${it.id}" to it.name } +
                            cards.filter { !it.deleted }.map { "card:${it.id}" to "Card: ${it.name}" }
                    ChoiceField("File default account or card", defaultSource, sources) { defaultSource = it }
                    Text(
                        "Preview: ${lines.take(3).joinToString(" | ") { "${it.date ?: "?"} ${it.description} ${it.amountMinor ?: "?"}" }}",
                        color = Apple.colors.secondaryLabel,
                    )
                }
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
                TintedButton(onClick = {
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
                }, enabled = selectedCount > 0 && !blockedDuplicates) { Text("Import $selectedCount selected rows") }
            }
        }
    }
}
