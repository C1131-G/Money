@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.cibi.money.BuildConfig
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.exportJson
import com.cibi.money.data.importJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.LocalDate

/** The same grouped settings page as the Task app: data, security, reminders, updates, account. */
@Composable
fun SettingsScreen(
    ownerId: String,
    repository: MoneyRepository,
    busy: Boolean,
    lockEnabled: Boolean,
    onSignOut: () -> Unit,
    onLockChanged: (Boolean) -> Unit,
    onMessage: (String?) -> Unit,
) {
    Page("Settings", "Your space, your records.") {
        item { DataSection(ownerId, repository, busy, onMessage) }
        item {
            SectionHeader("Security")
            InsetGroup { ToggleRow("App lock", lockEnabled, onChange = onLockChanged) }
            SectionFooter("Cmon asks for your phone lock after five minutes away.")
        }
        item { ReminderSection(ownerId, repository) }
        item { AppUpdateSection() }
        item { AccountSection(ownerId, repository, busy, onSignOut, onMessage) }
    }
}

@Composable
private fun DataSection(
    ownerId: String,
    repository: MoneyRepository,
    busy: Boolean,
    onMessage: (String?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val export =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) {
                scope.launch {
                    try {
                        val json = repository.exportJson(ownerId)
                        withContext(Dispatchers.IO) {
                            val stream = requireNotNull(context.contentResolver.openOutputStream(uri))
                            stream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                        }
                        onMessage("Your data was exported.")
                    } catch (_: Exception) {
                        onMessage("Couldn't export your data. Try another folder.")
                    }
                }
            }
        }
    var importing by remember { mutableStateOf(false) }
    val import =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                scope.launch {
                    importing = true
                    onMessage("Importing…")
                    try {
                        val text = withContext(Dispatchers.IO) { readExport(context, uri) }
                        val added = repository.importJson(ownerId, text)
                        onMessage(
                            if (added == 0) {
                                "Nothing new to import. Everything in that file is already here."
                            } else {
                                "Added $added records. They upload while you're connected."
                            },
                        )
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: IllegalArgumentException) {
                        onMessage(error.message)
                    } catch (error: IllegalStateException) {
                        onMessage(error.message)
                    } catch (_: Exception) {
                        // Server errors carry request details, so show our own words for them.
                        onMessage("Couldn't import. Check your connection and try again.")
                    } finally {
                        importing = false
                    }
                }
            }
        }
    SectionHeader("Your data")
    InsetGroup {
        NoteRow("Your entries, accounts and plans sync to your account automatically.")
        CellDivider()
        ActionCell("Sync now", {
            repository.scheduleSync(androidx.work.ExistingWorkPolicy.KEEP)
            onMessage("Sync requested. Changes upload when you're connected.")
        }, enabled = !busy)
        CellDivider()
        ActionCell("Export all data", { export.launch("cmon-data-${LocalDate.now()}.json") }, enabled = !busy)
        CellDivider()
        ActionCell("Import data", { import.launch(arrayOf("application/json", "*/*")) }, enabled = !busy && !importing)
        CellDivider()
        ValueRow("Cloud", cloudProject())
    }
    SectionFooter(
        "Export saves everything on this phone, including unsynced changes, as a private JSON file. " +
            "Import adds a file's records that this account doesn't have, and leaves what's here as it is. " +
            "Receipt files aren't included in either.",
    )
}

private fun readExport(
    context: Context,
    uri: Uri,
): String {
    val limit = 20_000_000
    val bytes = ByteArrayOutputStream()
    requireNotNull(context.contentResolver.openInputStream(uri)) { "Couldn't open that file." }.use { input ->
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(bytes.size() + count <= limit) { "Choose an export under 20 MB." }
            bytes.write(buffer, 0, count)
        }
    }
    return bytes.toString(Charsets.UTF_8.name())
}

@Composable
private fun AccountSection(
    ownerId: String,
    repository: MoneyRepository,
    busy: Boolean,
    onSignOut: () -> Unit,
    onMessage: (String?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var confirming by remember { mutableStateOf(false) }
    var confirmation by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    SectionHeader("Account")
    InsetGroup {
        ActionCell("Sign out", onSignOut, enabled = !busy && !deleting)
        CellDivider()
        ActionCell("Delete all Cmon data", { confirming = true }, enabled = !busy && !deleting, destructive = true)
    }
    SectionFooter(
        "Sign out waits until your changes have synced. Delete removes your money records and receipts from this " +
            "phone and Supabase, including changes still waiting on your other phones. Your sign-in stays.",
    )
    if (!confirming) return
    val close = {
        confirming = false
        confirmation = ""
    }
    val canDelete = confirmation == "DELETE"
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Delete all Cmon data?", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "This removes your accounts, entries, plans and receipts for good. " +
                        "Export first if you want a copy. Type DELETE to confirm.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                SheetField(confirmation, { confirmation = it }, "Type DELETE")
            }
        },
        confirmButton = {
            TextButton(enabled = canDelete, onClick = {
                close()
                deleting = true
                onMessage("Deleting…")
                scope.launch {
                    try {
                        repository.deleteAllData(ownerId)
                        onMessage("Your Cmon data was deleted.")
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: IllegalStateException) {
                        onMessage(error.message)
                    } catch (_: Exception) {
                        onMessage("Couldn't delete. Check your connection and try again.")
                    } finally {
                        deleting = false
                    }
                }
            }) { Text("Delete data", color = if (canDelete) Apple.colors.red else Apple.colors.tertiaryLabel) }
        },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
    )
}

private val reminderChoices = listOf(1 to "1 day before", 3 to "3 days before", 7 to "7 days before")

@Composable
private fun ReminderSection(
    ownerId: String,
    repository: MoneyRepository,
) {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("cmon-reminders", Context.MODE_PRIVATE) }
    var days by remember(ownerId) { mutableIntStateOf(preferences.getInt("days:$ownerId", 3)) }
    var allowed by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val request =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            allowed = granted
            if (granted) repository.scheduleReminders()
        }
    val update: (Int) -> Unit = { next ->
        days = next
        preferences.edit().putInt("days:$ownerId", next).apply()
        if (next >= 0 && !allowed && Build.VERSION.SDK_INT >= 33) {
            request.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            repository.scheduleReminders()
        }
    }
    SectionHeader("Reminders")
    InsetGroup {
        ToggleRow("Due reminders", days >= 0) { update(if (it) 3 else -1) }
        Reveal(days >= 0) {
            Column {
                CellDivider()
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    reminderChoices.forEach { (value, title) ->
                        ChoicePill(text = title, selected = days == value, onClick = { update(value) })
                    }
                }
                if (!allowed && Build.VERSION.SDK_INT >= 33) {
                    CellDivider()
                    ActionCell("Allow notifications", { request.launch(Manifest.permission.POST_NOTIFICATIONS) })
                }
            }
        }
    }
    SectionFooter("Reminds you before unpaid debts, card bills and recurring items, and again on the due date.")
}

/** The Supabase project this build talks to, so a switch is easy to confirm. */
private fun cloudProject(): String =
    BuildConfig.SUPABASE_URL
        .substringAfter("://")
        .substringBefore('/')
        .substringBefore(".supabase.co")
        .ifBlank { "Not set" }
