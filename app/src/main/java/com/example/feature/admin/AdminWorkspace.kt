package com.example.feature.admin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.common.UiState
import com.example.core.designsystem.EmptyStateCard
import com.example.core.designsystem.ErrorStateCard
import com.example.core.designsystem.LoadingStateView
import com.example.core.designsystem.OfflineStatusBanner
import com.example.core.designsystem.StatusPill
import com.example.core.designsystem.StatusTone
import com.example.domain.model.AppRole
import com.example.domain.model.VerificationStatus

private enum class AdminTab { APPROVALS, REPORTS, AUDIT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminWorkspace(
    adminViewModel: AdminViewModel,
    isOnline: Boolean,
    onMessage: (String) -> Unit,
    onSwitchWorkspace: (AppRole) -> Unit
) {
    var currentTab by remember { mutableStateOf(AdminTab.APPROVALS) }
    val businessesState by adminViewModel.allBusinesses.collectAsStateWithLifecycle()
    val reportsState by adminViewModel.abuseReports.collectAsStateWithLifecycle()
    val auditLogsState by adminViewModel.auditLogs.collectAsStateWithLifecycle()

    LaunchedEffect(adminViewModel) {
        adminViewModel.feedback.collect { onMessage(it) }
    }

    BackHandler { onSwitchWorkspace(AppRole.CUSTOMER) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Super Admin Console", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { onSwitchWorkspace(AppRole.CUSTOMER) }, modifier = Modifier.testTag("admin_switch_customer")) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = "Switch to Customer")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentTab == AdminTab.APPROVALS,
                    onClick = { currentTab = AdminTab.APPROVALS },
                    icon = { Icon(Icons.Rounded.VerifiedUser, contentDescription = "Approvals") },
                    label = { Text("Businesses") }
                )
                NavigationBarItem(
                    selected = currentTab == AdminTab.REPORTS,
                    onClick = { currentTab = AdminTab.REPORTS },
                    icon = { Icon(Icons.Rounded.Flag, contentDescription = "Reports") },
                    label = { Text("Reports") }
                )
                NavigationBarItem(
                    selected = currentTab == AdminTab.AUDIT,
                    onClick = { currentTab = AdminTab.AUDIT },
                    icon = { Icon(Icons.Rounded.History, contentDescription = "Audit Logs") },
                    label = { Text("Audit Logs") }
                )
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            OfflineStatusBanner(isOnline = isOnline)
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize().testTag("admin_workspace_screen")
            ) {
                when (currentTab) {
                    AdminTab.APPROVALS -> when (val st = businessesState) {
                        is UiState.Loading -> item { LoadingStateView("Loading business queue...") }
                        is UiState.Error -> item { ErrorStateCard(st.message, st.isPermissionDenied) }
                        is UiState.Success -> {
                            if (st.data.isEmpty()) {
                                item {
                                    EmptyStateCard(
                                        icon = Icons.Rounded.AdminPanelSettings,
                                        title = "No businesses registered yet",
                                        body = "Newly registered institutions awaiting verification will appear here."
                                    )
                                }
                            } else {
                                items(st.data, key = { it.id }) { biz ->
                                    val tone = when (biz.verificationEnum()) {
                                        VerificationStatus.VERIFIED -> StatusTone.OPEN
                                        VerificationStatus.PENDING_VERIFICATION -> StatusTone.PAUSED
                                        VerificationStatus.REJECTED -> StatusTone.CLOSED
                                    }
                                    Card(
                                        shape = MaterialTheme.shapes.large,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                StatusPill(biz.verificationStatus.replace("_", " "), tone)
                                                if (biz.suspended) StatusPill("SUSPENDED", StatusTone.CLOSED)
                                            }
                                            Text(biz.name, style = MaterialTheme.typography.titleMedium)
                                            Text("${biz.categoryEnum().displayName} • ${biz.address}, ${biz.city}", style = MaterialTheme.typography.bodySmall)
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                if (biz.verificationEnum() != VerificationStatus.VERIFIED) {
                                                    Button(onClick = { adminViewModel.approveBusiness(biz) }, enabled = isOnline) {
                                                        Text("Approve")
                                                    }
                                                }
                                                if (biz.verificationEnum() == VerificationStatus.PENDING_VERIFICATION) {
                                                    OutlinedButton(onClick = { adminViewModel.rejectBusiness(biz, "Verification incomplete") }, enabled = isOnline) {
                                                        Text("Reject")
                                                    }
                                                }
                                                OutlinedButton(onClick = { adminViewModel.toggleSuspendBusiness(biz) }, enabled = isOnline) {
                                                    Text(if (biz.suspended) "Reinstate" else "Suspend")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AdminTab.REPORTS -> when (val st = reportsState) {
                        is UiState.Loading -> item { LoadingStateView("Loading abuse reports...") }
                        is UiState.Error -> item { ErrorStateCard(st.message, st.isPermissionDenied) }
                        is UiState.Success -> {
                            if (st.data.isEmpty()) {
                                item {
                                    EmptyStateCard(
                                        icon = Icons.Rounded.Flag,
                                        title = "No abuse reports",
                                        body = "User-submitted reports appear here for moderation."
                                    )
                                }
                            } else {
                                items(st.data, key = { it.id }) { rep ->
                                    Card(
                                        shape = MaterialTheme.shapes.medium,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            StatusPill(rep.status, if (rep.status == "OPEN") StatusTone.PAUSED else StatusTone.NEUTRAL)
                                            Text("${rep.targetType}: ${rep.reason}", style = MaterialTheme.typography.titleSmall)
                                            if (!rep.details.isNullOrBlank()) Text(rep.details, style = MaterialTheme.typography.bodySmall)
                                            if (rep.status == "OPEN") {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(onClick = { adminViewModel.resolveReport(rep, "RESOLVED", "Action taken") }, enabled = isOnline) { Text("Resolve") }
                                                    OutlinedButton(onClick = { adminViewModel.resolveReport(rep, "DISMISSED", "No violation") }, enabled = isOnline) { Text("Dismiss") }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AdminTab.AUDIT -> when (val st = auditLogsState) {
                        is UiState.Loading -> item { LoadingStateView("Loading audit logs...") }
                        is UiState.Error -> item { ErrorStateCard(st.message, st.isPermissionDenied) }
                        is UiState.Success -> {
                            if (st.data.isEmpty()) {
                                item {
                                    EmptyStateCard(
                                        icon = Icons.Rounded.History,
                                        title = "No audit logs yet",
                                        body = "Every privileged approval, suspension, and moderation action is recorded immutably here."
                                    )
                                }
                            } else {
                                items(st.data, key = { it.id }) { log ->
                                    Card(
                                        shape = MaterialTheme.shapes.medium,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            StatusPill(log.action, StatusTone.INFO)
                                            Text(log.summary, style = MaterialTheme.typography.bodyMedium)
                                            Text("Actor: ${log.actorEmail ?: log.actorId}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
