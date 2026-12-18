package com.yugentech.neev.export

import com.yugentech.neev.data.MoneyEntry
import com.yugentech.neev.data.MoneyType
import com.yugentech.neev.data.Party
import com.yugentech.neev.data.PartyType
import com.yugentech.neev.data.Project
import com.yugentech.neev.data.Worker
import com.yugentech.neev.logic.ProjectData
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CsvExportTest {
    private val day = LocalDate.of(2026, 12, 16)
    private val project = Project(id = "p", name = "Villa")
    private val party = Party(id = "s", name = "Shree Cement", type = PartyType.SUPPLIER)
    private val worker = Worker(id = "w", projectId = "p", name = "Ravi", dailyWage = 80_000)

    private fun entry(
        type: MoneyType,
        amount: Long,
        date: LocalDate = day,
        partyId: String? = "s",
        workerId: String? = null,
        note: String = "",
        projectId: String = "p",
        createdAt: Long = 0
    ) = MoneyEntry(
        projectId = projectId, type = type, amount = amount, date = date,
        partyId = partyId, workerId = workerId, note = note, createdAt = createdAt
    )

    private fun rows(csv: String) = csv.removeSuffix("\r\n").split("\r\n")

    @Test
    fun amountsArePlainRupeesWithTwoDecimals() {
        assertEquals("1250.00", 125_000L.asCsvAmount())
        assertEquals("0.05", 5L.asCsvAmount())
        assertEquals("0.00", 0L.asCsvAmount())
        assertEquals("-99.50", (-9_950L).asCsvAmount())
        assertEquals("1234567.89", 123_456_789L.asCsvAmount())
    }

    @Test
    fun quotesCommasQuotesAndLineBreaks() {
        assertEquals("plain", quote("plain"))
        assertEquals("\"a, b\"", quote("a, b"))
        assertEquals("\"say \"\"hi\"\"\"", quote("say \"hi\""))
        assertEquals("\"two\nlines\"", quote("two\nlines"))
        assertEquals("\"two\r\nlines\"", quote("two\r\nlines"))
    }

    @Test
    fun userTextCannotStartAFormula() {
        assertEquals("'=SUM(A1:A9)", text("=SUM(A1:A9)"))
        assertEquals("'+91 98765", text("+91 98765"))
        assertEquals("'-advance", text("-advance"))
        assertEquals("'@cmd", text("@cmd"))
        assertEquals("cement = 50 bags", text("cement = 50 bags"))
        assertEquals("", text(""))
    }

    @Test
    fun moneyCsvListsEntriesOldestFirstWithNames() {
        val data = ProjectData(
            project = project,
            parties = listOf(party),
            workers = listOf(worker),
            money = listOf(
                entry(MoneyType.WAGE, 50_000, partyId = null, workerId = "w", createdAt = 2),
                entry(MoneyType.PURCHASE_BILL, 1_250_050, date = day.minusDays(1), note = "OPC, 50 bags")
            )
        )
        assertEquals(
            listOf(
                "Date,Type,Name,Note,Amount",
                "2026-12-15,Material bill,Shree Cement,\"OPC, 50 bags\",12500.50",
                "2026-12-16,Wage payment,Ravi,,500.00"
            ),
            rows(moneyCsv(data))
        )
    }

    @Test
    fun moneyCsvKeepsFormulaTextSafeButAmountsNumeric() {
        val data = ProjectData(
            project = project,
            parties = listOf(party.copy(name = "=HYPERLINK(\"x\")")),
            money = listOf(entry(MoneyType.EXPENSE, 1_000, note = "-cash"))
        )
        assertEquals(
            "2026-12-16,Site expense,\"'=HYPERLINK(\"\"x\"\")\",'-cash,10.00",
            rows(moneyCsv(data))[1]
        )
    }

    @Test
    fun partyStatementRunsTheBalanceOldestFirst() {
        val entries = listOf(
            entry(MoneyType.PAID, 300_000, date = day, createdAt = 1),
            entry(MoneyType.PURCHASE_BILL, 500_000, date = day.minusDays(2), projectId = "q"),
            entry(MoneyType.PAID, 100_000, date = day, createdAt = 2),
            entry(MoneyType.RECEIVED, 999, partyId = "other")
        )
        assertEquals(
            listOf(
                "Date,Project,Type,Note,Amount,Balance",
                "2026-12-14,Tower,Material bill,,5000.00,-5000.00",
                "2026-12-16,Villa,Payment out,,3000.00,-2000.00",
                "2026-12-16,Villa,Payment out,,1000.00,-1000.00"
            ),
            rows(partyStatementCsv(party, entries, mapOf("p" to "Villa", "q" to "Tower")))
        )
    }

    @Test
    fun emptyStatementHasOnlyTheHeader() {
        assertEquals(listOf("Date,Project,Type,Note,Amount,Balance"), rows(partyStatementCsv(party, emptyList(), emptyMap())))
    }
}
