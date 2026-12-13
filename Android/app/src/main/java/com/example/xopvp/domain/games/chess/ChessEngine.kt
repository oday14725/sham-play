package com.example.xopvp.domain.games.chess

enum class ChessSide { WHITE, BLACK; val other get()=if(this==WHITE) BLACK else WHITE }
enum class ChessPieceType(val fen:Char) { KING('k'),QUEEN('q'),ROOK('r'),BISHOP('b'),KNIGHT('n'),PAWN('p');
 companion object { fun parse(c:Char)=entries.firstOrNull{it.fen==c.lowercaseChar()} } }
data class ChessPiece(val side:ChessSide,val type:ChessPieceType)
enum class CastlingRight(val fen:Char,val side:ChessSide){WK('K',ChessSide.WHITE),WQ('Q',ChessSide.WHITE),BK('k',ChessSide.BLACK),BQ('q',ChessSide.BLACK)}
data class ChessMove(val from:Int,val to:Int,val promotion:ChessPieceType?=null,val special:Special=NORMAL){
 enum class Special{NORMAL,EN_PASSANT,CASTLING}
 val uci get()=ChessEngine.squareName(from)+ChessEngine.squareName(to)+(promotion?.fen?:"")
 companion object { val NORMAL=Special.NORMAL }
}
data class ChessPosition(val board:List<ChessPiece?>,val sideToMove:ChessSide,val castlingRights:Set<CastlingRight>,val enPassantTarget:Int?,val halfmoveClock:Int,val fullmoveNumber:Int,val repetitions:Map<String,Int> = emptyMap()){
 fun pieceAt(s:Int)=board.getOrNull(s)
 fun legalMoves(from:Int?=null)=ChessEngine.legalMoves(this,from)
 fun play(m:ChessMove)=ChessEngine.play(this,m)
 fun playUci(m:String)=ChessEngine.playUci(this,m)
 fun toFen()=ChessEngine.toFen(this)
}
data class ChessGameStatus(val isOver:Boolean,val inCheck:Boolean,val winner:ChessSide?=null,val drawReason:String?=null,val claimableDrawReason:String?=null){
 val isCheckmate get()=isOver&&winner!=null
 val isDraw get()=isOver&&winner==null
}
object ChessEngine{
 const val START_FEN="rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
 private val promo=listOf(ChessPieceType.QUEEN,ChessPieceType.ROOK,ChessPieceType.BISHOP,ChessPieceType.KNIGHT)
 private val knight=listOf(-2 to -1,-2 to 1,-1 to -2,-1 to 2,1 to -2,1 to 2,2 to -1,2 to 1)
 private val bishop=listOf(-1 to -1,-1 to 1,1 to -1,1 to 1)
 private val rook=listOf(-1 to 0,1 to 0,0 to -1,0 to 1)
 private val king=bishop+rook
 fun initialPosition()=fromFen(START_FEN)
 fun squareName(s:Int):String{require(s in 0..63);return "${('a'.code+s%8).toChar()}${8-s/8}"}
 fun parseSquare(s:String):Int{require(s.matches(Regex("^[a-h][1-8]$")));return (8-s[1].digitToInt())*8+(s[0].code-'a'.code)}
 private fun row(s:Int)=s/8
 private fun file(s:Int)=s%8
 fun fromFen(fen:String):ChessPosition{
  val f=fen.trim().split(Regex("\\s+"));require(f.size==6)
  val rows=f[0].split('/');require(rows.size==8)
  val b=MutableList<ChessPiece?>(64){null}
  rows.forEachIndexed{r,line->var col=0;line.forEach{c->if(c in '1'..'8')col+=c.digitToInt() else {val t=ChessPieceType.parse(c)?:error("Invalid FEN piece");require(col<8);b[r*8+col++]=ChessPiece(if(c.isUpperCase())ChessSide.WHITE else ChessSide.BLACK,t)}};require(col==8)}
  require(b.count{it==ChessPiece(ChessSide.WHITE,ChessPieceType.KING)}==1)
  require(b.count{it==ChessPiece(ChessSide.BLACK,ChessPieceType.KING)}==1)
  val side=when(f[1]){"w"->ChessSide.WHITE;"b"->ChessSide.BLACK;else->error("Invalid FEN side")}
  val rights=if(f[2]=="-")emptySet() else {require(f[2].all{c->CastlingRight.entries.any{it.fen==c}}&&f[2].toSet().size==f[2].length);f[2].map{c->CastlingRight.entries.first{it.fen==c}}.toSet()}
  val ep=if(f[3]=="-")null else parseSquare(f[3]).also{require(8-row(it)==3||8-row(it)==6)}
  val half=f[4].toIntOrNull()?.takeIf{it>=0}?:error("Invalid halfmove")
  val full=f[5].toIntOrNull()?.takeIf{it>0}?:error("Invalid fullmove")
  val p=ChessPosition(b,side,rights,ep,half,full)
  return p.copy(repetitions=mapOf(positionKey(p) to 1))
 }
 fun toFen(p:ChessPosition):String{
  val placement=(0..7).joinToString("/") { r->var empty=0;buildString{for(c in 0..7){val x=p.board[r*8+c];if(x==null)empty++ else {if(empty>0)append(empty);empty=0;append(if(x.side==ChessSide.WHITE)x.type.fen.uppercaseChar() else x.type.fen)}};if(empty>0)append(empty)}}
  val rights=CastlingRight.entries.filter{it in p.castlingRights}.joinToString(""){it.fen.toString()}.ifEmpty{"-"}
  return listOf(placement,if(p.sideToMove==ChessSide.WHITE)"w" else "b",rights,p.enPassantTarget?.let(::squareName)?:"-",p.halfmoveClock.toString(),p.fullmoveNumber.toString()).joinToString(" ")
 }
 fun legalMoves(p:ChessPosition,from:Int?=null):List<ChessMove>{
  if(from!=null&&from !in 0..63)return emptyList()
  return pseudo(p).filter{(from==null||it.from==from)&&!inCheck(applyUnchecked(p,it),p.sideToMove)}
 }
 fun play(p:ChessPosition,m:ChessMove):ChessPosition{
  require(m.from in 0..63&&m.to in 0..63)
  val candidates=legalMoves(p,m.from).filter{it.to==m.to}
  val move=candidates.firstOrNull{it.promotion==m.promotion}?:run{if(candidates.any{it.promotion!=null}&&m.promotion==null)error("promotion-required");error("illegal-move")}
  val next=applyUnchecked(p,move);val key=positionKey(next)
  return next.copy(repetitions=p.repetitions+(key to ((p.repetitions[key]?:0)+1)))
 }
 fun playUci(p:ChessPosition,uci:String):ChessPosition{
  require(uci.matches(Regex("^[a-h][1-8][a-h][1-8][qrbnQRBN]?$")))
  val promotion=uci.getOrNull(4)?.let{ChessPieceType.parse(it)?:error("Invalid promotion")}
  return play(p,ChessMove(parseSquare(uci.substring(0,2)),parseSquare(uci.substring(2,4)),promotion))
 }
 fun status(p:ChessPosition):ChessGameStatus{
  val moves=legalMoves(p);val check=inCheck(p,p.sideToMove)
  if(moves.isEmpty())return if(check)ChessGameStatus(true,true,p.sideToMove.other,"checkmate") else ChessGameStatus(true,false,drawReason="stalemate")
  if(insufficient(p))return ChessGameStatus(true,check,drawReason="insufficient-material")
  val reps=p.repetitions[positionKey(p)]?:1
  if(p.halfmoveClock>=150)return ChessGameStatus(true,check,drawReason="seventy-five-move-rule")
  if(reps>=5)return ChessGameStatus(true,check,drawReason="fivefold-repetition")
  return ChessGameStatus(false,check,claimableDrawReason=when{p.halfmoveClock>=100->"fifty-move-rule";reps>=3->"threefold-repetition";else->null})
 }
 fun positionKey(p:ChessPosition):String{
  val pieces=p.board.joinToString(""){x->if(x==null)"." else if(x.side==ChessSide.WHITE)x.type.fen.uppercaseChar().toString() else x.type.fen.toString()}
  val rights=CastlingRight.entries.filter{it in p.castlingRights}.joinToString(""){it.fen.toString()}
  val ep=p.enPassantTarget?.takeIf{t->pseudo(p).any{it.to==t&&it.special==ChessMove.Special.EN_PASSANT}&&legalMoves(p).any{it.to==t&&it.special==ChessMove.Special.EN_PASSANT}}
  return "$pieces:${p.sideToMove}:$rights:${ep?:-1}"
 }
 private fun pseudo(p:ChessPosition):List<ChessMove>{
  val out=mutableListOf<ChessMove>()
  p.board.forEachIndexed{from,x->if(x==null||x.side!=p.sideToMove)return@forEachIndexed
   when(x.type){
    ChessPieceType.PAWN->pawn(p,from,x.side,out)
    ChessPieceType.KNIGHT->knight.forEach{(dr,df)->target(p,from,row(from)+dr,file(from)+df,out)}
    ChessPieceType.BISHOP->slide(p,from,bishop,out)
    ChessPieceType.ROOK->slide(p,from,rook,out)
    ChessPieceType.QUEEN->slide(p,from,king,out)
    ChessPieceType.KING->{king.forEach{(dr,df)->target(p,from,row(from)+dr,file(from)+df,out)};castles(p,from,x.side,out)}
   }
  };return out
 }
 private fun pawn(p:ChessPosition,from:Int,side:ChessSide,out:MutableList<ChessMove>){
  val d=if(side==ChessSide.WHITE)-1 else 1;val r=row(from);val f=file(from);val nr=r+d
  if(nr !in 0..7)return
  val forward=nr*8+f
  if(p.board[forward]==null){pawnTarget(from,forward,out);val start=if(side==ChessSide.WHITE)6 else 1;val twice=(r+2*d)*8+f;if(r==start&&p.board[twice]==null)out+=ChessMove(from,twice)}
  for(df in listOf(-1,1)){val tf=f+df;if(tf !in 0..7)continue;val to=nr*8+tf;val victim=p.board[to]
   if(victim!=null&&victim.side!=side&&victim.type!=ChessPieceType.KING)pawnTarget(from,to,out)
   else if(to==p.enPassantTarget&&victim==null&&p.board[to-d*8]==ChessPiece(side.other,ChessPieceType.PAWN))out+=ChessMove(from,to,special=ChessMove.Special.EN_PASSANT)
  }
 }
 private fun pawnTarget(from:Int,to:Int,out:MutableList<ChessMove>){if(row(to)==0||row(to)==7)promo.forEach{out+=ChessMove(from,to,it)}else out+=ChessMove(from,to)}
 private fun target(p:ChessPosition,from:Int,r:Int,f:Int,out:MutableList<ChessMove>){if(r !in 0..7||f !in 0..7)return;val to=r*8+f;val x=p.board[to];if(x==null||(x.side!=p.sideToMove&&x.type!=ChessPieceType.KING))out+=ChessMove(from,to)}
 private fun slide(p:ChessPosition,from:Int,dirs:List<Pair<Int,Int>>,out:MutableList<ChessMove>){for((dr,df)in dirs){var r=row(from)+dr;var f=file(from)+df;while(r in 0..7&&f in 0..7){val to=r*8+f;val x=p.board[to];if(x==null)out+=ChessMove(from,to)else{if(x.side!=p.sideToMove&&x.type!=ChessPieceType.KING)out+=ChessMove(from,to);break};r+=dr;f+=df}}}
 private fun castles(p:ChessPosition,from:Int,side:ChessSide,out:MutableList<ChessMove>){
  val home=parseSquare(if(side==ChessSide.WHITE)"e1" else "e8");if(from!=home||attacked(p,home,side.other))return
  val kr=if(side==ChessSide.WHITE)CastlingRight.WK else CastlingRight.BK;val qr=if(side==ChessSide.WHITE)CastlingRight.WQ else CastlingRight.BQ;val rook=ChessPiece(side,ChessPieceType.ROOK)
  if(kr in p.castlingRights){val rs=parseSquare(if(side==ChessSide.WHITE)"h1" else "h8");val f=home+1;val g=home+2;if(p.board[rs]==rook&&p.board[f]==null&&p.board[g]==null&&transitSafe(p,from,f,side))out+=ChessMove(from,g,special=ChessMove.Special.CASTLING)}
  if(qr in p.castlingRights){val rs=parseSquare(if(side==ChessSide.WHITE)"a1" else "a8");val d=home-1;val c=home-2;val b=home-3;if(p.board[rs]==rook&&p.board[d]==null&&p.board[c]==null&&p.board[b]==null&&transitSafe(p,from,d,side))out+=ChessMove(from,c,special=ChessMove.Special.CASTLING)}
 }
 private fun transitSafe(p:ChessPosition,from:Int,transit:Int,side:ChessSide):Boolean{val b=p.board.toMutableList();b[from]=null;b[transit]=ChessPiece(side,ChessPieceType.KING);return !attacked(p.copy(board=b),transit,side.other)}
 private fun applyUnchecked(p:ChessPosition,m:ChessMove):ChessPosition{
  val b=p.board.toMutableList();val moving=b[m.from]?:error("No piece at source");val captured=b[m.to];b[m.from]=null
  if(m.special==ChessMove.Special.EN_PASSANT)b[m.to+if(moving.side==ChessSide.WHITE)8 else -8]=null
  if(m.special==ChessMove.Special.CASTLING){val ks=m.to>m.from;val rf=parseSquare(when{moving.side==ChessSide.WHITE&&ks->"h1";moving.side==ChessSide.WHITE->"a1";ks->"h8";else->"a8"});val rt=if(ks)m.to-1 else m.to+1;b[rt]=b[rf]?:error("Missing rook");b[rf]=null}
  b[m.to]=if(m.promotion!=null)ChessPiece(moving.side,m.promotion)else moving
  val rights=p.castlingRights.toMutableSet()
  if(moving.type==ChessPieceType.KING)rights.removeAll{it.side==moving.side}
  if(moving.type==ChessPieceType.ROOK)removeRook(rights,moving.side,m.from)
  if(captured?.type==ChessPieceType.ROOK)removeRook(rights,captured.side,m.to)
  val ep=if(moving.type==ChessPieceType.PAWN&&kotlin.math.abs(m.to-m.from)==16)(m.to+m.from)/2 else null
  val capture=captured!=null||m.special==ChessMove.Special.EN_PASSANT
  return ChessPosition(b,moving.side.other,rights,ep,if(moving.type==ChessPieceType.PAWN||capture)0 else p.halfmoveClock+1,p.fullmoveNumber+if(moving.side==ChessSide.BLACK)1 else 0,p.repetitions)
 }
 private fun removeRook(rights:MutableSet<CastlingRight>,side:ChessSide,s:Int){when{side==ChessSide.WHITE&&s==parseSquare("h1")->rights.remove(CastlingRight.WK);side==ChessSide.WHITE&&s==parseSquare("a1")->rights.remove(CastlingRight.WQ);side==ChessSide.BLACK&&s==parseSquare("h8")->rights.remove(CastlingRight.BK);side==ChessSide.BLACK&&s==parseSquare("a8")->rights.remove(CastlingRight.BQ)}}
 private fun inCheck(p:ChessPosition,side:ChessSide)=attacked(p,p.board.indexOf(ChessPiece(side,ChessPieceType.KING)),side.other)
 private fun attacked(p:ChessPosition,target:Int,by:ChessSide):Boolean{for(from in 0..63){val x=p.board[from]?:continue;if(x.side!=by)continue;val dr=row(target)-row(from);val df=file(target)-file(from);val hit=when(x.type){
  ChessPieceType.PAWN->dr==(if(by==ChessSide.WHITE)-1 else 1)&&kotlin.math.abs(df)==1
  ChessPieceType.KNIGHT->(kotlin.math.abs(dr)==2&&kotlin.math.abs(df)==1)||(kotlin.math.abs(dr)==1&&kotlin.math.abs(df)==2)
  ChessPieceType.KING->maxOf(kotlin.math.abs(dr),kotlin.math.abs(df))==1
  ChessPieceType.BISHOP->kotlin.math.abs(dr)==kotlin.math.abs(df)&&dr!=0&&clear(p,from,target)
  ChessPieceType.ROOK->((dr==0) xor (df==0))&&clear(p,from,target)
  ChessPieceType.QUEEN->((kotlin.math.abs(dr)==kotlin.math.abs(df)&&dr!=0)||((dr==0) xor (df==0)))&&clear(p,from,target)
 };if(hit)return true};return false}
 private fun clear(p:ChessPosition,from:Int,to:Int):Boolean{val dr=(row(to)-row(from)).compareTo(0);val df=(file(to)-file(from)).compareTo(0);var r=row(from)+dr;var f=file(from)+df;while(r!=row(to)||f!=file(to)){if(p.board[r*8+f]!=null)return false;r+=dr;f+=df};return true}
 private fun insufficient(p:ChessPosition):Boolean{val xs=p.board.filterNotNull().filter{it.type!=ChessPieceType.KING};if(xs.isEmpty())return true;if(xs.any{it.type==ChessPieceType.PAWN||it.type==ChessPieceType.ROOK||it.type==ChessPieceType.QUEEN})return false;if(xs.size==1&&xs.single().type in setOf(ChessPieceType.BISHOP,ChessPieceType.KNIGHT))return true;if(xs.all{it.type==ChessPieceType.BISHOP}){val colors=p.board.mapIndexedNotNull{i,x->if(x?.type==ChessPieceType.BISHOP)(row(i)+file(i))%2 else null};return colors.distinct().size<=1};return false}
}