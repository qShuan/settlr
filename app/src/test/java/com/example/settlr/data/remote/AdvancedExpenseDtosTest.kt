package com.example.settlr.data.remote

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class AdvancedExpenseDtosTest {

    private val gson = Gson()

    private fun request(payers: List<CreateExpensePayerParam>? = null, items: List<CreateExpenseItemParam>? = null) =
        CreateExpenseRpcRequest(
            groupId = "g", title = "T", description = "", amount = BigDecimal("100.00"), currency = "PLN",
            paidBy = "a", splitMethod = "itemized", category = "Inne",
            splits = listOf(CreateExpenseSplitParam("a", BigDecimal("100.00"), shareAdjustment = BigDecimal("-5.00"))),
            payers = payers, items = items
        )

    @Test
    fun singlePayerRequest_omitsPayersAndItems() {
        val json = JsonParser.parseString(gson.toJson(request())).asJsonObject
        assertFalse(json.has("p_payers"))
        assertFalse(json.has("p_items"))
        assertEquals("-5.00", json.getAsJsonArray("p_splits")[0].asJsonObject.get("share_adjustment").asString)
    }

    @Test
    fun payersAndItems_useRpcFieldNames() {
        val json = JsonParser.parseString(
            gson.toJson(
                request(
                    payers = listOf(CreateExpensePayerParam("a", BigDecimal("60.00")), CreateExpensePayerParam("b", BigDecimal("40.00"))),
                    items = listOf(CreateExpenseItemParam("Pizza", BigDecimal("100.00"), listOf("a", "b")))
                )
            )
        ).asJsonObject

        val payer = json.getAsJsonArray("p_payers")[1].asJsonObject
        assertEquals(setOf("user_id", "amount"), payer.keySet())
        assertEquals("b", payer.get("user_id").asString)
        assertEquals("40.00", payer.get("amount").asString)

        val item = json.getAsJsonArray("p_items")[0].asJsonObject
        assertEquals(setOf("name", "amount", "user_ids"), item.keySet())
        assertEquals(listOf("a", "b"), item.getAsJsonArray("user_ids").map { it.asString })
    }

    @Test
    fun expenseDto_parsesEmbeddedPayersAndItems() {
        val dto = gson.fromJson(
            """
            {"id":"e","group_id":"g","paid_by":"a","title":"T","amount":100,
             "items":[{"name":"Pizza","amount":100,"user_ids":["a","b"]}],
             "expense_payers":[{"expense_id":"e","user_id":"a","amount":60},{"expense_id":"e","user_id":"b","amount":"40.00"}],
             "expense_splits":[{"expense_id":"e","user_id":"a","share_amount":50,"share_adjustment":-5}]}
            """.trimIndent(),
            ExpenseDto::class.java
        )
        assertEquals(listOf("a", "b"), dto.payers?.map { it.userId })
        assertEquals(0, BigDecimal("40").compareTo(dto.payers!![1].amount))
        assertEquals("Pizza", dto.items?.single()?.name)
        assertEquals(listOf("a", "b"), dto.items?.single()?.userIds)
        assertEquals(0, BigDecimal("-5").compareTo(dto.splits!!.single().shareAdjustment))
    }

    @Test
    fun expenseDto_withoutPayersOrItems_hasNulls() {
        val dto = gson.fromJson("""{"id":"e","group_id":"g","paid_by":"a","title":"T","amount":1}""", ExpenseDto::class.java)
        assertNull(dto.payers)
        assertNull(dto.items)
    }

    @Test
    fun groupSplitRuleDto_roundTripsSnakeCaseAndShares() {
        val dto = GroupSplitRuleDto(groupId = "g", splitMethod = "percent", shares = mapOf("a" to BigDecimal("40"), "b" to BigDecimal("60")))
        val json = JsonParser.parseString(gson.toJson(dto)).asJsonObject
        assertEquals(setOf("group_id", "split_method", "shares"), json.keySet())
        assertEquals("40", json.getAsJsonObject("shares").get("a").asString)

        val parsed = gson.fromJson("""{"group_id":"g","split_method":"shares","shares":{"a":2,"b":1.5},"updated_at":"x"}""", GroupSplitRuleDto::class.java)
        assertEquals("shares", parsed.splitMethod)
        assertEquals(0, BigDecimal("1.5").compareTo(parsed.shares["b"]))
    }
}
