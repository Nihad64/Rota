import WidgetKit
import SwiftUI

private struct WidgetPalette {
 let night:Bool
 private func color(_ day:UInt32,_ dark:UInt32)->Color {let rgb=night ? dark:day;return Color(red:Double(rgb>>16)/255,green:Double((rgb>>8)&255)/255,blue:Double(rgb&255)/255)}
 var background:Color{color(0xFBF6EC,0x313743)}
 var ink:Color{color(0x382535,0xF1E9DE)}
 var accent:Color{color(0xAA4027,0xFFAD81)}
 var muted:Color{color(0x59555A,0xC5BEC3)}
}

struct RotamEntry:TimelineEntry {let date:Date;let snapshot:WidgetSnapshot?}
struct RotamProvider:TimelineProvider {
 var includeCalendar = false
 func placeholder(in context:Context)->RotamEntry{RotamEntry(date:Date(),snapshot:nil)}
 func getSnapshot(in context:Context,completion:@escaping(RotamEntry)->Void){completion(load())}
 func getTimeline(in context:Context,completion:@escaping(Timeline<RotamEntry>)->Void){let entry=load();completion(Timeline(entries:[entry],policy:.after(Calendar.current.date(byAdding:.minute,value:30,to:Date())!)))}
 private func load()->RotamEntry{
  let data=FileManager.default.containerURL(forSecurityApplicationGroupIdentifier:"group.com.rota.app").flatMap{try? Data(contentsOf:$0.appendingPathComponent("widget.json"))},value=data.flatMap{try? JSONDecoder().decode(WidgetSnapshot.self,from:$0)}
  return RotamEntry(date:Date(),snapshot:includeCalendar || value?.day==PlanDates.key(Date()) ? value:nil)
 }
}
struct RotamWidgetView:View {
 @Environment(\.widgetFamily) private var family
 @Environment(\.colorScheme) private var scheme
 let entry:RotamEntry
 private var palette:WidgetPalette{WidgetPalette(night:entry.snapshot?.nightAppearance ?? (scheme == .dark))}
 private var orange:Color{palette.accent}
 var body:some View{VStack(alignment:.leading,spacing:12){HStack{Text("◆").foregroundStyle(orange).accessibilityHidden(true);Text("Bugünün rotası").font(.headline);Spacer();Link(destination:URL(string:"rotam://add")!){Image(systemName:"plus.circle.fill").foregroundStyle(orange)}.accessibilityLabel("Plan ekle")}
  if let s=entry.snapshot{Text("\(s.completed) / \(s.total) tamamlandı").font(.caption).foregroundStyle(.secondary);if s.plans.isEmpty{Text(s.total==0 ? "Gününe yer aç.":"Bugünün planları tamam.").font(.title3).bold()}else{ForEach(Array(s.plans.prefix(family == .systemSmall ? 1:family == .systemMedium ? 2:5))){p in Link(destination:URL(string:"rotam://plan?uid="+p.id.addingPercentEncoding(withAllowedCharacters:.urlQueryAllowed)!)!){HStack(alignment:.top){Image(systemName:"calendar").foregroundStyle(orange);VStack(alignment:.leading,spacing:4){Text(p.title).font(.subheadline).bold().lineLimit(2);Text(p.schedule).font(.caption).foregroundStyle(.secondary)};Spacer()}}}}}
  else{Text("Bugününü aç,\nrotanı görelim.").font(.title3).bold();Link("Rotam’ı aç",destination:URL(string:"rotam://today")!).font(.caption).foregroundStyle(orange)};Spacer(minLength:0)
 }.foregroundStyle(palette.ink).containerBackground(palette.background,for:.widget).widgetURL(URL(string:"rotam://today")!)}
}
#if !os(macOS)
@main
#endif
struct RotamWidget:Widget {
 var body:some WidgetConfiguration{StaticConfiguration(kind:"RotamToday",provider:RotamProvider()){entry in RotamWidgetView(entry:entry)}.configurationDisplayName("Bugünün rotası").description("Planlarını küçük, orta veya büyük görünümde takip et.").supportedFamilies([.systemSmall,.systemMedium,.systemLarge])}
}

#if os(macOS)
@main struct RotamDesktopWidgets: WidgetBundle {
 var body: some Widget {
  RotamWidget()
  WeekWidget()
  MonthWidget()
 }
}

private struct WeekWidget: Widget {
 var body: some WidgetConfiguration { calendarConfiguration(month: false) }
}

private struct MonthWidget: Widget {
 var body: some WidgetConfiguration { calendarConfiguration(month: true) }
}

@MainActor private func calendarConfiguration(month: Bool) -> some WidgetConfiguration {
  StaticConfiguration(kind: month ? "RotamMonth" : "RotamWeek", provider: RotamProvider(includeCalendar: true)) { entry in
   DesktopCalendar(entry: entry, month: month)
    .environment(\.colorScheme, entry.snapshot?.nightAppearance == true ? .dark : .light)
  }
  .configurationDisplayName(month ? "Ay takvimi" : "Haftam")
  .description(month ? "Ayın planlı günleri ve sıradaki plan." : "Haftanın günleri ve sıradaki plan.")
  .supportedFamilies(month ? [.systemLarge] : [.systemMedium])
}

private struct DesktopCalendar: View {
 @Environment(\.colorScheme) private var scheme
 private var palette:WidgetPalette{WidgetPalette(night:entry.snapshot?.nightAppearance ?? (scheme == .dark))}
 let entry: RotamEntry
 let month: Bool
 private var calendar: Calendar {
  var value = Calendar(identifier: .gregorian)
  value.firstWeekday = 2
  value.timeZone = .current
  return value
 }
 private var days: [Date] {
  guard let interval = calendar.dateInterval(of: month ? .month : .weekOfYear, for: entry.date),
        let monday = calendar.dateInterval(of: .weekOfYear, for: interval.start)?.start else { return [] }
  let length = calendar.dateComponents([.day], from: monday, to: interval.end).day ?? 7
  return (0..<length).compactMap { calendar.date(byAdding: .day, value: $0, to: monday) }
 }
 var body: some View {
  VStack(alignment: .leading, spacing: 6) {
   Text(entry.date, format: .dateTime.month(.wide).year().locale(Locale(identifier: "tr_TR"))).font(.headline)
   Grid(horizontalSpacing: 2, verticalSpacing: 2) {
    GridRow { ForEach(["Pzt","Sal","Çar","Per","Cum","Cmt","Paz"], id: \.self) { Text($0).font(.caption2).foregroundStyle(.secondary).frame(maxWidth: .infinity) } }
    let dates = days
    ForEach(0..<((dates.count+6)/7), id: \.self) { week in
     GridRow {
      ForEach(0..<7, id: \.self) { col in
       let index = week * 7 + col
       if index < dates.count && (!month || calendar.isDate(dates[index], equalTo: entry.date, toGranularity: .month)) {
        cell(dates[index])
       } else { Color.clear }
      }
     }
    }
   }
   Spacer(minLength: 0)
   if let next = entry.snapshot?.nextPlan, let date = entry.snapshot?.nextDay, date >= PlanDates.key(entry.date) {
    HStack {
     Text(date == PlanDates.key(entry.date) ? "Bugün" : date).foregroundStyle(.secondary)
     Text(next.title).bold().lineLimit(1)
    }.font(.caption)
   }
  }
  .foregroundStyle(palette.ink)
  .containerBackground(palette.background, for: .widget)
 }
 private func cell(_ date: Date) -> some View {
  let day = PlanDates.key(date)
  let counts = month ? entry.snapshot?.calendarCounts : entry.snapshot?.dayCounts
  let today = calendar.isDate(date, inSameDayAs: entry.date)
  return Link(destination: URL(string: "rotam://calendar?day=" + day)!) {
   VStack(spacing: 0) {
    Text(String(calendar.component(.day, from: date))).monospacedDigit()
    Text(String(repeating: "●", count: min(3, counts?[day] ?? 0))).font(.system(size: 7)).foregroundStyle(palette.accent)
   }.frame(maxWidth: .infinity, maxHeight: .infinity)
    .background { if today { RoundedRectangle(cornerRadius: month ? 18 : 10).fill(palette.accent.opacity(0.18)) } }
  }
 }
}
#endif
