package com.yugentech.neev.ui.parties

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.yugentech.neev.data.MoneyEntry
import com.yugentech.neev.data.Party
import com.yugentech.neev.data.PartyType
import com.yugentech.neev.data.SiteRepository
import com.yugentech.neev.export.partyStatementCsv
import com.yugentech.neev.logic.asRupees
import com.yugentech.neev.logic.asText
import com.yugentech.neev.logic.partyEffect
import com.yugentech.neev.ui.shared.AppBar
import com.yugentech.neev.ui.shared.Avatar
import com.yugentech.neev.ui.shared.BarButton
import com.yugentech.neev.ui.shared.Choices
import com.yugentech.neev.ui.shared.EmptyNote
import com.yugentech.neev.ui.shared.FormSheet
import com.yugentech.neev.ui.shared.GstFields
import com.yugentech.neev.ui.shared.HeaderFacts
import com.yugentech.neev.ui.shared.HeaderFigure
import com.yugentech.neev.ui.shared.LedgerRow
import com.yugentech.neev.ui.shared.Masthead
import com.yugentech.neev.ui.shared.PageMargin
import com.yugentech.neev.ui.shared.PageTitle
import com.yugentech.neev.ui.shared.QuietButton
import com.yugentech.neev.ui.shared.SectionHeader
import com.yugentech.neev.ui.shared.TextInput
import com.yugentech.neev.ui.shared.dial
import com.yugentech.neev.ui.shared.isGstinOrEmpty
import com.yugentech.neev.ui.shared.onSheet
import com.yugentech.neev.ui.shared.shareCsv
import com.yugentech.neev.ui.shared.sharedText
import com.yugentech.neev.ui.theme.Neev
import kotlin.math.abs
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

/** A party with its entries from every project, newest first. */
data class PartyAccount(
    val party: Party,
    val entries: List<MoneyEntry>,
    val projectNames: Map<String, String>,
    /** False while an entry or bill names the party. */
    val canDelete: Boolean
) {
    val balance: Long = entries.sumOf { it.partyEffect }

    val balanceText: String
        get() = when {
            balance > 0 -> "Owes you ${balance.asRupees()}"
            balance < 0 -> "You owe ${abs(balance).asRupees()}"
            else -> "Settled"
        }
}

class PartiesViewModel(private val repository: SiteRepository) : ViewModel() {

    val accounts: StateFlow<List<PartyAccount>?> = combine(
        repository.dao.parties(), repository.dao.allMoney(), repository.dao.projects(), repository.bills.billedPartyIds()
    ) { parties, money, projects, billed ->
        val byParty = money.groupBy { it.partyId }
        val names = projects.associate { it.id to it.name }
        parties.map {
            val entries = byParty[it.id].orEmpty()
            PartyAccount(it, entries, names, canDelete = entries.isEmpty() && it.id !in billed)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(party: Party) {
        viewModelScope.launch { repository.dao.save(party) }
    }

    /** [onDone] gets false when entries still name the party, and so it was kept. */
    fun delete(party: Party, onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(repository.dao.deletePartyIfUnused(party)) }
    }
}

@Composable
fun PartiesScreen(
    onBack: () -> Unit,
    onOpenParty: (String) -> Unit,
    viewModel: PartiesViewModel = koinViewModel()
) {
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = { AppBar("", onBack) { BarButton("Add party") { adding = true } } }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            val list = accounts.orEmpty()
            item { PageTitle("Your", "Parties") }
            item {
                Masthead {
                    HeaderFacts(
                        "To collect" to list.sumOf { it.balance.coerceAtLeast(0) }.asRupees(),
                        "To pay" to list.sumOf { (-it.balance).coerceAtLeast(0) }.asRupees(),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
            item { SectionHeader("Accounts") }
            if (accounts?.isEmpty() == true) {
                item { EmptyNote("Add clients, suppliers and subcontractors to track who owes what.") }
            }
            itemsIndexed(list, key = { _, account -> account.party.id }) { index, account ->
                LedgerRow(
                    title = account.party.name,
                    figure = account.balanceText,
                    modifier = Modifier.animateItem().onSheet(index, list.size),
                    detail = account.party.type.label,
                    figureColor = balanceColor(account.balance),
                    leading = { Avatar(account.party.name) },
                    titleModifier = Modifier.sharedText("party/${account.party.id}"),
                    onClick = { onOpenParty(account.party.id) }
                )
            }
        }
    }
    if (adding) PartyForm(null, onSave = viewModel::save, onDismiss = { adding = false })
}

@Composable
private fun balanceColor(balance: Long): Color = when {
    balance > 0 -> Neev.colors.settled
    balance < 0 -> Neev.colors.oxide
    else -> Neev.colors.inkSoft
}

@Composable
fun PartyScreen(partyId: String, onBack: () -> Unit, viewModel: PartiesViewModel = koinViewModel()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val account = accounts?.firstOrNull { it.party.id == partyId }
    var editing by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            AppBar("", onBack) {
                BarButton("Edit", enabled = account != null) { editing = true }
            }
        }
    ) { padding ->
        if (account != null) {
            val party = account.party
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
                item { PageTitle(party.type.label, party.name, Modifier.sharedText("party/$partyId")) }
                item {
                    Masthead {
                        HeaderFigure("Balance", Modifier.padding(horizontal = PageMargin)) {
                            Text(account.balanceText, style = MaterialTheme.typography.headlineLarge)
                        }
                    }
                }
                item {
                    Row(Modifier.padding(horizontal = 8.dp)) {
                        if (party.phone.isNotBlank()) {
                            QuietButton("Call ${party.phone}") { context.dial(party.phone) }
                        }
                        if (account.entries.isNotEmpty()) {
                            QuietButton("Share statement") {
                                scope.launch {
                                    val csv = partyStatementCsv(party, account.entries, account.projectNames)
                                    context.shareCsv(csv, "${party.name} statement")
                                }
                            }
                        }
                    }
                }
                item { SectionHeader("Entries") }
                if (account.entries.isEmpty()) item { EmptyNote("Entries you add for this party in a project show here.") }
                itemsIndexed(account.entries, key = { _, entry -> entry.id }) { index, entry ->
                    LedgerRow(
                        title = entry.type.label,
                        figure = entry.amount.asRupees(),
                        modifier = Modifier.onSheet(index, account.entries.size),
                        detail = listOf(entry.date.asText(), account.projectNames[entry.projectId].orEmpty(), entry.note)
                            .filter { it.isNotBlank() }.joinToString(" · ")
                    )
                }
            }
        }
    }
    if (editing && account != null) {
        // A party with entries stays, or those entries would lose their name.
        val delete: (() -> Unit)? =
            if (account.canDelete) ({ viewModel.delete(account.party) { deleted -> if (deleted) onBack() } }) else null
        PartyForm(account.party, onSave = viewModel::save, onDismiss = { editing = false }, onDelete = delete)
    }
}

@Composable
fun PartyForm(party: Party?, onSave: (Party) -> Unit, onDismiss: () -> Unit, onDelete: (() -> Unit)? = null) {
    var name by rememberSaveable { mutableStateOf(party?.name.orEmpty()) }
    var phone by rememberSaveable { mutableStateOf(party?.phone.orEmpty()) }
    var type by rememberSaveable { mutableStateOf(party?.type ?: PartyType.SUPPLIER) }
    var address by rememberSaveable { mutableStateOf(party?.address.orEmpty()) }
    var gstin by rememberSaveable { mutableStateOf(party?.gstin.orEmpty()) }
    var state by rememberSaveable { mutableStateOf(party?.state) }
    FormSheet(
        title = if (party == null) "Add party" else "Edit party",
        canSave = name.isNotBlank() && isGstinOrEmpty(gstin),
        onSave = { close ->
            onSave(
                (party ?: Party(name = "")).copy(
                    name = name.trim(), phone = phone.trim(), type = type,
                    address = address.trim(), gstin = gstin, state = state
                )
            )
            close()
        },
        onDismiss = onDismiss,
        onDelete = onDelete
    ) {
        TextInput(name, { name = it }, "Name")
        TextInput(phone, { phone = it }, "Phone", KeyboardType.Phone)
        Choices(PartyType.entries, type, { it.label }) { type = it }
        TextInput(address, { address = it }, "Address, for bills", singleLine = false)
        GstFields(gstin, state, { gstin = it }, { state = it })
    }
}
