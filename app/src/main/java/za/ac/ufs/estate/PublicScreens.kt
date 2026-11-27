package za.ac.ufs.estate

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Native version of the website's public home page. Its featured listings come from the same API. */
@Composable
fun HomeScreen(nav: NavState) {
    Load(fetch = { Api.get("accommodations") }) { data, _ ->
        val featured = data.arr().objs()
        Page {
            SectionCard {
                RemoteImage("/images/imgufsqq.jpg", Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(14.dp)))
                H1("Student & staff accommodation on the UFS QwaQwa estate")
                Text("Browse flats and townhouses, apply online, pay rent, water and electricity, and report maintenance — all in one place.")
                PrimaryButton("Browse accommodation", { nav.go(Screen.Browse) }, Modifier.fillMaxWidth())
                if (!Session.isLoggedIn) {
                    SecondaryButton("Create an account", { nav.go(Screen.Register) }, Modifier.fillMaxWidth())
                    LinkButton("Already registered? Sign in", { nav.go(Screen.Login) })
                } else {
                    SecondaryButton("Open my dashboard", { nav.home() }, Modifier.fillMaxWidth())
                }
            }

            H1("Featured accommodation")
            if (featured.isEmpty()) {
                SectionCard { Muted("There are no published accommodation listings yet.") }
            } else {
                featured.take(3).forEach { a ->
                    AccommodationCard(a) { nav.go(Screen.AccommodationDetails(a.i("accommodationId"))) }
                }
            }

            H1("Everything you need")
            SectionCard("Browse freely") { Text("See photos, prices and availability without signing in.") }
            SectionCard("Apply online") { Text("Register once and reuse your profile in every application.") }
            SectionCard("Pay what you use") { Text("Rent, water and electricity are calculated from current tariffs.") }
            SectionCard("Report problems") { Text("Residents can report maintenance requests and follow their progress.") }
        }
    }
}

@Composable
fun BrowseScreen(nav: NavState) {
    var type by remember { mutableStateOf("") }
    var roomType by remember { mutableStateOf("") }
    var availableOnly by remember { mutableStateOf(false) }
    val st = rememberLoaded(listOf(type, roomType, availableOnly)) {
        Api.get("accommodations", mapOf("type" to type, "roomType" to roomType, "availableOnly" to if (availableOnly) "true" else null))
    }

    Page {
        Muted("No account needed to browse. Register only when you want to apply.")
        SectionCard("Filter") {
            Dropdown("Type", listOf("" to "All", "Flats" to "Flats", "Townhouses" to "Townhouses"), type) { type = it }
            Dropdown("Room type", listOf("" to "All") + RoomTypeList.map { it to it }, roomType) { roomType = it }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = availableOnly, onCheckedChange = { availableOnly = it })
                Text("Available only")
            }
        }
        st.Show { data ->
            val list = data.arr().objs()
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (list.isEmpty()) Muted("No accommodation matches your filters.")
                list.forEach { a -> AccommodationCard(a) { nav.go(Screen.AccommodationDetails(a.i("accommodationId"))) } }
            }
        }
    }
}

val RoomTypeList = listOf("Single room", "Sharing room (2 students)", "Bachelor flat", "2-bedroom flat", "3-bedroom townhouse")

@Composable
fun AccommodationCard(a: com.google.gson.JsonObject, onClick: () -> Unit) {
    val photos = a.a("photos").objs()
    SectionCard(modifier = Modifier) {
        if (photos.isNotEmpty()) {
            RemoteImage(photos[0].s("url"), Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(12.dp)))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Badge(a.s("type"))
            val avail = a.i("roomsAvailable")
            Badge("$avail of ${a.i("roomsTotal")} available", if (avail > 0) "ok" else "bad")
        }
        Text(a.s("name"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Muted(a.s("location"))
        Text(a.s("description"), fontSize = 13.sp, maxLines = 3)
        if (a.hasValue("fromPrice")) Text("From " + money(a.d("fromPrice")) + " per month", fontWeight = FontWeight.SemiBold)
        PrimaryButton("View rooms, photos & rules", onClick, Modifier.fillMaxWidth())
    }
}

@Composable
fun AccommodationDetailsScreen(nav: NavState, id: Int) {
    val ctx = LocalContext.current
    Load(key = id, fetch = { Api.get("accommodations/$id") }) { data, _ ->
        val a = data.obj()
        Page {
            val photos = a.a("photos").objs()
            if (photos.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    photos.forEach { p ->
                        Column(Modifier.width(280.dp)) {
                            RemoteImage(p.s("url"), Modifier.width(280.dp).height(180.dp).clip(RoundedCornerShape(12.dp)))
                            Muted(p.s("caption"))
                        }
                    }
                }
            }
            H1(a.s("name"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Badge(a.s("type")); Muted(a.s("location")) }
            Text(a.s("description"))

            SectionCard("Rooms and availability") {
                a.a("rooms").objs().forEach { r ->
                    Column(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Room " + r.s("roomNumber"), fontWeight = FontWeight.Bold)
                            StatusBadge(r.s("status"))
                        }
                        Text(r.s("roomType") + " - sleeps " + r.i("capacity"), fontSize = 13.sp)
                        if (r.s("facilities").isNotEmpty()) Muted(r.s("facilities"))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(if (r.hasValue("rent")) money(r.d("rent")) + " / month" else "-", fontWeight = FontWeight.SemiBold)
                            if (r.b("isAvailable") && !Session.isStaff) {
                                PrimaryButton("Apply for this room", {
                                    if (Session.isCustomer) nav.go(Screen.Apply(r.i("roomId")))
                                    else { toast(ctx, "Please sign in or register to apply."); nav.go(Screen.Login) }
                                })
                            }
                        }
                        Divider()
                    }
                }
                if (!Session.isLoggedIn) Muted("You will be asked to register or sign in when you press Apply.")
            }
            SectionCard("Payment rates") {
                a.a("rates").objs().forEach { t ->
                    KeyValue(t.s("name"), money(t.d("currentRate")) + "  " + t.s("unit"))
                }
                Muted("Rent depends on the room type (see the rooms above). You are notified of every tariff change.")
            }
            SectionCard("Rules and conditions") {
                Text(a.s("rules"))
                Muted(a.s("applicationRules"))
            }
        }
    }
}

@Composable
fun RatesScreen() {
    Load(fetch = { Api.get("tariffs") }) { data, reload ->
        Page {
            Muted("Current rates. A rate marked 'upcoming' changes on its effective date.")
            data.arr().objs().forEach { t ->
                SectionCard {
                    Text(t.s("name"), fontWeight = FontWeight.Bold)
                    KeyValue("Rate now", money(t.d("currentRate")) + " " + t.s("unit"))
                    if (t.b("hasUpcomingChange")) {
                        KeyValue("Upcoming", money(t.d("latestRate")) + " from " + fmtDate(t.s("effectiveFrom")))
                    }
                }
            }
            SecondaryButton("Refresh", reload, Modifier.fillMaxWidth())
        }
    }
}
