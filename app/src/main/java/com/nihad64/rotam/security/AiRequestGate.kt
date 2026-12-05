package com.nihad64.rotam.security
/** Local burst control supplements (never replaces) provider Auth/App Check and server quotas. */
class AiRequestGate(private val now:()->Long={System.nanoTime()/1_000_000}) {
 private val starts=mutableMapOf<String,ArrayDeque<Long>>()
 @Synchronized fun admit(owner:String,kind:String){
  require(owner.isNotBlank());val t=now();val key="$owner:$kind";val rows=starts.getOrPut(key){ArrayDeque()}
  while(rows.isNotEmpty()&&t-rows.first()>=60000)rows.removeFirst()
  val cap=if(kind=="category")18 else 12
  check(rows.size<cap && (rows.isEmpty()||t-rows.last()>=if(kind=="category")600 else 900)){"Çok hızlı istek gönderildi. Biraz sonra yeniden dene."}
  rows.addLast(t);if(starts.size>12)starts.keys.filter{it!=key}.firstOrNull()?.let{starts.remove(it)}
 }
}
