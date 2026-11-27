@file:OptIn(ExperimentalMaterial3Api::class)

package za.ac.ufs.estate

import android.app.DatePickerDialog
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

val Maroon = Color(0xFF7A0019)
val MaroonDark = Color(0xFF560012)
val Gold = Color(0xFFD7A900)
val OkGreen = Color(0xFF1B7A4B)
val DangerRed = Color(0xFFC62828)
val PageBg = Color(0xFFF6F7F9)
val InkSoft = Color(0xFF3D444B)

@Composable
fun UfsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Maroon, onPrimary = Color.White, secondary = InkSoft, background = PageBg, surface = Color.White,
            error = DangerRed
        ),
        content = content
    )
}

fun toast(ctx: Context, message: String) {
    if (message.isNotBlank()) Toast.makeText(ctx, message, Toast.LENGTH_LONG).show()
}

// ------------------------------------------------------------------------------------------------
// Running server calls from buttons (shows the website's message as a toast)
// ------------------------------------------------------------------------------------------------

class Actions(private val scope: CoroutineScope, private val ctx: Context) {
    var busy by mutableStateOf(false)

    fun run(showMessage: Boolean = true, onDone: (com.google.gson.JsonElement) -> Unit = {}, block: suspend () -> com.google.gson.JsonElement) {
        if (busy) return
        scope.launch {
            busy = true
            try {
                val result = block()
                if (showMessage) toast(ctx, result.obj().s("message"))
                onDone(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                toast(ctx, e.message ?: "The request failed.")
            } catch (e: Exception) {
                toast(ctx, "Something went wrong: ${e.message}")
            } finally {
                busy = false
            }
        }
    }
}

@Composable
fun rememberActions(): Actions {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    return remember { Actions(scope, ctx) }
}

// ------------------------------------------------------------------------------------------------
// Loading a screen's data
// ------------------------------------------------------------------------------------------------

sealed class LoadState<out T> {
    object Loading : LoadState<Nothing>()
    class Ok<T>(val data: T) : LoadState<T>()
    class Err(val message: String) : LoadState<Nothing>()
}

@Composable
fun <T> Load(key: Any? = Unit, fetch: suspend () -> T, content: @Composable (T, () -> Unit) -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    var state by remember(key, tick) { mutableStateOf<LoadState<T>>(LoadState.Loading) }
    LaunchedEffect(key, tick) {
        state = LoadState.Loading
        state = try {
            LoadState.Ok(fetch())
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            LoadState.Err(e.message ?: "The request failed.")
        } catch (e: Exception) {
            LoadState.Err("Something went wrong: ${e.message}")
        }
    }
    when (val s = state) {
        is LoadState.Loading -> Page {
            Box(Modifier.fillMaxWidth().height(280.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Maroon)
            }
        }
        is LoadState.Err -> Page {
            Column(
                Modifier.fillMaxWidth().heightIn(min = 280.dp).padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(s.message, color = DangerRed, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Try again", onClick = { tick++ })
            }
        }
        is LoadState.Ok -> content(s.data) { tick++ }
    }
}

// ------------------------------------------------------------------------------------------------
// Layout pieces
// ------------------------------------------------------------------------------------------------

@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(PageBg).verticalScroll(rememberScrollState())
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
        AppFooter()
    }
}

@Composable
fun AppFooter() {
    val footerBackground = Color(0xFF202428)
    val footerSecondary = Color(0xFFB9BEC4)

    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp)).background(footerBackground)
    ) {
        if (maxWidth < 600.dp) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("UFS QwaQwa Estate Accommodation", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("CSIQ 3784 Software Engineering Project", color = footerSecondary, fontSize = 13.sp)
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Created by: 2025706751 NA Mgadi", color = Color.White, fontSize = 13.sp)
                    Text("2025706751@ufs4life.ac.za", color = Color.White, fontSize = 13.sp)
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("UFS QwaQwa Estate Accommodation", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("CSIQ 3784 Software Engineering Project", color = footerSecondary, fontSize = 13.sp)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Created by: 2025706751 NA Mgadi", color = Color.White, fontSize = 13.sp)
                    Text("2025706751@ufs4life.ac.za", color = Color.White, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun SectionCard(title: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title != null) Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Maroon)
            content()
        }
    }
}

@Composable
fun H1(text: String) = Text(text, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Maroon)

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) = Text(text, color = Color(0xFF68717B), fontSize = 13.sp, modifier = modifier)

@Composable
fun KeyValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color(0xFF68717B), fontSize = 14.sp, modifier = Modifier.width(130.dp))
        Text(value, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
fun Divider() = HorizontalDivider(color = Color(0xFFE5E7EB))

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, sub: String? = null) {
    Card(
        modifier = modifier, shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(label.uppercase(), fontSize = 11.sp, color = Color(0xFF68717B), fontWeight = FontWeight.SemiBold)
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Maroon)
            if (sub != null) Text(sub, fontSize = 11.sp, color = Color(0xFF68717B))
        }
    }
}

@Composable
fun Badge(text: String, kind: String = "info") {
    val (bg, fg) = when (kind) {
        "ok" -> Color(0xFFE8F7EF) to Color(0xFF126B3F)
        "warn" -> Color(0xFFFFF5D6) to Color(0xFF7B5A00)
        "bad" -> Color(0xFFFDE9ED) to Color(0xFF8A1830)
        else -> Color(0xFFEEF0F2) to Color(0xFF535B63)
    }
    Text(
        text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 10.dp, vertical = 3.dp)
    )
}

/** Maps a status word to a colour: Successful/Approved/Resolved = green, Pending/In progress = amber, Failed/Rejected = red. */
fun statusKind(status: String): String = when (status.lowercase(Locale.US)) {
    "successful", "approved", "resolved", "active", "authorised", "paid", "available" -> "ok"
    "pending", "in progress", "submitted", "draft", "payment due" -> "warn"
    "failed", "rejected", "suspended", "overdue", "occupied", "expired" -> "bad"
    else -> "info"
}

@Composable
fun StatusBadge(status: String) = Badge(status, statusKind(status))

// ------------------------------------------------------------------------------------------------
// Buttons (clear, high-contrast)
// ------------------------------------------------------------------------------------------------

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Maroon, contentColor = Color.White)
    ) { Text(text, fontWeight = FontWeight.Bold) }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick, enabled = enabled, modifier = modifier,
        shape = RoundedCornerShape(10.dp), border = BorderStroke(2.dp, Maroon),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Maroon)
    ) { Text(text, fontWeight = FontWeight.Bold) }
}

@Composable
fun GoodButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier, shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = OkGreen, contentColor = Color.White)
    ) { Text(text, fontWeight = FontWeight.Bold) }
}

@Composable
fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier, shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = DangerRed, contentColor = Color.White)
    ) { Text(text, fontWeight = FontWeight.Bold) }
}

@Composable
fun WarnButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier, shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF5B800), contentColor = Color(0xFF2B2100))
    ) { Text(text, fontWeight = FontWeight.Bold) }
}

@Composable
fun LinkButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(text, color = Maroon, fontWeight = FontWeight.SemiBold) }
}

// ------------------------------------------------------------------------------------------------
// Inputs
// ------------------------------------------------------------------------------------------------

@Composable
fun Field(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text, password: Boolean = false, singleLine: Boolean = true,
    readOnly: Boolean = false, placeholder: String? = null, minLines: Int = 1
) {
    var passwordVisible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        modifier = modifier.fillMaxWidth(), singleLine = singleLine, readOnly = readOnly, minLines = minLines,
        placeholder = if (placeholder != null) ({ Text(placeholder) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        visualTransformation = if (password && !passwordVisible) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (password) {
            {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    Icon(
                        imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (passwordVisible) "Hide $label" else "Show $label"
                    )
                }
            }
        } else null
    )
}

/** Simple drop-down: options are (value, label) pairs. */
@Composable
fun Dropdown(label: String, options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val current = options.firstOrNull { it.first == selected }?.second ?: "Select..."
    Column(Modifier.fillMaxWidth()) {
        Text(label, fontSize = 12.sp, color = Color(0xFF68717B))
        OutlinedButton(
            onClick = { open = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, Color(0xFF9AA2AA)), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF20242A))
        ) {
            Text(current, modifier = Modifier.weight(1f), maxLines = 1)
            Text("\u25BE")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (value, text) ->
                DropdownMenuItem(text = { Text(text) }, onClick = { onSelect(value); open = false })
            }
        }
    }
}

@Composable
fun DateField(label: String, value: String, onChange: (String) -> Unit, minToday: Boolean = false, maxMonthsAhead: Int = 0) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        Text(label, fontSize = 12.sp, color = Color(0xFF68717B))
        OutlinedButton(
            onClick = {
                val cal = Calendar.getInstance()
                val parts = value.split("-")
                if (parts.size == 3) {
                    cal.set(parts[0].toIntOrNull() ?: cal.get(Calendar.YEAR), (parts[1].toIntOrNull() ?: 1) - 1, parts[2].toIntOrNull() ?: 1)
                }
                val dlg = DatePickerDialog(ctx, { _, y, m, d -> onChange(String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)) },
                    cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
                if (minToday) dlg.datePicker.minDate = System.currentTimeMillis() - 1000
                if (maxMonthsAhead > 0) {
                    val max = Calendar.getInstance(); max.add(Calendar.MONTH, maxMonthsAhead); dlg.datePicker.maxDate = max.timeInMillis
                }
                dlg.show()
            },
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, Color(0xFF9AA2AA)), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF20242A))
        ) { Text(if (value.isEmpty()) "Choose a date" else value, modifier = Modifier.weight(1f)) ; Text("\uD83D\uDCC5") }
    }
}

fun isoDateTime(date: String): String = if (date.length >= 10) date.substring(0, 10) + "T00:00:00" else date

// ------------------------------------------------------------------------------------------------
// Dialogs
// ------------------------------------------------------------------------------------------------

@Composable
fun ConfirmDialog(title: String, message: String, confirmText: String = "Yes", onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(message) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirmText, color = Maroon, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun PromptDialog(
    title: String, label: String, confirmText: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit,
    required: Boolean = false, minLength: Int = 0, initial: String = ""
) {
    var text by remember { mutableStateOf(initial) }
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) },
        text = { Field(text, { text = it }, label, singleLine = false, minLines = 2) },
        confirmButton = {
            TextButton(onClick = {
                if ((required || minLength > 0) && text.trim().length < maxOf(1, minLength)) {
                    toast(ctx, if (minLength > 1) "Please enter at least $minLength characters." else "Please fill this in.")
                } else { onConfirm(text.trim()); onDismiss() }
            }) { Text(confirmText, color = Maroon, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ------------------------------------------------------------------------------------------------
// Bank-card style panels (the gold chip appears only on the personal card and the payment card)
// ------------------------------------------------------------------------------------------------

@Composable
fun Chip() {
    Box(
        Modifier.size(46.dp, 34.dp).clip(RoundedCornerShape(6.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFF7E08A), Color(0xFFD7A900), Color(0xFFB8860B))))
    )
}

@Composable
fun AccountCard(number: String, holder: String, subtitle: String, outstanding: Double, extra: String? = null) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF20242A), Color(0xFF3A4048)))).padding(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Chip()
                Text("UFS", color = Gold, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic, fontSize = 18.sp)
            }
            Text(number, color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 18.sp, letterSpacing = 2.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text("ACCOUNT HOLDER", color = Color(0xFFBBBBBB), fontSize = 9.sp)
                    Text(holder.uppercase(), color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(subtitle, color = Color(0xFFCCCCCC), fontSize = 12.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("OUTSTANDING", color = Color(0xFFBBBBBB), fontSize = 9.sp)
                    Text(money(outstanding), color = Gold, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    if (extra != null) Text(extra, color = Color(0xFFCCCCCC), fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
fun PaymentCardPreview(number: String, holder: String, expiry: String, brand: String) {
    val digits = number.filter { it.isDigit() }
    val shown = if (digits.isEmpty()) "\u2022\u2022\u2022\u2022 \u2022\u2022\u2022\u2022 \u2022\u2022\u2022\u2022 \u2022\u2022\u2022\u2022"
    else digits.mapIndexed { i, c -> if (i < digits.length - 4) '\u2022' else c }.joinToString("").chunked(4).joinToString(" ")
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(Maroon, MaroonDark, Color(0xFF2B0009)))).padding(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Chip()
                Text(brand, color = Color.White, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
            }
            Text(shown, color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 18.sp, letterSpacing = 1.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("CARD HOLDER", color = Color(0xFFDDB8C0), fontSize = 9.sp)
                    Text(if (holder.isBlank()) "NAME ON CARD" else holder.uppercase(), color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("EXPIRES", color = Color(0xFFDDB8C0), fontSize = 9.sp)
                    Text(if (expiry.isBlank()) "MM/YY" else expiry, color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Card form shared by "Pay bills" and "Buy electricity"
// ------------------------------------------------------------------------------------------------

class CardState {
    var holder by mutableStateOf("")
    var number by mutableStateOf("")
    var expiry by mutableStateOf("")
    var cvv by mutableStateOf("")

    val digits: String get() = number.filter { it.isDigit() }

    /** Card type comes from the LENGTH of the number (any digits are accepted). */
    val brand: String
        get() = when {
            digits.length == 15 -> "AMEX"
            digits.length == 16 -> if (digits.startsWith("4")) "VISA" else "MASTERCARD"
            digits.length == 13 || digits.length == 19 -> "VISA"
            else -> ""
        }

    fun errors(): List<String> {
        val e = mutableListOf<String>()
        if (!Regex("^[A-Za-z][A-Za-z '\\-.]{1,59}$").matches(holder.trim())) e.add("Enter the name on the card (letters only).")
        if (digits.length < 13 || digits.length > 19) e.add("The card number must be between 13 and 19 digits.")
        else if (brand.isEmpty()) e.add("Put a valid card number(American Express/Visa/Mastercard)")
        val m = Regex("^(0[1-9]|1[0-2])/(\\d{2})$").matchEntire(expiry.trim())
        if (m == null) e.add("Enter the expiry date as MM/YY.")
        else {
            val month = m.groupValues[1].toInt()
            val year = 2000 + m.groupValues[2].toInt()
            val cal = Calendar.getInstance()
            val nowYear = cal.get(Calendar.YEAR); val nowMonth = cal.get(Calendar.MONTH) + 1
            if (year < nowYear || (year == nowYear && month < nowMonth)) e.add("This card has expired.")
        }
        val need = if (brand == "AMEX") 4 else 3
        if (cvv.length != need || !cvv.all { it.isDigit() }) e.add("The security code must be $need digits.")
        return e
    }

    fun toJson(): com.google.gson.JsonObject =
        jsonOf("cardHolder" to holder.trim(), "cardNumber" to digits, "expiry" to expiry.trim(), "cvv" to cvv)
}

@Composable
fun CardForm(card: CardState) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PaymentCardPreview(card.number, card.holder, card.expiry, card.brand)
        Field(card.holder, { card.holder = it.take(60) }, "Name on card")
        Field(card.number, { v ->
            val d = v.filter { it.isDigit() }.take(19)
            card.number = d.chunked(4).joinToString(" ")
        }, "Card number", keyboard = KeyboardType.Number, placeholder = "4242 4242 4242 4242")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(card.expiry, { v ->
                val d = v.filter { it.isDigit() }.take(4)
                card.expiry = if (d.length > 2) d.substring(0, 2) + "/" + d.substring(2) else d
            }, "Expiry (MM/YY)", modifier = Modifier.weight(1f), keyboard = KeyboardType.Number)
            Field(card.cvv, { card.cvv = it.filter { c -> c.isDigit() }.take(4) }, "CVV", modifier = Modifier.weight(1f), keyboard = KeyboardType.NumberPassword, password = true)
        }
    }
}

/** Shows the card after pressing Pay and asks the customer to confirm. */
@Composable
fun ConfirmCardDialog(card: CardState, amount: Double, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Confirm your payment") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PaymentCardPreview(card.number, card.holder, card.expiry, card.brand)
                Text("You are about to pay ${money(amount)} with this card.")
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text("Confirm & pay", color = Maroon, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Change details") } }
    )
}

@Composable
fun ClickableRow(onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 6.dp), content = content)
}

fun Modifier.fillMaxWidthCompat(): Modifier = this.fillMaxWidth()

// ------------------------------------------------------------------------------------------------
// Inline loading (for screens that have filters and must keep them on screen while the list reloads)
// ------------------------------------------------------------------------------------------------

class LoadedState<T> {
    var value by mutableStateOf<T?>(null)
    var error by mutableStateOf<String?>(null)
    var loading by mutableStateOf(true)
    var tick by mutableIntStateOf(0)
    fun reload() { tick++ }
}

@Composable
fun <T> rememberLoaded(key: Any?, fetch: suspend () -> T): LoadedState<T> {
    val st = remember { LoadedState<T>() }
    LaunchedEffect(key, st.tick) {
        st.loading = true
        st.error = null
        try {
            st.value = fetch()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            st.error = e.message ?: "The request failed."
        } catch (e: Exception) {
            st.error = "Something went wrong: ${e.message}"
        }
        st.loading = false
    }
    return st
}

@Composable
fun <T> LoadedState<T>.Show(content: @Composable (T) -> Unit) {
    val v = value
    val err = error
    if (loading) {
        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Maroon) }
    } else if (err != null) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(err, color = DangerRed, fontWeight = FontWeight.SemiBold)
            PrimaryButton("Try again", { reload() })
        }
    } else if (v != null) {
        content(v)
    }
}

/** A row of filter buttons; the selected one is filled. */
@Composable
fun FilterRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { o ->
            if (o == selected) PrimaryButton(o, { onSelect(o) }) else SecondaryButton(o, { onSelect(o) })
        }
    }
}
