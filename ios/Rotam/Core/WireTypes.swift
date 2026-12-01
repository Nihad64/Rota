import Foundation

public enum RotamDataError:LocalizedError,Sendable {
 case invalid(String)
 public var errorDescription:String?{switch self{case .invalid(let message):return message}}
}
public enum JSONValue:Codable,Hashable,Sendable {
 case object([String:JSONValue]),array([JSONValue]),string(String),integer(Int64),number(Double),bool(Bool),null
 public init(from decoder:any Decoder)throws{
  let c=try decoder.singleValueContainer()
  if c.decodeNil(){self = .null}
  else if let b=try? c.decode(Bool.self){self = .bool(b)}
  else if let n=try? c.decode(Int64.self){self = .integer(n)}
  else if let n=try? c.decode(Double.self),n.isFinite{self = .number(n)}
  else if let s=try? c.decode(String.self){self = .string(s)}
  else if let a=try? c.decode([JSONValue].self){self = .array(a)}
  else{self = .object(try c.decode([String:JSONValue].self))}
 }
 public func encode(to encoder:any Encoder)throws{
  var c=encoder.singleValueContainer()
  switch self{case .null:try c.encodeNil();case .bool(let b):try c.encode(b);case .integer(let n):try c.encode(n);case .number(let n):try c.encode(n);case .string(let s):try c.encode(s);case .array(let a):try c.encode(a);case .object(let d):try c.encode(d)}
 }
 public var string:String?{if case .string(let s)=self{return s};return nil}
 public var integer:Int64?{if case .integer(let n)=self{return n};return nil}
 public var boolean:Bool?{if case .bool(let b)=self{return b};return nil}
 public var fields:[String:JSONValue]?{if case .object(let d)=self{return d};return nil}
 public var items:[JSONValue]?{if case .array(let a)=self{return a};return nil}
 public static func parse(_ text:String)throws->JSONValue{try InputBounds.json(Data(text.utf8));return try JSONDecoder().decode(JSONValue.self,from:Data(text.utf8))}
 public func canonical()throws->String{
  switch self{
  case .object(let d):return "{"+(try d.keys.sorted().map{try JSONValue.string($0).canonical()+":"+d[$0]!.canonical()}).joined(separator:",")+"}"
  case .array(let a):return "["+(try a.map{try $0.canonical()}).joined(separator:",")+"]"
  default:let e=JSONEncoder();return String(decoding:try e.encode(self),as:UTF8.self)
  }
 }
}
public enum WireKind:String,Codable,Sendable,CaseIterable{case goalStep="GOAL_STEP",goalLog="GOAL_LOG",plan="PLAN",series="SERIES",goal="GOAL",memory="MEMORY",preference="PREFERENCE"}
public struct WireKey:Hashable,Codable,Sendable {public let kind:WireKind;public let uid:String;public init(_ kind:WireKind,_ uid:String){self.kind=kind;self.uid=uid}}
public struct WireRecord:Hashable,Codable,Sendable {
 public let kind:WireKind;public let uid:String;public let body:String
 public var key:WireKey{WireKey(kind,uid)}
 public init(kind:WireKind,uid:String,body:String)throws{
  guard !uid.isEmpty,uid.utf16.count<=512,body.utf8.count<=256*1024,let d=try JSONValue.parse(body).fields,d["uid"]?.string==uid else{throw RotamDataError.invalid("Kayıt kimliği veya biçimi doğrulanamadı.")}
  self.kind=kind;self.uid=uid;self.body=body
 }
 public init(kind:WireKind,fields:[String:JSONValue])throws{
  var normalized=fields
  let nullable:Set<String>=kind == .plan ? ["startTime","endTime","endDate","reminderTime","repeatUntil","originalDate","goalUid","seriesUid"]:kind == .series ? ["untilDate"]:[]
  for key in nullable where normalized[key] == .null{normalized.removeValue(forKey:key)}
  try self.init(kind:kind,uid:normalized["uid"]?.string ?? "",body:JSONValue.object(normalized).canonical())
 }
 public func fields()throws->[String:JSONValue]{guard let d=try JSONValue.parse(body).fields else{throw RotamDataError.invalid("Kayıt biçimi desteklenmiyor.")};return d}
 public func changing(_ changes:[String:JSONValue])throws->WireRecord{var d=try fields();for(k,v)in changes{d[k]=v};return try WireRecord(kind:kind,fields:d)}
}
public struct SyncEnvelope:Codable,Sendable,Equatable {
 public var revision:Int64;public var records:[WireRecord]
 public init(revision:Int64=0,records:[WireRecord]=[]){self.revision=revision;self.records=records}
 public func index()throws->[WireKey:WireRecord]{var d:[WireKey:WireRecord]=[:];for r in records{guard d.updateValue(r,forKey:r.key)==nil else{throw RotamDataError.invalid("Yinelenen bulut kimliği var.")}};return d}
}
public struct WireConflict:Sendable,Identifiable,Equatable {public var id:WireKey{key};public let key:WireKey;public let base:WireRecord?;public let local:WireRecord?;public let remote:WireRecord?}
public struct WireMerge:Sendable {
 public var records:[WireKey:WireRecord];public var conflicts:[WireConflict]
 public func choosing(_ choices:[WireKey:Bool])throws->[WireKey:WireRecord]{
  guard Set(choices.keys)==Set(conflicts.map(\.key))else{throw RotamDataError.invalid("Her farklı kayıt için bir sürüm seç.")}
  var selected=records;for c in conflicts{selected[c.key]=choices[c.key]==true ? c.local:c.remote};return selected
 }
 public func choosingLocal(_ local:Bool)->[WireKey:WireRecord]{var d=records;for c in conflicts{d[c.key]=local ? c.local:c.remote};return d}
}
public enum ThreeWayMerge {
 private static func ledgerProjection(_ l:WireRecord?,_ r:WireRecord?)->WireRecord?{
  guard let l,let r,var a=try? l.fields(),var b=try? r.fields()else{return nil}
  if l.kind == .goalLog,a["sourceLogUid"] != nil,a["sourceLogUid"]==b["sourceLogUid"],a["goalUid"]==b["goalUid"],a["planUid"]==b["planUid"]{return l.body<r.body ? l:r}
  if l.kind == .goalLog && a["sourceLogUid"]==nil && b["sourceLogUid"]==nil{a.removeValue(forKey:"createdAt");b.removeValue(forKey:"createdAt");if a==b{return l.body<r.body ? l:r}}
  guard l.kind == .plan else{return nil}
  var x=a,y=b;x.removeValue(forKey:"createdAt");y.removeValue(forKey:"createdAt");if x==y{return l.body<r.body ? l:r}
  // Identical answers at different instants retain both audit events. This does
  // not reconcile different amounts, schedules, focus or outcome decisions.
  if var lm=(try? JSONValue.parse(a["extraData"]?.string ?? "{}"))?.fields,var rm=(try? JSONValue.parse(b["extraData"]?.string ?? "{}"))?.fields,let lh=lm["outcomeHistory"]?.items,let rh=rm["outcomeHistory"]?.items,!lh.isEmpty{
   func semantic(_ h:[JSONValue])->[JSONValue]?{var out:[JSONValue]=[];for event in h{guard var d=event.fields,let at=d["at"]?.string,!at.isEmpty else{return nil};d.removeValue(forKey:"at");out.append(.object(d))};return out}
   if let left=semantic(lh),left==semantic(rh){
    lm.removeValue(forKey:"outcomeHistory");rm.removeValue(forKey:"outcomeHistory")
    var leftFields=x,rightFields=y;leftFields["extraData"] = .string((try? JSONValue.object(lm).canonical()) ?? "{}");rightFields["extraData"] = .string((try? JSONValue.object(rm).canonical()) ?? "{}")
    if leftFields==rightFields{
     var result=l.body<r.body ? a:b
     let events=Dictionary((lh+rh).map{((try? $0.canonical()) ?? "",$0)},uniquingKeysWith:{$1}).values.sorted{let x=$0.fields?["at"]?.string ?? "",y=$1.fields?["at"]?.string ?? "";return x==y ? ((try? $0.canonical()) ?? "")<((try? $1.canonical()) ?? ""):x<y}
     lm["outcomeHistory"] = .array(events);result["extraData"] = .string((try? JSONValue.object(lm).canonical()) ?? "{}")
     return try? WireRecord(kind:.plan,fields:result)
    }
   }
  }
  func stripped(_ f:[String:JSONValue])->[String:JSONValue]?{var f=f;guard var m=(try? JSONValue.parse(f["extraData"]?.string ?? "{}"))?.fields,m["goalTracking"]?.boolean==true else{return nil};for key in ["outcome","completedAmount","targetAmount","outcomeHistory"]{m.removeValue(forKey:key)};f["extraData"] = .string((try? JSONValue.object(m).canonical()) ?? "{}");for key in ["isCompleted","isSkipped","createdAt"]{f.removeValue(forKey:key)};return f}
  guard let x=stripped(a),let y=stripped(b),x==y else{return nil};return l
 }
 private static func fields(_ base:WireRecord?,_ local:WireRecord?,_ remote:WireRecord?)->WireRecord? {
  guard let base,let local,let remote else{return nil}
  func merge(_ b:JSONValue?,_ l:JSONValue?,_ r:JSONValue?,_ key:String)throws->JSONValue?{
   if l==r{return l};if l==b{return r};if r==b{return l}
   if ["extraData","details"].contains(key),let b=b?.string,let l=l?.string,let r=r?.string{
    guard let value=try merge(JSONValue.parse(b),JSONValue.parse(l),JSONValue.parse(r),"")else{return nil}
    return .string(try value.canonical())
   }
   if let b=b?.fields,let l=l?.fields,let r=r?.fields{var out:[String:JSONValue]=[:];for k in Set(b.keys).union(l.keys).union(r.keys){out[k]=try merge(b[k],l[k],r[k],k)};return .object(out)}
   throw RotamDataError.invalid("Concurrent value")
  }
  return try? {()throws->WireRecord in
   let b=try base.fields(),l=try local.fields(),r=try remote.fields()
   if local.kind == .plan{
    func state(_ f:[String:JSONValue])->[JSONValue?]{[f["isCompleted"],f["isSkipped"]]}
    if state(l) != state(r) && state(l) != state(b) && state(r) != state(b){throw RotamDataError.invalid("Concurrent outcome")}
   }
   guard let merged=try merge(.object(b),.object(l),.object(r),"")?.fields else{throw RotamDataError.invalid("Concurrent value")}
   return try WireRecord(kind:local.kind,fields:merged)
  }()
 }
 public static func merge(base:[WireKey:WireRecord],local:[WireKey:WireRecord],remote:[WireKey:WireRecord])->WireMerge{
  var records:[WireKey:WireRecord]=[:];var conflicts:[WireConflict]=[]
  for key in Set(base.keys).union(local.keys).union(remote.keys){
   let b=base[key],l=local[key],r=remote[key]
   if l==r{records[key]=l}else if l==b{records[key]=r}else if r==b{records[key]=l}else if let p=ledgerProjection(l,r){records[key]=p}else if let p=fields(b,l,r){records[key]=p}else{records[key]=l;conflicts.append(WireConflict(key:key,base:b,local:l,remote:r))}
  }
  return WireMerge(records:records,conflicts:conflicts.sorted{$0.key.uid<$1.key.uid})
 }
}
