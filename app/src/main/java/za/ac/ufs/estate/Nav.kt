package za.ac.ufs.estate

import androidx.compose.runtime.mutableStateListOf

sealed class Screen {
    // ---- visitors
    object Home : Screen()
    object Login : Screen()
    object Register : Screen()
    object ForgotPassword : Screen()
    object CompleteReset : Screen()
    object Browse : Screen()
    data class AccommodationDetails(val id: Int) : Screen()
    object Rates : Screen()

    // ---- customers
    object CustomerHome : Screen()
    object Profile : Screen()
    object ChangePassword : Screen()
    object Applications : Screen()
    data class Apply(val roomId: Int? = null) : Screen()
    object Pay : Screen()
    object Electricity : Screen()
    object History : Screen()
    data class Receipt(val id: Int, val staff: Boolean = false) : Screen()
    object Maintenance : Screen()
    object ReportProblem : Screen()
    object Appeal : Screen()
    object Review : Screen()
    object ExitResidence : Screen()

    // ---- everyone signed in
    object Notifications : Screen()

    // ---- officers and the Agent Head
    object StaffHome : Screen()
    object StaffApplications : Screen()
    object ExitRequests : Screen()
    object StaffPayments : Screen()
    object Customers : Screen()
    object CreateCustomer : Screen()
    data class CustomerDetails(val id: Int) : Screen()
    data class EditCustomer(val id: Int) : Screen()
    object Tariffs : Screen()
    object Utilities : Screen()
    object StaffMaintenance : Screen()
    object Compliance : Screen()
    object Reports : Screen()
    data class ReportForm(val id: Int?) : Screen()
    data class ReportView(val id: Int) : Screen()
    object StaffAppeals : Screen()
    object Reviews : Screen()

    // ---- Agent Head only
    object Officers : Screen()
    object CreateOfficer : Screen()
    data class EditOfficer(val id: Int) : Screen()
    object ResetRequests : Screen()
    object ManageAccommodation : Screen()
    data class AccommodationForm(val id: Int?) : Screen()
    data class ManageRooms(val id: Int) : Screen()
}

class NavState {
    val stack = mutableStateListOf<Screen>(Screen.Home)
    val current: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    fun go(screen: Screen) { stack.add(screen) }

    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    /** Replace the whole history (used by the menu, sign-in and sign-out). */
    fun root(screen: Screen) {
        stack.clear()
        stack.add(screen)
    }

    /** Go to the signed-in user's home screen. */
    fun home() {
        root(
            when {
                Session.isAdmin || Session.role == "FinancialOfficer" -> Screen.StaffHome
                Session.isCustomer -> Screen.CustomerHome
                else -> Screen.Browse
            }
        )
    }
}

fun titleOf(s: Screen): String = when (s) {
    is Screen.Home -> "UFS QwaQwa Estate"
    is Screen.Login -> "Sign in"
    is Screen.Register -> "Create account"
    is Screen.ForgotPassword -> "Password reset request"
    is Screen.CompleteReset -> "Complete password reset"
    is Screen.Browse -> "Accommodation"
    is Screen.AccommodationDetails -> "Accommodation details"
    is Screen.Rates -> "Payment rates"
    is Screen.CustomerHome -> "My dashboard"
    is Screen.Profile -> "My profile"
    is Screen.ChangePassword -> "Change password"
    is Screen.Applications -> "My applications"
    is Screen.Apply -> "Apply for accommodation"
    is Screen.Pay -> "Pay bills"
    is Screen.Electricity -> "Buy electricity"
    is Screen.History -> "Payments & balances"
    is Screen.Receipt -> "Payment details"
    is Screen.Maintenance -> "Maintenance"
    is Screen.ReportProblem -> "Report a problem"
    is Screen.Appeal -> "Account status & appeal"
    is Screen.Review -> "Leave a review"
    is Screen.ExitResidence -> "Leave residence"
    is Screen.Notifications -> "Notifications"
    is Screen.StaffHome -> if (Session.isAdmin) "Agent Head dashboard" else "Financial dashboard"
    is Screen.StaffApplications -> "Applications"
    is Screen.ExitRequests -> "Exit requests"
    is Screen.StaffPayments -> "Payments & transactions"
    is Screen.Customers -> "Customers"
    is Screen.CreateCustomer -> "Add customer"
    is Screen.CustomerDetails -> "Customer"
    is Screen.EditCustomer -> "Edit customer"
    is Screen.Tariffs -> "Tariffs & payment rates"
    is Screen.Utilities -> "Water & electricity"
    is Screen.StaffMaintenance -> "Maintenance requests"
    is Screen.Compliance -> "Payment compliance"
    is Screen.Reports -> "Reports"
    is Screen.ReportForm -> "Report"
    is Screen.ReportView -> "Report"
    is Screen.StaffAppeals -> "Suspensions & appeals"
    is Screen.Reviews -> "Reviews & ratings"
    is Screen.Officers -> "Financial officers"
    is Screen.CreateOfficer -> "Add financial officer"
    is Screen.EditOfficer -> "Edit financial officer"
    is Screen.ResetRequests -> "Password reset requests"
    is Screen.ManageAccommodation -> "Manage accommodation"
    is Screen.AccommodationForm -> "Accommodation"
    is Screen.ManageRooms -> "Rooms & photos"
}

/** Side-menu entries for the current role. */
fun menuFor(): List<Pair<String, Screen>> {
    val list = mutableListOf<Pair<String, Screen>>()
    list += "Home" to Screen.Home
    when {
        Session.isCustomer -> {
            list += "Dashboard" to Screen.CustomerHome
            list += "Browse accommodation" to Screen.Browse
            list += "My applications" to Screen.Applications
            list += "Leave residence" to Screen.ExitResidence
            list += "Apply for accommodation" to Screen.Apply()
            list += "Pay bills" to Screen.Pay
            list += "Buy electricity" to Screen.Electricity
            list += "Payments & balances" to Screen.History
            list += "Maintenance" to Screen.Maintenance
            list += "Notifications" to Screen.Notifications
            list += "My profile" to Screen.Profile
            list += "Change password" to Screen.ChangePassword
            list += "Account status & appeal" to Screen.Appeal
            list += "Leave a review" to Screen.Review
            list += "Payment rates" to Screen.Rates
        }
        Session.isStaff -> {
            list += "Dashboard" to Screen.StaffHome
            list += "Applications" to Screen.StaffApplications
            list += "Exit requests" to Screen.ExitRequests
            list += "Customers" to Screen.Customers
            list += "Payments & transactions" to Screen.StaffPayments
            list += "Tariffs & rates" to Screen.Tariffs
            list += "Water & electricity" to Screen.Utilities
            list += "Payment compliance" to Screen.Compliance
            list += "Maintenance" to Screen.StaffMaintenance
            list += "Reports" to Screen.Reports
            list += "Suspensions & appeals" to Screen.StaffAppeals
            list += "Reviews & ratings" to Screen.Reviews
            list += "Notifications" to Screen.Notifications
            list += "Browse accommodation" to Screen.Browse
            if (Session.isAdmin) {
                list += "Manage accommodation" to Screen.ManageAccommodation
                list += "Financial officers" to Screen.Officers
                list += "Password reset requests" to Screen.ResetRequests
            }
        }
        else -> {
            list += "Browse accommodation" to Screen.Browse
            list += "Payment rates" to Screen.Rates
            list += "Sign in" to Screen.Login
            list += "Create account" to Screen.Register
        }
    }
    return list
}
