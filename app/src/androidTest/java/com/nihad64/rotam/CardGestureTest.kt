package com.nihad64.rotam
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.nihad64.rotam.data.model.Plan
import com.nihad64.rotam.ui.home.PendingCard
import com.nihad64.rotam.ui.theme.RotamTheme
import org.junit.*
/** Real Compose pointer input on disposable callback-only cards. */
class CardGestureTest {
 @get:Rule val ui=createComposeRule()
 @Before fun isolated(){check(BuildConfig.APPLICATION_ID.endsWith(".uitest"))}
 @Test fun rightSwipeCompletes(){gesture(1,"COMPLETED")}
 @Test fun leftSwipeSkips(){gesture(-1,"NOT_DONE")}
 @Test fun downSwipeRequiresConfirmationBeforeDelete(){gesture(0,"delete")}
 private fun gesture(direction:Int,expected:String){
  var answer:String?=null
  ui.setContent{RotamTheme{Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
   PendingCard(Plan(title="Örnek",date="2026-01-01"),false,null,true,
    {status,_,_->answer=status.name},null,{_,_->}, {answer="delete"})
  }}}
  ui.onNodeWithTag("pending-plan-card").performTouchInput{when(direction){1->swipeRight();-1->swipeLeft();else->swipeDown()}}
  if(direction==0){ui.onNodeWithText("Plan silinsin mi?").assertExists();Assert.assertNull(answer);ui.onNodeWithText("Sil",useUnmergedTree=true).performClick()}
  ui.waitUntil(4000){answer==expected}
 }
}
