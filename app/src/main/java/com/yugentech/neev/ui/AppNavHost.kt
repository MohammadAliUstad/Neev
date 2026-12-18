package com.yugentech.neev.ui

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.yugentech.neev.data.BillType
import com.yugentech.neev.ui.backup.BackupScreen
import com.yugentech.neev.ui.bills.BillFormScreen
import com.yugentech.neev.ui.bills.BillScreen
import com.yugentech.neev.ui.bills.BillsScreen
import com.yugentech.neev.ui.parties.PartiesScreen
import com.yugentech.neev.ui.parties.PartyScreen
import com.yugentech.neev.ui.project.PhotoScreen
import com.yugentech.neev.ui.project.PhotosScreen
import com.yugentech.neev.ui.project.ProjectScreen
import com.yugentech.neev.ui.project.ReportScreen
import com.yugentech.neev.ui.projects.ProjectsScreen
import com.yugentech.neev.ui.shared.LocalScreenScope
import com.yugentech.neev.ui.shared.LocalSharedScope
import com.yugentech.neev.ui.theme.InSection
import com.yugentech.neev.ui.theme.Neev
import com.yugentech.neev.ui.theme.Section

private val NavBackStackEntry.itemId: String get() = requireNotNull(arguments?.getString("id"))
private val NavBackStackEntry.billId: String? get() = arguments?.getString("billId")

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppNavHost() {
    val nav = rememberNavController()
    val back: () -> Unit = { nav.navigateUp() }
    // Only from a settled screen, so a double tap doesn't open the next one twice.
    val open: (String) -> Unit = { route ->
        if (nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) nav.navigate(route)
    }
    // The new bill takes the place of the form it was written on.
    val showSaved: (NavBackStackEntry, String) -> Unit = { form, billId ->
        nav.navigate("bill/${form.itemId}/$billId") { popUpTo(form.destination.id) { inclusive = true } }
    }
    SharedTransitionLayout(Modifier.fillMaxSize().background(Neev.colors.paper)) {
        CompositionLocalProvider(LocalSharedScope provides this) {
            NavHost(
                navController = nav,
                startDestination = "projects",
                enterTransition = { slideInHorizontally { it / 8 } + fadeIn() },
                exitTransition = { slideOutHorizontally { -it / 8 } + fadeOut() },
                popEnterTransition = { slideInHorizontally { -it / 8 } + fadeIn() },
                popExitTransition = { slideOutHorizontally { it / 8 } + fadeOut() }
            ) {
                screen("projects", Section.OVERVIEW) {
                    ProjectsScreen(
                        onOpenProject = { open("project/$it") },
                        onOpenParties = { open("parties") },
                        onOpenBackup = { open("backup") }
                    )
                }
                screen("backup", Section.OVERVIEW) { BackupScreen(onBack = back) }
                screen("parties", Section.PARTIES) { PartiesScreen(onBack = back, onOpenParty = { open("party/$it") }) }
                screen("party/{id}", Section.PARTIES) { PartyScreen(partyId = it.itemId, onBack = back) }
                screen("project/{id}", Section.OVERVIEW) { entry ->
                    ProjectScreen(
                        projectId = entry.itemId,
                        onBack = back,
                        onOpenReport = { open("report/${entry.itemId}") },
                        onOpenPhotos = { open("photos/${entry.itemId}") },
                        onOpenBills = { open("bills/${entry.itemId}") },
                        onOpenBill = { open("bill/${entry.itemId}/$it") }
                    )
                }
                screen("bills/{id}", Section.MONEY) { entry ->
                    BillsScreen(
                        entry.itemId,
                        onBack = back,
                        onOpenBill = { open("bill/${entry.itemId}/$it") },
                        onNewBill = { open("newBill/${entry.itemId}/${it.name}") }
                    )
                }
                screen("bill/{id}/{billId}", Section.MONEY) { entry ->
                    val ids = "${entry.itemId}/${entry.billId}"
                    BillScreen(
                        entry.itemId,
                        requireNotNull(entry.billId),
                        onBack = back,
                        onEdit = { open("editBill/$ids") },
                        onMakeInvoice = { open("billToInvoice/$ids") },
                        onOpenBill = { open("bill/${entry.itemId}/$it") }
                    )
                }
                screen("newBill/{id}/{type}", Section.MONEY) { entry ->
                    val type = BillType.valueOf(requireNotNull(entry.arguments?.getString("type")))
                    BillFormScreen(
                        entry.itemId, type, billId = null, asInvoice = false,
                        onBack = back, onSaved = { showSaved(entry, it) }
                    )
                }
                screen("editBill/{id}/{billId}", Section.MONEY) { entry ->
                    BillFormScreen(
                        entry.itemId, type = null, billId = entry.billId, asInvoice = false,
                        onBack = back, onSaved = { back() }
                    )
                }
                screen("billToInvoice/{id}/{billId}", Section.MONEY) { entry ->
                    BillFormScreen(
                        entry.itemId, type = null, billId = entry.billId, asInvoice = true,
                        onBack = back, onSaved = { showSaved(entry, it) }
                    )
                }
                screen("report/{id}", Section.REPORTS) { entry ->
                    ReportScreen(entry.itemId, onBack = back, onOpenPhoto = { open("photo/${entry.itemId}/$it") })
                }
                screen("photos/{id}", Section.REPORTS) { entry ->
                    PhotosScreen(entry.itemId, onBack = back, onOpenPhoto = { open("photo/${entry.itemId}/$it") })
                }
                screen("photo/{id}/{photoId}", Section.REPORTS) { entry ->
                    PhotoScreen(
                        projectId = entry.itemId,
                        photoId = requireNotNull(entry.arguments?.getString("photoId")),
                        onBack = back
                    )
                }
            }
        }
    }
}

/** A destination in the colour of its section, whose content can share text with the screen before it. */
private fun NavGraphBuilder.screen(
    route: String,
    section: Section,
    content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit
) = composable(route) { entry ->
    CompositionLocalProvider(LocalScreenScope provides this) { InSection(section) { content(entry) } }
}
