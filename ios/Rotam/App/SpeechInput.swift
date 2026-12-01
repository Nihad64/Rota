import Foundation
import AVFoundation
import Combine
@preconcurrency import Speech

/// Permission and audio callbacks may run on arbitrary queues. Only Sendable values
/// cross back to the main actor; a session ID rejects late callbacks after cancel.
@MainActor final class SpeechInput:ObservableObject {
 static weak var current:SpeechInput?
 @Published private(set) var recording=false
 @Published private(set) var preparing=false
 @Published private(set) var finishing=false
 @Published private(set) var level:Float=0
 @Published private(set) var seconds=0
 @Published var error:String?
 @Published private(set) var permissionDenied=false
 var busy:Bool{preparing || recording || finishing}
 private var session:UUID?
 private var engine:AVAudioEngine?
 private var request:SFSpeechAudioBufferRecognitionRequest?
 private var task:SFSpeechRecognitionTask?
 private var clock:Task<Void,Never>?
 private var finishTimeout:Task<Void,Never>?
 private var hasTap=false
 private var heardText=false
 private var audioSessionActive=false
 private var continuousCapture=false
 private var restartTask:Task<Void,Never>?
 private var latestTranscript=""
 private var transientFailures=0
 private var lastCallback:Date=Date()


 func start(continuous:Bool=false,prefix:String="",update:@escaping @MainActor @Sendable (String)->Void)async {
  guard !busy else{return}
  stop();continuousCapture=continuous;latestTranscript=prefix;error=nil;permissionDenied=false
  MessageReader.current?.stop();Self.current?.stop();Self.current=self
  let id=UUID();session=id;preparing=true
  let status=await withCheckedContinuation{continuation in
   SFSpeechRecognizer.requestAuthorization{ @Sendable status in continuation.resume(returning:status) }
  }
  guard session==id else{return}
  guard status == .authorized else{
   stop();permissionDenied=true
   error=status == .restricted ? "Bu Mac’te konuşma tanıma kısıtlanmış. Yazarak devam edebilirsin.":"Konuşma tanıma izni kapalı. Sistem Ayarları > Gizlilik ve Güvenlik > Konuşma Tanıma bölümünden Rotam’ı açabilirsin."
   return
  }
  let microphone=await AVAudioApplication.requestRecordPermission()
  guard session==id else{return}
  guard microphone else{stop();permissionDenied=true;error="Mikrofon izni kapalı. Sistem Ayarları > Gizlilik ve Güvenlik > Mikrofon bölümünden Rotam’ı açabilirsin.";return}
  guard let recognizer=SFSpeechRecognizer(locale:Locale(identifier:"tr-TR")),recognizer.isAvailable else{stop();error="Türkçe konuşma tanıma şu an kullanılamıyor. İnternet bağlantını kontrol edip yeniden dene.";return}
  guard AVCaptureDevice.default(for:.audio) != nil else{stop();error="Mikrofon bulunamadı. Bir mikrofon bağlayıp yeniden dene.";return}
  do{
   try AVAudioSession.sharedInstance().setCategory(.playAndRecord,mode:.measurement,options:[.duckOthers,.defaultToSpeaker])
   try AVAudioSession.sharedInstance().setActive(true)
   audioSessionActive=true
   let source=AVAudioEngine(),req=SFSpeechAudioBufferRecognitionRequest()
   req.shouldReportPartialResults=true;req.taskHint = .dictation
   let node=source.inputNode,format=node.inputFormat(forBus:0)
   guard format.sampleRate>0,format.channelCount>0 else{stop();error="Mikrofonun ses biçimi kullanılamıyor. Ses giriş aygıtını kontrol edip yeniden dene.";return}
   engine=source;request=req
   node.installTap(onBus:0,bufferSize:1024,format:format){ @Sendable [weak self] buffer,_ in
    req.append(buffer)
    let samples=buffer.floatChannelData?[0],count=Int(buffer.frameLength)
    var sum:Float=0
    if let samples,count>0{for index in 0..<count{sum+=samples[index]*samples[index]}}
    let volume=count>0 ? min(1,sqrt(sum/Float(count))*8):0
    Task{@MainActor [weak self] in guard self?.session==id,self?.recording==true else{return};self?.level=volume}
   }
   hasTap=true
   task=recognizer.recognitionTask(with:req){ @Sendable [weak self] result,failure in
    let text=result?.bestTranscription.formattedString,final=result?.isFinal==true
    let failed=failure != nil
    let failureCode=(failure as NSError?)?.code
    Task{@MainActor [weak self] in
     guard let self,self.session==id else{return}
     if let text,!text.isEmpty{self.heardText=true;self.latestTranscript=[prefix,text].filter{!$0.isEmpty}.joined(separator:" ");update(self.latestTranscript)}
     if final || failed{
      if self.continuousCapture{
       if final || self.heardText || [1110,203,216].contains(failureCode ?? 0){self.transientFailures=0}else{self.transientFailures+=1}
       if self.transientFailures<=3{self.restartCapture(update:update);return}
       self.stop();self.error="Ses bağlantısı kesildi. Metnin korundu; yeniden dinleyebilir veya yazabilirsin.";return
      }
      let heard=self.heardText;self.stop()
      if !heard{self.error="Ses algılanmadı. Mikrofona yakın konuşup yeniden dene; yazdığın metin korundu."}
      else if failed && !final{self.error="Ses tanıma durdu. Çevrilen metin korundu; düzenleyip gönderebilirsin."}
     }
    }
   }
   source.prepare();try source.start();preparing=false;recording=true
   clock=Task{@MainActor [weak self] in
    while !Task.isCancelled{
     do{try await Task.sleep(for:.seconds(1))}catch{return}
     guard let self,self.session==id,self.recording else{return}
     self.seconds+=1
     if self.seconds>=55{if self.continuousCapture{self.restartCapture(update:update)}else{self.finish()};return}
    }
   }
  }catch{stop();self.error="Mikrofon başlatılamadı. Sistem ses girişini kontrol edip yeniden dene; yazdığın metin korundu."}
 }

 private func restartCapture(update:@escaping @MainActor @Sendable (String)->Void){
  let prefix=latestTranscript
  stop();preparing=true
  restartTask=Task{@MainActor [weak self] in
   do{try await Task.sleep(for:.milliseconds(400))}catch{return}
   guard let self,!Task.isCancelled else{return}
   self.preparing=false;self.restartTask=nil;await self.start(continuous:true,prefix:prefix,update:update)
  }
 }
 /// End audio first, then allow the recognizer to deliver its final words.
 func finish(){
  guard recording,let id=session else{return}
  continuousCapture=false
  releaseMicrophone();recording=false;finishing=true;clock?.cancel();clock=nil
  request?.endAudio();task?.finish()
  finishTimeout=Task{@MainActor [weak self] in
   do{try await Task.sleep(for:.seconds(4))}catch{return}
   guard let self,self.session==id else{return}
   let heard=self.heardText;self.stop()
   if !heard{self.error="Ses algılanmadı. Yeniden deneyebilir veya planını yazabilirsin."}
  }
 }
 func stop(){
  continuousCapture=false;restartTask?.cancel();restartTask=nil
  if Self.current===self{Self.current=nil}
  session=nil;clock?.cancel();clock=nil;finishTimeout?.cancel();finishTimeout=nil
  releaseMicrophone();request?.endAudio();task?.cancel();task=nil;request=nil
  preparing=false;recording=false;finishing=false;level=0;seconds=0;heardText=false
 }
 private func releaseMicrophone(){
  engine?.stop()
  if hasTap{engine?.inputNode.removeTap(onBus:0);hasTap=false}
  engine=nil
  if audioSessionActive{audioSessionActive=false;try? AVAudioSession.sharedInstance().setActive(false,options:.notifyOthersOnDeactivation)}
 }
}
