import SwiftUI

/// Freeze the displayed record while saving; never animate a replacement using the old drag.
struct PendingReviewView:View {
 @EnvironmentObject private var model:RotamModel
 @Environment(\.dismiss) private var dismiss
 @Environment(\.accessibilityReduceMotion) private var reduced
 @State private var displayed:PortablePlan?
 @State private var displayedCount=0
 @State private var busy=false
 @State private var drag=CGSize.zero
 @State private var direction:ReviewGesture.Direction?
 @State private var deletingPlan:PortablePlan?
 @State private var opacity=1.0
 @State private var operation:Task<Void,Never>?
 @State private var settling:Task<Void,Never>?
 @State private var gestureOrigin=CGSize.zero
 @State private var gestureActive=false
 @GestureState private var fingerDown=false
 @State private var goalAmount:PortablePlan?
 @State private var partial:PortablePlan?
 @State private var postponed:PortablePlan?
 private var motion:Bool{!reduced && model.motion}
 private var deleting:Bool{direction == .down}
 private var tint:Color{deleting ? Brand.reviewDelete:direction == .right ? Brand.reviewYes:Brand.reviewNo}
 private var travel:Double{Double(max(abs(drag.width),drag.height))/92}
 var body:some View {
  VStack(spacing:0){
   HStack{
    VStack(alignment:.leading,spacing:5){
     Text("Gününe bir göz atalım").brandFont(23,weight:800).accessibilityIdentifier("pending-review")
     Text("Yanıtını bekleyen \(displayedCount) plan").brandFont(14).foregroundStyle(Brand.muted)
    }
    Spacer()
    if busy{ProgressView().accessibilityLabel("Kaydediliyor")}
    Button{dismiss()}label:{Image(systemName:"xmark").frame(width:44,height:44).background(Brand.raised,in:Circle())}
     .accessibilityLabel("Daha sonra").accessibilityIdentifier("review-close").disabled(busy)
   }.padding(24)
   ScrollView{
    if let plan=displayed{
     VStack(spacing:22){
      ZStack{
        if displayedCount>2{RoundedRectangle(cornerRadius:26).fill(Brand.lilac).rotationEffect(.degrees(motion ? 3:0)).padding(.horizontal,9).offset(y:10)}
        if displayedCount>1{RoundedRectangle(cornerRadius:26).fill(Brand.peach).rotationEffect(.degrees(motion ? -2:0)).padding(.horizontal,4).offset(y:5)}
        card(plan).offset(drag).opacity(opacity)
         .rotationEffect(.degrees(motion ? max(-4,min(4,Double(drag.width)/32)):0))
         .gesture(DragGesture(minimumDistance:16).updating($fingerDown){_,state,_ in state=true}.onChanged{value in
          guard !busy,!model.busy else{return}
          if !gestureActive{settling?.cancel();gestureActive=true;gestureOrigin=drag;if abs(drag.width)+abs(drag.height)<2{direction=nil}}
          let x=Double(value.translation.width+gestureOrigin.width),y=Double(value.translation.height+gestureOrigin.height)
          if direction==nil{direction=ReviewGesture.direction(x:x,y:y)}
          let t=ReviewGesture.travel(direction,x:x,y:y)
          drag=direction == .down ? CGSize(width:0,height:t):CGSize(width:direction == .left ? -t:direction == .right ? t:0,height:0)
         }.onEnded{value in
          guard !busy else{return};gestureActive=false
          if ReviewGesture.commits(direction,x:Double(value.translation.width+gestureOrigin.width),y:Double(value.translation.height+gestureOrigin.height)){respond(plan,direction == .down ? nil:direction == .right ? "COMPLETED":"NOT_DONE")}
          else{resetDrag()}

         })
      }.padding(.bottom,10)
      ViewThatFits(in:.horizontal){HStack(spacing:12){no(plan);yes(plan)};VStack(spacing:10){no(plan);yes(plan)}}
      HStack(spacing:12){
       Button{partial=plan}label:{Label("Kısmen yaptım",systemImage:"circle.lefthalf.filled").frame(maxWidth:.infinity)}.accessibilityIdentifier("review-partial")
       Button{postponed=plan}label:{Label("Ertele",systemImage:"calendar.badge.clock").frame(maxWidth:.infinity)}.accessibilityIdentifier("review-postpone")
      }.brandFont(14,weight:650)
     }.disabled(busy || model.busy).padding(.horizontal,24).padding(.top,12).padding(.bottom,24)
    }
   }
   if let toast=model.toast{TimedNoticeView(text:toast,noticeID:model.toastID).id(model.toastID).padding(.horizontal,24).padding(.bottom,12)}
  }.frame(maxWidth:560).frame(minHeight:460).background(Brand.background).foregroundStyle(Brand.ink)
   .presentationDetents([.large]).presentationDragIndicator(.visible).presentationBackground(Brand.background)
   .interactiveDismissDisabled(busy)
   .onAppear{refreshCard()}
   .onChange(of:model.pending.map(\.record)){_,_ in refreshCard()}
   .onDisappear{operation?.cancel();settling?.cancel()}
   .onChange(of:fingerDown){_,down in if !down && gestureActive && !busy{resetDrag()}}
   .confirmationDialog("Plan silinsin mi?",isPresented:Binding(get:{deletingPlan != nil},set:{if !$0{deletingPlan=nil;resetDrag()}}),titleVisibility:.visible){if let p=deletingPlan{Button("Sil",role:.destructive){deletingPlan=nil;respond(p,nil,confirmed:true)}};Button("Vazgeç",role:.cancel){deletingPlan=nil;resetDrag()}}message:{Text(deletingPlan?.title ?? "")}
   .sheet(item:$goalAmount,onDismiss:refreshCard){plan in if let goal=model.records.first(where:{$0.kind == .goal && $0.uid==plan.fields["goalUid"]?.string}){GoalLogEditor(goal:goal,plan:plan,log:nil).environmentObject(model)}}
   .sheet(item:$partial,onDismiss:refreshCard){plan in if model.requiresGoalAmount(plan),let goal=model.records.first(where:{$0.kind == .goal && $0.uid==plan.fields["goalUid"]?.string}){GoalLogEditor(goal:goal,plan:plan,log:nil).environmentObject(model)}else{NavigationStack{PartialView(plan:plan)}.environmentObject(model)}}
   .popover(item:$postponed){plan in PostponeView(plan:plan).frame(width:420).environmentObject(model).onDisappear{refreshCard()}}
 }
 private func no(_ p:PortablePlan)->some View{Button{respond(p,"NOT_DONE")}label:{Label("Yapmadım",systemImage:"minus.circle").fixedSize(horizontal:true,vertical:false).frame(maxWidth:.infinity)}.buttonStyle(QuietButton()).accessibilityIdentifier("review-not-done")}
 private func yes(_ p:PortablePlan)->some View{Button{respond(p,"COMPLETED")}label:{Label("Yaptım",systemImage:"checkmark.circle").fixedSize(horizontal:true,vertical:false).frame(maxWidth:.infinity)}.buttonStyle(PrimaryButton()).accessibilityIdentifier("review-done").keyboardShortcut(.defaultAction)}
 private func card(_ plan:PortablePlan)->some View {
  VStack(alignment:.leading,spacing:22){
   HStack{
    Label(PlanIntelligence.categoryLabel(plan.category),systemImage:Brand.icon(plan.category)).brandFont(14,weight:700).foregroundStyle(Brand.orange)
    Spacer()
    Menu{Button(role:.destructive){respond(plan,nil)}label:{Label("Planı sil",systemImage:"trash")}}label:{Image(systemName:"ellipsis").frame(width:44,height:44)}.accessibilityLabel("Kart seçenekleri")
   }
   Text(plan.title).brandFont(30,weight:800).fixedSize(horizontal:false,vertical:true).accessibilityIdentifier("review-title")
   Text(dateLabel(plan.date)+" · "+plan.scheduleLabel).brandFont(15).foregroundStyle(Brand.muted)
   Label(travel>0 ? (deleting ? "Sil":direction == .right ? "Yaptım":"Yapmadım"):"Nasıl geçti?",systemImage:travel>0 ? (deleting ? "trash":direction == .right ? "checkmark.circle":"xmark.circle"):"hand.draw").foregroundStyle(travel>0 ? tint:Brand.ink).brandFont(18,weight:650).padding(.top,12)
  }.padding(24).frame(maxWidth:.infinity,minHeight:245,alignment:.leading)
   .background(Brand.surface,in:RoundedRectangle(cornerRadius:26))
   .background(tint.opacity(min(1,travel)*0.15),in:RoundedRectangle(cornerRadius:26))
   .overlay(RoundedRectangle(cornerRadius:26).fill(tint.opacity(min(1,travel)*0.12)).allowsHitTesting(false))
   .overlay(RoundedRectangle(cornerRadius:26).strokeBorder(Brand.line.opacity(0.5)))
   .shadow(color:.black.opacity(0.06),radius:12,y:5)
 }
 private func resetDrag(){
  settling?.cancel();gestureActive=false;opacity=1
  guard motion else{drag = .zero;direction=nil;return}
  let origin=drag
  settling=Task{@MainActor in
   for frame in 1...24{guard !Task.isCancelled else{return};let t=Double(frame)/24,remaining=pow(1-t,3);drag=CGSize(width:origin.width*remaining,height:origin.height*remaining);do{try await Task.sleep(for:.milliseconds(8))}catch{return}}
   drag = .zero;direction=nil
  }
 }
 private func refreshCard(){
  guard !busy,partial==nil,postponed==nil,goalAmount==nil,deletingPlan==nil else{return}
  displayedCount=model.pending.count
  if let id=displayed?.id,let latest=model.pending.first(where:{$0.id==id}){displayed=latest;return}
  displayed=model.pending.first;drag = .zero;direction=nil;opacity=1
  if displayed==nil{dismiss()}
 }
 private func respond(_ plan:PortablePlan,_ outcome:String?,distance:CGFloat=120,confirmed:Bool=false){
  guard !busy,!model.busy else{return}
  if outcome==nil && !confirmed{deletingPlan=plan;resetDrag();return}
  if outcome=="COMPLETED",model.requiresGoalAmount(plan){resetDrag();goalAmount=plan;return}
  busy=true
  operation=Task{@MainActor in
   defer{busy=false;if model.error != nil{refreshCard()}}
   model.error=nil
   if let outcome{await model.outcome(plan,outcome)}else{await model.delete(plan)}
   // Failed/stale writes leave this card in place and show the model's error.
   guard model.error==nil,!model.pending.contains(where:{$0.id==plan.id}),!Task.isCancelled else{resetDrag();return}
   withAnimation(motion ? .easeOut(duration:0.14):nil){
    drag=outcome==nil ? CGSize(width:0,height:160):CGSize(width:outcome=="COMPLETED" ? distance+50 : -distance-50,height:0)
    opacity=0
   }
   if motion{do{try await Task.sleep(for:.milliseconds(140))}catch{return}}
   var transaction=Transaction(animation:nil);transaction.disablesAnimations=true
   withTransaction(transaction){displayed=model.pending.first;displayedCount=model.pending.count;drag = .zero;direction=nil;opacity=0}
   guard displayed != nil else{dismiss();return}
   // Let the new identity lay out before fading in, so it cannot inherit the departing offset.
   if motion{do{try await Task.sleep(for:.milliseconds(16))}catch{return}}
   withAnimation(motion ? .easeOut(duration:0.12):nil){opacity=1}
  }
 }
 private func dateLabel(_ key:String)->String{
  guard let date=try? PlanDates.instant(day:key,time:"12:00")else{return key}
  return date.formatted(.dateTime.locale(Locale(identifier:"tr_TR")).day().month(.wide))
 }
}
