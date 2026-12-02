@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cibi.money.R
import com.cibi.money.data.MoneyEntry
import com.cibi.money.data.formatAmountMinor
import com.cibi.money.data.parseAmountMinor

@Composable
fun MoneyScreen(
    configured: Boolean,
    loading: Boolean,
    busy: Boolean,
    signedIn: Boolean,
    message: String?,
    entries: List<MoneyEntry>,
    onSignIn: (String, String) -> Unit,
    onSignOut: () -> Unit,
    onRefresh: () -> Unit,
    onAdd: (String, Long, String) -> Unit,
) {
    AppleTheme {
        Surface(Modifier.fillMaxSize()) {
            when {
                !configured ->
                    CenterMessage(
                        "Cmon needs a Supabase project",
                        "Set the project URL and publishable key in the build environment.",
                    )
                loading -> CenterMessage("Opening Cmon", "Loading your saved session…", true)
                !signedIn -> LoginScreen(busy, message, onSignIn)
                else -> HomeScreen(busy, message, entries, onSignOut, onRefresh, onAdd)
            }
        }
    }
}

@Composable
private fun AppMark(size: Dp) {
    Box(
        modifier =
            Modifier
                .size(size)
                .shadow(8.dp, RoundedCornerShape(size * 0.225f), ambientColor = MaterialTheme.colorScheme.primary)
                .clip(RoundedCornerShape(size * 0.225f))
                .background(Brush.linearGradient(listOf(Color(0xFF5E5CE6), Color(0xFF8E44D9)))),
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.ic_money_mark), null, Modifier.size(size * 0.6f))
    }
}

@Composable
private fun CenterMessage(
    title: String,
    detail: String,
    progress: Boolean = false,
) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppMark(72.dp)
        Spacer(Modifier.height(24.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(detail, style = MaterialTheme.typography.bodyLarge, color = Apple.colors.secondaryLabel, textAlign = TextAlign.Center)
        if (progress) {
            Spacer(Modifier.height(24.dp))
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
        }
    }
}

@Composable
private fun LoginScreen(
    busy: Boolean,
    message: String?,
    onSignIn: (String, String) -> Unit,
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp)
                .widthIn(max = 480.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppMark(80.dp)
        Spacer(Modifier.height(12.dp))
        Text("Cmon", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("Welcome back", style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            "Sign in to your private space.",
            style = MaterialTheme.typography.bodyLarge,
            color = Apple.colors.secondaryLabel,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))
        AppleTextField(email, {
            email = it
        }, label = {
            Text("Email")
        }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        AppleTextField(
            password,
            {
                password = it
            },
            label = {
                Text("Password")
            },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions =
                KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                ),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (message != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                color = Apple.colors.red,
            )
        }
        Spacer(Modifier.height(24.dp))
        PrimaryButton(onClick = {
            onSignIn(email, password)
        }, enabled = !busy && email.isNotBlank() && password.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            Text(if (busy) "Signing in…" else "Sign in")
        }
    }
}

@Composable
private fun HomeScreen(
    busy: Boolean,
    message: String?,
    entries: List<MoneyEntry>,
    onSignOut: () -> Unit,
    onRefresh: () -> Unit,
    onAdd: (String, Long, String) -> Unit,
) {
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("expense") }
    val amountMinor = parseAmountMinor(amount)
    val income = entries.filter { it.kind == "income" }.sumOf { it.amountMinor }
    val expenses = entries.filter { it.kind == "expense" }.sumOf { it.amountMinor }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
            .widthIn(max = 600.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Cmon", style = MaterialTheme.typography.headlineMedium)
            TintedButton(onClick = onSignOut, enabled = !busy) { Text("Sign out") }
        }
        Spacer(Modifier.height(24.dp))
        Text("Balance", style = MaterialTheme.typography.titleMedium, color = Apple.colors.secondaryLabel)
        Text(formatAmountMinor(income - expenses), style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(8.dp))
        Text("Income ${formatAmountMinor(income)}  ·  Expenses ${formatAmountMinor(expenses)}", color = Apple.colors.secondaryLabel)
        Spacer(Modifier.height(28.dp))
        Text("New entry", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TintedButton(
                onClick = { kind = "expense" },
                tint =
                    if (kind ==
                        "expense"
                    ) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Apple.colors.secondaryLabel
                    },
            ) { Text("Expense") }
            TintedButton(
                onClick = { kind = "income" },
                tint =
                    if (kind ==
                        "income"
                    ) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Apple.colors.secondaryLabel
                    },
            ) { Text("Income") }
        }
        Spacer(Modifier.height(12.dp))
        AppleTextField(amount, {
            amount = it
        }, label = {
            Text("Amount (INR)")
        }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        AppleTextField(note, { note = it }, label = { Text("Note") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        PrimaryButton(onClick = {
            if (amountMinor != null) {
                onAdd(kind, amountMinor, note)
                amount = ""
                note = ""
            }
        }, enabled = !busy && amountMinor != null, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Saving…" else "Add entry") }
        if (message != null) {
            Spacer(Modifier.height(12.dp))
            Text(message, color = Apple.colors.red)
        }
        Spacer(Modifier.height(28.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Entries", style = MaterialTheme.typography.titleLarge)
            TintedButton(onClick = onRefresh) { Text("Refresh") }
        }
        if (entries.isEmpty()) Text("No entries yet.", color = Apple.colors.secondaryLabel)
        entries.forEach { entry ->
            Spacer(Modifier.height(8.dp))
            Text(
                "${entry.entryDate}  ${if (entry.kind == "income") "+" else "−"}${formatAmountMinor(entry.amountMinor)}",
                style = MaterialTheme.typography.bodyLarge,
            )
            if (entry.note.isNotBlank()) Text(entry.note, color = Apple.colors.secondaryLabel)
        }
    }
}
