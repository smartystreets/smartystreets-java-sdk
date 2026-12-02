#### SMARTY DISCLAIMER: Subject to the terms of the associated license agreement, this software is freely available for your use. This software is FREE, AS IN PUPPIES, and is a gift. Enjoy your new responsibility. This means that while we may consider enhancement requests, we may or may not choose to entertain requests at our sole and absolute discretion.

# SmartyStreets Java SDK

The official client libraries for accessing SmartyStreets APIs from Java (and JRE-based languages)

Compatible with Java 17 and later.

You may have noticed this page is curiously sparse. Don't panic, there's [documentation](https://smartystreets.com/docs/sdk/java) and [examples](src/main/java/examples).

When using this library in an Android project, be sure to exclude commons-logging and httpclient as they will conflict with classes provided by Android.

Android API level 26 or later is supported. The SDK uses Jackson 2.x for JSON because Jackson 3.x requires API level 34. The `android-smoke` project runs the SDK on an API 26 emulator in CI.

[Apache 2.0 License](src/main/resources/LICENSE.txt)

---

[![asciicast](https://asciinema.org/a/122130.png)](https://asciinema.org/a/122130)

---
