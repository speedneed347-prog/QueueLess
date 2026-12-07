package com.example.feature.staff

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
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.designsystem.EmptyStateCard
import com.example.core.designsystem.OfflineStatusBanner
import com.example.core.designsystem.StatusPill
import com.example.core.designsystem.StatusTone
import com.example.domain.model.AppRole
import com.example.feature.session.SessionViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaffWorkspace(
    sessionViewModel: SessionViewModel,
    isOnline: Boolean,
    onSwitchWorkspace: (AppRole) -> Unit
) {
    val memberships by sessionViewModel.memberships.collectAsStateWithLifecycle()
    val staffAssignments = memberships.filter { it.role == "STAFF" && it.active }

    BackHandler { onSwitchWorkspace(AppRole.CUSTOMER) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Staff Counter Workspace", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { onSwitchWorkspace(AppRole.CUSTOMER) }, modifier = Modifier.testTag("staff_switch_customer")) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = "Switch to Customer")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            OfflineStatusBanner(isOnline = isOnline)
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize().testTag("staff_workspace_screen")
            ) {
                if (staffAssignments.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Badge,
                            title = "No active staff assignments",
                            body = "When a verified Business Owner invites and assigns you to a counter, your authorized queues will appear here.",
                            actionLabel = "Return to Customer View",
                            onAction = { onSwitchWorkspace(AppRole.CUSTOMER) }
                        )
                    }
                } else {
                    items(staffAssignments, key = { it.id }) { m ->
                        Card(
                            shape = MaterialTheme.shapes.large,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(m.businessName, style = MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StatusPill("STAFF", StatusTone.INFO)
                                    if (m.canAddWalkIn) StatusPill("Walk-In", StatusTone.OPEN)
                                    if (m.canPauseQueue) StatusPill("Pause", StatusTone.PAUSED)
                                    if (m.canTransferToken) StatusPill("Transfer", StatusTone.NEUTRAL)
                                }
                                Text(
                                    "Counter actions (Call Next, Recall, Skip, QR Check-In, Mark Serving/Served) execute strictly via backend Cloud Functions to enforce the Token State Machine.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
