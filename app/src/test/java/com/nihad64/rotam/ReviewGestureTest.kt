package com.nihad64.rotam
import com.nihad64.rotam.domain.usecase.ReviewGesture as G
import org.junit.Assert.*
import org.junit.Test
class ReviewGestureTest {
 @Test fun deliberateDirectionsAndRejectedDiagonals(){assertNull(G.direction(5f,4f));assertEquals(G.Direction.RIGHT,G.direction(20f,4f));assertEquals(G.Direction.LEFT,G.direction(-20f,4f));assertEquals(G.Direction.DOWN,G.direction(4f,20f));assertEquals(G.Direction.REJECTED,G.direction(40f,40f));assertEquals(G.Direction.REJECTED,G.direction(0f,-30f))}
 @Test fun lockedAxisCannotTurnIntoAnotherAction(){assertFalse(G.commits(G.Direction.RIGHT,20f,160f));assertFalse(G.commits(G.Direction.RIGHT,-150f,0f));assertFalse(G.commits(G.Direction.DOWN,0f,80f));assertTrue(G.commits(G.Direction.DOWN,0f,100f));assertEquals(120f,G.travel(G.Direction.LEFT,-800f,200f),.001f);assertFalse(G.commits(G.Direction.REJECTED,200f,200f))}
}
