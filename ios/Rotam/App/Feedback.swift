import SwiftUI
import AVFoundation
import WidgetKit

/// The Rotam sound kit. The same files ship on Android so every action sounds identical.
enum Sfx:String,CaseIterable{case tap,toggle,complete,delete,send,error,swoosh
 var volume:Float{switch self{case .complete,.delete:0.6;case .toggle,.error:0.55;case .swoosh:0.45;default:0.5}}
}
@MainActor final class Feedback {
 static let shared=Feedback()
 private var players:[Sfx:AVAudioPlayer]=[:]
 private var sessionReady=false
 /// Sound respects the silent switch (ambient category) and the user's setting; haptics follow their own toggle.
 func play(_ sfx:Sfx,_ values:[String:JSONValue]){
  if values["haptics"]?.boolean==true{
   switch sfx{
   case .complete,.send:UINotificationFeedbackGenerator().notificationOccurred(.success)
   case .error:UINotificationFeedbackGenerator().notificationOccurred(.error)
   case .delete:UIImpactFeedbackGenerator(style:.medium).impactOccurred()
   default:UIImpactFeedbackGenerator(style:.light).impactOccurred()
   }
  }
  guard values["ui_sounds"]?.boolean != false else{return}
  do{
   if !sessionReady{try AVAudioSession.sharedInstance().setCategory(.ambient,mode:.default,options:.mixWithOthers);sessionReady=true}
   if players[sfx]==nil,let url=Bundle.main.url(forResource:"rotam_"+sfx.rawValue,withExtension:"wav"){players[sfx]=try AVAudioPlayer(contentsOf:url);players[sfx]?.prepareToPlay()}
   guard let p=players[sfx] else{return}
   p.volume=sfx.volume;p.currentTime=0;p.play()
  }catch{/* Feedback must not change a successful persistence result. */}
 }
 func success(_ values:[String:JSONValue]){play(.complete,values)}
}
extension RotamModel {
 func publishWidgets()async{
  #if DEBUG
  if ProcessInfo.processInfo.arguments.contains("-ui-testing") || Bundle.main.object(forInfoDictionaryKey:"RotamLocalPreview") as? Bool == true { return }
  #endif
  guard let directory=FileManager.default.containerURL(forSecurityApplicationGroupIdentifier:"group.com.rota.app")else{return}
  let day=PlanDates.key(Date()),today=plans.filter{$0.date==day}
  var snapshot=WidgetSnapshot(day:day,completed:today.filter(\.completed).count,total:today.count,plans:Array(today.filter{!$0.completed && !$0.skipped}.prefix(5)).map(WidgetPlan.init))
  snapshot.nightAppearance = defaults.bool(forKey: "nightAppearance")
  #if targetEnvironment(macCatalyst)
  snapshot.dayCounts = Dictionary(grouping: plans, by: \.date).mapValues(\.count)
  let extra = plans.filter { $0.seriesUID == nil && $0.metadata["goalEntry"]?.string == nil }
  snapshot.calendarCounts = Dictionary(grouping: extra, by: \.date).mapValues(\.count)
  if let next = plans.first(where: { $0.date >= day && !$0.completed && !$0.skipped && !$0.awaiting() }) {
   snapshot.nextDay = next.date
   snapshot.nextPlan = WidgetPlan(next)
  }
  #endif
  do{
   try FileManager.default.createDirectory(at:directory,withIntermediateDirectories:true)
   try JSONEncoder().encode(snapshot).write(to:directory.appendingPathComponent("widget.json"),options:[.atomic,.completeFileProtectionUntilFirstUserAuthentication])
   WidgetCenter.shared.reloadAllTimelines()
  }catch{self.error="Widget güncellenemedi. \(error.localizedDescription)"}
 }
}
