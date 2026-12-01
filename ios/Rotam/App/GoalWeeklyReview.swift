import SwiftUI
struct GoalWeeklyReview:View {
 @EnvironmentObject var model:RotamModel
 @Environment(\.dismiss) private var dismiss
 let goal:WireRecord
 @State private var working=false
 @State private var reply=""
 @State private var error:String?
 @State private var roadmap=false
 private var logs:[WireRecord]{let from=(try? PlanDates.addDays(PlanDates.key(Date()),-6)) ?? "";return GoalTracking.logs(goal,model.records).filter{let day=(try? $0.fields()["date"]?.string) ?? "";return GoalTracking.live($0) && day>=from && day<=PlanDates.key(Date())}}
 var body:some View{NavigationStack{ScrollView{VStack(alignment:.leading,spacing:18){
  Text((try? goal.fields()["title"]?.string) ?? "Hedef").brandFont(24,weight:750)
  if logs.isEmpty{Text("Bu aralıkta ilerleme kaydı yok. Önceki geçmişin korunuyor.").foregroundStyle(Brand.muted)}
  ForEach(logs,id:\.uid){r in let f=(try? r.fields()) ?? [:];Text("\(f["date"]?.string ?? "") · \(GoalTracking.number(GoalTracking.numeric(f["amount"]))) \(f["unit"]?.string ?? "")").brandFont(15)}
  if !reply.isEmpty{Text(reply).brandFont(17).textSelection(.enabled)}
  if working{ProgressView("Değerlendiriliyor…")}
  Button("Rotam AI ile değerlendir",action:evaluate).buttonStyle(QuietButton()).disabled(working)
  if !reply.isEmpty{Button("Gelecek adımlar için taslak hazırla"){roadmap=true}.buttonStyle(QuietButton())}
  if let error{Text(error).foregroundStyle(.red)}
 }.padding(28)}}.navigationTitle("Son yedi gün").toolbar{ToolbarItem(placement:.cancellationAction){Button("Kapat"){dismiss()}}}
 .sheet(isPresented:$roadmap){GoalCreationView(onSaved:{_ in roadmap=false},existing:goal).environmentObject(model)}.frame(minWidth:360,idealWidth:580,minHeight:440)}
 private func evaluate(){Task{guard let owner=model.account?.uid else{error="AI değerlendirmesi için giriş yap.";return};working=true;defer{working=false};do{let plans=model.plans.filter{GoalGraph.linked($0,goal) && !$0.deleted && $0.date>=((try? PlanDates.addDays(PlanDates.key(Date()),-6)) ?? "") && $0.date<=PlanDates.key(Date())}.map{p in JSONValue.object(["title":.string(p.title),"date":.string(p.date),"outcome":.string(p.outcome)])};let facts=try JSONValue.object(["goal":.string(goal.body),"logs":.array(logs.map{.string($0.body)}),"plans":.array(plans)]).canonical();reply=try await model.gateway.goalInsight(facts,owner:owner);error=nil}catch{self.error=model.friendly(error)}}}
}
