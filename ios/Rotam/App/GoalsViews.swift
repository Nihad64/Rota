import SwiftUI

struct MacGoalsView:View {
 @EnvironmentObject var model:RotamModel
 @Binding var path:[Route]
 @State private var selected:String?
 @State private var showArchive=false
 @State private var editing=false
 @State private var editGoal:WireRecord?
 private var goals:[WireRecord]{model.goalPresentation.goals}
 var body:some View{
  GeometryReader{geo in
   VStack(alignment:.leading,spacing:24){
    HStack{Text("Hedefler").brandFont(38,weight:800);Spacer();Button{editGoal=nil;editing=true}label:{Label("Hedef ekle",systemImage:"plus")}.buttonStyle(QuietButton()).accessibilityIdentifier("goal-add")}
    if goals.isEmpty{EmptyState(symbol:"target",title:"Ulaşmak istediğin ne var?",detail:"Bir başlıkla başla. İlk adımı sonra da ekleyebilirsin.");Spacer()}
    else if geo.size.width>=720{
     HStack(alignment:.top,spacing:24){goalList.frame(width:min(280,geo.size.width*0.31));Divider().overlay(Brand.line);detail.frame(maxWidth:.infinity,maxHeight:.infinity,alignment:.topLeading)}
    }else{
     if selected==nil{goalList}else{Button("Tüm hedefler"){selected=nil}.buttonStyle(QuietButton());detail}
    }
    if let error=model.error{Text(error).brandFont(14).foregroundStyle(.red).textSelection(.enabled)}
   }.padding(28).frame(maxWidth:1250).frame(maxWidth:.infinity)
  }.background(Brand.background).foregroundStyle(Brand.ink).toolbar(.hidden,for:.navigationBar)
  .sheet(isPresented:$editing){if let editGoal{MacGoalEditor(record:editGoal){uid in selected=uid}.environmentObject(model)}else{GoalCreationView(onSaved:{uid in selected=uid},initialDraft:previewSeed).environmentObject(model)}}
 }
 private var previewSeed:GoalDraft?{
  #if DEBUG
  if ProcessInfo.processInfo.arguments.contains("-ui-testing"),ProcessInfo.processInfo.arguments.contains("-goal-draft-seed"){
   return try? GoalDraft(raw:"""
   {"reply":"Taslak","question":"","goals":[{"id":"g","title":"Kitabı bitir","mode":"amount","target":240,"unit":"sayfa","period":"weekly","deadline":"","reason":""}],"steps":[{"id":"s","goalId":"g","title":"Kitabı seç","minutes":5,"dependsOn":[]}],"routines":[]}
   """)
  }
  #endif
  return nil
 }
 private var goalList:some View{
  ScrollView{LazyVStack(alignment:.leading,spacing:10){ForEach(goals.filter{GoalGraph.parent($0)==nil && (showArchive || GoalTracking.state($0) != "archived") && GoalTracking.state($0) != "deleted"},id:\.uid){g in
   Button{selected=g.uid}label:{VStack(alignment:.leading,spacing:7){Text((try? g.fields()["title"]?.string) ?? "Hedef").brandFont(17,weight:750);Text(model.goalPresentation.byUID[g.uid]?.summary ?? "").brandFont(13).foregroundStyle(Brand.muted);if GoalTracking.state(g) != "active"{Text(GoalTracking.state(g)=="paused" ? "Ara verildi":"Arşivde").brandFont(12).foregroundStyle(Brand.muted)}}.padding(16).frame(maxWidth:.infinity,alignment:.leading).background(selected==g.uid ? Brand.peach:Brand.surface,in:RoundedRectangle(cornerRadius:16))}.buttonStyle(FullHitButtonStyle()).accessibilityIdentifier("goal-select-\(g.uid)")
  }
  let archived=goals.filter{GoalGraph.parent($0)==nil && GoalTracking.state($0)=="archived"}.count
  if archived>0{Button(showArchive ? "Arşivi gizle":"Arşiv · \(archived)"){withAnimation(RotamSpring.settle){showArchive.toggle()}}.buttonStyle(.borderless).brandFont(14,weight:650).foregroundStyle(Brand.muted).padding(.top,6)}
  }}
 }
 @ViewBuilder private var detail:some View{
  if let goal=goals.first(where:{$0.uid==selected}) ?? goals.first(where:{GoalGraph.parent($0)==nil}){
   GoalDetailView(goal:goal,path:$path,onEdit:{editGoal=goal;editing=true}).id(goal.uid)
  }
 }
}

struct GoalDetailView:View {
 @EnvironmentObject var model:RotamModel
 let goal:WireRecord
 @Binding var path:[Route]
 let onEdit:()->Void
 @State private var deleting=false
 @State private var stepRequest:GoalStepRequest?
 @State private var logSheet=false
 @State private var log:WireRecord?
 @State private var scheduleRequest:GoalScheduleRequest?
 private var rows:[WireRecord]{model.goalPresentation.byUID[goal.uid]?.steps ?? []}
 private var next:WireRecord?{model.goalPresentation.byUID[goal.uid]?.next}
 private var active:Bool{GoalTracking.state(goal)=="active"}
 private var linked:PortablePlan?{model.plans.first{p in p.fields["goalUid"]?.string==goal.uid && !p.deleted && (next != nil ? p.metadata["goalStepUid"]?.string==next?.uid:p.date==PlanDates.key(Date()))}}
 var body:some View{
  ScrollView{VStack(alignment:.leading,spacing:22){
   HStack(alignment:.top){Text((try? goal.fields()["title"]?.string) ?? "Hedef").brandFont(30,weight:800).accessibilityIdentifier("goal-title");Spacer();actions}
   let value=model.goalPresentation.byUID[goal.uid]?.progress ?? 0,total=model.goalPresentation.byUID[goal.uid]?.target ?? 0
   Text(model.goalPresentation.byUID[goal.uid]?.summary ?? "").brandFont(20,weight:750).accessibilityIdentifier("goal-progress")
   if total>0,GoalTracking.mode(goal) != "steps"{ProgressView(value:min(value,total),total:total).tint(Brand.orange).rotamMotion(value:value)}
   Text(model.goalPresentation.byUID[goal.uid]?.stateLabel ?? "").brandFont(14).foregroundStyle(Brand.muted)
   if let reason=GoalTracking.details(goal)["reason"]?.string,!reason.isEmpty{Text(reason).brandFont(16).foregroundStyle(Brand.muted)}
   if active{nextCard}
   if GoalTracking.mode(goal)=="steps" || !rows.isEmpty{
    HStack{SectionTitle(title:"Adımlar");Spacer();Button("Adım ekle"){stepRequest=GoalStepRequest(record:nil)}.buttonStyle(QuietButton()).disabled(!active)}
    ForEach(rows,id:\.uid){r in stepRow(r)}
   }
   GoalManagementView(goal:goal,onSelect:{path.append(.goal($0))})
   SectionTitle(title:"İlerleme geçmişi")
   let logs=(model.goalPresentation.byUID[goal.uid]?.logs ?? [])
   if logs.isEmpty{Text(GoalTracking.mode(goal)=="legacy" ? "Eski sayaç kaydın korundu. Düzenle’den birimli yeni takip başlatabilirsin.":"İlk kaydın burada görünecek.").brandFont(15).foregroundStyle(Brand.muted)}
   ForEach(logs,id:\.uid){r in logRow(r)}
  }.padding(.bottom,32)}
  .sheet(item:$stepRequest){request in GoalStepEditor(goal:goal,step:request.record).environmentObject(model)}
  .sheet(isPresented:$logSheet){GoalLogEditor(goal:goal,plan:nil,log:log).environmentObject(model)}
  .sheet(item:$scheduleRequest){request in GoalScheduleEditor(goal:goal,title:request.title,quantity:request.quantity){uid in scheduleRequest=nil;path.append(.plan(uid))}.environmentObject(model)}

 }
 private var actions:some View{
  Menu{
   Button("Düzenle",action:onEdit)
   Button(active ? "Ara ver":"Devam et"){changeState(active ? "paused":"active")}
   if GoalTracking.state(goal) != "archived"{Button("Arşivle"){changeState("archived")}}
   Divider()
   Button("Sil",role:.destructive){deleting=true}
  }label:{Image(systemName:"ellipsis").frame(width:44,height:44)}
   .accessibilityLabel("Hedef seçenekleri").disabled(model.busy)
   .confirmationDialog("“\((try? goal.fields()["title"]?.string) ?? "Hedef")” silinsin mi?",isPresented:$deleting,titleVisibility:.visible){
    Button("Sil",role:.destructive){deleteGoal()}
    Button("Arşivle"){changeState("archived")}
    Button("Vazgeç",role:.cancel){}
   }message:{Text("Hedef listelerden kalkar ve kendi oluşturduğu günlük rutin durur. Geçmiş planların silinmez.")}
 }
 /// Same semantics as Android: the goal is marked deleted everywhere and its own routines stop.
 private func deleteGoal(){Task{
  let routines=model.records.filter{r in r.kind == .series && ((try? r.fields()["template"]?.fields?["goalUid"]?.string) ?? nil)==goal.uid}.map(\.uid)
  _ = await model.goalAction(sound:.delete){store in var d=GoalTracking.details(goal);d["state"] = .string("deleted");_ = try await store.saveTrackedGoal(goal.changing(["details":.object(d)]),expected:goal);for uid in routines{_ = try await store.deleteRoutine(uid)}}
 }}
 private func changeState(_ state:String){Task{_ = await model.goalAction{store in var d=GoalTracking.details(goal);d["state"] = .string(state);_ = try await store.saveTrackedGoal(goal.changing(["details":.object(d)]),expected:goal)}}}
 private var nextCard:some View{
  VStack(alignment:.leading,spacing:14){Text("Sıradaki adım").brandFont(13,weight:800).foregroundStyle(Brand.orange)
   Text(linked?.title ?? next.flatMap{try? $0.fields()["title"]?.string} ?? (GoalTracking.mode(goal)=="steps" ? rows.isEmpty ? "İlk adımını yaz":rows.contains{!GoalTracking.done($0,model.records)} ? "Açık adımlar beklemede":"Bütün adımlar tamamlandı":GoalTracking.details(goal)["nextTitle"]?.string ?? "Bugün küçük bir adım at")).brandFont(23,weight:750)
   if GoalTracking.mode(goal)=="steps",next==nil{Button("İlk adımı ekle"){stepRequest=GoalStepRequest(record:nil)}.buttonStyle(PrimaryButton())}
   else{
    Button(linked==nil ? "Bugün’e ekle":"Bugün’de gör"){
     if let linked{path.append(.plan(linked.id))}
     else if let next{Task{var uid:String?;let success=await model.goalAction{store in uid=try await store.scheduleGoal(goal,step:next,title:(try next.fields()["title"]?.string) ?? "Adım")};if success,let uid{path.append(.plan(uid))}}}
     else{scheduleRequest=GoalScheduleRequest(title:GoalTracking.details(goal)["nextTitle"]?.string ?? "",quantity:GoalTracking.details(goal)["planTarget"].map{GoalTracking.number(GoalTracking.numeric($0))} ?? "1")}
    }.buttonStyle(PrimaryButton()).accessibilityIdentifier("goal-today")
    Button(next==nil ? "\(GoalTracking.unit(goal).capitalized) kaydet":"Adımı tamamla"){
     if let next{completeStep(next)}else{log=nil;logSheet=true}
    }.buttonStyle(QuietButton())
   }
  }.padding(22).frame(maxWidth:.infinity,alignment:.leading).background(Brand.peach,in:RoundedRectangle(cornerRadius:20)).disabled(model.busy)
 }
 private func completeStep(_ step:WireRecord){Task{_ = await model.goalAction{store in let p=model.plans.first{$0.metadata["goalStepUid"]?.string==step.uid};try await store.recordGoal(goal,amount:1,plan:p?.record,step:step,uid:"step:\(step.uid)",restore:true)}}}
 private func stepRow(_ r:WireRecord)->some View{
  VStack(alignment:.leading,spacing:6){HStack(alignment:.top){Button{if (model.goalPresentation.byUID[goal.uid]?.completedSteps.contains(r.uid) ?? false){Task{_ = await model.goalAction{store in for log in (model.goalPresentation.byUID[goal.uid]?.logs ?? []) where GoalTracking.live(log) && (try? log.fields()["stepUid"]?.string)==r.uid{try await store.correctGoalLog(log,reversed:true)}}}}else{completeStep(r)}}label:{Image(systemName:(model.goalPresentation.byUID[goal.uid]?.completedSteps.contains(r.uid) ?? false) ? "checkmark.circle.fill":"circle").font(.title2).frame(width:44,height:44)}.buttonStyle(FullHitButtonStyle());Text((try? r.fields()["title"]?.string) ?? "Adım").brandFont(17).frame(maxWidth:.infinity,alignment:.leading);Button{stepRequest=GoalStepRequest(record:r)}label:{Image(systemName:"pencil").frame(width:44,height:44)}.buttonStyle(FullHitButtonStyle()).accessibilityLabel("Adımı düzenle")}
   HStack{Button("Yukarı"){move(r,-1)}.disabled(rows.first==r);Button("Aşağı"){move(r,1)}.disabled(rows.last==r)}.buttonStyle(QuietButton())
  }.padding(.vertical,10).overlay(alignment:.bottom){Divider().overlay(Brand.line)}.disabled(!active||model.busy)
 }
 private func move(_ r:WireRecord,_ n:Int){Task{_ = await model.goalAction{try await $0.reorderGoalStep(goal,step:r,by:n)}}}
 private func logRow(_ r:WireRecord)->some View{
  let f=(try? r.fields()) ?? [:]
  return VStack(alignment:.leading,spacing:8){Text("\(f["date"]?.string ?? "") · \(GoalTracking.number(GoalTracking.numeric(f["amount"]))) \(f["unit"]?.string ?? "")\(GoalTracking.live(r) ? "":" · Geri alındı")").brandFont(15,weight:750)
   if let title=f["planTitle"]?.string{Button(title){if let uid=f["planUid"]?.string{path.append(.plan(uid))}}.buttonStyle(QuietButton())}
   if let title=f["stepTitle"]?.string{Text(title).brandFont(14).foregroundStyle(Brand.muted)}
   if f["sourceLogUid"] != nil{Text("Kaynak planın ilerleme kaydıyla birlikte güncellenir.").brandFont(14).foregroundStyle(Brand.muted)}else if GoalTracking.live(r){HStack{if GoalTracking.mode(goal) != "steps"{Button("Düzelt"){log=r;logSheet=true}};Button("Kaydı geri al"){Task{_ = await model.goalAction{try await $0.correctGoalLog(r,reversed:true)}}}}.buttonStyle(QuietButton()).disabled(model.busy)}else{Button("Kaydı yeniden uygula"){Task{_ = await model.goalAction{try await $0.correctGoalLog(r,reversed:false)}}}.buttonStyle(QuietButton()).disabled(model.busy)}
  }.surfaceCard()
 }
}

struct MacGoalEditor:View {
 @EnvironmentObject var model:RotamModel
 @Environment(\.dismiss) private var dismiss
 let record:WireRecord?
 var onSaved:(String)->Void={_ in}
 @State private var title=""
 @State private var first=""
 @State private var mode="steps"
 @State private var quantity=""
 @State private var unit="oturum"
 @State private var period="weekly"
 @State private var reason=""
 @State private var deadline=""
 @State private var extras=false
 @State private var restart=false
 @State private var loaded=false
 @State private var position="0"
 @State private var daily=""
 @State private var category=""
 @State private var categoryEdited=false
 var body:some View{
  NavigationStack{Form{
   TextField("Hedef adı",text:$title).accessibilityIdentifier("goal-name").onSubmit{if !title.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty,!model.busy{save()}}
   if !category.isEmpty{TextField("Kategori",text:Binding(get:{category},set:{category=$0;categoryEdited=true}))}
   if record==nil{TextField("İlk adım · isteğe bağlı",text:$first).accessibilityIdentifier("goal-first")}
   Picker("Takip biçimi",selection:$mode){Text("Adımlarla bitir").tag("steps");Text("Bir miktara ulaş").tag("amount");Text("Düzenli yap").tag("regular");if record.map(GoalTracking.mode)=="legacy"{Text("Eski sayaç").tag("legacy")}}
   if mode != "steps"{TextField("Hedef miktarı",text:$quantity).keyboardType(.numberPad);if mode=="amount"{TextField(unit=="sayfa" ? "Şu anki sayfa":"Şimdiye kadar yaptığın miktar",text:$position).keyboardType(.decimalPad);TextField(unit=="sayfa" ? "Günlük sayfa · isteğe bağlı":"Günlük miktar · isteğe bağlı",text:$daily).keyboardType(.decimalPad)};TextField("Birim · sayfa, dakika, oturum…",text:$unit);if mode=="regular"||mode=="legacy"{Picker("Dönem",selection:$period){Text("Günlük").tag("daily");Text("Haftalık").tag("weekly");Text("Aylık").tag("monthly");Text("Yıllık").tag("yearly")}}}
   DisclosureGroup("Diğer ayrıntılar",isExpanded:$extras){TextField("Neden önemli?",text:$reason);TextField("Bitiş tarihi · YYYY-MM-DD",text:$deadline)}
   if let record,(mode != GoalTracking.mode(record)||unit != GoalTracking.unit(record)||period != (try? record.fields()["period"]?.string)){
    Toggle("Geçmişi arşivleyerek yeni takip başlat",isOn:$restart);Text("Eski miktarlar, birimler ve plan bağlantıları korunur.").foregroundStyle(Brand.muted)
   }
   if let error=model.error{Text(error).foregroundStyle(.red)}
  }.scrollContentBackground(.hidden).background(Brand.background).navigationTitle(record==nil ? "Yeni hedef":"Hedefi düzenle")
   .toolbar{ToolbarItem(placement:.cancellationAction){Button("Vazgeç"){dismiss()}};ToolbarItem(placement:.confirmationAction){Button("Kaydet"){save()}.keyboardShortcut(.defaultAction).disabled(title.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty||model.busy||(mode != "steps" && (Int64(quantity) ?? 0)<=0))}}
   .onAppear{guard !loaded else{return};loaded=true;if let record{let f=(try? record.fields()) ?? [:],d=GoalTracking.details(record);title=f["title"]?.string ?? "";mode=GoalTracking.mode(record);quantity=String(f["targetCount"]?.integer ?? 1);unit=GoalTracking.unit(record);period=f["period"]?.string ?? "weekly";reason=d["reason"]?.string ?? "";deadline=d["deadline"]?.string ?? "";category=f["category"]?.string ?? "";position=GoalTracking.number((try? GoalTracking.progress(record,model.records)) ?? 0);daily=d["dailyTarget"].map{GoalTracking.number(GoalTracking.numeric($0))} ?? ""}}
  }.frame(minWidth:320,idealWidth:520,minHeight:400)
  .onChange(of:mode){_,v in if v=="amount",["adım","oturum"].contains(unit){unit="sayfa"}}
  .task(id:title){guard !title.isEmpty,!categoryEdited,record==nil || title != (try? record?.fields()["title"]?.string) else{return};let captured=title;category=PlanIntelligence.quickCategory(title,history:model.plans);do{try await Task.sleep(for:.milliseconds(400));if let owner=model.account?.uid,model.sharePlans{let label=try await model.gateway.classify(captured,owner:owner);if !Task.isCancelled,title==captured,!categoryEdited,model.account?.uid==owner,model.sharePlans{category=label}}}catch{}}

 }
 private func save(){Task{
  var uid:String?
  let success=await model.goalAction{store in
   if !deadline.isEmpty{_ = try PlanDates.day(deadline)}
   var f=(try? record?.fields()) ?? ["uid":.string(UUID().uuidString.lowercased()),"currentCount":.integer(0),"category":.string("kisisel"),"isCompleted":.bool(false)]
   var d=record.map(GoalTracking.details) ?? [:];d["mode"] = .string(mode);d["unit"] = .string(mode=="steps" ? "adım":unit.trimmingCharacters(in:.whitespacesAndNewlines));d["reason"] = .string(reason);d["deadline"] = .string(deadline);d["state"] = .string(record.map(GoalTracking.state) ?? "active")
   if mode=="amount"{
    guard let current=Double(position.replacingOccurrences(of:",",with:".")),current.isFinite,current>=0 else{throw RotamDataError.invalid("Şu anki miktarı yaz.")}
    let logs=record.map{((try? GoalTracking.progress($0,model.records)) ?? 0)-GoalTracking.numeric(GoalTracking.details($0)["startingAmount"])} ?? 0
    guard current>=logs else{throw RotamDataError.invalid("Şu anki miktar kayıtlı ilerlemeden az olamaz. Yanlış kaydı geçmişten düzelt.")}
    d["startingAmount"] = .number(current-logs)
    if !daily.isEmpty{guard let n=Double(daily.replacingOccurrences(of:",",with:".")),n.isFinite,n>0 else{throw RotamDataError.invalid("Günlük miktar sıfırdan büyük olmalı.")};d["dailyTarget"] = .number(n);d["planTarget"] = .number(n);d["nextTitle"] = .string("\(GoalTracking.number(n)) \(unit) · \(title)")}
   }
   f["category"] = .string(category.isEmpty ? "Kişisel":category)
   f["details"] = .object(d);f["title"] = .string(title.trimmingCharacters(in:.whitespacesAndNewlines));f["period"] = .string(period);f["targetCount"] = .integer(mode=="steps" ? 1:Int64(quantity) ?? 1)
   if f["dueDate"]==nil || (try? record?.fields()["period"]?.string) != period{var c=Calendar(identifier:.gregorian);c.timeZone = .current;let date=Date();let component:Calendar.Component=period=="daily" ? .day:period=="weekly" ? .weekOfYear:period=="monthly" ? .month:.year;c.firstWeekday=2;let end=c.dateInterval(of:component,for:date)!.end.addingTimeInterval(-1);f["dueDate"] = .string(PlanDates.key(end))}
   uid=try await store.saveTrackedGoal(WireRecord(kind:.goal,fields:f),expected:record,firstStep:first,restart:restart)
  }
  if success,let uid{onSaved(uid);dismiss()}
 }}
}

struct GoalLogEditor:View {
 @EnvironmentObject var model:RotamModel
 @Environment(\.dismiss) private var dismiss
 let goal:WireRecord
 let plan:PortablePlan?
 let log:WireRecord?
 @State private var amount=""
 @State private var day=Date()
 var body:some View{NavigationStack{Form{
  TextField("Gerçekte yaptığın miktar · \((plan.map{GoalGraph.planUnit($0,goal)} ?? GoalTracking.unit(goal)))",text:$amount).keyboardType(.decimalPad).accessibilityIdentifier("goal-amount")
  if log==nil{DatePicker("Kayıt günü",selection:$day,in:...Date(),displayedComponents:.date)}
  Text(plan==nil ? "Doğrudan hedefe eklenir. Başka bir planı tamamlamaz.":"Bu miktar hem hedefe hem bugünkü plana bir kez eklenir.").foregroundStyle(Brand.muted)
  if let error=model.error{Text(error).foregroundStyle(.red)}
 }.scrollContentBackground(.hidden).background(Brand.background).navigationTitle("\((plan.map{GoalGraph.planUnit($0,goal)} ?? GoalTracking.unit(goal)).capitalized) kaydet").toolbar{ToolbarItem(placement:.cancellationAction){Button("Vazgeç"){dismiss()}};ToolbarItem(placement:.confirmationAction){Button("Kaydet"){
  let requestID=UUID().uuidString.lowercased()
  Task{let success=await model.goalAction{store in let n=Double(amount.replacingOccurrences(of:",",with:".")) ?? 0;if let log{try await store.correctGoalLog(log,amount:n)}else if GoalTracking.mode(goal)=="legacy"{try await store.adjustGoal(goal,amount:Int(n))}else{try await store.recordGoal(goal,amount:n,plan:plan?.record,uid:requestID,day:PlanDates.key(day))}};if success{dismiss()}}
 }.keyboardShortcut(.defaultAction).disabled(model.busy||(Double(amount.replacingOccurrences(of:",",with:".")) ?? 0)<=0)}}
 .onAppear{if let log{amount=GoalTracking.number(GoalTracking.numeric(try? log.fields()["amount"]))}}
 }.frame(minWidth:320,idealWidth:460,minHeight:300)}
}

extension RotamModel {
 func goalAction(sound:Sfx = .toggle,_ action:(RecordStore)async throws->Void)async->Bool {
  guard datasetAccessible,!busy,let store else{return false};busy=true;error=nil;defer{busy=false}
  do{try await action(store);await changed(nil,sound:sound);return true}catch{report(error);return false}
 }
}

struct GoalPlanPanel:View {
 @EnvironmentObject var model:RotamModel
 let plan:PortablePlan
 @State private var logRequest:GoalPlanLogRequest?
 @State private var linking=false
 private var goal:WireRecord?{model.records.first{$0.kind == .goal && $0.uid==plan.fields["goalUid"]?.string}}
 var body:some View{
  VStack(alignment:.leading,spacing:14){
   if let goal{
    VStack(alignment:.leading,spacing:12){Text((try? goal.fields()["title"]?.string) ?? "Hedef").brandFont(18,weight:750);Text(model.goalPresentation.byUID[goal.uid]?.summary ?? "").brandFont(14).foregroundStyle(Brand.muted)
     if plan.metadata["goalTracking"]?.boolean==true{
      Text("Bu plan · \(GoalTracking.number(GoalGraph.amount(plan,goal,model.records))) / \(GoalTracking.number(GoalTracking.numeric(plan.metadata["goalTarget"] ?? .integer(1)))) \(GoalGraph.planUnit(plan,goal))").brandFont(15)
      if plan.metadata["goalStepUid"]==nil && GoalGraph.planUnit(plan,goal) != "oturum"{Button("\(GoalGraph.planUnit(plan,goal).capitalized) kaydet"){logRequest=GoalPlanLogRequest(goal:goal)}.buttonStyle(PrimaryButton()).disabled(GoalTracking.state(goal) != "active")}
      ForEach((model.goalPresentation.byUID[goal.uid]?.logs ?? []).filter{GoalTracking.live($0) && (try? $0.fields()["planUid"]?.string)==plan.id},id:\.uid){log in
       HStack{Text("+\(GoalTracking.number(GoalTracking.numeric(try? log.fields()["amount"]))) \(GoalGraph.planUnit(plan,goal))").brandFont(14);Spacer();Button("Kaydı geri al"){Task{_ = await model.goalAction{try await $0.correctGoalLog(log,reversed:true)}}}.buttonStyle(QuietButton())}
      }
     }
    }.surfaceCard()
    Button("Hedef bağlantısını kaldır"){Task{_ = await model.goalAction{try await $0.unlinkGoalPlan(plan.record,goal:goal)}}}.buttonStyle(QuietButton())
   }
   ForEach(model.goalPresentation.goals.filter{$0.uid != goal?.uid && GoalGraph.linked(plan,$0)},id:\.uid){g in VStack(alignment:.leading){Text("Bağlı hedef · "+((try? g.fields()["title"]?.string) ?? "Hedef")).brandFont(14).foregroundStyle(Brand.muted);if GoalTracking.mode(g) != "steps",let goal,GoalTracking.unit(g) != GoalGraph.planUnit(plan,goal){Button("\(GoalTracking.unit(g).capitalized) kaydet"){logRequest=GoalPlanLogRequest(goal:g)}.buttonStyle(QuietButton())};Button("Bağlantıyı kaldır"){Task{_ = await model.goalAction{try await $0.unlinkGoalPlan(plan.record,goal:g)}}}.buttonStyle(QuietButton())}}
   if !plan.completed,(model.goalPresentation.amounts[plan.id] ?? 0)==0,model.records.contains(where:{$0.kind == .goal && GoalTracking.state($0)=="active"}){Button(goal==nil ? "Bir hedefe bağla":"Başka hedefe bağla"){linking=true}.buttonStyle(QuietButton())}
  }.sheet(item:$logRequest){request in GoalLogEditor(goal:request.goal,plan:plan,log:nil).environmentObject(model)}
   .sheet(isPresented:$linking){GoalPlanLinkEditor(plan:plan).environmentObject(model)}
 }
}
private struct GoalPlanLogRequest:Identifiable{let goal:WireRecord;var id:String{goal.uid}}
private struct GoalPlanLinkEditor:View{
 @EnvironmentObject var model:RotamModel
 @Environment(\.dismiss) private var dismiss
 let plan:PortablePlan
 @State private var selected=""
 @State private var step=""
 @State private var quantity="1"
 private var goals:[WireRecord]{model.records.filter{$0.kind == .goal && GoalTracking.state($0)=="active"}}
 var body:some View{NavigationStack{Form{
  if plan.seriesUID != nil{Text("Bu rutin ve sonraki açık oturumları bağlanır. Gelecek oturumlar tamamlanmadan ilerleme sayılmaz.").foregroundStyle(Brand.muted)}
  Picker("Hedef",selection:$selected){Text("Hedef seç").tag("");ForEach(goals,id:\.uid){g in Text((try? g.fields()["title"]?.string) ?? "Hedef").tag(g.uid)}}
  if let goal=goals.first(where:{$0.uid==selected}){
   if GoalTracking.mode(goal)=="steps",plan.seriesUID==nil{Picker("Adım",selection:$step){Text("Adım seç").tag("");ForEach((model.goalPresentation.byUID[goal.uid]?.steps ?? []),id:\.uid){s in Text((try? s.fields()["title"]?.string) ?? "Adım").tag(s.uid)}}}
   else if GoalTracking.mode(goal) != "legacy"{TextField("Planın miktarı · \(GoalGraph.planUnit(plan,goal))",text:$quantity).keyboardType(.decimalPad)}
  }
  if let error=model.error{Text(error).foregroundStyle(.red)}
 }.scrollContentBackground(.hidden).background(Brand.background).navigationTitle("Hedef bağlantısı").toolbar{ToolbarItem(placement:.cancellationAction){Button("Vazgeç"){dismiss()}};ToolbarItem(placement:.confirmationAction){Button("Bağla"){Task{guard let goal=goals.first(where:{$0.uid==selected})else{return};let s=(model.goalPresentation.byUID[goal.uid]?.steps ?? []).first{$0.uid==step};let success=await model.goalAction{try await $0.linkGoalPlan(plan.record,goal:goal,step:s,target:s==nil ? Double(quantity.replacingOccurrences(of:",",with:".")) ?? 0:1)};if success{dismiss()}}}.disabled(selected.isEmpty||model.busy||(goals.first(where:{$0.uid==selected}).map(GoalTracking.mode)=="steps"&&plan.seriesUID==nil&&step.isEmpty))}}
 .onChange(of:selected){_,_ in step=""}
 }.frame(minWidth:320,idealWidth:460,minHeight:340)}
}

private struct GoalStepRequest:Identifiable{let id=UUID();let record:WireRecord?}
private struct GoalScheduleRequest:Identifiable{let id=UUID();let title:String;let quantity:String}
private struct GoalStepEditor:View{
 @EnvironmentObject var model:RotamModel
 @Environment(\.dismiss) private var dismiss
 let goal:WireRecord
 let step:WireRecord?
 @State private var title:String
 @State private var minutes:String
 @State private var blocker:String
 @State private var dependencies:Set<String>
 @State private var criterion:Bool
 init(goal:WireRecord,step:WireRecord?){self.goal=goal;self.step=step;let f=(try? step?.fields()) ?? [:];_title=State(initialValue:f["title"]?.string ?? "");_minutes=State(initialValue:f["minutes"]?.integer.map{String($0)} ?? "");_blocker=State(initialValue:f["blocker"]?.string ?? "");_dependencies=State(initialValue:Set(GoalGraph.strings(f,"dependsOn")));_criterion=State(initialValue:f["criterion"]?.boolean ?? false)}
 var body:some View{NavigationStack{Form{
  TextField("Yapılabilir bir adım",text:$title)
  DisclosureGroup("Süre, engel ve bağımlılıklar"){
   TextField("Tahmini dakika · isteğe bağlı",text:$minutes).keyboardType(.numberPad)
   TextField("Bekleyen engel · isteğe bağlı",text:$blocker,axis:.vertical)
   Toggle("Bu, sonucun başarı ölçütü",isOn:$criterion)
   ForEach(model.goalPresentation.goals.flatMap{model.goalPresentation.byUID[$0.uid]?.steps ?? []}.filter{$0.uid != step?.uid},id:\.uid){s in Toggle("Önce "+((try? s.fields()["title"]?.string) ?? "adım"),isOn:Binding(get:{dependencies.contains(s.uid)},set:{if $0{dependencies.insert(s.uid)}else{dependencies.remove(s.uid)}}))}
  }
  if let e=model.error{Text(e).foregroundStyle(.red)}
 }.tint(Brand.amber).scrollContentBackground(.hidden).background(Brand.background)
 .navigationTitle(step==nil ? "Adım ekle":"Adımı düzenle")
 .toolbar{ToolbarItem(placement:.cancellationAction){Button("Vazgeç"){dismiss()}};ToolbarItem(placement:.confirmationAction){Button("Kaydet"){Task{let success=await model.goalAction{try await $0.configureGoalStep(goal,step:step,title:title,minutes:Int(minutes) ?? 0,blocker:blocker,dependencies:Array(dependencies),criterion:criterion)};if success{dismiss()}}}.keyboardShortcut(.defaultAction).disabled(title.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty||model.busy)}}
 }.frame(minWidth:320,idealWidth:480,minHeight:360)}
}
private struct GoalScheduleEditor:View{
 @EnvironmentObject var model:RotamModel
 @Environment(\.dismiss) private var dismiss
 let goal:WireRecord
 let onSaved:(String)->Void
 @State private var title:String
 @State private var quantity:String
 init(goal:WireRecord,title:String,quantity:String,onSaved:@escaping(String)->Void){self.goal=goal;self.onSaved=onSaved;_title=State(initialValue:title);_quantity=State(initialValue:quantity)}
 var body:some View{NavigationStack{Form{
  Section{TextField("Adım adı",text:$title);TextField("Bugün için miktar · \(GoalTracking.unit(goal))",text:$quantity).keyboardType(.decimalPad)}.listRowBackground(Brand.surface)
  if let e=model.error{Text(e).foregroundStyle(.red).listRowBackground(Brand.surface)}
 }.scrollContentBackground(.hidden).background(Brand.background).navigationTitle("Bugün ne yapacaksın?")
 .toolbar{ToolbarItem(placement:.cancellationAction){Button("Vazgeç"){dismiss()}};ToolbarItem(placement:.confirmationAction){Button("Bugün’e ekle"){Task{var uid:String?;let success=await model.goalAction{store in uid=try await store.scheduleGoal(goal,step:nil,title:title,quantity:Double(quantity.replacingOccurrences(of:",",with:".")) ?? 0)};if success,let uid{dismiss();onSaved(uid)}}}.keyboardShortcut(.defaultAction).disabled(title.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty||model.busy||(Double(quantity.replacingOccurrences(of:",",with:".")) ?? 0)<=0)}}
 }.frame(minWidth:320,idealWidth:520,minHeight:340,idealHeight:420)}
}
