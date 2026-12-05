import SwiftUI

struct PlanDetailView:View {
 @EnvironmentObject var model:RotamModel
 let uid:String
 @Binding var path:[Route]
 @State private var editing=false
 @State private var postpone=false
 @State private var partial=false
 @State private var deletion=false
 @State private var ai=false
 var plan:PortablePlan?{model.plans.first{$0.id==uid}}
 var body:some View{Group{if let p=plan{ScrollView{VStack(alignment:.leading,spacing:24){Image(systemName:Brand.icon(p.category)).font(.largeTitle).foregroundStyle(Brand.orange);Text(p.title).brandFont(38,weight:800);Text(p.date+" · "+p.scheduleLabel).brandFont(18).foregroundStyle(Brand.muted)
   if p.seriesUID != nil{Label("Rutin · değişiklikler yalnız bu örneğe uygulanır",systemImage:"repeat").brandFont(14).foregroundStyle(Brand.muted)}
   if p.completed{Label("Tamamlandı",systemImage:"checkmark.circle.fill").foregroundStyle(Brand.orange)}else if p.skipped{Label("Yapılmadı",systemImage:"minus.circle").foregroundStyle(Brand.muted)}else if p.outcome=="PARTIAL"{Label("Kısmen tamamlandı",systemImage:"circle.lefthalf.filled").foregroundStyle(Brand.orange)}
   Button{editing=true}label:{HStack{Label("Gün ve saat",systemImage:"calendar");Spacer();Text("Düzenle");Image(systemName:"chevron.right")}.brandFont(17).surfaceCard()}.buttonStyle(FullHitButtonStyle())
   if let due=p.metadata["deadlineDate"]?.string{Text("Son gün · "+due).brandFont(16).foregroundStyle(Brand.muted)}
   if let note=p.metadata["note"]?.string,!note.isEmpty{Text(note).brandFont(17).textSelection(.enabled).surfaceCard()}
   let tasks=(p.metadata["subtasks"]?.string ?? "").split(separator:"\n").map(String.init),checked=Set((p.metadata["checkedSubtasks"]?.string ?? "").split(separator:"\n").map(String.init))
   if !tasks.isEmpty{SectionTitle(title:"Yapılacaklar");ForEach(tasks,id:\.self){task in Button{Task{await model.toggleSubtask(p,task:task,done:!checked.contains(task))}}label:{HStack(spacing:12){Image(systemName:checked.contains(task) ? "checkmark.square.fill":"square").foregroundStyle(checked.contains(task) ? Brand.orange:Brand.muted);Text(task).brandFont(17);Spacer()}.frame(minHeight:48)}.buttonStyle(FullHitButtonStyle()).accessibilityValue(checked.contains(task) ? "Tamamlandı":"Bekliyor")}}
   if p.focusSeconds>0{Label("Ölçülen odak · \(p.focusSeconds/60) dk",systemImage:"timer").brandFont(16).foregroundStyle(Brand.muted)}
   GoalPlanPanel(plan:p)
   RoutineSlotControls(plan:p)
   Button{path.append(.focus(p.id))}label:{Label("Odaklan",systemImage:"timer")}.buttonStyle(QuietButton())
   Button{model.setInput("Bu planı düzenlemek istiyorum: "+p.title);model.expandingQuickEntry=true;ai=true}label:{Label("Rotam AI ile düzenle",systemImage:"sparkles")}.buttonStyle(QuietButton())
   if !model.requiresGoalAmount(p) || p.completed {Button(p.completed ? "Tamamlanmayı geri al":"Tamamladım"){Task{await model.outcome(p,p.completed ? "UNKNOWN":"COMPLETED")}}.buttonStyle(PrimaryButton()).disabled(model.busy)}
   ViewThatFits{HStack{secondary(p)};VStack{secondary(p)}}
   if let history=p.metadata["outcomeHistory"]?.items,!history.isEmpty{PlanHistoryView(items:history)}
  }.padding(24).frame(maxWidth:760)}}else{ContentUnavailableView("Plan bulunamadı",systemImage:"calendar.badge.exclamationmark",description:Text("Silinmiş veya başka bir cihazda değiştirilmiş olabilir."))}}.background(Brand.background).foregroundStyle(Brand.ink).navigationTitle("Plan detayı").navigationBarTitleDisplayMode(.inline)
 .toolbar{ToolbarItem(placement:.topBarTrailing){Button(role:.destructive){deletion=true}label:{Image(systemName:"trash").frame(width:44,height:44)}.accessibilityLabel("Planı sil")}}
 .sheet(isPresented:$editing){if let p=plan{editor(p)}}
 .popover(isPresented:$postpone){if let p=plan{PostponeView(plan:p).frame(width:420)}}
 .sheet(isPresented:$partial){if let p=plan{NavigationStack{PartialView(plan:p)}}}
 .sheet(isPresented:$ai){NavigationStack{AiView()}}
 .confirmationDialog("Bu plan silinsin mi?",isPresented:$deletion,titleVisibility:.visible){Button("Sil",role:.destructive){if let p=plan{Task{await model.delete(p)}}};Button("Vazgeç",role:.cancel){}}message:{Text("Rutinse yalnız bu günkü örnek silinir. İşlemi geri alabilirsin.")}
 }
 @ViewBuilder private func editor(_ p:PortablePlan)->some View{
  if p.seriesUID != nil{NavigationStack{PlanEditorView(record:p.record,day:p.date,onSaveFuture:{next in await model.edit(next,before:p.record,future:true)}){next in await model.edit(next,before:p.record)}}}
  else{NavigationStack{PlanEditorView(record:p.record,day:p.date){next in await model.edit(next,before:p.record)}}}
 }
 @ViewBuilder private func secondary(_ p:PortablePlan)->some View{if !model.requiresGoalAmount(p){Button("Kısmen yaptım"){partial=true}.buttonStyle(QuietButton())};Button("Ertele"){postpone=true}.buttonStyle(QuietButton());Button(p.skipped ? "Yanıtı geri al":"Yapmadım"){Task{await model.outcome(p,p.skipped ? "UNKNOWN":"NOT_DONE")}}.buttonStyle(QuietButton())}

}
struct PartialView:View {
 @EnvironmentObject var model:RotamModel
 @Environment(\.dismiss) private var dismiss
 let plan:PortablePlan
 @State private var amount=""
 @State private var target=""
 var body:some View{Form{Section{Text(plan.title);TextField("Yaptığın miktar",text:$amount).keyboardType(.decimalPad);TextField("Toplam hedef",text:$target).keyboardType(.decimalPad)}footer:{Text("Örneğin 10 sayfanın 4 sayfası. Ölçülen odak süresi bu miktardan hesaplanmaz.")};Button("Kısmi ilerlemeyi kaydet"){guard let a=Double(amount.replacingOccurrences(of:",",with:".")),let t=Double(target.replacingOccurrences(of:",",with:"."))else{model.error="Miktarları sayı olarak yaz.";return};Task{model.error=nil;await model.outcome(plan,"PARTIAL",amount:a,target:t);if model.error==nil{dismiss()}}}}.navigationTitle("Kısmi ilerleme").toolbar{ToolbarItem(placement:.cancellationAction){Button("Vazgeç"){dismiss()}}}}
}
struct WheelClock:View{
 @Binding var value:Date
 private var hour:Binding<Int>{Binding(get:{Calendar.current.component(.hour,from:value)},set:{v in value=Calendar.current.date(bySettingHour:v,minute:Calendar.current.component(.minute,from:value),second:0,of:value) ?? value})}
 private var minute:Binding<Int>{Binding(get:{Calendar.current.component(.minute,from:value)},set:{v in value=Calendar.current.date(bySettingHour:Calendar.current.component(.hour,from:value),minute:v,second:0,of:value) ?? value})}
 var body:some View{HStack(spacing:8){Picker("Saat",selection:hour){ForEach(0..<24,id:\.self){Text(String(format:"%02d",$0)).tag($0)}};Text(":").brandFont(24,weight:750).foregroundStyle(Brand.orange);Picker("Dakika",selection:minute){ForEach(0..<60,id:\.self){Text(String(format:"%02d",$0)).tag($0)}}}.pickerStyle(.wheel).frame(height:200).padding(.horizontal,20).background(Brand.surface,in:RoundedRectangle(cornerRadius:22))}
}
struct PostponeView:View{
 @EnvironmentObject var model:RotamModel
 @Environment(\.dismiss) private var dismiss
 let plan:PortablePlan
 @State private var date=Date()
 @State private var time=Date()
 @State private var calendar=false
 @State private var withTime:Bool?
 private var timed:Bool{withTime ?? (plan.start != nil || plan.end != nil)}
 var body:some View{VStack(alignment:.leading,spacing:18){
  HStack{Text("Ne zamana?").brandFont(25,weight:800);Spacer();Button{dismiss()}label:{Image(systemName:"xmark").frame(width:44,height:44).background(Brand.raised,in:Circle())}.accessibilityLabel("Vazgeç")}
  Text(plan.title).brandFont(16).foregroundStyle(Brand.muted).lineLimit(2)
  HStack{Spacer();Button{calendar.toggle()}label:{Label(date.formatted(.dateTime.day().month(.wide).weekday(.wide).locale(Locale(identifier:"tr_TR"))),systemImage:"calendar").padding(12).background(Brand.peach,in:Capsule())};Spacer()}
  if calendar{DatePicker("Gün",selection:$date,displayedComponents:.date).datePickerStyle(.graphical)}
  Toggle("Saat belirle",isOn:Binding(get:{timed},set:{withTime=$0})).brandFont(16,weight:700).tint(Brand.orange)
  if timed{WheelClock(value:$time)}else{Text("Gün içinde, saatsiz. Sabah, öğlen ve akşam özetlerinde hatırlatılır.").brandFont(14).foregroundStyle(Brand.muted)}
  if let error=model.error{Text(error).brandFont(14).foregroundStyle(Brand.reviewNo)}
  Button{let c=Calendar.current.dateComponents([.hour,.minute],from:time),clock=String(format:"%02d:%02d",c.hour!,c.minute!);Task{model.error=nil;await model.postpone(plan,date:PlanDates.key(date),time:timed ? clock:nil,future:false);if model.error==nil{dismiss()}}}label:{Text(model.busy ? "Kaydediliyor…":"Ertele").frame(maxWidth:.infinity)}.buttonStyle(PrimaryButton()).disabled(model.busy)
 }.padding(24).background(Brand.background).buttonStyle(FullHitButtonStyle()).presentationDetents([.height(calendar ? 730:460)]).presentationDragIndicator(.visible).frame(idealWidth:420).toolbar(.hidden,for:.navigationBar)}
}


private struct PlanHistoryView:View {
 let items:[JSONValue]
 private var lines:[String]{items.map{item in
  let d:[String:JSONValue]=item.fields ?? [:]
  let date:String=d["date"]?.string ?? ""
  let at:String=d["at"]?.string ?? ""
  let status:String=d["status"]?.string ?? ""
  let labels:[String:String]=["COMPLETED":"Tamamlandı","PARTIAL":"Kısmen yapıldı","UNKNOWN":"Yanıt geri alındı","NOT_DONE":"Yapılmadı","POSTPONED":"Ertelendi"]
  return [at,labels[status] ?? status,date].filter{!$0.isEmpty}.joined(separator:" · ")
 }}
 var body:some View{DisclosureGroup("Geçmiş hareketler"){ForEach(lines.indices,id:\.self){index in Text(lines[index]).brandFont(13).foregroundStyle(Brand.muted).frame(maxWidth:.infinity,alignment:.leading).padding(.vertical,8)}}}
}
