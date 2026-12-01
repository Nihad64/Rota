package com.nihad64.rotam.data.sync

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface SyncEndpoint {
 suspend fun read():SyncEnvelope
 suspend fun write(expectedRevision:Long,records:Map<RecordKey,CloudRecord>):Long
}
interface SyncLocalStore {
 suspend fun records():Map<RecordKey,CloudRecord>
 /** Must compare and apply atomically; false means a local edit occurred during network IO. */
 suspend fun applyIfUnchanged(expected:Map<RecordKey,CloudRecord>,incoming:Map<RecordKey,CloudRecord>):Boolean
}
interface SyncBaselineStore {
 fun read():SyncEnvelope
 fun write(value:SyncEnvelope)
}
sealed interface SyncResult {
 data class Complete(val revision:Long):SyncResult
 data class Conflicts(val remoteRevision:Long,val local:Map<RecordKey,CloudRecord>,val merged:MergeResult,val appliedChanges:Boolean=false):SyncResult
 data object LocalChanged:SyncResult
}
class SyncEngine(private val local:SyncLocalStore,private val baseline:SyncBaselineStore,private val remote:SyncEndpoint,private val validate:(Map<RecordKey,CloudRecord>)->Unit={CloudRecords.decode(it);Unit}){
 private val mutex=Mutex()
 suspend fun synchronize():SyncResult=mutex.withLock {
  val base=baseline.read();val before=local.records();val server=remote.read()
  check(server.revision>=base.revision){"Önceki bulut kopyası bulunamadı. Yerel kayıtlar korundu; eşitleme durduruldu."}
  val merged=reviewableMerge(base.records,before,server.records)
  if(!merged.canCommit){
   val cloud=merged.records.toMutableMap();val checkpoint=merged.records.toMutableMap()
   merged.conflicts.forEach{c->if(c.remote==null)cloud.remove(c.key)else cloud[c.key]=c.remote;if(c.base==null)checkpoint.remove(c.key)else checkpoint[c.key]=c.base}
   // A cross-record dependency conflict may not admit a partial graph. Keep it for review.
   if(runCatching{validate(cloud);validate(merged.records)}.isFailure)return@withLock SyncResult.Conflicts(server.revision,before,merged)
   val revision=if(cloud==server.records)server.revision else remote.write(server.revision,cloud)
   if(!local.applyIfUnchanged(before,merged.records))return@withLock SyncResult.LocalChanged
   baseline.write(SyncEnvelope(revision,checkpoint))
   if(local.records()!=merged.records)return@withLock SyncResult.LocalChanged
   return@withLock SyncResult.Conflicts(revision,merged.records,merged,appliedChanges=before!=merged.records)
  }
  validate(merged.records)
  val revision=if(merged.records==server.records)server.revision else remote.write(server.revision,merged.records)
  if(!local.applyIfUnchanged(before,merged.records))return@withLock SyncResult.LocalChanged
  baseline.write(SyncEnvelope(revision,merged.records))
  SyncResult.Complete(revision)
 }
 /** A parent deletion plus a new child can be individually nonconflicting but invalid together.
  * Review the entire divergent graph in that case, so either choice is internally consistent. */
 private fun reviewableMerge(base:Map<RecordKey,CloudRecord>,local:Map<RecordKey,CloudRecord>,remote:Map<RecordKey,CloudRecord>):MergeResult {
  val merged=SyncMerge.merge(base,local,remote)
  fun choice(useLocal:Boolean):Map<RecordKey,CloudRecord> = merged.records.toMutableMap().apply {
   merged.conflicts.forEach{conflict->val value=if(useLocal)conflict.local else conflict.remote;if(value==null)remove(conflict.key)else put(conflict.key,value)}
  }
  val valid=runCatching{validate(choice(true));validate(choice(false))}.isSuccess
  if(valid)return merged
  val conflicts=(local.keys+remote.keys).filter{local[it]!=remote[it]}.map{SyncConflict(it,base[it],local[it],remote[it])}
  check(conflicts.isNotEmpty()){"Bulut kayıtları doğrulanamadı."}
  return MergeResult(local,conflicts)
 }
 /** Choices must refer to exactly the reviewed local and remote revisions. */
 suspend fun resolve(review:SyncResult.Conflicts,useLocal:Boolean):SyncResult=resolve(review,review.merged.conflicts.associate{it.key to useLocal})
 suspend fun resolve(review:SyncResult.Conflicts,choices:Map<RecordKey,Boolean>):SyncResult=mutex.withLock {
  require(choices.keys==review.merged.conflicts.map{it.key}.toSet()){ "Her farklı kayıt için bir sürüm seç." }
  if(local.records()!=review.local)return@withLock SyncResult.LocalChanged
  val server=remote.read()
  if(server.revision!=review.remoteRevision)throw RemoteChangedException()
  val chosen=review.merged.records.toMutableMap()
  for(conflict in review.merged.conflicts){
   val value=if(choices.getValue(conflict.key))conflict.local else conflict.remote
   if(value==null)chosen.remove(conflict.key)else chosen[conflict.key]=value
  }
  validate(chosen)
  val revision=if(chosen==server.records)server.revision else remote.write(server.revision,chosen)
  if(!local.applyIfUnchanged(review.local,chosen))return@withLock SyncResult.LocalChanged
  baseline.write(SyncEnvelope(revision,chosen))
  SyncResult.Complete(revision)
 }
}
