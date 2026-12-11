package com.example.xopvp.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.SelectionContainer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.text.input.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xopvp.data.remote.ShamApi
import com.example.xopvp.data.remote.ShamApiException
import com.example.xopvp.data.session.SessionStore
import com.example.xopvp.ui.theme.Emerald
import com.example.xopvp.ui.theme.Gold
import com.example.xopvp.ui.theme.Panel
import com.example.xopvp.ui.theme.PanelRaised
import com.example.xopvp.ui.theme.TextMuted
import com.example.xopvp.ui.theme.TextPrimary
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

private data class WithdrawalItem(
    val id: String,
    val amount: String,
    val status: String,
    val createdAt: String,
    val txid: String,
)

@Composable
fun WalletScreen(onOpenAccount: () -> Unit) {
    val context = LocalContext.current
    val session = remember { SessionStore(context.applicationContext).load() }
    val scope = rememberCoroutineScope()

    var balance by remember { mutableStateOf("—") }
    var depositAddress by remember { mutableStateOf("") }
    var paymentsEnabled by remember { mutableStateOf(false) }
    var withdrawalsEnabled by remember { mutableStateOf(false) }
    var minWithdrawal by remember { mutableStateOf(8) }
    var amount by remember { mutableStateOf("") }
    var destination by remember { mutableStateOf("") }
    var txid by remember { mutableStateOf("") }
    var history by remember { mutableStateOf<List<WithdrawalItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var messageIsSuccess by remember { mutableStateOf(false) }
    var requestKey by remember { mutableStateOf(UUID.randomUUID().toString()) }

    suspend fun refresh() {
        val token = session?.token ?: return
        loading = true
        try {
            val response = ShamApi.get("/api/wallet", token)
            val walletData = response.optJSONObject("wallet") ?: JSONObject()
            balance = walletData.optString("balanceCoins", "0")
            depositAddress = walletData.optString("depositAddress", "")
            paymentsEnabled = walletData.optBoolean("paymentsEnabled", false)
            withdrawalsEnabled = walletData.optBoolean("withdrawalsEnabled", false)
            minWithdrawal = walletData.optString("minWithdrawalCoins", "8").toIntOrNull() ?: 8

            val historyResponse = ShamApi.get("/api/wallet/withdrawals", token)
            val items = historyResponse.optJSONArray("withdrawals")
            val parsed = mutableListOf<WithdrawalItem>()
            if (items != null) {
                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    parsed += WithdrawalItem(
                        id = item.optString("id"),
                        amount = item.optString("amountCoins"),
                        status = item.optString("status"),
                        createdAt = item.optString("createdAt"),
                        txid = item.optString("payoutTxid"),
                    )
                }
            }
            history = parsed
        } catch (error: Exception) {
            message = walletError(error)
            messageIsSuccess = false
        } finally {
            loading = false
        }
    }

    LaunchedEffect(session?.token) {
        if (session != null) refresh()
    }

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("محفظة Sham Play", color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 23.sp)
        Text("الإيداع والسحب عبر USDT على شبكة TRON TRC20.", color = TextMuted, fontSize = 12.sp)

        if (session == null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Panel),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("سجّل الدخول لاستخدام المحفظة.", color = TextPrimary, fontWeight = FontWeight.Bold)
                    Button(onClick = onOpenAccount, modifier = Modifier.fillMaxWidth()) {
                        Text("فتح الحساب")
                    }
                }
            }
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = PanelRaised),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("رصيدك المتاح", color = TextMuted, fontSize = 12.sp)
                    Text("$balance Coins", color = Gold, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp)
                    Text("1 Coin = 1 USDT", color = TextMuted, fontSize = 11.sp)
                }
            }

            if (paymentsEnabled && depositAddress.isNotBlank()) {
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("شحن Coins إلى Binance", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("اختر شبكة TRON TRC20 فقط عند إرسال USDT.", color = Gold, fontSize = 12.sp)
                        Text("عنوان الإيداع", color = TextMuted, fontSize = 12.sp)
                        SelectionContainer {
                            Text(depositAddress, color = TextPrimary, fontSize = 13.sp)
                        }
                        OutlinedButton(
                            onClick = { copyText(context, depositAddress) },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("نسخ عنوان Binance", color = Gold) }
                        OutlinedTextField(
                            value = txid,
                            onValueChange = { txid = it.trim() },
                            label = { Text("رقم المعاملة TXID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            enabled = !busy && txid.length == 64,
                            onClick = {
                                busy = true
                                message = "جارٍ التحقق من المعاملة على شبكة TRON..."
                                messageIsSuccess = false
                                scope.launch {
                                    try {
                                        val response = ShamApi.post(
                                            "/api/wallet/deposit",
                                            JSONObject().put("txid", txid.trim().lowercase()),
                                            session.token,
                                        )
                                        val returnedWallet = response.optJSONObject("wallet")
                                        balance = returnedWallet?.optString("balanceCoins", balance) ?: balance
                                        txid = ""
                                        message = "تم تأكيد الإيداع وإضافة Coins إلى رصيدك."
                                        messageIsSuccess = true
                                    } catch (error: Exception) {
                                        message = walletError(error)
                                        messageIsSuccess = false
                                    } finally {
                                        busy = false
                                        refresh()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = PanelRaised),
                        ) { Text("تحقق وأضف Coins", fontWeight = FontWeight.Bold) }
                    }
                }
            }

            if (withdrawalsEnabled) {
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("سحب الرصيد", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("الحد الأدنى $minWithdrawal Coins. التحويل يدوي بعد مراجعة الطلب، على TRON TRC20.", color = TextMuted, fontSize = 12.sp)
                        OutlinedTextField(
                            value = amount,
                            onValueChange = { amount = it.filter(Char::isDigit).take(6) },
                            label = { Text("عدد Coins للسحب") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = destination,
                            onValueChange = { destination = it.trim().take(64) },
                            label = { Text("عنوان محفظة USDT (TRON TRC20)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        val balanceLimit = balance.toDoubleOrNull() ?: 0.0
                        val amountValue = amount.toIntOrNull()
                        Button(
                            enabled = !busy &&
                                amountValue != null &&
                                amountValue >= minWithdrawal &&
                                amountValue.toDouble() <= balanceLimit &&
                                destination.length == 34,
                            onClick = {
                                busy = true
                                message = "جارٍ تقديم طلب السحب..."
                                messageIsSuccess = false
                                scope.launch {
                                    try {
                                        val response = ShamApi.post(
                                            "/api/wallet/withdraw",
                                            JSONObject()
                                                .put("amountCoins", amount.toInt())
                                                .put("destination", destination)
                                                .put("requestKey", requestKey),
                                            session.token,
                                        )
                                        val returnedWallet = response.optJSONObject("wallet")
                                        balance = returnedWallet?.optString("balanceCoins", balance) ?: balance
                                        amount = ""
                                        destination = ""
                                        requestKey = UUID.randomUUID().toString()
                                        message = "تم تقديم طلب السحب. سيُراجع المسؤول الطلب ويرسل USDT يدويًا."
                                        messageIsSuccess = true
                                    } catch (error: Exception) {
                                        message = walletError(error)
                                        messageIsSuccess = false
                                    } finally {
                                        busy = false
                                        refresh()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = PanelRaised),
                        ) { Text("سحب الرصيد", fontWeight = FontWeight.Bold) }
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("طلبات السحب", color = TextPrimary, fontWeight = FontWeight.Bold)
                        OutlinedButton(onClick = { scope.launch { refresh() } }, enabled = !loading) {
                            Text(if (loading) "جارٍ التحديث" else "تحديث", color = Gold)
                        }
                    }
                    if (history.isEmpty()) {
                        Text("لا توجد طلبات سحب بعد.", color = TextMuted, fontSize = 12.sp)
                    } else {
                        history.forEach { item ->
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    "${item.amount} Coins • ${withdrawalStatus(item.status)}",
                                    color = if (item.status == "paid") Emerald else TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                )
                                Text(item.createdAt, color = TextMuted, fontSize = 10.sp)
                                if (item.txid.isNotBlank()) Text("TXID: ${item.txid}", color = TextMuted, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }

        if (message.isNotBlank()) {
            Text(message, color = if (messageIsSuccess) Emerald else Gold, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
    }
}

private fun withdrawalStatus(status: String): String = when (status) {
    "pending" -> "قيد المراجعة"
    "paid" -> "تم التحويل"
    "rejected" -> "مرفوض"
    else -> status
}

private fun copyText(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Sham Play deposit address", text))
}

private fun walletError(error: Exception): String = when (error) {
    is ShamApiException -> when (error.code) {
        "invalid-txid" -> "رقم TXID غير صالح."
        "tx-not-found" -> "لم نعثر على المعاملة في شبكة TRON."
        "tx-not-confirmed" -> "المعاملة لم تصل إلى التأكيد النهائي بعد."
        "txid-used" -> "تم استخدام رقم هذه المعاملة سابقًا."
        "tx-not-for-wallet" -> "المعاملة لا تحتوي على تحويل USDT إلى عنوان الإيداع."
        "tx-failed" -> "فشلت المعاملة على شبكة TRON."
        "invalid-withdrawal-address" -> "عنوان TRON TRC20 غير صالح."
        "withdrawal-minimum" -> "الحد الأدنى للسحب 8 Coins."
        "insufficient-balance" -> "رصيدك غير كافٍ."
        "withdrawals-disabled" -> "السحب غير مفعّل حاليًا."
        "deposit-too-many-attempts" -> "عدد محاولات التحقق كبير. حاول لاحقًا."
        "payments-disabled" -> "الإيداع غير متاح حاليًا."
        else -> "تعذر إكمال الطلب: ${error.code}"
    }
    else -> "تعذر الاتصال بالخادم. تحقق من الإنترنت وحاول مرة أخرى."
}
