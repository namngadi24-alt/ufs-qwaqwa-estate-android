package za.ac.ufs.estate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import java.util.Calendar
import java.util.Locale

@Composable
fun CustomerHomeScreen(nav: NavState) {
    Load(fetch = { Api.get("customer/dashboard") }) { data, reload ->
        val d = data.obj()
        val user = d.o("user")
        val acc = d.o("account")
        Page {
            Text("Welcome, " + user.s("firstName"), fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Maroon)
            Muted(user.s("personType") + " " + user.s("identificationNumber"))
            if (d.b("isSuspended")) {
                SectionCard {
                    Text("Your account is SUSPENDED" + (if (acc.s("suspensionReason").isNotEmpty()) ": " + acc.s("suspensionReason") else ""), color = DangerRed, fontWeight = FontWeight.SemiBold)
                    SecondaryButton("Account status & appeal", { nav.go(Screen.Appeal) })
                }
            }
            AccountCard(acc.s("accountNumber"), user.s("name"), user.s("identificationNumber"), d.d("outstanding"),
                num2(acc.d("electricityUnits")) + " electricity units")

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Outstanding", money(d.d("outstanding")), Modifier.weight(1f),
                    if (d.d("pendingAcceptance") > 0) money(d.d("pendingAcceptance")) + " pending acceptance" else null)
                StatTile("Electricity units", num2(acc.d("electricityUnits")), Modifier.weight(1f))
            }

            if (d.b("canReportMaintenance") && !d.b("isSuspended")) {
                val open = d.i("openMaintenance")
                WarnButton("Maintenance" + if (open > 0) " ($open open)" else "", { nav.go(Screen.Maintenance) }, Modifier.fillMaxWidth().height(52.dp))
            }
            if (d.b("hasRoom") && !d.b("isSuspended")) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("Pay now", { nav.go(Screen.Pay) }, Modifier.weight(1f))
                    SecondaryButton("Buy electricity", { nav.go(Screen.Electricity) }, Modifier.weight(1f))
                }
            }
            if (d.b("hasRoom")) SecondaryButton("Request to leave residence", { nav.go(Screen.ExitResidence) }, Modifier.fillMaxWidth())
            SecondaryButton("Apply for accommodation", { nav.go(Screen.Apply()) }, Modifier.fillMaxWidth())

            SectionCard("My accommodation") {
                val rooms = d.a("rooms").objs()
                if (rooms.isEmpty()) Muted("You have not been allocated a room yet. Browse accommodation and apply.")
                rooms.forEach { r ->
                    Text(r.s("label"), fontWeight = FontWeight.SemiBold)
                    Muted(r.s("roomType") + " - moved in " + fmtDate(r.s("moveInDate")))
                }
                LinkRow("My applications") { nav.go(Screen.Applications) }
            }
            SectionCard("Outstanding charges") {
                val charges = d.a("openCharges").objs()
                if (charges.isEmpty()) Muted("Nothing outstanding. Charges for a new room are billed at the end of your move-in month.")
                charges.forEach { c ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(c.s("description"), fontSize = 13.sp)
                            Muted("Due " + fmtDate(c.s("dueDate")))
                        }
                        Text(money(c.d("balance")), fontWeight = FontWeight.Bold, color = if (c.b("overdue")) DangerRed else Color.Unspecified)
                    }
                    Divider()
                }
                LinkRow("Payments & balances") { nav.go(Screen.History) }
            }
            SectionCard("Recent payments") {
                d.a("recentPayments").objs().forEach { p ->
                    ClickableRow({ nav.go(Screen.Receipt(p.i("paymentId"))) }) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(fmtDate(p.s("date")) + " - " + p.s("purpose"), fontSize = 13.sp)
                                Text(money(p.d("amount")), fontWeight = FontWeight.SemiBold)
                            }
                            StatusBadge(p.s("status"))
                        }
                    }
                }
            }
            SecondaryButton("Refresh", reload, Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun ExitResidenceScreen() {
    val ctx = LocalContext.current
    val act = rememberActions()
    Load(fetch = { Api.get("customer/exit-requests") }) { data, reload ->
        val d = data.obj()
        val allocations = d.a("allocations").objs()
        val requests = d.a("requests").objs()
        Page {
            Muted("Submit an exit request for an active room. A financial officer or the Agent Head must approve it before your allocation ends.")
            SectionCard("Current rooms") {
                if (allocations.isEmpty()) Muted("You have no active room allocations.")
                allocations.forEach { allocation ->
                    var reason by remember(allocation.i("roomAllocationId")) { mutableStateOf("") }
                    Text(allocation.s("room"), fontWeight = FontWeight.SemiBold)
                    Muted(allocation.s("roomType") + " - moved in " + fmtDate(allocation.s("moveInDate")))
                    val pending = requests.any { it.i("roomAllocationId") == allocation.i("roomAllocationId") && it.s("status") == "Pending" }
                    if (pending) Badge("Exit request pending", "warn")
                    else {
                        Field(reason, { reason = it }, "Reason for leaving (10 to 2000 characters)", singleLine = false, minLines = 3)
                        PrimaryButton("Submit exit request", enabled = !act.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                            if (reason.trim().length < 10) toast(ctx, "Please enter a reason with at least 10 characters.")
                            else act.run(onDone = { reason = ""; reload() }) {
                                Api.post("customer/exit-requests", jsonOf("roomAllocationId" to allocation.i("roomAllocationId"), "reason" to reason.trim()))
                            }
                        })
                    }
                    Divider()
                }
            }
            SectionCard("Request history") {
                if (requests.isEmpty()) Muted("You have not submitted any exit requests.")
                requests.forEach { request ->
                    Text(request.s("room"), fontWeight = FontWeight.SemiBold)
                    KeyValue("Submitted", fmtDate(request.s("dateSubmitted"), true))
                    KeyValue("Status", request.s("status"))
                    Text("Reason: " + request.s("reason"), fontSize = 13.sp)
                    if (request.s("decisionNote").isNotBlank()) Muted("Decision note: " + request.s("decisionNote"))
                    Divider()
                }
            }
        }
    }
}

@Composable
fun LinkRow(text: String, onClick: () -> Unit) = LinkButton("$text \u203A", onClick)

@Composable
fun ProfileScreen(nav: NavState) {
    val ctx = LocalContext.current
    val act = rememberActions()
    Load(fetch = { Api.get("customer/profile") }) { data, reload ->
        val u = data.obj().o("user")
        var first by remember { mutableStateOf(u.s("firstName")) }
        var surname by remember { mutableStateOf(u.s("surname")) }
        var phone by remember { mutableStateOf(u.s("phoneNumber")) }
        Page {
            SectionCard("My profile") {
                Field(first, { first = it }, "First name")
                Field(surname, { surname = it }, "Surname")
                Field(u.s("identificationNumber"), {}, "Student / staff number", readOnly = true)
                Field(u.s("email"), {}, "Email address", readOnly = true)
                Field(phone, { phone = it }, "Phone number", keyboard = KeyboardType.Phone)
                PrimaryButton("Save changes", enabled = !act.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    if (first.isBlank() || surname.isBlank()) toast(ctx, "First name and surname are required.")
                    else if (!PhoneRegex.matches(phone.replace(" ", ""))) toast(ctx, PhoneError)
                    else act.run(onDone = { r ->
                        Session.user = r.obj().o("user").also { it.addProperty("role", Session.role) }
                        reload()
                    }) { Api.put("customer/profile", jsonOf("firstName" to first.trim(), "surname" to surname.trim(), "phoneNumber" to phone.replace(" ", ""))) }
                })
            }
            SectionCard("Account information") {
                KeyValue("Account number", data.obj().s("accountNumber"))
                KeyValue("Registered as", u.s("personType"))
                KeyValue("Status", data.obj().s("accountStatus"))
                Muted("Your student/staff number and email cannot be changed here.")
            }
        }
    }
}

@Composable
fun ChangePasswordScreen(nav: NavState) {
    val ctx = LocalContext.current
    var current by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val act = rememberActions()
    Page {
        SectionCard("Change password") {
            Field(current, { current = it }, "Current password", password = true)
            Field(pw, { pw = it }, "New password", password = true)
            StrengthWord(pw)
            Field(confirm, { confirm = it }, "Confirm new password", password = true)
            PrimaryButton("Change password", enabled = !act.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                if (current.isEmpty() || pw.isEmpty()) toast(ctx, "Please fill in every field.")
                else if (pw != confirm) toast(ctx, "New passwords do not match.")
                else act.run(onDone = { nav.home() }) { Api.post("customer/change-password", jsonOf("currentPassword" to current, "newPassword" to pw, "confirmPassword" to confirm)) }
            })
        }
    }
}

@Composable
fun ApplicationsScreen(nav: NavState) {
    val act = rememberActions()
    var withdrawId by remember { mutableStateOf<Int?>(null) }
    Load(fetch = { Api.get("customer/applications") }) { data, reload ->
        Page {
            PrimaryButton("New application", { nav.go(Screen.Apply()) }, Modifier.fillMaxWidth())
            val list = data.arr().objs()
            if (list.isEmpty()) Muted("You have not applied yet. Browse accommodation and press Apply.")
            list.forEach { a ->
                SectionCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(a.s("reference"), fontWeight = FontWeight.Bold)
                        StatusBadge(a.s("status"))
                    }
                    Muted("Submitted " + fmtDate(a.s("submitted")))
                    Text("Rooms: " + a.a("rooms").objs().joinToString("; ") { it.s("accommodation") + " " + it.s("roomNumber") })
                    Muted("Move-in " + fmtDate(a.s("moveInDate")) + " - vehicles: " + a.i("vehicles"))
                    if (a.s("decisionNote").isNotEmpty()) Text("Decision note: " + a.s("decisionNote") + " (" + a.s("decidedBy") + ")", fontSize = 13.sp)
                    if (a.s("status") == "Pending") DangerButton("Withdraw application", { withdrawId = a.i("applicationId") })
                }
            }
        }
        if (withdrawId != null) {
            ConfirmDialog("Withdraw application", "Withdraw this application?", "Withdraw", {
                val id = withdrawId!!
                act.run(onDone = { reload() }) { Api.delete("customer/applications/$id") }
            }, { withdrawId = null })
        }
    }
}

@Composable
fun ApplyScreen(nav: NavState, preselect: Int?) {
    val ctx = LocalContext.current
    val act = rememberActions()
    Load(fetch = {
        val profile = Api.get("customer/profile")
        val rooms = Api.get("customer/applications/available-rooms")
        Pair(profile, rooms)
    }) { data, _ ->
        val user = data.first.obj().o("user")
        val rooms = data.second.arr().objs()
        var loaded by remember { mutableStateOf(false) }
        var prefType by remember { mutableStateOf("") }
        var vehicles by remember { mutableStateOf("0") }
        var moveIn by remember { mutableStateOf(defaultMoveIn()) }
        var notes by remember { mutableStateOf("") }
        var accept by remember { mutableStateOf(false) }
        val selected = remember { mutableStateListOf<Int>().also { if (preselect != null) it.add(preselect) } }

        Page {
            Muted("You may apply for more than one room in a single application, as long as the rooms are available.")
            SectionCard("1. Your profile") {
                SecondaryButton(if (loaded) "Profile loaded" else "Load my profile details", { loaded = true }, Modifier.fillMaxWidth())
                if (loaded) {
                    KeyValue("Full name", user.s("name"))
                    KeyValue(user.s("personType") + " number", user.s("identificationNumber"))
                    KeyValue("Phone", user.s("phoneNumber"))
                    KeyValue("Email", user.s("email"))
                } else Muted("Press the button to copy your saved profile into this application.")
            }
            SectionCard("2. Select your room(s)") {
                if (rooms.isEmpty()) Muted("No rooms are currently available.")
                rooms.forEach { r ->
                    val id = r.i("roomId")
                    Row(Modifier.fillMaxWidth().clickable { if (selected.contains(id)) selected.remove(id) else selected.add(id) }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = selected.contains(id), onCheckedChange = { if (it) { if (!selected.contains(id)) selected.add(id) } else selected.remove(id) })
                        Column(Modifier.weight(1f)) {
                            Text(r.s("accommodationName") + " - " + r.s("roomNumber"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Muted(r.s("roomType") + (if (r.hasValue("rent")) " - " + money(r.d("rent")) + "/month" else ""))
                        }
                    }
                }
            }
            SectionCard("3. Accommodation details") {
                Dropdown("Preferred room type", listOf("" to "No preference") + RoomTypeList.map { it to it }, prefType) { prefType = it }
                Field(vehicles, { vehicles = it.filter { c -> c.isDigit() }.take(2) }, "Number of vehicles", keyboard = KeyboardType.Number)
                Muted("An additional-vehicle parking fee applies from your second vehicle.")
                DateField("Planned move-in date", moveIn, { moveIn = it }, minToday = true, maxMonthsAhead = 12)
                Muted("If you move in mid-month you are billed pro-rata at the end of that month.")
                Field(notes, { notes = it }, "Additional notes", singleLine = false, minLines = 2)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = accept, onCheckedChange = { accept = it })
                    Text("I have read the accommodation rules and conditions", fontSize = 13.sp)
                }
                PrimaryButton("Submit application", enabled = !act.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    val v = vehicles.toIntOrNull() ?: 0
                    val err = when {
                        !loaded -> "Please press 'Load my profile details' first."
                        selected.isEmpty() -> "Please select at least one room."
                        v < 0 || v > 10 -> "Number of vehicles must be between 0 and 10."
                        moveIn.isEmpty() -> "Please choose your planned move-in date."
                        !accept -> "Please confirm that you have read the accommodation rules and conditions."
                        else -> null
                    }
                    if (err != null) toast(ctx, err)
                    else act.run(onDone = { nav.root(Screen.Applications) }) {
                        Api.post("customer/applications", jsonOf(
                            "roomIds" to selected.toList(), "preferredRoomType" to prefType.ifEmpty { null },
                            "numberOfVehicles" to v, "moveInDate" to isoDateTime(moveIn), "notes" to notes.ifBlank { null }, "acceptRules" to accept
                        ))
                    }
                })
            }
        }
    }
}

fun defaultMoveIn(): String {
    val c = Calendar.getInstance()
    c.add(Calendar.DAY_OF_MONTH, 14)
    return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
}

@Composable
fun MaintenanceScreen(nav: NavState) {
    Load(fetch = { Api.get("customer/maintenance") }) { data, reload ->
        Page {
            WarnButton("Report a problem", { nav.go(Screen.ReportProblem) }, Modifier.fillMaxWidth())
            val list = data.arr().objs()
            if (list.isEmpty()) Muted("No maintenance requests yet.")
            list.forEach { m ->
                SectionCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(m.s("category"), fontWeight = FontWeight.Bold)
                        StatusBadge(m.s("status"))
                    }
                    Muted(m.s("room"))
                    Text(m.s("description"))
                    if (m.s("photoUrl").isNotEmpty()) RemoteImage(m.s("photoUrl"), Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(10.dp)))
                    Muted("Submitted " + fmtDate(m.s("submitted")) + " - updated " + fmtDate(m.s("updated")))
                    if (m.s("staffNote").isNotEmpty()) Text("Staff note: " + m.s("staffNote"), fontSize = 13.sp)
                }
            }
            SecondaryButton("Refresh", reload, Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun ReportProblemScreen(nav: NavState) {
    val ctx = LocalContext.current
    val act = rememberActions()
    Load(fetch = { Api.get("customer/maintenance/options") }) { data, _ ->
        val rooms = data.obj().a("rooms").objs()
        val categories = data.obj().a("categories").map { it.asString }
        var roomId by remember { mutableStateOf(if (rooms.size == 1) rooms[0].i("roomId").toString() else "") }
        var category by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        var photo by remember { mutableStateOf<PickedImage?>(null) }
        val pick = rememberImagePicker { photo = it }
        Page {
            SectionCard("Report a maintenance problem") {
                Dropdown("Room", rooms.map { it.i("roomId").toString() to it.s("label") }, roomId) { roomId = it }
                Dropdown("Type of problem", categories.map { it to it }, category) { category = it }
                Field(description, { description = it }, "Describe the problem", singleLine = false, minLines = 4)
                SecondaryButton(if (photo == null) "Add a photo (optional)" else "Photo selected - change", { pick() }, Modifier.fillMaxWidth())
                if (photo != null) Muted("Selected: " + photo!!.name + " (" + (photo!!.bytes.size / 1024) + " KB)")
                PrimaryButton("Submit request", enabled = !act.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    if (roomId.isEmpty()) toast(ctx, "Please select the room the problem is in.")
                    else if (category.isEmpty()) toast(ctx, "Please select the type of problem.")
                    else if (description.trim().length < 10) toast(ctx, "The description must be at least 10 characters.")
                    else act.run(onDone = { nav.root(Screen.Maintenance) }) {
                        Api.multipart("customer/maintenance", mapOf("roomId" to roomId, "category" to category, "description" to description.trim()),
                            "photo", photo?.name ?: "photo.jpg", photo?.bytes, photo?.mime ?: "image/jpeg")
                    }
                })
            }
        }
    }
}

@Composable
fun AppealScreen(nav: NavState) {
    val ctx = LocalContext.current
    val act = rememberActions()
    Load(fetch = { Api.get("customer/appeal") }) { data, reload ->
        val d = data.obj()
        var reason by remember { mutableStateOf("") }
        Page {
            SectionCard("Account status") {
                if (d.b("isSuspended")) {
                    Badge("Suspended", "bad")
                    Text("Reason: " + d.s("reason"))
                } else {
                    Badge("Active", "ok")
                    Muted("Your account is active - there is nothing to appeal.")
                }
            }
            if (d.b("isSuspended")) {
                SectionCard("Submit an appeal") {
                    Field(reason, { reason = it }, "Why should your account be reinstated?", singleLine = false, minLines = 4)
                    PrimaryButton("Submit appeal", enabled = !act.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                        if (reason.trim().length < 10) toast(ctx, "Your appeal must be at least 10 characters.")
                        else act.run(onDone = { reload() }) { Api.post("customer/appeal", jsonOf("reason" to reason.trim())) }
                    })
                }
            }
            val appeals = d.a("appeals").objs()
            if (appeals.isNotEmpty()) {
                SectionCard("My appeals") {
                    appeals.forEach { a ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(fmtDate(a.s("submitted")), fontWeight = FontWeight.SemiBold)
                            StatusBadge(a.s("status"))
                        }
                        Text(a.s("reason"), fontSize = 13.sp)
                        if (a.s("response").isNotEmpty()) Muted("Response: " + a.s("response"))
                        Divider()
                    }
                }
            }
        }
    }
}

@Composable
fun ReviewScreen(nav: NavState) {
    val ctx = LocalContext.current
    val act = rememberActions()
    var rating by remember { mutableStateOf(5) }
    var text by remember { mutableStateOf("") }
    Page {
        SectionCard("How is the service?") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..5).forEach { n ->
                    if (n <= rating) PrimaryButton("\u2605 $n", { rating = n }) else SecondaryButton("\u2606 $n", { rating = n })
                }
            }
            Field(text, { text = it }, "Your feedback", singleLine = false, minLines = 4)
            PrimaryButton("Submit review", enabled = !act.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                if (text.isBlank()) toast(ctx, "Please share your feedback.")
                else act.run(onDone = { nav.home() }) { Api.post("customer/reviews", jsonOf("rating" to rating, "description" to text.trim())) }
            })
        }
    }
}

@Composable
fun NotificationsScreen() {
    Load(fetch = {
        val r = Api.get("notifications")
        Session.unread = 0
        r
    }) { data, _ ->
        Page {
            val list = data.arr().objs()
            if (list.isEmpty()) Muted("No notifications yet. They appear here when something happens on your account.")
            list.forEach { n ->
                SectionCard {
                    Text(n.s("message"))
                    Muted(fmtDate(n.s("date"), true) + if (!n.b("isRead")) "  \u2022 new" else "")
                }
            }
        }
    }
}
