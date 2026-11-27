@file:OptIn(ExperimentalMaterial3Api::class)

package za.ac.ufs.estate

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Session.prefs = getSharedPreferences("ufs_estate", MODE_PRIVATE)
        // Clear the old editable base URL from previously installed versions.
        Session.prefs.edit().remove("baseUrl").apply()
        setContent {
            UfsTheme { App() }
        }
    }
}

@Composable
fun App() {
    val nav = remember { NavState() }
    val ctx = LocalContext.current

    LaunchedEffect(Unit) {
        Session.onExpired = {
            toast(ctx, "Your session has ended. Please sign in again.")
            nav.root(Screen.Login)
        }
    }

    BackHandler(enabled = nav.canGoBack) { nav.back() }

    // Pop-up notifications: poll the website every 45 seconds and show new ones as toasts.
    LaunchedEffect(Session.token) {
        if (Session.token == null) return@LaunchedEffect
        while (true) {
            try {
                val popups = Api.get("notifications/popups").arr().objs()
                popups.forEach { toast(ctx, it.s("message")) }
                Session.unread = Api.get("notifications/unread-count").obj().i("count")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // ignore: the next poll will try again
            }
            delay(45_000)
        }
    }

    Frame(nav) { padding -> Box(Modifier.padding(padding).fillMaxSize()) { Route(nav) } }
}

@Composable
fun Frame(nav: NavState, content: @Composable (PaddingValues) -> Unit) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val items = menuFor()

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Box(Modifier.fillMaxWidth().height(110.dp).background(Maroon)) {
                        Column(Modifier.padding(16.dp).align(Alignment.BottomStart)) {
                            Text("UFS QwaQwa Estate", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(
                                if (Session.isLoggedIn) (Session.user?.s("name") ?: "") + " - " +
                                    (if (Session.isAdmin) "Agent Head" else if (Session.role == "FinancialOfficer") "Financial Officer" else "Customer")
                                else "Not signed in",
                                color = Color(0xFFF0D8DD), fontSize = 13.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    items.forEach { (label, target) ->
                        NavigationDrawerItem(
                            label = { Text(label, fontWeight = FontWeight.SemiBold) },
                            selected = false,
                            onClick = { scope.launch { drawer.close() }; nav.root(target) },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                    }
                    if (Session.isLoggedIn) {
                        NavigationDrawerItem(
                            label = { Text("Log out", color = DangerRed, fontWeight = FontWeight.Bold) },
                            selected = false,
                            onClick = {
                                scope.launch { drawer.close() }
                                logout(nav)
                                toast(ctx, "You have been signed out.")
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                    }
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(titleOf(nav.current), fontWeight = FontWeight.Bold, maxLines = 1) },
                    navigationIcon = {
                        if (nav.canGoBack) IconButton(onClick = { nav.back() }) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
                        else IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Filled.Menu, contentDescription = "Menu") }
                    },
                    actions = {
                        if (Session.isLoggedIn) {
                            IconButton(onClick = { nav.go(Screen.Notifications) }) {
                                Box {
                                    Icon(Icons.Filled.Notifications, contentDescription = "Notifications")
                                    if (Session.unread > 0) {
                                        Box(
                                            Modifier.align(Alignment.TopEnd).clip(CircleShape).background(Gold).padding(horizontal = 4.dp)
                                        ) { Text(if (Session.unread > 99) "99+" else Session.unread.toString(), fontSize = 10.sp, color = Color.Black, fontWeight = FontWeight.Bold) }
                                    }
                                }
                            }
                        }
                        if (nav.canGoBack) IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Filled.Menu, contentDescription = "Menu") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Maroon, titleContentColor = Color.White, navigationIconContentColor = Color.White, actionIconContentColor = Color.White
                    )
                )
            },
            content = content
        )
    }
}

fun logout(nav: NavState) {
    val token = Session.token
    if (token != null) Api.revokeInBackground(token)
    Session.signOut()
    nav.root(Screen.Home)
}

@Composable
fun Route(nav: NavState) {
    when (val s = nav.current) {
        is Screen.Home -> HomeScreen(nav)
        is Screen.Login -> LoginScreen(nav)
        is Screen.Register -> RegisterScreen(nav)
        is Screen.ForgotPassword -> ForgotPasswordScreen(nav)
        is Screen.CompleteReset -> CompleteResetScreen(nav)
        is Screen.Browse -> BrowseScreen(nav)
        is Screen.AccommodationDetails -> AccommodationDetailsScreen(nav, s.id)
        is Screen.Rates -> RatesScreen()
        is Screen.CustomerHome -> CustomerHomeScreen(nav)
        is Screen.Profile -> ProfileScreen(nav)
        is Screen.ChangePassword -> ChangePasswordScreen(nav)
        is Screen.Applications -> ApplicationsScreen(nav)
        is Screen.Apply -> ApplyScreen(nav, s.roomId)
        is Screen.Pay -> PayScreen(nav)
        is Screen.Electricity -> ElectricityScreen(nav)
        is Screen.History -> HistoryScreen(nav)
        is Screen.Receipt -> ReceiptScreen(nav, s.id, s.staff)
        is Screen.Maintenance -> MaintenanceScreen(nav)
        is Screen.ReportProblem -> ReportProblemScreen(nav)
        is Screen.Appeal -> AppealScreen(nav)
        is Screen.Review -> ReviewScreen(nav)
        is Screen.ExitResidence -> ExitResidenceScreen()
        is Screen.Notifications -> NotificationsScreen()
        is Screen.StaffHome -> StaffHomeScreen(nav)
        is Screen.StaffApplications -> StaffApplicationsScreen()
        is Screen.ExitRequests -> ExitRequestsScreen()
        is Screen.StaffPayments -> StaffPaymentsScreen(nav)
        is Screen.Customers -> CustomersScreen(nav)
        is Screen.CreateCustomer -> CreateCustomerScreen(nav)
        is Screen.CustomerDetails -> CustomerDetailsScreen(nav, s.id)
        is Screen.EditCustomer -> EditCustomerScreen(nav, s.id)
        is Screen.Tariffs -> TariffsScreen()
        is Screen.Utilities -> UtilitiesScreen()
        is Screen.StaffMaintenance -> StaffMaintenanceScreen()
        is Screen.Compliance -> ComplianceScreen(nav)
        is Screen.Reports -> ReportsScreen(nav)
        is Screen.ReportForm -> ReportFormScreen(nav, s.id)
        is Screen.ReportView -> ReportViewScreen(nav, s.id)
        is Screen.StaffAppeals -> StaffAppealsScreen()
        is Screen.Reviews -> ReviewsScreen()
        is Screen.Officers -> OfficersScreen(nav)
        is Screen.CreateOfficer -> CreateOfficerScreen(nav)
        is Screen.EditOfficer -> EditOfficerScreen(nav, s.id)
        is Screen.ResetRequests -> ResetRequestsScreen()
        is Screen.ManageAccommodation -> ManageAccommodationScreen(nav)
        is Screen.AccommodationForm -> AccommodationFormScreen(nav, s.id)
        is Screen.ManageRooms -> ManageRoomsScreen(nav, s.id)
    }
}
