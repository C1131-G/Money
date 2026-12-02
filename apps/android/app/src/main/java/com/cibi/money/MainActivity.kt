package com.cibi.money

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.cibi.money.data.MoneyEntry
import com.cibi.money.data.NewMoneyEntry
import com.cibi.money.ui.MoneyScreen
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private val app get() = application as MoneyApplication
    private var ownerId by mutableStateOf<String?>(null)
    private var loading by mutableStateOf(true)
    private var busy by mutableStateOf(false)
    private var message by mutableStateOf<String?>(null)
    private var entries by mutableStateOf<List<MoneyEntry>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val client = app.supabase
        if (client == null) {
            loading = false
        } else {
            lifecycleScope.launch {
                client.auth.sessionStatus.collect { status ->
                    when (status) {
                        is SessionStatus.Authenticated -> {
                            val user = status.session.user?.id ?: client.auth.currentUserOrNull()?.id
                            ownerId = user
                            loading = false
                            if (user != null) refresh()
                        }
                        is SessionStatus.NotAuthenticated -> {
                            ownerId = null
                            entries = emptyList()
                            loading = false
                        }
                        SessionStatus.Initializing -> loading = true
                        is SessionStatus.RefreshFailure -> {
                            loading = false
                            message = "Could not restore your session. Check your connection."
                        }
                    }
                }
            }
        }
        setContent {
            MoneyScreen(
                configured = client != null,
                loading = loading,
                busy = busy,
                signedIn = ownerId != null,
                message = message,
                entries = entries,
                onSignIn = ::signIn,
                onSignOut = ::signOut,
                onRefresh = ::refresh,
                onAdd = ::addEntry,
            )
        }
    }

    private fun signIn(
        email: String,
        password: String,
    ) {
        val client = app.supabase ?: return
        lifecycleScope.launch {
            busy = true
            message = null
            try {
                client.auth.signInWith(Email) {
                    this.email = email.trim()
                    this.password = password
                }
            } catch (_: Exception) {
                message = "Sign-in failed. Check your email, password, and connection."
            } finally {
                busy = false
            }
        }
    }

    private fun refresh() {
        val client = app.supabase ?: return
        val user = ownerId ?: return
        lifecycleScope.launch {
            try {
                entries =
                    client
                        .from("money_entries")
                        .select {
                            filter { eq("user_id", user) }
                        }.decodeList<MoneyEntry>()
                        .sortedWith(compareByDescending<MoneyEntry> { it.entryDate }.thenByDescending { it.createdAt })
                message = null
            } catch (_: Exception) {
                message = "Could not load Money entries. Check the Money table and connection."
            }
        }
    }

    private fun addEntry(
        kind: String,
        amountMinor: Long,
        note: String,
    ) {
        val client = app.supabase ?: return
        val user = ownerId ?: return
        lifecycleScope.launch {
            busy = true
            try {
                client
                    .from(
                        "money_entries",
                    ).insert(NewMoneyEntry(user, amountMinor, kind = kind, note = note.trim(), entryDate = LocalDate.now().toString()))
                refresh()
            } catch (_: Exception) {
                message = "Could not save the entry. Check your connection and try again."
            } finally {
                busy = false
            }
        }
    }

    private fun signOut() {
        val client = app.supabase ?: return
        lifecycleScope.launch {
            busy = true
            try {
                client.auth.signOut()
            } catch (_: Exception) {
                message = "Could not sign out. Try again."
            } finally {
                busy = false
            }
        }
    }
}
