import SwiftUI

struct AiView:View {
 var routineMode = false
 @EnvironmentObject var model:RotamModel
 @Environment(\.dismiss) private var dismiss
 @Environment(\.accessibilityReduceMotion) private var reduced
 @StateObject private var speech=SpeechInput()
 @Environment(\.scenePhase) private var scenePhase
 @Environment(\.openURL) private var openURL
 @AppStorage("aiVoice") private var voice="Kore"
 @State private var dictationPrefix=""
 @State private var voiceSample=AiMessage(user:false,text:"Günaydın. Bugünkü planlarına birlikte bakalım.")
 @FocusState private var composing:Bool
 @State private var examples:[String]=[]
 @State private var entryPrepared=false
 @State private var manual=false
 @State private var editing:DraftEdit?
 @State private var memoryChoice:MemoryChoice?
 @StateObject private var reader=MessageReader()
 var body:some View{ScrollViewReader{proxy in
  ScrollView{LazyVStack(alignment:.leading,spacing:24){
   if model.messages.isEmpty{VStack(alignment:.leading,spacing:18){BrandMark();Text(routineMode ? "Nasıl bir rutin oluşturmak istiyorsun?" : "Aklındakini anlat.\nBirlikte planlayalım.").brandFont(30,weight:800);Text("Yaz veya söyle. Hazırlanan planları sen onayladıktan sonra kaydederim.").brandFont(17).foregroundStyle(Brand.muted);ForEach(examples,id:\.self){example in Button(example){model.setInput(example)}.buttonStyle(QuietButton())}}.padding(.vertical,16)}
   if model.account==nil{VStack(alignment:.leading,spacing:12){Text("Rotam AI için hesabını bağla").brandFont(18,weight:750);Text("Planlarını kendin oluşturmak için hesap gerekmez.").brandFont(14).foregroundStyle(Brand.muted);GoogleAccountButton()}.surfaceCard()}
   ForEach(model.messages){message in messageView(message)}
   if model.asking{HStack(spacing:12){ProgressView();Text("Planını düşünüyorum…").brandFont(15);Spacer();Button("Durdur"){model.cancelAi()}}.surfaceCard()}
   Color.clear.frame(height:1).id("bottom")
  }.padding(24).frame(maxWidth:760)}
  .onChange(of:model.messages.count){_,_ in if reduced || !model.motion{proxy.scrollTo("bottom",anchor:.bottom)}else{withAnimation(.easeOut(duration:0.14)){proxy.scrollTo("bottom",anchor:.bottom)}}}
  .onChange(of:model.asking){_,_ in proxy.scrollTo("bottom",anchor:.bottom)}
 }.background(Brand.background).navigationTitle(routineMode ? "Rutin ekle":"Plan ekle").navigationBarTitleDisplayMode(.inline)
 .toolbar{ToolbarItem(placement:.topBarLeading){Button("Kapat"){speech.stop();dismiss()}};ToolbarItem(placement:.topBarTrailing){Button("Kendin oluştur"){manual=true}}}
 .safeAreaInset(edge:.bottom){composer}
 .sheet(isPresented:$manual){NavigationStack{PlanEditorView(day:model.selectedDay,routine:routineMode){p in await model.create(p);if model.error==nil{manual=false;dismiss()}}}}
 .sheet(item:$editing){draft in NavigationStack{PlanEditorView(record:draft.plan,day:model.selectedDay){p in model.reviseDraft(message:draft.message,draft:draft.draft,plan:p)}}}
 .confirmationDialog("Bu bilgi nerede hatırlansın?",isPresented:Binding(get:{memoryChoice != nil},set:{if !$0{memoryChoice=nil}}),titleVisibility:.visible){if let c=memoryChoice{Button("Yalnız bu cihazda"){Task{await model.approveMemory(message:c.message,draft:c.draft,cloud:false)};memoryChoice=nil};Button("Hesabımda da eşitlensin"){Task{await model.approveMemory(message:c.message,draft:c.draft,cloud:true)};memoryChoice=nil}};Button("Vazgeç",role:.cancel){memoryChoice=nil}}message:{Text("Yalnız açıkça onayladığın bilgi kaydedilir. Gizlilik bölümünden değiştirebilir veya unutturabilirsin.")}
 .alert("AI sesi",isPresented:Binding(get:{reader.error != nil},set:{if !$0{reader.error=nil}})){Button("Tamam"){reader.error=nil}}message:{Text(reader.error ?? "")}
 .onChange(of:manual){_,open in if open{speech.stop();reader.stop()}}
 .onChange(of:voice){_,_ in reader.stop()}
 .onChange(of:model.account?.uid){_,_ in speech.stop();reader.clear()}
 .onChange(of:scenePhase){_,phase in if phase == .background{speech.stop();reader.stop()}}
 .onDisappear{speech.stop();reader.stop()}
 .onAppear{if !entryPrepared{entryPrepared=true;model.prepareEntry(routine:routineMode)};examples=PlanIntelligence.examples(model.plans,seed:model.nextExampleSeed(),routine:routineMode)}
 }
 @ViewBuilder private func messageView(_ message:AiMessage)->some View{
  VStack(alignment:.leading,spacing:16){
   HStack(alignment:.top){if !message.user{Diamond().padding(.top,4)};Text(message.text).brandFont(17).textSelection(.enabled).fixedSize(horizontal:false,vertical:true)}.padding(message.user ? 18:0).background(message.user ? Brand.raised:Color.clear,in:RoundedRectangle(cornerRadius:24))
   if !message.user && !message.error{Button{speech.stop();reader.toggle(message,voice:voice,gateway:model.gateway,owner:model.account?.uid)}label:{HStack(spacing:8){if reader.active==message.id && reader.preparing{ProgressView().controlSize(.small)};Label(reader.active==message.id ? (reader.preparing ? "Ses hazırlanıyor… Durdur":"Okumayı durdur"):"Sesli oku",systemImage:reader.active==message.id ? "stop.circle.fill":"speaker.wave.2")}}.accessibilityIdentifier("ai-read-\(message.id)").buttonStyle(QuietButton())}
   ForEach(message.plans){draft in if let p=try? PortablePlan(draft.plan){HStack(alignment:.top,spacing:16){Image(systemName:Brand.icon(p.category)).font(.title);VStack(alignment:.leading,spacing:7){Text(p.title).brandFont(23,weight:800);Text(p.date+" · "+(p.completed ? "Tamamlandı":p.scheduleLabel)).brandFont(15).foregroundStyle(Brand.muted);if let due=p.metadata["deadlineDate"]?.string{Text("Son gün · "+due).brandFont(14).foregroundStyle(Brand.muted)};if let note=p.metadata["note"]?.string,!note.isEmpty{Text(note).brandFont(14).foregroundStyle(Brand.muted)};if let tasks=p.metadata["subtasks"]?.string,!tasks.isEmpty{Text(tasks).brandFont(14).foregroundStyle(Brand.muted)};if draft.before != nil{Text("Mevcut planı güncelleyecek").brandFont(13).foregroundStyle(Brand.orange)}};Spacer();if draft.saved{Image(systemName:"checkmark.circle.fill").foregroundStyle(Brand.orange).accessibilityLabel("Kaydedildi")}else{Button{editing=DraftEdit(message:message.id,draft:draft.id,plan:draft.plan)}label:{Image(systemName:"slider.horizontal.3").frame(width:48,height:48)}.accessibilityLabel("\(p.title) taslağını düzenle")}}.surfaceCard()}}
   if message.plans.contains(where:{!$0.saved}){Text("Onayını bekliyor").brandFont(14).foregroundStyle(Brand.muted);Button("Onayla ve ekle"){Task{await model.approveMessage(message.id)}}.buttonStyle(PrimaryButton()).disabled(model.busy)}
   ForEach(message.memories){draft in VStack(alignment:.leading,spacing:12){Label("Hatırlamamı ister misin?",systemImage:"brain").brandFont(16,weight:750);Text(draft.text).brandFont(16);if draft.saved{Label("Onayınla kaydedildi",systemImage:"checkmark.circle").foregroundStyle(Brand.orange)}else{Button("İncele ve hatırla"){memoryChoice=MemoryChoice(message:message.id,draft:draft.id)}.buttonStyle(QuietButton())}}.surfaceCard()}
  }
 }
 private var composer:some View{VStack(alignment:.leading,spacing:10){
  if let notice=reader.notice{Text(notice).brandFont(13).foregroundStyle(Brand.muted)}
  if let error=speech.error{
   VStack(alignment:.leading,spacing:8){Label(error,systemImage:"exclamationmark.circle").brandFont(14)
    HStack{Button("Kapat"){speech.error=nil};if speech.permissionDenied{Button("Sistem Ayarları"){
     #if targetEnvironment(macCatalyst)
     if let url=URL(string:"x-apple.systempreferences:com.apple.preference.security?Privacy"){openURL(url)}
     #else
     if let url=URL(string:UIApplication.openSettingsURLString){openURL(url)}
     #endif
    }}}
   }.padding(12).background(Brand.raised,in:RoundedRectangle(cornerRadius:14))
  }
  if speech.busy{
   HStack(spacing:12){
    if speech.preparing || speech.finishing{ProgressView().controlSize(.small)}else{Image(systemName:"waveform").foregroundStyle(Brand.orange);ProgressView(value:Double(speech.level)).frame(width:60)}
    Text(speech.preparing ? "Mikrofon hazırlanıyor…":speech.finishing ? "Son sözlerin metne çevriliyor…":"Dinliyorum · \(speech.seconds) sn").brandFont(14,weight:700)
    Spacer()
    Button("Vazgeç"){speech.stop();model.setInput(dictationPrefix)}
    if speech.recording{Button("Bitir"){speech.finish()}.fontWeight(.semibold)}
   }.padding(12).background(Brand.raised,in:RoundedRectangle(cornerRadius:14))
   Text("Konuşman metne dönüşür. Düzenleyip gönderebilirsin; plan kendiliğinden kaydedilmez.").brandFont(12).foregroundStyle(Brand.muted)
  }
  HStack(alignment:.bottom,spacing:8){
   TextField("Planını yaz…",text:Binding(get:{model.input},set:{model.setInput($0)}),axis:.vertical).lineLimit(1...5).focused($composing).brandFont(17).padding(.vertical,12).accessibilityIdentifier("ai-input").disabled(speech.busy)
   Button{
    if speech.recording{speech.finish()}
    else{reader.stop();composing=false;dictationPrefix=model.input;let prefix=dictationPrefix
     Task{await speech.start(continuous:true){text in model.setInput([prefix,text].filter{!$0.isEmpty}.joined(separator:" "))}}
    }
   }label:{Image(systemName:speech.recording ? "stop.circle.fill":"mic").font(.title2).frame(width:48,height:48)}
   .disabled(speech.preparing || speech.finishing || model.asking).accessibilityIdentifier("ai-microphone").accessibilityLabel(speech.recording ? "Kaydı bitir":"Sesle yaz")
   Button{reader.stop();composing=false;model.send(routineMode:routineMode)}label:{Image(systemName:"arrow.up").font(.title2).foregroundStyle(Brand.background).frame(width:48,height:48).background(Brand.orange,in:Circle())}
   .disabled(model.account==nil || model.asking || speech.busy || model.input.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty)
   .opacity(model.account==nil || model.asking || speech.busy || model.input.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty ? 0.4:1).accessibilityLabel("Rotam AI’ya gönder")
  }.padding(.horizontal,12).padding(.vertical,6).background(Brand.surface,in:RoundedRectangle(cornerRadius:25))
 }.padding(16).background(Brand.background).rotamMotion(value:speech.busy)}
}
import AVFoundation
private struct DraftEdit:Identifiable{let id=UUID();let message:UUID;let draft:UUID;let plan:WireRecord}
private struct MemoryChoice:Identifiable{let id=UUID();let message:UUID;let draft:UUID}

private func clockNow()->String{let c=Calendar.current.dateComponents([.hour,.minute],from:Date());return String(format:"%02d:%02d",c.hour!,c.minute!)}
struct PlanEditorView:View {
 @EnvironmentObject var model:RotamModel
 @Environment(\.dismiss) private var dismiss
 let routine:Bool
 let record:WireRecord?
 let onSave:(WireRecord)async->Void
 let onSaveFuture:((WireRecord)async->Void)?
 @State private var future=false
 @State private var title:String
 @State private var date:Date
 @State private var startEnabled:Bool
 @State private var endEnabled:Bool
 @State private var start:Date
 @State private var end:Date
 @State private var finishDay:Date
 @State private var category:String
 @State private var categoryRevision=0
 @State private var categoryManual=false
 @State private var note:String
 @State private var repeatType:String
 @State private var repeatDays:String
 @State private var goalQuantity=""
 @State private var routineTimesText=""
 @State private var repeatEvery:Int
 @State private var untilEnabled:Bool
 @State private var until:Date
 @State private var subtasks:String
 @State private var showTime=false
 @State private var saving=false
 @State private var validation:String?
 init(record:WireRecord?=nil,day:String,routine:Bool=false,onSaveFuture:((WireRecord)async->Void)?=nil,onSave:@escaping(WireRecord)async->Void){
  self.routine=routine;self.record=record;self.onSave=onSave;self.onSaveFuture=onSaveFuture;let p=record.flatMap{try? PortablePlan($0)},d=(try? PlanDates.instant(day:p?.date ?? day,time:"12:00")) ?? Date()
  _goalQuantity=State(initialValue:p?.metadata["goalTarget"].map{GoalTracking.number(GoalTracking.numeric($0))} ?? "")
  _title=State(initialValue:p?.title ?? "");_date=State(initialValue:d);_startEnabled=State(initialValue:p?.start != nil);_endEnabled=State(initialValue:p?.end != nil)
  _start=State(initialValue:(try? PlanDates.instant(day:p?.date ?? day,time:p?.start ?? clockNow())) ?? d);_end=State(initialValue:(try? PlanDates.instant(day:p?.endDate ?? day,time:p?.end ?? clockNow())) ?? d);_finishDay=State(initialValue:(try? PlanDates.instant(day:p?.endDate ?? day,time:"12:00")) ?? d)
  _repeatEvery=State(initialValue:Int(p?.fields["repeatEvery"]?.integer ?? 1));_untilEnabled=State(initialValue:p?.fields["repeatUntil"]?.string != nil);_until=State(initialValue:(try? PlanDates.instant(day:p?.fields["repeatUntil"]?.string ?? day,time:"12:00")) ?? d);_subtasks=State(initialValue:p?.metadata["subtasks"]?.string ?? "")
  _category=State(initialValue:p?.category ?? "kisisel");_note=State(initialValue:p?.metadata["note"]?.string ?? "");_repeatType=State(initialValue:p?.fields["repeatType"]?.string ?? (routine ? "daily":"none"));_repeatDays=State(initialValue:p?.fields["repeatDays"]?.string ?? "")
 }
 var body:some View{ScrollView{VStack(alignment:.leading,spacing:22){VStack(alignment:.leading,spacing:10){Text("Plan adı").brandFont(14,weight:700);TextField("Ne yapmak istiyorsun?",text:$title,axis:.vertical).brandFont(23,weight:750).padding(16).background(Brand.surface,in:RoundedRectangle(cornerRadius:18)).accessibilityIdentifier("plan-title")}
   if onSaveFuture != nil{Picker("Değişiklik kapsamı",selection:$future){Text("Yalnız bu gün").tag(false);Text("Bu ve sonraki tekrarlar").tag(true)};Text("Geçmiş tamamlanmış sonuçlar ve silinmiş istisnalar korunur.").brandFont(14).foregroundStyle(Brand.muted)}
   TextField("Kategori",text:Binding(get:{PlanIntelligence.categoryLabel(category)},set:{categoryManual=true;categoryRevision+=1;category=$0})).brandFont(16).frame(minHeight:44).accessibilityIdentifier("plan-category")
   if record.flatMap({try? PortablePlan($0).metadata["goalTarget"]}) != nil{TextField("Bugünkü miktar",text:$goalQuantity).keyboardType(.decimalPad).brandFont(16).frame(minHeight:44)}
   TextField("Not ekle", text: $note, axis: .vertical).lineLimit(1...5).brandFont(16).frame(minHeight: 44)
   DisclosureGroup("Alt adımlar"){TextField("Her satıra bir adım",text:$subtasks,axis:.vertical).lineLimit(3...10).brandFont(15).padding(12).background(Brand.surface,in:RoundedRectangle(cornerRadius:12))}
   Divider()
   DatePicker("Gün",selection:$date,displayedComponents:.date).frame(minHeight:48)
   DisclosureGroup(isExpanded: $showTime) {

   VStack(spacing:16){Toggle("Başlangıç saati",isOn:$startEnabled);if startEnabled{WheelClock(value:$start)};Divider();Toggle("Bitiş / son teslim",isOn:$endEnabled);if endEnabled{WheelClock(value:$end);DatePicker("Bitiş günü",selection:$finishDay,in:Calendar.current.startOfDay(for:date)...,displayedComponents:.date)};if !startEnabled && endEnabled{Text("Bu bir son teslim saati. Başlangıç eklenmez.").brandFont(14).foregroundStyle(Brand.muted)}}.padding(.vertical, 12)
   } label: {
    Label(startEnabled ? clock(start) : endEnabled ? clock(end) : "Saat", systemImage: "clock")
     .brandFont(16, weight: 700).frame(minHeight: 44)
   }.padding(.horizontal, 12).background(Brand.lilac, in: RoundedRectangle(cornerRadius: 14))
   Text("Plan ayrıntıları").brandFont(21, weight: 800)
   if record.flatMap({try? PortablePlan($0).seriesUID}) == nil || future{Picker("Tekrar",selection:$repeatType){ForEach([("none","Tek sefer"),("daily","Her gün"),("weekdays","Hafta içi"),("weekly","Her hafta"),("custom","Seçili günler"),("monthly","Her ay"),("interval","Belirli aralıklarla")].filter{!routine || $0.0 != "none"},id:\.0){Text($0.1).tag($0.0)}}.frame(minHeight:48)
    if repeatType=="custom"{HStack(spacing:4){ForEach(Array(["Pzt","Sal","Çar","Per","Cum","Cmt","Paz"].enumerated()),id:\.offset){index,label in
     let key=String(index+1),chosen=repeatDays.split(separator:",").map(String.init).contains(key)
     Button{var values=Set(repeatDays.split(separator:",").compactMap{Int($0)});if chosen{values.remove(index+1)}else{values.insert(index+1)};repeatDays=values.sorted().map(String.init).joined(separator:",")}label:{Text(label).brandFont(12,weight:750).frame(maxWidth:.infinity,minHeight:44).foregroundStyle(chosen ? Brand.background:Brand.ink).background(chosen ? Brand.orange:Brand.surface,in:RoundedRectangle(cornerRadius:10))}.buttonStyle(FullHitButtonStyle()).accessibilityAddTraits(chosen ? [.isSelected]:[])
    }}}
    if repeatType=="interval"{Stepper("Her \(repeatEvery) günde bir",value:$repeatEvery,in:1...365)}
    if repeatType != "none"{TextField("Gün içindeki saatler · 09:00, 13:00, 17:00, 21:00",text:$routineTimesText);Toggle("Bitiş günü belirle",isOn:$untilEnabled);if untilEnabled{DatePicker("Son tekrar",selection:$until,in:Calendar.current.startOfDay(for:date)...,displayedComponents:.date)}}
   }

   if let validation{Label(validation,systemImage:"exclamationmark.circle").brandFont(15).foregroundStyle(Brand.orange)}
   Button{save()}label:{HStack{Text("Kaydet");if saving{ProgressView()}}}.buttonStyle(PrimaryButton()).disabled(saving||title.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty).accessibilityIdentifier("save-plan")
  }.padding(24).frame(maxWidth:760)}.background(Brand.background).foregroundStyle(Brand.ink).navigationTitle(routine ? "Yeni rutin" : record==nil ? "Plan ekle":"Planı düzenle").navigationBarTitleDisplayMode(.inline).toolbar{ToolbarItem(placement:.cancellationAction){Button("Vazgeç"){dismiss()}}}.onChange(of:date){_,d in if finishDay<d{finishDay=d};if until<d{until=d}}
 .onAppear{routineTimesText=record.flatMap{try? PortablePlan($0)}.map{RoutineSlots.times($0).joined(separator:", ")} ?? ""}
 .rotamMotion(value:showTime).rotamMotion(value:startEnabled).rotamMotion(value:endEnabled).rotamMotion(value:repeatType).rotamMotion(value:untilEnabled)
 .task(id:title){if title != (record.flatMap{try? PortablePlan($0).title} ?? ""){await inferCategory(title)}}
 }
 private func inferCategory(_ value:String)async{
  guard !categoryManual else{return}
  let revision=categoryRevision
  category=PlanIntelligence.quickCategory(value,history:model.plans)
  guard model.sharePlans,let owner=model.account?.uid,value.trimmingCharacters(in:.whitespacesAndNewlines).count>=3 else{return}
  do{
   try await Task.sleep(for:.milliseconds(250))
   let label=try await model.gateway.classify(value,owner:owner)
   try Task.checkCancellation()
   if title==value,categoryRevision==revision,!categoryManual,model.account?.uid==owner,model.sharePlans{category=label}
  }catch{}
 }
 private func clock(_ d:Date)->String{let c=Calendar.current.dateComponents([.hour,.minute],from:d);return String(format:"%02d:%02d",c.hour!,c.minute!)}
 private func save(){do{
  guard PlanIntelligence.validCategory(category) != nil || category==record.flatMap({try? PortablePlan($0).category}) else{throw RotamDataError.invalid("Kategori tek bir Türkçe kelime olmalı.")}
  let day=PlanDates.key(date),last=PlanDates.key(finishDay),base=try record ?? PortablePlan.make(title:title.trimmingCharacters(in:.whitespacesAndNewlines),date:day)
  var changes:[String:JSONValue]=["title":.string(title.trimmingCharacters(in:.whitespacesAndNewlines)),"date":.string(day),"startTime":startEnabled ? .string(clock(start)):.null,"endTime":endEnabled ? .string(clock(end)):.null,"endDate":endEnabled&&last != day ? .string(last):.null,"category":.string(category)]
  var metadata=try PortablePlan(base).metadata
  if metadata["goalTarget"] != nil{guard let n=Double(goalQuantity.replacingOccurrences(of:",",with:".")),n.isFinite,n>0,n<=1e12 else{throw RotamDataError.invalid("Bugünkü miktar sıfırdan büyük olmalı.")};metadata["goalTarget"] = .number(n)}
  metadata["note"] = .string(note);metadata["subtasks"] = .string(subtasks);changes["extraData"] = .string(try JSONValue.object(metadata).canonical())
  if try PortablePlan(base).seriesUID==nil || future{changes["repeatType"] = .string(repeatType);changes["repeatDays"] = .string(repeatDays);changes["repeatEvery"] = .integer(Int64(repeatEvery));changes["repeatUntil"] = untilEnabled && repeatType != "none" ? .string(PlanDates.key(until)):.null}
  let slotTimes=routineTimesText.split(separator:",").map{$0.trimmingCharacters(in:.whitespaces)};for time in slotTimes{_ = try PlanDates.time(time)};guard slotTimes.count<=12 else{throw RotamDataError.invalid("En fazla 12 saat ekleyebilirsin.")};metadata["routineTimes"] = .array(slotTimes.map(JSONValue.string));changes["extraData"] = .string(try JSONValue.object(metadata).canonical())
  if repeatType=="custom" && repeatDays.isEmpty{throw RotamDataError.invalid("Rutin için en az bir gün seç.")}
  if subtasks.split(separator:"\n").count>30{throw RotamDataError.invalid("En fazla 30 alt adım ekleyebilirsin.")}
  let plan=try base.changing(changes);var graph=model.records.filter{$0.key != plan.key};graph.append(plan);try CoreValidator.validate(graph)
  validation=nil;saving=true;model.error=nil
  Task{if future,let onSaveFuture{await onSaveFuture(plan)}else{await onSave(plan)};saving=false;if model.error==nil{dismiss()}}
 }catch{validation=error.localizedDescription}}
}
