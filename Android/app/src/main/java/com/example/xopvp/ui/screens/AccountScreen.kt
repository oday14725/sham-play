package com.example.xopvp.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xopvp.R
import com.example.xopvp.data.remote.ShamApi
import com.example.xopvp.data.remote.ShamApiException
import com.example.xopvp.data.session.SessionStore
import com.example.xopvp.data.session.UserSession
import com.example.xopvp.ui.theme.AccentBlue
import com.example.xopvp.ui.theme.AccentCyan
import com.example.xopvp.ui.theme.AccentPink
import com.example.xopvp.ui.theme.AccentViolet
import com.example.xopvp.ui.theme.Emerald
import com.example.xopvp.ui.theme.Gold
import com.example.xopvp.ui.theme.GoldLight
import com.example.xopvp.ui.theme.Ink
import com.example.xopvp.ui.theme.Panel
import com.example.xopvp.ui.theme.PanelRaised
import com.example.xopvp.ui.theme.TextMuted
import com.example.xopvp.ui.theme.TextPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.roundToInt
import org.json.JSONObject

@Composable
fun AccountScreen(
    english: Boolean = false,
    onSessionChanged: (UserSession?) -> Unit = {},
    onOpenSupport: () -> Unit = {},
) {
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
    var profileUserId by remember { mutableStateOf("") }
    var avatarUpdatedAt by remember { mutableStateOf("") }
    var avatarBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var avatarBusy by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val active = session
        if (uri != null && active != null) {
            scope.launch {
                avatarBusy = true
                try {
                    val encoded = withContext(Dispatchers.IO) { encodeAvatarImage(context, uri) }
                    val response = ShamApi.post(
                        "/api/profile/avatar",
                        JSONObject().put("imageBase64", encoded),
                        active.token,
                    )
                    avatarUpdatedAt = response.optString("avatarUpdatedAt")
                    message = if (english) "Profile photo updated." else "تم تحديث الصورة الشخصية."
                    success = true
                } catch (error: Exception) {
                    message = if (error is ShamApiException && error.code == "invalid-avatar") {
                        if (english) "Choose a valid JPEG image and try again." else "اختر صورة صالحة وحاول مرة أخرى."
                    } else {
                        if (english) "Could not upload the profile photo." else "تعذر رفع الصورة الشخصية."
                    }
                    success = false
                } finally {
                    avatarBusy = false
                }
            }
        }
    }

    LaunchedEffect(session?.token) {
        val active = session
        if (active != null) {
            try {
                val response = ShamApi.get("/api/me", active.token)
                val profile = response.optJSONObject("user")
                profileUserId = profile?.optString("id").orEmpty()
                avatarUpdatedAt = profile?.optString("avatarUpdatedAt").orEmpty().takeUnless { it == "null" }.orEmpty()
            } catch (error: Exception) {
                if (error is ShamApiException && error.httpStatus == 401) {
                    store.clear()
                    session = null
                    onSessionChanged(null)
                    message = if (english) "Your session expired. Please sign in again." else "انتهت الجلسة. سجّل الدخول مرة أخرى."
                    success = false
                }
            }
        }
    }

    LaunchedEffect(profileUserId, avatarUpdatedAt) {
        if (profileUserId.isBlank() || avatarUpdatedAt.isBlank()) {
            avatarBitmap = null
        } else {
            avatarBitmap = try {
                val bytes = ShamApi.getBytes(
                    "/api/users/$profileUserId/avatar?v=${Uri.encode(avatarUpdatedAt)}",
                )
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            } catch (_: Exception) {
                null
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .background(Brush.verticalGradient(listOf(Color(0xFF091A39), Color(0xFF161A42), Color(0xFF080D21))))
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(4.dp))
        ImageBrandHeader(english)
        if (session != null) {
            Card(
                modifier = Modifier.fillMaxWidth().border(1.dp, Brush.linearGradient(listOf(Gold, AccentBlue, AccentViolet)), RoundedCornerShape(26.dp)),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = PanelRaised),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (avatarBitmap != null) {
                        Image(
                            bitmap = avatarBitmap!!,
                            contentDescription = if (english) "Profile photo" else "الصورة الشخصية",
                            modifier = Modifier.size(88.dp).clip(CircleShape),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Box(
                            modifier = Modifier.size(88.dp).clip(CircleShape)
                                .background(Brush.linearGradient(listOf(AccentBlue, AccentViolet, AccentPink))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                session!!.username.take(1).uppercase(),
                                color = Ink,
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Black,
                            )
                        }
                    }
                    Text(
                        if (english) "Welcome back, ${session!!.username}" else "أهلًا بعودتك، ${session!!.username}",
                        color = TextPrimary,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        if (english) "Your profile, wallet and matches are linked to this account."
                        else "ملفك الشخصي ومحفظتك ومبارياتك مرتبطة بهذا الحساب.",
                        color = TextMuted,
                        fontSize = 13.sp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { avatarPicker.launch("image/*") },
                            enabled = !avatarBusy,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                when {
                                    avatarBusy -> if (english) "Uploading..." else "جارٍ الرفع..."
                                    avatarUpdatedAt.isNotBlank() -> if (english) "Change photo" else "تغيير الصورة"
                                    else -> if (english) "Add profile photo" else "إضافة صورة شخصية"
                                },
                                color = AccentCyan,
                            )
                        }
                        if (avatarUpdatedAt.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    val active = session
                                    if (active != null && !avatarBusy) {
                                        scope.launch {
                                            avatarBusy = true
                                            try {
                                                ShamApi.post("/api/profile/avatar", JSONObject().put("remove", true), active.token)
                                                avatarUpdatedAt = ""
                                                avatarBitmap = null
                                                message = if (english) "Profile photo removed." else "تم حذف الصورة الشخصية."
                                                success = true
                                            } catch (_: Exception) {
                                                message = if (english) "Could not remove the photo." else "تعذر حذف الصورة."
                                                success = false
                                            } finally {
                                                avatarBusy = false
                                            }
                                        }
                                    }
                                },
                                enabled = !avatarBusy,
                            ) {
                                Text(if (english) "Remove" else "حذف", color = Gold)
                            }
                        }
                    }
                    Text(
                        if (english) "Use a respectful image. Players can report inappropriate photos."
                        else "استخدم صورة لائقة؛ يستطيع اللاعبون الإبلاغ عن الصور غير المناسبة.",
                        color = TextMuted,
                        fontSize = 10.sp,
                    )
                    OutlinedButton(
                        onClick = {
                            session = null
                            store.clear()
                            onSessionChanged(null)
                            message = if (english) "You have signed out." else "تم تسجيل الخروج."
                            success = true
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text(if (english) "Sign out" else "تسجيل الخروج", color = Gold, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth().border(1.dp, Gold.copy(alpha = 0.24f), RoundedCornerShape(26.dp)),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = PanelRaised),
                elevation = CardDefaults.cardElevation(defaultElevation = 5.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(13.dp),
                ) {
                    Text(
                        if (english) "Your next game starts here" else "مغامرتك تبدأ من هنا",
                        color = TextPrimary,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        if (english) "Sign in to continue, or create a free account in a few steps."
                        else "سجّل الدخول للمتابعة، أو أنشئ حسابًا مجانيًا خلال خطوات بسيطة.",
                        color = TextMuted,
                        fontSize = 12.sp,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(15.dp))
                            .background(Ink)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AuthTab(
                            selected = !isRegister,
                            title = if (english) "Sign in" else "تسجيل الدخول",
                            modifier = Modifier.weight(1f),
                            onClick = { isRegister = false; message = "" },
                        )
                        AuthTab(
                            selected = isRegister,
                            title = if (english) "Create account" else "إنشاء حساب",
                            modifier = Modifier.weight(1f),
                            onClick = { isRegister = true; message = "" },
                        )
                    }

                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text(if (english) "Username" else "اسم المستخدم") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(15.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Gold, unfocusedBorderColor = PanelRaised, focusedLabelColor = Gold, unfocusedLabelColor = TextMuted, cursorColor = Gold, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(if (english) "Password" else "كلمة المرور") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(15.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Gold, unfocusedBorderColor = PanelRaised, focusedLabelColor = Gold, unfocusedLabelColor = TextMuted, cursorColor = Gold, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary),
                    )
                    if (isRegister && password.isNotEmpty() && password.length < 9) {
                        Text(
                            if (english) "Use at least 9 characters. Uppercase letters are not required."
                            else "استخدم 9 أحرف أو أرقام على الأقل، ولا تحتاج إلى أحرف كبيرة.",
                            color = GoldLight,
                            fontSize = 11.sp,
                        )
                    }
                    Button(
                        enabled = !busy && username.isNotBlank() && password.isNotBlank() &&
                            (!isRegister || password.length >= 9),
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
                                    message = if (english) {
                                        if (isRegister) "Account created successfully." else "Signed in successfully."
                                    } else {
                                        if (isRegister) "تم إنشاء الحساب بنجاح." else "تم تسجيل الدخول بنجاح."
                                    }
                                    success = true
                                } catch (error: Exception) {
                                    message = accountError(error, english)
                                    success = false
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
                    ) {
                        Text(
                            when {
                                busy -> if (english) "Connecting..." else "جارٍ الاتصال..."
                                isRegister -> if (english) "Create account" else "إنشاء الحساب"
                                else -> if (english) "Sign in" else "تسجيل الدخول"
                            },
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                        )
                    }
                    if (message.isNotBlank()) {
                        Text(message, color = if (success) Emerald else Gold, fontSize = 12.sp)
                    }
                    Text(
                        if (english) "By continuing, you agree to use Sham Play fairly and responsibly."
                        else "بالمتابعة، توافق على استخدام Sham Play بعدل ومسؤولية.",
                        color = TextMuted,
                        fontSize = 10.sp,
                    )
                }
            }
        }

        SupportContactCard(english = english, onClick = onOpenSupport)
        Text(
            if (english) "Your session is protected with Android Keystore on this device."
            else "تتم حماية جلسة الدخول باستخدام Android Keystore على هذا الجهاز.",
            color = TextMuted,
            fontSize = 10.sp,
        )
        Spacer(Modifier.height(10.dp))
    }
}

private fun encodeAvatarImage(context: Context, uri: Uri): String {
    val sourceBytes = context.contentResolver.openInputStream(uri)?.use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > 10 * 1024 * 1024) throw IOException("image-too-large")
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    } ?: throw IOException("image-unavailable")

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(sourceBytes, 0, sourceBytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("invalid-image")

    var sampleSize = 1
    while (bounds.outWidth / sampleSize > 1024 || bounds.outHeight / sampleSize > 1024) {
        sampleSize *= 2
    }
    val decoded = BitmapFactory.decodeByteArray(
        sourceBytes,
        0,
        sourceBytes.size,
        BitmapFactory.Options().apply { inSampleSize = sampleSize },
    ) ?: throw IOException("invalid-image")

    try {
        var dimension = 256
        while (dimension >= 160) {
            val scale = minOf(
                dimension.toFloat() / decoded.width,
                dimension.toFloat() / decoded.height,
                1f,
            )
            val width = maxOf(1, (decoded.width * scale).roundToInt())
            val height = maxOf(1, (decoded.height * scale).roundToInt())
            val resized = if (width == decoded.width && height == decoded.height) {
                decoded
            } else {
                Bitmap.createScaledBitmap(decoded, width, height, true)
            }
            try {
                for (quality in listOf(84, 76, 68, 60, 54)) {
                    val output = ByteArrayOutputStream()
                    if (!resized.compress(Bitmap.CompressFormat.JPEG, quality, output)) {
                        throw IOException("image-compression-failed")
                    }
                    if (output.size() <= 32 * 1024) {
                        return Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                    }
                }
            } finally {
                if (resized !== decoded) resized.recycle()
            }
            dimension -= 32
        }
    } finally {
        decoded.recycle()
    }
    throw IOException("avatar-too-large")
}

@Composable
private fun ImageBrandHeader(english: Boolean) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        androidx.compose.material3.Surface(
            modifier = Modifier.size(110.dp).border(1.dp, Brush.linearGradient(listOf(Gold, AccentBlue, AccentViolet)), RoundedCornerShape(28.dp)),
            shape = RoundedCornerShape(28.dp),
            color = PanelRaised,
            shadowElevation = 12.dp,
        ) {
            androidx.compose.foundation.Image(
                painter = painterResource(R.drawable.sham_play_emblem),
                contentDescription = "Sham Play",
                contentScale = ContentScale.Crop,
            )
        }
        Text("SHAM PLAY", color = GoldLight, fontSize = 23.sp, fontWeight = FontWeight.Black, letterSpacing = 2.2.sp)
        Text(
            if (english) "PLAY • COMPETE • ENJOY" else "العب • نافس • استمتع",
            color = TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.3.sp,
        )
    }
}

@Composable
private fun AuthTab(
    selected: Boolean,
    title: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) AccentBlue.copy(alpha = 0.25f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(title, color = if (selected) AccentCyan else TextMuted, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

@Composable
private fun SupportContactCard(english: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().border(1.dp, Brush.linearGradient(listOf(AccentViolet, AccentBlue, AccentCyan)), RoundedCornerShape(22.dp)),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = PanelRaised),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            androidx.compose.foundation.Image(
                painter = painterResource(R.drawable.sham_play_support),
                contentDescription = null,
                modifier = Modifier.size(76.dp).clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Crop,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(if (english) "Need a hand?" else "هل تحتاج إلى مساعدة؟", color = TextPrimary, fontWeight = FontWeight.Bold)
                Text(
                    if (english) "Our support team is one tap away."
                    else "فريق الدعم قريب منك، راسلنا مباشرة.",
                    color = TextMuted,
                    fontSize = 11.sp,
                )
                TextButton(onClick = onClick) {
                    Text(if (english) "Contact support" else "تواصل مع الدعم", color = Gold, fontWeight = FontWeight.Bold)
                }
            }
        }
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
