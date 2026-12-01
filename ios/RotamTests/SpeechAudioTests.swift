import XCTest
#if canImport(RotamDomain)
@testable import RotamDomain
#else
@testable import Rotam
#endif

@MainActor final class SpeechAudioTests:XCTestCase {
 func testRawAudioBecomesPlayableWAV()throws{
  let pcm=Data([0,0,255,127,0,128,0,0])
  let wave=try SpeechAudio.playable(pcm,mimeType:"audio/L16; rate=24000; channels=1")
  XCTAssertEqual(wave.count,44+pcm.count)
  XCTAssertEqual(String(decoding:wave.prefix(4),as:UTF8.self),"RIFF")
  XCTAssertEqual(Array(wave[24..<28]),[192,93,0,0])
  XCTAssertEqual(Array(wave[28..<32]),[128,187,0,0])
  XCTAssertEqual(wave.suffix(pcm.count),pcm)
  XCTAssertEqual(try SpeechAudio.playable(wave,mimeType:"audio/wav"),wave)
 }
 func testInvalidResponsesCannotBePlayed(){
  XCTAssertThrowsError(try SpeechAudio.playable(Data(),mimeType:"audio/l16"))
  XCTAssertThrowsError(try SpeechAudio.playable(Data([0]),mimeType:"audio/l16"))
  XCTAssertThrowsError(try SpeechAudio.playable(Data([0,0]),mimeType:"audio/l16;rate=0"))
  XCTAssertThrowsError(try SpeechAudio.playable(Data([0,0]),mimeType:"text/plain"))
  XCTAssertThrowsError(try SpeechAudio.playable(Data([0,0]),mimeType:"audio/l16;channels=2"))
 }
}
