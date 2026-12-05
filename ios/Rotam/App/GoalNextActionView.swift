import SwiftUI
struct GoalNextActionView:View {
 @EnvironmentObject var model:RotamModel
 @Binding var path:[Route]
 @State private var capacity=45
 @State private var skipped:Set<String>=[]
 @State private var expanded=false
 private var candidate:(WireRecord,WireRecord)?{
  let nextTime=model.today.compactMap{p->Date? in guard !p.completed,let t=p.start,let at=try? PlanDates.instant(day:p.date,time:t),at>Date()else{return nil};return at}.min()
  let available=min(capacity,nextTime.map{max(0,Int($0.timeIntervalSinceNow/60))} ?? capacity)
  let snapshots=model.goalPresentation.byUID
  let goals=model.goalPresentation.goals.filter{g in guard let snapshot=snapshots[g.uid]else{return false};let d=snapshot.details;return snapshot.available && (d["blocker"]?.string ?? "").isEmpty && GoalGraph.strings(d,"dependsOnGoals").allSatisfy{snapshots[$0]?.completed==true}}.sorted{let a=snapshots[$0.uid]?.details ?? [:],b=snapshots[$1.uid]?.details ?? [:];if a["focus"]?.boolean != b["focus"]?.boolean{return a["focus"]?.boolean==true};if a["priority"]?.integer != b["priority"]?.integer{return (a["priority"]?.integer ?? 1)>(b["priority"]?.integer ?? 1)};return (a["deadline"]?.string ?? "9999")<(b["deadline"]?.string ?? "9999")}
  for goal in goals{if let snapshot=snapshots[goal.uid],let step=snapshot.eligible.first(where:{!skipped.contains($0.uid) && (snapshot.stepFields[$0.uid]?["minutes"]?.integer ?? 0)<=available}){return(goal,step)}};return nil
 }
 var body:some View{if let(g,s)=candidate{VStack(alignment:.leading,spacing:10){Text("Hedefinden bir adım").brandFont(13,weight:750).foregroundStyle(Brand.orange);Text((try? s.fields()["title"]?.string) ?? "Adım").brandFont(19,weight:700);Text((try? g.fields()["title"]?.string) ?? "Hedef").brandFont(14).foregroundStyle(Brand.muted)
  ViewThatFits(in:.horizontal){actions(g,s);VStack(alignment:.leading){actions(g,s)}}
  if expanded{Picker("Bugünkü zamanım",selection:$capacity){Text("Yoğun").tag(15);Text("Normal").tag(45);Text("Müsait").tag(90)}.pickerStyle(.segmented).frame(maxWidth:420)}
 }.padding(.vertical,12)}}
 private func actions(_ goal:WireRecord,_ step:WireRecord)->some View{HStack{Button("Bugün’e al"){Task{var uid:String?;let saved=await model.goalAction{uid=try await $0.scheduleGoal(goal,step:step,title:(try step.fields()["title"]?.string) ?? "Adım")};if saved,let uid{path.append(.plan(uid))}}};Button("Başka adım"){skipped.insert(step.uid)};Button("Bugünkü zamanım"){expanded.toggle()}}.buttonStyle(QuietButton())}
}
