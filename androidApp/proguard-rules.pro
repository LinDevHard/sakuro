# Project-specific R8 rules belong here. Keep this file intentionally narrow:
# AndroidX, Compose, Kotlin serialization, Koin, Decompose, Coil, and Media3
# publish their own consumer rules or do not require reflection-based keeps.
#
# Add a rule only for a reproduced optimized-release failure. Broad rules such
# as `-keep class ** { *; }` hide problems and defeat release optimization.

# SMB (smbj): its event bus, mbassador, finds subscribers and instantiates its dispatchers by
# reflection. Without these rules every SMB connection fails in an optimized release.
-keepattributes RuntimeVisibleAnnotations
-keep @interface net.engio.mbassy.listener.**
-keepclassmembers class com.hierynomus.** {
    @net.engio.mbassy.listener.Handler <methods>;
}
-keep class * extends net.engio.mbassy.dispatch.HandlerInvocation {
    <init>(net.engio.mbassy.subscription.SubscriptionContext);
}
# Desktop-only paths of the same libraries that Sakuro never takes: filter expressions in
# mbassador, Kerberos sign-in in smbj, and an exception type of smbj-rpc.
-dontwarn javax.el.**
-dontwarn org.ietf.jgss.**
-dontwarn java.rmi.UnmarshalException
