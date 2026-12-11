# Self-update: the GitHub release JSON and the cached update are read with kotlinx.serialization. The library ships
# its own R8 rules; these keep the updater's generated serializers explicitly, so a shrinker change cannot break
# the update check without a failing build.
-keepclassmembers class dev.podhod.app.update.** {
    *** Companion;
}
-keepclasseswithmembers class dev.podhod.app.update.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.podhod.app.update.**$$serializer { *; }
