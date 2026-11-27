package za.ac.ufs.estate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ------------------------------------------------------------------------------------------------
// Financial officers
// ------------------------------------------------------------------------------------------------

@Composable
fun OfficersScreen(nav: NavState) {
    val act = rememberActions()
    var deleteId by remember { mutableStateOf<Int?>(null) }
    Load(fetch = { Api.get("admin/officers") }) { data, reload ->
        Page {
            PrimaryButton("Add financial officer", { nav.go(Screen.CreateOfficer) }, Modifier.fillMaxWidth())
            Muted("Financial officers cannot register themselves - only you can create and authorise them.")
            val list = data.arr().objs()
            if (list.isEmpty()) Muted("No financial officers yet.")
            list.forEach { o ->
                SectionCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(o.s("name") + (if (o.b("isDemo")) "  [DEMO]" else ""), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        StatusBadge(if (o.b("isAuthorised")) "Authorised" else "Not authorised")
                    }
                    Muted(o.s("identificationNumber") + " - " + o.s("email") + " - " + o.s("phoneNumber"))
                    if (o.b("isLockedOut")) Badge("Locked", "bad")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton("Edit details", { nav.go(Screen.EditOfficer(o.i("userId"))) }, Modifier.weight(1f))
                        if (o.b("isAuthorised")) DangerButton("Revoke access", { act.run(onDone = { reload() }) { Api.post("admin/officers/" + o.i("userId") + "/toggle-authorisation") } }, Modifier.weight(1f), !act.busy)
                        else GoodButton("Authorise", { act.run(onDone = { reload() }) { Api.post("admin/officers/" + o.i("userId") + "/toggle-authorisation") } }, Modifier.weight(1f), !act.busy)
                        SecondaryButton("Delete", { deleteId = o.i("userId") }, Modifier.weight(1f))
                    }
                }
            }
        }
        if (deleteId != null) ConfirmDialog("Delete officer", "Delete this financial officer?", "Delete", {
            val id = deleteId!!
            act.run(onDone = { reload() }) { Api.delete("admin/officers/$id") }
        }, { deleteId = null })
    }
}

@Composable
fun EditOfficerScreen(nav: NavState, id: Int) {
    val act = rememberActions()
    Load(key = id, fetch = { Api.get("admin/officers") }) { data, _ ->
        val officer = data.arr().objs().firstOrNull { it.i("userId") == id }
        var first by remember(id) { mutableStateOf(officer?.s("firstName") ?: "") }
        var surname by remember(id) { mutableStateOf(officer?.s("surname") ?: "") }
        var number by remember(id) { mutableStateOf(officer?.s("identificationNumber") ?: "") }
        var phone by remember(id) { mutableStateOf(officer?.s("phoneNumber") ?: "") }
        var email by remember(id) { mutableStateOf(officer?.s("email") ?: "") }
        Page {
            if (officer == null) Muted("Financial officer not found.")
            else SectionCard("Edit financial officer") {
                Field(first, { first = it }, "First name")
                Field(surname, { surname = it }, "Surname")
                Field(number, { number = it.filter(Char::isDigit).take(8) }, "Staff number (8 digits)", keyboard = KeyboardType.Number)
                Field(phone, { phone = it }, "Phone number", keyboard = KeyboardType.Phone)
                Field(email, { email = it }, "Email", keyboard = KeyboardType.Email)
                Muted("Authorisation is managed separately by the Agent Head.")
                PrimaryButton("Save changes", enabled = !act.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    act.run(onDone = { nav.back() }) {
                        Api.put("admin/officers/$id", jsonOf("firstName" to first.trim(), "surname" to surname.trim(),
                            "identificationNumber" to number, "phoneNumber" to phone.replace(" ", ""), "email" to email.trim()))
                    }
                })
            }
        }
    }
}

@Composable
fun CreateOfficerScreen(nav: NavState) {
    val ctx = LocalContext.current
    val act = rememberActions()
    var first by remember { mutableStateOf("") }
    var surname by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    Page {
        SectionCard("Add financial officer") {
            Field(first, { first = it }, "First name")
            Field(surname, { surname = it }, "Surname")
            Field(number, { v ->
                val d = v.filter { c -> c.isDigit() }.take(8)
                if (email.isEmpty() || email == "$number@ufs4life.ac.za") email = if (d.isEmpty()) "" else "$d@ufs4life.ac.za"
                number = d
            }, "Staff number (8 digits)", keyboard = KeyboardType.Number)
            Field(phone, { phone = it }, "Phone number", keyboard = KeyboardType.Phone)
            Field(email, { email = it }, "Email (staffNumber@ufs4life.ac.za)", keyboard = KeyboardType.Email)
            Field(password, { password = it }, "Password", password = true)
            StrengthWord(password)
            Field(confirm, { confirm = it }, "Confirm password", password = true)
            PrimaryButton("Create & authorise", enabled = !act.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                val err = when {
                    first.isBlank() || surname.isBlank() -> "Please enter the first name and surname."
                    number.length != 8 -> "A staff number must be exactly 8 digits."
                    !PhoneRegex.matches(phone.replace(" ", "")) -> PhoneError
                    email.trim().lowercase() != "$number@ufs4life.ac.za" -> "The email must be the staff number followed by @ufs4life.ac.za."
                    password.isEmpty() -> "Please enter a password."
                    password != confirm -> "Passwords do not match."
                    else -> null
                }
                if (err != null) toast(ctx, err)
                else act.run(onDone = { nav.root(Screen.Officers) }) {
                    Api.post("admin/officers", jsonOf("firstName" to first.trim(), "surname" to surname.trim(), "personType" to "Staff",
                        "identificationNumber" to number, "phoneNumber" to phone.replace(" ", ""), "email" to email.trim(), "password" to password, "confirmPassword" to confirm))
                }
            })
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Password reset requests
// ------------------------------------------------------------------------------------------------

@Composable
fun ResetRequestsScreen() {
    val act = rememberActions()
    var status by remember { mutableStateOf("Pending") }
    var rejectId by remember { mutableStateOf<Int?>(null) }
    val st = rememberLoaded(status) { Api.get("admin/reset-requests", mapOf("status" to status)) }
    Page {
        Muted("Approve to let the officer set a new password within 24 hours.")
        FilterRow(listOf("Pending", "Approved", "Completed", "Rejected", "Expired", "All"), status) { status = it }
        st.Show { data ->
            val list = data.arr().objs()
            if (list.isEmpty()) Muted("No requests in this view.")
            list.forEach { r ->
                SectionCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(r.s("officer"), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        StatusBadge(r.s("status"))
                    }
                    Muted(r.s("identificationNumber") + " - requested " + fmtDate(r.s("requested"), true))
                    Text("Reason: " + r.s("reason"), fontSize = 13.sp)
                    if (r.s("status") == "Pending") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GoodButton("Approve", { act.run(onDone = { st.reload() }) { Api.post("admin/reset-requests/" + r.i("requestId") + "/decision", jsonOf("decision" to "approve")) } }, Modifier.weight(1f), !act.busy)
                            DangerButton("Reject", { rejectId = r.i("requestId") }, Modifier.weight(1f))
                        }
                    } else Muted("Reviewed by " + r.s("reviewedBy") + (if (r.s("adminNote").isNotEmpty()) " - " + r.s("adminNote") else ""))
                }
            }
        }
    }
    if (rejectId != null) PromptDialog("Reject request", "Reason", "Reject", { note ->
        val id = rejectId!!
        act.run(onDone = { st.reload() }) { Api.post("admin/reset-requests/$id/decision", jsonOf("decision" to "reject", "note" to note)) }
    }, { rejectId = null }, required = true)
}

// ------------------------------------------------------------------------------------------------
// Accommodation management (Agent Head)
// ------------------------------------------------------------------------------------------------

@Composable
fun ManageAccommodationScreen(nav: NavState) {
    val act = rememberActions()
    var deleteId by remember { mutableStateOf<Int?>(null) }
    Load(fetch = { Api.get("admin/accommodations") }) { data, reload ->
        Page {
            PrimaryButton("Add accommodation", { nav.go(Screen.AccommodationForm(null)) }, Modifier.fillMaxWidth())
            data.arr().objs().forEach { a ->
                SectionCard {
                    val photos = a.a("photos").objs()
                    if (photos.isNotEmpty()) RemoteImage(photos[0].s("url"), Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(10.dp)))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(a.s("name"), fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                        if (!a.b("isPublished")) Badge("hidden")
                    }
                    Muted(a.s("type") + " - " + a.i("roomsTotal") + " rooms - " + a.i("roomsAvailable") + " available")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton("Rooms & photos", { nav.go(Screen.ManageRooms(a.i("accommodationId"))) }, Modifier.weight(1f))
                        SecondaryButton("Edit", { nav.go(Screen.AccommodationForm(a.i("accommodationId"))) }, Modifier.weight(1f))
                    }
                    DangerButton("Delete", { deleteId = a.i("accommodationId") }, Modifier.fillMaxWidth())
                }
            }
        }
        if (deleteId != null) ConfirmDialog("Delete accommodation", "Delete this accommodation?", "Delete", {
            val id = deleteId!!
            act.run(onDone = { reload() }) { Api.delete("admin/accommodations/$id") }
        }, { deleteId = null })
    }
}

@Composable
fun AccommodationFormScreen(nav: NavState, id: Int?) {
    val ctx = LocalContext.current
    val act = rememberActions()
    Load(key = id, fetch = { Api.get("admin/accommodations") }) { data, _ ->
        val existing = data.arr().objs().firstOrNull { it.i("accommodationId") == id }
        var name by remember { mutableStateOf(existing?.s("name") ?: "") }
        var location by remember { mutableStateOf(existing?.s("location") ?: "") }
        var type by remember { mutableStateOf(existing?.s("type") ?: "Flats") }
        var description by remember { mutableStateOf(existing?.s("description") ?: "") }
        var rules by remember { mutableStateOf(existing?.s("rules") ?: "") }
        var published by remember { mutableStateOf(existing?.b("isPublished") ?: true) }
        Page {
            SectionCard(if (id == null) "Add accommodation" else "Edit accommodation") {
                Field(name, { name = it.take(100) }, "Accommodation name")
                Dropdown("Type", listOf("Flats" to "Flats", "Townhouses" to "Townhouses"), type) { type = it }
                Field(location, { location = it.take(150) }, "Location")
                Field(description, { description = it.take(2000) }, "Description", singleLine = false, minLines = 4)
                Field(rules, { rules = it.take(2000) }, "Rules and conditions", singleLine = false, minLines = 4)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(checked = published, onCheckedChange = { published = it })
                    Text("Show on the public site")
                }
                PrimaryButton("Save", enabled = !act.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    if (name.isBlank() || location.isBlank() || description.isBlank()) toast(ctx, "Enter the name, location and description.")
                    else {
                        val body = jsonOf("accommodationName" to name.trim(), "accommodationLocation" to location.trim(), "accommodationType" to type,
                            "description" to description.trim(), "rules" to rules.trim(), "isPublished" to published)
                        act.run(onDone = { r ->
                            val newId = r.obj().i("accommodationId")
                            if (id == null && newId > 0) nav.root(Screen.ManageRooms(newId)) else nav.back()
                        }) { if (id == null) Api.post("admin/accommodations", body) else Api.put("admin/accommodations/$id", body) }
                    }
                })
            }
        }
    }
}

@Composable
fun ManageRoomsScreen(nav: NavState, id: Int) {
    val ctx = LocalContext.current
    val act = rememberActions()
    var roomNumber by remember { mutableStateOf("") }
    var roomType by remember { mutableStateOf(RoomTypeList[0]) }
    var capacity by remember { mutableStateOf("1") }
    var facilities by remember { mutableStateOf("") }
    var caption by remember { mutableStateOf("") }
    var deleteRoom by remember { mutableStateOf<Int?>(null) }
    var pickedPhoto by remember { mutableStateOf<PickedImage?>(null) }
    val pick = rememberImagePicker { pickedPhoto = it }

    Load(key = id, fetch = {
        val list = Api.get("admin/accommodations")
        val rooms = Api.get("admin/accommodations/$id/rooms")
        Pair(list, rooms)
    }) { data, reload ->
        val acc = data.first.arr().objs().firstOrNull { it.i("accommodationId") == id } ?: com.google.gson.JsonObject()
        Page {
            H1(acc.s("name"))
            SectionCard("Photographs") {
                acc.a("photos").objs().forEach { p ->
                    RemoteImage(p.s("url"), Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(10.dp)))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Muted(p.s("caption"))
                        DangerButton("Remove", { act.run(onDone = { reload() }) { Api.delete("admin/accommodations/photos/" + p.i("photoId")) } })
                    }
                }
                SecondaryButton(if (pickedPhoto == null) "Choose a photo" else "Photo selected - change", { pick() }, Modifier.fillMaxWidth())
                Field(caption, { caption = it.take(150) }, "Caption (optional)")
                PrimaryButton("Upload photo", enabled = !act.busy && pickedPhoto != null, modifier = Modifier.fillMaxWidth(), onClick = {
                    val ph = pickedPhoto
                    if (ph != null) act.run(onDone = { pickedPhoto = null; caption = ""; reload() }) {
                        Api.multipart("admin/accommodations/$id/photos", mapOf("caption" to caption), "photo", ph.name, ph.bytes, ph.mime)
                    }
                })
            }
            SectionCard("Rooms") {
                data.second.arr().objs().forEach { r ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Room " + r.s("roomNumber"), fontWeight = FontWeight.Bold)
                        StatusBadge(r.s("status"))
                    }
                    Muted(r.s("roomType") + " - capacity " + r.i("capacity") + (if (r.hasValue("rent")) " - " + money(r.d("rent")) else ""))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WarnButton(if (r.s("status") == "Under maintenance") "Make available" else "Mark under maintenance",
                            { act.run(onDone = { reload() }) { Api.post("admin/accommodations/rooms/" + r.i("roomId") + "/toggle-maintenance") } }, Modifier.weight(1f), !act.busy)
                        DangerButton("Delete", { deleteRoom = r.i("roomId") }, Modifier.weight(1f))
                    }
                    Divider()
                }
            }
            SectionCard("Add a room") {
                Field(roomNumber, { roomNumber = it.take(20) }, "Room / unit number")
                Dropdown("Room type", RoomTypeList.map { it to it }, roomType) { roomType = it }
                Field(capacity, { capacity = it.filter { c -> c.isDigit() }.take(1) }, "Capacity (1-6)", keyboard = KeyboardType.Number)
                Field(facilities, { facilities = it.take(300) }, "Facilities (comma separated)")
                PrimaryButton("Add room", enabled = !act.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    val cap = capacity.toIntOrNull() ?: 0
                    if (roomNumber.isBlank()) toast(ctx, "Enter a room number.")
                    else if (cap < 1 || cap > 6) toast(ctx, "Capacity must be between 1 and 6.")
                    else act.run(onDone = { roomNumber = ""; facilities = ""; reload() }) {
                        Api.post("admin/accommodations/$id/rooms", jsonOf("roomNumber" to roomNumber.trim(), "roomType" to roomType, "capacity" to cap, "facilities" to facilities.ifBlank { null }))
                    }
                })
            }
        }
        if (deleteRoom != null) ConfirmDialog("Delete room", "Delete this room?", "Delete", {
            val rid = deleteRoom!!
            act.run(onDone = { reload() }) { Api.delete("admin/accommodations/rooms/$rid") }
        }, { deleteRoom = null })
    }
}
