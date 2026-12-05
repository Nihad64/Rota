import SwiftUI
import CoreText

enum Brand {
 private static func adaptive(_ day: UInt32, _ night: UInt32) -> Color {
  Color(uiColor: UIColor { traits in
   let rgb = traits.userInterfaceStyle == .dark ? night : day
   return UIColor(red: CGFloat(rgb >> 16)/255, green: CGFloat((rgb >> 8) & 255)/255, blue: CGFloat(rgb & 255)/255, alpha: 1)
  })
 }
 static let amber = adaptive(0xE88926, 0xFF9F0A)
 static let action = adaptive(0xE88926, 0xFF9F0A)
 static let actionInk = Color(red:36/255,green:20/255,blue:7/255)
 static let background = adaptive(0xFFFFFF, 0x18181A)
 static let surface = adaptive(0xF5F5F7, 0x252527)
 static let raised = adaptive(0xEEEEF0, 0x303034)
 static let ink = adaptive(0x1D1D1F, 0xF5F5F7)
 static let muted = adaptive(0x6D6D73, 0xA4A4AC)
 static let orange = adaptive(0xA84C00, 0xFF9F0A)
 static let peach = surface
 static let routeSurface = adaptive(0xE9C9AC,0x252527)
 static let reviewYes = adaptive(0x16733B,0x70D99A)
 static let reviewNo = adaptive(0xB3261E,0xFFAAA1)
 static let reviewDelete = adaptive(0xA85B00,0xF2A900)
 static let lilac = surface
 static let success = orange
 static let line = adaptive(0xE4E4E7, 0x3B3B40)
 static func icon(_ category:String)->String{
  let label=PlanIntelligence.normalize(category)
  for (words,symbol) in [(["almanca","ingilizce","dil","konusma"],"character.bubble"),(["muzik","piyano","keman","gitar"],"music.note"),(["bahce","cicek","bitki"],"leaf"),(["finans","butce","para"],"wallet.bifold"),(["yazilim","kod","programlama"],"chevron.left.forwardslash.chevron.right"),(["seyahat","tatil","ucus"],"airplane"),(["temiz"],"bubbles.and.sparkles"),(["alisveris"],"bag"),(["fotograf"],"camera"),(["seramik","resim","sanat"],"paintbrush")]{if words.contains(where:{label.contains($0)}){return symbol}}
  let known=["kitap":"book","okuma":"book","is":"briefcase","video":"play.rectangle","icerik":"play.rectangle","spor":"dumbbell","ibadet":"moon.stars","randevu":"calendar.badge.clock","yemek":"fork.knife","ogrenme":"graduationcap"]
  return known[label] ?? known[PlanIntelligence.category(category)] ?? "sparkles"
 }
}
@MainActor private enum BrandFonts {
 static let fonts=NSCache<NSString,UIFont>()
 static func font(size:CGFloat,weight:CGFloat)->UIFont{
  let key="\(size)-\(weight)" as NSString
  if let font=fonts.object(forKey:key){return font}
  let descriptor=UIFontDescriptor(fontAttributes:[.name:"Manrope-ExtraLight",UIFontDescriptor.AttributeName(rawValue:kCTFontVariationAttribute as String):[NSNumber(value:2003265652):NSNumber(value:Double(weight))]])
  let font=UIFont(descriptor:descriptor,size:size);fonts.countLimit=128;fonts.setObject(font,forKey:key);return font
 }
}
struct BrandType:ViewModifier {
 @ScaledMetric var size:CGFloat
 let weight:CGFloat
 init(_ size:CGFloat,weight:CGFloat){_size=ScaledMetric(wrappedValue:size,relativeTo:size>=28 ? .title:.body);self.weight=weight}
 func body(content:Content)->some View {
  content.font(Font(BrandFonts.font(size:size,weight:weight)))
 }
}
extension View {
 func brandFont(_ size:CGFloat=17,weight:CGFloat=500)->some View{modifier(BrandType(size,weight:weight))}
 func surfaceCard()->some View{padding(20).frame(maxWidth:.infinity,alignment:.leading).background(Brand.surface,in:RoundedRectangle(cornerRadius:20)).overlay(RoundedRectangle(cornerRadius:20).strokeBorder(Brand.line.opacity(0.5)))}
}
/// Hit-testing includes the entire label layout, including its empty space.
struct FullHitButtonStyle:ButtonStyle {
 func makeBody(configuration:Configuration)->some View {
  configuration.label.frame(minWidth:44,minHeight:44).contentShape(Rectangle()).opacity(configuration.isPressed ? 0.85:1).scaleEffect(configuration.isPressed ? 0.94:1).animation(RotamSpring.press,value:configuration.isPressed)
 }
}
struct PrimaryButton:ButtonStyle {
 func makeBody(configuration:Configuration)->some View{configuration.label.brandFont(16,weight:800).foregroundStyle(Brand.actionInk).padding(.horizontal,20).padding(.vertical,14).frame(maxWidth:.infinity).background(Brand.action,in:Capsule()).scaleEffect(configuration.isPressed ? 0.965:1).animation(RotamSpring.press,value:configuration.isPressed).opacity(configuration.isPressed ? 0.78:1).contentShape(Capsule()).rotamMotion(value:configuration.isPressed)}
}
struct QuietButton:ButtonStyle {
 func makeBody(configuration:Configuration)->some View{configuration.label.brandFont(16,weight:700).foregroundStyle(Brand.ink).padding(.horizontal,18).padding(.vertical,13).frame(minHeight:48).background(configuration.isPressed ? Brand.raised:Color.clear,in:Capsule()).overlay(Capsule().strokeBorder(Brand.line)).contentShape(Capsule()).rotamMotion(value:configuration.isPressed).scaleEffect(configuration.isPressed ? 0.965:1).animation(RotamSpring.press,value:configuration.isPressed)}
}
struct BrandMark:View{var body:some View{HStack(spacing:10){Image("BrandMark").resizable().scaledToFit().frame(width:22,height:24).frame(width:36,height:36).background(Color(red:0.16,green:0.14,blue:0.17),in:RoundedRectangle(cornerRadius:10));Text("rotam").brandFont(23,weight:800).foregroundStyle(Brand.ink)}.accessibilityElement(children:.ignore).accessibilityLabel("Rotam")}}
struct Diamond:View{var body:some View{RoundedRectangle(cornerRadius:3).fill(Brand.amber).frame(width:15,height:15).rotationEffect(.degrees(45)).accessibilityHidden(true)}}
struct HeroCard<Content:View,Action:View>:View {
 @ViewBuilder var content:Content
 @ViewBuilder var action:Action
 var body:some View {
  HStack(alignment:.bottom,spacing:16) { content.frame(maxWidth:.infinity,alignment:.leading);action }
   .padding(24).background(Brand.peach,in:RoundedRectangle(cornerRadius:22))
 }
}
/// The two route lines and destination from the Android hero illustration.
struct RouteIllustration:View,Animatable {
 nonisolated var progress:Double=0
 var pulse=false
 var maximumWidth:CGFloat=170
 nonisolated var animatableData:Double{get{progress}set{progress=newValue}}
 var body:some View {
  Canvas { context,size in
   let roadWidth=min(size.width,maximumWidth)
   let transform=CGAffineTransform(scaleX:roadWidth/144,y:size.height/108).concatenating(CGAffineTransform(translationX:size.width-roadWidth,y:0))
   var first=Path();first.move(to:CGPoint(x:-5,y:111));first.addCurve(to:CGPoint(x:69,y:69),control1:CGPoint(x:23,y:99),control2:CGPoint(x:64,y:85));first.addCurve(to:CGPoint(x:55,y:31),control1:CGPoint(x:75,y:51),control2:CGPoint(x:45,y:43));first.addCurve(to:CGPoint(x:123,y:12),control1:CGPoint(x:64,y:21),control2:CGPoint(x:96,y:18))
   var second=Path();second.move(to:CGPoint(x:22,y:111));second.addCurve(to:CGPoint(x:89,y:67),control1:CGPoint(x:50,y:100),control2:CGPoint(x:83,y:85));second.addCurve(to:CGPoint(x:74,y:31),control1:CGPoint(x:95,y:49),control2:CGPoint(x:67,y:42));second.addCurve(to:CGPoint(x:123,y:12),control1:CGPoint(x:81,y:22),control2:CGPoint(x:107,y:17))
   context.stroke(first.applying(transform),with:.color(Brand.orange.opacity(0.45)),style:StrokeStyle(lineWidth:1.5,lineCap:.round))
   context.stroke(second.applying(transform),with:.color(Brand.orange.opacity(0.3)),style:StrokeStyle(lineWidth:1.3,lineCap:.round))
   var center=Path();center.move(to:CGPoint(x:8.5,y:111));center.addCurve(to:CGPoint(x:79,y:68),control1:CGPoint(x:36.5,y:99.5),control2:CGPoint(x:73.5,y:85));center.addCurve(to:CGPoint(x:64.5,y:31),control1:CGPoint(x:85,y:50),control2:CGPoint(x:56,y:42.5));center.addCurve(to:CGPoint(x:123,y:12),control1:CGPoint(x:72.5,y:21.5),control2:CGPoint(x:101.5,y:17.5))
   let filled=center.applying(transform).trimmedPath(from:0,to:CGFloat(max(0,min(1,progress))))
   var ribbon=first;ribbon.addCurve(to:CGPoint(x:74,y:31),control1:CGPoint(x:107,y:17),control2:CGPoint(x:81,y:22));ribbon.addCurve(to:CGPoint(x:89,y:67),control1:CGPoint(x:67,y:42),control2:CGPoint(x:95,y:49));ribbon.addCurve(to:CGPoint(x:22,y:111),control1:CGPoint(x:83,y:85),control2:CGPoint(x:50,y:100));ribbon.closeSubpath()
   context.fill(ribbon.applying(transform),with:.color(Brand.orange.opacity(0.055)))
   context.drawLayer{layer in layer.clip(to:ribbon.applying(transform));layer.stroke(filled,with:.color(Brand.orange.opacity(0.38)),style:StrokeStyle(lineWidth:max(35,roadWidth*0.3),lineCap:.butt))}
   if progress>0,let point=filled.currentPoint{
    let r:CGFloat=8,cy=point.y-12
    var pin=Path();pin.move(to:point);pin.addCurve(to:CGPoint(x:point.x-r,y:cy),control1:CGPoint(x:point.x-r*0.5,y:point.y-r*0.7),control2:CGPoint(x:point.x-r,y:cy+r*0.5));pin.addCurve(to:CGPoint(x:point.x+r,y:cy),control1:CGPoint(x:point.x-r,y:cy-r*1.3),control2:CGPoint(x:point.x+r,y:cy-r*1.3));pin.addCurve(to:point,control1:CGPoint(x:point.x+r,y:cy+r*0.5),control2:CGPoint(x:point.x+r*0.5,y:point.y-r*0.7));pin.closeSubpath()
    context.fill(Path(ellipseIn:CGRect(x:point.x-13,y:cy-13,width:26,height:26)),with:.color(Brand.orange.opacity(0.12)));context.fill(pin,with:.color(Brand.orange));context.fill(Path(ellipseIn:CGRect(x:point.x-2.5,y:cy-3,width:5,height:5)),with:.color(.white))
   }
   let destination=CGPoint(x:123,y:12).applying(transform)
   if pulse{context.fill(Path(ellipseIn:CGRect(x:destination.x-10,y:destination.y-10,width:20,height:20)),with:.color(Brand.orange.opacity(0.2)))}
   context.fill(Path(ellipseIn:CGRect(x:destination.x-5,y:destination.y-5,width:10,height:10)),with:.color(Brand.orange))
  }.accessibilityHidden(true)
 }
}
struct SectionTitle:View{let title:String;var body:some View{Text(title).brandFont(23,weight:800).frame(maxWidth:.infinity,alignment:.leading).padding(.top,12)}}
struct PlanRow:View {
 let plan:PortablePlan
 var body:some View{HStack(alignment:.top,spacing:16){Image(systemName:Brand.icon(plan.category)).font(.title2).frame(width:30).foregroundStyle(Brand.ink).accessibilityLabel(PlanIntelligence.categoryLabel(plan.category)).accessibilityIdentifier("plan-category-\(plan.id)");VStack(alignment:.leading,spacing:6){Text(plan.title).brandFont(19,weight:750).foregroundStyle(Brand.ink);Text(plan.scheduleLabel+" · "+PlanIntelligence.categoryLabel(plan.category)).brandFont(14).foregroundStyle(Brand.muted);if plan.completed{Text("Tamamlandı").brandFont(13).foregroundStyle(Brand.success)}else if plan.outcome=="NOT_DONE"{Text("Yapılmadı").brandFont(13).foregroundStyle(Brand.muted)}else if plan.outcome=="PARTIAL"{Text("Kısmen tamamlandı").brandFont(13).foregroundStyle(Brand.orange)}};Spacer(minLength:0);Image(systemName:"chevron.right").font(.footnote).foregroundStyle(Brand.muted)}.padding(.vertical,16).contentShape(Rectangle())}
}
struct EmptyState:View {
 let symbol:String;let title:String;let detail:String
 var body:some View{VStack(alignment:.leading,spacing:14){Image(systemName:symbol).font(.largeTitle).foregroundStyle(Brand.orange);Text(title).brandFont(25,weight:800);Text(detail).brandFont(16).foregroundStyle(Brand.muted).fixedSize(horizontal:false,vertical:true)}.surfaceCard()}
}

/// One restrained spring for state changes; never animates the entire data model or window size.
private struct RotamMotionModifier<Value:Equatable>:ViewModifier {
 @EnvironmentObject var model:RotamModel
 @Environment(\.accessibilityReduceMotion) private var reduced
 let value:Value
 func body(content:Content)->some View{content.animation(reduced || !model.motion ? nil:.spring(response:0.18,dampingFraction:0.95),value:value)}
}
extension View {
 func rotamMotion<Value:Equatable>(value:Value)->some View{modifier(RotamMotionModifier(value:value))}
}

/// Status has one control; the category image always keeps its meaning.
struct PlanStatusButton:View {
 let plan:PortablePlan
 let action:()->Void
 private var symbol:String{switch plan.outcome{case "COMPLETED":"checkmark.circle.fill";case "NOT_DONE":"minus.circle.fill";case "PARTIAL":"circle.lefthalf.filled";default:"circle"}}
 private var label:String{switch plan.outcome{case "COMPLETED":"Tamamlandı";case "NOT_DONE":"Yapılmadı";case "PARTIAL":"Kısmen yapıldı";case "POSTPONED":"Ertelendi";default:"Planlandı"}}
 var body:some View{
  Button(action:action){Group{if plan.outcome=="NOT_DONE" || plan.outcome=="PARTIAL"{Image(systemName:symbol).font(.system(size:24,weight:.light)).foregroundStyle(plan.outcome=="PARTIAL" ? Brand.orange:Brand.muted)}else{RotamCheckMark(checked:plan.completed)}}.frame(width:44,height:44)}
   .buttonStyle(FullHitButtonStyle()).accessibilityIdentifier("plan-status-\(plan.id)")
   .accessibilityLabel(plan.completed ? "\(plan.title) yanıtını geri al":"\(plan.title) tamamlandı olarak işaretle")
   .accessibilityValue(label)
 }
}
