import SwiftUI
import GoogleSignIn

/// Uses Google's own button artwork and accessibility behavior.
struct GoogleAccountButton:View {
 @EnvironmentObject var model:RotamModel
 @Environment(\.colorScheme) private var scheme
 var body:some View {
  HStack(spacing:12) {
   GoogleButtonRepresentable(dark:scheme == .dark,enabled:!model.busy){Task{await model.signIn()}}
    .frame(width:240,height:50)
   if model.busy{ProgressView().accessibilityLabel("Google hesabı bağlanıyor")}
  }.frame(maxWidth:.infinity,alignment:.leading)
 }
}
private struct GoogleButtonRepresentable:UIViewRepresentable {
 let dark:Bool
 let enabled:Bool
 let action:()->Void
 func makeCoordinator()->Coordinator{Coordinator(action)}
 func makeUIView(context:Context)->GIDSignInButton {
  let button=GIDSignInButton()
  button.style = .wide
  button.addTarget(context.coordinator,action:#selector(Coordinator.signIn),for:.touchUpInside)
  return button
 }
 func updateUIView(_ button:GIDSignInButton,context:Context){button.colorScheme=dark ? .dark:.light;button.isEnabled=enabled;context.coordinator.action=action}
 final class Coordinator:NSObject {
  var action:()->Void
  init(_ action:@escaping()->Void){self.action=action}
  @objc func signIn(){action()}
 }
}
