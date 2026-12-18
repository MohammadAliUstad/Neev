package com.yugentech.neev.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GstTest {
    private val day = LocalDate.of(2026, 12, 17)
    private val seller = BillParty("Neev Builders", "Bengaluru", gstin = "29AAGCB7383J1Z4")
    private val buyer = BillParty("Ravi Kumar", "Mysuru", stateCode = "29")
    private val cement = LineItem("OPC cement", "2523", quantity = 50.0, unit = "bags", rate = 42_000, gstPercent = 28.0)
    private val labour = LineItem("Labour", "9954", quantity = 1.0, unit = "nos", rate = 1_234_567, gstPercent = 18.0)

    private fun bill(
        items: List<LineItem> = listOf(cement, labour),
        from: BillParty = seller,
        placeOfSupply: String = buyer.stateCode
    ) = BillDocument(
        kind = BillKind.INVOICE, number = "INV/26-27/001", date = day,
        seller = from, buyer = buyer, placeOfSupply = placeOfSupply, items = items
    )

    @Test
    fun lineValueIsQuantityTimesRateToThePaisa() {
        assertEquals(2_100_000L, cement.taxable)
        assertEquals(83_333L, LineItem("Sand", quantity = 2.5, rate = 33_333).taxable)
    }

    @Test
    fun sameStateSplitsTaxIntoEqualHalvesPerRate() {
        val totals = bill().totals()
        assertEquals(listOf(18.0, 28.0), totals.groups.map { it.percent })
        val (eighteen, twentyEight) = totals.groups
        assertEquals(111_111L, eighteen.cgst)
        assertEquals(111_111L, eighteen.sgst)
        assertEquals(294_000L, twentyEight.cgst)
        assertEquals(294_000L, twentyEight.sgst)
        assertEquals(0L, totals.igst)
        assertEquals(3_334_567L, totals.taxable)
        assertEquals(4_144_789L, totals.beforeRounding)
        assertEquals(11L, totals.roundOff)
        assertEquals(4_144_800L, totals.total)
    }

    @Test
    fun otherStateChargesIgst() {
        val totals = bill(placeOfSupply = "33").totals()
        assertEquals(0L, totals.cgst)
        assertEquals(0L, totals.sgst)
        assertEquals(222_222L + 588_000L, totals.igst)
        assertTrue(bill(placeOfSupply = "33").interState)
    }

    @Test
    fun siteStateDecidesTheTaxNotTheBuyersState() {
        // Seller and buyer in Karnataka, building in Maharashtra: place of supply is the site.
        assertTrue(bill(placeOfSupply = "27").interState)
        assertFalse(bill().interState)
    }

    @Test
    fun unionTerritoryWithoutLegislatureUsesUtgst() {
        assertEquals("UTGST", bill(from = seller.copy(gstin = "04AAPFU0939F1Z3", stateCode = "04"), placeOfSupply = "04").stateTaxLabel)
        assertEquals("SGST", bill(placeOfSupply = "07").stateTaxLabel)
    }

    @Test
    fun unregisteredSellerChargesNoTaxAndIssuesNoTaxInvoice() {
        val plain = bill(from = seller.copy(gstin = "", stateCode = "29"))
        val totals = plain.totals()
        assertFalse(plain.charged)
        assertEquals("Invoice", plain.title)
        assertEquals(0L, totals.tax)
        assertEquals(3_334_567L, totals.taxable)
        assertEquals(3_334_600L, totals.total)
        assertEquals("Tax Invoice", bill().title)
        assertEquals("Quotation", bill().copy(kind = BillKind.QUOTATION).title)
    }

    @Test
    fun grandTotalRoundsToTheNearestRupee() {
        assertEquals(10_000L, roundToRupee(10_049))
        assertEquals(10_100L, roundToRupee(10_050))
        val totals = bill(items = listOf(LineItem("Paint", quantity = 1.0, rate = 10_049, gstPercent = 0.0))).totals()
        assertEquals(-49L, totals.roundOff)
        assertEquals(10_000L, totals.total)
    }

    @Test
    fun gstinNeedsItsShapeStateAndCheckCharacter() {
        assertTrue(isValidGstin("27AAPFU0939F1ZV"))
        assertTrue(isValidGstin("29AAGCB7383J1Z4"))
        assertFalse(isValidGstin("27AAPFU0939F1ZW"))
        assertFalse(isValidGstin("27aapfu0939f1zv"))
        assertTrue(isValidGstin(normalizeGstin(" 27aapfu0939f1zv ")))
        assertFalse(isValidGstin("99AAPFU0939F1ZK")) // right check character, but 99 is not a state
        assertFalse(isValidGstin("27AAPFU0939F1Z"))
        assertEquals('V', gstinCheckChar("27AAPFU0939F1Z"))
    }

    @Test
    fun billNumberFollowsRule46() {
        assertTrue(isValidBillNumber("INV/2026-27/001"))
        assertFalse(isValidBillNumber("INV/2026-27/00001"))
        assertFalse(isValidBillNumber("INV 1"))
        assertFalse(isValidBillNumber(""))
    }

    @Test
    fun amountsInIndianWords() {
        assertEquals("Rupees Zero Only", 0L.inWords())
        assertEquals("Rupees One Only", 100L.inWords())
        assertEquals("Rupees One Lakh Twenty-Five Thousand Only", 12_500_000L.inWords())
        assertEquals(
            "Rupees Twelve Crore Thirty-Four Lakh Fifty-Six Thousand Seven Hundred Eighty-Nine and Fifty Paise Only",
            12_345_678_950L.inWords()
        )
        assertEquals("Rupees One Hundred Fifty Crore Only", (150L * 1_00_00_000 * 100).inWords())
        assertEquals("Rupees Forty-One Thousand Four Hundred Forty-Eight Only", 4_144_800L.inWords())
    }

    @Test
    fun grandTotalIsTheRoundedAmountPayable() {
        assertEquals(4_144_800L, bill().grandTotal())
    }

    @Test
    fun financialYearRunsFromApril() {
        assertEquals("2026-27", financialYear(LocalDate.of(2026, 12, 17)))
        assertEquals("2025-26", financialYear(LocalDate.of(2026, 3, 31)))
        assertEquals("2026-27", financialYear(LocalDate.of(2026, 4, 1)))
        assertEquals("2099-00", financialYear(LocalDate.of(2099, 4, 1)))
    }

    @Test
    fun amountsAndRatesAsWrittenOnTheBill() {
        assertEquals("1,25,000.00", 12_500_000L.asBillAmount())
        assertEquals("-0.40", (-40L).asBillAmount())
        assertEquals("18%", 18.0.asRateText())
        assertEquals("2.5%", 2.5.asRateText())
    }
}
