# Cmon

Native Android money tracker built with Kotlin, Jetpack Compose, Supabase, and the same sign-in design as the Task app. It has a separate Android application ID (`com.cibi.money`) and its own money tables. The Task app's tables are untouched.

## Build

Requires Node.js, pnpm 12.9.1, JDK 17, and Android SDK Platform 36. Open `apps/android` in Android Studio or run:

```sh
pnpm install
pnpm check
```

Set `MONEY_SUPABASE_URL` and `MONEY_SUPABASE_PUBLISHABLE_KEY` to the **same** project URL and publishable key as the Task app. These are build-time variables. Use a publishable key, never a service-role key. The same existing Supabase email and password signs in to both apps.

Apply the SQL migrations in `supabase/migrations` to the linked project. The phase 1 migration adds user-scoped accounts, categories, operations, command IDs, and operation history. Row level security restricts each record to its owner; writes run through the authenticated `money_apply_change` function, which checks revisions and prevents duplicate retries. Amounts are stored as integer minor units in INR.

The Task SQL files in `supabase/migrations` are the shared project's existing migration history. They are included so the Supabase CLI can compare this repository with that project; they were already applied and were not run again during Cmon setup.

## Adding and settling

Home shows your balance, the next month with unpaid dues, and what is left after subtracting that month's card bills, EMIs and other dues. It also shows the next card bill separately. Paid items and later installments are not subtracted; overdue payments count in the current month. Tap that total to see every EMI by itself with its own **Pay** button, with card bills and dated loans due by the end of next month. Cards are under **More → Credit cards**, where each EMI and the rest of each bill also has its own **Pay** button; the **+** button adds anything. The add sheet opens on the number pad with the account and category used last time already chosen. Choosing a credit card under **Paid with** records a card purchase; choosing one as the transfer target pays it. The bottom tabs are Home, Budget, Entries (spending, lending and borrowing, with investments kept apart), Lending, Invest, and More. On Lending, **Got money back** or **Pay back** opens with the full amount filled in. Money marked Default stays in the amount to get back and in net worth, and is settled the same way if it arrives. Money can be lent with a credit card under **From** and received back into any account; each person shows which accounts and cards were used, and lending by card needs `supabase/migrations/20261215000000_money_lend_by_card.sql`. Money you owe can also be paid back with a credit card under **Paid from**; it is added to what the card owes and isn't counted as spending, and needs `supabase/migrations/20261213000000_money_loan_by_card.sql`. The **To pay** total on Lending includes what is owed on cards. New cards default to bill day 25 and repay day 5. Enter a card limit to see what is still available: purchases and EMIs (in full) use it, and payments and refunds give it back. The limit needs `supabase/migrations/20261212000000_money_card_limit.sql`. **Budget** beside Home shows the budget, spent and balance, then what is left in each category, with **Share as image**, and adding an expense shows what it leaves in that category before you save. Budgets run from the 11th to the 10th of the next month; change the day under **Budget → Starts on** (kept on this phone). To move money from a card into your bank, choose the card under **From** on **Transfer**, or tap **Take cash to bank** on the card; it is owed on the card's bill and is neither income nor spending, and needs `supabase/migrations/20261214000000_money_card_cash.sql`. A card purchase can be paid as an EMI by choosing the months under **Pay as**: the whole amount is owed at once, and each monthly bill carries one part. Add bank interest from the card under **Refund or interest**. EMI needs `supabase/migrations/20261211000000_money_card_emi.sql`.

## Phase 1 tracking

Add bank, cash, and stored-balance wallet accounts with their actual balance today. Record categorized income, expenses, refunds, transfers, and balance adjustments. Every entry has an account and date; payment method and note are optional. Search and filter entries, edit or delete mistakes, rename or archive categories, and reconcile an account against its real balance.

The app writes changes to Room first and queues network-constrained WorkManager sync. Pending changes remain visible offline. When an edit clashes with a change already in the cloud, the cloud version replaces it without asking. A new record the cloud rejects stays on the phone with **Keep mine** and **Use cloud**. Sign-out waits for pending changes. You can enable device authentication, which Cmon asks for once every 72 hours.

Existing `money_entries` stay visible as read-only historical entries. They do not change the opening balances entered during phase 1 setup. Phase 1 also supports monthly expense category budgets with spent and remaining totals. Spending in categories with no budget is listed under them as unplanned expenses on the Budget page and in the shared image.

## Phase 2 debts and credit cards

Track money borrowed from someone, money lent to someone, and loans to repay. Each has a person or lender, an opening amount already outstanding, and an optional due date. Record new borrowing or lending through a selected account, partial repayments, and actual interest charges or receipts. Repayments cover charged interest before principal. Opening amounts do not move cash. If money you lent is not coming back, **Not coming back** writes it off with an optional note: it leaves the amount owed to you, counts as spending (a loss) on that date, and moves no cash. Delete that entry to undo it. This needs `supabase/migrations/20261206000000_money_debt_writeoff.sql`.

Track each credit card with its opening amount owed, monthly statement day, and payment due day. Card purchases and interest count as expenses on their entry dates and can use expense categories and budgets. Card refunds reduce spending and the amount owed. Debt entered as already owed counts as spending when you pay it off; later payments are for purchases already counted. Money you lend and repayments of money you borrowed also count as spending. Paying a card reduces the chosen bank, cash, or wallet balance and the card balance without counting a purchase twice. Cmon shows the current amount owed, billed amount, current cycle spending, and in-app due status. These records use the same offline queue, sync conflict choices, and edit or delete correction flow as Phase 1.

## Phase 3 reports, receipts, and due reminders

Reports show income, spending, category budgets, and month-end account, debt, and card balances for a calendar month. Tap a line to inspect its transactions; export that month's transactions as CSV. Reports recalculate when entries are corrected. The current month includes entries through today.

Attach up to three photo or PDF receipts to a transaction, each up to 10 MB. Cmon copies a selected file into private app storage immediately so it stays available offline, queues upload to the private `cmon-receipts` Supabase Storage bucket, and shows upload status. A receipt opened on another phone is cached locally for later offline use. Removing a receipt leaves its transaction; deleting a transaction queues removal of its receipts. The `money_receipts` table and Storage policies are user scoped and do not modify Task or Reminder data.

Due reminders for unpaid debts and billed cards default to three days before and on the due date. In Settings, choose off, one, three, or seven days before the due date. Android 13+ asks for notification permission. Each due event is sent once; overdue balances remain visible in the app. WorkManager runs reminder checks daily, so Android may delay a notification under battery restrictions.

## Phase 4 recurring items, statement imports, and savings goals

Create recurring income, expenses and bills, transfers, card purchases and payments, and debt repayments or collections. Choose a daily, weekly, monthly, or yearly schedule with an optional end date. Monthly items on the 29th, 30th, or 31st fall on the last day of shorter months without changing the original day. Each due occurrence stays in the app until you confirm the actual amount, account, and date or skip it. Confirmation creates one real transaction; reminders use the existing due reminder setting. Decisions and transactions sync through the offline queue.

Import a bank or card CSV from Android's file picker. Cmon reads the file locally and does not upload it. Map date, description, debit, credit, and optional balance columns, choose the date order, preview rows, then classify each row as income, expense, refund, card purchase or refund, or transfer. The file has a default account or card, which each row can override. Correct malformed row details, review possible duplicates, explicitly override any duplicate you still want, and save selected rows together. A selected group either enters the local ledger together or is rejected together.

Savings goals have a target amount, optional target date, progress status, and dated history. Set money aside from multiple accounts or release part of an earmark. Earmarks do not move cash or change account balances. Cmon limits new earmarks to each account's unearmarked balance and warns if later spending makes an account over-allocated. Archived goals keep their history and can still release earmarks. Goal notifications are not part of Phase 4.

The Phase 4 backend uses new `money_recurring_*` and `money_savings_*` tables and an authenticated Cmon function. It does not alter Task or Reminder tables or their data.

## Your data: export, import, and delete

Settings can export this phone's records, unsynced changes included, as a JSON file. **Import data** adds the records in such a file that the account does not have yet and leaves existing ones unchanged. It needs a connection. Receipt files are in neither.

**Delete all Cmon data** removes the signed-in user's `money_*` rows and receipt files, then clears this phone. Other phones clear their copy, unsynced changes included, the next time they sync; app versions older than this feature do not. The sign-in account and Task data stay. It needs `supabase/migrations/20261205000000_money_delete_my_data.sql` applied to the project; until then the app says delete is not set up.

## CI and release

GitHub Actions runs formatting, Android Lint, unit tests, a debug build, and an emulator storage test on pushes and pull requests. On `main`, it also builds a signed APK and publishes the versioned APK to a GitHub release. Configure repository variables `MONEY_SUPABASE_URL` and `MONEY_SUPABASE_PUBLISHABLE_KEY`, and secrets `MONEY_RELEASE_KEYSTORE_BASE64`, `MONEY_RELEASE_STORE_PASSWORD`, `MONEY_RELEASE_KEY_ALIAS`, and `MONEY_RELEASE_KEY_PASSWORD`. Never commit signing material.

The release key is stored locally at `D:\CIBI\Personal\Cmon-release-key.jks`, with its password protected for the current Windows account at `D:\CIBI\Personal\Cmon-release-password.dpapi`. Back up both securely; losing the key prevents updates signed with the same app identity.

