# Proposal: Android crash with Jackson 3 below API 34

- ClickUp: 86bd43txe ("[java-sdk] 5.1.0+ crashes on Android below API 34")
- GitHub issue: smartystreets/smartystreets-java-sdk#98
- Branch: `shaylee/CU-86bd43txe-android-jackson-crash` (from `master`)
- Mode: propose, then implement

## 1. Result: the crash is real

The SDK crashes on Android API 33 when it reads or writes any API model with the default `SmartySerializer`.
The cause is one call in Jackson 3: `Class.isRecord()`.
Android adds this method only at API 34.

### 1.1 Device test

The test ran on the `Pixel_API_33` emulator (`sdk_gphone64_arm64`, API 33, ART).
It used the SDK jar from `mvn package` on `master` and its runtime dependencies (`jackson-databind` 3.1.7, `jackson-core` 3.1.7, `jackson-annotations` 2.21, OkHttp 5.3.2).

The test does these steps:

1. It compiles a small check program (`AndroidCheck.java`) against the SDK jar.
2. It converts the program and all jars to DEX with D8 9.4.14 (`--min-api 26`). D8 is the dexer that an Android Gradle build uses.
3. It pushes the DEX jar to the emulator and runs it on ART with `app_process`.

The test app is outside the repo, at `~/.claude/overnight/scratch/86bd43txe-android/`.
The program uses the US Street fixture from `src/test/java/com/smartystreets/api/us_street/CandidateTest.java`.

Result before the fix:

| Case | Result |
|---|---|
| `SmartySerializer.deserialize` of the US Street fixture | FAIL: `NoSuchMethodError` |
| `SmartySerializer.serialize` of a US Street `Lookup` | FAIL: `NoSuchMethodError` |
| `StatusCodeSender` with a 401 JSON error body (Jackson 3 tree model) | PASS |
| `ClientBuilder` with the default serializer, `us_street.Client.send()` | FAIL: `NoSuchMethodError` |

Stack trace (deserialize case, shortened in the middle):

```
java.lang.NoSuchMethodError: No virtual method isRecord()Z in class Ljava/lang/Class; or its super classes (declaration of 'java.lang.Class' appears in /apex/com.android.art/javalib/core-oj.jar)
	at tools.jackson.databind.JavaType.isRecordType(JavaType.java:309)
	at tools.jackson.databind.introspect.BasicClassIntrospector.collectProperties(BasicClassIntrospector.java:239)
	at tools.jackson.databind.introspect.BasicClassIntrospector.introspectForDeserialization(BasicClassIntrospector.java:195)
	...
	at tools.jackson.databind.ObjectMapper._readMapAndClose(ObjectMapper.java:2640)
	at tools.jackson.databind.ObjectMapper.readValue(ObjectMapper.java:1649)
	at com.smartystreets.api.SmartySerializer.deserialize(SmartySerializer.java:27)
	at com.smartystreets.api.us_street.Client.send(Client.java:55)
	at com.smartystreets.api.us_street.Client.send(Client.java:29)
```

The serialize case fails at the same frame, through `BasicClassIntrospector.introspectForSerialization` and `SmartySerializer.serialize(SmartySerializer.java:16)`.

### 1.2 Jackson source reference

- Jackson 3.1.7, `tools.jackson.databind.util.ClassUtil.isRecordType(Class)` calls `Class.isRecord()` directly (`javap -c`: `invokevirtual java/lang/Class.isRecord:()Z`).
- `tools.jackson.databind.JavaType.isRecordType()` calls it too (frame `JavaType.java:309` above). `MapperConfigBase`, `BeanDeserializer`, `NativeImageUtil` and `RecordUtil` also refer to `Class.isRecord` or `Class.getRecordComponents`.
- Bean introspection runs this check for every POJO type. Thus every model in the SDK hits it.
- Jackson 2.21.8 does not call `Class.isRecord()` directly. Its `ClassUtil.isRecordType` uses a reflective `Method` (`IS_RECORD`) and returns `false` when the method does not exist. Thus Jackson 2 works on old Android.
- Upstream report: FasterXML/jackson-databind#4840.

### 1.3 Limits of the test

- The device result covers API 33 only. Lower API levels are not tested.
- The check runs on ART through `app_process`, not as an APK or an instrumented test. This machine has no Gradle and no Android build-tools, and the run rules forbid installs. ART, the boot class path and D8 are the same as for an app, so the `NoSuchMethodError` is the same.
- The API 34+ control did not run. The `pixel` AVD targets `system-images/android-35`, and that image is not on disk.
- The default HTTP transport (OkHttp `okhttp-jvm`) is not part of this check, except that it must load and build on ART.

## 2. Options

| # | Option | Cost | Risk | Breaking? |
|---|---|---|---|---|
| A | Go back to Jackson 2 (`com.fasterxml.jackson.core`) for all users | Medium: change `SmartySerializer`, `StatusCodeSender`, the example, the tests and `pom.xml`. | High for current users. Jackson 2 and 3 have different defaults (unknown properties, property order, null for primitives, enum `toString`). Users who pass Jackson 3 types or rely on the Jackson 3 dependency break. It reverses the 5.1.0 decision. | Yes: a public dependency change |
| B | Keep Jackson 3 as the default. Add an optional Jackson 2 serializer that users pass through the existing `Serializer` interface (`ClientBuilder.withSerializer`) | Low: one new class, one `optional` Maven dependency, tests, README | Low. Current users see no change: same default, same transitive dependencies. Android users must add `jackson-databind` 2.x to their own build. The two serializers must keep the same behavior (a parity test covers this). | No: additive |
| C | Publish a separate Android artifact (for example `smartystreets-java-sdk-android`) | High: a second artifact, a second release job, a Maven module split or a build profile, and long-term upkeep | Medium. Two artifacts can drift. Users can pull both by mistake. Release automation (`make publish`) must change. | Yes: a new artifact |
| D | Document a minimum of Android API 34. Change no code | Very low: README only | High for Android users. Apps with `minSdk` below 34 cannot use SDK 5.1.0 or later at all. | No, but it drops support |

## 3. Recommendation: option B

Option B fixes the crash for Android users. It does not change anything for current Java users, and it is not a breaking change.
Thus the stop rule (criterion 6) does not apply, and this branch implements it.

### 3.1 Public API changes

- New public class `com.smartystreets.api.Jackson2Serializer implements Serializer`, with a public no-argument constructor.
- No other public API change. `SmartySerializer`, `ClientBuilder`, `StatusCodeSender`, the senders and the request and response classes do not change.

### 3.2 Dependency changes

- New dependency `com.fasterxml.jackson.core:jackson-databind` 2.21.8, with `<optional>true</optional>`.
  - Maven and Gradle do not pass optional dependencies to consumers. Thus the dependency tree of current users does not change.
  - Version 2.21.x uses `jackson-annotations` 2.21. Jackson 3.1.7 uses the same version, so the shared annotations jar does not change.
- `tools.jackson.core:jackson-databind` 3.1.7 stays a normal dependency and stays the default.
- Android users still need Jackson 3 on the class path. `StatusCodeSender` uses the Jackson 3 tree model to read error bodies, and that path works on API 33 (see 1.1).
- The stock `jar-with-dependencies` descriptor includes the project's optional dependencies. With it, the fat jar got 1,108 unrelocated Jackson 2 entries. These could mix with another Jackson 2 version on a user's class path. Thus the build now uses `src/assembly/jar-with-dependencies.xml`. It is a copy of the stock descriptor that excludes `com.fasterxml.jackson.core:jackson-databind` and `jackson-core`. The artifact name and classifier do not change. The fat jar is now the same as on `master`, plus `com/smartystreets/api/Jackson2Serializer.class`. Fat-jar users who want `Jackson2Serializer` add Jackson 2 themselves, the same as Maven and Gradle users.

### 3.3 Behavior of `Jackson2Serializer`

Jackson 3 changed many defaults from Jackson 2. `Jackson2Serializer` sets the Jackson 2 mapper to the Jackson 3 defaults that can change the SDK's JSON:

- `DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES`: off
- `DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES`: on
- `DeserializationFeature.FAIL_ON_TRAILING_TOKENS`: on
- `DeserializationFeature.READ_ENUMS_USING_TO_STRING`: on
- `SerializationFeature.WRITE_ENUMS_USING_TO_STRING`: on
- `SerializationFeature.FAIL_ON_EMPTY_BEANS`: off
- `SerializationFeature.FAIL_ON_ORDER_MAP_BY_INCOMPARABLE_KEY`: off
- `MapperFeature.SORT_PROPERTIES_ALPHABETICALLY`: on
- `MapperFeature.USE_GETTERS_AS_SETTERS`: off
- `MapperFeature.ALLOW_FINAL_FIELDS_AS_MUTATORS`: off
- `MapperFeature.DEFAULT_VIEW_INCLUSION`: off
- `MapperFeature.FIX_FIELD_NAME_UPPER_CASE_PREFIX`: on
- `MapperFeature.ALLOW_VOID_VALUED_PROPERTIES`: on
- `JsonWriteFeature.COMBINE_UNICODE_SURROGATES_IN_UTF8`: on (Jackson 3 writes an emoji as one UTF-8 character, and Jackson 2 writes it as two `\u` escapes)
- Property inclusion `NON_NULL` for values, and `USE_DEFAULTS` for content, the same as `SmartySerializer` (`withValueInclusion(NON_NULL)`). Do not use the Jackson 2 shortcut `serializationInclusion(NON_NULL)`: it also drops null values inside maps, for example a null custom parameter in the `us_street.Lookup` `@JsonAnyGetter` map.

The list comes from a comparison of the default feature flags of Jackson 3.1.7 `JsonMapper` and Jackson 2.21.8 `ObjectMapper`. Date and time flags are not in the list, because no SDK model uses `java.time` or `java.util.Date`.
The test `Jackson2SerializerTest.testFeatureFlagsMatchJackson3Defaults` compares each databind feature and each JSON read and write feature that exists in both versions. The test found the last three flags in the list. `ESCAPE_FORWARD_SLASHES` and `ESCAPE_NON_ASCII` are off in both versions. If a later Jackson version changes a default, this test fails.

One difference stays: Jackson 3 exceptions extend `RuntimeException`, and Jackson 2 exceptions extend `IOException`. Thus `Jackson2Serializer` reports bad JSON as an `IOException`, which the `Serializer` interface already declares.

`Jackson2Serializer` builds the mapper one time and keeps it. A configured Jackson 2 `ObjectMapper` is thread-safe.

### 3.4 Usage for Android users

```groovy
dependencies {
    implementation 'com.smartystreets.api:smartystreets-java-sdk:<version>'
    implementation 'com.fasterxml.jackson.core:jackson-databind:2.21.8'
}
```

```java
ClientBuilder builder = new ClientBuilder(credentials)
        .withSerializer(new Jackson2Serializer());
```

## 4. Layout

| File | Change |
|---|---|
| `pom.xml` | Add `com.fasterxml.jackson.core:jackson-databind` 2.21.8 as `optional`. Point the assembly plugin at the new descriptor. Do not change the version. |
| `src/assembly/jar-with-dependencies.xml` | New. The stock fat-jar descriptor without the Jackson 2 jars. |
| `src/main/java/com/smartystreets/api/Jackson2Serializer.java` | New class. |
| `src/test/java/com/smartystreets/api/Jackson2SerializerTest.java` | New. Same pattern as `SmartySerializerTest`. |
| `src/test/java/com/smartystreets/api/SerializerParityTest.java` | New. Reads one fixture for each response type with both serializers, and compares the two object graphs field by field and the JSON that each one writes. |
| `src/test/resources/serializer-parity/*.json` | New. 15 fixtures, copied from the existing model tests (one hand-written fixture for US Reverse Geo, which had none). |
| `README.md` | New "Android" section. |
| `doc/work-sessions/android-jackson-crash-proposal.md` | This file. |

Out of scope, and not changed: `Version.java`, the `pom.xml` version, the default serializer, `StatusCodeSender`, the sender chain, and the request and response classes.

## 5. Checklist

- [x] Add the optional Jackson 2 dependency to `pom.xml`. Show with `mvn dependency:tree` that the non-optional tree does not change.
- [x] Add `Jackson2Serializer` with the settings in 3.3.
- [x] Add `Jackson2SerializerTest` (serialize, deserialize, empty payload), same pattern as `SmartySerializerTest`.
- [x] Add `SerializerParityTest`: each response type gives the same result with both serializers. (The batch lookups are in `Jackson2SerializerTest`.)
- [x] Add the Android section to `README.md`.
- [x] Run `make test`. All tests pass.
- [x] Run the device check on API 33 with `ClientBuilder.withSerializer(new Jackson2Serializer())`. No crash.
- [x] Try the API 34+ control. Record the result.
- [x] Record the after-fix device result in this file (section 6).

## 6. Result after the fix

### 6.1 Unit tests

`make test`: 271 tests, 0 failures (229 before the change, plus 12 in `Jackson2SerializerTest` and 30 in `SerializerParityTest`).

Each mapper setting in 3.3 is needed. When the setting is removed, at least one test fails. A test run with field and setter detection turned off in `Jackson2Serializer` made 4 parity cases fail, so the field-by-field comparison finds mapping differences.

### 6.2 Dependency tree

`mvn dependency:tree` before and after differs only in these two lines. Both are optional, so consumers do not get them:

```
+- com.fasterxml.jackson.core:jackson-databind:jar:2.21.8:compile (optional)
|  \- com.fasterxml.jackson.core:jackson-core:jar:2.21.8:compile (optional)
```

`jackson-annotations` stays at 2.21.

Fat jar: `unzip -Z1` of `target/smartystreets-java-sdk-0.0.0-jar-with-dependencies.jar` on `master` and on this branch differ by one entry, `com/smartystreets/api/Jackson2Serializer.class`. It has 0 Jackson 2 `databind` or `core` entries, 76 `jackson-annotations` entries and 941 Jackson 3 `databind` entries.

### 6.2a Review round 1

- Null map values: `Jackson2Serializer` first used `serializationInclusion(NON_NULL)` and dropped `"k":null` for a null custom parameter. Fixed. Two byte-comparison tests (a `us_street` batch with a null custom parameter, and a plain map with a null value) failed before the fix and pass after it.
- Fat jar: fixed with the custom descriptor (see 3.2). No unit test covers it, because `make test` runs before `package` builds the fat jar. The `unzip -Z1` comparison above is the check.
- The device check and the JVM control ran again on the final code, with the same results as below.

### 6.3 Device check on API 33

Same emulator (`Pixel_API_33`, API 33), same D8 and `app_process` steps as in 1.1. The SDK jar is from `mvn package` on this branch.

Mode `jackson2` (the documented Android setup):

```
vm=2.1.0 SDK_INT=33 mode=jackson2
PASS  ClientBuilder default transport (OkHttp) builds
PASS  StatusCodeSender 401 error body (Jackson 3 readTree)
PASS  Jackson2Serializer.deserialize(us_street fixture)
PASS  Jackson2Serializer.serialize(Lookup)
PASS  ClientBuilder.withSerializer(Jackson2Serializer), us_street send()
PASS  ClientBuilder.withSerializer(Jackson2Serializer), 401 error body
RESULT: ALL PASS
```

Mode `default` on this branch still fails the 3 default-serializer cases with the same `NoSuchMethodError`. This is expected: the default serializer does not change for current users.

JVM control (host JDK 25, not Android): the branch's SDK jar with the `master` dependencies only, thus without Jackson 2 on the class path. Mode `default` passes all 5 cases. Thus the default path does not need Jackson 2, and the check program passes where `Class.isRecord()` exists.

### 6.4 API 34+ control

Not run. The `pixel` AVD targets `system-images/android-35/google_apis/arm64-v8a/`, and that directory does not exist. The emulator stopped after about 5 seconds with `FATAL | Cannot find AVD system path`. The run rules forbid installing the image.

### 6.5 Remaining risks

- The device result covers API 33 only.
- The Jackson 3 tree model in `StatusCodeSender` works on API 33 with Jackson 3.1.7. A later Jackson 3 version can change this. The device check covers it, but the unit tests cannot.
- `Jackson2Serializer` must follow future model changes. The parity tests cover the current models and fixtures only. A new model needs a new fixture in `SerializerParityTest`.
- The default HTTP transport (OkHttp `okhttp-jvm`) builds on API 33, but this check sends no real HTTP request.
