import XCTest
#if canImport(RotamDomain)
@testable import RotamDomain
#else
@testable import Rotam
#endif
final class ReviewGestureTests:XCTestCase {
 func testDeliberateDirectionsRejectDiagonalAndUpward(){XCTAssertNil(ReviewGesture.direction(x:5,y:4));XCTAssertEqual(.right,ReviewGesture.direction(x:20,y:4));XCTAssertEqual(.left,ReviewGesture.direction(x:-20,y:4));XCTAssertEqual(.down,ReviewGesture.direction(x:4,y:20));XCTAssertEqual(.rejected,ReviewGesture.direction(x:40,y:40));XCTAssertEqual(.rejected,ReviewGesture.direction(x:0,y:-30))}
 func testLockCannotChangeActionAndTranslationIsBounded(){XCTAssertFalse(ReviewGesture.commits(.right,x:20,y:160));XCTAssertFalse(ReviewGesture.commits(.right,x:-150,y:0));XCTAssertFalse(ReviewGesture.commits(.down,x:0,y:80));XCTAssertTrue(ReviewGesture.commits(.down,x:0,y:100));XCTAssertEqual(120,ReviewGesture.travel(.left,x:-800,y:200),accuracy:0.001);XCTAssertFalse(ReviewGesture.commits(.rejected,x:200,y:200))}
}
