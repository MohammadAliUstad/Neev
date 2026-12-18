package com.yugentech.neev.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

enum class BillSaved { SAVED, NUMBER_TAKEN, CANCELLED }

@Dao
interface BillDao {
    /** Null until the user fills in their business details. */
    @Query("SELECT * FROM business WHERE id = 1")
    fun business(): Flow<Business?>

    @Upsert suspend fun save(business: Business)

    @Transaction
    @Query("SELECT * FROM bills WHERE projectId = :projectId ORDER BY date DESC, createdAt DESC")
    fun bills(projectId: String): Flow<List<BillWithItems>>

    @Query("SELECT DISTINCT partyId FROM bills")
    fun billedPartyIds(): Flow<List<String>>

    @Query("SELECT number FROM bills WHERE type = :type AND financialYear = :financialYear")
    suspend fun numbers(type: BillType, financialYear: Int): List<String>

    @Query(
        "SELECT COUNT(*) FROM bills WHERE type = :type AND financialYear = :financialYear " +
            "AND number = :number COLLATE NOCASE AND id != :billId"
    )
    suspend fun sameNumberCount(type: BillType, financialYear: Int, number: String, billId: String): Int

    @Query("SELECT cancelled FROM bills WHERE id = :billId")
    suspend fun isCancelled(billId: String): Boolean?

    @Query("UPDATE bills SET cancelled = 1 WHERE id = :billId AND type = 'INVOICE'")
    suspend fun markCancelled(billId: String): Int

    @Upsert suspend fun saveBill(bill: Bill)
    @Delete suspend fun deleteBill(bill: Bill)

    @Insert suspend fun insertItems(items: List<BillItem>)

    @Query("DELETE FROM bill_items WHERE billId = :billId")
    suspend fun deleteItems(billId: String)

    @Query("SELECT * FROM money WHERE billId = :billId LIMIT 1")
    suspend fun moneyFor(billId: String): MoneyEntry?

    @Query("DELETE FROM money WHERE billId = :billId")
    suspend fun deleteMoneyFor(billId: String)

    @Upsert suspend fun saveMoney(entry: MoneyEntry)

    /**
     * Saves a bill with its items, and for an invoice the money entry for [total] paise, of which [tax]
     * is GST, all together. Nothing is saved when the number is already used in that financial year, or
     * when the bill was cancelled.
     */
    @Transaction
    suspend fun save(bill: Bill, items: List<BillItem>, total: Long, tax: Long): BillSaved {
        val dated = bill.copy(financialYear = bill.date.financialYear)
        if (isCancelled(dated.id) == true) return BillSaved.CANCELLED
        if (sameNumberCount(dated.type, dated.financialYear, dated.number, dated.id) > 0) return BillSaved.NUMBER_TAKEN
        saveBill(dated)
        deleteItems(dated.id)
        insertItems(items.mapIndexed { index, item -> item.copy(id = newId(), billId = dated.id, position = index) })
        if (dated.type == BillType.INVOICE) {
            val entry = moneyFor(dated.id)
                ?: MoneyEntry(projectId = dated.projectId, type = MoneyType.SALES_INVOICE, amount = total, date = dated.date)
            saveMoney(
                entry.copy(
                    amount = total, tax = tax, date = dated.date, partyId = dated.partyId,
                    billId = dated.id, note = dated.number
                )
            )
        }
        return BillSaved.SAVED
    }

    /** Keeps the invoice and its number, but takes it out of the accounts. */
    @Transaction
    suspend fun cancel(invoiceId: String) {
        if (markCancelled(invoiceId) > 0) deleteMoneyFor(invoiceId)
    }
}
