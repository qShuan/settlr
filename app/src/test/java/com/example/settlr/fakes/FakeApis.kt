package com.example.settlr.fakes

import com.example.settlr.data.remote.AddGroupMemberRequest
import com.example.settlr.data.remote.AddGroupMemberRpcRequest
import com.example.settlr.data.remote.CreateExpenseRpcRequest
import com.example.settlr.data.remote.CreateGroupRequest
import com.example.settlr.data.remote.DeleteGroupRpcRequest
import com.example.settlr.data.remote.ExpenseApiService
import com.example.settlr.data.remote.ExpenseDto
import com.example.settlr.data.remote.GroupApiService
import com.example.settlr.data.remote.GroupDto
import com.example.settlr.data.remote.GroupMemberDto
import com.example.settlr.data.remote.GroupSplitRuleDto
import com.example.settlr.data.remote.GetPaymentDetailsRpcRequest
import com.example.settlr.data.remote.GetUsersByIdsRpcRequest
import com.example.settlr.data.remote.JoinGroupByCodeRpcRequest
import com.example.settlr.data.remote.JoinGroupByCodeRpcResponse
import com.example.settlr.data.remote.ManageInviteCodeRpcRequest
import com.example.settlr.data.remote.ManageInviteCodeRpcResponse
import com.example.settlr.data.remote.PaymentDetailsDto
import com.example.settlr.data.remote.ProfileApiService
import com.example.settlr.data.remote.RemoveGroupMemberRpcRequest
import com.example.settlr.data.remote.SavePaymentDetailsRpcRequest
import com.example.settlr.data.remote.RecordSettlementsRpcRequest
import com.example.settlr.data.remote.SearchUsersRpcRequest
import com.example.settlr.data.remote.SettlementActionRpcRequest
import com.example.settlr.data.remote.SettlementDto
import com.example.settlr.data.remote.UpdateGroupMemberRoleRequest
import com.example.settlr.data.remote.UpdateGroupMemberRoleRpcRequest
import com.example.settlr.data.remote.UpdateAvatarUrlRequest
import com.example.settlr.data.remote.UpdateGroupRequest
import com.example.settlr.data.remote.UserSearchResultDto
import kotlinx.coroutines.CompletableDeferred
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

fun <T> jsonError(code: Int, body: String = ""): Response<T> =
    Response.error(code, body.toResponseBody("application/json".toMediaType()))

/** Scriptable [ExpenseApiService]. */
class FakeExpenseApiService : ExpenseApiService {
    var createResult: () -> Response<String> = { Response.success("expense-1") }
    var getResult: () -> Response<List<ExpenseDto>> = { Response.success(emptyList()) }
    var createGate: CompletableDeferred<Unit>? = null
    /** When set, getExpenses suspends until it completes (lets tests cancel a load mid-request). */
    var getGate: CompletableDeferred<Unit>? = null

    val createRequests = mutableListOf<CreateExpenseRpcRequest>()
    var settlementsResult: () -> Response<List<SettlementDto>> = { Response.success(emptyList()) }
    val getFilters = mutableListOf<String>()
    val settlementFilters = mutableListOf<String>()

    override suspend fun createExpense(request: CreateExpenseRpcRequest): Response<String> {
        createRequests += request
        createGate?.await()
        return createResult()
    }

    val updateRequests = mutableListOf<com.example.settlr.data.remote.UpdateExpenseRpcRequest>()
    var updateResult: () -> Response<String> = { Response.success("expense-1") }
    val deleteRequests = mutableListOf<com.example.settlr.data.remote.DeleteExpenseRpcRequest>()
    var deleteResult: () -> Response<Boolean> = { Response.success(true) }

    override suspend fun updateExpense(request: com.example.settlr.data.remote.UpdateExpenseRpcRequest): Response<String> {
        updateRequests += request
        return updateResult()
    }

    override suspend fun deleteExpense(request: com.example.settlr.data.remote.DeleteExpenseRpcRequest): Response<Boolean> {
        deleteRequests += request
        return deleteResult()
    }

    override suspend fun getExpenses(groupIdFilter: String): Response<List<ExpenseDto>> {
        getGate?.await()
        getFilters += groupIdFilter
        return getResult()
    }

    override suspend fun getSettledSettlements(groupIdFilter: String): Response<List<SettlementDto>> {
        settlementFilters += groupIdFilter
        return settlementsResult()
    }

    var allSettlementsResult: () -> Response<List<SettlementDto>> = { Response.success(emptyList()) }

    val allSettlementFilters = mutableListOf<String>()

    override suspend fun getAllSettlements(groupIdFilter: String): Response<List<SettlementDto>> {
        allSettlementFilters += groupIdFilter
        return allSettlementsResult()
    }

    var recordSettlementsRpcResult: (RecordSettlementsRpcRequest) -> Response<List<SettlementDto>> = { req ->
        Response.success(
            req.items.mapIndexed { index, item ->
                SettlementDto(
                    id = "fake-settlement-$index", groupId = item.groupId, fromUserId = "fake-from",
                    toUserId = req.toUserId, amount = item.amount, status = "pending", note = req.note
                )
            }
        )
    }
    var approveSettlementRpcResult: (SettlementActionRpcRequest) -> Response<SettlementDto> = { req ->
        Response.success(
            SettlementDto(req.settlementId, "g", "f", "t", java.math.BigDecimal.ONE, "PLN", "settled", null, null, null)
        )
    }
    var rejectSettlementRpcResult: (SettlementActionRpcRequest) -> Response<Boolean> = { Response.success(true) }

    val recordSettlementsRpcRequests = mutableListOf<RecordSettlementsRpcRequest>()
    val approveSettlementRpcRequests = mutableListOf<SettlementActionRpcRequest>()
    val rejectSettlementRpcRequests = mutableListOf<SettlementActionRpcRequest>()

    override suspend fun recordSettlementsRpc(request: RecordSettlementsRpcRequest): Response<List<SettlementDto>> {
        recordSettlementsRpcRequests += request
        return recordSettlementsRpcResult(request)
    }

    override suspend fun approveSettlementRpc(request: SettlementActionRpcRequest): Response<SettlementDto> {
        approveSettlementRpcRequests += request
        return approveSettlementRpcResult(request)
    }

    override suspend fun rejectSettlementRpc(request: SettlementActionRpcRequest): Response<Boolean> {
        rejectSettlementRpcRequests += request
        return rejectSettlementRpcResult(request)
    }

    var splitRuleResult: () -> Response<List<GroupSplitRuleDto>> = { Response.success(emptyList()) }
    var saveSplitRuleResult: () -> Response<Void> = { Response.success<Void>(null) }
    val splitRuleFilters = mutableListOf<String>()
    val savedSplitRules = mutableListOf<GroupSplitRuleDto>()

    override suspend fun getGroupSplitRules(groupIdFilter: String): Response<List<GroupSplitRuleDto>> {
        splitRuleFilters += groupIdFilter
        return splitRuleResult()
    }

    override suspend fun saveGroupSplitRule(rule: GroupSplitRuleDto): Response<Void> {
        savedSplitRules += rule
        return saveSplitRuleResult()
    }
}

/** [GroupApiService] fake: only the read endpoints used by expenses are scriptable. */
class FakeGroupApiService : GroupApiService {
    var groups: () -> Response<List<GroupDto>> = { Response.success(emptyList()) }
    var groupById: (String) -> Response<List<GroupDto>> = { Response.success(emptyList()) }
    var users: (String) -> Response<List<UserSearchResultDto>> = { Response.success(emptyList()) }
    var joinGroupByCode: (JoinGroupByCodeRpcRequest) -> Response<JoinGroupByCodeRpcResponse> = {
        Response.error(404, "".toResponseBody("application/json".toMediaType()))
    }
    var onRegenerateInviteCode: (ManageInviteCodeRpcRequest) -> Response<ManageInviteCodeRpcResponse> = {
        Response.error(404, "".toResponseBody("application/json".toMediaType()))
    }
    var onRevokeInviteCode: (ManageInviteCodeRpcRequest) -> Response<ManageInviteCodeRpcResponse> = {
        Response.error(404, "".toResponseBody("application/json".toMediaType()))
    }
    var updateMemberRole: (String, String, UpdateGroupMemberRoleRequest) -> Response<List<GroupMemberDto>> = { _, _, _ ->
        Response.success(emptyList())
    }
    var onSearchUsersRpc: (SearchUsersRpcRequest) -> Response<List<UserSearchResultDto>> = {
        Response.error(404, "".toResponseBody("application/json".toMediaType()))
    }
    var onGetUsersByIdsRpc: (GetUsersByIdsRpcRequest) -> Response<List<UserSearchResultDto>> = {
        Response.error(404, "".toResponseBody("application/json".toMediaType()))
    }
    var onAddGroupMemberRpc: (AddGroupMemberRpcRequest) -> Response<Void> = {
        Response.error(404, "".toResponseBody("application/json".toMediaType()))
    }
    var onUpdateGroupMemberRoleRpc: (UpdateGroupMemberRoleRpcRequest) -> Response<Void> = {
        Response.error(404, "".toResponseBody("application/json".toMediaType()))
    }
    var onUpdateGroup: (String, UpdateGroupRequest) -> Response<List<GroupDto>> = { _, _ ->
        Response.success(emptyList())
    }
    val updateGroupRequests = mutableListOf<Pair<String, UpdateGroupRequest>>()
    val userFilters = mutableListOf<String>()

    override suspend fun getGroups() = groups()
    override suspend fun getGroupById(idFilter: String) = groupById(idFilter)
    override suspend fun getUsersByIds(idFilter: String, select: String): Response<List<UserSearchResultDto>> {
        userFilters += idFilter
        return users(idFilter)
    }

    override suspend fun createGroup(request: CreateGroupRequest): Response<List<GroupDto>> = TODO()
    override suspend fun updateGroup(idFilter: String, request: UpdateGroupRequest): Response<List<GroupDto>> {
        updateGroupRequests += idFilter to request
        return onUpdateGroup(idFilter, request)
    }
    override suspend fun deleteGroup(idFilter: String): Response<List<GroupDto>> = TODO()
    override suspend fun deleteGroupRpc(request: DeleteGroupRpcRequest): Response<Void> = TODO()
    override suspend fun joinGroupByCodeRpc(request: JoinGroupByCodeRpcRequest): Response<JoinGroupByCodeRpcResponse> =
        joinGroupByCode(request)
    override suspend fun regenerateGroupInviteCodeRpc(request: ManageInviteCodeRpcRequest): Response<ManageInviteCodeRpcResponse> =
        onRegenerateInviteCode(request)
    override suspend fun revokeGroupInviteCodeRpc(request: ManageInviteCodeRpcRequest): Response<ManageInviteCodeRpcResponse> =
        onRevokeInviteCode(request)
    override suspend fun deleteGroupMembers(groupIdFilter: String): Response<Void> = TODO()
    override suspend fun leaveGroup(groupIdFilter: String, userIdFilter: String): Response<List<GroupMemberDto>> = TODO()
    override suspend fun addGroupMember(member: AddGroupMemberRequest): Response<Void> = TODO()
    override suspend fun addGroupMemberRpc(request: AddGroupMemberRpcRequest): Response<Void> =
        onAddGroupMemberRpc(request)
    override suspend fun updateGroupMemberRole(
        groupIdFilter: String,
        userIdFilter: String,
        request: UpdateGroupMemberRoleRequest
    ): Response<List<GroupMemberDto>> = updateMemberRole(groupIdFilter, userIdFilter, request)
    override suspend fun updateGroupMemberRoleRpc(request: UpdateGroupMemberRoleRpcRequest): Response<Void> =
        onUpdateGroupMemberRoleRpc(request)
    override suspend fun searchUsers(orFilter: String, select: String, limit: Int): Response<List<UserSearchResultDto>> = TODO()
    override suspend fun searchUsersRpc(request: SearchUsersRpcRequest): Response<List<UserSearchResultDto>> =
        onSearchUsersRpc(request)
    override suspend fun getUsersByIdsRpc(request: GetUsersByIdsRpcRequest): Response<List<UserSearchResultDto>> =
        onGetUsersByIdsRpc(request)
    override suspend fun removeGroupMemberRpc(request: RemoveGroupMemberRpcRequest): Response<Void> = TODO()
}

fun groupDto(
    id: String,
    name: String = "🏔️ Tatry",
    currency: String = "PLN",
    memberIds: List<String>,
    owner: String? = memberIds.firstOrNull(),
    simplifyDebts: Boolean? = null
) =
    GroupDto(
        id = id,
        name = name,
        description = null,
        currency = currency,
        createdBy = owner,
        createdAt = null,
        updatedAt = null,
        simplifyDebts = simplifyDebts,
        members = memberIds.map { GroupMemberDto(groupId = id, userId = it, role = if (it == owner) "owner" else "member", joinedAt = null) }
    )

/** Scriptable [ProfileApiService] for the payment-details RPCs (avatar endpoints succeed with no data). */
class FakeProfileApiService : ProfileApiService {
    var paymentDetailsResult: (GetPaymentDetailsRpcRequest) -> Response<List<PaymentDetailsDto>> = { Response.success(emptyList()) }
    val paymentDetailsRequests = mutableListOf<GetPaymentDetailsRpcRequest>()

    override suspend fun uploadAvatar(userId: String, imageBody: RequestBody, upsert: String): Response<Void> =
        Response.success(null)

    val deletedAvatars = mutableListOf<String>()

    override suspend fun deleteAvatar(userId: String): Response<Void> {
        deletedAvatars += userId
        return Response.success(null)
    }

    override suspend fun updateUserAvatarUrl(idFilter: String, request: UpdateAvatarUrlRequest): Response<List<UserSearchResultDto>> =
        Response.success(emptyList())

    override suspend fun getUserProfile(idFilter: String, select: String): Response<List<UserSearchResultDto>> =
        Response.success(emptyList())

    override suspend fun saveMyPaymentDetails(request: SavePaymentDetailsRpcRequest): Response<Void> =
        Response.success(null)

    override suspend fun getPaymentDetails(request: GetPaymentDetailsRpcRequest): Response<List<PaymentDetailsDto>> {
        paymentDetailsRequests += request
        return paymentDetailsResult(request)
    }
}
