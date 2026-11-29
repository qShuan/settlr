package com.example.settlr.data.repository

import com.example.settlr.fakes.FakeGroupApiService
import com.example.settlr.fakes.groupDto
import com.example.settlr.fakes.jsonError
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class GroupRepositoryUpdateTest {

    @Test
    fun toGroupDashboardState_missingSimplifyDebts_defaultsToFalse() {
        val state = groupDto(id = "g1", memberIds = listOf("u1"), simplifyDebts = null).toGroupDashboardState()
        assertFalse(state.simplifyDebts)
    }

    @Test
    fun updateGroup_sendsSimplifyDebtsAndMapsReturnedFlag() = runTest {
        val api = FakeGroupApiService()
        api.onUpdateGroup = { _, req ->
            Response.success(
                listOf(
                    groupDto(
                        id = "g1",
                        name = req.name ?: "🏔️ Tatry",
                        currency = req.currency ?: "PLN",
                        memberIds = listOf("u1"),
                        simplifyDebts = req.simplifyDebts
                    )
                )
            )
        }
        val repo = GroupRepository(api)

        val result = repo.updateGroup(
            groupId = "g1",
            name = "🏔️ Tatry",
            currency = "PLN",
            description = "Wyjazd",
            simplifyDebts = true
        )

        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().simplifyDebts)
        assertEquals(1, api.updateGroupRequests.size)
        assertEquals(true, api.updateGroupRequests.single().second.simplifyDebts)
    }

    @Test
    fun updateGroup_missingSimplifyColumnWhenKeepingDefaultFalse_fallsBackWithoutColumn() = runTest {
        val api = FakeGroupApiService()
        api.onUpdateGroup = { _, req ->
            if (req.simplifyDebts != null) {
                jsonError(400, """{"code":"PGRST204","message":"Could not find the 'simplify_debts' column of 'groups' in the schema cache"}""")
            } else {
                Response.success(listOf(groupDto(id = "g1", name = "🏔️ Nowa", currency = "EUR", memberIds = listOf("u1"))))
            }
        }
        val repo = GroupRepository(api)

        val result = repo.updateGroup(
            groupId = "g1",
            name = "🏔️ Nowa",
            currency = "EUR",
            description = "",
            simplifyDebts = false
        )

        assertTrue(result.isSuccess)
        assertFalse(result.getOrThrow().simplifyDebts)
        assertEquals(2, api.updateGroupRequests.size)
        assertEquals(false, api.updateGroupRequests[0].second.simplifyDebts)
        assertNull(api.updateGroupRequests[1].second.simplifyDebts)
    }

    @Test
    fun updateGroup_missingSimplifyColumnWhenEnabling_failsInsteadOfSilentlyReverting() = runTest {
        val api = FakeGroupApiService()
        api.onUpdateGroup = { _, _ ->
            jsonError(400, """{"code":"PGRST204","message":"Could not find the 'simplify_debts' column of 'groups' in the schema cache"}""")
        }
        val repo = GroupRepository(api)

        val result = repo.updateGroup(
            groupId = "g1",
            name = "🏔️ Tatry",
            currency = "PLN",
            description = "",
            simplifyDebts = true
        )

        assertTrue(result.isFailure)
        assertEquals(1, api.updateGroupRequests.size)
        val message = result.exceptionOrNull()?.message.orEmpty()
        assertEquals("Nie udało się zmienić ustawienia upraszczania długów. Spróbuj ponownie później.", message)
        assertFalse(message.contains("sql", ignoreCase = true))
        assertFalse(message.contains("PGRST", ignoreCase = true))
    }

    @Test
    fun updateGroup_pgrst204ForAnotherColumn_doesNotTriggerSimplifyDebtsFallback() = runTest {
        val api = FakeGroupApiService()
        api.onUpdateGroup = { _, _ ->
            jsonError(400, """{"code":"PGRST204","message":"Could not find the 'description' column of 'groups' in the schema cache"}""")
        }
        val repo = GroupRepository(api)

        val result = repo.updateGroup(
            groupId = "g1",
            name = "🏔️ Tatry",
            currency = "PLN",
            description = "Wyjazd",
            simplifyDebts = false
        )

        assertTrue(result.isFailure)
        assertEquals(1, api.updateGroupRequests.size)
        val message = result.exceptionOrNull()?.message.orEmpty()
        assertFalse(message.contains("upraszczania długów", ignoreCase = true))
    }

    @Test
    fun updateGroup_empty200ResponseFromRls_returnsFailure() = runTest {
        val api = FakeGroupApiService()
        api.onUpdateGroup = { _, _ -> Response.success(emptyList()) }
        val repo = GroupRepository(api)

        val result = repo.updateGroup(
            groupId = "g1",
            name = "🏔️ Tatry",
            currency = "PLN",
            description = "Wyjazd",
            simplifyDebts = true
        )

        assertTrue(result.isFailure)
        assertEquals(1, api.updateGroupRequests.size)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("Brak uprawnień", ignoreCase = true))
    }
}
