import XCTest

@MainActor final class RotamUITests:XCTestCase {
 func testReviewOutcomesKeepCategoryAndOnlyDeletionOffersUndo(){
  let app=XCUIApplication();app.launchArguments=["-ui-testing","-review-status-seed"]
  app.launchEnvironment["ROTAM_UI_TEST_RUN"]=UUID().uuidString
  app.launch()
  XCTAssertTrue(app.buttons["review-not-done"].waitForExistence(timeout:15))
  app.buttons["review-not-done"].tap()
  let second=app.staticTexts["review-title"]
  let moved=NSPredicate(format:"label == %@","Çiçekleri sulama")
  expectation(for:moved,evaluatedWith:second);waitForExpectations(timeout:8)
  XCTAssertFalse(app.otherElements["timed-notice"].exists)
  app.buttons["review-done"].tap()
  XCTAssertTrue(app.buttons["review-close"].waitForNonExistence(timeout:8))
  let skipped=app.buttons["plan-status-review-fixture-a"],done=app.buttons["plan-status-review-fixture-b"]
  XCTAssertTrue(skipped.waitForExistence(timeout:5));XCTAssertEqual(skipped.value as? String,"Yapılmadı")
  XCTAssertEqual(done.value as? String,"Tamamlandı")
  XCTAssertTrue(app.buttons["plan-open-review-fixture-a"].label.contains("Yapılmadı"))
  XCTAssertEqual(app.buttons["plan-open-review-fixture-a"].value as? String,"Kategori: Seramik")
  XCTAssertEqual(app.buttons["plan-open-review-fixture-b"].value as? String,"Kategori: Bahçecilik")
  let screenshot=XCTAttachment(screenshot:app.screenshot());screenshot.name="review-outcomes-home";screenshot.lifetime = .keepAlways;add(screenshot)
  XCTAssertFalse(app.buttons["Geri al"].exists)
  // Return one plan to unknown; its deletion is then recoverable in the welcome.
  done.tap()
  XCTAssertTrue(app.buttons["İncele"].waitForExistence(timeout:8))
  app.buttons["İncele"].tap()
  XCTAssertTrue(app.buttons["review-close"].waitForExistence(timeout:8))
  app.buttons["Kart seçenekleri"].tap()
  app.buttons["Planı sil"].tap()
  XCTAssertTrue(app.buttons["Geri al"].waitForExistence(timeout:5))
  app.buttons["Geri al"].tap()
  XCTAssertTrue(app.buttons["İncele"].waitForExistence(timeout:8))
  app.buttons["İncele"].tap()
  XCTAssertTrue(app.buttons["review-close"].waitForExistence(timeout:8))
 }

 func testReviewAppearsOnNormalLaunchAndRelaunchWithoutNotification(){
  let app=XCUIApplication();app.launchArguments=["-ui-testing","-review-seed"]
  app.launchEnvironment["ROTAM_UI_TEST_RUN"]=UUID().uuidString
  app.launch()
  XCTAssertTrue(app.buttons["review-close"].waitForExistence(timeout:15))
  app.buttons["review-close"].tap()
  XCTAssertTrue(app.buttons["review-close"].waitForNonExistence(timeout:3))
  app.terminate();app.launch()
  XCTAssertTrue(app.buttons["review-close"].waitForExistence(timeout:15))
  XCTAssertTrue(app.buttons["Yaptım"].exists)
  XCTAssertTrue(app.buttons["Yapmadım"].exists)
 }

 func testOfflineWelcomeAndManualPlanSurviveRelaunch(){
  let app=XCUIApplication();app.launchArguments=["-ui-testing"]
  app.launchEnvironment["ROTAM_UI_TEST_RUN"]=UUID().uuidString
  app.launch()
  if app.buttons["Hesapsız devam et"].waitForExistence(timeout:15){app.buttons["Hesapsız devam et"].tap();app.buttons["Şimdi değil"].tap()}
  #if targetEnvironment(macCatalyst)
  XCTAssertTrue(app.buttons["mac-tab-0"].waitForExistence(timeout:10))
  app.buttons["mac-add-plan"].tap()
  #else
  XCTAssertTrue(app.tabBars.buttons["Bugün"].waitForExistence(timeout:10))
  app.buttons["Plan ekle"].firstMatch.tap()
  #endif
  app.buttons["Kendin oluştur"].tap()
  let title=app.textFields["plan-title"]
  if title.waitForExistence(timeout:5){title.tap();title.typeText("iOS test plani")}
  else{let multiline=app.textViews["plan-title"];XCTAssertTrue(multiline.waitForExistence(timeout:5));multiline.tap();multiline.typeText("iOS test plani")}
  app.buttons["save-plan"].tap()
  XCTAssertTrue(app.navigationBars.buttons["Kapat"].waitForExistence(timeout:10));app.navigationBars.buttons["Kapat"].tap()
  XCTAssertTrue(app.staticTexts["iOS test plani"].firstMatch.waitForExistence(timeout:10))
  let screenshot=XCTAttachment(screenshot:app.screenshot());screenshot.name="native-today";screenshot.lifetime = .keepAlways;add(screenshot)
  app.terminate();app.launch();XCTAssertTrue(app.staticTexts["iOS test plani"].firstMatch.waitForExistence(timeout:15))
  #if targetEnvironment(macCatalyst)
  app.buttons["mac-tab-1"].tap()
  XCTAssertTrue(app.buttons["mac-tab-2"].exists)
  app.buttons["mac-tab-2"].tap()
  app.buttons["mac-tab-4"].tap()
  XCTAssertTrue(app.buttons["Hedef ekle"].waitForExistence(timeout:5))
  app.buttons["mac-sync"].tap()
  XCTAssertTrue(app.buttons["Google hesabını bağla"].waitForExistence(timeout:5))
  app.buttons["mac-tab-3"].tap()
  #else
  app.tabBars.buttons["Ayarlar"].tap()
  #endif
  XCTAssertTrue(app.staticTexts["Hesabım"].waitForExistence(timeout:5))
  let settings=XCTAttachment(screenshot:app.screenshot());settings.name="native-settings";settings.lifetime = .keepAlways;add(settings)
 }
}
