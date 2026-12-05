#if DEBUG
import Foundation
/// Synthetic network checks: no personal context and no approval/write operation.
@MainActor enum GoalAiDiagnostics {
 static func run(_ model:RotamModel)async{
  do{
   guard let owner=model.account?.uid else{throw RotamDataError.invalid("Giriş gerekli.")}
   let cases=[("book","240 sayfalık kitabı bitirmek istiyorum. Henüz başlamadım, bitiş tarihi yok. Sentetik test; yalnız taslak."),("project","Bir uygulamayı yayımlamak istiyorum. Tasarım, geliştirme, test ve yayın hazırlığını alt hedeflere ayır. Her gün 30 dakika geliştirme rutini öner. Başlangıç aşamasındayım, tarih yok. Sentetik test; yalnız taslak.")]
   for(kind,request)in cases{let started=Date(),draft=try await model.gateway.goalDraft(request,plans:[],owner:owner);try draft.validate();let valid=kind=="book" ? draft.rows("goals").contains{$0["mode"]?.string=="amount" && $0["target"]?.integer==240}:draft.rows("goals").count>=2 && !draft.rows("steps").isEmpty && !draft.rows("routines").isEmpty
    print("Native goal AI probe kind=\(kind) valid=\(valid) seconds=\(String(format:"%.2f",Date().timeIntervalSince(started)))")
    guard valid else{exit(1)}
   }
   let insight=try await model.gateway.goalInsight("Sentetik kitap hedefi:240 sayfa, bu hafta7+13sayfa gerçek kayıt, kalan220sayfa. Yanıtsız2plan var; başarısızlık bilgisi yok. Engel:hafta içi zaman az.",owner:owner)
   print("Native goal review probe valid=\(!insight.isEmpty && insight.count<=2000)");fflush(stdout);exit(0)
  }catch{print("Native goal AI probe valid=false errorType=\(type(of:error)) reason=\(error is RotamDataError ? error.localizedDescription : "connection")");fflush(stdout);exit(1)}
 }
}
#endif
