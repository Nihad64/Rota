import SwiftUI

struct GoalCreationView:View {
 @EnvironmentObject var model:RotamModel
 @Environment(\.dismiss) private var dismiss
 let onSaved:(String)->Void
 var existing:WireRecord?=nil
 var initialDraft:GoalDraft?=nil
 @Environment(\.scenePhase) private var scene
 @StateObject private var speech=SpeechInput()
 @State private var prefix=""
 @State private var loaded=false
 @State private var mode="ai"
 @State private var request=""
 @State private var conversation=""
 @State private var draft:GoalDraft?
 @State private var working=false
 @State private var error:String?
 @State private var routines:Set<String>=[]
 @State private var scheduled:[String:String]=[:]
 var body:some View{
  if mode=="manual"{MacGoalEditor(record:nil,onSaved:onSaved)}
  else{NavigationStack{ScrollView{VStack(alignment:.leading,spacing:20){
   if mode=="choose"{Text("Bir fikirle başla, ayrıntıları sonra ekle.").brandFont(18).foregroundStyle(Brand.muted);Button("Rotam AI ile oluştur"){mode="ai"}.buttonStyle(PrimaryButton());Button("Kendim oluşturacağım"){mode="manual"}.buttonStyle(QuietButton())}
   else if let draft,!draft.rows("goals").isEmpty{preview(draft)}
   else{
    if let question=draft?.fields["question"]?.string,!question.isEmpty{Text(question).brandFont(18,weight:700)}
    if conversation.isEmpty{VStack(alignment:.leading,spacing:16){Image(systemName:"flag").font(.title).foregroundStyle(Brand.orange);Text("Neye ulaşmak istiyorsun?").brandFont(30,weight:800);Text("Hedefini, nerede olduğunu ve günlük ritmini anlat.").brandFont(17).foregroundStyle(Brand.muted)}.surfaceCard()}
    HStack(alignment:.bottom){TextField("Yaz veya söyle…",text:$request,axis:.vertical).lineLimit(2...6).brandFont(17).padding(16).background(Brand.surface,in:RoundedRectangle(cornerRadius:20)).accessibilityIdentifier("goal-ai-request");Button{if speech.recording{speech.finish()}else{prefix=request;Task{await speech.start(continuous:true){heard in request=[prefix,heard].filter{!$0.isEmpty}.joined(separator:" ")}}}}label:{Image(systemName:speech.recording ? "stop.fill":"mic").frame(width:48,height:48).background(Brand.action.opacity(0.18),in:Circle())}.accessibilityLabel(speech.recording ? "Dinlemeyi bitir":"Hedefini sesle anlat")}
    if let error=speech.error{Text(error).brandFont(13).foregroundStyle(Brand.muted)}
    if working{ProgressView("Yol haritan hazırlanıyor…")}
    Button("Taslak hazırla",action:generate).buttonStyle(PrimaryButton()).disabled(working||speech.busy||request.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty)
    Button("Kendim oluşturacağım"){mode="manual"}.buttonStyle(QuietButton()).disabled(working)
   }
   if let error{Text(error).brandFont(15).foregroundStyle(.red).textSelection(.enabled)}
  }.padding(28)}.background(Brand.background).navigationTitle("Hedef ekle")
   .toolbar{ToolbarItem(placement:.topBarTrailing){Button("Kendin oluştur"){mode="manual"}.disabled(working)};ToolbarItem(placement:.cancellationAction){Button("Vazgeç"){dismiss()}.disabled(working)}}
  }.frame(minWidth:360,idealWidth:580,minHeight:440).onDisappear{speech.stop()}.onChange(of:scene){_,phase in if phase != .active{speech.stop()}}.onAppear{if !loaded{loaded=true;if let initialDraft{draft=initialDraft;mode="ai"}else if existing != nil{mode="ai"}}}}
 }
 private func generate(){speech.stop();Task{
  guard let owner=model.account?.uid else{error="Rotam AI için hesabınla giriş yap. Elle oluşturma çevrimdışıyken de kullanılabilir.";return}
  working=true;error=nil;defer{working=false}
  do{
   var facts=""
   if let existing {
    let steps=model.goalPresentation.byUID[existing.uid]?.steps ?? []
    let bodies=steps.map{ $0.body }.joined(separator:";")
    facts="Seçilen hedefin yol haritasına yalnız yeni yararlı adım ve isteğe bağlı rutin öner. Mevcut işleri silme/çoğaltma, ana hedefin mode/unit alanlarını koru. Mevcut veri: "
    facts += existing.body
    facts += "; adımlar: " + bodies + "\n"
   }
   let text=facts+conversation+"\n"+request
   draft=try await model.gateway.goalDraft(text,plans:model.plans,owner:owner)
   conversation=text+"\n"+(draft?.fields["question"]?.string ?? "")
   routines=[];scheduled=[:]
  }catch{self.error=model.friendly(error)}
 }}
 @ViewBuilder private func preview(_ draft:GoalDraft)->some View{
  Text("Taslak · henüz kaydedilmedi").brandFont(14).foregroundStyle(Brand.muted)
  ForEach(draft.rows("goals").indices,id:\.self){i in
   VStack(alignment:.leading,spacing:10){Text(draft.rows("goals")[i]["parentId"]?.string==nil ? "Ana hedef":"Alt hedef").brandFont(13,weight:700).foregroundStyle(Brand.muted)
    TextField("Hedef adı",text:binding("goals",i,"title")).textFieldStyle(.roundedBorder)
    if draft.rows("goals")[i]["mode"]?.string != "steps"{HStack{TextField("Hedef miktarı",text:numberBinding("goals",i,"target")).textFieldStyle(.roundedBorder);TextField("Birim",text:binding("goals",i,"unit")).textFieldStyle(.roundedBorder)}}
    DisclosureGroup("Tarih"){TextField("Bitiş tarihi · YYYY-MM-DD",text:binding("goals",i,"deadline")).textFieldStyle(.roundedBorder)}
    if draft.rows("goals")[i]["parentId"]?.string != nil{Button("Alt hedefi kaldır"){guard var d=self.draft,let id=d.rows("goals")[i]["id"]?.string else{return};d.removeGoal(id);self.draft=d}.buttonStyle(QuietButton())}
   }
  }
  Button("Alt hedef ekle"){guard var d=self.draft,let root=d.rows("goals").first(where:{$0["parentId"]?.string==nil})?["id"]else{return};var rows=d.rows("goals");rows.append(["id":.string(UUID().uuidString.lowercased()),"parentId":root,"title":.string("Yeni alt hedef"),"mode":.string("steps"),"target":.integer(1),"unit":.string("adım"),"period":.string("weekly"),"deadline":.string(""),"reason":.string("")]);d.fields["goals"] = .array(rows.map(JSONValue.object));self.draft=d}.buttonStyle(QuietButton())
  ForEach(draft.rows("goals").indices,id:\.self){i in if draft.rows("goals")[i]["mode"]?.string=="amount"{TextField("Şu anki miktar · \(draft.rows("goals")[i]["unit"]?.string ?? "")",text:numberBinding("goals",i,"current")).textFieldStyle(.roundedBorder);TextField("Her gün · \(draft.rows("goals")[i]["unit"]?.string ?? "")",text:numberBinding("goals",i,"dailyTarget")).textFieldStyle(.roundedBorder)}}
  if !draft.rows("steps").isEmpty{Text("Adımlar").brandFont(22,weight:750)}
  ForEach(draft.rows("steps").indices,id:\.self){i in stepPreview(i,draft)}
  Button("Adım ekle"){guard var d=self.draft,let gid=d.rows("goals").first?["id"]else{return};var rows=d.rows("steps");rows.append(["id":.string(UUID().uuidString.lowercased()),"goalId":gid,"title":.string("Yeni adım"),"minutes":.integer(0),"dependsOn":.array([])]);d.fields["steps"] = .array(rows.map(JSONValue.object));self.draft=d}.buttonStyle(QuietButton())
  if !draft.rows("routines").isEmpty{Text("Önerilen rutinler").brandFont(22,weight:750);ForEach(draft.rows("routines"),id:\.self){r in let id=r["id"]?.string ?? "";Toggle(r["title"]?.string ?? "Rutin",isOn:Binding(get:{routines.contains(id)},set:{if $0{routines.insert(id)}else{routines.remove(id)}})).tint(Brand.amber)}}
  Button(working ? "Kaydediliyor…":"Hedefi kaydet"){approve(draft)}.buttonStyle(PrimaryButton()).disabled(working)
  Button("İsteği yeniden düzenle"){self.draft=nil}.buttonStyle(QuietButton()).disabled(working)
 }
 private func stepPreview(_ i:Int,_ d:GoalDraft)->some View{
  let id=d.rows("steps")[i]["id"]?.string ?? ""
  return VStack(alignment:.leading,spacing:8){Picker("Bağlı hedef",selection:binding("steps",i,"goalId")){ForEach(d.rows("goals"),id:\.self){g in Text(g["title"]?.string ?? "Hedef").tag(g["id"]?.string ?? "")}}.pickerStyle(.menu)
   TextField("Adım",text:binding("steps",i,"title")).textFieldStyle(.roundedBorder)
   HStack{Toggle("Bugün’e al",isOn:Binding(get:{scheduled[id] != nil},set:{scheduled[id]=$0 ? PlanDates.key(Date()):nil})).tint(Brand.amber);Spacer();Button("Kaldır"){guard var draft=self.draft else{return};var rows=draft.rows("steps").filter{$0["id"]?.string != id};for n in rows.indices{rows[n]["dependsOn"] = .array(GoalGraph.strings(rows[n],"dependsOn").filter{$0 != id}.map(JSONValue.string))};draft.fields["steps"] = .array(rows.map(JSONValue.object));self.draft=draft;scheduled.removeValue(forKey:id)}}
   if scheduled[id] != nil{TextField("Plan günü · YYYY-MM-DD",text:Binding(get:{scheduled[id] ?? ""},set:{scheduled[id]=$0})).textFieldStyle(.roundedBorder)}
  }.disabled(working)
 }
 private func binding(_ key:String,_ i:Int,_ field:String)->Binding<String>{Binding(get:{draft?.rows(key).indices.contains(i)==true ? draft?.rows(key)[i][field]?.string ?? "":""},set:{value in guard var d=draft else{return};var rows=d.rows(key);guard rows.indices.contains(i)else{return};rows[i][field] = .string(value);if key=="steps",field=="goalId"{rows[i]["dependsOn"] = .array([])};d.fields[key] = .array(rows.map(JSONValue.object));draft=d})}
 private func numberBinding(_ key:String,_ i:Int,_ field:String)->Binding<String>{Binding(get:{draft.map{GoalTracking.number(GoalTracking.numeric($0.rows(key)[i][field]))} ?? ""},set:{value in guard var d=draft else{return};var rows=d.rows(key);rows[i][field] = .integer(Int64(value) ?? 0);d.fields[key] = .array(rows.map(JSONValue.object));draft=d})}
 private func approve(_ draft:GoalDraft){Task{working=true;error=nil;defer{working=false};do{var uid:String?;let saved=await model.goalAction{uid=try await $0.approveGoalDraft(draft,routines:routines,scheduled:scheduled.filter{item in draft.rows("steps").contains{$0["id"]?.string==item.key}},existing:existing)};if saved,let uid{onSaved(uid);dismiss()}else{error=model.error}}}}
}
