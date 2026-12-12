package com.example.xopvp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xopvp.data.remote.ShamApi
import com.example.xopvp.data.remote.ShamApiException
import com.example.xopvp.data.session.SessionStore
import com.example.xopvp.data.session.UserSession
import com.example.xopvp.ui.theme.Emerald
import com.example.xopvp.ui.theme.Gold
import com.example.xopvp.ui.theme.Panel
import com.example.xopvp.ui.theme.PanelRaised
import com.example.xopvp.ui.theme.TextMuted
import com.example.xopvp.ui.theme.TextPrimary
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun AccountScreen(english: Boolean = false, onSessionChanged: (UserSession?) -> Unit = {}) {
    val context = LocalContext.current.applicationContext
    val store = remember { SessionStore(context) }
    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf(store.load()) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isRegister by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var success by remember { mutableStateOf(false) }

    LaunchedEffect(session?.token) {
        val active = session
        if (active != null) {
            try {
                ShamApi.get("/api/me", active.token)
            } catch (error: Exception) {
                if (error is ShamApiException && error.httpStatus == 401) {
                    store.clear()
                    session = null
                    onSessionChanged(null)
                    message = if (english) "Session expired. Please sign in again." else "انتهت الجلسة. سجّل الدخول مرة أخرى."
                    success = false
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(if (english) "Sham Play account" else "حساب Sham Play", color = TextPrimary, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
        Text(if (english) "Your account keeps your balance, requests and matches." else "حسابك يحفظ رصيدك وطلباتك ومبارياتك.", color = TextMuted, fontSize = 13.sp)

        if (session != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Panel),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(if (english) "Welcome ${session!!.username}" else "أهلًا ${session!!.username}", color = Emerald, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(if (english) "You are signed in and can use the wallet and online matches." else "تم تسجيل الدخول. يمكنك الآن استخدام المحفظة ومباريات الإنترنت.", color = TextMuted, fontSize = 13.sp)
                    OutlinedButton(
                        onClick = {
                            val old = session
                            session = null
                            onSessionChanged(null)
                            store.clear()
                            message = if (english) "Signed out from ${old?.username ?: "account"}." else "تم تسجيل الخروج من ${old?.username ?: "الحساب"}."
                            success = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (english) "Sign out" else "تسجيل الخروج", color = Gold)
                    }
                }
            }
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = Panel),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        if (isRegister) { if (english) "Create account" else "إنشاء حساب جديد" } else { if (english) "Sign in" else "تسجيل الدخول" },
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text(if (english) "Username" else "اسم المستخدم") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(if (english) "Password" else "كلمة المرور") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    if (isRegister && password.isNotEmpty() && password.length < 9) {
                        Text(
                            if (english) "Password must be at least 9 characters (letters or numbers)."
                            else "كلمة المرور يجب أن تكون 9 أحرف أو أرقام على الأقل.",
                            color = Gold,
                            fontSize = 12.sp,
                        )
                    }
                    Button(
                        enabled = !busy && username.isNotBlank() && password.isNotBlank() && (!isRegister || password.length >= 9),
                        onClick = {
                            busy = true
                            message = ""
                            scope.launch {
                                try {
                                    val body = JSONObject()
                                        .put("username", username.trim())
                                        .put("password", password)
                                    val endpoint = if (isRegister) "/api/register" else "/api/login"
                                    val response = ShamApi.post(endpoint, body)
                                    val token = response.optString("token")
                                    val user = response.optJSONObject("user")
                                    val signedName = user?.optString("username").orEmpty().ifBlank { username.trim() }
                                    if (token.isBlank()) error("لم يستلم التطبيق رمز جلسة صالحًا من الخادم.")
                                    val saved = UserSession(token, signedName)
                                    store.save(saved)
                                    session = saved
                                    onSessionChanged(saved)
                                    password = ""
                                    message = if (english) { if (isRegister) "Account created and signed in." else "Signed in successfully." } else { if (isRegister) "تم إنشاء الحساب وتسجيل الدخول." else "تم تسجيل الدخول بنجاح." }
                                    success = true
                                } catch (error: Exception) {
                                    message = accountError(error, english)
                                    success = false
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = PanelRaised),
                    ) {
                        Text(
                            when {
                                busy -> if (english) "Connecting..." else "جارٍ الاتصال..."
                                isRegister -> if (english) "Create account" else "إنشاء الحساب"
                                else -> if (english) "Sign in" else "دخول"
                            },
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            isRegister = !isRegister
                            message = ""
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (isRegister) { if (english) "Already have an account? Sign in" else "لديك حساب؟ سجّل الدخول" } else { if (english) "New here? Create an account" else "ليس لديك حساب؟ أنشئ حسابًا" },
                            color = Gold,
                        )
                    }
                    if (message.isNotBlank()) {
                        Text(message, color = if (success) Emerald else Gold, fontSize = 12.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            if (english) "Your session token is encrypted with Android Keystore on this device." else "يتم حفظ رمز الجلسة مشفرًا باستخدام Android Keystore على هذا الجهاز.",
            color = TextMuted,
            fontSize = 11.sp,
        )
    }
}

private fun accountError(error: Exception, english: Boolean): String = if (english) when (error) {
    is ShamApiException -> when (error.code) {
        "invalid-credentials" -> "Incorrect username or password."
        "username-taken" -> "That username is already taken."
        "invalid-username" -> "Use 3–24 English letters, numbers or underscores."
        "invalid-password" -> "Password must be 9–128 characters."
        "too-many-attempts" -> "Too many attempts. Please try again later."
        else -> "Could not complete the request: ${error.code}"
    }
    else -> "Could not connect. Check your internet connection."
} else when (error) {
    is ShamApiException -> when (error.code) {
        "invalid-credentials" -> "اسم المستخدم أو كلمة المرور غير صحيحين."
        "username-taken" -> "اسم المستخدم مستخدم بالفعل."
        "invalid-username" -> "استخدم 3 إلى 24 حرفًا إنجليزيًا أو رقمًا أو _."
        "invalid-password" -> "كلمة المرور يجب أن تكون بين 9 و128 حرفًا."
        "too-many-attempts" -> "محاولات كثيرة. انتظر قليلًا ثم حاول مرة أخرى."
        "server-error" -> "تعذّر الاتصال بالخادم. حاول لاحقًا."
        else -> "تعذّر إكمال الطلب: ${error.code}"
    }
    else -> "تعذّر الاتصال بالخادم. تحقق من الإنترنت وحاول مرة أخرى."
}
