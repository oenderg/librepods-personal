// Framework classes the public android.jar leaves out, for compiling against only. Nothing here is packaged.
plugins {
    `java-library`
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}
