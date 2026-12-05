import SwiftUI

struct FeaturedGoalView:View {
 @EnvironmentObject var model:RotamModel
 @Binding var path:[Route]
 @AppStorage("featured-goal") private var selected=""
 @State private var adding=false
 private var goals:[WireRecord]{model.goalPresentation.goals.filter{model.goalPresentation.byUID[$0.uid]?.available==true}.sorted{let a=model.goalPresentation.byUID[$0.uid]?.details["focus"]?.boolean==true,b=model.goalPresentation.byUID[$1.uid]?.details["focus"]?.boolean==true;return a==b ? $0.uid<$1.uid:a}}
 var body:some View{
  if let g=goals.first(where:{$0.uid==selected}) ?? goals.first,let snapshot=model.goalPresentation.byUID[g.uid]{
   FeaturedGoalContent(snapshot:snapshot,path:$path,choices:goals,selected:$selected).id(g.uid)
  }else{VStack(alignment:.leading,spacing:8){Text("Ulaşmak istediğin ne var?").brandFont(24,weight:750);Button("Hedef ekle"){adding=true}.buttonStyle(QuietButton())}.padding(24).frame(maxWidth:.infinity,alignment:.leading).background(Brand.routeSurface,in:RoundedRectangle(cornerRadius:22)).sheet(isPresented:$adding){GoalCreationView(onSaved:{id in adding=false;path.append(.goal(id))}).environmentObject(model)}}
 }
}
private struct FeaturedGoalContent:View {
 @EnvironmentObject var model:RotamModel
 @Environment(\.accessibilityReduceMotion) private var reduced
 @Environment(\.colorScheme) private var colorScheme
 let snapshot:GoalSnapshot
 @Binding var path:[Route]
 let choices:[WireRecord]
 @Binding var selected:String
 @State private var progress:Double
 @State private var pulse=false
 @State private var measuring=false
 init(snapshot:GoalSnapshot,path:Binding<[Route]>,choices:[WireRecord],selected:Binding<String>){self.snapshot=snapshot;_path=path;self.choices=choices;_selected=selected;_progress=State(initialValue:Self.ratio(snapshot))}
 private static func ratio(_ s:GoalSnapshot)->Double{s.target>0 && !(GoalTracking.mode(s.goal)=="steps" && !s.children.isEmpty) ? min(1,max(0,s.progress/s.target)):0}
 private var measured:Bool{snapshot.target>0 && !(GoalTracking.mode(snapshot.goal)=="steps" && !snapshot.children.isEmpty)}
 private var title:String{(try? snapshot.goal.fields()["title"]?.string) ?? "Hedef"}
 private var nextTitle:String{linked?.title ?? (GoalTracking.mode(snapshot.goal)=="steps" ? snapshot.next:nil).flatMap{snapshot.stepFields[$0.uid]?["title"]?.string} ?? snapshot.details["nextTitle"]?.string ?? title}
 private var linked:PortablePlan?{snapshot.plans.first{p in !p.deleted && ((GoalTracking.mode(snapshot.goal)=="steps" ? snapshot.next:nil).map{p.metadata["goalStepUid"]?.string==$0.uid} ?? (p.date==PlanDates.key(Date())))}}
 private var summary:String{let period=(try? snapshot.goal.fields()["period"]?.string) ?? "";let prefix=GoalTracking.mode(snapshot.goal)=="regular" ? ["daily":"Bugün ","weekly":"Bu hafta ","monthly":"Bu ay ","yearly":"Bu yıl "][period] ?? "":"";return prefix+snapshot.summary}
 var body:some View{VStack(alignment:.leading,spacing:16){
  VStack(alignment:.leading,spacing:12){
   HStack{Text("Öne çıkan hedef").brandFont(13,weight:750);Spacer();Menu{ForEach(choices,id:\.uid){g in Button((try? g.fields()["title"]?.string) ?? "Hedef"){selected=g.uid}}}label:{Image(systemName:"chevron.up.chevron.down").frame(width:44,height:44)}.accessibilityLabel("Öne çıkan hedefi değiştir");Button{path.append(.goal(snapshot.goal.uid))}label:{Image(systemName:"arrow.up.right").frame(width:44,height:44)}.accessibilityLabel("Hedef ayrıntısını aç")}.buttonStyle(FullHitButtonStyle())
   Text(title).brandFont(22,weight:800).frame(maxWidth:380,alignment:.leading).padding(.trailing,100).fixedSize(horizontal:false,vertical:true)
   if measured{ZStack{
    Circle().stroke(Brand.ink.opacity(0.12),lineWidth:6)
    Circle().trim(from:0,to:progress).stroke(Brand.orange,style:StrokeStyle(lineWidth:6,lineCap:.round)).rotationEffect(.degrees(-90))
    VStack(spacing:3){ViewThatFits{Text("\(GoalTracking.number(snapshot.progress)) / \(GoalTracking.number(snapshot.target))").brandFont(14,weight:750).fixedSize();VStack(spacing:1){Text("\(GoalTracking.number(snapshot.progress)) /");Text(GoalTracking.number(snapshot.target))}.brandFont(14,weight:750)};Text(GoalTracking.mode(snapshot.goal)=="steps" ? "adım":GoalTracking.unit(snapshot.goal)).brandFont(12,weight:650)}.padding(12)
   }.frame(width:96,height:96).accessibilityElement(children:.ignore).accessibilityLabel(summary).accessibilityIdentifier("featured-goal-progress")}else{Text(summary).brandFont(16,weight:700)}
   if measured && Self.ratio(snapshot)>=1{Text("Hedef tamamlandı").brandFont(13,weight:650)}
  }.padding(16).frame(maxWidth:.infinity,alignment:.leading)
  .background(alignment:.bottomTrailing){GeometryReader{geo in RouteIllustration(progress:progress,pulse:pulse,maximumWidth:360).frame(width:geo.size.width*0.48,height:190).offset(x:geo.size.width*0.52,y:max(0,geo.size.height-170))}.allowsHitTesting(false)}
  .background(LinearGradient(colors:colorScheme == .dark ? [Brand.routeSurface,Brand.routeSurface]:[Color(red:0.949,green:0.827,blue:0.722),Color(red:0.965,green:0.871,blue:0.784),Color(red:0.98,green:0.937,blue:0.894)],startPoint:.topLeading,endPoint:.bottomTrailing))
  .clipShape(RoundedRectangle(cornerRadius:24)).accessibilityIdentifier("featured-goal")
  ViewThatFits(in:.horizontal){HStack(spacing:12){Image(systemName:"book").font(.title3).foregroundStyle(Brand.orange);nextInfo;Spacer(minLength:8);nextAction};VStack(alignment:.leading,spacing:10){nextInfo;nextAction}}
   .padding(14).frame(maxWidth:.infinity,alignment:.leading).background(Brand.surface,in:RoundedRectangle(cornerRadius:18)).overlay(RoundedRectangle(cornerRadius:18).stroke(Brand.line))
 }.onChange(of:Self.ratio(snapshot)){old,value in withAnimation(reduced || !model.motion ? nil:.easeOut(duration:0.45)){progress=value};if old<1 && value==1 && !reduced && model.motion{Task{@MainActor in try? await Task.sleep(for:.milliseconds(450));pulse=true;try? await Task.sleep(for:.milliseconds(350));pulse=false}}}
 .sheet(isPresented:$measuring){if let p=linked{GoalLogEditor(goal:snapshot.goal,plan:p,log:nil).environmentObject(model)}}
 }
 private var nextInfo:some View{VStack(alignment:.leading,spacing:3){Text("Sıradaki adım").brandFont(11,weight:650).foregroundStyle(Brand.muted);Text(GoalTracking.mode(snapshot.goal)=="steps" && snapshot.next==nil ? (snapshot.target==0 ? "İlk adımını belirle":"Adımlar tamamlandı"):nextTitle).brandFont(15,weight:750).fixedSize(horizontal:false,vertical:true);if let p=linked{Text("\(GoalTracking.number(GoalGraph.amount(p,snapshot.goal,model.records))) / \(GoalTracking.number(GoalTracking.numeric(p.metadata["goalTarget"] ?? .integer(1)))) \(GoalGraph.planUnit(p,snapshot.goal))").brandFont(12).foregroundStyle(Brand.muted)}}}
 @ViewBuilder private var nextAction:some View{
  if let p=linked{if model.requiresGoalAmount(p) && !p.completed{Button("\(GoalGraph.planUnit(p,snapshot.goal).capitalized) kaydet"){measuring=true}.buttonStyle(QuietButton())}else{Button("Planı aç"){path.append(.plan(p.id))}.buttonStyle(QuietButton())}}
  else if GoalTracking.mode(snapshot.goal)=="legacy" || GoalTracking.mode(snapshot.goal)=="steps" && snapshot.next==nil{Button(snapshot.target==0 ? "İlk adımı ekle":"Hedefi aç"){path.append(.goal(snapshot.goal.uid))}.buttonStyle(QuietButton())}
  else{Button("Bugün’e ekle"){Task{var id:String?;let ok=await model.goalAction{id=try await $0.scheduleGoal(snapshot.goal,step:snapshot.next,title:nextTitle,quantity:snapshot.next==nil ? GoalTracking.numeric(snapshot.details["planTarget"] ?? .integer(1)):1)};if ok,let id{path.append(.plan(id))}}}.buttonStyle(QuietButton()).disabled(model.busy)}
 }
}
