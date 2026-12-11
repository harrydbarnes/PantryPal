package com.example.pantrypal

import com.example.pantrypal.data.entity.PriceHistoryEntity
import com.example.pantrypal.data.entity.ShoppingItemEntity
import com.example.pantrypal.ui.screens.trolleyEstimate
import com.example.pantrypal.util.normalizeShoppingName
import org.junit.Assert.assertEquals
import org.junit.Test

class TrolleyEstimateTest {
    @Test fun usesMostRecentCompatibleGbpPriceAndShowsPartialCoverage() {
        val milk = ShoppingItemEntity(name = "Milk", quantity = 500.0, unit = "ml")
        val sale = PriceHistoryEntity(normalizedItemName = "milk", displayName = "Milk", priceMinor = 151, unit = "l")
        val history = listOf(sale.copy(currencyCode = "USD"), sale.copy(unit = "pcs"),
            sale.copy(quantity = 0.0), sale, sale.copy(priceMinor = 200))
        assertEquals(76L to 1, trolleyEstimate(listOf(milk, milk.copy(name = "Tea")),
            mapOf(normalizeShoppingName(milk.name) to history)))
    }

    @Test fun unknownIsNotFree() {
        assertEquals(0L to 0, trolleyEstimate(listOf(ShoppingItemEntity(name = "Bread")), emptyMap()))
    }
}
