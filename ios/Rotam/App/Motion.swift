import SwiftUI

/// Rotam motion language, mirrored 1:1 in Android's ui/components/Motion.kt.
enum RotamSpring {
 static let press=Animation.spring(response:0.22,dampingFraction:0.55)
 static let settle=Animation.spring(response:0.34,dampingFraction:0.78)
 static let pop=Animation.spring(response:0.3,dampingFraction:0.42)
}

/// Gentle squash on touch with an elastic release, for cards and buttons.
struct PressScaleStyle:ButtonStyle {
 var pressed:CGFloat=0.965
 @Environment(\.accessibilityReduceMotion) private var reduce
 func makeBody(configuration:Configuration)->some View{
  configuration.label.contentShape(Rectangle())
   .scaleEffect(configuration.isPressed && !reduce ? pressed:1)
   .animation(RotamSpring.press,value:configuration.isPressed)
 }
}

private struct CheckPath:Shape {
 func path(in r:CGRect)->Path{var p=Path();let s=r.width/2
  p.move(to:CGPoint(x:s*0.52,y:s*1.02));p.addLine(to:CGPoint(x:s*0.86,y:s*1.36));p.addLine(to:CGPoint(x:s*1.5,y:s*0.68));return p}
}

/// Completion mark: the ring fills, a bloom radiates, the check draws itself and the mark pops.
struct RotamCheckMark:View {
 let checked:Bool
 var tint:Color=Brand.success
 var size:CGFloat=24
 @Environment(\.accessibilityReduceMotion) private var reduce
 @State private var fill:CGFloat=0
 @State private var draw:CGFloat=0
 @State private var bloom:CGFloat=1
 @State private var pop:CGFloat=1
 var body:some View{
  ZStack{
   Circle().stroke(tint.opacity(0.45*(1-bloom)),lineWidth:2*(1-bloom)+0.5).scaleEffect(1+bloom*0.9)
   Circle().stroke(Brand.muted.opacity(0.9*(1-fill)),lineWidth:1.8).padding(1)
   Circle().fill(tint).scaleEffect(fill)
   CheckPath().trim(from:0,to:draw).stroke(Color.white,style:StrokeStyle(lineWidth:2.4,lineCap:.round,lineJoin:.round))
  }
  .frame(width:size,height:size).scaleEffect(pop)
  .onAppear{fill=checked ? 1:0;draw=checked ? 1:0}
  .onChange(of:checked){_,on in
   guard !reduce else{fill=on ? 1:0;draw=on ? 1:0;return}
   if on{
    withAnimation(.easeOut(duration:0.22)){fill=1}
    withAnimation(.easeOut(duration:0.26).delay(0.09)){draw=1}
    bloom=0;withAnimation(.easeOut(duration:0.52)){bloom=1}
    pop=0.78;withAnimation(RotamSpring.pop){pop=1}
   }else{
    withAnimation(.easeOut(duration:0.1)){draw=0}
    withAnimation(.easeOut(duration:0.14)){fill=0}
   }
  }
 }
}

/// Content that rises softly into place the first time it appears.
struct Reveal:ViewModifier {
 var index:Int=0
 @Environment(\.accessibilityReduceMotion) private var reduce
 @State private var shown=false
 func body(content:Content)->some View{
  content.opacity(shown || reduce ? 1:0).offset(y:shown || reduce ? 0:14)
   .onAppear{withAnimation(RotamSpring.settle.delay(0.04*Double(min(index,6)))){shown=true}}
 }
}
extension View { func reveal(_ index:Int=0)->some View{modifier(Reveal(index:index))} }
