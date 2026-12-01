# Android smoke test

A small, standalone Gradle project that runs the SDK on a real Android runtime.
It is not part of the Maven build and is not published.

It uses the SDK as an Android app would: it gets
`com.smartystreets.api:smartystreets-java-sdk:0.0.0` from your local Maven
repository (`~/.m2`), so Gradle resolves the SDK's published transitive
dependencies (Jackson, `okhttp-jvm`). The instrumented tests in
`src/androidTest` do these checks:

- `SerializerSmokeTest`: Deserializes US Street, International Street and US ZIP Code
  responses with `SmartySerializer`, and serializes US Street lookups.
- `ClientSmokeTest`: Sends lookups through the real US Street client and OkHttp to a
  loopback stub server. It covers a single GET lookup, a POST batch and a 401 response.

CI runs these tests on an API 26 emulator (the minimum supported Android
version) in the `android-smoke` job of `.github/workflows/test.yml`.

## Run locally

You need JDK 17, Maven, Gradle 8.14.x, the Android SDK (`ANDROID_HOME` set) and a
running emulator or a connected device. Use API 26 to match CI.

```bash
# From the repository root: install the SDK as version 0.0.0 into ~/.m2
mvn -B -ntp install -DskipTests -DskipITs -Dgpg.skip

# Run the instrumented tests on the connected emulator or device
cd android-smoke
gradle connectedDebugAndroidTest
```

Test reports are in `android-smoke/build/reports/androidTests/`.

There is no Gradle wrapper in this directory. CI installs Gradle with
`gradle/actions/setup-gradle`.

Run `mvn install` again after each change to the SDK. Gradle uses the jar that
is in `~/.m2`, not the source in this repository.
