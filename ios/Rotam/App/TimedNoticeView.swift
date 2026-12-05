import SwiftUI

/// Every notice owns its deadline. Repeating the same text starts a fresh three seconds.
struct TimedNoticeView:View {
 @EnvironmentObject var model:RotamModel
 @Environment(\.accessibilityReduceMotion) private var reduced
 let text:String
 let noticeID:UUID
 @State private var started=Date()
 var body:some View{
  HStack(spacing:10){
   Text(text).brandFont(14).fixedSize(horizontal:false,vertical:true)
   Spacer(minLength:4)
   if model.canUndo{Button("Geri al"){Task{await model.undo()}}.brandFont(14,weight:750).frame(minHeight:44)}
   TimelineView(.periodic(from:started,by:reduced || !model.motion ? 1:1.0/30)){context in
    let elapsed=min(3,max(0,context.date.timeIntervalSince(started)))
    ZStack{
     Circle().stroke(Brand.line,lineWidth:2)
     if !reduced && model.motion{Circle().trim(from:0,to:elapsed/3).stroke(Brand.orange,style:StrokeStyle(lineWidth:2,lineCap:.round)).rotationEffect(.degrees(-90))}
     Text("\(max(1,3-Int(elapsed)))").brandFont(11,weight:750).monospacedDigit()
    }.frame(width:25,height:25).accessibilityHidden(true)
   }
   Button{model.toast=nil}label:{Image(systemName:"xmark").frame(width:44,height:44)}.accessibilityLabel("Bildirimi kapat")
  }.padding(.leading,16).background(Brand.raised,in:RoundedRectangle(cornerRadius:18))
   .accessibilityIdentifier("timed-notice")
   .task{
    started=Date()
    do{try await Task.sleep(for:.seconds(3))}catch{return}
    if model.toastID==noticeID{model.toast=nil}
   }
 }
}
