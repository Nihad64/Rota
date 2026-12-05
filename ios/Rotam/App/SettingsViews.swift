import SwiftUI
import FirebaseFirestore
import UniformTypeIdentifiers
import UserNotifications

struct SettingsView:View {
 @AppStorage("appearanceMode") private var appearance="system"
 var body:some View{ScrollView{VStack(alignment:.leading,spacing:24){Text("Ayarlar").brandFont(38,weight:800);Label("Görünüm",systemImage:"sun.max").brandFont(18,weight:700);Picker("Görünüm",selection:$appearance){Text("Gündüz").tag("light");Text("Gece").tag("dark");Text("Sistem").tag("system")}.pickerStyle(.segmented)
  group("HESAP"){row("Hesabım",detail:"Google hesabı ve profil",icon:"person",route:.account)}
  group("TERCİHLER"){row("Hatırlatmalar",detail:"Plan saatleri ve sistem izni",icon:"bell",route:.reminders);Divider();row("Ses ve hareket",detail:"AI sesi, sesle planlama ve hareket",icon:"waveform",route:.voice)}
  group("VERİLER VE GİZLİLİK"){row("Verilerim",detail:"Senkronizasyon ve yedekleme",icon:"arrow.triangle.2.circlepath",route:.data);Divider();row("Gizlilik ve hafıza",detail:"AI ile paylaşılan bilgiler",icon:"shield",route:.privacy)}
  group("UYGULAMA"){row("Sorun bildir",detail:"Gördüğün sorunu paylaş",icon:"bubble.left",route:.report);Divider();row("Rotam hakkında",detail:"Sürüm bilgisi ve yenilikler",icon:"info.circle",route:.about)}
 }.padding(24).frame(maxWidth:760)}.background(Brand.background).foregroundStyle(Brand.ink).toolbar(.hidden,for:.navigationBar)}
 private func group<Content:View>(_ title:String,@ViewBuilder content:()->Content)->some View{VStack(alignment:.leading,spacing:16){Text(title).brandFont(12,weight:800).tracking(1.8).foregroundStyle(Brand.orange);VStack(spacing:0,content:content).padding(.horizontal,20).background(Brand.surface,in:RoundedRectangle(cornerRadius:18))}}
 private func row(_ title:String,detail:String,icon:String,route:Route)->some View{NavigationLink(value:route){HStack(spacing:18){Image(systemName:icon).accessibilityHidden(true).font(.system(size:23,weight:.regular)).foregroundStyle(Brand.orange).frame(width:32,height:32);VStack(alignment:.leading,spacing:5){Text(title).brandFont(21,weight:750);Text(detail).brandFont(14).foregroundStyle(Brand.muted)};Spacer();Image(systemName:"chevron.right").foregroundStyle(Brand.muted)}.padding(.vertical,18)}.buttonStyle(FullHitButtonStyle())}
}
struct AccountView:View {
 @EnvironmentObject var model:RotamModel
 @State private var signOut=false
 var body:some View{ScrollView{VStack(alignment:.leading,spacing:24){HeroCard{VStack(alignment:.leading,spacing:14){AccountAvatar(account:model.account,size:76);Text(model.account?.name ?? "Hesabını bağla.").brandFont(30,weight:800);if let email=model.account?.email{Text(email).brandFont(15).foregroundStyle(Brand.muted)};Text(model.account==nil ? "Planların hesapsız da bu cihazda saklanır.":"Google ile bağlı").brandFont(15).foregroundStyle(Brand.muted)}}action:{EmptyView()}
  if model.account==nil{GoogleAccountButton()}else{NavigationLink(value:Route.data){Label("Eşitleme ve yedekleme",systemImage:"cloud")}.buttonStyle(QuietButton());Text("Profil adın Google hesabından gelir. Ayrı bir selamlama adı girmen gerekmez.").brandFont(15).foregroundStyle(Brand.muted);Button("Hesaptan çık"){signOut=true}.buttonStyle(QuietButton())}
 }.padding(24).frame(maxWidth:760)}.background(Brand.background).navigationTitle("Hesabım").confirmationDialog("Hesaptan çıkılsın mı?",isPresented:$signOut,titleVisibility:.visible){Button("Çıkış yap"){Task{await model.signOut()}};Button("Vazgeç",role:.cancel){}}message:{Text("Bu cihazdaki kayıtların korunur. Hesap bağlantısı ve bulut aktarımı durur.")}}
}
struct ReminderSettingsView:View {
 @EnvironmentObject var model:RotamModel
 @Environment(\.openURL) private var openURL
 @State private var permission="Kontrol ediliyor…"
 var body:some View{Form{Section{Toggle("Plan hatırlatmaları",isOn:bool("reminders"));Text(permission).foregroundStyle(Brand.muted);if !permission.contains("açık"){Button("Bildirim izni ver"){Task{_ = await ReminderService.shared.request();await refresh()}}};Button("Sistem bildirim ayarları"){if let url=URL(string:UIApplication.openNotificationSettingsURLString){openURL(url)}}}header:{Text("Hatırlatmalar")}footer:{Text("Zamanlama planına göre ayarlanır. Başladığın veya tamamladığın planın otomatik takibi durur. Yanıt vermemek, yapılmadı anlamına gelmez.")}

  Section{Toggle("Kısa onay sesi",isOn:bool("ui_sounds"));Toggle("Dokunsal geri bildirim",isOn:bool("haptics"));Toggle("Animasyonlar",isOn:bool("animations"))}header:{Text("Uygulama geri bildirimi")}footer:{Text("Sesler isteğe bağlıdır ve sessiz moda uyar. Hareketi Azalt açıkken yoğun animasyon kullanılmaz.")}
  Button("Hatırlatmaları yeniden zamanla"){Task{await ReminderService.shared.reschedule();model.error=nil}}
 }.scrollContentBackground(.hidden).background(Brand.background).navigationTitle("Hatırlatmalar").task{await refresh()}}
 private func bool(_ key:String)->Binding<Bool>{Binding(get:{model.prefValues[key]?.boolean ?? false},set:{model.setPreference(key,.bool($0))})}
 private func minutes(_ key:String)->Binding<Date>{Binding(get:{let n=Int(model.prefValues[key]?.integer ?? 0);return Calendar.current.date(bySettingHour:n/60,minute:n%60,second:0,of:Date())!},set:{let c=Calendar.current.dateComponents([.hour,.minute],from:$0);model.setPreference(key,.integer(Int64(c.hour!*60+c.minute!)))})}
 private func refresh()async{let value=await UNUserNotificationCenter.current().notificationSettings();permission=value.authorizationStatus == .authorized||value.authorizationStatus == .provisional ? "Bildirim izni açık":"Bildirim izni kapalı. Planların kaydedilmeye devam eder."}
}
struct PrivacyView:View {
 @EnvironmentObject var model:RotamModel
 @State private var text=""
 @State private var cloud=false
 @State private var editing:WireRecord?
 var body:some View{ScrollView{VStack(alignment:.leading,spacing:24){HeroCard{VStack(alignment:.leading,spacing:14){Image(systemName:"shield.lefthalf.filled").font(.largeTitle);Text("Kontrol sende.").brandFont(32,weight:800);Text("AI paylaşımı, hafıza ve eşitleme için seçimlerin ayrı tutulur.").brandFont(16).foregroundStyle(Brand.muted)}}action:{EmptyView()}
  Toggle("Plan bağlamını AI ile paylaş",isOn:Binding(get:{model.sharePlans},set:{model.setSharePlans($0)}));Text("En fazla 150 planın başlığı, günü, saati ve durumu. Plan notları eklenmez. Yazdığın mesaj, konuşmanın son bölümü ve seçili gün isteğin içinde gönderilir. Açıksa Bugün ekranında gün akışı önerisi ve yeni plan başlığından otomatik kategori de hazırlanır.").brandFont(14).foregroundStyle(Brand.muted)
  Text("Rotam AI, yanıt ve ses üretmek için Google’ın Gemini hizmetini kullanır. Plan bağlamı yalnız üstteki paylaşım seçimi açıksa eklenir.").brandFont(14).foregroundStyle(Brand.muted)
  Toggle("Onaylı hafızayı AI’da kullan",isOn:Binding(get:{model.useMemory},set:{model.setUseMemory($0)}));Text("Bu seçimi kapatmak bilgileri silmez. Aşağıdan ayrı ayrı unutturabilirsin.").brandFont(14).foregroundStyle(Brand.muted)
  SectionTitle(title:"Hatırlanan bilgiler")
  if model.account==nil{Text("Hafıza hesabına göre ayrılır. Bilgi kaydetmek için Google ile giriş yap.").brandFont(16).foregroundStyle(Brand.muted)}else{
   ForEach(model.memory,id:\.uid){record in VStack(alignment:.leading,spacing:12){Text((try? record.fields()["text"]?.string) ?? "").brandFont(17);HStack{Button("Düzenle"){editing=record;text=(try? record.fields()["text"]?.string) ?? ""};Spacer();Button("Unut",role:.destructive){Task{await model.forget(record)}}}}.surfaceCard()}
   if model.memory.isEmpty{Text("Henüz onayladığın bir bilgi yok.").brandFont(16).foregroundStyle(Brand.muted)}
   VStack(alignment:.leading,spacing:14){Text(editing==nil ? "Hatırlamamı istediğin bilgi":"Bilgiyi düzenle").brandFont(19,weight:750);TextField("Örneğin: Akşam vardiyasında çalışıyorum",text:$text,axis:.vertical).lineLimit(2...6).padding(14).background(Brand.raised,in:RoundedRectangle(cornerRadius:16));Toggle("Bu bilgi hesabımda da eşitlensin",isOn:$cloud);Text("Kapalıysa yalnız bu cihazda saklanır. Metni kaydetmen AI kullanımına açıkça onay vermendir; kullanımını üstteki seçimden kapatabilirsin.").brandFont(13).foregroundStyle(Brand.muted);Button("Onayla ve hatırla"){Task{model.error=nil;await model.remember(text,cloud:cloud,before:editing);if model.error==nil{text="";editing=nil}}}.buttonStyle(PrimaryButton()).disabled(text.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty||model.busy);if editing != nil{Button("Vazgeç"){editing=nil;text=""}}}.surfaceCard()
  }
 }.padding(24).frame(maxWidth:760)}.background(Brand.background).navigationTitle("Gizlilik ve hafıza")}
}
struct BackupDocument:FileDocument {
 static var readableContentTypes:[UTType]{[.data]}
 var data:Data
 init(data:Data){self.data=data}
 init(configuration:ReadConfiguration)throws{guard let data=configuration.file.regularFileContents else{throw RotamDataError.invalid("Yedek dosyası okunamadı.")};self.data=data}
 func fileWrapper(configuration:WriteConfiguration)throws->FileWrapper{FileWrapper(regularFileWithContents:data)}
}
struct DataView:View {
 @EnvironmentObject var model:RotamModel
 @State private var consent=false
 @State private var preferenceConsent=false
 @State private var exporting=false
 @State private var importing=false
 @State private var showReview=false
 @State private var document=BackupDocument(data:Data())
 @State private var incoming:[WireRecord]?
 @State private var original:[WireRecord]=[]
 var body:some View{ScrollView{VStack(alignment:.leading,spacing:24){HeroCard{VStack(alignment:.leading,spacing:14){Image(systemName:"cloud").font(.largeTitle);Text(model.syncEnabled ? "Planların bağlı.":"Planların güvende.").brandFont(30,weight:800);Text(model.syncStatus).brandFont(16).foregroundStyle(Brand.muted)}}action:{EmptyView()}
  if model.account==nil{NavigationLink(value:Route.account){Text("Google hesabını bağla")}.buttonStyle(PrimaryButton())}
  else if !model.syncEnabled{Button("Bağla ve eşitle"){consent=true}.buttonStyle(PrimaryButton())}
  else{Label("Otomatik eşitleme açık",systemImage:"checkmark.icloud").brandFont(18,weight:750);Text("Değişikliklerin kendiliğinden aktarılır.").brandFont(15).foregroundStyle(Brand.muted);if let at=model.lastSyncedAt{Text("Son eşitleme: "+at.formatted(date:.omitted,time:.shortened)).brandFont(13).foregroundStyle(Brand.muted)};if model.syncIssue{Button("Bağlantıyı yeniden dene"){model.requestSync(immediate:true)}.buttonStyle(QuietButton())};Button("Plan eşitlemesini durdur"){Task{await model.pauseSync()}}.buttonStyle(QuietButton())}
  if let review=model.review{Button("\(review.merged.conflicts.count) farklı kaydı incele"){showReview=true}.buttonStyle(QuietButton())}
  SectionTitle(title:"Tercih eşitlemesi")
  Text("Ses, hareket ve hatırlatma tercihlerin.").brandFont(15).foregroundStyle(Brand.muted)
  Text(model.preferencesStatus).brandFont(14).foregroundStyle(Brand.muted)
  if model.preferencesEnabled{Button("Tercih eşitlemesini durdur"){Task{await model.pausePreferences()}}.buttonStyle(QuietButton())}else{Button("Tercihleri ayrıca eşitle"){preferenceConsent=true}.buttonStyle(QuietButton()).disabled(!model.syncEnabled)}
  SectionTitle(title:"Plan yedeği")
  Text("Planlarını, rutinlerini ve hedeflerini dosyada sakla.").brandFont(15).foregroundStyle(Brand.muted)
  Button{do{document=BackupDocument(data:try SyncCodec.encode(model.records.filter{$0.kind != .memory}));exporting=true}catch{model.report(error)}}label:{Label("Plan yedeğini dışa aktar",systemImage:"square.and.arrow.up")}.buttonStyle(QuietButton());Button{importing=true}label:{Label("Plan yedeği içe aktar",systemImage:"square.and.arrow.down")}.buttonStyle(QuietButton())
 }.padding(24).frame(maxWidth:760)}.background(Brand.background).navigationTitle("Verilerim")
 .sheet(isPresented:$showReview){if let review=model.review{SyncReviewView(review:review).environmentObject(model)}}
 .confirmationDialog("Planlarını hesabına eşitleyelim mi?",isPresented:$consent,titleVisibility:.visible){Button("Bağla ve eşitle"){Task{await model.enableSync()}};Button("Vazgeç",role:.cancel){}}message:{Text("Planların, rutinlerin, hedeflerin, notların ve onayladığın paylaşılan hafıza Google hesabına bağlı Avrupa’daki Rotam veritabanına aktarılır. Cihaz verileri korunur; farklı değişiklikler sana sorulur.")}
 .confirmationDialog("Tercihlerin de eşitlensin mi?",isPresented:$preferenceConsent,titleVisibility:.visible){Button("Tercihleri eşitle"){Task{await model.enablePreferences()}};Button("Vazgeç",role:.cancel){}}message:{Text("Bu izin plan eşitlemesinden ayrıdır. Mevcut bulut tercihi farklıysa önce inceleme açılır.")}
 .fileExporter(isPresented:$exporting,document:document,contentType:.data,defaultFilename:"Rotam-plan-yedegi.rotam"){result in if case .failure(let error)=result{model.report(error)}}
 .fileImporter(isPresented:$importing,allowedContentTypes:[.data]){result in do{let url=try result.get(),allowed=url.startAccessingSecurityScopedResource();defer{if allowed{url.stopAccessingSecurityScopedResource()}};guard (try url.resourceValues(forKeys:[.fileSizeKey]).fileSize ?? Int.max)<=SyncCodec.maxCompressed else{throw RotamDataError.invalid("Yedek dosyası boyut sınırını aşıyor.")};let data=try Data(contentsOf:url);let rows=try SyncCodec.decode(data);guard rows.allSatisfy({$0.kind != .memory&&$0.kind != .preference})else{throw RotamDataError.invalid("Bu dosya yalnız plan yedeği değil. Hafıza ve izinler otomatik içe aktarılmaz.")};try CoreValidator.validate(rows);original=model.records;incoming=rows}catch{model.report(error)}}
 .confirmationDialog("Yedek incelendi",isPresented:Binding(get:{incoming != nil},set:{if !$0{incoming=nil}}),titleVisibility:.visible){Button("Onayla ve birleştir"){guard let incoming else{return};let before=original;Task{await model.perform{try await model.store?.replaceMany(incoming,expected:before);await model.reload();model.requestSync();await ReminderService.shared.reschedule();model.toast="Plan yedeği birleştirildi"}};self.incoming=nil};Button("Vazgeç",role:.cancel){incoming=nil}}message:{Text("\(incoming?.count ?? 0) kayıt okunacak. Aynı kimlikteki kayıt dosyadaki sürümle değişir; diğer cihaz kayıtların korunur. İçe aktarmadan önce dışa yedek alabilirsin.")}
 }
}
struct SyncReviewView:View {
 @EnvironmentObject var model:RotamModel
 let review:SyncReview
 @State private var choices:[WireKey:Bool]=[:]
 @Environment(\.dismiss) private var dismiss
 var body:some View{NavigationStack{ScrollView{VStack(alignment:.leading,spacing:20){Text(review.preferences ? "Tercihlerini karşılaştıralım.":"İki cihazda farklı değişiklik var.").brandFont(30,weight:800);Text("Diğer kayıtlar otomatik eşitlenir. Bu eski kayıtların hangi sürümü kalsın?").brandFont(16).foregroundStyle(Brand.muted)
  ForEach(review.merged.conflicts){c in VStack(alignment:.leading,spacing:10){Text(review.preferences ? preferenceName(c.key.uid):recordTitle(c.local ?? c.remote)).brandFont(19,weight:750);Text("Bu cihaz · "+summary(c.local)).brandFont(15);Text("Diğer cihaz · "+summary(c.remote)).brandFont(15).foregroundStyle(Brand.muted)
   if !review.preferences{Picker("Korunacak sürüm",selection:Binding<Bool?>(get:{choices[c.key]},set:{choices[c.key]=$0})){Text("Seç").tag(nil as Bool?);Text("Bu cihaz").tag(true as Bool?);Text("Diğer cihaz").tag(false as Bool?)}.pickerStyle(.segmented)}
  }.surfaceCard()}
  if review.preferences{Button("Bu cihazın tercihleri"){Task{await model.resolveSync(local:true);if model.review==nil{dismiss()}}}.buttonStyle(PrimaryButton());Button("Diğer cihazın tercihleri"){Task{await model.resolveSync(local:false);if model.review==nil{dismiss()}}}.buttonStyle(QuietButton())}
  else{Button("Seçimleri uygula"){Task{await model.resolveSync(local:true,choices:choices,expected:review.merged.conflicts);if model.review==nil{dismiss()}}}.buttonStyle(PrimaryButton()).disabled(model.busy || choices.count != review.merged.conflicts.count)}
  Button("Daha sonra"){dismiss()}.buttonStyle(QuietButton())
 }.padding(24)}.background(Brand.background).navigationTitle("Eşitleme incelemesi").onChange(of:review.merged.conflicts){_,_ in choices=[:]}}}
 private func preferenceName(_ key:String)->String{
  ["reminders":"Hatırlatmalar","quiet":"Sessiz saat tercihi","ui_sounds":"Uygulama sesleri","haptics":"Dokunsal geri bildirim","animations":"Hareket","reminder_minutes":"Hatırlatma zamanı","quiet_start_minutes":"Sessiz saat başlangıcı","quiet_end_minutes":"Sessiz saat bitişi"][key] ?? "Tercih"
 }
 private func recordTitle(_ r:WireRecord?)->String{(try? r?.fields()["title"]?.string) ?? (r?.kind == .memory ? "Hafıza bilgisi":"Kayıt")}
 private func summary(_ r:WireRecord?)->String{
  guard let r,let d=try? r.fields()else{return "Silinmiş"}
  if review.preferences{if let value=d["value"]?.boolean{return value ? "Açık":"Kapalı"};return d["value"]?.integer.map{String($0)} ?? ""}
  if r.kind == .memory{return d["text"]?.string ?? "Hafıza"}
  if r.kind == .goalLog{return "\(GoalTracking.number(GoalTracking.numeric(d["amount"]))) \(d["unit"]?.string ?? "") · \(d["date"]?.string ?? "")"+(d["reversed"]?.boolean==true ? " · Geri alındı":"")}
  if r.kind == .goal{return "Hedef \(d["targetCount"]?.integer ?? 0) · Dönem sonu \(d["dueDate"]?.string ?? "")"}
  if let plan=try? PortablePlan(r){var parts=[plan.date,plan.deleted ? "Silindi":plan.completed ? "Tamamlandı":plan.skipped ? "Yapılmadı":"Bekliyor"];if plan.focusSeconds>0{parts.append("Odak \(plan.focusSeconds/60) dk")};if let at=plan.metadata["outcomeHistory"]?.items?.last?.fields?["at"]?.string{parts.append("Son yanıt "+at)};return parts.joined(separator:" · ")}
  return d["title"]?.string ?? "Kayıt"
 }
}
struct AboutView:View {var body:some View{ScrollView{VStack(alignment:.leading,spacing:24){BrandMark();Text("Planla. Odaklan. İlerle.").brandFont(30,weight:800);Text("Rotam \(Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "3.1") · \(PlatformLabel.name)").brandFont(17).foregroundStyle(Brand.muted);Text("Plan onayı, rutinler, odak takibi, Google hesabı ve ayrı izinlerle eşitleme. AI önerileri sen onaylamadan kaydedilmez.").brandFont(17);Link("GitHub’da sorun bildir",destination:URL(string:"https://github.com/Nihad64/Rota/issues/new")!).buttonStyle(QuietButton());Text("Manrope yazı tipi · SIL Open Font License 1.1").brandFont(14).foregroundStyle(Brand.muted)}.padding(24)}.background(Brand.background).navigationTitle("Rotam hakkında")}}

private enum PlatformLabel {
 #if targetEnvironment(macCatalyst)
 static let name = Bundle.main.object(forInfoDictionaryKey:"RotamLocalPreview") as? Bool == true ? "Mac · Geliştirme imzalı" : "Mac geliştirme sürümü"
 #else
 static let name = "iOS geliştirme sürümü"
 #endif
}

struct ReportIssueView:View {
 @EnvironmentObject var model:RotamModel
 @State private var text=""
 @State private var requestID=UUID().uuidString.lowercased()
 @State private var sending=false
 @State private var status:String?
 @State private var inbox=false
 var body:some View{Form{
  if model.account?.uid=="f3ojgRJrPGU7p8zTOO8Gytaun9f2"{Section{NavigationLink("Geliştirici gelen kutusu"){DeveloperInboxView().environmentObject(model)}}}
  Section{TextField("Ne oldu?",text:$text,axis:.vertical).lineLimit(5...12).onChange(of:text){_,_ in requestID=UUID().uuidString.lowercased();status=nil}.disabled(sending)}footer:{Text("Mesajın geliştiricinin Rotam gelen kutusuna iletilir. Yalnız yazdığın mesaj ve uygulama sürümü gönderilir. Planların, ses kaydın ve özel notların otomatik eklenmez.")}
  if model.account==nil{GoogleAccountButton()}
  Button(sending ? "Gönderiliyor…":"Sorunu gönder"){guard let owner=model.account?.uid else{return};sending=true;let value=text,id=requestID;Task{defer{sending=false};do{try await model.gateway.submitReport(value,owner:owner,id:id);guard model.account?.uid==owner else{return};text="";status="Geliştiricinin gelen kutusuna iletildi."}catch{if model.account?.uid==owner{status="Gönderilemedi. Bir dakika bekleyip yeniden deneyebilirsin; mesajın korundu."}}}}.disabled(sending||model.account==nil||text.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty||text.utf16.count>4000)
  if let status{Text(status)}
 }.scrollContentBackground(.hidden).background(Brand.background).navigationTitle("Sorun bildir").onChange(of:model.account?.uid){_,_ in text="";status=nil;requestID=UUID().uuidString.lowercased()}}
}

private struct DeveloperReport:Identifiable,Sendable{let id:String;let message:String;let version:String;let date:Date?;let status:String;let sender:String}
struct DeveloperInboxView:View{
 @EnvironmentObject var model:RotamModel
 @State private var rows:[DeveloperReport]=[]
 @State private var error:String?
 @State private var loading=true
 @State private var onlyNew=true
 @State private var deleting:DeveloperReport?
 @State private var listener:(any ListenerRegistration)?
 private var visible:[DeveloperReport]{rows.filter{!onlyNew || $0.status=="new"}}
 var body:some View{ScrollView{LazyVStack(alignment:.leading,spacing:16){
  Picker("",selection:$onlyNew){Text("Yeni · \(rows.filter{$0.status=="new"}.count)").tag(true);Text("Tümü · \(rows.count)").tag(false)}.pickerStyle(.segmented).frame(maxWidth:320)
  if loading{ProgressView()}
  if let error{Text(error).foregroundStyle(Brand.reviewNo)}
  if !loading,error==nil,visible.isEmpty{EmptyState(symbol:"tray",title:onlyNew ? "Yeni rapor yok":"Henüz rapor yok",detail:onlyNew ? "Hepsini okudun.":"Gönderilen sorunlar burada görünür.")}
  ForEach(visible){r in VStack(alignment:.leading,spacing:10){
   HStack(spacing:8){if r.status=="new"{Circle().fill(Brand.orange).frame(width:8,height:8)};Text([r.date?.formatted(date:.abbreviated,time:.shortened),r.version.isEmpty ? nil:"v"+r.version,"Gönderen "+r.sender].compactMap{$0}.joined(separator:" · ")).brandFont(13).foregroundStyle(Brand.muted)}
   Text(r.message).brandFont(17).textSelection(.enabled)
   HStack{
    Button(r.status=="new" ? "Okundu":"Yeni say"){mark(r,r.status=="new" ? "read":"new")}.buttonStyle(.borderless)
    Button("Kopyala"){UIPasteboard.general.string=r.message}.buttonStyle(.borderless)
    Spacer()
    Button("Sil",role:.destructive){deleting=r}.buttonStyle(.borderless)
   }.brandFont(14,weight:650)
  }.surfaceCard()}
  if onlyNew,visible.count>1{Button("Hepsini okundu say"){visible.forEach{mark($0,"read")}}.buttonStyle(.borderless)}
 }.padding(24)}.background(Brand.background).navigationTitle("Geliştirici gelen kutusu")
 .confirmationDialog("Rapor silinsin mi?",isPresented:Binding(get:{deleting != nil},set:{if !$0{deleting=nil}}),titleVisibility:.visible){
  Button("Sil",role:.destructive){if let d=deleting{Firestore.firestore().document(d.id).delete{e in if e != nil{Task{@MainActor in error="Rapor silinemedi."}}}};deleting=nil}
 }message:{Text("Bu işlem geri alınamaz.")}
 .task(id:model.account?.uid){listener?.remove();rows=[];guard model.account?.uid=="f3ojgRJrPGU7p8zTOO8Gytaun9f2"else{return};listener=Firestore.firestore().collectionGroup("bugReports").order(by:"createdAt",descending:true).limit(to:200).addSnapshotListener{ @Sendable snapshot,failure in
  let reports=(snapshot?.documents ?? []).map{r in DeveloperReport(id:r.reference.path,message:r.data()["message"] as? String ?? "",version:r.data()["version"] as? String ?? "",date:(r.data()["createdAt"] as? Timestamp)?.dateValue(),status:r.data()["status"] as? String ?? "new",sender:String((r.reference.parent.parent?.documentID ?? "").prefix(6)).uppercased())}
  let failed=failure != nil
  Task{@MainActor in guard model.account?.uid=="f3ojgRJrPGU7p8zTOO8Gytaun9f2" else{return};loading=false;error=failed ? "Gelen kutusuna bağlanılamadı. İnternet bağlantısını kontrol et.":nil;rows=reports}
 }}.onDisappear{listener?.remove();listener=nil;rows=[]}
 }
 private func mark(_ r:DeveloperReport,_ status:String){Firestore.firestore().document(r.id).updateData(["status":status]){e in if e != nil{Task{@MainActor in error="Durum güncellenemedi."}}}}
}
