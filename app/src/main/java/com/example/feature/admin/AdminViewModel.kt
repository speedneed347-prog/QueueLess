package com.example.feature.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.UiState
import com.example.core.common.mapToUserFriendlyError
import com.example.data.repository.AdminRepository
import com.example.domain.model.AbuseReport
import com.example.domain.model.AuditLog
import com.example.domain.model.Business
import com.example.domain.model.PlatformSettings
import com.example.domain.model.VerificationStatus
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private fun <T> Flow<T>.asAdminUiState(scope: kotlinx.coroutines.CoroutineScope): StateFlow<UiState<T>> =
    this.map<T, UiState<T>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            val denied = firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            emit(UiState.Error(mapToUserFriendlyError(root), isPermissionDenied = denied))
        }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

class AdminViewModel(
    private val adminUid: String,
    private val adminRepository: AdminRepository
) : ViewModel() {

    private val _feedback = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val feedback: SharedFlow<String> = _feedback.asSharedFlow()

    val allBusinesses: StateFlow<UiState<List<Business>>> =
        adminRepository.observeAllBusinesses(adminUid).asAdminUiState(viewModelScope)

    val abuseReports: StateFlow<UiState<List<AbuseReport>>> =
        adminRepository.observeAbuseReports(adminUid).asAdminUiState(viewModelScope)

    val auditLogs: StateFlow<UiState<List<AuditLog>>> =
        adminRepository.observeAuditLogs(adminUid).asAdminUiState(viewModelScope)

    fun approveBusiness(business: Business, notes: String = "Verified by Super Admin") {
        viewModelScope.launch {
            val result = adminRepository.moderateBusiness(
                business = business,
                newStatus = VerificationStatus.VERIFIED,
                suspended = false,
                notes = notes
            )
            emitResult(result, "Approved ${business.name}.")
        }
    }

    fun rejectBusiness(business: Business, notes: String) {
        viewModelScope.launch {
            val result = adminRepository.moderateBusiness(
                business = business,
                newStatus = VerificationStatus.REJECTED,
                suspended = false,
                notes = notes.ifBlank { "Verification requirements not met." }
            )
            emitResult(result, "Rejected ${business.name}.")
        }
    }

    fun toggleSuspendBusiness(business: Business) {
        viewModelScope.launch {
            val nextSuspended = !business.suspended
            val result = adminRepository.moderateBusiness(
                business = business,
                newStatus = business.verificationEnum(),
                suspended = nextSuspended,
                notes = if (nextSuspended) "Suspended by Super Admin" else "Reinstated by Super Admin"
            )
            emitResult(
                result,
                if (nextSuspended) "Suspended ${business.name}." else "Reinstated ${business.name}."
            )
        }
    }

    fun resolveReport(report: AbuseReport, status: String, notes: String) {
        viewModelScope.launch {
            val result = adminRepository.resolveReport(report, status, notes)
            emitResult(result, "Report marked as $status.")
        }
    }

    fun savePlatformSettings(settings: PlatformSettings) {
        viewModelScope.launch {
            val result = adminRepository.savePlatformSettings(settings)
            emitResult(result, "Platform settings saved.")
        }
    }

    private fun emitResult(result: Result<Unit>, successMessage: String) {
        result.onSuccess { _feedback.tryEmit(successMessage) }
            .onFailure { _feedback.tryEmit(mapToUserFriendlyError(it)) }
    }
}
