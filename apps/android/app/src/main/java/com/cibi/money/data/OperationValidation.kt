package com.cibi.money.data

import java.time.LocalDate

private val accountIn =
    setOf("income", "refund", "adjustment_in", "transfer", "borrow", "debt_collection", "debt_interest_received", "card_cash")
private val accountOut = setOf("expense", "adjustment_out", "transfer", "lend", "debt_payment", "card_payment")
private val expenseKinds = setOf("expense", "refund", "card_purchase", "card_refund", "card_interest", "debt_interest_charge")
private val incomeKinds = setOf("income", "debt_interest_received")
private val lentDebtKinds = setOf("lend", "debt_collection", "debt_interest_received", "debt_writeoff")
private val debtKinds = lentDebtKinds + setOf("borrow", "debt_payment", "debt_interest_charge")
private val repaymentKinds = setOf("debt_payment", "debt_collection")
private val cardKinds = setOf("card_purchase", "card_refund", "card_payment", "card_interest", "card_cash")

/** Money can be lent, or paid back, with a card in place of an account. */
private fun Operation.isPaidByCard() = (kind == "lend" || kind == "debt_payment") && cardId != null && fromAccountId == null

suspend fun validateOperation(
    operation: Operation,
    dao: MoneyDao,
) {
    require(operation.kind in accountIn + accountOut + expenseKinds + cardKinds + debtKinds + investmentKinds)
    require(operation.amountMinor > 0 && operation.note.length <= 500)
    val date = LocalDate.parse(operation.entryDate)
    require(!date.isAfter(LocalDate.now()))
    // A repayment may be only recorded, such as cash someone else handed over. It then moves no
    // account and may be older than the record of the debt.
    val onlyRecorded = operation.kind in repaymentKinds && operation.fromAccountId == null && operation.toAccountId == null
    // Investments may name an account or not, but only on their own side.
    require(
        onlyRecorded ||
            operation.isPaidByCard() ||
            operation.kind in investKinds ||
            (operation.fromAccountId != null) == (operation.kind in accountOut),
    )
    require(onlyRecorded || operation.kind in withdrawKinds || (operation.toAccountId != null) == (operation.kind in accountIn))
    require(operation.fromAccountId == null || operation.fromAccountId != operation.toAccountId)
    require((operation.categoryId != null) == (operation.kind in expenseKinds + incomeKinds))
    require((operation.debtId != null) == (operation.kind in debtKinds))
    require((operation.cardId != null) == (operation.kind in cardKinds) || operation.isPaidByCard())
    require(operation.emiMonths == 0 || (operation.kind == "card_purchase" && operation.emiMonths in 2..MAX_EMI_MONTHS))
    for (id in listOfNotNull(operation.fromAccountId, operation.toAccountId)) {
        val account = requireNotNull(dao.account(id, operation.ownerId))
        require(account.openedOn <= operation.entryDate)
    }
    operation.categoryId?.let { id ->
        val category = requireNotNull(dao.category(id, operation.ownerId))
        require(category.kind == if (operation.kind in incomeKinds) "income" else "expense")
    }
    operation.debtId?.let { id ->
        val debt = requireNotNull(dao.debt(id, operation.ownerId))
        require(!debt.deleted)
        require(onlyRecorded || debt.openedOn <= operation.entryDate)
        require(
            if (operation.kind in lentDebtKinds) debt.kind == "lent" else debt.kind in setOf("borrowed", "loan"),
        )
    }
    operation.cardId?.let { id ->
        val card = requireNotNull(dao.card(id, operation.ownerId))
        require(!card.deleted)
        require(card.openedOn <= operation.entryDate)
    }
}
