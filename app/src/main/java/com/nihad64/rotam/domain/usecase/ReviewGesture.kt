package com.nihad64.rotam.domain.usecase
import kotlin.math.abs
import kotlin.math.exp
/** Deliberate axis lock. Ambiguous diagonals and upward drags cannot commit. Units are dp. */
object ReviewGesture {
 enum class Direction{RIGHT,LEFT,DOWN,REJECTED}
 fun direction(x:Float,y:Float):Direction? {
  if(maxOf(abs(x),abs(y))<12)return null
  if(y<0&&abs(y)>abs(x)*1.35f)return Direction.REJECTED
  if(abs(x)>abs(y)*1.35f)return if(x>0)Direction.RIGHT else Direction.LEFT
  if(y>abs(x)*1.35f)return Direction.DOWN
  return if(maxOf(abs(x),abs(y))>=30)Direction.REJECTED else null
 }
 fun travel(d:Direction?,x:Float,y:Float)=when(d){Direction.RIGHT->x.coerceAtLeast(0f);Direction.LEFT->(-x).coerceAtLeast(0f);Direction.DOWN->y.coerceAtLeast(0f);else->0f}.let{distance->if(distance<=92)distance else 92+28*(1-exp(-(distance-92)/56))}
 fun commits(d:Direction?,x:Float,y:Float)=travel(d,x,y)>=92
}
