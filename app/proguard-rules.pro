# MoneyTrack release rules.
# Room generates its own keep rules; Compose ships consumer rules.
# Keep enum names if they are ever serialized by name.
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
