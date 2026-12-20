# Keep XML pull parser API used by DOCX/XLSX parsers on Android runtime
-keep class org.xmlpull.v1.** { *; }

# Keep DocumentType enum values referenced by name/serialization
-keepclassmembers enum com.sani.docviewer.reader.parser.DocumentType {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep ThemeMode enum values referenced by name/key
-keepclassmembers enum com.sani.docviewer.reader.data.ThemeMode {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Preserve line numbers for clean crash diagnostics without shipping debug info
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
