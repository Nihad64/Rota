package com.nihad64.rotam
import androidx.test.platform.app.InstrumentationRegistry
import androidx.room.Room
import com.google.firebase.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.*
import com.nihad64.rotam.data.db.AppDatabase
import com.nihad64.rotam.data.sync.*
import com.nihad64.rotam.data.repository.*
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import org.junit.*
class SecurityEmulatorContractTest {
 @Test fun twoNativeSdksShareSevenOnceAndPreserveUndoAndOwnerRules()=runBlocking{
  val args=InstrumentationRegistry.getArguments();Assume.assumeTrue(args.getString("rotamSecurityContract")=="true");check(BuildConfig.APPLICATION_ID.endsWith(".uitest"))
  val context=InstrumentationRegistry.getInstrumentation().targetContext
  val options=FirebaseOptions.Builder().setApplicationId("1:123456789:android:0123456789abcdef0123456789abcdef").setProjectId("demo-rotam-sync").setApiKey("demo-only-not-a-secret").build()
  val app=FirebaseApp.initializeApp(context,options,"security-contract")
  val auth=FirebaseAuth.getInstance(app);auth.useEmulator("127.0.0.1",9099)
  val owner=auth.signInWithEmailAndPassword(args.getString("email")!!,args.getString("password")!!).await().user!!.uid
  val firestore=FirebaseFirestore.getInstance(app);firestore.firestoreSettings=FirebaseFirestoreSettings.Builder().setPersistenceEnabled(false).build();firestore.useEmulator("127.0.0.1",8080)
  val db=Room.inMemoryDatabaseBuilder(context,AppDatabase::class.java).allowMainThreadQueries().build()
  try{
   val endpoint=FirestoreSyncEndpoint(owner,"android-security-probe",firestore,authenticatedUid={auth.currentUser?.uid})
   withTimeout(90000){while(endpoint.read().records.keys.none{it.uid=="sdk-book"})delay(250)}
   val baseline=object:SyncBaselineStore{var value=SyncEnvelope(0,emptyMap());override fun read()=value;override fun write(value:SyncEnvelope){this.value=value}}
   val engine=SyncEngine(RoomSyncStore(context,db,owner){auth.currentUser?.uid==owner},baseline,endpoint)
   engine.synchronize();val g=db.goalDao().all().first{it.uid=="sdk-book"};val p=db.planDao().all().single();val ledger=GoalLedger(db)
   ledger.record(g,7.0,p,uid="same-seven");ledger.record(g,7.0,p,uid="same-seven");engine.synchronize()
   withTimeout(90000){while(true){engine.synchronize();if(db.goalRecordDao().all().any{it.uid=="native-thirteen"})break;delay(250)}}
   Assert.assertEquals(20.0,GoalTracking.progress(g,db.goalRecordDao().all(),emptyList()),0.0);Assert.assertTrue(db.planDao().byUid(p.uid)!!.isCompleted)
   ledger.correct(db.goalRecordDao().byUid("native-thirteen")!!,reversed=true);engine.synchronize()
   Assert.assertEquals(7.0,GoalTracking.progress(g,db.goalRecordDao().all(),emptyList()),0.0)
   val revision=baseline.read().revision;Assert.assertTrue(runCatching{endpoint.write(revision-1,baseline.read().records)}.exceptionOrNull() is RemoteChangedException)
   auth.signInAnonymously().await()
   val foreign=runCatching{firestore.document("users/$owner/sync/snapshot").get(Source.SERVER).await()}.exceptionOrNull();Assert.assertTrue(foreign is FirebaseFirestoreException&&foreign.code==FirebaseFirestoreException.Code.PERMISSION_DENIED)
   auth.signOut()
   val signedOut=runCatching{firestore.document("users/$owner/sync/snapshot").get(Source.SERVER).await()}.exceptionOrNull();Assert.assertTrue(signedOut is FirebaseFirestoreException&&signedOut.code==FirebaseFirestoreException.Code.PERMISSION_DENIED)
   InstrumentationRegistry.getInstrumentation().sendStatus(0,android.os.Bundle().apply{putString("stream","SECURITY_SDK androidValid=true staleWriteDenied=true otherOwnerDenied=true signedOutDenied=true finalPages=7\n")})
  }finally{db.close();firestore.terminate().await();app.delete()}
 }
}
