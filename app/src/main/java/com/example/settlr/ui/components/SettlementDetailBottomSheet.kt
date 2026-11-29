package com.example.settlr.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settlr.data.model.GroupSettlementItem
import com.example.settlr.data.remote.extractInitials
import com.example.settlr.ui.screens.formatEventDateAndTime
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.BadgeGreenBg
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.ExpenseRed
import com.example.settlr.ui.theme.MemberAvatarNegative
import com.example.settlr.ui.theme.MemberAvatarNeutral
import com.example.settlr.ui.theme.OnSurface
import com.example.settlr.ui.theme.OnSurfaceMuted
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.SurfaceBase
import com.example.settlr.ui.theme.SurfaceContainerHigh

/** Bottom sheet showing details of a completed settlement, including its transfer direction and note. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettlementDetailBottomSheet(
    settlement: GroupSettlementItem,
    groupName: String,
    groupEmoji: String,
    onDismissRequest: () -> Unit,
    onGoToGroup: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val formattedDate = remember(settlement.createdAt, settlement.date) {
        formatEventDateAndTime(settlement.createdAt, settlement.date).takeUnless { it == "Brak daty" }.orEmpty()
    }
    val amountColor = when {
        settlement.isReceivedByMe -> ElectricEmerald
        settlement.isPaidByMe -> ExpenseRed
        else -> OnSurface
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = SurfaceBase,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SheetDragHandle()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(AccentGreenContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "🤝", fontSize = 22.sp)
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Szczegóły spłaty",
                            color = OnSurface,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "$groupEmoji $groupName",
                                color = OnSurfaceVariant,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (formattedDate.isNotBlank()) {
                                Text(text = "  •  ", color = OnSurfaceMuted, fontSize = 12.sp)
                                Icon(
                                    imageVector = Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    tint = OnSurfaceMuted,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(text = formattedDate, color = OnSurfaceMuted, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }

                IconButton(onClick = onDismissRequest) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Zamknij",
                        tint = OnSurfaceVariant
                    )
                }
            }

            GlowCard(contentPadding = PaddingValues(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel(text = "KWOTA SPŁATY")
                    DetailPill(
                        text = "Zatwierdzona",
                        containerColor = BadgeGreenBg,
                        contentColor = ElectricEmerald
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = settlement.amount,
                    color = amountColor,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(10.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val roleLabel = when {
                        settlement.isReceivedByMe -> "Otrzymano spłatę"
                        settlement.isPaidByMe -> "Spłacono dług"
                        else -> "Rozliczenie w grupie"
                    }
                    DetailPill(
                        text = roleLabel,
                        containerColor = SurfaceContainerHigh,
                        contentColor = OnSurfaceVariant
                    )
                }
            }

            SectionCard(verticalSpacing = 10.dp) {
                SectionHeader(
                    icon = Icons.AutoMirrored.Filled.CallSplit,
                    title = "Przepływ środków"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(DetailTileShape)
                        .background(SurfaceContainerHigh)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        AvatarBadge(
                            initials = extractInitials(settlement.fromName),
                            backgroundColor = if (settlement.isPaidByMe) MemberAvatarNegative else MemberAvatarNeutral,
                            textColor = if (settlement.isPaidByMe) ExpenseRed else OnSurface
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = settlement.fromName,
                            color = OnSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = ElectricEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = settlement.toName,
                            color = OnSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = settlement.amount,
                        color = amountColor,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            SectionCard(verticalSpacing = 10.dp) {
                SectionHeader(
                    icon = Icons.AutoMirrored.Outlined.Notes,
                    title = "Notatka / metoda płatności"
                )
                if (settlement.note.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(DetailTileShape)
                            .background(SurfaceContainerHigh)
                            .padding(14.dp)
                    ) {
                        Text(
                            text = settlement.note,
                            color = OnSurface,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                    }
                } else {
                    Text(
                        text = "Brak notatki do tej spłaty.",
                        color = OnSurfaceMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }

            if (onGoToGroup != null) {
                GoToGroupButton(
                    onClick = {
                        onDismissRequest()
                        onGoToGroup()
                    }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
