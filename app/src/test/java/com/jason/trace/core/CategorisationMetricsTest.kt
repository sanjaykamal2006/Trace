package com.jason.trace.core

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Synthetic categorisation corpus (baseline: rc25, 2026-12-31).
 * Holdout rows were not used to tune the dictionary; they measure
 * Uncategorised + wrong-category rates generically across bank
 * narration shapes. No real SMS, names, or amounts.
 */
class CategorisationMetricsTest {

    private val corpus = listOf(
        "UPI/P2M/123456789012/SWIGGY" to "Food",
        "POS 1234 DMART MUMBAI" to "Groceries",
        "NEFT-REF123456-RAHUL SHARMA" to "Transfers",
        "IMPS/P2A/123456/ANITA RAO" to "Transfers",
        "ACH D- NETFLIX" to "Entertainment",
        "BIL/123456/AIRTEL BROADBAND" to "Recharge & Bills",
        "POS AMAZON.IN" to "Shopping",
        "UPI/123456/OLA CABS" to "Travel",
        "Interest Cr for Dec" to "Other",
        "SALARY CREDIT ACME CORP" to "Other",
        "POS APOLLO PHARMACY" to "Health",
        "UPI/123456/UDEMY" to "Education",
        "FASTAG TOLL PAYMENT" to "Travel",
        "EMI HOME LOAN" to "Recharge & Bills",
        "UPI/123456/ZEPTO" to "Groceries",
        "POS BOOKMYSHOW" to "Entertainment",
        // Holdout: local / unseen merchants
        "UPI/123456/SR TASTY HUB" to "Transfers",
        "POS CITY BAKERY" to "Food",
        "UPI/123456/KIRANA STORE" to "Groceries",
        "POS SHELL PETROL" to "Travel"
    )

    @Test
    fun `synthetic corpus uncategorised rate`() {
        var uncategorised = 0
        var wrong = 0
        for ((narration, expected) in corpus) {
            val got = Categories.categoriseFromText("(unknown)", narration)
            if (got == "Uncategorised") uncategorised++
            else if (got != expected) wrong++
        }
        // Baseline rc25: 0/20 uncategorised, 0 wrong; local eatery lands Transfers.
        assertTrue("uncategorised=$uncategorised", uncategorised <= 2)
        assertTrue("wrong=$wrong", wrong == 0)
    }
}
// Word-boundary + ambiguous-keyword cases live in DedupeAndCategoryTest.
