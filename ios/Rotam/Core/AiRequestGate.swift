import Foundation
/// UI burst control, not a substitute for server-enforced authentication and quotas.
public struct AiRequestGate:Sendable {
 private var starts:[String:[Double]]=[:]
 public init(){}
 public mutating func admit(owner:String,kind:String,now:Double=ProcessInfo.processInfo.systemUptime)throws{
  guard !owner.isEmpty else{throw RotamDataError.invalid("Giriş gerekli.")}
  let key=owner+":"+kind;var rows=(starts[key] ?? []).filter{now-$0<60}
  guard rows.count<(kind=="category" ? 18:12),rows.last.map({now-$0>=(kind=="category" ? 0.6:0.9)}) ?? true else{throw RotamDataError.invalid("Çok hızlı istek gönderildi. Biraz sonra yeniden dene.")}
  rows.append(now);starts[key]=rows;if starts.count>12,let old=starts.keys.first(where:{$0 != key}){starts.removeValue(forKey:old)}
 }
}
