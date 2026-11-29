package com.example.settlr.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Group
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
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupMemberItem
import com.example.settlr.data.model.formatMemberJoinedDate
import com.example.settlr.data.remote.extractInitials
import com.example.settlr.ui.screens.formatEventDateAndTime
import com.example.settlr.ui.theme.AccentGreenContainer
import com.example.settlr.ui.theme.AmberAccent
import com.example.settlr.ui.theme.BadgeGreenBg
import com.example.settlr.ui.theme.ElectricEmerald
import com.example.settlr.ui.theme.MemberAvatarNeutral
import com.example.settlr.ui.theme.MemberAvatarYou
import com.example.settlr.ui.theme.MintText
import com.example.settlr.ui.theme.OnSurface
import com.example.settlr.ui.theme.OnSurfaceMuted
import com.example.settlr.ui.theme.OnSurfaceVariant
import com.example.settlr.ui.theme.SkyAccent
import com.example.settlr.ui.theme.SurfaceBase
import com.example.settlr.ui.theme.SurfaceContainerHigh
import com.example.settlr.ui.theme.SurfaceContainerHighest

/** Bottom sheet for a member-joined activity item, listing all group members and highlighting the new one. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MemberJoinedDetailBottomSheet(
    group: GroupDashboardState,
    joinedMember: GroupMemberItem,
    onDismissRequest: () -> Unit,
    onGoToGroup: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val joinedDateTime = remember(joinedMember.joinedAt) {
        formatEventDateAndTime(joinedMember.joinedAt, "").takeUnless { it == "Brak daty" }.orEmpty()
    }
    val totalMembersCount = group.members.size.coerceAtLeast(group.memberCount)
    val sortedMembers = remember(group.members, joinedMember.userId, group.createdBy) {
        group.members.sortedWith(
            compareByDescending<GroupMemberItem> { it.userId == joinedMember.userId }
                .thenByDescending { it.role.equals("owner", ignoreCase = true) || it.userId == group.createdBy }
                .thenByDescending { it.isCurrentUser }
                .thenBy { it.name.lowercase() }
        )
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
                        Text(text = group.emoji, fontSize = 22.sp)
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Nowy członek grupy",
                            color = OnSurface,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = group.groupName,
                                color = OnSurfaceVariant,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (joinedDateTime.isNotBlank()) {
                                Text(text = "  •  ", color = OnSurfaceMuted, fontSize = 12.sp)
                                Icon(
                                    imageVector = Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    tint = OnSurfaceMuted,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = joinedDateTime,
                                    color = OnSurfaceMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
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
                    SectionLabel(text = "NOWA OSOBA W GRUPIE")
                    DetailPill(
                        text = "Nowy członek",
                        containerColor = BadgeGreenBg,
                        contentColor = ElectricEmerald
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MemberAvatarYou),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = joinedMember.initials.ifBlank { extractInitials(joinedMember.name) },
                            color = ElectricEmerald,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = joinedMember.name,
                            color = OnSurface,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitleText = joinedMember.detail.trim()
                            .takeIf { it.isNotBlank() && !it.equals(joinedMember.name, ignoreCase = true) }
                            ?: memberRoleLabel(joinedMember.role)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = subtitleText,
                            color = OnSurfaceVariant,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DetailPill(
                        text = if (totalMembersCount == 1) "1 uczestnik w grupie" else "$totalMembersCount uczestników w grupie",
                        containerColor = AccentGreenContainer,
                        contentColor = MintText
                    )
                    DetailPill(
                        text = "Rola: ${memberRoleLabel(joinedMember.role)}",
                        containerColor = SurfaceContainerHigh,
                        contentColor = OnSurfaceVariant
                    )
                }
            }

            SectionCard(verticalSpacing = 10.dp) {
                SectionHeader(
                    icon = Icons.Outlined.Group,
                    title = "Wszyscy członkowie ($totalMembersCount)"
                )

                if (sortedMembers.isEmpty()) {
                    Text(
                        text = "Brak listy członków dla tej grupy.",
                        color = OnSurfaceMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        sortedMembers.forEach { member ->
                            val isNew = member.userId == joinedMember.userId
                            val isOwner = member.role.equals("owner", ignoreCase = true) || member.userId == group.createdBy
                            val isViewer = member.role.equals("viewer", ignoreCase = true)
                            val joinedDateShort = member.joinedAt?.let { formatMemberJoinedDate(it) }
                                ?.takeIf { it != "Brak danych" }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(DetailTileShape)
                                    .background(SurfaceContainerHigh)
                                    .then(
                                        if (isNew) {
                                            Modifier.border(
                                                width = 1.dp,
                                                color = ElectricEmerald.copy(alpha = 0.45f),
                                                shape = DetailTileShape
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    AvatarBadge(
                                        initials = member.initials.ifBlank { extractInitials(member.name) },
                                        backgroundColor = if (isNew || member.isCurrentUser) MemberAvatarYou else MemberAvatarNeutral,
                                        textColor = if (isNew || member.isCurrentUser) ElectricEmerald else OnSurface
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = member.name,
                                                color = OnSurface,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (isNew) {
                                                DetailPill(
                                                    text = "Nowy",
                                                    containerColor = BadgeGreenBg,
                                                    contentColor = ElectricEmerald
                                                )
                                            }
                                            if (member.isCurrentUser) {
                                                DetailPill(
                                                    text = "Ty",
                                                    containerColor = AccentGreenContainer,
                                                    contentColor = MintText
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        val memberSubtitle = when {
                                            joinedDateShort != null -> "W grupie od: $joinedDateShort"
                                            member.detail.isNotBlank() && !member.detail.equals(member.name, ignoreCase = true) -> member.detail
                                            else -> memberRoleLabel(member.role)
                                        }
                                        Text(
                                            text = memberSubtitle,
                                            color = OnSurfaceVariant,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                val roleBadgeColor = when {
                                    isOwner -> SkyAccent
                                    isViewer -> AmberAccent
                                    else -> OnSurfaceVariant
                                }
                                DetailPill(
                                    text = memberRoleLabel(if (isOwner) "owner" else member.role),
                                    containerColor = SurfaceContainerHighest,
                                    contentColor = roleBadgeColor
                                )
                            }
                        }
                    }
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

/** Translates a backend group role key to a display label. */
private fun memberRoleLabel(role: String): String = when (role.trim().lowercase()) {
    "owner" -> "Właściciel"
    "admin" -> "Admin"
    "viewer" -> "Obserwator"
    else -> "Członek"
}
