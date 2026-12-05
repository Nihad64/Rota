import Foundation
public enum DatasetPolicy {
 public static func allowed(bound:String?,active:String?)->Bool{bound==nil || bound==active}
}
