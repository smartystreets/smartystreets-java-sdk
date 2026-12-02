# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build Commands

```bash
make test              # Run unit tests (mvn test)
make integration-test  # Run integration tests (requires SMARTY_AUTH_ID and SMARTY_AUTH_TOKEN env vars)
make compile           # Clean, then compile
make clean             # Clean and reset version files
make publish           # Full publish workflow with version updates
```

Android smoke test (`android-smoke/`, runs in CI on an API 26 emulator; needs an Android SDK and emulator locally):
```bash
mvn -B -ntp install -DskipTests -DskipITs -Dgpg.skip
cd android-smoke && gradle connectedDebugAndroidTest
```

Run a single test class:
```bash
mvn test -Dtest=ClientTest
```

Run a single test method:
```bash
mvn test -Dtest=ClientTest#testMethodName
```

## Architecture

This is the official SmartyStreets Java SDK for address validation and geocoding APIs. Requires Java 17+.

### Dependencies

- **Jackson 2.x** (`com.fasterxml.jackson.core:jackson-databind`) for JSON serialization. Do not upgrade to Jackson 3.x: it requires Android API 34+. `SmartySerializer` pins the Jackson 3 defaults that releases 5.1.0-7.4.0 shipped with; `SmartySerializerTest` guards them.
- **OkHttp 5.x** (`com.squareup.okhttp3:okhttp-jvm`) for HTTP
- **JUnit 4** + **Mockito 5** for testing

### Version Management

`pom.xml` version and `Version.java` both contain `0.0.0` as a placeholder. **DO NOT EDIT** — these are updated automatically by the build job during release.

### Sender Chain (Decorator Pattern)

HTTP requests flow through a chain of decorators, each implementing `Sender`. Built bottom-up in `ClientBuilder.buildSender()`:

```
LicenseSender → RetrySender → URLPrefixSender → SigningSender →
CustomQuerySender → CustomHeaderSender → StatusCodeSender → SmartySender
```

- `SmartySender`: OkHttp-based HTTP client (innermost)
- `StatusCodeSender`: Maps HTTP status codes to exceptions (401→BadCredentialsException, etc.)
- `CustomHeaderSender`/`CustomQuerySender`: Added conditionally when custom headers/queries are configured
- `SigningSender`: Adds authentication credentials to the request
- `RetrySender`: Exponential backoff, handles 429 rate limiting
- `LicenseSender`: Adds license query parameter (outermost)

### API Module Pattern

Each API (us_street, us_zipcode, international_street, etc.) follows the same structure:
- `Client.java`: Sends lookups and populates results. Implements `Closeable` — must be closed to shut down OkHttp threads.
- `Lookup.java`: Input container for address/parameters
- `Batch.java`: Container for 1-100 lookups (batch operations)
- `Candidate.java` or `Result.java`: Output container with validated data

Single lookups are sent as GET with query parameters. Batch (2+) lookups use POST with a JSON body.

### Key Entry Points

- `ClientBuilder.java`: Fluent builder for creating API clients
- `src/main/java/com/smartystreets/api/{api_name}/Client.java`: Per-API client implementations
- `src/main/java/examples/`: Usage examples for each API

### Credentials

- `StaticCredentials`: Auth ID + Auth Token (server-to-server)
- `SharedCredentials`: Web Token + Referer (browser/mobile)
- Embedded/website keys are GET-only — not valid for batch (POST) requests or the US Extract API (POST-only): https://www.smarty.com/docs/cloud/authentication

### Test Mocks

Test doubles are in `src/test/java/com/smartystreets/api/mocks/`:
- `MockSender`, `RequestCapturingSender`: Capture and verify requests
- `FakeSerializer`, `FakeSleeper`, `FakeLogger`: Stub implementations

## Supported APIs

- US Street Address (`us_street/`)
- US ZIP Code (`us_zipcode/`)
- US Reverse Geo (`us_reverse_geo/`)
- US Autocomplete (`us_autocomplete/`)
- US Autocomplete Pro (`us_autocomplete_pro/`)
- US Extract (`us_extract/`)
- US Enrichment (`us_enrichment/`)
- International Street (`international_street/`)
- International Autocomplete (`international_autocomplete/`)
- International Postal Code (`international_postal_code/`)
