package com.example.xopvp.ui.games.chess

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xopvp.domain.games.chess.*
import com.example.xopvp.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs

private const val LOCAL_CHESS_TURN_MS = 25_000L
private val LocalLightSquare = Color(0xFFE6D5B6)
private val LocalDarkSquare = Color(0xFF526D65)
private val LocalFiles = "abcdefgh"

private fun localPieceGlyph(piece: ChessPiece): String = when (piece.side) {
    ChessSide.WHITE -> when (piece.type) {
        ChessPieceType.KING -> "♔"; ChessPieceType.QUEEN -> "♕"; ChessPieceType.ROOK -> "♖"
        ChessPieceType.BISHOP -> "♗"; ChessPieceType.KNIGHT -> "♘"; ChessPieceType.PAWN -> "♙"
    }
    ChessSide.BLACK -> when (piece.type) {
        ChessPieceType.KING -> "♚"; ChessPieceType.QUEEN -> "♛"; ChessPieceType.ROOK -> "♜"
        ChessPieceType.BISHOP -> "♝"; ChessPieceType.KNIGHT -> "♞"; ChessPieceType.PAWN -> "♟"
    }
}

@Composable
fun ChessLocalScreen(onBack: () -> Unit, english: Boolean = false, againstComputer: Boolean = false) {
    val positions = remember { mutableStateListOf(ChessEngine.initialPosition()) }
    val position = positions.last()
    val gameStatus = remember(position) { ChessEngine.status(position) }
    val legalMoves = remember(position) { position.legalMoves() }
    var selected by remember { mutableIntStateOf(-1) }
    var promotion by remember { mutableStateOf<List<ChessMove>>(emptyList()) }
    var lastMove by remember { mutableStateOf<ChessMove?>(null) }
    var deadlineAt by remember { mutableStateOf(System.currentTimeMillis() + LOCAL_CHESS_TURN_MS) }
    var secondsLeft by remember { mutableIntStateOf(25) }
    var resignDialog by remember { mutableStateOf(false) }
    var resignedWinner by remember { mutableStateOf<ChessSide?>(null) }
    var claimedDraw by remember { mutableStateOf(false) }
    var autoMoveNotice by remember { mutableStateOf("") }
    var thinking by remember { mutableStateOf(false) }
    val aiTurn = againstComputer && position.sideToMove == ChessSide.BLACK
    val isOver = gameStatus.isOver || resignedWinner != null || claimedDraw
    val targets = if (selected >= 0) legalMoves.filter { it.from == selected }.map { it.to }.toSet() else emptySet()

    fun commit(move: ChessMove, automaticMove: Boolean = false, computerMove: Boolean = false) {
        positions.add(position.play(move))
        if (automaticMove) {
            autoMoveNotice = if (english) "Time expired: the computer made one move for this side." else "انتهى الوقت: نفّذ الكمبيوتر نقلة واحدة عن صاحب الدور."
        } else if (!computerMove) {
            autoMoveNotice = ""
        }
        lastMove = move
        selected = -1
        promotion = emptyList()
        deadlineAt = System.currentTimeMillis() + LOCAL_CHESS_TURN_MS
        secondsLeft = 25
        thinking = false
    }
    fun restart() {
        positions.clear(); positions.add(ChessEngine.initialPosition())
        selected = -1; promotion = emptyList(); lastMove = null; resignedWinner = null; claimedDraw = false; autoMoveNotice = ""
        deadlineAt = System.currentTimeMillis() + LOCAL_CHESS_TURN_MS
        secondsLeft = 25; thinking = false
    }
    fun undo() {
        if (positions.size <= 1) return
        positions.removeAt(positions.lastIndex)
        if (againstComputer && positions.last().sideToMove == ChessSide.BLACK && positions.size > 1) {
            positions.removeAt(positions.lastIndex)
        }
        selected = -1; promotion = emptyList(); resignedWinner = null; claimedDraw = false; autoMoveNotice = ""; lastMove = null
        deadlineAt = System.currentTimeMillis() + LOCAL_CHESS_TURN_MS
        secondsLeft = 25; thinking = false
    }
    fun tap(square: Int) {
        if (isOver || promotion.isNotEmpty() || thinking || aiTurn) return
        val piece = position.pieceAt(square)
        if (selected < 0) {
            if (piece?.side == position.sideToMove) selected = square
            return
        }
        if (square == selected) { selected = -1; return }
        if (piece?.side == position.sideToMove) { selected = square; return }
        val choices = legalMoves.filter { it.from == selected && it.to == square }
        when {
            choices.size > 1 -> promotion = choices
            choices.size == 1 -> commit(choices.single())
            else -> selected = -1
        }
    }

    BackHandler(onBack = onBack)

    LaunchedEffect(position, againstComputer, isOver) {
        if (againstComputer && position.sideToMove == ChessSide.BLACK && !isOver) {
            thinking = true
            delay(350)
            val move = withContext(Dispatchers.Default) { ChessAi.chooseMediumMove(position) }
            if (positions.lastOrNull() == position && move != null && resignedWinner == null) commit(move, computerMove = true)
            else thinking = false
        }
    }
    LaunchedEffect(position, deadlineAt, isOver, aiTurn) {
        if (isOver || aiTurn) return@LaunchedEffect
        while (positions.lastOrNull() == position && !isOver) {
            val remaining = (deadlineAt - System.currentTimeMillis()).coerceAtLeast(0L)
            secondsLeft = ((remaining + 999L) / 1_000L).toInt().coerceIn(0, 25)
            if (remaining <= 0L) break
            delay(200L.coerceAtMost(remaining))
        }
        if (positions.lastOrNull() == position && !isOver && !aiTurn && System.currentTimeMillis() >= deadlineAt) {
            thinking = true
            val automatic = withContext(Dispatchers.Default) { ChessAi.chooseMediumMove(position) }
            if (positions.lastOrNull() == position && automatic != null && resignedWinner == null) commit(automatic, automaticMove = true)
            else thinking = false
        }
    }

    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF080F1D), Color(0xFF142139), Color(0xFF080D1C)))).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Card(
            Modifier.fillMaxWidth().border(1.dp, Brush.linearGradient(listOf(Gold, AccentCyan.copy(alpha = .4f), AccentViolet)), RoundedCornerShape(18.dp)),
            shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = PanelRaised),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("SHAM PLAY  •  CHESS", color = Gold, fontWeight = FontWeight.Black, fontSize = 9.sp, letterSpacing = 1.sp)
                    Text(if (againstComputer) if (english) "Medium computer" else "ضد الكمبيوتر · متوسط" else if (english) "Local two-player" else "لاعبان على نفس الجهاز", color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(if (english) "TURN CLOCK" else "وقت النقلة", color = TextMuted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    Text(if (aiTurn || isOver) "—" else "00:${secondsLeft.toString().padStart(2, '0')}", color = if (secondsLeft <= 5 && !aiTurn && !isOver) Color(0xFFFF8175) else GoldLight, fontSize = 20.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        LocalPlayerBar(if (english) "BLACK · " + (if (againstComputer) "COMPUTER" else "PLAYER 2") else if (againstComputer) "الأسود · الكمبيوتر" else "الأسود · اللاعب الثاني",
            position.sideToMove == ChessSide.BLACK && !isOver, AccentCyan,
            if (thinking && aiTurn) if (english) "THINKING" else "يفكر الآن" else null, english)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(if (english) "MOVE ${position.fullmoveNumber}" else "النقلة ${position.fullmoveNumber}", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(
                when {
                    claimedDraw -> if (english) "Draw claimed" else "تم إعلان التعادل"
                    resignedWinner != null -> if (english) "${sideName(resignedWinner!!, true)} wins by resignation" else "فاز ${sideName(resignedWinner!!, false)} بالانسحاب"
                    gameStatus.isCheckmate -> if (english) "CHECKMATE · ${sideName(gameStatus.winner!!, true)} wins" else "كش مات · فاز ${sideName(gameStatus.winner!!, false)}"
                    gameStatus.drawReason != null -> if (english) "DRAW · ${gameStatus.drawReason}" else "تعادل · ${gameStatus.drawReason}"
                    gameStatus.inCheck -> if (english) "CHECK!" else "كش!"
                    thinking -> if (english) "Computer is thinking..." else "الكمبيوتر يفكر..."
                    aiTurn -> if (english) "Computer to move" else "دور الكمبيوتر"
                    else -> if (english) "${sideName(position.sideToMove, true)} to move" else "دور ${sideName(position.sideToMove, false)}"
                },
                color = if (gameStatus.inCheck && !isOver) Color(0xFFFF8B80) else TextMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
            )
        }

        Surface(Modifier.fillMaxWidth().shadow(12.dp, RoundedCornerShape(14.dp)), shape = RoundedCornerShape(14.dp), color = Color(0xFF1D2D40), border = BorderStroke(1.dp, Gold.copy(alpha = .38f))) {
            Column(Modifier.padding(4.dp)) {
                for (row in 0..7) Row(Modifier.fillMaxWidth()) {
                    for (file in 0..7) {
                        val square = row * 8 + file
                        val piece = position.pieceAt(square)
                        val light = (row + file) % 2 == 0
                        val last = lastMove?.let { it.from == square || it.to == square } == true
                        val squareColor = when {
                            selected == square -> Color(0xFFC59A43)
                            square in targets -> if (piece == null) Color(0xFF89AD7E) else Color(0xFFDBB46F)
                            last -> if (light) Color(0xFFE2C76E) else Color(0xFFB89B4D)
                            light -> LocalLightSquare
                            else -> LocalDarkSquare
                        }
                        Box(Modifier.weight(1f).aspectRatio(1f).background(squareColor).clickable(enabled = !isOver && !thinking && !aiTurn && promotion.isEmpty()) { tap(square) }, contentAlignment = Alignment.Center) {
                            if (square in targets && piece == null) Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFF29483A).copy(alpha = .72f)))
                            if (piece != null) RealisticChessPiece(piece)
                            if (file == 0) Text((8 - row).toString(), Modifier.align(Alignment.TopStart).padding(start = 2.dp, top = 1.dp), color = if (light) LocalDarkSquare else LocalLightSquare, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                            if (row == 7) Text(LocalFiles[file].toString(), Modifier.align(Alignment.BottomEnd).padding(end = 2.dp), color = if (light) LocalDarkSquare else LocalLightSquare, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        LocalPlayerBar(if (english) "WHITE · PLAYER 1" else "الأبيض · اللاعب الأول", position.sideToMove == ChessSide.WHITE && !isOver, GoldLight, if (againstComputer) if (english) "YOU" else "أنت" else null, english)
        if (autoMoveNotice.isNotBlank() && !isOver) Text(autoMoveNotice, color = AccentCyan, fontWeight = FontWeight.SemiBold, fontSize = 10.sp)
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(11.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
            Text(if (english) "Each turn lasts 25 seconds. If it expires, the computer plays one move for the active side."
                else "مدة كل دور 25 ثانية. عند انتهائه ينفّذ الكمبيوتر نقلة واحدة عن صاحب الدور.",
                Modifier.padding(horizontal = 10.dp, vertical = 7.dp), color = TextMuted, fontSize = 9.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            OutlinedButton(onClick = { undo() }, enabled = positions.size > 1 && promotion.isEmpty() && !thinking, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 7.dp, vertical = 8.dp), border = BorderStroke(1.dp, AccentCyan.copy(alpha = .6f))) {
                Text(if (english) "Undo" else "تراجع", color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
            Button(onClick = { restart() }, modifier = Modifier.weight(1.2f), contentPadding = PaddingValues(horizontal = 7.dp, vertical = 8.dp), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) {
                Text(if (english) "New game" else "لعبة جديدة", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
            }
            OutlinedButton(onClick = { resignDialog = true }, enabled = !isOver && !thinking, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 7.dp, vertical = 8.dp), border = BorderStroke(1.dp, Color(0xFFFF8175).copy(alpha = .7f))) {
                Text(if (english) "Resign" else "انسحاب", color = Color(0xFFFF9A8F), fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 7.dp)) {
            Text(if (english) "Back to chess" else "العودة للشطرنج", color = Gold, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
        if (gameStatus.claimableDrawReason != null && !isOver) {
            TextButton(onClick = { claimedDraw = true }) {
                Text(
                    if (english) "Claim draw · ${gameStatus.claimableDrawReason}" else "إعلان التعادل · ${gameStatus.claimableDrawReason}",
                    color = AccentCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
    }

    if (promotion.isNotEmpty()) AlertDialog(
        onDismissRequest = { promotion = emptyList() }, containerColor = Panel,
        title = { Text(if (english) "Promote pawn" else "ترقية البيدق", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (english) "Choose the new piece." else "اختر القطعة الجديدة.", color = TextMuted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    promotion.forEach { move ->
                        Button(onClick = { commit(move) }, colors = ButtonDefaults.buttonColors(containerColor = PanelRaised, contentColor = GoldLight), contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp)) {
                            Text(localPieceGlyph(ChessPiece(position.sideToMove, move.promotion!!)), fontSize = 26.sp, fontFamily = FontFamily.Serif)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { promotion = emptyList() }) { Text(if (english) "Cancel" else "إلغاء", color = TextMuted) } },
    )
    if (resignDialog) AlertDialog(
        onDismissRequest = { resignDialog = false }, containerColor = Panel,
        title = { Text(if (english) "Resign this game?" else "هل تريد الانسحاب؟", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = { Text(if (english) "The result is final and the other side wins." else "سيتم حسم المباراة وفوز الطرف الآخر مباشرةً.", color = TextMuted) },
        confirmButton = {
            TextButton(onClick = {
                resignedWinner = if (againstComputer) ChessSide.BLACK else position.sideToMove.other
                resignDialog = false
            }) { Text(if (english) "Confirm resignation" else "تأكيد الانسحاب", color = Color(0xFFFF9A8F), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = { resignDialog = false }) { Text(if (english) "Cancel" else "إلغاء", color = TextMuted) } },
    )
}

@Composable
private fun RealisticChessPiece(piece: ChessPiece) {
    val white = piece.side == ChessSide.WHITE
    val metal = if (white) {
        listOf(Color(0xFFFFFFFF), Color(0xFFE5E1D6), Color(0xFF96999C))
    } else {
        listOf(Color(0xFFB8C6D3), Color(0xFF526477), Color(0xFF111C2B))
    }
    val base = if (white) listOf(Color(0xFFEDE9DF), Color(0xFF888D91)) else listOf(Color(0xFF40536A), Color(0xFF080E18))
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp)
                .width(28.dp).height(5.dp).shadow(3.dp, RoundedCornerShape(50))
                .background(Brush.verticalGradient(base), RoundedCornerShape(50))
                .border(.6.dp, if (white) Color.White.copy(alpha = .8f) else Color(0xFF8DA0B2), RoundedCornerShape(50)),
        )
        Text(
            localPieceGlyph(piece),
            modifier = Modifier.padding(bottom = 3.dp),
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = if (piece.type == ChessPieceType.PAWN) 35.sp else 38.sp,
            style = TextStyle(
                brush = Brush.verticalGradient(metal),
                shadow = androidx.compose.ui.graphics.Shadow(
                    if (white) Color(0xFF34404B).copy(alpha = .7f) else Color.Black.copy(alpha = .9f),
                    blurRadius = 3.2f,
                ),
            ),
        )
    }
}

@Composable
private fun LocalPlayerBar(label: String, active: Boolean, accent: Color, detail: String?, english: Boolean) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(if (active) accent.copy(alpha = .13f) else Panel)
            .border(1.dp, if (active) accent.copy(alpha = .55f) else PanelRaised, RoundedCornerShape(11.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = if (active) accent else TextMuted, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
        Text(detail ?: if (active) if (english) "YOUR TURN" else "الدور الآن" else if (english) "WAITING" else "بانتظار الدور",
            color = if (active) accent else TextMuted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
    }
}

private fun sideName(side: ChessSide, english: Boolean): String = when (side) {
    ChessSide.WHITE -> if (english) "White" else "الأبيض"
    ChessSide.BLACK -> if (english) "Black" else "الأسود"
}
