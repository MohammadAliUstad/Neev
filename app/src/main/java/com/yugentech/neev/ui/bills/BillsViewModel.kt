package com.yugentech.neev.ui.bills

import android.database.SQLException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yugentech.neev.data.Bill
import com.yugentech.neev.data.BillItem
import com.yugentech.neev.data.BillSaved
import com.yugentech.neev.data.BillType
import com.yugentech.neev.data.BillWithItems
import com.yugentech.neev.data.Business
import com.yugentech.neev.data.Party
import com.yugentech.neev.data.Project
import com.yugentech.neev.data.SiteRepository
import com.yugentech.neev.data.financialYear
import com.yugentech.neev.data.nextBillNumber
import com.yugentech.neev.logic.grandTotal
import com.yugentech.neev.logic.toDocument
import com.yugentech.neev.logic.totals
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** [business] is null until the user fills in their details. [bills] are newest first. */
data class BillsData(
    val project: Project,
    val parties: List<Party>,
    val business: Business?,
    val bills: List<BillWithItems>
)

class BillsViewModel(projectId: String, private val repository: SiteRepository) : ViewModel() {

    /** Null until the first load, and once the project is deleted. */
    val data: StateFlow<BillsData?> = combine(
        repository.dao.project(projectId), repository.dao.parties(),
        repository.bills.business(), repository.bills.bills(projectId)
    ) { project, parties, business, bills ->
        project?.let { BillsData(it, parties, business, bills) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = messageChannel.receiveAsFlow()

    private val savedId = MutableStateFlow<String?>(null)

    /** The bill just saved, until the form has moved on to it. Survives the phone being turned. */
    val savedBillId: StateFlow<String?> = savedId.asStateFlow()

    fun savedShown() {
        savedId.value = null
    }

    /** The number to suggest for a new bill on [date]. */
    suspend fun suggestNumber(type: BillType, date: LocalDate): String =
        nextBillNumber(type, date, repository.bills.numbers(type, date.financialYear))

    /** [onDone] gets false when nothing was saved. The reason is sent to [messages]. */
    fun save(bill: Bill, items: List<BillItem>, onDone: (Boolean) -> Unit): Unit = write(onError = { onDone(false) }) {
        val document = bill.toDocument(items)
        val result = repository.bills.save(bill, items, total = document.grandTotal(), tax = document.totals().tax)
        if (result == BillSaved.SAVED) savedId.value = bill.id
        onDone(result == BillSaved.SAVED)
        when (result) {
            BillSaved.SAVED -> Unit
            BillSaved.NUMBER_TAKEN -> messageChannel.send("Number ${bill.number} is already used this year. Choose another.")
            BillSaved.CANCELLED -> messageChannel.send("This invoice was cancelled, so it can't be changed.")
        }
    }

    /** For quotations only: an invoice is cancelled instead, because its number must stay on record. */
    fun deleteQuotation(quotation: Bill, onDone: () -> Unit) {
        if (quotation.type != BillType.QUOTATION) return
        write {
            repository.bills.deleteBill(quotation)
            onDone()
        }
    }

    fun cancelInvoice(invoice: Bill): Unit = write { repository.bills.cancel(invoice.id) }

    fun save(business: Business): Unit = write { repository.bills.save(business) }

    fun save(party: Party): Unit = write { repository.dao.save(party) }

    private fun write(onError: () -> Unit = {}, action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (_: SQLException) {
                onError()
                messageChannel.send("Couldn't save that. Please try again.")
            }
        }
    }
}
