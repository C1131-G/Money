package com.cibi.money.data

import java.math.BigDecimal
import java.time.LocalDate

data class CsvMapping(
    val date: Int,
    val description: Int,
    val debit: Int,
    val credit: Int,
    val balance: Int = -1,
    val dateFormat: String = "DMY",
)

data class StatementLine(
    val lineNumber: Int,
    val date: String?,
    val description: String,
    val amountMinor: Long?,
    val balanceMinor: Long?,
    val error: String?,
)

fun csvRecords(csv: String): List<List<String>> {
    val source = csv.removePrefix("\uFEFF")
    val firstLine = source.lineSequence().firstOrNull().orEmpty()
    val delimiter = listOf(',', ';', '\t').maxByOrNull { marker -> firstLine.count { it == marker } } ?: ','
    val records = mutableListOf<List<String>>()
    val cells = mutableListOf<String>()
    val field = StringBuilder()
    var quoted = false
    var index = 0
    while (index < source.length) {
        val char = source[index]
        when {
            char == '"' && quoted && index + 1 < source.length && source[index + 1] == '"' -> {
                field.append('"')
                index++
            }
            char == '"' -> quoted = !quoted
            char == delimiter && !quoted -> {
                cells += field.toString()
                field.clear()
            }
            (char == '\n' || char == '\r') && !quoted -> {
                cells += field.toString()
                field.clear()
                if (cells.any { it.isNotBlank() }) records += cells.toList()
                cells.clear()
                if (char == '\r' && index + 1 < source.length && source[index + 1] == '\n') index++
            }
            else -> field.append(char)
        }
        index++
    }
    require(!quoted) { "CSV has an unfinished quoted field." }
    cells += field.toString()
    if (cells.any { it.isNotBlank() }) records += cells
    return records
}

fun statementDate(
    text: String,
    format: String,
): LocalDate? =
    runCatching {
        val parts = text.trim().split('/', '-', '.')
        require(parts.size == 3)
        when (format) {
            "ISO" -> LocalDate.of(parts[0].toInt(), parts[1].toInt(), parts[2].toInt())
            "MDY" -> LocalDate.of(parts[2].toInt(), parts[0].toInt(), parts[1].toInt())
            else -> LocalDate.of(parts[2].toInt(), parts[1].toInt(), parts[0].toInt())
        }
    }.getOrNull()

private fun csvMoney(text: String): Long? {
    val clean =
        text
            .trim()
            .replace(",", "")
            .replace("₹", "")
            .replace(" ", "")
    if (clean.isBlank()) return 0
    return runCatching {
        val negative = clean.startsWith('(') && clean.endsWith(')')
        val number = if (negative) clean.drop(1).dropLast(1) else clean
        BigDecimal(number).movePointRight(2).longValueExact() * if (negative) -1 else 1
    }.getOrNull()
}

fun statementLines(
    records: List<List<String>>,
    mapping: CsvMapping,
): List<StatementLine> =
    records.drop(1).mapIndexed { index, cells ->
        fun cell(column: Int) = if (column in cells.indices) cells[column].trim() else ""
        val date = statementDate(cell(mapping.date), mapping.dateFormat)
        val debit = csvMoney(cell(mapping.debit))
        val credit = csvMoney(cell(mapping.credit))
        val balance = if (mapping.balance < 0) null else csvMoney(cell(mapping.balance))
        val description = cell(mapping.description)
        val amount = if (debit == null || credit == null) null else credit - debit
        val error =
            when {
                date == null -> "Invalid date"
                date.isAfter(LocalDate.now()) -> "Future date"
                description.isBlank() -> "Missing description"
                description.length > 500 -> "Description too long"
                amount == null || amount == 0L -> "Invalid amount"
                else -> null
            }
        StatementLine(index + 2, date?.toString(), description, amount, balance, error)
    }

fun normalizedDescription(text: String): String =
    text
        .lowercase()
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()
        .replace(Regex(" +"), " ")

fun possibleDuplicate(
    candidate: Operation,
    existing: List<Operation>,
): Boolean =
    existing.any {
        !it.deleted &&
            it.entryDate == candidate.entryDate &&
            it.amountMinor == candidate.amountMinor &&
            it.fromAccountId == candidate.fromAccountId &&
            it.toAccountId == candidate.toAccountId &&
            it.cardId == candidate.cardId &&
            normalizedDescription(it.note) == normalizedDescription(candidate.note)
    }
