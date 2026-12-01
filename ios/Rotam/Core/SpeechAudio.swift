import Foundation

/// Gemini may return a WAV container or headerless little-endian PCM.
public enum SpeechAudio {
 public static func playable(_ data:Data,mimeType:String)throws->Data{
  guard !data.isEmpty,data.count<=20*1024*1024 else{throw RotamDataError.invalid("Ses yanıtı boş veya çok büyük.")}
  if data.count>=44,data.prefix(4)==Data("RIFF".utf8),data.dropFirst(8).prefix(4)==Data("WAVE".utf8){return data}
  let type=mimeType.lowercased().replacingOccurrences(of:" ",with:"")
  guard type.hasPrefix("audio/l16") || type.hasPrefix("audio/pcm") else{throw RotamDataError.invalid("Ses biçimi desteklenmiyor.")}
  func parameter(_ key:String,default fallback:Int)->Int?{
   guard let value=type.split(separator:";").first(where:{$0.hasPrefix(key+"=")})?.split(separator:"=",maxSplits:1).last else{return fallback}
   return Int(value)
  }
  guard let rate=parameter("rate",default:24000),(8000...96000).contains(rate),
   let channels=parameter("channels",default:1),(1...2).contains(channels),data.count%(channels*2)==0 else{throw RotamDataError.invalid("Ses verisi geçerli değil.")}
  var output=Data("RIFF".utf8)
  func number<T:FixedWidthInteger>(_ value:T){var little=value.littleEndian;withUnsafeBytes(of:&little){output.append(contentsOf:$0)}}
  number(UInt32(data.count+36));output.append(Data("WAVEfmt ".utf8));number(UInt32(16))
  number(UInt16(1));number(UInt16(channels));number(UInt32(rate));number(UInt32(rate*channels*2))
  number(UInt16(channels*2));number(UInt16(16));output.append(Data("data".utf8));number(UInt32(data.count));output.append(data)
  return output
 }
}
