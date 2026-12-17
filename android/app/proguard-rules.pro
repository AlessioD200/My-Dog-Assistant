# kotlinx.serialization: behoud de gegenereerde serializers.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers @kotlinx.serialization.Serializable class app.mydog.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
