import SwiftUI
import AVFoundation
import WidgetKit

@MainActor final class Feedback {
 static let shared=Feedback()
 private var player:AVAudioPlayer?
 func success(_ values:[String:JSONValue]){
  if values["haptics"]?.boolean==true{UINotificationFeedbackGenerator().notificationOccurred(.success)}
  guard values["ui_sounds"]?.boolean==true,let url=Bundle.main.url(forResource:"rotam_success",withExtension:"wav")else{return}
  do{try AVAudioSession.sharedInstance().setCategory(.ambient,mode:.default,options:.mixWithOthers);player=try AVAudioPlayer(contentsOf:url);player?.volume=0.3;player?.play()}catch{/* Feedback must not change a successful persistence result. */}
 }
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
