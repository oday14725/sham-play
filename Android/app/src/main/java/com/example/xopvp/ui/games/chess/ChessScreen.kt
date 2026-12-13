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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xopvp.domain.games.chess.*
import com.example.xopvp.ui.theme.*

private val LightSquare=Color(0xFFE7D6B6)
private val DarkSquare=Color(0xFF62766F)
private val Files="abcdefgh"
private fun glyph(piece:ChessPiece):String=when(piece.side){
 ChessSide.WHITE->when(piece.type){ChessPieceType.KING->"♔";ChessPieceType.QUEEN->"♕";ChessPieceType.ROOK->"♖";ChessPieceType.BISHOP->"♗";ChessPieceType.KNIGHT->"♘";ChessPieceType.PAWN->"♙"}
 ChessSide.BLACK->when(piece.type){ChessPieceType.KING->"♚";ChessPieceType.QUEEN->"♛";ChessPieceType.ROOK->"♜";ChessPieceType.BISHOP->"♝";ChessPieceType.KNIGHT->"♞";ChessPieceType.PAWN->"♟︎"}
}

@Composable
fun ChessScreen(onBack:()->Unit,english:Boolean=false){
 val positions=remember{mutableStateListOf(ChessEngine.initialPosition())}
 val p=positions.last()
 val status=remember(p){ChessEngine.status(p)}
 val moves=remember(p){p.legalMoves()}
 var selected by remember{mutableIntStateOf(-1)}
 var promotion by remember{mutableStateOf<List<ChessMove>>(emptyList())}
 var claimed by remember{mutableStateOf(false)}
 var lastMove by remember{mutableStateOf<ChessMove?>(null)}
 val finished=status.isOver||claimed
 val targets=if(selected>=0)moves.filter{it.from==selected}.map{it.to}.toSet()else emptySet()
 fun commit(move:ChessMove){positions.add(p.play(move));lastMove=move;selected=-1;promotion=emptyList();claimed=false}
 fun tap(square:Int){
  if(finished||promotion.isNotEmpty())return
  val piece=p.pieceAt(square)
  if(selected<0){if(piece?.side==p.sideToMove)selected=square;return}
  if(square==selected){selected=-1;return}
  if(piece?.side==p.sideToMove){selected=square;return}
  val choices=moves.filter{it.from==selected&&it.to==square}
  when{choices.size>1->promotion=choices;choices.size==1->commit(choices.single());else->selected=-1}
 }
 fun restart(){positions.clear();positions.add(ChessEngine.initialPosition());selected=-1;promotion=emptyList();claimed=false;lastMove=null}
 fun undo(){if(positions.size>1){positions.removeAt(positions.lastIndex);selected=-1;promotion=emptyList();claimed=false;lastMove=null}}
 BackHandler(onBack=onBack)
 Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF080F1D),Color(0xFF142139),Color(0xFF080D1C)))).padding(horizontal=12.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(9.dp),horizontalAlignment=Alignment.CenterHorizontally){
  Card(Modifier.fillMaxWidth().border(1.dp,Brush.linearGradient(listOf(Gold,AccentCyan.copy(alpha=.35f),AccentViolet)),RoundedCornerShape(20.dp)),shape=RoundedCornerShape(20.dp),colors=CardDefaults.cardColors(containerColor=PanelRaised)){
   Row(Modifier.fillMaxWidth().padding(13.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
    Column(verticalArrangement=Arrangement.spacedBy(3.dp)){
     Text("SHAM PLAY  •  CHESS",color=Gold,fontWeight=FontWeight.Black,fontSize=10.sp,letterSpacing=1.sp)
     Text(if(english)"Classic chess" else "الشطرنج الكلاسيكي",color=TextPrimary,fontWeight=FontWeight.ExtraBold,fontSize=20.sp)
     Text(if(english)"Local two-player match" else "مباراة محلية بين لاعبين",color=TextMuted,fontSize=11.sp)
    }
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(Color(0xFF3B526B),Panel))),contentAlignment=Alignment.Center){Text("♚",color=GoldLight,fontSize=34.sp,fontFamily=FontFamily.Serif)}
   }
  }
  PlayerStrip(if(english)"BLACK · PLAYER 2" else "الأسود · اللاعب الثاني",p.sideToMove==ChessSide.BLACK&&!finished,english,status.inCheck&&p.sideToMove==ChessSide.BLACK)
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
   Text(if(english)"MOVE \${p.fullmoveNumber}" else "النقلة \${p.fullmoveNumber}",color=Gold,fontWeight=FontWeight.Bold,fontSize=11.sp)
   Text(when{claimed->if(english)"Draw claimed" else "تم إعلان التعادل";status.isCheckmate->if(english)"CHECKMATE · \${status.winner}" else "كش مات · فاز \${if(status.winner==ChessSide.WHITE)"الأبيض" else "الأسود"}";status.drawReason!=null->if(english)"DRAW · \${status.drawReason}" else "تعادل · \${status.drawReason}";status.inCheck->if(english)"CHECK!" else "كش!";p.sideToMove==ChessSide.WHITE->if(english)"White to move" else "دور الأبيض";else->if(english)"Black to move" else "دور الأسود"},color=if(status.inCheck&&!finished)Color(0xFFFF8B80)else TextMuted,fontSize=11.sp,fontWeight=FontWeight.SemiBold)
  }
  Surface(Modifier.fillMaxWidth().shadow(12.dp,RoundedCornerShape(15.dp)),shape=RoundedCornerShape(15.dp),color=Color(0xFF1D2D40),border=BorderStroke(1.dp,Gold.copy(alpha=.4f))){
   CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr){
    Column(Modifier.padding(5.dp)){
     for(row in 0..7)Row(Modifier.fillMaxWidth()){
      for(file in 0..7){
       val sq=row*8+file;val piece=p.pieceAt(sq);val light=(row+file)%2==0
       Box(Modifier.weight(1f).aspectRatio(1f).background(when{selected==sq->Color(0xFFC59A43);sq in targets->if(piece==null)if(light)Color(0xFFA8BE8A)else Color(0xFF7F9D72)else if(light)Color(0xFFD8B16C)else Color(0xFF9D824E);lastMove?.let{it.from==sq||it.to==sq}==true->if(light)Color(0xFFE2C76E)else Color(0xFFB89B4D);light->LightSquare;else->DarkSquare}).clickable(enabled=!finished&&promotion.isEmpty()){tap(sq)},contentAlignment=Alignment.Center){
        if(sq in targets&&piece==null)Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFF29483A).copy(alpha=.7f)))
        if(piece!=null)Text(glyph(piece),fontSize=31.sp,fontFamily=FontFamily.Serif,fontWeight=FontWeight.Bold,color=if(piece.side==ChessSide.WHITE)Color(0xFFFFF8E8)else Color(0xFF17263A),style=androidx.compose.ui.text.TextStyle(shadow=androidx.compose.ui.text.Shadow(if(piece.side==ChessSide.WHITE)Color(0xFF26362D)else Gold.copy(alpha=.6f),blurRadius=3f)))
        if(file==0)Text((8-row).toString(),Modifier.align(Alignment.TopStart).padding(start=2.dp,top=1.dp),color=if(light)DarkSquare else LightSquare,fontSize=8.sp,fontWeight=FontWeight.Bold)
        if(row==7)Text(Files[file].toString(),Modifier.align(Alignment.BottomEnd).padding(end=2.dp),color=if(light)DarkSquare else LightSquare,fontSize=8.sp,fontWeight=FontWeight.Bold)
       }
      }
     }
    }
   }
  }
  PlayerStrip(if(english)"WHITE · PLAYER 1" else "الأبيض · اللاعب الأول",p.sideToMove==ChessSide.WHITE&&!finished,english,status.inCheck&&p.sideToMove==ChessSide.WHITE)
  Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(12.dp)){
   Column(Modifier.padding(horizontal=11.dp,vertical=7.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
    Text(if(english)"POSITION" else "الوضع الحالي",color=Gold,fontSize=9.sp,fontWeight=FontWeight.Bold)
    Text(p.toFen(),color=TextMuted,fontSize=9.sp,maxLines=2)
   }
  }
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
   OutlinedButton(onClick={undo()},enabled=positions.size>1&&promotion.isEmpty(),modifier=Modifier.weight(1f),border=BorderStroke(1.dp,AccentCyan.copy(alpha=.6f))){Text(if(english)"Undo" else "تراجع",color=AccentCyan,fontWeight=FontWeight.Bold)}
   Button(onClick={restart()},modifier=Modifier.weight(1.2f),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Ink)){Text(if(english)"New game" else "لعبة جديدة",fontWeight=FontWeight.ExtraBold)}
   OutlinedButton(onClick=onBack,modifier=Modifier.weight(1f),border=BorderStroke(1.dp,AccentViolet.copy(alpha=.6f))){Text(if(english)"Games" else "الألعاب",color=Color(0xFFB69AFF),fontWeight=FontWeight.Bold)}
  }
  if(status.claimableDrawReason!=null&&!finished)TextButton(onClick={claimed=true}){Text(if(english)"Claim draw · \${status.claimableDrawReason}" else "إعلان التعادل · \${status.claimableDrawReason}",color=AccentCyan,fontWeight=FontWeight.Bold,fontSize=11.sp)}
 }
 if(promotion.isNotEmpty())AlertDialog(onDismissRequest={promotion=emptyList()},containerColor=Panel,title={Text(if(english)"Promote pawn" else "ترقية البيدق",color=TextPrimary,fontWeight=FontWeight.Bold)},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){Text(if(english)"Choose your new piece." else "اختر القطعة الجديدة.",color=TextMuted,fontSize=12.sp);Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){promotion.forEach{m->Button(onClick={commit(m)},colors=ButtonDefaults.buttonColors(containerColor=PanelRaised,contentColor=GoldLight),contentPadding=PaddingValues(horizontal=10.dp,vertical=6.dp)){Text(glyph(ChessPiece(p.sideToMove,m.promotion!!)),fontSize=27.sp,fontFamily=FontFamily.Serif)}}}}},confirmButton={TextButton(onClick={promotion=emptyList()}){Text(if(english)"Cancel" else "إلغاء",color=TextMuted)}})
}

@Composable
private fun PlayerStrip(label:String,active:Boolean,english:Boolean,check:Boolean){
 val tint=if(label.contains("WHITE")||label.contains("الأبيض"))GoldLight else AccentCyan
 Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if(active)tint.copy(alpha=.13f)else Panel).border(1.dp,if(active)tint.copy(alpha=.55f)else PanelRaised,RoundedCornerShape(12.dp)).padding(horizontal=11.dp,vertical=8.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
  Text(label,color=if(active)tint else TextMuted,fontSize=10.sp,fontWeight=FontWeight.ExtraBold)
  Text(if(active&&check)if(english)"CHECK" else "كش" else if(active)if(english)"YOUR TURN" else "الدور الآن" else if(english)"WAITING" else "بانتظار الدور",color=if(active)tint else TextMuted,fontSize=9.sp,fontWeight=FontWeight.Bold)
 }
}