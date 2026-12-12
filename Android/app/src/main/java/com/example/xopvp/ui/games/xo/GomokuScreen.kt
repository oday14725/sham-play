package com.example.xopvp.ui.games.xo

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xopvp.ui.theme.AccentBlue
import com.example.xopvp.ui.theme.AccentPink
import com.example.xopvp.ui.theme.AccentCyan
import com.example.xopvp.ui.theme.AccentViolet
import com.example.xopvp.ui.theme.Emerald
import com.example.xopvp.ui.theme.Gold
import com.example.xopvp.ui.theme.GoldLight
import com.example.xopvp.ui.theme.Ink
import com.example.xopvp.ui.theme.Panel
import com.example.xopvp.ui.theme.PanelRaised
import com.example.xopvp.ui.theme.TextMuted
import com.example.xopvp.ui.theme.TextPrimary
import kotlinx.coroutines.delay
import kotlin.random.Random

private const val BOARD_SIZE = 15
private const val WIN_LENGTH = 5
private val DIRECTIONS = listOf(0 to 1, 1 to 0, 1 to 1, 1 to -1)

@Composable
fun GomokuScreen(onBack: () -> Unit, english: Boolean = false) {
    val board = remember { mutableStateListOf<Char>().apply { repeat(BOARD_SIZE * BOARD_SIZE) { add('.') } } }
    var currentMark by remember { mutableStateOf('X') }
    var isThinking by remember { mutableStateOf(false) }
    var winner by remember { mutableStateOf<Char?>(null) }
    var draw by remember { mutableStateOf(false) }
    var lastMove by remember { mutableIntStateOf(-1) }
    var moves by remember { mutableIntStateOf(0) }

    BackHandler(onBack = onBack)

    fun hasFive(index: Int, mark: Char): Boolean {
        val row = index / BOARD_SIZE
        val col = index % BOARD_SIZE
        for ((dr, dc) in DIRECTIONS) {
            var count = 1
            for (sign in listOf(-1, 1)) {
                var r = row + dr * sign
                var c = col + dc * sign
                while (r in 0 until BOARD_SIZE && c in 0 until BOARD_SIZE &&
                    board[r * BOARD_SIZE + c] == mark
                ) {
                    count++
                    r += dr * sign
                    c += dc * sign
                }
            }
            if (count >= WIN_LENGTH) return true
        }
        return false
    }

    fun wouldWin(index: Int, mark: Char): Boolean {
        val row = index / BOARD_SIZE
        val col = index % BOARD_SIZE
        for ((dr, dc) in DIRECTIONS) {
            var count = 1
            for (sign in listOf(-1, 1)) {
                var r = row + dr * sign
                var c = col + dc * sign
                while (r in 0 until BOARD_SIZE && c in 0 until BOARD_SIZE &&
                    board[r * BOARD_SIZE + c] == mark
                ) {
                    count++
                    r += dr * sign
                    c += dc * sign
                }
            }
            if (count >= WIN_LENGTH) return true
        }
        return false
    }

    // Deliberately easy opponent: it often chooses a random nearby cell and only
    // notices an immediate human win in roughly one move out of three.
    fun chooseComputerMove(): Int {
        val occupied = board.indices.filter { board[it] != '.' }
        if (occupied.isEmpty()) return (BOARD_SIZE / 2) * BOARD_SIZE + (BOARD_SIZE / 2)

        val candidates = board.indices.filter { index ->
            if (board[index] != '.') return@filter false
            val row = index / BOARD_SIZE
            val col = index % BOARD_SIZE
            occupied.any { old ->
                val oldRow = old / BOARD_SIZE
                val oldCol = old % BOARD_SIZE
                kotlin.math.abs(row - oldRow) <= 2 && kotlin.math.abs(col - oldCol) <= 2
            }
        }
        if (candidates.isEmpty()) return board.indexOfFirst { it == '.' }

        val immediateBlocks = candidates.filter { wouldWin(it, 'X') }
        if (immediateBlocks.isNotEmpty() && Random.nextFloat() < 0.35f) {
            return immediateBlocks.random()
        }
        val ownWins = candidates.filter { wouldWin(it, 'O') }
        if (ownWins.isNotEmpty() && Random.nextFloat() < 0.25f) {
            return ownWins.random()
        }
        return candidates.random()
    }

    fun finishTurn(index: Int, mark: Char) {
        board[index] = mark
        lastMove = index
        moves++
        when {
            hasFive(index, mark) -> winner = mark
            board.none { it == '.' } -> draw = true
            else -> currentMark = if (mark == 'X') 'O' else 'X'
        }
    }

    fun playHuman(index: Int) {
        if (winner != null || draw || isThinking || currentMark != 'X' || board[index] != '.') return
        finishTurn(index, 'X')
        if (winner == null && !draw) isThinking = true
    }

    LaunchedEffect(isThinking, winner, draw) {
        if (isThinking && winner == null && !draw) {
            delay(420)
            val move = chooseComputerMove()
            if (move >= 0) finishTurn(move, 'O')
            isThinking = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF091A39), Color(0xFF171A42), Color(0xFF080D21))))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = PanelRaised),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, Brush.linearGradient(listOf(Gold, AccentBlue, AccentViolet)), RoundedCornerShape(18.dp)),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(if (english) "Five in a Row" else "خمسة متتالية", color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                Text(
                    when {
                        winner == 'X' -> if (english) "Great! You won the match." else "أحسنت! فزت بالمباراة."
                        winner == 'O' -> if (english) "The computer won. Try again." else "فاز الكمبيوتر. حاول مرة أخرى."
                        draw -> if (english) "Draw! The board is full." else "تعادل! امتلأت اللوحة."
                        isThinking -> if (english) "Computer thinking..." else "الكمبيوتر يفكر..."
                        currentMark == 'X' -> if (english) "Your turn — place X" else "دورك الآن — ضع X"
                        else -> if (english) "Computer turn" else "دور الكمبيوتر"
                    },
                    color = if (winner == 'X') AccentCyan else GoldLight,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(if (english) "You  X" else "أنت  X", color = AccentCyan, fontWeight = FontWeight.Bold)
                Text(if (english) "Your move" else "ابدأ المباراة", color = TextMuted, fontSize = 10.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(if (english) "Computer  O" else "الكمبيوتر  O", color = AccentPink, fontWeight = FontWeight.Bold)
                Text(if (english) "Easy level" else "مستوى سهل", color = TextMuted, fontSize = 10.sp)
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(BOARD_SIZE),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0A102A))
                .border(2.dp, Brush.linearGradient(listOf(AccentBlue, AccentViolet, AccentPink)), RoundedCornerShape(10.dp))
                .padding(2.dp),
            userScrollEnabled = false,
        ) {
            items(BOARD_SIZE * BOARD_SIZE) { index ->
                val mark = board[index]
                val row = index / BOARD_SIZE
                val col = index % BOARD_SIZE
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .padding(0.6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            if ((row + col) % 2 == 0) Color(0xFF17234A) else Color(0xFF202C59)
                        )
                        .clickable(
                            enabled = !isThinking && winner == null && !draw && currentMark == 'X' && mark == '.',
                            onClick = { playHuman(index) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (mark != '.') {
                        Text(
                            mark.toString(),
                            color = if (mark == 'X') AccentCyan else AccentPink,
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                        )
                    } else if (index == lastMove) {
                        Box(Modifier.fillMaxSize().padding(5.dp).background(Gold.copy(alpha = 0.2f)))
                    }
                }
            }
        }

        Text(if (english) "Moves: $moves • Connect five marks" else "الحركات: $moves  •  الهدف: خمسة رموز متصلة", color = TextMuted, fontSize = 11.sp)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    for (i in board.indices) board[i] = '.'
                    currentMark = 'X'
                    isThinking = false
                    winner = null
                    draw = false
                    lastMove = -1
                    moves = 0
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Panel),
                enabled = !isThinking,
            ) {
                Text(if (english) "Restart match" else "إعادة المباراة", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.weight(1f),
            ) {
                Text(if (english) "Back to games" else "العودة للألعاب", color = Gold)
            }
        }
    }
}
