import SwiftUI

struct GoalDestinationView:View {
 @EnvironmentObject var model:RotamModel
 let uid:String
 @Binding var path:[Route]
 @State private var editing=false
 var body:some View{Group{if let goal=model.goalPresentation.goals.first(where:{$0.uid==uid}){GoalDetailView(goal:goal,path:$path,onEdit:{editing=true}).padding(28).sheet(isPresented:$editing){MacGoalEditor(record:goal).environmentObject(model)}}}.navigationTitle("Hedef")}
}
struct GoalManagementView:View {
 @EnvironmentObject var model:RotamModel
 let goal:WireRecord
 let onSelect:(String)->Void
 @State private var review=false
 @State private var ai=false
 @State private var expanded=false
 @State private var managing=false
 @State private var child=false
 @State private var childTitle=""
 private var children:[WireRecord]{(model.goalPresentation.byUID[goal.uid]?.children ?? []).compactMap{model.goalPresentation.byUID[$0]?.goal}}
 var body:some View{
  VStack(alignment:.leading,spacing:14){
   if !children.isEmpty{SectionTitle(title:"Alt hedefler");ForEach(children,id:\.uid){g in Button{onSelect(g.uid)}label:{HStack{VStack(alignment:.leading){Text((try? g.fields()["title"]?.string) ?? "Hedef").brandFont(17,weight:700);Text(model.goalPresentation.byUID[g.uid]?.stateLabel ?? "").brandFont(13).foregroundStyle(Brand.muted)};Spacer();Image(systemName:"chevron.right")}}.buttonStyle(FullHitButtonStyle())}}
   DisclosureGroup("Yol haritası ve bağlantılar",isExpanded:$expanded){VStack(alignment:.leading,spacing:12){
    Button("Haftayı değerlendir"){review=true}.buttonStyle(QuietButton())
    Button("Rotam AI ile yol haritasını gözden geçir"){ai=true}.buttonStyle(QuietButton())
    HStack{Button("Alt hedef ekle"){childTitle="";child=true};Button("Odak ve ayrıntılar"){managing=true}}.buttonStyle(QuietButton())
    if let blocker=GoalTracking.details(goal)["blocker"]?.string,!blocker.isEmpty{Text("Bekleyen engel · "+blocker).foregroundStyle(Brand.muted)}
    Text("Ara verme yeni önerileri durdurur. Takvimde onayladığın işler ve diğer hedeflere bağlı rutinler korunur.").brandFont(14).foregroundStyle(Brand.muted)
    if GoalTracking.mode(goal)=="steps"{Text("Adım sayısı yol haritasını gösterir; sonucun yüzdesi değildir.").brandFont(14).foregroundStyle(Brand.muted)}
    HStack{Button("Fikir olarak sakla"){state("idea")};Button("Sonucu tamamladım"){state("completed")};Button("Devam et"){state("active")}}.buttonStyle(QuietButton())
   }.padding(.top,10)}
  }.sheet(isPresented:$review){GoalWeeklyReview(goal:goal).environmentObject(model)}.sheet(isPresented:$ai){GoalCreationView(onSaved:{_ in ai=false},existing:goal).environmentObject(model)}.sheet(isPresented:$managing){GoalFactsEditor(goal:goal).environmentObject(model)}
  .sheet(isPresented:$child){NavigationStack{Form{TextField("Ulaşılacak sonuç",text:$childTitle)}.navigationTitle("Alt hedef").toolbar{ToolbarItem(placement:.cancellationAction){Button("Vazgeç"){child=false}};ToolbarItem(placement:.confirmationAction){Button("Ekle"){addChild()}.disabled(childTitle.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty||model.busy)}}}.frame(minWidth:360,minHeight:300)}
 }
 private func state(_ state:String){Task{_ = await model.goalAction{try await $0.setGoalGraph(goal,changes:["state":.string(state)])}}}
 private func addChild(){Task{let success=await model.goalAction{store in var f=try goal.fields();f["uid"] = .string(UUID().uuidString.lowercased());f["title"] = .string(childTitle);f["currentCount"] = .integer(0);f["targetCount"] = .integer(1);f["details"] = .object(["mode":.string("steps"),"unit":.string("adım"),"state":.string("active"),"parentUid":.string(goal.uid)]);_ = try await store.saveTrackedGoal(WireRecord(kind:.goal,fields:f),expected:nil)};if success{child=false}}}
}
private struct GoalFactsEditor:View {
 @EnvironmentObject var model:RotamModel
 @Environment(\.dismiss) private var dismiss
 let goal:WireRecord
 @State private var dependencies:Set<String>=[]
 @State private var priority=1
 @State private var parent=""
 @State private var focus=false
 @State private var blocker=""
 @State private var minimum=""
 @State private var ideal=""
 @State private var loaded=false
 var body:some View{NavigationStack{Form{
  Toggle("Şu anda odaklanıyorum",isOn:$focus).tint(Brand.amber)
  Picker("Bir üst hedef",selection:$parent){Text("Bağımsız").tag("");ForEach(model.goalPresentation.goals.filter{$0.uid != goal.uid},id:\.uid){g in Text((try? g.fields()["title"]?.string) ?? "Hedef").tag(g.uid)}}
  Picker("Öncelik",selection:$priority){Text("Normal").tag(1);Text("Önemli").tag(2);Text("Öncelikli").tag(3)}
  DisclosureGroup("Önce tamamlanması gereken hedefler"){ForEach(model.goalPresentation.goals.filter{$0.uid != goal.uid},id:\.uid){other in Toggle((try? other.fields()["title"]?.string) ?? "Hedef",isOn:Binding(get:{dependencies.contains(other.uid)},set:{if $0{dependencies.insert(other.uid)}else{dependencies.remove(other.uid)}}))}}
  TextField("Engel veya beklenen cevap · isteğe bağlı",text:$blocker,axis:.vertical)
  if GoalTracking.mode(goal)=="regular"{TextField("Minimum miktar · isteğe bağlı",text:$minimum);TextField("İdeal miktar · isteğe bağlı",text:$ideal)}
  if let error=model.error{Text(error).foregroundStyle(.red)}
 }.navigationTitle("Odak ve ayrıntılar").toolbar{ToolbarItem(placement:.cancellationAction){Button("Vazgeç"){dismiss()}};ToolbarItem(placement:.confirmationAction){Button("Kaydet"){save()}.disabled(model.busy)}}
 .onAppear{if !loaded{loaded=true;let d=GoalTracking.details(goal);parent=GoalGraph.parent(goal) ?? "";focus=d["focus"]?.boolean ?? false;dependencies=Set(GoalGraph.strings(d,"dependsOnGoals"));priority=Int(d["priority"]?.integer ?? 1);blocker=d["blocker"]?.string ?? "";minimum=d["minimum"]?.string ?? "";ideal=d["ideal"]?.string ?? ""}}
 }.frame(minWidth:360,idealWidth:520,minHeight:380)}
 private func save(){Task{let saved=await model.goalAction{store in let target=GoalTracking.target(goal,model.records);if let min=Double(minimum),min<=0 || min>target{throw RotamDataError.invalid("Minimum, normal miktardan fazla olamaz.")};if let max=Double(ideal),max<target{throw RotamDataError.invalid("İdeal miktar normal miktardan az olamaz.")};try await store.setGoalGraph(goal,changes:["parentUid":parent.isEmpty ? .null:.string(parent),"priority":.integer(Int64(priority)),"dependsOnGoals":.array(dependencies.sorted().map(JSONValue.string)),"focus":.bool(focus),"blocker":.string(blocker),"minimum":.string(minimum),"ideal":.string(ideal)])};if saved{dismiss()}}}
}
