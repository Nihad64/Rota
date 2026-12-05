import Foundation
public enum InputBounds {
 public static func json(_ data:Data,limit:Int=20*1024*1024)throws{
  guard data.count<=limit else{throw RotamDataError.invalid("JSON boyut sınırını aşıyor.")}
  var depth=0,containers=0;var quoted=false,escaped=false
  for c in data{if quoted{if escaped{escaped=false}else if c==92{escaped=true}else if c==34{quoted=false}}else if c==34{quoted=true}else if c==91 || c==123{depth+=1;containers+=1;guard depth<=64,containers<=250000 else{throw RotamDataError.invalid("JSON iç içe sınırını aşıyor.")}}else if c==93 || c==125{depth-=1}}
 }
}
