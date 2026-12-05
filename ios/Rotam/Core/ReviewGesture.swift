import Foundation
public enum ReviewGesture {
 public enum Direction {case right,left,down,rejected}
 public static func direction(x:Double,y:Double)->Direction?{
  if max(abs(x),abs(y))<12{return nil}
  if y<0 && abs(y)>abs(x)*1.35{return .rejected}
  if abs(x)>abs(y)*1.35{return x>0 ? .right:.left}
  if y>abs(x)*1.35{return .down}
  return max(abs(x),abs(y))>=30 ? .rejected:nil
 }
 public static func travel(_ d:Direction?,x:Double,y:Double)->Double{{let distance=max(0,d == .right ? x:d == .left ? -x:d == .down ? y:0);return distance<=92 ? distance:92+28*(1-exp(-(distance-92)/56))}()}
 public static func commits(_ d:Direction?,x:Double,y:Double)->Bool{travel(d,x:x,y:y)>=92}
}
