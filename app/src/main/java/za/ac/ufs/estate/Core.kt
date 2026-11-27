package za.ac.ufs.estate

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

// ------------------------------------------------------------------------------------------------
// JSON helpers (the app reads the website's JSON directly, so it keeps working if fields are added)
// ------------------------------------------------------------------------------------------------

fun JsonElement?.obj(): JsonObject = if (this != null && this.isJsonObject) this.asJsonObject else JsonObject()
fun JsonElement?.arr(): JsonArray = if (this != null && this.isJsonArray) this.asJsonArray else JsonArray()
fun JsonArray.objs(): List<JsonObject> = this.map { it.obj() }

private fun JsonObject.prim(key: String): JsonPrimitive? {
    val e = this.get(key)
    return if (e != null && e.isJsonPrimitive) e.asJsonPrimitive else null
}

fun JsonObject.s(key: String, default: String = ""): String = prim(key)?.asString ?: default
fun JsonObject.d(key: String): Double = try { prim(key)?.asDouble ?: 0.0 } catch (e: Exception) { 0.0 }
fun JsonObject.i(key: String): Int = try { prim(key)?.asInt ?: 0 } catch (e: Exception) { 0 }
fun JsonObject.b(key: String): Boolean = try { prim(key)?.asBoolean ?: false } catch (e: Exception) { false }
fun JsonObject.o(key: String): JsonObject = this.get(key).obj()
fun JsonObject.a(key: String): JsonArray = this.get(key).arr()
fun JsonObject.hasValue(key: String): Boolean { val e = this.get(key); return e != null && !e.isJsonNull }

/** Builds a JSON body: jsonOf("email" to "a@b.c", "roomIds" to listOf(1,2)). */
fun jsonOf(vararg pairs: Pair<String, Any?>): JsonObject {
    val o = JsonObject()
    for ((k, v) in pairs) {
        when (v) {
            null -> o.add(k, JsonNull.INSTANCE)
            is String -> o.addProperty(k, v)
            is Boolean -> o.addProperty(k, v)
            is Number -> o.addProperty(k, v)
            is JsonElement -> o.add(k, v)
            is List<*> -> {
                val arr = JsonArray()
                v.forEach { item ->
                    when (item) {
                        is String -> arr.add(item)
                        is Number -> arr.add(item)
                        is Boolean -> arr.add(item)
                        else -> {}
                    }
                }
                o.add(k, arr)
            }
            else -> o.addProperty(k, v.toString())
        }
    }
    return o
}

fun money(v: Double): String = "R" + String.format(Locale.US, "%,.2f", v)
fun num2(v: Double): String = String.format(Locale.US, "%,.2f", v)

private fun parseIso(s: String): Pair<java.util.Date, Boolean>? {
    if (s.length < 10) return null
    return try {
        val hasTime = s.length >= 19
        val text = if (hasTime) s.substring(0, 19) else s.substring(0, 10)
        val f = SimpleDateFormat(if (hasTime) "yyyy-MM-dd'T'HH:mm:ss" else "yyyy-MM-dd", Locale.US)
        val isUtc = s.endsWith("Z")
        f.timeZone = if (isUtc) TimeZone.getTimeZone("UTC") else TimeZone.getDefault()
        val d = f.parse(text) ?: return null
        Pair(d, isUtc)
    } catch (e: Exception) { null }
}

/** "2026-10-18T07:12:00Z" -> "18 Oct 2026 09:12" (local time). Date-only values show without the time. */
fun fmtDate(s: String, withTime: Boolean = false): String {
    val parsed = parseIso(s) ?: return s
    val pattern = if (withTime && parsed.second) "d MMM yyyy HH:mm" else "d MMM yyyy"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(parsed.first)
}

fun fmtMonth(s: String): String {
    val parsed = parseIso(s) ?: return s
    return SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(parsed.first)
}

// ------------------------------------------------------------------------------------------------
// Session: the sign-in token lives in memory only, so closing the app signs the user out.
// ------------------------------------------------------------------------------------------------

object Session {
    lateinit var prefs: SharedPreferences

    /** Fixed to the hosted API. Legacy user-entered emulator URLs are intentionally ignored. */
    val baseUrl: String get() = BuildConfig.DEFAULT_BASE_URL.trim().trimEnd('/')

    var token: String? by mutableStateOf(null)
    var user: JsonObject? by mutableStateOf(null)
    var unread: Int by mutableIntStateOf(0)

    var onExpired: (() -> Unit)? = null

    val role: String get() = user?.s("role") ?: ""
    val isCustomer: Boolean get() = role == "Customer"
    val isAdmin: Boolean get() = role == "Admin"
    val isStaff: Boolean get() = role == "Admin" || role == "FinancialOfficer"
    val isLoggedIn: Boolean get() = token != null

    fun signOut() {
        token = null
        user = null
        unread = 0
    }

    fun expire() {
        signOut()
        Handler(Looper.getMainLooper()).post { onExpired?.invoke() }
    }

    /** Photos come back as site-relative paths such as /images/accommodation/x.svg. */
    fun absoluteUrl(path: String): String =
        if (path.startsWith("http", ignoreCase = true)) path else baseUrl + (if (path.startsWith("/")) path else "/$path")
}

// ------------------------------------------------------------------------------------------------
// API client
// ------------------------------------------------------------------------------------------------

class ApiException(message: String, val code: Int = 0) : Exception(message)

object Api {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private fun buildUrl(path: String, query: Map<String, Any?>): okhttp3.HttpUrl {
        val raw = Session.baseUrl + "/api/" + path.trimStart('/')
        val parsed = raw.toHttpUrlOrNull()
            ?: throw ApiException("The hosted website address is invalid. Check your internet connection and update the app configuration.")
        val builder = parsed.newBuilder()
        for ((k, v) in query) {
            if (v != null && v.toString().isNotEmpty()) builder.addQueryParameter(k, v.toString())
        }
        return builder.build()
    }

    private fun errorMessage(json: JsonElement, code: Int): String {
        val o = json.obj()
        val msg = o.s("message")
        if (msg.isNotEmpty()) return msg
        val errors = o.get("errors")
        if (errors != null) {
            if (errors.isJsonArray && errors.asJsonArray.size() > 0) return errors.asJsonArray[0].asString
            if (errors.isJsonObject) {
                for ((_, v) in errors.asJsonObject.entrySet()) {
                    if (v.isJsonArray && v.asJsonArray.size() > 0) return v.asJsonArray[0].asString
                }
            }
        }
        val title = o.s("title")
        if (title.isNotEmpty()) return title
        return when (code) {
            401 -> "Please sign in again."
            403 -> "You are not allowed to do that."
            404 -> "Not found."
            423 -> "This account is locked."
            else -> "The request failed (error $code)."
        }
    }

    private suspend fun execute(method: String, path: String, query: Map<String, Any?>, body: RequestBody?): JsonElement =
        withContext(Dispatchers.IO) {
            val rb = Request.Builder().url(buildUrl(path, query)).header("Accept", "application/json")
            Session.token?.let { rb.header("Authorization", "Bearer $it") }
            val needsBody = method == "POST" || method == "PUT" || method == "PATCH"
            rb.method(method, if (needsBody) (body ?: "{}".toRequestBody(jsonType)) else body)
            val response = try {
                client.newCall(rb.build()).execute()
            } catch (e: IOException) {
                throw ApiException("Cannot reach the hosted website. Check your internet connection and try again.")
            }
            response.use { r ->
                val text = r.body?.string().orEmpty()
                val json: JsonElement = try { if (text.isBlank()) JsonNull.INSTANCE else JsonParser.parseString(text) } catch (e: Exception) { JsonNull.INSTANCE }
                if (r.isSuccessful) json
                else {
                    if (r.code == 401 && Session.token != null) Session.expire()
                    throw ApiException(errorMessage(json, r.code), r.code)
                }
            }
        }

    /** Best-effort sign-out call on a background thread (the local session is cleared immediately). */
    fun revokeInBackground(token: String) {
        Thread {
            try {
                val url = (Session.baseUrl + "/api/auth/logout").toHttpUrlOrNull() ?: return@Thread
                val req = Request.Builder().url(url).header("Authorization", "Bearer $token")
                    .post("{}".toRequestBody(jsonType)).build()
                client.newCall(req).execute().close()
            } catch (e: Exception) {
                // ignore - the token also expires by itself
            }
        }.start()
    }

    suspend fun get(path: String, query: Map<String, Any?> = emptyMap()): JsonElement = execute("GET", path, query, null)
    suspend fun post(path: String, body: JsonElement? = null): JsonElement =
        execute("POST", path, emptyMap(), (body?.toString() ?: "{}").toRequestBody(jsonType))
    suspend fun put(path: String, body: JsonElement? = null): JsonElement =
        execute("PUT", path, emptyMap(), (body?.toString() ?: "{}").toRequestBody(jsonType))
    suspend fun delete(path: String): JsonElement = execute("DELETE", path, emptyMap(), null)

    /** multipart/form-data with optional single file part (used for photos). */
    suspend fun multipart(
        path: String,
        fields: Map<String, String>,
        fileField: String? = null,
        fileName: String = "photo.jpg",
        bytes: ByteArray? = null,
        mime: String = "image/jpeg"
    ): JsonElement {
        val mb = MultipartBody.Builder().setType(MultipartBody.FORM)
        for ((k, v) in fields) mb.addFormDataPart(k, v)
        if (fileField != null && bytes != null) {
            mb.addFormDataPart(fileField, fileName, bytes.toRequestBody(mime.toMediaType()))
        }
        return execute("POST", path, emptyMap(), mb.build())
    }
}
