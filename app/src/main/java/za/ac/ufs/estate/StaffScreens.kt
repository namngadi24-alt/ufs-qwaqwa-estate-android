package za.ac.ufs.estate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonObject

@Composable
fun StaffHomeScreen(nav: NavState) {
    Load(fetch = { Api.get("staff/dashboard") }) { data, reload ->
        val s = data.obj()
        Page {
            Text(if (Session.isAdmin) "Agent Head" else "Financial Officer", fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Maroon)
            Muted("All figures are calculated from real records.")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Customers", s.i("totalCustomers").toString(), Modifier.weight(1f), s.i("studentCustomers").toString() + " students, " + s.i("staffCustomers") + " staff")
                StatTile("Applications", s.i("applicationsTotal").toString(), Modifier.weight(1f),
                    s.i("applicationsPending").toString() + " pending, " + s.i("applicationsApproved") + " approved, " + s.i("applicationsRejected") + " rejected")
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Rooms occupied", s.i("roomsOccupied").toString() + " / " + s.i("roomsTotal"), Modifier.weight(1f), s.i("roomsAvailable").toString() + " available, " + s.i("roomsUnderMaintenance") + " in maintenance")
                StatTile("Payments received", money(s.d("totalReceived")), Modifier.weight(1f),
                    s.i("paymentsSuccessful").toString() + " successful, " + s.i("paymentsPending") + " pending, " + s.i("paymentsFailed") + " failed")
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Outstanding", money(s.d("outstanding")), Modifier.weight(1f))
                StatTile("Water recorded", num2(s.d("waterKl")) + " kl", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Electricity consumed", num2(s.d("electricityConsumed")), Modifier.weight(1f), num2(s.d("electricityPurchased")) + " purchased")
                StatTile("Financial officers", s.i("totalFinancialOfficers").toString(), Modifier.weight(1f))
            }
            SectionCard("Maintenance requests") {
                s.o("maintenanceByStatus").entrySet().forEach { (k, v) -> KeyValue(k, v.asString) }
            }
            SectionCard("Shortcuts") {
                PrimaryButton("Review applications (" + s.i("applicationsPending") + " pending)", { nav.go(Screen.StaffApplications) }, Modifier.fillMaxWidth())
                PrimaryButton("Pending payments (" + s.i("paymentsPending") + ")", { nav.go(Screen.StaffPayments) }, Modifier.fillMaxWidth())
                SecondaryButton("Tariffs & rates", { nav.go(Screen.Tariffs) }, Modifier.fillMaxWidth())
                SecondaryButton("Water & electricity", { nav.go(Screen.Utilities) }, Modifier.fillMaxWidth())
                SecondaryButton("Payment compliance", { nav.go(Screen.Compliance) }, Modifier.fillMaxWidth())
                if (Session.isAdmin) {
                    SecondaryButton("Password reset requests (" + s.i("pendingResetRequests") + ")", { nav.go(Screen.ResetRequests) }, Modifier.fillMaxWidth())
                }
            }
            SecondaryButton("Refresh", reload, Modifier.fillMaxWidth())
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Applications
// ------------------------------------------------------------------------------------------------

@Composable
fun StaffApplicationsScreen() {
    val act = rememberActions()
    var status by remember { mutableStateOf("Pending") }
    var rejectId by remember { mutableStateOf<Int?>(null) }
    var approveId by remember { mutableStateOf<Int?>(null) }
    val st = rememberLoaded(status) { Api.get("staff/applications", mapOf("status" to status)) }
    Page {
        FilterRow(listOf("Pending", "Approved", "Rejected", "All"), status) { status = it }
        st.Show { data ->
            val list = data.arr().objs()
            if (list.isEmpty()) Muted("No applications in this view.")
            list.forEach { item ->
                val a = item.o("application"); val c = item.o("customer")
                SectionCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(a.s("reference") + " - " + c.s("name"), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        StatusBadge(a.s("status"))
                    }
                    Muted(c.s("personType") + " " + c.s("identificationNumber") + " - " + c.s("phoneNumber") + " - " + c.s("email"))
                    Text("Submitted " + fmtDate(a.s("submitted")) + " - move-in " + fmtDate(a.s("moveInDate")) + " - vehicles " + a.i("vehicles"), fontSize = 13.sp)
                    if (a.s("preferredRoomType").isNotEmpty()) Muted("Preferred type: " + a.s("preferredRoomType"))
                    a.a("rooms").objs().forEach { r -> Text("\u2022 " + r.s("accommodation") + " - Room " + r.s("roomNumber") + " (" + r.s("roomType") + ")", fontSize = 13.sp) }
                    if (a.s("notes").isNotEmpty()) Text("Notes: " + a.s("notes"), fontSize = 13.sp)
                    if (a.s("status") == "Pending") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GoodButton("Approve", { approveId = a.i("applicationId") }, Modifier.weight(1f))
                            DangerButton("Reject", { rejectId = a.i("applicationId") }, Modifier.weight(1f))
                        }
                    } else Muted("Decided by " + a.s("decidedBy") + " on " + fmtDate(a.s("dateDecided")) + (if (a.s("decisionNote").isNotEmpty()) " - " + a.s("decisionNote") else ""))
                }
            }
        }
    }
    if (approveId != null) {
        PromptDialog("Approve application", "Note (optional)", "Approve", { note ->
            val id = approveId!!
            act.run(onDone = { st.reload() }) { Api.post("staff/applications/$id/decision", jsonOf("decision" to "approve", "note" to note.ifEmpty { null })) }
        }, { approveId = null })
    }
    if (rejectId != null) {
        PromptDialog("Reject application", "Reason (the customer will see it)", "Reject", { note ->
            val id = rejectId!!
            act.run(onDone = { st.reload() }) { Api.post("staff/applications/$id/decision", jsonOf("decision" to "reject", "note" to note)) }
        }, { rejectId = null }, minLength = 5)
    }
}

// ------------------------------------------------------------------------------------------------
// Payments
// ------------------------------------------------------------------------------------------------

@Composable
fun ExitRequestsScreen() {
    val act = rememberActions()
    var status by remember { mutableStateOf("Pending") }
    var rejectId by remember { mutableStateOf<Int?>(null) }
    val st = rememberLoaded(status) { Api.get("staff/exit-requests", mapOf("status" to status)) }
    Page {
        FilterRow(listOf("Pending", "Approved", "Rejected", "All"), status) { status = it }
        st.Show { data ->
            val list = data.arr().objs()
            if (list.isEmpty()) Muted("No exit requests in this view.")
            list.forEach { request ->
                SectionCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(request.s("customer"), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        StatusBadge(request.s("status"))
                    }
                    Muted(request.s("identificationNumber") + " - " + request.s("email"))
                    Text(request.s("room"), fontWeight = FontWeight.SemiBold)
                    Text("Reason: " + request.s("reason"), fontSize = 13.sp)
                    Muted("Submitted " + fmtDate(request.s("dateSubmitted"), true))
                    if (request.s("status") == "Pending") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GoodButton("Approve", { act.run(onDone = { st.reload() }) { Api.post("staff/exit-requests/${request.i("requestId")}/decision", jsonOf("decision" to "approve")) } }, Modifier.weight(1f), !act.busy)
                            DangerButton("Reject", { rejectId = request.i("requestId") }, Modifier.weight(1f))
                        }
                    } else {
                        Muted("Decided by " + request.s("decidedBy") + (if (request.s("decisionNote").isNotBlank()) " - " + request.s("decisionNote") else ""))
                    }
                }
            }
        }
    }
    if (rejectId != null) PromptDialog("Reject exit request", "Reason", "Reject", { note ->
        val id = rejectId!!
        act.run(onDone = { st.reload() }) { Api.post("staff/exit-requests/$id/decision", jsonOf("decision" to "reject", "note" to note)) }
    }, { rejectId = null }, required = true)
}

@Composable
fun StaffPaymentsScreen(nav: NavState) {
    val act = rememberActions()
    var status by remember { mutableStateOf("Pending") }
    var rejectId by remember { mutableStateOf<Int?>(null) }
    val st = rememberLoaded(status) { Api.get("staff/payments", mapOf("status" to if (status == "All") null else status)) }
    Page {
        FilterRow(listOf("Pending", "Successful", "Failed", "All"), status) { status = it }
        st.Show { data ->
            val list = data.arr().objs()
            if (list.isEmpty()) Muted("No payments in this view.")
            list.forEach { item ->
                val p = item.o("payment"); val c = item.o("customer")
                PaymentRow(p, c.s("name") + " (" + c.s("identificationNumber") + ")") { nav.go(Screen.Receipt(p.i("paymentId"), true)) }
                if (p.s("status") == "Pending") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoodButton("Accept", { act.run(onDone = { st.reload() }) { Api.post("staff/payments/" + p.i("paymentId") + "/accept") } }, Modifier.weight(1f), !act.busy)
                        DangerButton("Reject", { rejectId = p.i("paymentId") }, Modifier.weight(1f), !act.busy)
                    }
                }
            }
        }
    }
    if (rejectId != null) {
        PromptDialog("Reject payment", "Reason (the customer will see it)", "Reject", { note ->
            val id = rejectId!!
            act.run(onDone = { st.reload() }) { Api.post("staff/payments/$id/reject", jsonOf("note" to note)) }
        }, { rejectId = null }, minLength = 5)
    }
}

// ------------------------------------------------------------------------------------------------
// Customers
// ------------------------------------------------------------------------------------------------

@Composable
fun CustomersScreen(nav: NavState) {
    var search by remember { mutableStateOf("") }
    var applied by remember { mutableStateOf("") }
    val st = rememberLoaded(applied) { Api.get("staff/customers", mapOf("search" to applied)) }
    Page {
        PrimaryButton("Add customer", { nav.go(Screen.CreateCustomer) }, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(search, { search = it }, "Search name, number or email", modifier = Modifier.weight(1f))
            SecondaryButton("Search", { applied = search.trim() })
        }
        st.Show { data ->
            val list = data.arr().objs()
            if (list.isEmpty()) Muted("No customers found.")
            list.forEach { c ->
                SectionCard {
                    ClickableRow({ nav.go(Screen.CustomerDetails(c.i("userId"))) }) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(c.s("name") + (if (c.b("isDemo")) "  [DEMO]" else ""), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            StatusBadge(c.s("accountStatus"))
                        }
                        Muted(c.s("personType") + " " + c.s("identificationNumber"))
                        Muted(c.s("email") + " - " + c.s("phoneNumber"))
                    }
                }
            }
        }
    }
}

@Composable
fun CreateCustomerScreen(nav: NavState) {
    val ctx = LocalContext.current
    val act = rememberActions()
    var first by remember { mutableStateOf("") }
    var surname by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("Student") }
    var number by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    Page {
        SectionCard("Add customer") {
            Field(first, { first = it }, "First name")
            Field(surname, { surname = it }, "Surname")
            Dropdown("Type", listOf("Student" to "Student", "Staff" to "Staff member"), type) { type = it }
            Field(number, { v ->
                val d = v.filter { c -> c.isDigit() }.take(10)
                if (email.isEmpty() || email == "$number@ufs4life.ac.za") email = if (d.isEmpty()) "" else "$d@ufs4life.ac.za"
                number = d
            }, if (type == "Student") "Student number" else "Staff number", keyboard = KeyboardType.Number)
            Field(phone, { phone = it }, "Phone number", keyboard = KeyboardType.Phone)
            Field(email, { email = it }, "Email (number@ufs4life.ac.za)", keyboard = KeyboardType.Email)
            Field(password, { password = it }, "Password", password = true)
            StrengthWord(password)
            Field(confirm, { confirm = it }, "Confirm password", password = true)
            PrimaryButton("Create customer", enabled = !act.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                val need = if (type == "Student") 10 else 8
                val err = when {
                    first.isBlank() || surname.isBlank() -> "Please enter the first name and surname."
                    number.length != need -> "The number must be exactly $need digits."
                    !PhoneRegex.matches(phone.replace(" ", "")) -> PhoneError
                    email.trim().lowercase() != "$number@ufs4life.ac.za" -> "The email must be the number followed by @ufs4life.ac.za."
                    password.isEmpty() -> "Please enter a password."
                    password != confirm -> "Passwords do not match."
                    else -> null
                }
                if (err != null) toast(ctx, err)
                else act.run(onDone = { nav.root(Screen.Customers) }) {
                    Api.post("staff/customers", jsonOf("firstName" to first.trim(), "surname" to surname.trim(), "personType" to type,
                        "identificationNumber" to number, "phoneNumber" to phone.replace(" ", ""), "email" to email.trim(), "password" to password, "confirmPassword" to confirm))
                }
            })
        }
    }
}

@Composable
fun CustomerDetailsScreen(nav: NavState, id: Int) {
    val act = rememberActions()
    var suspending by remember { mutableStateOf(false) }
    var resetting by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    Load(key = id, fetch = { Api.get("staff/customers/$id") }) { data, reload ->
        val d = data.obj(); val u = d.o("user"); val acc = d.o("account")
        Page {
            SectionCard(u.s("name")) {
                KeyValue("Type", u.s("personType") + " " + u.s("identificationNumber"))
                KeyValue("Email", u.s("email"))
                KeyValue("Phone", u.s("phoneNumber"))
                KeyValue("Vehicles", u.i("vehicles").toString())
                KeyValue("Account", acc.s("accountNumber") + " - " + acc.s("status"))
                KeyValue("Outstanding", money(d.d("outstanding")))
                KeyValue("Electricity", num2(acc.d("electricityUnits")) + " units")
                if (d.b("isSuspended")) Text("Suspended: " + d.s("suspensionReason"), color = DangerRed)
            }
            SectionCard("Actions") {
                SecondaryButton("Edit details", { nav.go(Screen.EditCustomer(id)) }, Modifier.fillMaxWidth())
                WarnButton("Reset password", { resetting = true }, Modifier.fillMaxWidth())
                if (d.b("isSuspended")) GoodButton("Reinstate account", { act.run(onDone = { reload() }) { Api.post("staff/customers/$id/reinstate") } }, Modifier.fillMaxWidth())
                else DangerButton("Suspend account", { suspending = true }, Modifier.fillMaxWidth())
                DangerButton("Delete customer", { deleting = true }, Modifier.fillMaxWidth())
            }
            SectionCard("Rooms") {
                val rooms = d.a("rooms").objs()
                if (rooms.isEmpty()) Muted("None.")
                rooms.forEach { Text(it.s("label") + " - since " + fmtDate(it.s("moveInDate")), fontSize = 13.sp) }
            }
            SectionCard("Applications") {
                d.a("applications").objs().forEach { a ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(a.s("reference") + " - " + a.a("rooms").objs().joinToString(", ") { it.s("roomNumber") }, fontSize = 13.sp)
                        StatusBadge(a.s("status"))
                    }
                }
            }
            SectionCard("Charges") {
                d.a("charges").objs().forEach { c ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(c.s("description"), fontSize = 12.sp, modifier = Modifier.weight(1f))
                        if (c.b("isPaid")) Badge("Paid", "ok") else Badge(money(c.d("balance")) + " due", "warn")
                    }
                }
            }
            SectionCard("Payments") {
                d.a("payments").objs().forEach { p ->
                    ClickableRow({ nav.go(Screen.Receipt(p.i("paymentId"), true)) }) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(fmtDate(p.s("date")) + " - " + p.s("purpose") + " - " + money(p.d("amount")), fontSize = 13.sp, modifier = Modifier.weight(1f))
                            StatusBadge(p.s("status"))
                        }
                    }
                }
            }
            SectionCard("Electricity") {
                d.a("electricity").objs().forEach { e ->
                    Text(fmtDate(e.s("date")) + " " + e.s("type") + " " + num2(e.d("units")) + " units" + (if (e.s("metroToken").isNotEmpty()) " - token " + e.s("metroTokenFormatted") else ""), fontSize = 12.sp)
                }
            }
        }
        if (suspending) PromptDialog("Suspend account", "Reason (the customer will see it)", "Suspend", { r ->
            act.run(onDone = { reload() }) { Api.post("staff/customers/$id/suspend", jsonOf("reason" to r)) }
        }, { suspending = false }, minLength = 5)
        if (resetting) PromptDialog("Reset password", "New password for this customer", "Reset", { pw ->
            act.run { Api.post("staff/customers/$id/reset-password", jsonOf("newPassword" to pw)) }
        }, { resetting = false }, required = true)
        if (deleting) ConfirmDialog("Delete customer", "Delete this customer and all of their records? This cannot be undone.", "Delete", {
            act.run(onDone = { nav.root(Screen.Customers) }) { Api.delete("staff/customers/$id") }
        }, { deleting = false })
    }
}

@Composable
fun EditCustomerScreen(nav: NavState, id: Int) {
    val ctx = LocalContext.current
    val act = rememberActions()
    Load(key = id, fetch = { Api.get("staff/customers/$id") }) { data, _ ->
        val u = data.obj().o("user")
        var first by remember { mutableStateOf(u.s("firstName")) }
        var surname by remember { mutableStateOf(u.s("surname")) }
        var phone by remember { mutableStateOf(u.s("phoneNumber")) }
        Page {
            SectionCard("Edit customer") {
                Field(first, { first = it }, "First name")
                Field(surname, { surname = it }, "Surname")
                Field(u.s("identificationNumber"), {}, "Student / staff number", readOnly = true)
                Field(u.s("email"), {}, "Email address", readOnly = true)
                Field(phone, { phone = it }, "Phone number", keyboard = KeyboardType.Phone)
                PrimaryButton("Save", enabled = !act.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    if (first.isBlank() || surname.isBlank()) toast(ctx, "First name and surname are required.")
                    else if (!PhoneRegex.matches(phone.replace(" ", ""))) toast(ctx, PhoneError)
                    else act.run(onDone = { nav.back() }) { Api.put("staff/customers/$id", jsonOf("firstName" to first.trim(), "surname" to surname.trim(), "phoneNumber" to phone.replace(" ", ""))) }
                })
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Tariffs
// ------------------------------------------------------------------------------------------------

@Composable
fun TariffsScreen() {
    val act = rememberActions()
    var editing by remember { mutableStateOf<JsonObject?>(null) }
    Load(fetch = { Api.get("staff/tariffs") }) { data, reload ->
        Page {
            Muted("Changing a rate records the effective date, applies it to bills from that date, and notifies affected customers with a pop-up.")
            data.arr().objs().forEach { item ->
                val t = item.o("tariff")
                SectionCard {
                    Text(t.s("name"), fontWeight = FontWeight.Bold)
                    Muted(t.s("category") + " - " + t.s("unit"))
                    KeyValue("Current rate", money(t.d("currentRate")))
                    if (t.b("hasUpcomingChange")) KeyValue("Upcoming", money(t.d("latestRate")) + " from " + fmtDate(t.s("effectiveFrom")))
                    item.a("history").objs().take(2).forEach { h ->
                        Muted(money(h.d("oldRate")) + " \u2192 " + money(h.d("newRate")) + " (" + fmtDate(h.s("effectiveDate")) + ")")
                    }
                    PrimaryButton("Change rate", { editing = t }, Modifier.fillMaxWidth())
                }
            }
        }
        val e = editing
        if (e != null) {
            var rate by remember(e) { mutableStateOf(String.format(java.util.Locale.US, "%.2f", e.d("latestRate"))) }
            var date by remember(e) { mutableStateOf(todayString()) }
            AlertDialog(
                onDismissRequest = { editing = null },
                title = { Text(e.s("name")) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field(rate, { rate = it.filter { c -> c.isDigit() || c == '.' }.take(10) }, "New rate (Rand)", keyboard = KeyboardType.Decimal)
                        DateField("Effective date", date, { date = it }, minToday = true, maxMonthsAhead = 12)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val r = rate.toDoubleOrNull() ?: 0.0
                        val id = e.i("tariffId")
                        editing = null
                        act.run(onDone = { reload() }) { Api.put("staff/tariffs/$id", jsonOf("rate" to r, "effectiveDate" to isoDateTime(date))) }
                    }) { Text("Save rate", color = Maroon, fontWeight = FontWeight.Bold) }
                },
                dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
            )
        }
    }
}

fun todayString(): String {
    val c = java.util.Calendar.getInstance()
    return String.format(java.util.Locale.US, "%04d-%02d-%02d", c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH))
}

fun firstOfLastMonth(): String {
    val c = java.util.Calendar.getInstance()
    c.add(java.util.Calendar.MONTH, -1)
    return String.format(java.util.Locale.US, "%04d-%02d-01", c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1)
}

// ------------------------------------------------------------------------------------------------
// Water and electricity
// ------------------------------------------------------------------------------------------------

@Composable
fun UtilitiesScreen() {
    val ctx = LocalContext.current
    val act = rememberActions()
    Load(fetch = { Api.get("staff/utilities/customers") }) { data, _ ->
        val customers = data.arr().objs().map { it.i("userId").toString() to (it.s("name") + " (" + it.s("identificationNumber") + ")") }
        var wCustomer by remember { mutableStateOf("") }
        var wPeriod by remember { mutableStateOf(firstOfLastMonth()) }
        var wKl by remember { mutableStateOf("") }
        var eCustomer by remember { mutableStateOf("") }
        var eUnits by remember { mutableStateOf("") }
        var eNote by remember { mutableStateOf("") }
        var kind by remember { mutableStateOf("water") }
        var iPeriod by remember { mutableStateOf(firstOfLastMonth()) }
        var iData by remember { mutableStateOf("") }
        var importResult by remember { mutableStateOf<String?>(null) }

        Page {
            SectionCard("Record water usage") {
                Dropdown("Customer", customers, wCustomer) { wCustomer = it }
                DateField("Billing month (any day in the month)", wPeriod, { wPeriod = it })
                Field(wKl, { wKl = it.filter { c -> c.isDigit() || c == '.' }.take(8) }, "Usage (kl)", keyboard = KeyboardType.Decimal)
                PrimaryButton("Record usage & bill", enabled = !act.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    val kl = wKl.toDoubleOrNull()
                    if (wCustomer.isEmpty() || kl == null || kl <= 0) toast(ctx, "Choose a customer and enter the usage in kl.")
                    else act.run(onDone = { wKl = "" }) { Api.post("staff/utilities/water", jsonOf("customerUserId" to wCustomer.toInt(), "period" to isoDateTime(wPeriod), "usageKl" to kl)) }
                })
            }
            SectionCard("Record electricity consumption") {
                Dropdown("Customer", customers, eCustomer) { eCustomer = it }
                Field(eUnits, { eUnits = it.filter { c -> c.isDigit() || c == '.' }.take(8) }, "Units consumed", keyboard = KeyboardType.Decimal)
                Field(eNote, { eNote = it }, "Note (optional)")
                PrimaryButton("Record usage", enabled = !act.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    val u = eUnits.toDoubleOrNull()
                    if (eCustomer.isEmpty() || u == null || u <= 0) toast(ctx, "Choose a customer and enter the units.")
                    else act.run(onDone = { eUnits = "" }) { Api.post("staff/utilities/electricity-usage", jsonOf("customerUserId" to eCustomer.toInt(), "units" to u, "note" to eNote.ifBlank { null })) }
                })
            }
            SectionCard("Import readings") {
                Muted("One line per customer: studentOrStaffNumber,value")
                Dropdown("Type", listOf("water" to "Water (kl)", "electricity" to "Electricity (units)"), kind) { kind = it }
                if (kind == "water") DateField("Billing month (water)", iPeriod, { iPeriod = it })
                Field(iData, { iData = it }, "Readings", singleLine = false, minLines = 4, placeholder = "2024123456,4.5")
                PrimaryButton("Import readings", enabled = !act.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    if (iData.isBlank()) toast(ctx, "Paste the readings first.")
                    else act.run(showMessage = false, onDone = { r ->
                        val o = r.obj()
                        importResult = "Imported " + o.i("imported") + ", skipped " + o.i("skipped") + "\n" +
                            o.a("messages").objs().take(8).joinToString("\n") { (if (it.b("ok")) "\u2713 " else "\u2717 ") + it.s("message") }
                    }) { Api.post("staff/utilities/import", jsonOf("kind" to kind, "period" to isoDateTime(iPeriod), "data" to iData)) }
                })
                if (importResult != null) Text(importResult!!, fontSize = 12.sp)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Maintenance, compliance, reviews, appeals
// ------------------------------------------------------------------------------------------------

@Composable
fun StaffMaintenanceScreen() {
    val act = rememberActions()
    var status by remember { mutableStateOf("All") }
    var editing by remember { mutableStateOf<JsonObject?>(null) }
    val st = rememberLoaded(status) { Api.get("staff/maintenance", mapOf("status" to status)) }
    Page {
        FilterRow(listOf("All", "Submitted", "In progress", "Resolved", "Closed"), status) { status = it }
        st.Show { data ->
            val list = data.arr().objs()
            if (list.isEmpty()) Muted("No requests in this view.")
            list.forEach { item ->
                val m = item.o("request"); val c = item.o("customer")
                SectionCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(m.s("category"), fontWeight = FontWeight.Bold)
                        StatusBadge(m.s("status"))
                    }
                    Muted(m.s("room"))
                    Muted(c.s("name") + " (" + c.s("identificationNumber") + ", " + c.s("phoneNumber") + ")")
                    Text(m.s("description"))
                    if (m.s("photoUrl").isNotEmpty()) RemoteImage(m.s("photoUrl"), Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(10.dp)))
                    if (m.s("staffNote").isNotEmpty()) Muted("Note: " + m.s("staffNote"))
                    SecondaryButton("Update status", { editing = m }, Modifier.fillMaxWidth())
                }
            }
        }
    }
    val e = editing
    if (e != null) {
        var newStatus by remember(e) { mutableStateOf(e.s("status")) }
        var note by remember(e) { mutableStateOf(e.s("staffNote")) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(e.s("category")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Dropdown("Status", listOf("Submitted", "In progress", "Resolved", "Closed").map { it to it }, newStatus) { newStatus = it }
                    Field(note, { note = it }, "Note to the customer", singleLine = false, minLines = 2)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val id = e.i("requestId")
                    editing = null
                    act.run(onDone = { st.reload() }) { Api.put("staff/maintenance/$id", jsonOf("status" to newStatus, "staffNote" to note.ifBlank { null })) }
                }) { Text("Save update", color = Maroon, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun ComplianceScreen(nav: NavState) {
    Load(fetch = { Api.get("staff/compliance") }) { data, _ ->
        Page {
            val list = data.arr().objs()
            if (list.isEmpty()) Muted("No customers with allocated rooms yet.")
            list.forEach { c ->
                SectionCard {
                    ClickableRow({ nav.go(Screen.CustomerDetails(c.i("userId"))) }) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(c.s("name"), fontWeight = FontWeight.Bold)
                            val overdue = c.d("overdue"); val out = c.d("outstanding")
                            StatusBadge(if (overdue > 0) "Overdue" else if (out > 0) "Payment due" else "Up to date")
                        }
                        Muted(c.s("identificationNumber"))
                        KeyValue("Outstanding", money(c.d("outstanding")))
                        KeyValue("Overdue", money(c.d("overdue")) + if (c.i("overdueCount") > 0) " (" + c.i("overdueCount") + ")" else "")
                    }
                }
            }
        }
    }
}

@Composable
fun ReviewsScreen() {
    Load(fetch = { Api.get("staff/reviews") }) { data, _ ->
        Page {
            val list = data.arr().objs()
            if (list.isEmpty()) Muted("No reviews yet.")
            list.forEach { r ->
                SectionCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(r.s("customer"), fontWeight = FontWeight.Bold)
                        Text("\u2605".repeat(r.i("rating")) + "\u2606".repeat(5 - r.i("rating")), color = Gold)
                    }
                    Text(r.s("description"))
                    Muted(fmtDate(r.s("date")))
                }
            }
        }
    }
}

@Composable
fun StaffAppealsScreen() {
    val act = rememberActions()
    var status by remember { mutableStateOf("Pending") }
    var rejectId by remember { mutableStateOf<Int?>(null) }
    var approveId by remember { mutableStateOf<Int?>(null) }
    val st = rememberLoaded(status) { Api.get("staff/appeals", mapOf("status" to status)) }
    Page {
        Muted("To suspend or reinstate a customer directly, open the customer from the Customers list.")
        FilterRow(listOf("Pending", "Approved", "Rejected", "All"), status) { status = it }
        st.Show { data ->
            val list = data.arr().objs()
            if (list.isEmpty()) Muted("No appeals in this view.")
            list.forEach { a ->
                SectionCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(a.s("customer") + " (" + a.s("identificationNumber") + ")", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        StatusBadge(a.s("status"))
                    }
                    Muted("Submitted " + fmtDate(a.s("submitted"), true))
                    Text(a.s("reason"))
                    if (a.s("status") == "Pending") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GoodButton("Approve", { approveId = a.i("appealId") }, Modifier.weight(1f))
                            DangerButton("Reject", { rejectId = a.i("appealId") }, Modifier.weight(1f))
                        }
                    } else Muted("Reviewed by " + a.s("reviewedBy") + (if (a.s("responseNote").isNotEmpty()) " - " + a.s("responseNote") else ""))
                }
            }
        }
    }
    if (approveId != null) PromptDialog("Approve appeal", "Note (optional)", "Approve", { note ->
        val id = approveId!!
        act.run(onDone = { st.reload() }) { Api.post("staff/appeals/$id/decision", jsonOf("decision" to "approve", "note" to note.ifEmpty { null })) }
    }, { approveId = null })
    if (rejectId != null) PromptDialog("Reject appeal", "Reason (the customer will see it)", "Reject", { note ->
        val id = rejectId!!
        act.run(onDone = { st.reload() }) { Api.post("staff/appeals/$id/decision", jsonOf("decision" to "reject", "note" to note)) }
    }, { rejectId = null }, minLength = 5)
}

// ------------------------------------------------------------------------------------------------
// Reports
// ------------------------------------------------------------------------------------------------

@Composable
fun ReportsScreen(nav: NavState) {
    val act = rememberActions()
    val st = rememberLoaded(Unit) { Api.get("staff/reports") }
    Page {
        PrimaryButton("New report", { nav.go(Screen.ReportForm(null)) }, Modifier.fillMaxWidth())
        if (Session.isAdmin) SecondaryButton("Generate collections summary", { act.run(onDone = { st.reload() }) { Api.post("staff/reports/summary") } }, Modifier.fillMaxWidth(), !act.busy)
        st.Show { data ->
            val list = data.arr().objs()
            if (list.isEmpty()) Muted("No reports yet.")
            list.forEach { r ->
                SectionCard {
                    ClickableRow({ nav.go(if (r.s("status") == "Draft" && r.i("authorUserId") == Session.user.obj().i("userId")) Screen.ReportForm(r.i("reportId")) else Screen.ReportView(r.i("reportId"))) }) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(r.s("title"), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            StatusBadge(r.s("status"))
                        }
                        Muted(r.s("author") + " - " + fmtDate(r.s("generated")))
                        Text("Collected " + money(r.d("totalCollected")) + " - outstanding " + money(r.d("totalPending")), fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun ReportViewScreen(nav: NavState, id: Int) {
    Load(key = id, fetch = { Api.get("staff/reports/$id") }) { data, _ ->
        val r = data.obj()
        Page {
            SectionCard(r.s("title")) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Muted(r.s("author")); StatusBadge(r.s("status")) }
                Muted("Generated " + fmtDate(r.s("generated"), true))
                Divider()
                KeyValue("Total collected", money(r.d("totalCollected")))
                KeyValue("Outstanding", money(r.d("totalPending")))
                KeyValue("Payments", r.i("paymentCount").toString())
                Divider()
                if (r.s("description").isNotEmpty()) { Text("Description", fontWeight = FontWeight.SemiBold); Text(r.s("description")) }
                Text("Findings", fontWeight = FontWeight.SemiBold); Text(r.s("findings"))
                Text("Advice", fontWeight = FontWeight.SemiBold); Text(r.s("advice"))
                if (r.s("comments").isNotEmpty()) { Text("Comments", fontWeight = FontWeight.SemiBold); Text(r.s("comments")) }
            }
        }
    }
}

@Composable
fun ReportFormScreen(nav: NavState, id: Int?) {
    val ctx = LocalContext.current
    val act = rememberActions()
    var deleting by remember { mutableStateOf(false) }
    Load(key = id, fetch = {
        val snap = Api.get("staff/reports/snapshot")
        val existing = if (id != null) Api.get("staff/reports/$id") else null
        Pair(snap, existing)
    }) { data, _ ->
        val snap = data.first.obj()
        val ex = data.second.obj()
        var title by remember { mutableStateOf(ex.s("title")) }
        var description by remember { mutableStateOf(ex.s("description")) }
        var findings by remember { mutableStateOf(ex.s("findings")) }
        var advice by remember { mutableStateOf(ex.s("advice")) }
        var comments by remember { mutableStateOf(ex.s("comments")) }
        fun save(submit: Boolean) {
            if (title.isBlank() || findings.isBlank() || advice.isBlank()) { toast(ctx, "Please enter a title, your findings and your advice."); return }
            val body = jsonOf("reportTitle" to title.trim(), "reportDescription" to description.trim(), "findings" to findings.trim(),
                "advice" to advice.trim(), "comments" to comments.trim(), "submit" to submit)
            act.run(onDone = { nav.root(Screen.Reports) }) { if (id == null) Api.post("staff/reports", body) else Api.put("staff/reports/$id", body) }
        }
        Page {
            SectionCard("Figures captured when you save") {
                KeyValue("Collected", money(snap.d("totalCollected")))
                KeyValue("Outstanding", money(snap.d("totalPending")))
                KeyValue("Payments recorded", snap.i("paymentCount").toString())
            }
            SectionCard(if (id == null) "New report" else "Edit draft") {
                Field(title, { title = it }, "Report title")
                Field(description, { description = it }, "Description (optional)", singleLine = false, minLines = 2)
                Field(findings, { findings = it }, "Findings", singleLine = false, minLines = 3)
                Field(advice, { advice = it }, "Advice", singleLine = false, minLines = 3)
                Field(comments, { comments = it }, "Comments (optional)", singleLine = false, minLines = 2)
                SecondaryButton("Save draft", { save(false) }, Modifier.fillMaxWidth(), !act.busy)
                PrimaryButton("Submit report (locks it)", { save(true) }, Modifier.fillMaxWidth(), !act.busy)
                if (id != null) DangerButton("Delete draft", { deleting = true }, Modifier.fillMaxWidth())
            }
        }
        if (deleting) ConfirmDialog("Delete draft", "Delete this draft?", "Delete", {
            act.run(onDone = { nav.root(Screen.Reports) }) { Api.delete("staff/reports/$id") }
        }, { deleting = false })
    }
}
