package com.cibi.money.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cibi.money.MoneyApplication
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

class MoneySyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as MoneyApplication
        val client = app.supabase ?: return Result.failure()
        val status =
            withTimeoutOrNull(20_000) { client.auth.sessionStatus.first { it !is SessionStatus.Initializing } } ?: return Result.retry()
        val user =
            when (status) {
                is SessionStatus.Authenticated -> status.session.user?.id ?: client.auth.currentUserOrNull()?.id
                is SessionStatus.RefreshFailure -> return Result.retry()
                is SessionStatus.NotAuthenticated -> return Result.failure()
                SessionStatus.Initializing -> return Result.retry()
            } ?: return Result.retry()
        return try {
            app.money.sync.run(user)
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
