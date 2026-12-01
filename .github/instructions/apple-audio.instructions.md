---
description: Swift audio callbacks, microphone permissions and local Catalyst testing
applyTo: 'ios/Rotam/App/**,scripts/mac/**,ios/MacSigning/**'
---

Apple Speech permission and recognition callbacks are not guaranteed to execute
on the main queue. In a `@MainActor` type, explicitly mark those callbacks
`@Sendable`, extract Sendable values, then use `Task { @MainActor in ... }`
before mutating UI state. An inherited actor-isolated permission closure caused
a real `_dispatch_assert_queue_fail` crash under Swift 6.

Activate the audio session for Mac Catalyst too, before obtaining the engine’s
input format. Verify nonzero hardware sample rate and channels before installing
a tap. The sandboxed Mac app needs `com.apple.security.device.microphone` as
well as the audio-input entitlement and microphone/speech usage descriptions.

Test microphone access by launching the signed app through Launch Services
(Finder or the native app tool), not by executing its binary as a child of the
coding editor. Direct execution can attribute TCC requests to the editor and
abort despite valid usage strings in the app. The local launcher bootstraps
the Debug credential in a separate process before a normal application launch.

Recording completion must end audio and wait for final recognition; cancellation
must invalidate the session before cancelling callbacks. Keep the typed prefix,
reject late callbacks, and never send the text or save a plan automatically.
Verify start, finish, cancel, repeated capture and speech playback on the actual
signed Mac build; successful compilation alone does not validate audio.
