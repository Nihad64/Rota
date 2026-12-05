import SwiftUI

struct VoiceSettingsView:View {
 @EnvironmentObject var model:RotamModel
 @AppStorage("aiVoice") private var voice="Kore"
 @StateObject private var reader=MessageReader()
 @State private var sample=AiMessage(user:false,text:"Günaydın. Bugünkü planlarına birlikte bakalım.")
 var body:some View{ScrollView{VStack(alignment:.leading,spacing:24){
  VStack(alignment:.leading,spacing:16){
   Label("Rotam’ın sesi",systemImage:"speaker.wave.2").brandFont(26,weight:800)
   Text("Yanıtları sana uygun sesle dinle.").brandFont(16).foregroundStyle(Brand.muted)
   Picker("AI sesi",selection:$voice){Text("Kore · Dengeli").tag("Kore");Text("Puck · Canlı").tag("Puck");Text("Aoede · Yumuşak").tag("Aoede")}
   Button{reader.toggle(sample,voice:voice,gateway:model.gateway,owner:model.account?.uid)}label:{HStack{if reader.preparing{ProgressView().controlSize(.small)};Text(reader.active==nil ? "Sesi dene":reader.preparing ? "Hazırlanıyor… Durdur":"Örneği durdur")}}.buttonStyle(QuietButton())
   if let notice=reader.notice{Text(notice).brandFont(14).foregroundStyle(Brand.muted)}
   if let error=reader.error{Label(error,systemImage:"exclamationmark.circle").brandFont(14)}
  }.surfaceCard()
  VStack(alignment:.leading,spacing:14){
   Label("Planını sesle anlat",systemImage:"mic").brandFont(21,weight:750)
   Text("Plan ekle ekranındaki mikrofona bas. Konuşurken metni gör; Bitir’e basınca kontrol edip gönder. Önceden yazdığın metin korunur. Planlar yalnız Onayla ve ekle ile kaydedilir.").brandFont(16)
   Text("Mikrofon yalnız kayıt sırasında açıktır. En fazla 60 saniye dinlenir. Apple’ın konuşma tanıması için mikrofon ve konuşma tanıma izinleri gerekir.").brandFont(14).foregroundStyle(Brand.muted)
  }.surfaceCard()
  VStack(alignment:.leading,spacing:16){Toggle("Kısa onay sesi",isOn:preference("ui_sounds"));Toggle("Dokunsal geri bildirim",isOn:preference("haptics"));Toggle("Animasyonlar",isOn:preference("animations"))}.surfaceCard()
  Text("Gemini sesinde yalnız okunacak yanıt Google’a gönderilir. Ses seçimin bu cihazda saklanır; plan eşitlemesiyle taşınmaz.").brandFont(14).foregroundStyle(Brand.muted)
  if model.account==nil{GoogleAccountButton()}
 }.padding(24).frame(maxWidth:760)}.background(Brand.background).navigationTitle("Ses ve hareket")
 .onChange(of:voice){_,_ in reader.clear()}
 .onChange(of:model.account?.uid){_,_ in reader.clear()}
 .onDisappear{reader.stop()}
 }
 private func preference(_ key:String)->Binding<Bool>{Binding(get:{model.prefValues[key]?.boolean ?? false},set:{model.setPreference(key,.bool($0))})}
}
