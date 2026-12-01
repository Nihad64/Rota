import SwiftUI
struct RoutineSlotControls:View {
 @EnvironmentObject var model:RotamModel
 let plan:PortablePlan
 var body:some View{
  let times=RoutineSlots.times(plan)
  if !times.isEmpty{LazyVGrid(columns:[GridItem(.adaptive(minimum:110),spacing:8)],alignment:.leading,spacing:8){ForEach(times,id:\.self){time in
   Button{Task{_ = await model.goalAction{try await $0.routineSlot(plan.record,time:time,done:!RoutineSlots.checked(plan,time))}}}label:{Label(time,systemImage:RoutineSlots.checked(plan,time) ? "checkmark.circle.fill":"circle").brandFont(16,weight:700).frame(maxWidth:.infinity,minHeight:48).background(RoutineSlots.checked(plan,time) ? Brand.peach:Brand.surface,in:RoundedRectangle(cornerRadius:12))}.buttonStyle(FullHitButtonStyle()).accessibilityLabel("\(plan.title) · \(time)").accessibilityValue(RoutineSlots.checked(plan,time) ? "Tamamlandı":"Bekliyor").disabled(model.busy)
  }}}
 }
}
