package za.ac.ufs.estate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PayScreen(nav: NavState) {
    val ctx = LocalContext.current
    val act = rememberActions()
    val card = remember { CardState() }
    var confirm by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }

    Load(fetch = { Api.get("customer/billing/payable") }) { data, _ ->
        val d = data.obj()
        val items = d.a("items").objs()
        val total = items.filter { selected.contains(it.s("key")) }.sumOf { it.d("amount") }

        Page {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Outstanding", money(d.d("outstanding")), Modifier.weight(1f))
                StatTile("Pending acceptance", money(d.d("pendingAcceptance")), Modifier.weight(1f))
            }
            Muted("After you pay, the payment is PENDING until a Financial Officer or the Agent Head accepts it; then it becomes SUCCESSFUL.")
            d.a("warnings").forEach { w ->
                SectionCard { Text(w.asString, color = Color(0xFF7B5A00), fontWeight = FontWeight.SemiBold) }
            }
            SectionCard("Select charges to pay") {
                if (items.isEmpty()) Muted("You have no outstanding charges right now.")
                else SecondaryButton("Select all due charges", {
                    items.filter { !it.b("isAdvance") }.forEach { if (!selected.contains(it.s("key"))) selected.add(it.s("key")) }
                }, Modifier.fillMaxWidth())
                items.forEach { i ->
                    val key = i.s("key")
                    Row(Modifier.fillMaxWidth().clickable { if (selected.contains(key)) selected.remove(key) else selected.add(key) }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = selected.contains(key), onCheckedChange = { if (it) { if (!selected.contains(key)) selected.add(key) } else selected.remove(key) })
                        Column(Modifier.weight(1f)) {
                            Text(i.s("description"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Muted(i.s("note"))
                        }
                        Text(money(i.d("amount")), fontWeight = FontWeight.Bold)
                    }
                    Divider()
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Total selected", fontWeight = FontWeight.SemiBold)
                    Text(money(total), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Maroon)
                }
            }
            SectionCard("Card details") {
                CardForm(card)
                PrimaryButton("Pay now", enabled = !act.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    val errors = card.errors().toMutableList()
                    if (selected.isEmpty()) errors.add(0, "Select at least one charge to pay.")
                    if (errors.isNotEmpty()) toast(ctx, errors.joinToString("\n")) else confirm = true
                })
            }
        }
        if (confirm) {
            ConfirmCardDialog(card, total, onConfirm = {
                act.run(onDone = { r ->
                    val w = r.obj().a("warnings")
                    if (w.size() > 0) toast(ctx, w[0].asString)
                    nav.root(Screen.Receipt(r.obj().o("payment").i("paymentId")))
                }) { Api.post("customer/payments/pay", jsonOf("selectedKeys" to selected.toList(), "card" to card.toJson())) }
            }, onDismiss = { confirm = false })
        }
    }
}

@Composable
fun ElectricityScreen(nav: NavState) {
    val ctx = LocalContext.current
    val act = rememberActions()
    val card = remember { CardState() }
    val clipboard: ClipboardManager = LocalClipboardManager.current
    var units by remember { mutableStateOf("50") }
    var confirm by remember { mutableStateOf(false) }
    var token by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableStateOf(0) }

    Load(key = refresh, fetch = { Api.get("customer/electricity") }) { data, reload ->
        val d = data.obj()
        val rate = d.d("rate")
        val u = units.toDoubleOrNull() ?: 0.0
        val cost = Math.round(u * rate * 100.0) / 100.0
        Page {
            SectionCard("Your electricity") {
                KeyValue("Units available", num2(d.d("units")) + " kWh")
                KeyValue("Current rate", money(rate) + " per unit")
            }
            SectionCard("How many units do you need?") {
                Field(units, { units = it.filter { c -> c.isDigit() || c == '.' }.take(7) }, "Units (kWh)", keyboard = KeyboardType.Decimal)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("20", "50", "100", "200").forEach { q -> SecondaryButton(q, { units = q }) }
                }
                Text("You will pay: " + money(cost), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Maroon)
            }
            SectionCard("Card details") {
                CardForm(card)
                PrimaryButton("Buy units now", enabled = !act.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    val errors = card.errors().toMutableList()
                    if (u < d.d("minUnits") || u > d.d("maxUnits")) errors.add(0, "Enter between " + d.d("minUnits").toInt() + " and " + d.d("maxUnits").toInt() + " units.")
                    if (errors.isNotEmpty()) toast(ctx, errors.joinToString("\n")) else confirm = true
                })
            }
            SectionCard("Recent electricity activity") {
                val tx = d.a("transactions").objs()
                if (tx.isEmpty()) Muted("No activity yet.")
                tx.forEach { t ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(fmtDate(t.s("date")) + " - " + t.s("type"), fontSize = 13.sp)
                            Muted(num2(t.d("units")) + " units @ " + money(t.d("rate")))
                            if (t.s("metroToken").isNotEmpty()) Text("Token " + t.s("metroTokenFormatted"), fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        }
                        Text(money(t.d("amount")))
                    }
                    Divider()
                }
            }
        }
        if (confirm) {
            ConfirmCardDialog(card, cost, onConfirm = {
                act.run(showMessage = false, onDone = { r ->
                    token = r.obj().s("metroTokenFormatted")
                    card.number = ""; card.cvv = ""
                    refresh++
                }) { Api.post("customer/payments/electricity", jsonOf("units" to u, "card" to card.toJson())) }
            }, onDismiss = { confirm = false })
        }
    }
    if (token != null) {
        AlertDialog(
            onDismissRequest = { token = null },
            title = { Text("Electricity purchased") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your Metro Token (20 digits). Enter it on your meter:")
                    TokenBox(token!!)
                }
            },
            confirmButton = { TextButton(onClick = { clipboard.setText(AnnotatedString(token!!.replace(" ", ""))); toast(ctx, "Token copied.") }) { Text("Copy token", color = Maroon, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { token = null }) { Text("Close") } }
        )
    }
}

@Composable
fun TokenBox(token: String) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF8E1)).padding(14.dp),
        contentAlignment = Alignment.Center
    ) { Text(token, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 20.sp) }
}

@Composable
fun HistoryScreen(nav: NavState) {
    var status by remember { mutableStateOf("All") }
    val summary = rememberLoaded(Unit) { Api.get("customer/billing/payable") }
    val charges = rememberLoaded(Unit) { Api.get("customer/charges") }
    val payments = rememberLoaded(status) { Api.get("customer/payments", mapOf("status" to if (status == "All") null else status)) }
    Page {
        summary.Show { d0 ->
            val d = d0.obj()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Outstanding balance", money(d.d("outstanding")), Modifier.weight(1f),
                    if (d.d("pendingAcceptance") > 0) money(d.d("pendingAcceptance")) + " pending acceptance" else null)
            }
        }
        SectionCard("Charges") {
            charges.Show { c0 ->
                val list = c0.arr().objs()
                if (list.isEmpty()) Muted("No charges yet. Charges for a new room are billed at the end of your move-in month.")
                list.take(30).forEach { c ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(c.s("description"), fontSize = 13.sp)
                            Muted("Due " + fmtDate(c.s("dueDate")))
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(money(c.d("amount")), fontWeight = FontWeight.SemiBold)
                            if (c.b("isPaid")) Badge("Paid", "ok") else Badge(money(c.d("balance")) + " due", if (c.b("overdue")) "bad" else "warn")
                        }
                    }
                    Divider()
                }
            }
        }
        FilterRow(listOf("All", "Pending", "Successful", "Failed"), status) { status = it }
        payments.Show { p0 ->
            val list = p0.arr().objs()
            if (list.isEmpty()) Muted("No payments found.")
            list.forEach { p -> PaymentRow(p) { nav.go(Screen.Receipt(p.i("paymentId"))) } }
        }
    }
}

@Composable
fun PaymentRow(p: com.google.gson.JsonObject, customerName: String? = null, onClick: () -> Unit) {
    SectionCard {
        ClickableRow(onClick) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (customerName != null) Text(customerName, fontWeight = FontWeight.Bold)
                    Text(fmtDate(p.s("date"), true) + " - " + p.s("purpose"), fontSize = 13.sp)
                    Muted(p.s("cardBrand") + " ..." + p.s("cardLast4"))
                    Text(money(p.d("amount")), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                StatusBadge(p.s("status"))
            }
        }
    }
}

@Composable
fun ReceiptScreen(nav: NavState, id: Int, staff: Boolean) {
    val act = rememberActions()
    var rejecting by remember { mutableStateOf(false) }
    Load(key = id, fetch = { Api.get(if (staff) "staff/payments/$id" else "customer/payments/$id") }) { data, reload ->
        val root = data.obj()
        val p = if (staff) root.o("payment") else root
        val cust = root.o("customer")
        val status = p.s("status")
        Page {
            SectionCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (status == "Successful") "Payment receipt" else if (status == "Pending") "Payment pending" else "Payment unsuccessful",
                        fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Maroon)
                    StatusBadge(status)
                }
                Muted(fmtDate(p.s("date"), true))
                Divider()
                if (staff) KeyValue("Customer", cust.s("name") + " (" + cust.s("identificationNumber") + ")")
                KeyValue("Purpose", p.s("purpose"))
                KeyValue("Receipt", if (p.s("receiptNumber").isEmpty()) "issued when accepted" else p.s("receiptNumber"))
                KeyValue("Provider ref", p.s("transactionReference"))
                KeyValue("Paid with", p.s("cardBrand") + " ending " + p.s("cardLast4") + " (exp. " + p.s("cardExpiry") + ")")
                KeyValue("Card holder", p.s("cardHolder"))
                if (p.s("decidedBy").isNotEmpty()) KeyValue("Decided by", p.s("decidedBy"))
                Divider()
                val allocs = p.a("allocations").objs()
                if (allocs.isNotEmpty()) {
                    Text("How this payment was allocated", fontWeight = FontWeight.SemiBold)
                    allocs.forEach { a ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(a.s("description"), fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text(money(a.d("amount")), fontSize = 13.sp)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Total", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(money(p.d("amount")), fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Maroon)
                }
            }
            if (status == "Pending") {
                SectionCard {
                    Text("This payment is pending. It becomes successful once a Financial Officer or the Agent Head accepts it, and your balances are updated then.", color = Color(0xFF7B5A00))
                    if (staff) {
                        GoodButton("Accept payment", { act.run(onDone = { reload() }) { Api.post("staff/payments/$id/accept") } }, Modifier.fillMaxWidth(), !act.busy)
                        DangerButton("Reject payment", { rejecting = true }, Modifier.fillMaxWidth(), !act.busy)
                    }
                }
            }
            if (status == "Failed" && p.s("failureReason").isNotEmpty()) {
                SectionCard { Text(p.s("failureReason"), color = DangerRed) }
            }
            if (p.s("metroToken").isNotEmpty()) {
                SectionCard("Your Metro Token") {
                    Muted("20-digit token - enter it on your meter")
                    TokenBox(p.s("metroTokenFormatted"))
                }
            }
        }
        if (rejecting) {
            PromptDialog("Reject payment", "Reason (the customer will see it)", "Reject", { note ->
                act.run(onDone = { reload() }) { Api.post("staff/payments/$id/reject", jsonOf("note" to note)) }
            }, { rejecting = false }, minLength = 5)
        }
    }
}
