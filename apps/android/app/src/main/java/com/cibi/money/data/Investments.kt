package com.cibi.money.data

/** The three kinds of investment, tracked separately. */
val investmentTypes = listOf("equity" to "Equity", "mutual_fund" to "Mutual funds", "bond" to "Bonds")

private const val INVEST = "invest_"
private const val WITHDRAW = "withdraw_"

val investKinds = investmentTypes.map { INVEST + it.first }.toSet()
val withdrawKinds = investmentTypes.map { WITHDRAW + it.first }.toSet()
val investmentKinds = investKinds + withdrawKinds

fun investmentKind(
    type: String,
    takingOut: Boolean,
) = (if (takingOut) WITHDRAW else INVEST) + type

fun investmentType(kind: String) = kind.removePrefix(INVEST).removePrefix(WITHDRAW)

/** What an investment entry is called in lists and reports. */
fun investmentTitle(kind: String): String {
    val type = investmentTypes.first { it.first == investmentType(kind) }.second
    return if (kind in withdrawKinds) "$type taken out" else "$type invested"
}

/** Money still invested: what went in minus what came out. Market value is not tracked. */
fun invested(
    operations: List<Operation>,
    type: String? = null,
): Long =
    operations
        .filter { !it.deleted && it.kind in investmentKinds && (type == null || investmentType(it.kind) == type) }
        .sumOf { if (it.kind in withdrawKinds) -it.amountMinor else it.amountMinor }

/** The invested amount per name within one type. Names that differ only in case are one holding. */
fun holdings(
    operations: List<Operation>,
    type: String,
): List<Pair<String, Long>> =
    operations
        .filter { !it.deleted && it.kind in investmentKinds && investmentType(it.kind) == type }
        .groupBy { it.note.trim().lowercase() }
        .map { (_, entries) ->
            entries
                .first()
                .note
                .trim()
                .ifBlank { "Unnamed" } to invested(entries)
        }.filter { it.second != 0L }
        .sortedByDescending { it.second }
