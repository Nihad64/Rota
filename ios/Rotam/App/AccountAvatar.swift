import SwiftUI

struct AccountAvatar:View {
 let account:RotamAccount?
 var size:CGFloat=36
 var body:some View{
  AsyncImage(url:account?.photoURL){phase in
   if let image=phase.image{image.resizable().scaledToFill()}
   else{ZStack{Brand.peach;Text(initials).brandFont(size*0.36,weight:800).foregroundStyle(Brand.ink)}}
  }.frame(width:size,height:size).clipShape(Circle()).overlay(Circle().strokeBorder(Brand.line)).accessibilityLabel("Profil fotoğrafı")
 }
 private var initials:String{
  let words=(account?.name ?? "").split(separator:" ")
  return words.isEmpty ? "R":words.prefix(2).compactMap(\.first).map(String.init).joined().uppercased()
 }
}
