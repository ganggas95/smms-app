package com.alhikmah.smms.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import java.util.UUID

internal suspend fun <T> dbOutcome(block: suspend () -> T): Outcome<T> =
    try {
        Outcome.Success(block())
    } catch (error: DomainError) {
        Outcome.Failure(error)
    } catch (error: SQLiteConstraintException) {
        Outcome.Failure(DomainError.Duplicate("Data sudah ada atau melanggar batasan"))
    } catch (error: Exception) {
        Outcome.Failure(DomainError.Storage("Operasi database gagal", error))
    }

internal fun newId(): String = UUID.randomUUID().toString()
