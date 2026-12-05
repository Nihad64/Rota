package com.nihad64.rotam.domain.usecase
import com.nihad64.rotam.data.model.Plan
import java.text.Normalizer
import java.util.Locale

object PlanIntelligence {
 fun validCategory(raw:String):String?=raw.trim().takeIf{it.length in 2..32&&it.all{c->c.isLetter()}}
 fun quickCategory(title:String,history:List<Plan> = emptyList()):String{
  history.firstOrNull{normalize(it.title)==normalize(title)}?.let{return it.category}
  val text=normalize(title)
  for((word,label) in listOf("almanca" to "Almanca","ingilizce" to "İngilizce","sayfa" to "Okuma","oku" to "Okuma","temiz" to "Temizlik","sula" to "Bahçecilik","cicek" to "Bahçecilik","fotograf" to "Fotoğrafçılık","keman" to "Müzik","piyano" to "Müzik","alisveris" to "Alışveriş","meditasyon" to "Meditasyon","butce" to "Finans","ucak" to "Seyahat","seyahat" to "Seyahat","kod" to "Yazılım"))if(word in text)return label
  return com.nihad64.rotam.data.model.categoryLabel(category(title,history))
 }
 data class GoalAdjustment(val message:String,val before:Plan?=null,val proposed:Plan?=null)
 /** A change to today's existing occurrence, never an invented second reading plan. */
 fun goalAdjustment(text:String,goals:List<com.nihad64.rotam.data.model.Goal>,plans:List<Plan>,today:String=java.time.LocalDate.now().toString()):GoalAdjustment?{
  val normalized=normalize(text)
  if(retrospective(text)||!listOf("bugun","bu gun").any{it in normalized})return null
  val match=Regex("""\b(\d+(?:[.,]\d+)?)\s*(sayfa|dakika)\b""").find(normalized)?:return null
  val quantity=match.groupValues[1].replace(',','.').toDoubleOrNull()?:return null
  if(!quantity.isFinite()||quantity<=0||quantity>1e9)return null
  val unit=match.groupValues[2]
  val eligible=goals.filter{com.nihad64.rotam.data.repository.GoalTracking.mode(it)=="amount"&&com.nihad64.rotam.data.repository.GoalTracking.state(it)=="active"&&com.nihad64.rotam.data.repository.GoalTracking.unit(it)==unit}
  if(eligible.isEmpty())return null
  val scored=eligible.map{g->g to normalize(g.title).split(' ').count{it.length>=4&&it in normalized}}.sortedByDescending{it.second}
  val selected=if(scored.size==1)scored[0].first else if(scored[0].second>scored[1].second)scored[0].first else return GoalAdjustment("Hangi hedefin için $quantity $unit yapmak istiyorsun? Hedefin adını da yaz.")
  val existing=plans.filter{it.date==today&&!it.isDeleted&&it.goalId==selected.id&&it.seriesId!=0L}
  if(existing.size!=1)return GoalAdjustment("${selected.title} için bugünkü rutini seçelim. Hedef ayrıntısından bağlı rutini açabilirsin; ikinci bir plan eklemedim.")
  val before=existing.single();val metadata=org.json.JSONObject(before.extraData)
  if(!metadata.optBoolean("goalTracking")||before.isCompleted||before.isSkipped)return GoalAdjustment("Bugünkü okuma zaten yanıtlanmış. Kaydı değiştirmek için planını açabilirsin.")
  metadata.put("goalTarget",quantity).put("goalDailyOverride",true)
  val title=com.nihad64.rotam.data.repository.GoalTracking.number(quantity)+" "+unit+" · "+selected.title
  val proposed=before.copy(title=title,extraData=metadata.toString())
  return GoalAdjustment("Yalnız bugünkü miktar ${com.nihad64.rotam.data.repository.GoalTracking.number(quantity)} $unit olacak. Sonraki günlerin rutini aynı kalacak.",before,proposed)
 }
 fun briefAdvice(plans:List<Plan>,order:List<Long>):String{
  val first=plans.firstOrNull{it.id==order.firstOrNull()}?:return ""
  val title=if(first.title.length>72)first.title.take(69)+"…" else first.title
  return "“$title” ile başlayabilirsin."
 }
 fun normalize(value:String)=Normalizer.normalize(value.replace('ı','i').lowercase(Locale.ROOT),Normalizer.Form.NFD).replace(Regex("\\p{M}+"),"").trim()
 fun retrospective(text:String)=Regex("\\b(yaptim|ettim|okudum|bitirdim|tamamladim|calistim|gittim|hazirladim|hallettim|izledim|kostum|yurudum|ogrendim|completed|finished|did|bitti|tamamlanmis|bitmis|yaptiklarim|[a-z]+(?:dim|dum|tim|tum|dik|duk|tik|tuk))\\b").containsMatchIn(normalize(text))
 fun category(title:String,history:List<Plan> = emptyList()):String {
  val text=normalize(title)
  history.firstOrNull{normalize(it.title)==text&&text.isNotEmpty()}?.let{return it.category}
  val rules=listOf("video" to listOf("reels","video","edit","kurgu","icerik","youtube","tiktok"),"kitap" to listOf("kitap","okuma","roman"),"ogrenme" to listOf("ders","odev","sinav","almanca","ingilizce","calisma","ogren"),"spor" to listOf("spor","yuruyus","yuru","kosu","antrenman","yoga"),"ibadet" to listOf("namaz","ibadet","kuran"),"randevu" to listOf("doktor","randevu","disci","muayene"),"yemek" to listOf("yemek","kahvalti","tarif","pisir"),"is" to listOf("evrak","toplanti","fatura","proje","musteri","ofis","is basvur"))
  return rules.firstOrNull{(_,words)->words.any{word->text.split(' ').any{it.startsWith(word)}||text.contains("$word ")}}?.first?:"kisisel"
 }
 fun examples(history:List<Plan>,seed:Long,routine:Boolean=false):List<String>{
  val suffix=if(routine)" için haftalık bir rutin hazırlayalım"else" için yarın bir plan hazırlayalım"
  val pool=history.filter{!it.isDeleted&&it.date<=java.time.LocalDate.now().toString()&&it.title.length<=100}.sortedByDescending{it.date}.map{it.title}.distinct().take(12).map{it+suffix}+(if(routine)listOf("Hafta içi sabahları yürüyüş yapmak istiyorum","Haftada üç gün okumaya zaman ayıralım","Pazartesi ve cuma dil çalışacağım")else listOf("Yarınki işlerimi birlikte düzenleyelim","Bu hafta kendime zaman ayırmak istiyorum","Aklımdaki işleri küçük adımlara bölelim","Yarın için sakin bir gün planlayalım"))
  val offset=Math.floorMod(seed,pool.size.toLong()).toInt();return (0 until minOf(2,pool.size)).map{pool[(offset+it)%pool.size]}
 }
 fun ordered(plans:List<Plan>,order:List<Long>):List<Plan>{
  val eligible=plans.filter{it.startTime==null&&it.endTime==null&&!it.isCompleted&&!it.isSkipped}.associateBy{it.id}
  val ids=order.filter{it in eligible}.distinct();val ranked=ids.mapNotNull{eligible[it]}+eligible.values.filter{it.id !in ids};var index=0
  return plans.map{if(it.id in eligible)ranked[index++]else it}
 }
}
