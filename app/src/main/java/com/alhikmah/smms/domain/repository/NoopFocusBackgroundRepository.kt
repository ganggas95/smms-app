package com.alhikmah.smms.domain.repository

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.FocusBackground
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Test/no-op implementation used when the focus background feature is not wired. */
object NoopFocusBackgroundRepository : FocusBackgroundRepository {
    private val idle = MutableStateFlow(FocusBackground())
    override fun observe(): StateFlow<FocusBackground> = idle.asStateFlow()
    override suspend fun get(): FocusBackground = idle.value
    override suspend fun update(
        opacityPercent: Int,
        panelOpacityPercent: Int,
        adminId: String?,
        ip: String?,
    ): Outcome<FocusBackground> =
        Outcome.Failure(DomainError.ProviderUnavailable("Focus background tidak tersedia."))
    override suspend fun saveImage(bytes: ByteArray, adminId: String?, ip: String?): Outcome<FocusBackground> =
        Outcome.Failure(DomainError.ProviderUnavailable("Focus background tidak tersedia."))
    override suspend fun deleteImage(adminId: String?, ip: String?): Outcome<FocusBackground> =
        Outcome.Failure(DomainError.ProviderUnavailable("Focus background tidak tersedia."))
}
