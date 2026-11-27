package za.ac.ufs.estate

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

val PhoneRegex = Regex("^(\\+27|0)[0-9]{9}$")
const val PhoneError = "Enter a valid South African phone number, e.g. 0821234567 or +27821234567."

/** One-word password strength, like the website: Weak, Medium or Strong. */
@Composable
fun StrengthWord(password: String) {
    var score = 0
    if (password.length >= 8) score++
    if (password.any { it.isUpperCase() } && password.any { it.isLowerCase() }) score++
    if (password.any { it.isDigit() }) score++
    if (password.any { !it.isLetterOrDigit() }) score++
    val word = if (password.length < 8) "Weak" else if (score >= 4) "Strong" else if (score == 3) "Medium" else "Weak"
    val color = when (word) { "Strong" -> OkGreen; "Medium" -> Color(0xFFA87400); else -> DangerRed }
    Row {
        Text("Strength: ")
        Text(word, color = color, fontWeight = FontWeight.Bold)
    }
}

private fun idLengthError(personType: String, number: String): String? {
    val len = if (personType == "Student") 10 else 8
    return if (Regex("^[0-9]{$len}$").matches(number.trim())) null
    else if (personType == "Student") "A student number must be exactly 10 digits (numbers only)."
    else "A staff number must be exactly 8 digits (numbers only)."
}

private fun emailError(email: String, number: String): String? {
    val e = email.trim().lowercase()
    if (!Regex("^[0-9]+@ufs4life\\.ac\\.za$").matches(e))
        return "Your email must follow the UFS format: StudentOrStaffNumber@ufs4life.ac.za (for example 2024123456@ufs4life.ac.za)."
    if (e != number.trim() + "@ufs4life.ac.za") return "Your email must be your student/staff number followed by @ufs4life.ac.za."
    return null
}

@Composable
fun LoginScreen(nav: NavState) {
    val ctx = LocalContext.current
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val act = rememberActions()

    Page {
        H1("UFS QwaQwa Estate Accommodation")
        Muted("Browse accommodation without an account, or sign in to apply, pay and report maintenance.")
        SecondaryButton("Browse accommodation", { nav.root(Screen.Browse) }, Modifier.fillMaxWidthCompat())
        SectionCard("Sign in") {
            Field(email, { email = it }, "UFS email address", keyboard = KeyboardType.Email, placeholder = "2024123456@ufs4life.ac.za")
            Field(password, { password = it }, "Password", password = true)
            PrimaryButton("Sign in", enabled = !act.busy, modifier = Modifier.fillMaxWidthCompat(), onClick = {
                if (email.isBlank() || password.isBlank()) {
                    toast(ctx, "Enter your email and password.")
                } else {
                    act.run(showMessage = false, onDone = { r ->
                        val o = r.obj()
                        Session.token = o.s("token")
                        Session.user = o.o("user")
                        toast(ctx, "Welcome, " + o.o("user").s("firstName") + "!")
                        nav.home()
                    }) { Api.post("auth/login", jsonOf("email" to email.trim(), "password" to password)) }
                }
            })
        }
        Row { LinkButton("Create an account", { nav.go(Screen.Register) }) }
        LinkButton("Financial officer: request a password reset", { nav.go(Screen.ForgotPassword) })
        LinkButton("Financial officer: complete an approved reset", { nav.go(Screen.CompleteReset) })
    }
}

@Composable
fun RegisterScreen(nav: NavState) {
    val ctx = LocalContext.current
    var first by remember { mutableStateOf("") }
    var surname by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("Student") }
    var number by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val act = rememberActions()

    Page {
        Muted("This creates your account and personal profile. Accommodation details (vehicles, rooms) are asked later when you apply.")
        SectionCard("Your details") {
            Field(first, { first = it }, "First name")
            Field(surname, { surname = it }, "Surname")
            Dropdown("I am a", listOf("Student" to "Student", "Staff" to "Staff member"), type) { type = it }
            Field(number, { v ->
                val d = v.filter { c -> c.isDigit() }.take(10)
                if (email.isEmpty() || email == "$number@ufs4life.ac.za") email = if (d.isEmpty()) "" else "$d@ufs4life.ac.za"
                number = d
            }, if (type == "Student") "Student number" else "Staff number", keyboard = KeyboardType.Number)
            Field(phone, { phone = it }, "Phone number", keyboard = KeyboardType.Phone, placeholder = "0821234567")
            Field(email, { email = it }, "Email (number@ufs4life.ac.za)", keyboard = KeyboardType.Email)
            Field(password, { password = it }, "Password", password = true)
            StrengthWord(password)
            Field(confirm, { confirm = it }, "Confirm password", password = true)
            PrimaryButton("Register", enabled = !act.busy, modifier = Modifier.fillMaxWidthCompat(), onClick = {
                val err = when {
                    first.isBlank() || surname.isBlank() -> "Please enter your first name and surname."
                    idLengthError(type, number) != null -> idLengthError(type, number)
                    !PhoneRegex.matches(phone.replace(" ", "")) -> PhoneError
                    emailError(email, number) != null -> emailError(email, number)
                    password.isEmpty() -> "Please enter a password."
                    password != confirm -> "Passwords do not match."
                    else -> null
                }
                if (err != null) toast(ctx, err)
                else act.run(onDone = { nav.root(Screen.Login) }) {
                    Api.post("auth/register", jsonOf(
                        "firstName" to first.trim(), "surname" to surname.trim(), "personType" to type,
                        "identificationNumber" to number.trim(), "phoneNumber" to phone.replace(" ", ""),
                        "email" to email.trim(), "password" to password, "confirmPassword" to confirm
                    ))
                }
            })
        }
        LinkButton("Already registered? Sign in", { nav.root(Screen.Login) })
    }
}

@Composable
fun ForgotPasswordScreen(nav: NavState) {
    val ctx = LocalContext.current
    var email by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    val act = rememberActions()
    Page {
        Muted("Financial officers only. The Agent Head reviews every request - there is no automatic reset.")
        SectionCard("Verify your identity") {
            Field(email, { email = it }, "UFS email address", keyboard = KeyboardType.Email)
            Field(number, { number = it }, "Staff number", keyboard = KeyboardType.Number)
            Field(phone, { phone = it }, "Phone number on your profile", keyboard = KeyboardType.Phone)
            Field(reason, { reason = it }, "Reason for the request", singleLine = false, minLines = 3)
            PrimaryButton("Send request to the Agent Head", enabled = !act.busy, modifier = Modifier.fillMaxWidthCompat(), onClick = {
                if (email.isBlank() || number.isBlank() || phone.isBlank() || reason.trim().length < 5) toast(ctx, "Please fill in every field (reason: at least 5 characters).")
                else act.run(onDone = { nav.root(Screen.Login) }) {
                    Api.post("auth/password-reset/request", jsonOf("email" to email.trim(), "identificationNumber" to number.trim(), "phoneNumber" to phone.replace(" ", ""), "reason" to reason.trim()))
                }
            })
        }
    }
}

@Composable
fun CompleteResetScreen(nav: NavState) {
    val ctx = LocalContext.current
    var email by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val act = rememberActions()
    Page {
        Muted("Use this once the Agent Head has approved your request (valid for 24 hours).")
        SectionCard("New password") {
            Field(email, { email = it }, "UFS email address", keyboard = KeyboardType.Email)
            Field(number, { number = it }, "Staff number", keyboard = KeyboardType.Number)
            Field(pw, { pw = it }, "New password", password = true)
            StrengthWord(pw)
            Field(confirm, { confirm = it }, "Confirm password", password = true)
            PrimaryButton("Change password", enabled = !act.busy, modifier = Modifier.fillMaxWidthCompat(), onClick = {
                if (email.isBlank() || number.isBlank() || pw.isBlank()) toast(ctx, "Please fill in every field.")
                else if (pw != confirm) toast(ctx, "Passwords do not match.")
                else act.run(onDone = { nav.root(Screen.Login) }) {
                    Api.post("auth/password-reset/complete", jsonOf("email" to email.trim(), "identificationNumber" to number.trim(), "newPassword" to pw, "confirmPassword" to confirm))
                }
            })
        }
    }
}
