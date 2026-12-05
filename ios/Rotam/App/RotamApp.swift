import SwiftUI
import GoogleSignIn
import UserNotifications

@main @MainActor struct RotamApp:App {
 @StateObject private var model=RotamModel()
 init(){
  #if DEBUG
  // Bootstrap credentials before UIKit starts restoring scenes.
  if ProcessInfo.processInfo.arguments.contains("-bootstrap-development"){_ = FirebaseGateway();exit(EXIT_SUCCESS)}
  #endif
 }
 var body:some Scene{WindowGroup{RootView().environmentObject(model).defaultAppStorage(model.defaults).tint(Brand.orange).buttonStyle(FullHitButtonStyle()).task{@MainActor in if ProcessInfo.processInfo.environment["XCTestConfigurationFilePath"] != nil && !ProcessInfo.processInfo.arguments.contains("-ui-testing"){return};await model.start();
#if DEBUG
if ProcessInfo.processInfo.arguments.contains("-security-contract") || Bundle.main.object(forInfoDictionaryKey:"RotamSecurityProbe") as? Bool == true{await SecurityEmulatorContract.run(model)}
if ProcessInfo.processInfo.arguments.contains("-planning-check"){await PlanningDiagnostics.run(model)}
if ProcessInfo.processInfo.arguments.contains("-goal-sync-check"){await GoalSyncDiagnostics.run(model)}
if ProcessInfo.processInfo.arguments.contains("-goal-ai-check"){await GoalAiDiagnostics.run(model)}
if ProcessInfo.processInfo.arguments.contains("-connection-check"){await ConnectionDiagnostics.run()}
if ProcessInfo.processInfo.arguments.contains("-sync-recovery-check"){await AutomaticSyncDiagnostics.run(model)}
#endif
ReminderService.shared.configure(model);await ReminderService.shared.reschedule()}.onOpenURL{url in if !GIDSignIn.sharedInstance.handle(url){NotificationCenter.default.post(name:.rotamLink,object:url)}}}}
}
extension Notification.Name{static let rotamLink=Notification.Name("rotamLink");static let rotamReview=Notification.Name("rotamReview")}
enum Route:Hashable{case report,goals,goal(String),plan(String),focus(String),insights,search,account,reminders,voice,privacy,data,about}
@MainActor struct RootView:View {
 @AppStorage("nightAppearance") private var night=false
 @AppStorage("appearanceMode") private var appearance="system"
 @EnvironmentObject var model:RotamModel
 @Environment(\.accessibilityReduceMotion) private var reduced
 @Environment(\.scenePhase) private var scene
 @State private var widgetDay: Date?
 @State private var tab=0
 @State private var path:[Route]=[]
 @State private var adding=false
 @State private var reviewing=false
 @State private var reviewDismissed=false
 var body:some View{
  Group{if model.datasetAccessible{workspace}else{VStack(alignment:.leading,spacing:20){Label("Kayıtların hesabına bağlı",systemImage:"lock").brandFont(26,weight:750);Text("Bu cihazdaki veriler korundu. Görmek için onları bağladığın Google hesabıyla giriş yap.").brandFont(17);GoogleAccountButton()}.padding(32).frame(maxWidth:600)}}
  .frame(maxWidth:.infinity,maxHeight:.infinity)
  .preferredColorScheme(appearance=="system" ? nil:appearance=="dark" ? .dark:.light)
  .onChange(of:appearance){_,choice in night=choice=="dark";configureDesktop();Task{await model.publishWidgets()}}
  .onAppear{if model.defaults.object(forKey:"appearanceMode")==nil,model.defaults.object(forKey:"nightAppearance") != nil{appearance=night ? "dark":"light"};configureDesktop()}
  .background(Brand.background.ignoresSafeArea())
  .rotamMotion(value:tab)
  .onChange(of:tab){_,value in if value != 1{model.selectedDay=PlanDates.key(Date())}}
  .sheet(isPresented:$reviewing,onDismiss:{reviewDismissed=true}){PendingReviewView().environmentObject(model)}
  .task(id:reviewKey){do{try await Task.sleep(for:.milliseconds(180))}catch{return};presentReview()}
  .onReceive(NotificationCenter.default.publisher(for:.rotamReview)){_ in reviewDismissed=false;presentReview()}
  .sheet(isPresented:$adding){NavigationStack{AiView(routineMode: tab == 2)}.environmentObject(model)}
  .alert("İşlem tamamlanamadı",isPresented:Binding(get:{model.error != nil},set:{if !$0{model.error=nil}})){Button("Tamam"){model.error=nil}}message:{Text(model.error ?? "")}
  .safeAreaInset(edge:.bottom){if !reviewing,let toast=model.toast{TimedNoticeView(text:toast,noticeID:model.toastID).id(model.toastID).frame(maxWidth:560).padding(.horizontal).padding(.bottom,noticeBottomPadding).transition(.move(edge:.bottom).combined(with:.opacity))}}
  .animation(reduced || !model.motion ? nil:.spring(response:0.18,dampingFraction:0.95),value:model.toastID)
  .onChange(of:model.datasetAccessible){_,allowed in if !allowed{path=[];adding=false;reviewing=false}}
  .onChange(of:scene){_,value in if value == .active{reviewDismissed=false;UNUserNotificationCenter.current().removeAllDeliveredNotifications();model.becameActive()}}
  .onReceive(NotificationCenter.default.publisher(for:.rotamLink)){note in if let url=note.object as? URL{if url.host=="calendar", let key=URLComponents(url:url,resolvingAgainstBaseURL:false)?.queryItems?.first(where:{$0.name=="day"})?.value, let day=try? PlanDates.day(key) {
    var calendar=Calendar(identifier:.gregorian)
    calendar.timeZone=TimeZone(secondsFromGMT:0)!
    widgetDay=Calendar.current.date(from:calendar.dateComponents([.year,.month,.day],from:day))
    model.selectedDay=key
    path.removeAll()
    tab=1
   }else if url.host=="add"{adding=true}else if url.host=="plan",let uid=URLComponents(url:url,resolvingAgainstBaseURL:false)?.queryItems?.first(where:{$0.name=="uid"})?.value{path.append(.plan(uid))}}}
  .onAppear{ReminderService.shared.openPlan={uid in path.append(.plan(uid))}}
 }
 private var reviewKey:String{[String(model.ready),String(model.showWelcome),String(scene == .active),String(adding),String(path.isEmpty),String(model.review != nil),model.pending.map(\.id).joined(separator:",")].joined(separator:"|")}
 private func presentReview(){
  guard model.datasetAccessible,model.ready,!model.showWelcome,scene == .active,!adding,path.isEmpty,!reviewDismissed,!model.pending.isEmpty else{return}
  reviewing=true
 }
 private var noticeBottomPadding:CGFloat{
  #if targetEnvironment(macCatalyst)
  12
  #else
  path.isEmpty && !model.showWelcome ? 84:12
  #endif
 }
 private func configureDesktop(){
  #if targetEnvironment(macCatalyst)
  for scene in UIApplication.shared.connectedScenes.compactMap({$0 as? UIWindowScene}) {
   scene.sizeRestrictions?.minimumSize=CGSize(width:760,height:600)
   scene.titlebar?.titleVisibility = .hidden
   for window in scene.windows{window.overrideUserInterfaceStyle=appearance=="system" ? .unspecified:appearance=="dark" ? .dark:.light}
  }
  #endif
 }
 @ViewBuilder private var workspace: some View {
  #if targetEnvironment(macCatalyst)
  if model.ready && !model.showWelcome {
   NavigationSplitView {
    VStack(alignment:.leading,spacing:0) {
     BrandMark().padding(.horizontal,22).padding(.top,24).padding(.bottom,32)
     VStack(spacing:6) {
      sidebarButton("Bugün", "house", 0)
      sidebarButton("Takvim", "calendar", 1)
      sidebarButton("Rutinler", "square.3.layers.3d", 2)
      sidebarButton("Hedefler", "target", 4)
     }
     .padding(.horizontal,12)
     Button { if tab != 1{model.selectedDay=PlanDates.key(Date())};adding=true } label: { Label(tab == 2 ? "Rutin ekle":"Plan ekle",systemImage:"plus").frame(maxWidth:.infinity) }
      .buttonStyle(PrimaryButton()).padding(.horizontal,16).padding(.top,24)
      .keyboardShortcut("n",modifiers:[.command,.shift]).accessibilityIdentifier("mac-add-plan")
     Spacer(minLength:32)
     VStack(spacing:6) {
      Button{path=[.search]}label:{Label("Ara",systemImage:"magnifyingglass").frame(maxWidth:.infinity,alignment:.leading).padding(12)}.keyboardShortcut("f")
      Button{path=[.data]}label:{HStack(spacing:10){Image(systemName:"arrow.triangle.2.circlepath");VStack(alignment:.leading,spacing:3){Text("Eşitleme");Text(model.syncEnabled ? (model.syncIssue ? "Yeniden bağlanıyor":model.review != nil ? "Eski kayıtları incele":"Otomatik eşitleme açık"):"Bu cihazda saklanıyor").brandFont(11).foregroundStyle(Brand.muted)};Spacer(minLength:0)}.frame(maxWidth:.infinity,alignment:.leading).padding(12).contentShape(Rectangle())}.accessibilityIdentifier("mac-sync")
      sidebarButton("Ayarlar","gearshape",3)
     }.buttonStyle(FullHitButtonStyle()).brandFont(14,weight:650).padding(.horizontal,12)
     Divider().overlay(Brand.line).padding(.horizontal,22).padding(.vertical,16)
     Button{path=[.account]}label:{
      HStack(spacing:10) {
       AccountAvatar(account:model.account,size:34)
       VStack(alignment:.leading,spacing:3){Text(model.account?.name ?? "Hesabını bağla").brandFont(13,weight:750).lineLimit(1);Text(model.account == nil ? "Google ile devam et":"Google ile bağlı").brandFont(11).foregroundStyle(Brand.muted)}
       Spacer(minLength:0)
      }.padding(.horizontal,22).padding(.bottom,22)
     }.buttonStyle(FullHitButtonStyle())
    }.foregroundStyle(Brand.ink).background(Brand.surface)
     .toolbar(.hidden,for:.navigationBar)
     .navigationSplitViewColumnWidth(min:210,ideal:230,max:270)
   } detail: {
    NavigationStack(path: $path) {
     Group {
      switch tab {
      case 1: CalendarView(path: $path, adding: $adding, initialDate: widgetDay ?? Date()).id(widgetDay)
      case 2: RoutinesView(path: $path, adding: $adding)
      case 3: SettingsView()
      case 4: MacGoalsView(path:$path)
      default: HomeView(path: $path, adding: $adding)
      }
     }
     .frame(maxWidth:.infinity,maxHeight:.infinity)
     .background(Brand.background.ignoresSafeArea())
     .navigationDestination(for: Route.self) { destination($0) }
    }
   }
  } else {
   mobileWorkspace
  }
  #else
  mobileWorkspace
  #endif
 }

 #if targetEnvironment(macCatalyst)
 private func sidebarButton(_ title: String, _ icon: String, _ index: Int) -> some View {
  Button { tab = index; path.removeAll() } label: {
   Label(title, systemImage: icon).frame(maxWidth:.infinity,alignment:.leading)
    .brandFont(15,weight:tab == index && path.isEmpty ? 800:600)
    .foregroundStyle(tab == index && path.isEmpty ? Brand.orange:Brand.ink)
    .padding(.horizontal,12).padding(.vertical,13)
    .frame(maxWidth:.infinity,minHeight:48,alignment:.leading)
    .background(tab == index && path.isEmpty ? Brand.peach.opacity(0.65):Color.clear,in:RoundedRectangle(cornerRadius:12))
    .contentShape(Rectangle())
  }.buttonStyle(FullHitButtonStyle())
  .accessibilityIdentifier("mac-tab-\(index)")
  .accessibilityAddTraits(tab == index && path.isEmpty ? [.isSelected] : [])
 }
 #endif

 private var mobileWorkspace: some View {
  NavigationStack(path:$path){
   Group{
    if !model.ready{VStack(spacing:20){BrandMark();ProgressView("Kayıtların açılıyor…");if let error=model.error{Text(error)}}}
    else if model.showWelcome{WelcomeView()}
    else{TabView(selection:$tab){HomeView(path:$path,adding:$adding).tabItem{Label("Bugün",systemImage:"house")}.tag(0);CalendarView(path:$path,adding:$adding).tabItem{Label("Takvim",systemImage:"calendar")}.tag(1);RoutinesView(path:$path,adding:$adding).tabItem{Label("Rutinler",systemImage:"square.3.layers.3d")}.tag(2);SettingsView().tabItem{Label("Ayarlar",systemImage:"gearshape")}.tag(3)}.toolbarBackground(Brand.background,for:.tabBar).toolbarBackground(.visible,for:.tabBar)}
   }
   .background(Brand.background.ignoresSafeArea()).foregroundStyle(Brand.ink)
   .navigationDestination(for:Route.self){route in destination(route)}
  }
 }
 @ViewBuilder private func destination(_ route:Route)->some View {
  Group{switch route{
  case .report: ReportIssueView()
  case .goals: MacGoalsView(path:$path)
   case .goal(let uid):GoalDestinationView(uid:uid,path:$path)
  case .plan(let uid):PlanDetailView(uid:uid,path:$path)
  case .focus(let uid):FocusView(uid:uid)
  case .insights:InsightsView()
  case .search:SearchView(path:$path)
  case .account:AccountView()
  case .reminders:ReminderSettingsView()
  case .voice:VoiceSettingsView()
  case .privacy:PrivacyView()
  case .data:DataView()
  case .about:AboutView()
  }}.frame(maxWidth:.infinity,maxHeight:.infinity)
   .background(Brand.background.ignoresSafeArea())
   .toolbarBackground(Brand.background,for:.navigationBar)
   .toolbarBackground(.visible,for:.navigationBar)
 }

}
struct WelcomeView:View {
 @EnvironmentObject var model:RotamModel
 var body:some View{ScrollView{VStack(alignment:.leading,spacing:28){BrandMark().padding(.top,28);Text(model.notificationStep ? "Zamanı gelince\nhaberin olsun.":"Bugün,\nsenin ritmin.").brandFont(42,weight:800).fixedSize(horizontal:false,vertical:true);Text(model.notificationStep ? "Planların ve rutinlerin için hatırlatmalar. Kontrol her zaman sende.":"Planlarını anlat, gününü birlikte düzenleyelim.").brandFont(19).foregroundStyle(Brand.muted)
   HeroCard{VStack(alignment:.leading,spacing:24){Image(systemName:model.notificationStep ? "bell":"point.bottomleft.forward.to.point.topright.scurvepath").font(.system(size:90,weight:.light)).foregroundStyle(Brand.ink).frame(maxWidth:.infinity).padding(.vertical,34);Diamond()}}action:{EmptyView()}
   if model.notificationStep{Button("Hatırlatmaları etkinleştir"){Task{_ = await ReminderService.shared.request();model.finishWelcome();await ReminderService.shared.reschedule()}}.buttonStyle(PrimaryButton());Button("Şimdi değil"){model.finishWelcome()}.buttonStyle(QuietButton())}
   else{GoogleAccountButton();Button("Hesapsız devam et"){model.notificationStep=true}.buttonStyle(QuietButton());Text("Google hesabı cihazlar arası bağlantı içindir. Verilerin, eşitlemeyi ayrıca onayladığında aktarılır.").brandFont(14).foregroundStyle(Brand.muted)}
  }.padding(24).frame(maxWidth:680)}.background(Brand.background)}
}
