#### SMARTY DISCLAIMER: Subject to the terms of the associated license agreement, this software is freely available for your use. This software is FREE, AS IN PUPPIES, and is a gift. Enjoy your new responsibility. This means that while we may consider enhancement requests, we may or may not choose to entertain requests at our sole and absolute discretion.

# SmartyStreets Java SDK

The official client libraries for accessing SmartyStreets APIs from Java (and JRE-based languages)

Compatible with Java 17 and later.

You may have noticed this page is curiously sparse. Don't panic, there's [documentation](https://smartystreets.com/docs/sdk/java) and [examples](src/main/java/examples).

When using this library in an Android project, be sure to exclude commons-logging and httpclient as they will conflict with classes provided by Android.

## Android below API 34

The default serializer uses Jackson 3. Jackson 3 calls `Class.isRecord()`, which Android adds only at API 34. On Android API 33 and lower, the default serializer fails with `java.lang.NoSuchMethodError: No virtual method isRecord()Z`.

If your app supports Android below API 34, use `Jackson2Serializer`:

1. Add Jackson 2, version 2.21 or later, to your build. The SDK declares it as an optional dependency, so your build does not get it automatically.
   Older 2.x versions fail with `NoSuchFieldError` when you create a `Jackson2Serializer`.

    ```groovy
    dependencies {
        implementation 'com.smartystreets.api:smartystreets-java-sdk:<version>'
        implementation 'com.fasterxml.jackson.core:jackson-databind:2.21.8'
    }
    ```

2. Give a `Jackson2Serializer` to the client builder:

    ```java
    ClientBuilder builder = new ClientBuilder(credentials)
            .withSerializer(new Jackson2Serializer());
    ```

Keep the Jackson 3 dependency. The SDK still uses it to read error messages from the API, and that code does not call `Class.isRecord()`.

[Apache 2.0 License](src/main/resources/LICENSE.txt)

---

[![asciicast](https://asciinema.org/a/122130.png)](https://asciinema.org/a/122130)

---
