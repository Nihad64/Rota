import Foundation
import Combine
import AVFoundation

@MainActor final class MessageReader:NSObject,ObservableObject,AVAudioPlayerDelegate {
 static weak var current:MessageReader?
 @Published private(set) var active:UUID?
 @Published private(set) var preparing=false
 @Published private(set) var notice:String?
 @Published var error:String?
 private var loading:Task<Void,Never>?
 private var player:AVAudioPlayer?
 private let cache=NSCache<NSString,NSData>()
 override init(){super.init();cache.totalCostLimit=3*1024*1024}
 func stop(){
  let ownsAudio=Self.current===self
  if ownsAudio{Self.current=nil}
  active=nil;preparing=false;loading?.cancel();loading=nil
  player?.stop();player=nil
  if ownsAudio{try? AVAudioSession.sharedInstance().setActive(false,options:.notifyOthersOnDeactivation)}
 }
 func clear(){stop();cache.removeAllObjects();notice=nil;error=nil}
 func toggle(_ message:AiMessage,voice:String,gateway:FirebaseGateway,owner:String?){
  let same=active==message.id;stop();notice=nil;error=nil
  guard !same else{return}
  Self.current?.stop();SpeechInput.current?.stop();Self.current=self
  active=message.id
  guard let owner else{stop();error="Rotam AI sesi için Google hesabınla giriş yap.";return}
  preparing=true
  loading=Task{@MainActor [weak self] in
   guard let self else{return}
   do{
    let key=(owner+"|"+voice+"|"+message.text) as NSString
    let data:Data
    if let saved=self.cache.object(forKey:key){data=saved as Data}
    else{data=try await gateway.synthesize(message.text,voice:voice,owner:owner);self.cache.setObject(data as NSData,forKey:key,cost:data.count)}
    try Task.checkCancellation()
    guard self.active==message.id else{return}
    try AVAudioSession.sharedInstance().setCategory(.playback,mode:.spokenAudio,options:.duckOthers)
    try AVAudioSession.sharedInstance().setActive(true)
    let player=try AVAudioPlayer(data:data);player.delegate=self
    guard player.prepareToPlay(),player.play() else{throw RotamDataError.invalid("Ses oynatılamadı.")}
    self.player=player;self.preparing=false
   }catch is CancellationError{
    // A newer playback or microphone session owns the audio now.
   }catch{
    guard !Task.isCancelled,self.active==message.id else{return}
    self.stop();self.error="Rotam AI sesi açılamadı. Bağlantını kontrol edip tekrar deneyebilir veya başka bir ses seçebilirsin."
   }
  }
 }
 nonisolated func audioPlayerDidFinishPlaying(_ player:AVAudioPlayer,successfully flag:Bool){
  let id=ObjectIdentifier(player)
  Task{@MainActor [weak self] in guard let self,let current=self.player,ObjectIdentifier(current)==id else{return};self.stop();if !flag{self.error="Ses tamamlanamadı. Yeniden deneyebilirsin."}}
 }
 nonisolated func audioPlayerDecodeErrorDidOccur(_ player:AVAudioPlayer,error:Error?){
  let id=ObjectIdentifier(player)
  Task{@MainActor [weak self] in guard let self,let current=self.player,ObjectIdentifier(current)==id else{return};self.stop();self.error="Ses verisi okunamadı. Yeniden deneyebilirsin."}
 }
}
