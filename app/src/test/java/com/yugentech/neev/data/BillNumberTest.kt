package com.yugentech.neev.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class BillNumberTest {
    private val day = LocalDate.of(2026, 12, 17)

    @Test
    fun financialYearStartsInApril() {
        assertEquals(2025, LocalDate.of(2026, 3, 31).financialYear)
        assertEquals(2026, LocalDate.of(2026, 4, 1).financialYear)
    }

    @Test
    fun firstNumberNamesTheYear() {
        assertEquals("INV/26-27/001", nextBillNumber(BillType.INVOICE, day, emptyList()))
        assertEquals("QTN/99-00/001", nextBillNumber(BillType.QUOTATION, LocalDate.of(2099, 5, 1), emptyList()))
    }

    @Test
    fun nextNumberFollowsTheHighest() {
        assertEquals("INV/26-27/010", nextBillNumber(BillType.INVOICE, day, listOf("INV/26-27/009", "INV/26-27/002")))
        assertEquals("INV/26-27/004", nextBillNumber(BillType.INVOICE, day, listOf("INV/26-27/003", "RA-2026")))
        assertEquals("A1000", nextBillNumber(BillType.INVOICE, day, listOf("A999", "draft")))
    }
}
