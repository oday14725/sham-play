package com.example.xopvp.ui.games.chess

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xopvp.domain.games.ChessEngine
import com.example.xopvp.domain.games.ChessEndReason
import com.example.xopvp.domain.games.ChessMove
import com.example.xopvp.ui.theme.AccentCyan
import com.example.xopvp.ui.theme.AccentPink
import com.example.xopvp.ui.theme.Emerald
import com.example.xopvp.ui.theme.Gold
import com.example.xopvp.ui.theme.Ink
import com.example.xopvp.ui.theme.Panel
import com.example.xopvp.ui.theme.PanelRaised
import com.example.xopvp.ui.theme.TextMuted
import com.example.xopvp.ui.theme.TextPrimary
import kotlinx.coroutines.delay

@Composable
fun ChessLocalScreen(english: Boolean, onBack: () -> Unit) {
    var position by remember { mutableStateOf(ChessEngine.initialPosition()) }
    var selectedSquare by remember { mutableIntStateOf(-1) }
    var pendingPromotion by remember { mutableStateOf<List<ChessMove>>(emptyList()) }
    var lastMove by remember { mutableStateOf<ChessMove?>(null) }
    var computerThinking by remember { mutableStateOf(false) }
    var timedOut by remember { mutableStateOf(false) }
    var claimedDrawReason by remember { mutableStateOf<ChessEndReason?>(null) }
    var secondsLeft by remember { mutableIntStateOf(ChessEngine.TURN_SECONDS) }
    var deadlineAt by remember { mutableLongStateOf(System.currentTimeMillis() + ChessEngine.TURN_SECONDS * 1_000L) }

    val legalMoves = remember(position) { ChessEngine.legalMoves(position) }
    val status = remember(position) { ChessEngine.status(position) }
    val finished = status.finished || timedOut || claimedDrawReason != null
    val highlightedMoves = if (selectedSquare >= 0) legalMoves.filter { it.from == selectedSquare } else emptyList()

    BackHandler(onBack = onBack)

    fun resetGame() {
        position = ChessEngine.initialPosition()
        selectedSquare = -1
        pendingPromotion = emptyList()
        lastMove = null
        computerThinking = false
        timedOut = false
        claimedDrawReason = null
        secondsLeft = ChessEngine.TURN_SECONDS
        deadlineAt = System.currentTimeMillis() + ChessEngine.TURN_SECONDS * 1_000L
    }

    fun commitMove(move: ChessMove) {
        position = ChessEngine.apply(position, move)
        lastMove = move
        selectedSquare = -1
        pendingPromotion = emptyList()
        timedOut = false
        claimedDrawReason = null
        deadlineAt = System.currentTimeMillis() + ChessEngine.TURN_SECONDS * 1_000L
    }

    fun tapSquare(square: Int) {
        if (finished || computerThinking || !position.whiteToMove || pendingPromotion.isNotEmpty()) return
        val piece = position.board[square]
        if (selectedSquare < 0) {
            if (piece != '.' && piece.isUpperCase()) selectedSquare = square
            return
        }
        if (square == selectedSquare) {
            selectedSquare = -1
            return
        }
        if (piece != '.' && piece.isUpperCase()) {
            selectedSquare = square
            return
        }
        val choices = legalMoves.filter { it.from == selectedSquare && it.to == square }
        when {
            choices.size > 1 -> pendingPromotion = choices
            choices.size == 1 -> commitMove(choices.first())
            // Keep the source selected after an invalid destination tap. This lets
            // the player try another square without selecting the piece again.
            else -> Unit
        }
    }

    LaunchedEffect(position, finished) {
        if (!position.whiteToMove && !finished) {
            computerThinking = true
            delay(450)
            val move = ChessEngine.chooseComputerMove(position)
            if (move != null) commitMove(move)
            computerThinking = false
        }
    }

    LaunchedEffect(deadlineAt, position.whiteToMove, finished) {
        if (position.whiteToMove && !finished) {
            while (true) {
                val remaining = ((deadlineAt - System.currentTimeMillis()) / 1_000L + 1).toInt()
                secondsLeft = remaining.coerceIn(0, ChessEngine.TURN_SECONDS)
                if (remaining <= 0) break
                delay(200)
            }
            if (position.whiteToMove && !status.finished) timedOut = true
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF08162D), Ink, Color(0xFF040A16))))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(17.dp),
            colors = CardDefaults.cardColors(containerColor = PanelRaised),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        ) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(if (english) "Chess practice" else "تدريب الشطرنج", color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Text(
                    when {
                        timedOut -> if (english) "Time expired — computer wins." else "انتهى وقتك — فاز الكمبيوتر."
                        claimedDrawReason != null -> if (english) "Draw claimed." else "تم إعلان التعادل."
                        status.reason == ChessEndReason.CHECKMATE -> if (status.winnerIsWhite == true) {
                            if (english) "Checkmate — you win!" else "كش مات — فزت!"
                        } else if (english) "Checkmate — computer wins." else "كش مات — فاز الكمبيوتر."
                        status.reason == ChessEndReason.STALEMATE -> if (english) "Draw — stalemate." else "تعادل — تعادل خانق."
                        status.reason == ChessEndReason.INSUFFICIENT_MATERIAL -> if (english) "Draw — insufficient material." else "تعادل — القطع غير كافية للفوز."
                        status.reason == ChessEndReason.SEVENTY_FIVE_MOVE_RULE -> if (english) "Draw — 75-move rule." else "تعادل — قاعدة 75 نقلة."
                        status.reason == ChessEndReason.FIVEFOLD_REPETITION -> if (english) "Draw — fivefold repetition." else "تعادل — تكرار الوضعية خمس مرات."
                        computerThinking -> if (english) "Computer is thinking..." else "الكمبيوتر يفكر..."
                        status.inCheck -> if (english) "Your king is in check — $secondsLeft s" else "ملكك في كش — $secondsLeft ثانية"
                        else -> if (english) "Your turn — $secondsLeft s" else "دورك — $secondsLeft ثانية"
                    },
                    color = if (finished && status.winnerIsWhite == true) Emerald else Gold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                )
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(if (english) "You · White" else "أنت · الأبيض", color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text(if (english) "Computer · Black" else "الكمبيوتر · الأسود", color = AccentPink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }

        ChessBoardView(
            board = position.board,
            selectedSquare = selectedSquare.takeIf { it >= 0 },
            legalMoves = highlightedMoves,
            lastMove = lastMove,
            enabled = !finished && !computerThinking && position.whiteToMove && pendingPromotion.isEmpty(),
            english = english,
            onSquareTap = ::tapSquare,
        )

        Text(
            when {
                selectedSquare >= 0 && highlightedMoves.isEmpty() ->
                    if (english) "This piece has no legal move. A friendly pawn or piece may be blocking its path."
                    else "لا تملك هذه القطعة نقلة قانونية الآن؛ قد يكون أحد بيادقك أو قطعك يحجب طريقها."
                selectedSquare >= 0 ->
                    (if (english) "Available squares: " else "المربعات المتاحة: ") +
                        highlightedMoves.map { ChessEngine.squareName(it.to) }.distinct().joinToString(", ")
                else ->
                    if (english) "Tap a piece, then tap one of its highlighted squares to move."
                    else "حرّك القطعة بلمستين: اخترها أولاً ثم اختر أحد المربعات المظللة."
            },
            color = if (selectedSquare >= 0 && highlightedMoves.isEmpty()) Gold else TextMuted,
            fontSize = 10.sp,
        )

        if (claimedDrawReason != null) {
            Text(
                if (english) "Draw claimed: ${claimedDrawReason}" else "تمت المطالبة بالتعادل: ${claimedDrawReason}",
                color = Emerald, fontSize = 10.sp, fontWeight = FontWeight.Bold,
            )
        } else if (status.claimableDrawReason != null && !finished && position.whiteToMove) {
            TextButton(onClick = {
                claimedDrawReason = status.claimableDrawReason
                selectedSquare = -1
                pendingPromotion = emptyList()
            }) {
                Text(
                    if (english) "Claim draw" else "المطالبة بالتعادل",
                    color = Gold, fontWeight = FontWeight.Bold,
                )
            }
        }

        Text(
            if (english) "25 seconds per turn · Move ${position.fullmoveNumber}"
            else "25 ثانية لكل دور · النقلة ${position.fullmoveNumber}",
            color = TextMuted,
            fontSize = 10.sp,
        )

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = ::resetGame,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Panel),
            ) { Text(if (english) "New game" else "لعبة جديدة", fontWeight = FontWeight.Bold) }
            OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) {
                Text(if (english) "Back" else "رجوع", color = Gold)
            }
        }
        Spacer(Modifier.size(2.dp))
    }

    if (pendingPromotion.isNotEmpty()) {
        val choices = pendingPromotion
        AlertDialog(
            onDismissRequest = { pendingPromotion = emptyList() },
            title = { Text(if (english) "Promote pawn" else "ترقية البيدق", color = TextPrimary) },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    choices.forEach { move ->
                        TextButton(onClick = { commitMove(move) }) {
                            Text(
                                when (move.promotion) {
                                    'q' -> if (english) "Queen" else "وزير"
                                    'r' -> if (english) "Rook" else "قلعة"
                                    'b' -> if (english) "Bishop" else "فيل"
                                    else -> if (english) "Knight" else "حصان"
                                },
                                color = Gold,
                                fontSize = 10.sp,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingPromotion = emptyList() }) {
                    Text(if (english) "Cancel" else "إلغاء", color = TextMuted)
                }
            },
        )
    }
}
