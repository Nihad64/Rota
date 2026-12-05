import SwiftUI
import Charts
import Combine

struct HomeView:View {
 @EnvironmentObject var model:RotamModel
 @Binding var path:[Route]
 @Binding var adding:Bool
 @State private var clock=Date()
 @State private var deckIndex=0
 @State private var tomorrowExpanded=false
 @State private var recommendation:DayRecommendation?
 @State private var recommendationFailed=false
 @State private var retry=0
 private var recommendationDataKey:String{
  let planKeys=model.today.map{p in [p.id,p.title,p.category,p.date,p.start ?? "",p.end ?? "",p.endDate,p.outcome].joined(separator:"|")}
  let memoryKeys=model.useMemory ? model.memory.map{ $0.uid+"|"+$0.body }:[]
  return ([model.account?.uid ?? "",String(model.sharePlans),String(model.useMemory),TimeZone.current.identifier,String(Int(clock.timeIntervalSince1970)/1800)]+planKeys+memoryKeys).joined(separator:";")
 }
 private var recommendationKey:String{recommendationDataKey+"|retry:\(retry)"}
 private var orderedToday:[PortablePlan]{PlanIntelligence.ordered(model.today,order:recommendation?.order ?? [])}
 private var current:PortablePlan? {
  let available=orderedToday.filter{!$0.completed && !$0.skipped && !$0.awaiting(now:clock)}
  let soon=clock.addingTimeInterval(15*60)
  return available.first{p in guard let start=p.start,let at=try? PlanDates.instant(day:p.date,time:start) else{return false};return at<=soon} ?? available.first{$0.start==nil && $0.end==nil} ?? available.first
 }
 private var tomorrow:[PortablePlan] {
  let key=PlanDates.key(Calendar.current.date(byAdding:.day,value:1,to:Date())!)
  return model.plans.filter{$0.date==key && !($0.seriesUID != nil && ($0.metadata["goalDaily"]?.boolean==true || $0.metadata["goalTracking"]?.boolean==true))}
 }
 var body:some View {
  GeometryReader { geometry in
   ScrollView {
    VStack(alignment:.leading,spacing:28) {
     HStack(alignment:.top) {
      VStack(alignment:.leading,spacing:6) {
       #if !targetEnvironment(macCatalyst)
       BrandMark().padding(.bottom,20)
       #endif
       Text("Bugün").brandFont(42,weight:800).accessibilityAddTraits(.isHeader)
       Text(Date().formatted(.dateTime.day().month(.wide).weekday(.wide).locale(Locale(identifier:"tr_TR"))))
        .brandFont(15).foregroundStyle(Brand.muted)
      }
      Spacer()
      Button{adding=true}label:{Label("Plan Ekle",systemImage:"plus").brandFont(14,weight:750).padding(.horizontal,14).padding(.vertical,11).background(Brand.action.opacity(0.18),in:Capsule()).foregroundStyle(Brand.orange)}.buttonStyle(FullHitButtonStyle())
      Button{path.append(.search)}label:{Image(systemName:"magnifyingglass").font(.system(size:20)).frame(width:44,height:44)}
       .buttonStyle(FullHitButtonStyle()).accessibilityLabel("Planlarında ara")
     }
     FeaturedGoalView(path:$path)
     if geometry.size.width>820 {
      HStack(alignment:.top,spacing:32) {
       agenda.frame(maxWidth:.infinity)
       tomorrowSection.frame(width:280)
      }
     }else{agenda;tomorrowSection}
    }.padding(32).frame(maxWidth:1120).frame(maxWidth:.infinity)
   }
  }.safeAreaInset(edge:.bottom,alignment:.trailing){QuickAiBar(adding:$adding).padding(.horizontal,24).padding(.bottom,12)}.background(Brand.background).foregroundStyle(Brand.ink).toolbar(.hidden,for:.navigationBar)
 .task(id:recommendationKey){await recommend()}
 .onReceive(Timer.publish(every:60,on:.main,in:.common).autoconnect()){clock=$0}
 .rotamMotion(value:tomorrowExpanded)
 .rotamMotion(value:deckIndex)
 }
 private func recommend()async{
  recommendation=nil;recommendationFailed=false
  guard model.sharePlans,let owner=model.account?.uid,model.today.contains(where:{$0.start==nil && $0.end==nil && !$0.completed && !$0.skipped}) else{return}
  let plans=model.today.filter{!$0.completed && !$0.skipped},key=recommendationKey,dataKey=recommendationDataKey
  if let cached=model.dayRecommendationCache,cached.key==dataKey{recommendation=cached.value;return}
  do{
   try await Task.sleep(for:.milliseconds(650))
   let raw=try await model.gateway.ask(messages:["Gün akışı önerisi istiyorum. Yalnız saatsiz işlerimin sırasını order alanında öner. Saatli işler sabit. reply içinde hangi işle neden başlayabileceğimi ve ne zaman ara vermeyi düşünebileceğimi kısaca anlat. Süre bilinmiyorsa kesin saat veya süre verme, boşluk yeterli de deme. plans ve remember boş olsun."],plans:plans,memories:model.useMemory ? model.memory:[],owner:owner,day:PlanDates.key(Date()))
   try Task.checkCancellation()
   guard key==recommendationKey,model.account?.uid==owner,model.sharePlans else{return}
   let value=try DayRecommendation.parse(raw,plans:plans)
   model.dayRecommendationCache=(dataKey,value);recommendation=value
  }catch is CancellationError{}catch{if !Task.isCancelled && key==recommendationKey{recommendationFailed=true}}
 }

 private var agenda:some View {
  VStack(alignment:.leading,spacing:16) {
   let rows=orderedToday.filter{!$0.awaiting() && $0.seriesUID==nil}
   let routines=orderedToday.filter{$0.seriesUID != nil && !$0.awaiting() && ($0.metadata["goalDaily"]?.boolean != true && $0.metadata["goalTracking"]?.boolean != true)}
   if rows.isEmpty && routines.isEmpty && model.pending.isEmpty {
    VStack(alignment:.leading,spacing:12){Text("Bugün sakin bir gün").brandFont(20,weight:800);Text("Bir şey eklemek istersen buradayım.").brandFont(15).foregroundStyle(Brand.muted)}.surfaceCard().reveal()
   }
   if !model.pending.isEmpty {pendingDeck}
   if !rows.isEmpty {
   HStack {
    Text("Bugünün planları").brandFont(22,weight:800).accessibilityAddTraits(.isHeader)
    Spacer()
    Button("\(model.today.filter{$0.seriesUID==nil && $0.completed}.count) / \(model.today.filter{$0.seriesUID==nil}.count) tamamlandı"){path.append(.insights)}
     .brandFont(13,weight:700).foregroundStyle(Brand.muted).frame(minHeight:44)
   }
    VStack(spacing:0) {
     ForEach(rows){p in
      HStack(spacing:6) {
       if RoutineSlots.times(p).isEmpty{PlanStatusButton(plan:p){if model.requiresGoalAmount(p) && !p.completed{path.append(.plan(p.id))}else{Task{await model.outcome(p,p.completed ? "UNKNOWN":"COMPLETED")}}}.disabled(model.busy)}
       Button{path.append(.plan(p.id))}label:{PlanRow(plan:p)}.buttonStyle(FullHitButtonStyle()).accessibilityIdentifier("plan-open-\(p.id)").accessibilityValue("Kategori: \(PlanIntelligence.categoryLabel(p.category))")
      }
      RoutineSlotControls(plan:p)
      if p.id != rows.last?.id{Divider().overlay(Brand.line)}
     }
    }
   }
   if !routines.isEmpty {
   Text("Bugünkü rutinler").brandFont(22,weight:800).accessibilityAddTraits(.isHeader)
   ForEach(routines){p in HStack{if RoutineSlots.times(p).isEmpty{PlanStatusButton(plan:p){if model.requiresGoalAmount(p) && !p.completed{path.append(.plan(p.id))}else{Task{await model.outcome(p,p.completed ? "UNKNOWN":"COMPLETED")}}}};Button{path.append(.plan(p.id))}label:{PlanRow(plan:p)}.buttonStyle(FullHitButtonStyle())};RoutineSlotControls(plan:p)}
   }

  }
 }
 private var pendingDeck:some View {
  let awaiting=model.pending,plan=awaiting[min(deckIndex,awaiting.count-1)]
  return VStack(alignment:.leading,spacing:14) {
   HStack{Label("Yanıtını bekliyor",systemImage:"clock.arrow.circlepath").brandFont(15,weight:750);Spacer();Text("\(min(deckIndex+1,awaiting.count)) / \(awaiting.count)").brandFont(13).foregroundStyle(Brand.muted)}
   Text(plan.title).brandFont(21,weight:800)
   Text(plan.date+" · "+plan.scheduleLabel).brandFont(14).foregroundStyle(Brand.muted)
   ViewThatFits{HStack{deckButtons(plan)};VStack(alignment:.leading){deckButtons(plan)}}
   if awaiting.count>1{Button("Diğer plan"){deckIndex=(deckIndex+1)%awaiting.count}.brandFont(14,weight:700).frame(minHeight:44)}
  }.surfaceCard()
 }
 private var tomorrowSection:some View {
  VStack(alignment:.leading,spacing:16) {
   HStack{Text("Yarın").brandFont(22,weight:800).accessibilityAddTraits(.isHeader);Spacer();Text("\(tomorrow.count) plan").brandFont(13).foregroundStyle(Brand.muted)}
   if tomorrow.isEmpty {
    Text("Yarının akışı henüz boş. Takvimden günlerine göz atabilirsin.").brandFont(15).foregroundStyle(Brand.muted)
    Button{path.removeAll();model.selectedDay=PlanDates.key(Calendar.current.date(byAdding:.day,value:1,to:Date())!);adding=true}label:{Label("Yarına plan ekle",systemImage:"plus")}.buttonStyle(QuietButton())
   }else{
    ForEach(tomorrowExpanded ? tomorrow:Array(tomorrow.prefix(3))){p in Button{path.append(.plan(p.id))}label:{PlanRow(plan:p)}.buttonStyle(FullHitButtonStyle()).accessibilityIdentifier("plan-open-\(p.id)").accessibilityValue("Kategori: \(PlanIntelligence.categoryLabel(p.category))");Divider()}
    if tomorrow.count>3{Button(tomorrowExpanded ? "Daha az göster":"Tüm planları göster"){tomorrowExpanded.toggle()}.brandFont(14,weight:700).frame(minHeight:44)}
   }
  }.padding(20).background(Brand.surface,in:RoundedRectangle(cornerRadius:20))
 }
 @ViewBuilder private func deckButtons(_ p:PortablePlan)->some View {
  Button("Yapmadım"){Task{await model.outcome(p,"NOT_DONE")}}.buttonStyle(QuietButton())
  Button("İncele"){NotificationCenter.default.post(name:.rotamReview,object:nil)}.buttonStyle(QuietButton())
  Button("Tamamladım"){if model.requiresGoalAmount(p){path.append(.plan(p.id))}else{Task{await model.outcome(p,"COMPLETED")}}}.buttonStyle(QuietButton())
 }
}
struct CalendarView:View {
 @EnvironmentObject var model:RotamModel
 @Binding var path:[Route]
 @Binding var adding:Bool
 @State private var date:Date
 @State private var mode=2
 private let modes=["Gün","Hafta","Ay","Yıl"]
 private var calendar:Calendar {var c=Calendar(identifier:.gregorian);c.firstWeekday=2;c.locale=Locale(identifier:"tr_TR");return c}
 init(path:Binding<[Route]>,adding:Binding<Bool>,initialDate:Date=Date()) {_path=path;_adding=adding;_date=State(initialValue:initialDate)}
 private var period:Calendar.Component {mode==3 ? .year:mode==2 ? .month:mode==1 ? .weekOfYear:.day}
 private var periodLabel:String {
  if mode==3{return date.formatted(.dateTime.year())}
  if mode==2{return date.formatted(.dateTime.month(.wide).year().locale(Locale(identifier:"tr_TR")))}
  if mode==1,let i=calendar.dateInterval(of:.weekOfYear,for:date){return i.start.formatted(.dateTime.day().month(.abbreviated).locale(Locale(identifier:"tr_TR")))+" – "+i.end.addingTimeInterval(-1).formatted(.dateTime.day().month(.abbreviated).locale(Locale(identifier:"tr_TR")))}
  return date.formatted(.dateTime.day().month(.wide).locale(Locale(identifier:"tr_TR")))
 }
 var body:some View {
  ScrollView {
   VStack(alignment:.leading,spacing:24) {
    HStack{Text("Takvim").brandFont(38,weight:800).accessibilityAddTraits(.isHeader);Spacer();Button("Gün dökümü"){path.append(.insights)}.buttonStyle(QuietButton())}
    Picker("Görünüm",selection:$mode){ForEach(0..<4,id:\.self){Text(modes[$0]).tag($0)}}.pickerStyle(.segmented)
    HStack {
     Button{move(-1)}label:{Image(systemName:"chevron.left").frame(width:44,height:44)}.accessibilityLabel("Önceki dönem")
     Text(periodLabel).brandFont(23,weight:800).frame(maxWidth:.infinity,alignment:.leading)
     Button("Bugün"){date=Date()}.buttonStyle(QuietButton())
     Button{move(1)}label:{Image(systemName:"chevron.right").frame(width:44,height:44)}.accessibilityLabel("Sonraki dönem")
    }.buttonStyle(FullHitButtonStyle())
    if mode==3{yearGrid}else if mode==2{monthGrid}else if mode==1{weekStrip}
    Divider().overlay(Brand.line)
    HStack {
     VStack(alignment:.leading,spacing:5){Text(mode==1 ? "Haftanın planları":"Günün planları").brandFont(22,weight:800);Text(date.formatted(.dateTime.weekday(.wide).day().month(.wide).locale(Locale(identifier:"tr_TR")))).brandFont(14).foregroundStyle(Brand.muted)}
     Spacer()
     Button{model.selectedDay=PlanDates.key(date);adding=true}label:{Label("Plan ekle",systemImage:"plus")}.buttonStyle(QuietButton())
    }
    let rows=filtered
    if rows.isEmpty{EmptyState(symbol:"calendar",title:"Gününe yer var.",detail:"Seçtiğin güne plan ekleyebilir ya da Rotam AI ile birlikte düzenleyebilirsin.")}
    LazyVStack(spacing:0){ForEach(rows){p in
     Button{path.append(.plan(p.id))}label:{HStack(alignment:.top,spacing:20){if mode==1{Text(String(p.date.suffix(2))).brandFont(24,weight:800).foregroundStyle(Brand.orange).frame(width:40).padding(.top,14)};PlanRow(plan:p)}}.buttonStyle(FullHitButtonStyle())
     if p.id != rows.last?.id{Divider().overlay(Brand.line)}
    }}
   }.padding(32).frame(maxWidth:1000).frame(maxWidth:.infinity)
  }.background(Brand.background).foregroundStyle(Brand.ink).toolbar(.hidden,for:.navigationBar)
   .rotamMotion(value:mode).rotamMotion(value:periodLabel)
   .task(id:"\(mode)-\(PlanDates.key(date))") {
    model.selectedDay=PlanDates.key(date)
    if let interval=calendar.dateInterval(of:period,for:date){await model.ensureRange(from:PlanDates.key(interval.start),to:PlanDates.key(interval.end.addingTimeInterval(-1)))}
   }
 }
 private var filtered:[PortablePlan] {
  let key=PlanDates.key(date)
  if mode==1,let i=calendar.dateInterval(of:.weekOfYear,for:date){let a=PlanDates.key(i.start),b=PlanDates.key(i.end);return model.plans.filter{$0.date<b&&$0.endDate>=a}}
  return model.plans.filter{$0.date<=key&&$0.endDate>=key}
 }
 private func move(_ offset:Int){date=calendar.date(byAdding:period,value:offset,to:date)!}
 private var monthGrid:some View {
  let first=calendar.dateInterval(of:.month,for:date)!.start,offset=(calendar.component(.weekday,from:first)+5)%7,days=calendar.range(of:.day,in:.month,for:date)!.count
  return VStack(spacing:10) {
   HStack{ForEach(["Pzt","Sal","Çar","Per","Cum","Cmt","Paz"],id:\.self){Text($0).brandFont(12,weight:750).foregroundStyle(Brand.muted).frame(maxWidth:.infinity)}}
   LazyVGrid(columns:Array(repeating:GridItem(.flexible(),spacing:6),count:7),spacing:6) {
    ForEach(0..<(offset+days),id:\.self){index in
     if index<offset{Color.clear.frame(height:56)}else{dayCell(calendar.date(byAdding:.day,value:index-offset,to:first)!)}
    }
   }
  }.padding(20).background(Brand.surface,in:RoundedRectangle(cornerRadius:20))
 }
 private var weekStrip:some View {
  let first=calendar.dateInterval(of:.weekOfYear,for:date)!.start
  return HStack(spacing:6){ForEach(0..<7,id:\.self){n in let d=calendar.date(byAdding:.day,value:n,to:first)!;VStack(spacing:8){Text(d.formatted(.dateTime.weekday(.abbreviated).locale(Locale(identifier:"tr_TR")))).brandFont(12).foregroundStyle(Brand.muted);dayCell(d)}}}
 }
 private func dayCell(_ d:Date)->some View {
  let selected=calendar.isDate(d,inSameDayAs:date),today=calendar.isDateInToday(d),key=PlanDates.key(d)
  let marked=model.presentation.independent.contains{$0.date<=key&&$0.endDate>=key&&$0.seriesUID==nil&&$0.metadata["goalEntry"]==nil}
  return Button{date=d}label:{VStack(spacing:5){Text("\(calendar.component(.day,from:d))").brandFont(17,weight:selected||today ? 800:500);Circle().fill(marked ? (selected ? Brand.background:Brand.orange):Color.clear).frame(width:4,height:4)}.frame(maxWidth:.infinity,minHeight:52).foregroundStyle(selected ? Brand.background:today ? Brand.orange:Brand.ink).background(selected ? Brand.orange:Color.clear,in:RoundedRectangle(cornerRadius:12)).overlay{if today && !selected{RoundedRectangle(cornerRadius:12).strokeBorder(Brand.orange)}}}.buttonStyle(FullHitButtonStyle())
   .accessibilityLabel(d.formatted(.dateTime.day().month(.wide).year().locale(Locale(identifier:"tr_TR")))+(marked ? ", plan var":""))
   .accessibilityAddTraits(selected ? [.isSelected]:[])
 }
 private var yearGrid:some View {
  LazyVGrid(columns:[GridItem(.adaptive(minimum:140))],spacing:12){ForEach(1...12,id:\.self){m in
   Button{var c=calendar.dateComponents([.year],from:date);c.month=m;c.day=1;date=calendar.date(from:c)!;mode=2}label:{Text(calendar.monthSymbols[m-1].capitalized(with:Locale(identifier:"tr_TR"))).brandFont(17,weight:750).frame(maxWidth:.infinity,minHeight:74).background(Brand.surface,in:RoundedRectangle(cornerRadius:16))}.buttonStyle(FullHitButtonStyle())
  }}
 }
}
struct RoutinesView:View {
 @EnvironmentObject var model:RotamModel
 @Binding var path:[Route]
 @Binding var adding:Bool
 @State private var showPast=false
 @State private var deleting:WireRecord?
 var series:[WireRecord]{model.records.filter{$0.kind == .series && (try? $0.fields()["isDeleted"]?.boolean) != true && !routineDeleted($0)}}
 var body:some View{ScrollView{VStack(alignment:.leading,spacing:24){Text("Rutinler").brandFont(38,weight:800);Text("Günlerine yerleşen küçük düzenler.").brandFont(17).foregroundStyle(Brand.muted);Button{adding=true}label:{Label("Yeni rutin oluştur",systemImage:"sparkles")}.buttonStyle(QuietButton())
   if series.isEmpty{EmptyState(symbol:"repeat",title:"Küçük bir düzenle başla.",detail:"Örneğin: Her pazartesi, perşembe ve cumartesi spor.")}
   ForEach(series,id:\.uid){r in let children=model.plans.filter{$0.seriesUID==r.uid},next=children.first{!$0.completed && !$0.skipped && $0.date>=PlanDates.key(Date())},template=(try? r.fields()["template"]?.fields) ?? [:]
    VStack(alignment:.leading,spacing:14){HStack{Image(systemName:Brand.icon(template["category"]?.string ?? "")).font(.title);Text(template["title"]?.string ?? "Rutin").brandFont(25,weight:800);Spacer();Menu{Button("Rutini sil",role:.destructive){deleting=r}}label:{Image(systemName:"ellipsis").frame(width:44,height:44)}.accessibilityLabel("Rutin seçenekleri")};Text(routineLabel(template)).brandFont(16).foregroundStyle(Brand.muted);let metadata=(try? JSONValue.parse(template["extraData"]?.string ?? "{}").fields) ?? [:],paused=metadata["routinePaused"]?.boolean==true
     if let p=children.first{ForEach(model.goalPresentation.goals.filter{GoalGraph.linked(p,$0)},id:\.uid){g in Button("Bağlı hedef · "+((try? g.fields()["title"]?.string) ?? "Hedef")){path.append(.goal(g.uid))}.buttonStyle(QuietButton()).brandFont(14)}}
     if let today=children.first(where:{$0.date==PlanDates.key(Date())}){RoutineSlotControls(plan:today)}
     Button(paused ? "Devam et":"Ara ver"){Task{await model.setRoutinePaused(r.uid,paused:!paused)}}.buttonStyle(QuietButton())
     let week=children.filter{isCurrentWeek($0.date)},done=week.filter(\.completed).count
     if !week.isEmpty{ProgressView(value:Double(done),total:Double(week.count)).tint(Brand.orange);Text("Bu hafta \(done) / \(week.count) tamamlandı").brandFont(14).foregroundStyle(Brand.muted)}
     if let next{Text("Sıradaki · \(next.date) · \(next.scheduleLabel)").brandFont(14).foregroundStyle(Brand.muted);Button("Ayrıntıları gör"){path.append(.plan(next.id))}.buttonStyle(QuietButton())}
    }.surfaceCard()
   };Text("Günü gelen rutinler Bugün ekranında da görünür.").brandFont(14).foregroundStyle(Brand.muted)
  }.padding(24).frame(maxWidth:760)}.background(Brand.background).toolbar(.hidden,for:.navigationBar).confirmationDialog("Rutin silinsin mi?",isPresented:Binding(get:{deleting != nil},set:{if !$0{deleting=nil}}),titleVisibility:.visible){Button("Rutini sil",role:.destructive){if let r=deleting{Task{await model.deleteRoutine(r.uid)}};deleting=nil};Button("Vazgeç",role:.cancel){deleting=nil}}message:{Text("Yanıtlanmamış tekrarlar kaldırılır. Tamamlanmış ve kısmen yapılmış sonuçların korunur.")}}
 private func routineDeleted(_ r:WireRecord)->Bool{let t=(try? r.fields()["template"]?.fields) ?? [:];return (try? JSONValue.parse(t["extraData"]?.string ?? "{}").fields?["routineDeleted"]?.boolean)==true}
 private func isCurrentWeek(_ date:String)->Bool{guard let d=try? PlanDates.day(date)else{return false};return Calendar.current.isDate(d,equalTo:Date(),toGranularity:.weekOfYear)}
 private func routineLabel(_ d:[String:JSONValue])->String {
  let type=d["repeatType"]?.string ?? "none",every=d["repeatEvery"]?.integer ?? 1
  if type=="interval"{return "Her \(every) günde bir"}
  if type=="custom"{let names=["Pzt","Sal","Çar","Per","Cum","Cmt","Paz"];return (d["repeatDays"]?.string ?? "").split(separator:",").compactMap{Int($0)}.filter{(1...7).contains($0)}.map{names[$0-1]}.joined(separator:" · ")}
  return ["daily":"Her gün","weekdays":"Hafta içi","weekly":"Her hafta","monthly":"Her ay"][type] ?? "Rutin"
 }
}
struct SearchView:View {
 @EnvironmentObject var model:RotamModel
 @Binding var path:[Route]
 @State private var text=""
 @State private var ai=false
 @State private var category:String?
 var body:some View{
  let result=LocalSearch.search(text,plans:model.plans),rows=SearchPresentation.rows(result.plans.filter{category==nil || $0.category==category},records:model.records,query:text)
  ScrollView{LazyVStack(alignment:.leading,spacing:16){
   ScrollView(.horizontal,showsIndicators:false){HStack(spacing:8){Button("Tümü"){category=nil}.buttonStyle(QuietButton());ForEach(Array(Set(model.plans.filter{!$0.deleted}.map(\.category))).sorted(),id:\.self){value in Button{category=category==value ? nil:value}label:{Label(PlanIntelligence.categoryLabel(value),systemImage:Brand.icon(value)).brandFont(14,weight:650).padding(10).background(category==value ? Brand.action.opacity(0.2):Brand.surface,in:Capsule())}.buttonStyle(FullHitButtonStyle())}}}

   if let answer=result.answer{Text(answer).brandFont(17).surfaceCard()}
   if result.needsAI{Button("İsteğini Rotam AI ile incele"){model.setInput(text);model.expandingQuickEntry=true;ai=true}.buttonStyle(PrimaryButton())}
   Text(SearchPresentation.label(rows)).brandFont(14).foregroundStyle(Brand.muted)
   ForEach(rows){row in switch row{
    case .plan(let p):Button{path.append(.plan(p.id))}label:{VStack(alignment:.leading,spacing:0){Text(p.date).brandFont(13).foregroundStyle(Brand.orange);PlanRow(plan:p)}}.buttonStyle(FullHitButtonStyle())
    case .routine(_,let title,let children,let next):NativeRoutineSearchCard(title:title,children:children,next:next){path.append(.plan($0))}
   };Divider()}
   if rows.isEmpty{EmptyState(symbol:"magnifyingglass",title:"Eşleşen plan yok.",detail:"Başlık, not, tarih veya bir soruyla arayabilirsin.")}
  }.padding(24)}.background(Brand.background).navigationTitle("Planlarında ara").searchable(text:$text,prompt:"Başlık, tarih veya bir soru").sheet(isPresented:$ai){NavigationStack{AiView()}}
 }
}
private struct NativeRoutineSearchCard:View{
 let title:String
 let children:[PortablePlan]
 let next:PortablePlan
 let open:(String)->Void
 @State private var expanded=false
 @State private var limit=15
 var body:some View{VStack(alignment:.leading,spacing:14){Label(title,systemImage:"repeat").brandFont(23,weight:800);Text("Bir rutin · \(children.count) tekrar").brandFont(14).foregroundStyle(Brand.muted);Text(next.date+" · "+next.scheduleLabel).brandFont(15).foregroundStyle(Brand.muted);Button("Ayrıntılar"){open(next.id)}.buttonStyle(QuietButton());DisclosureGroup("Günleri göster",isExpanded:$expanded){ForEach(Array(children.prefix(limit))){p in Button{open(p.id)}label:{HStack{Text(p.date+" · "+p.scheduleLabel).brandFont(14);Spacer();Image(systemName:"chevron.right")}.frame(minHeight:48)}.buttonStyle(FullHitButtonStyle())};if children.count>limit{Button("Daha fazla gün göster"){limit+=15}}}}.surfaceCard()}
}
struct InsightsView:View {
 @EnvironmentObject var model:RotamModel
 @State private var month=false
 @State private var date=Date()
 @State private var selected:String?
 var body:some View{let interval=Calendar.current.dateInterval(of:month ? .month:.weekOfYear,for:date)!,a=PlanDates.key(interval.start),b=PlanDates.key(interval.end),rows=model.plans.filter{$0.date>=a&&$0.date<b},done=rows.filter(\.completed).count,pending=rows.filter{$0.awaiting()}.count,notDone=rows.filter{$0.outcome=="NOT_DONE"}.count,partial=rows.filter{$0.outcome=="PARTIAL"}.count
  ScrollView{VStack(alignment:.leading,spacing:24){Picker("Dönem",selection:$month){Text("Hafta").tag(false);Text("Ay").tag(true)}.pickerStyle(.segmented);HStack{Button{move(-1)}label:{Image(systemName:"chevron.left").frame(width:48,height:48)}.accessibilityLabel("Önceki dönem");Spacer();Text(interval.start.formatted(.dateTime.day().month())+" – "+interval.end.addingTimeInterval(-1).formatted(.dateTime.day().month())).brandFont(16,weight:700);Spacer();Button{move(1)}label:{Image(systemName:"chevron.right").frame(width:48,height:48)}.accessibilityLabel("Sonraki dönem")}
   HeroCard{VStack(alignment:.leading,spacing:12){Diamond();Text("Planlarım").brandFont(16).foregroundStyle(Brand.muted);Text("\(done) / \(rows.count)").brandFont(42,weight:800);Text("plan tamamlandı").brandFont(17);ProgressView(value:Double(done),total:Double(max(rows.count,1))).tint(Brand.orange);Text("\(pending) yanıt bekliyor · \(notDone) yapılmadı").brandFont(14).foregroundStyle(Brand.muted)}}action:{EmptyView()}
   Text("\(partial) kısmen yapıldı · \(postponements(from:a,to:b)) erteleme kaydı").brandFont(15).foregroundStyle(Brand.muted)
   Text(rows.isEmpty ? "Bu dönemde kayıt yok.":"\(notDone) plan açıkça yapılmadı. \(partial) plan kısmen tamamlandı. \(pending) planın sonucu hâlâ yanıt bekliyor.").brandFont(16)
   Text("Ertelemeler önceki plan gününe göre sayılır. Yanıtsız kayıtlar yapılmadı sayılmaz.").brandFont(13).foregroundStyle(Brand.muted)
   SectionTitle(title:"Odak sürem")
   let bars=focusBars(interval),total=bars.reduce(Int64(0)){$0+$1.seconds}
   Text("\(total/3600) sa \(total%3600/60) dk").brandFont(31,weight:800)
   Chart(bars,id:\.day){bar in BarMark(x:.value("Gün",bar.day),y:.value("Dakika",Double(bar.seconds)/60)).foregroundStyle(Brand.orange).cornerRadius(5)}.frame(height:180).accessibilityLabel("Bu dönemde toplam \(total/60) dakika ölçülen odak süresi")
   Text("Yalnız ölçülen süreler gösterilir. Tarihi olmayan eski süreler bu grafiğe eklenmez.").brandFont(14).foregroundStyle(Brand.muted)
   SectionTitle(title:"Planların")
   ForEach(rows){p in VStack(alignment:.leading,spacing:4){Text(p.title).brandFont(17,weight:700);Text(p.date+" · "+status(p)).brandFont(14).foregroundStyle(Brand.muted)}.padding(.vertical,8)}
  }.padding(24).frame(maxWidth:760)}.background(Brand.background).navigationTitle("Gün dökümü")}
 private func postponements(from:String,to:String)->Int{model.plans.reduce(0){count,p in count+(p.metadata["outcomeHistory"]?.items ?? []).filter{event in guard let f=event.fields,let day=f["date"]?.string else{return false};return f["status"]?.string=="POSTPONED" && day>=from && day<to}.count}}
 private func move(_ n:Int){date=Calendar.current.date(byAdding:month ? .month:.weekOfYear,value:n,to:date)!}
 private func status(_ p:PortablePlan)->String{p.completed ? "Tamamlandı":p.skipped ? "Yapılmadı":p.outcome=="PARTIAL" ? "Kısmen tamamlandı":p.outcome=="POSTPONED" ? "Ertelendi":p.awaiting() ? "Yanıt bekliyor":"Planlandı"}
 private func focusBars(_ period:DateInterval)->[(day:String,seconds:Int64)]{
  var counts:[String:Int64]=[:];var c=Calendar(identifier:.gregorian);c.timeZone = .current
  for p in model.plans{for item in p.metadata["focusSegments"]?.items ?? []{guard let fields=item.fields,let ms=fields["startedAt"]?.integer,let seconds=fields["seconds"]?.integer,seconds>0 else{continue};var start=Date(timeIntervalSince1970:Double(ms)/1000),remaining=Double(seconds)
    while remaining>0{let next=c.date(byAdding:.day,value:1,to:c.startOfDay(for:start))!,chunk=min(remaining,next.timeIntervalSince(start));let end=start.addingTimeInterval(chunk),from=max(start,period.start),to=min(end,period.end);if to>from{counts[PlanDates.key(start),default:0]+=Int64(to.timeIntervalSince(from))};start=end;remaining-=chunk}
   }}
  return counts.sorted{$0.key<$1.key}.map{($0.key,$0.value)}
 }
}

#if targetEnvironment(macCatalyst)
#endif
