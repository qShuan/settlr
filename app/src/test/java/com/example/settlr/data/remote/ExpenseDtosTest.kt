package com.example.settlr.data.remote

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class ExpenseDtosTest {

    private val gson = Gson()

    @Test
    fun createExpenseRpcRequest_usesRpcParameterNames() {
        val request = CreateExpenseRpcRequest(
            groupId = "g1",
            title = "Pizza",
            description = "",
            amount = BigDecimal("90.00"),
            currency = "PLN",
            paidBy = "u1",
            splitMethod = "equal",
            category = "Jedzenie",
            splits = listOf(CreateExpenseSplitParam(userId = "u1", shareAmount = BigDecimal("45.00")))
        )

        val json = JsonParser.parseString(gson.toJson(request)).asJsonObject

        assertEquals(
            setOf("p_group_id", "p_title", "p_description", "p_amount", "p_currency", "p_paid_by", "p_split_method", "p_category", "p_splits"),
            json.keySet()
        )
        assertEquals("90.00", json.get("p_amount").asString)
        assertTrue(json.get("p_amount").asJsonPrimitive.isNumber)
        val split = json.getAsJsonArray("p_splits")[0].asJsonObject
        assertEquals("u1", split.get("user_id").asString)
        assertEquals("45.00", split.get("share_amount").asString)
    }

    @Test
    fun createExpenseSplitParam_omitsNullPercentAndWeight() {
        val json = JsonParser.parseString(gson.toJson(CreateExpenseSplitParam("u", BigDecimal("1.00")))).asJsonObject
        assertEquals(setOf("user_id", "share_amount"), json.keySet())
    }

    @Test
    fun createExpenseSplitParam_includesPercentAndWeightWhenSet() {
        val json = JsonParser.parseString(
            gson.toJson(CreateExpenseSplitParam("u", BigDecimal("1.00"), sharePercent = BigDecimal("12.5"), shareWeight = BigDecimal("2")))
        ).asJsonObject
        assertEquals("12.5", json.get("share_percent").asString)
        assertEquals("2", json.get("share_weight").asString)
    }

    @Test
    fun expenseDto_parsesPostgrestRowWithEmbeddedSplits() {
        val json = """
            {
              "id": "e1",
              "group_id": "g1",
              "paid_by": "u1",
              "created_by": "u2",
              "title": "Pizza",
              "description": null,
              "amount": 90.5,
              "currency": "PLN",
              "split_method": "percent",
              "category": "Jedzenie",
              "created_at": "2026-11-06T10:00:00+00:00",
              "updated_at": null,
              "expense_splits": [
                {"expense_id": "e1", "user_id": "u1", "share_amount": 45.25, "share_percent": 50, "share_weight": null},
                {"expense_id": "e1", "user_id": "u2", "share_amount": "45.25", "share_percent": 50}
              ]
            }
        """.trimIndent()

        val dto = gson.fromJson(json, ExpenseDto::class.java)

        assertEquals("e1", dto.id)
        assertEquals("g1", dto.groupId)
        assertEquals("u1", dto.paidBy)
        assertEquals("u2", dto.createdBy)
        assertEquals(0, BigDecimal("90.5").compareTo(dto.amount))
        assertEquals("percent", dto.splitMethod)
        assertEquals("Jedzenie", dto.category)
        assertNull(dto.description)
        assertEquals(2, dto.splits?.size)
        assertEquals(0, BigDecimal("45.25").compareTo(dto.splits!![1].shareAmount))
        assertEquals(0, BigDecimal("50").compareTo(dto.splits!![0].sharePercent))
        assertNull(dto.splits!![0].shareWeight)
    }

    @Test
    fun expenseDto_withoutOptionalColumns_parses() {
        val dto = gson.fromJson("""{"id":"e","group_id":"g","paid_by":"u","title":"T","amount":1}""", ExpenseDto::class.java)
        assertNull(dto.category)
        assertNull(dto.splits)
        assertNull(dto.currency)
        assertFalse(dto.title.isBlank())
    }

    @Test
    fun recordSettlementsRpcRequest_serializesCorrectly() {
        val req = RecordSettlementsRpcRequest(
            toUserId = "u2",
            items = listOf(
                RecordSettlementItemParam(groupId = "g1", amount = BigDecimal("45.50")),
                RecordSettlementItemParam(groupId = "g2", amount = BigDecimal("4.05"))
            ),
            note = "Obiad"
        )
        val json = JsonParser.parseString(gson.toJson(req)).asJsonObject
        assertEquals("u2", json.get("p_to_user_id").asString)
        assertEquals("Obiad", json.get("p_note").asString)
        val items = json.getAsJsonArray("p_items")
        assertEquals(2, items.size())
        assertEquals("g1", items[0].asJsonObject.get("group_id").asString)
        assertEquals("45.50", items[0].asJsonObject.get("amount").asString)
        assertEquals("4.05", items[1].asJsonObject.get("amount").asString)
        assertFalse(json.has("p_is_settled"))
        assertFalse(json.has("p_currency"))
    }

    @Test
    fun settlementActionRpcRequest_serializesCorrectly() {
        val req = SettlementActionRpcRequest(settlementId = "s123")
        val json = JsonParser.parseString(gson.toJson(req)).asJsonObject
        assertEquals("s123", json.get("p_settlement_id").asString)
    }

    @Test
    fun settlementStatus_onlyPendingIsNotCompleted() {
        fun settlement(status: String?) = SettlementDto(
            id = "s", groupId = "g", fromUserId = "a", toUserId = "b", amount = BigDecimal.ONE, status = status
        )

        assertTrue(settlement("pending").isPending)
        assertFalse(settlement("pending").isCompleted)
        assertTrue(settlement("settled").isCompleted)
        assertFalse(settlement("settled").isPending)
        // Rows saved before the status column existed count as completed
        assertTrue(settlement(null).isCompleted)
    }
}
