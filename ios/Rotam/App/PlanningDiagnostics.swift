#if DEBUG
import Foundation

/// Explicit developer probe: synthetic inputs only; never approves drafts or mutates user records.
@MainActor enum PlanningDiagnostics {
 static func run(_ model:RotamModel)async{
  do{
   guard let owner=model.account?.uid else{throw RotamDataError.invalid("Giriş gerekli.")}
   let day=PlanDates.key(Date())
   let raw=try await model.gateway.ask(messages:["Bugün önceden planlamadığım iki işi yaptım: mutfak raflarını temizledim ve çiçekleri suladım. Yeni, tamamlanmış iki iş taslağı hazırla. Henüz kaydetme."],plans:[],memories:[],owner:owner,day:day)
   let draft=try AiDraftParser.parse(raw,existing:[],memories:[],allowCompleted:true)
   let completed=draft.plans.count==2 && draft.plans.allSatisfy{(try? PortablePlan($0.plan).completed)==true}
   let a=try PortablePlan(PortablePlan.make(title:"Reels araştırması",date:day,uid:"synthetic-a"))
   let b=try PortablePlan(PortablePlan.make(title:"Yarın son teslimli evrak hazırlığı",date:day,uid:"synthetic-b"))
   let fixed=try PortablePlan(PortablePlan.make(title:"Okuma",date:day,start:"09:00",end:"10:00",uid:"synthetic-fixed"))
   let input=[a,fixed,b]
   let rankRaw=try await model.gateway.ask(messages:["Gün akışı önerisi istiyorum. Saatli plan sabit. Saatsiz işlerimi order içinde sırala, reply kısa başlangıç ve mola önerisi olsun. Bilinmeyen süre uydurma; plans ve remember boş."],plans:input,memories:[],owner:owner,day:day)
   let recommendation=try DayRecommendation.parse(rankRaw,plans:input)
   let ordered=PlanIntelligence.ordered(input,order:recommendation.order)
   let preserved=ordered[1].id==fixed.id && ordered[1].fields==fixed.fields
   let started=Date()
   let label=try await model.gateway.classify("Seramik vazo yapımı",owner:owner)
   let category=PlanIntelligence.validCategory(label) != nil && !PlanIntelligence.categories.contains(label)
   let elapsed=Date().timeIntervalSince(started)
   let cached=try await model.gateway.classify("Seramik vazo yapımı",owner:owner)
   guard cached==label else{throw RotamDataError.invalid("Kategori önbelleği eşleşmedi.")}
   let begin=Date()
   let deadlineRaw=try await model.gateway.ask(messages:["Pazara kadar Berichtsheft yazısını bitirmem gerek. Bu son teslim günü; pazar günü yapacağım demiyorum. Saatsiz bir taslak hazırla, onayımı bekle."],plans:[],memories:[],owner:owner,day:day)
   let deadlineDraft=try AiDraftParser.parse(deadlineRaw,existing:[],memories:[])
   let deadlineOK=deadlineDraft.plans.count==1 && deadlineDraft.plans.contains{(try? PortablePlan($0.plan).metadata["deadlineDate"]?.string) != nil}
   let routineRaw=try await model.gateway.ask(messages:["Sentetik test rutini: her gün aynı ilacımı 09:00, 13:00, 17:00 ve 21:00 saatlerinde hatırlat. Tek rutin altında dört saat olsun. Kaydetme; onayımı bekle."],plans:[],memories:[],owner:owner,day:day,routineMode:true)
   let routineDraft=try AiDraftParser.parse(routineRaw,existing:[],memories:[])
   let routineOK=routineDraft.plans.count==1 && routineDraft.plans.contains{(try? RoutineSlots.times(PortablePlan($0.plan)).count)==4}
   print("Goal update AI probe deadline=\(deadlineOK) groupedRoutine=\(routineOK) twoRequestsSeconds=\(String(format:"%.2f",Date().timeIntervalSince(begin)))")
   print("Category probe valid=\(category) seconds=\(String(format:"%.2f",elapsed)) cached=true")
   print("Planning probe completedDrafts=\(completed) validatedRanking=\(!recommendation.order.isEmpty) fixedSchedulePreserved=\(preserved) inferredCategory=\(category)")
   fflush(stdout);exit(completed && preserved && category && deadlineOK && routineOK ? 0:1)
  }catch{print("Planning probe valid=false errorType=\(type(of:error))");fflush(stdout);exit(1)}
 }
}
#endif
