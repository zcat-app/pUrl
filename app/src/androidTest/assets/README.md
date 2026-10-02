# Legacy Realm fixture

`realm-10.15.1.realm` is synthetic test data, generated on API 36 with the original
Realm Java 10.15.1 dependency at baseline `ef672f7`, before P-005 upgraded Realm.
It contains two `UrlRecord` rows at schema version 1, including Unicode, raw URL
encoding, nullable fields, and timestamps. No user data is included.

SHA-256: `46aad318fe38d195467517cb9da76864257b8b875475a91a8f099c89519f9b4a`.

To reproduce, use a separate checkout of `ef672f7`, copy
`scripts/fixtures/RealmUpgradeTest.java` from the upgraded tree into that checkout's
`app/src/androidTest/java/crypto/crab/app/purl/model/`, build with its documented
JDK 21, and run `RealmUpgradeTest#generateLegacyFixture` on an API 36 test device.
The generator writes a `REALM_FIXTURE_BASE64=` line to its captured instrumentation
Logcat (the fixture is entirely synthetic). Decode that value from the test's
`logcat-…RealmUpgradeTest-generateLegacyFixture.txt` under
`app/build/outputs/androidTest-results/connected/debug/`. This works even when
Gradle uninstalls the target package immediately after the test.

The generator is deliberately outside the current Android test source set. Never
regenerate the legacy asset with the upgraded Realm library. Binary bytes may vary
between fresh generations; the committed hash identifies this exact evidence.
The current `RealmUpgradeTest` copies this asset into an isolated database, opens
it without a deletion fallback, validates every field, updates a record, and reopens.
