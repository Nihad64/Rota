package com.nihad64.rotam.security
import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
/** A bound offline dataset remains on disk, but is never exposed under a different identity. */
object DatasetPolicy {
 fun allowed(bound:String?,active:String?)=bound==null||bound==active
}
object DatasetAccess {
 fun allowed(context:Context):Boolean{
  val bound=context.getSharedPreferences("rotam_cloud_sync",Context.MODE_PRIVATE).getString("bound_uid",null)
  val app=FirebaseApp.getApps(context).firstOrNull{it.name==FirebaseApp.DEFAULT_APP_NAME}
  val active=app?.let{FirebaseAuth.getInstance(it).currentUser?.uid}
  return DatasetPolicy.allowed(bound,active)
 }
 fun require(context:Context){check(allowed(context)){"Bu cihazdaki kayıtlar bağlı hesabın için korunuyor. O hesapla giriş yap."}}
}
