import SwiftUI

struct QuickAiBar:View {
 @EnvironmentObject var model:RotamModel
 @Environment(\.scenePhase) private var scene
 @Environment(\.accessibilityReduceMotion) private var reduced
 @Binding var adding:Bool
 @StateObject private var speech=SpeechInput()
 @State private var open=false
 @State private var writing=false
 @State private var longPressed=false
 @State private var prefix=""
 @State private var startTask:Task<Void,Never>?
 @State private var levels=[Float](repeating:0,count:18)
 @State private var sending=false
 @State private var approving=false
 @State private var editing:QuickDraftEdit?
 @FocusState private var typing:Bool
 private var latest:AiMessage?{model.messages.last(where:{!$0.user})}
 var body:some View{
  VStack(alignment:.trailing,spacing:10){
   if open{
    if model.asking{HStack(spacing:12){ProgressView();Text("Taslak hazırlanıyor…").brandFont(14);Button{model.cancelAi()}label:{Image(systemName:"xmark").frame(width:44,height:44)}}.padding(16).background(Brand.surface,in:RoundedRectangle(cornerRadius:22))}
    else if let message=latest{
     ScrollView{VStack(alignment:.leading,spacing:12){
      if message.plans.isEmpty{Text(message.text).brandFont(15).fixedSize(horizontal:false,vertical:true)}
      ForEach(message.plans.filter{!$0.saved}){draft in
       if let plan=try? PortablePlan(draft.plan){Text(plan.title).brandFont(22,weight:750);Text(plan.date+" · "+plan.scheduleLabel).brandFont(14).foregroundStyle(Brand.muted);Button("Düzenle"){editing=QuickDraftEdit(message:message.id,draft:draft.id,plan:draft.plan)}.buttonStyle(QuietButton())}
      }
      if message.plans.contains(where:{!$0.saved}){HStack{Spacer();Button{Task{guard !approving else{return};approving=true;await model.approveMessage(message.id);approving=false;if model.error==nil,model.messages.first(where:{$0.id==message.id})?.plans.allSatisfy(\.saved)==true{close()}}}label:{Image(systemName:"checkmark").font(.system(size:19,weight:.semibold)).frame(width:48,height:48).foregroundStyle(Brand.actionInk).background(Brand.action,in:Circle())}.accessibilityLabel("Planı onayla").accessibilityIdentifier("quick-ai-approve").disabled(model.busy || approving)}}
      if let error=model.error{Text(error).brandFont(13).foregroundStyle(Brand.reviewNo)}
     }.padding(20)}.frame(maxHeight:320).fixedSize(horizontal:false,vertical:true).background(Brand.surface,in:RoundedRectangle(cornerRadius:24)).overlay(RoundedRectangle(cornerRadius:24).stroke(Brand.line)).shadow(color:.black.opacity(0.10),radius:14,y:5)
    }
    if let error=speech.error{Text(error).brandFont(13).foregroundStyle(Brand.muted).fixedSize(horizontal:false,vertical:true)}
    Button{expand()}label:{Image(systemName:"arrow.up.left.and.arrow.down.right").frame(width:44,height:44).background(Brand.surface,in:Circle())}.accessibilityLabel("Plan ekleme ekranını büyüt").accessibilityIdentifier("quick-ai-expand")
   }
   HStack(spacing:8){
    if open{HStack(spacing:2){
     if writing{TextField("Planını yaz…",text:Binding(get:{model.input},set:model.setInput)).brandFont(16).focused($typing).padding(.leading,16).accessibilityIdentifier("quick-ai-input").onSubmit{send()}.disabled(model.asking || model.busy)}
     else{HStack(alignment:.center,spacing:3){if speech.preparing{ProgressView()}else{ForEach(0..<18,id:\.self){i in Capsule().fill(Brand.orange).frame(width:3,height:3+25*CGFloat(levels[i]))}}}.frame(maxWidth:.infinity).frame(height:48).accessibilityLabel(speech.preparing ? "Mikrofon hazırlanıyor":"Mikrofon etkin")}
     Button{write()}label:{Image(systemName:"keyboard").frame(width:44,height:44)}.accessibilityLabel("Yazı moduna geç").accessibilityIdentifier("quick-ai-write")
     Button{send()}label:{Image(systemName:"arrow.up").fontWeight(.semibold).frame(width:44,height:44)}.accessibilityLabel("Taslağı incele").disabled(model.input.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty || model.asking || model.busy || sending)
    }.frame(minHeight:56).background(Brand.surface,in:Capsule()).overlay(Capsule().stroke(Brand.line)).shadow(color:.black.opacity(0.07),radius:10,y:3).transition(.scale(scale:0.94,anchor:.trailing).combined(with:.opacity))}
    Button{
     if longPressed{longPressed=false;return}
     if open{if speech.busy{speech.stop();writing=true;typing=true}else{close()}}else{listen()}
    }label:{Image(systemName:speech.busy ? "stop.fill":"sparkles").font(.system(size:23,weight:.medium)).frame(width:56,height:56).foregroundStyle(Brand.actionInk).background(Brand.action,in:Circle())}.accessibilityLabel(speech.busy ? "Dinlemeyi durdur":"Rotam AI ile plan ekle").accessibilityIdentifier("quick-ai-trigger")
     .simultaneousGesture(LongPressGesture(minimumDuration:0.4).onEnded{_ in longPressed=true;write()})
     .contextMenu{Button("Yaz",systemImage:"keyboard"){write()};Button("Sesli başla",systemImage:"mic"){listen()}}
   }
  }.buttonStyle(FullHitButtonStyle()).frame(maxWidth:520,alignment:.trailing)
   .animation(reduced || !model.motion ? nil:.spring(response:0.24,dampingFraction:0.92),value:open)
   .onChange(of:speech.level){_,value in levels=Array(levels.dropFirst())+[value]}
   .onChange(of:speech.busy){_,busy in if sending && !busy{sending=false;writing=true;model.send()}}
   .onChange(of:scene){_,phase in if phase != .active{startTask?.cancel();sending=false;speech.stop()}}
   .onChange(of:model.account?.uid){_,_ in close()}
   .onDisappear{startTask?.cancel();sending=false;speech.stop()}
   .sheet(item:$editing){draft in NavigationStack{PlanEditorView(record:draft.plan,day:model.selectedDay){plan in model.reviseDraft(message:draft.message,draft:draft.draft,plan:plan)}}}
 }
 private func write(){startTask?.cancel();sending=false;speech.stop();if !open{model.prepareQuickEntry()};open=true;writing=true;typing=true}
 private func listen(){startTask?.cancel();if !open{model.prepareQuickEntry()};open=true;writing=false;typing=false;startTask=Task{guard await model.awaitQuickEntry(),open,!Task.isCancelled else{return};prefix=model.input.trimmingCharacters(in:.whitespacesAndNewlines);await speech.start(continuous:true){value in model.setInput([prefix,value].filter{!$0.isEmpty}.joined(separator:" "))}}}
 private func send(){if speech.recording{sending=true;speech.finish()}else{speech.stop();writing=true;model.send()}}
 private func close(){startTask?.cancel();sending=false;speech.stop();open=false;typing=false}
 private func expand(){startTask?.cancel();sending=false;speech.stop();open=false;typing=false;model.expandingQuickEntry=true;adding=true}
}
private struct QuickDraftEdit:Identifiable{let id=UUID();let message:UUID;let draft:UUID;let plan:WireRecord}
