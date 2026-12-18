# iKawn Mirror for Android

Build a live virtual try-on in Kotlin with a front camera and a catalogue JPEG. Mirror SDK 1.0.0 supports Android 8.0 (API 26) and later. The compiled library is available under the [SDK licence](LICENSE) and [iKawn Terms of Use](https://ikawn.com/terms-and-conditions/). Previewing the sample is free. Live sessions use your Platform account and credits.

## Run Mirror Wardrobe

Use Java 17, Android SDK 36 and Gradle 8.14.5. Set ANDROID_HOME to your SDK directory.

```sh
git clone --branch 1.0.0 --depth 1 https://github.com/ikawn/mirror-android-sdk.git
cd mirror-android-sdk
shasum -a 256 -c SHA256SUMS
gradle installDebug
```

Open Mirror Wardrobe on your device. Select Denim or Rose to preview the reference photos. The app starts with the camera off. To enable live try-on, replace the null backend in [Wardrobe.kt](src/main/kotlin/com/ikawn/wardrobe/Wardrobe.kt) with an authenticated session provider. Rebuild, allow camera access, tap Start again and wait for live video. Choose a second garment, then tap Stop.

## Add the SDK to your app

Download [mirror-android-1.0.0.aar](https://github.com/ikawn/mirror-android-sdk/releases/download/1.0.0/mirror-android-1.0.0.aar) into your app module’s `libs` folder. Verify it against [SHA256SUMS](SHA256SUMS). Copy the restricted JitPack repository block from [settings.gradle.kts](settings.gradle.kts) alongside Google and Maven Central. The standalone AAR requires these dependencies in your app module.

```kotlin
dependencies {
    implementation(files("libs/mirror-android-1.0.0.aar"))
    implementation("io.livekit:livekit-android:2.25.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}
```

Use Kotlin 2.1.20 and Java 17 bytecode as in [the sample build](build.gradle.kts). Review the merged manifest. The [sample manifest](src/main/AndroidManifest.xml) removes microphone and screen capture features for a camera-only host. Keep permissions required by other app features. Request CAMERA at runtime before starting.

## Create sessions on your server

Authenticate the shopper. Bind each request UUID to one shopper, enforce usage limits, and reuse that UUID on retries. Send this request from your server only.

```http
POST https://api.ikawn.com/v1/sessions
Authorization: Bearer <server API key>
Idempotency-Key: <request UUID>
Content-Type: application/json

{"capability":"tryon","model":"mirror-1","resolution":"720p","queue":true}
```

Use a Platform key with native session transport enabled. Return the complete successful JSON, including queued responses, to that shopper over HTTPS with `Cache-Control: no-store`. Preserve `id`, `session_token`, `status`, `control_format` and `transport_handshake`. Keep the account key on the backend. Never log or persist session credentials. Retain the session ID on your server for usage reconciliation.

## Start and stop

Use one client per shopper. Provide your own authenticated backend and catalogue methods. The session provider returns a JSON string. Load JPEGs of at most 3,000,000 bytes. Use a dedicated, attached, empty FrameLayout in the foreground.

```kotlin
val client = MirrorClient(
    provider = MirrorSessionProvider { requestId, model ->
        backend.createSession(requestId, model.apiName)
    },
    referenceImage = { itemId -> catalogue.jpeg(itemId) }
)
val changes = MutableSharedFlow<UUID>(extraBufferCapacity = 1)
val job = scope.launch { client.tryOn(output, firstItemId, changes) }
// Once client.state reaches MirrorState.LIVE
changes.tryEmit(secondItemId)
// On Stop or background
job.cancel()
```

Use a lifecycle-bound scope and handle errors as in the sample. Wait for teardown before restarting. If state reaches CLEANUP_UNCONFIRMED, call `client.retryEnd()`. Reconcile provisional or absent `lastReceipt` values against [Platform usage](https://platform.ikawn.com/documentation/usage-billing).

## Optional buyer signals

Keep collection off until the shopper opts in. The sample leaves it off. After permission, call `client.setSignalsConsent(true)` before Start. The SDK reports try-on requests, first frames, garment changes and completion or failure for admitted sessions. Call the matching method only when a shopper takes that action.

```kotlin
client.record(MirrorIntent.PRODUCT_VIEWED, itemId)
client.record(MirrorIntent.PRODUCT_SAVED, itemId)
client.record(MirrorIntent.ADDED_TO_CART, itemId)
client.record(MirrorIntent.CHECKOUT_STARTED, itemId)
```

Use catalogue UUIDs only. Events attach to the latest Start, including up to 15 minutes after session creation. Checkout start does not establish a purchase. Reports cover 30 days and omit groups below five sessions.

The Android package name is read automatically at deployment and remains unverified. Consented signals include a random client-scoped UUID held in memory. Platform stores an account-specific digest. No hardware ID, advertising ID, image or prompt is included in events. On withdrawal call `client.setSignalsConsent(false)` to clear the UUID, cancel pending sends and request deletion for used, unexpired grants. Delivery is best effort. Start a new session after renewed consent. Expired grants or lost connections may require account-level deletion.
