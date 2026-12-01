import AppKit
// Render the existing vector mark larger only in the Mac icon. Android/iOS artwork is untouched.
let root=URL(fileURLWithPath:FileManager.default.currentDirectoryPath)
let source=try String(contentsOf:root.appendingPathComponent("ios/Brand.svg"),encoding:.utf8)
let pathPattern=try NSRegularExpression(pattern:"<path fill=\"([^\"]+)\"[^>]* d=\"([^\"]+)\"")
let commandPattern=try NSRegularExpression(pattern:"([ML])([0-9]+),([0-9]+)|(Z)")
let bitmap=NSBitmapImageRep(bitmapDataPlanes:nil,pixelsWide:1024,pixelsHigh:1024,bitsPerSample:8,samplesPerPixel:4,hasAlpha:true,isPlanar:false,colorSpaceName:.deviceRGB,bytesPerRow:4096,bitsPerPixel:32)!
NSGraphicsContext.saveGraphicsState();NSGraphicsContext.current=NSGraphicsContext(bitmapImageRep:bitmap)
NSColor.black.setFill();NSRect(x:0,y:0,width:1024,height:1024).fill()
let context=NSGraphicsContext.current!.cgContext;context.translateBy(x:512,y:512);context.scaleBy(x:1.52,y:-1.52);context.translateBy(x:-512,y:-512)
for item in pathPattern.matches(in:source,range:NSRange(source.startIndex...,in:source)){
 let color=String(source[Range(item.range(at:1),in:source)!]),data=String(source[Range(item.range(at:2),in:source)!]);let path=NSBezierPath();path.windingRule = .evenOdd
 for command in commandPattern.matches(in:data,range:NSRange(data.startIndex...,in:data)){
  if command.range(at:4).location != NSNotFound{path.close();continue}
  let kind=String(data[Range(command.range(at:1),in:data)!]);let x=Double(data[Range(command.range(at:2),in:data)!])!,y=Double(data[Range(command.range(at:3),in:data)!])!
  if kind=="M"{path.move(to:NSPoint(x:x,y:y))}else{path.line(to:NSPoint(x:x,y:y))}
 }
 (color=="#FFFFFF" ? NSColor.white:NSColor(deviceRed:1,green:128/255,blue:63/255,alpha:1)).setFill();path.fill()
}
NSGraphicsContext.restoreGraphicsState()
try bitmap.representation(using:.png,properties:[:])!.write(to:root.appendingPathComponent("ios/Rotam/Assets.xcassets/AppIcon.appiconset/Rotam-Mac-1024.png"))
