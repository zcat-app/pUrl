# Realm native dependency

The application uses a locally rebuilt Realm Java 10.19.0 AAR with OpenSSL
3.5.10 for arm64-v8a, armeabi-v7a and x86_64. The Realm Java classes, resources
and database schema come from the original release. The native source pins
and notices are listed in the [Realm source index](../../corresponding-source/realm-sources.json).

Use JDK 25, Linux x86-64 Android NDK r30, CMake 4.5.1, GNU Make and Perl.
Provide the four pinned source archives listed in `rebuild.py`, the original
Realm Android Library 10.19.0 AAR and POM, and the original Realm compile
classpath. Include the Android 37.2 platform JAR, Realm annotations 10.19.0,
BSON 3.12.1, RxAndroid 2.1.1 classes, RxJava 2.1.5, Reactive Streams 1.0.1,
ReLinker 1.4.3 classes, FindBugs annotations 3.0.1, JSR-305 3.0.2, JetBrains
annotations 23.0.0, Kotlin standard library 2.2.21 and coroutines core JVM 1.8.1.

Run `python3 tools/realm-native-rebuild/rebuild.py --help` for the argument
names. Use an unused work directory and a local Maven repository directory
for the output. The packaging check compares the JNI exports, Android system
library dependencies and ELF architecture against the original AAR. It checks
16 KiB ELF LOAD alignment and the OpenSSL version on all three builds.

Supply the finished local Maven directory as `purlRealmMaven` when running
Gradle. The default directory is `vendor/realm/maven`. Keep generated artefacts,
local SDK paths and working directories outside the release source tree.
