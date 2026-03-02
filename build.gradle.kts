// Top-level build file where you can add configuration options common to all sub-projects/modules.
buildscript {
    dependencies {
        classpath("com.google.dagger:hilt-android-gradle-plugin:2.48.1")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
}

// Deep clean task for resolving build cache issues
tasks.register<Delete>("deepClean") {
    group = "cleanup"
    description = "Deep clean of all build artifacts and caches"
    
    doFirst {
        println("🧹 Starting deep clean...")
    }
    
    // Delete all build directories
    delete(rootProject.buildDir)
    subprojects {
        delete(buildDir)
    }
    
    // Delete .gradle directory
    delete("$rootDir/.gradle")
    
    // Delete all generated directories
    delete(fileTree(rootDir) {
        include("**/build/")
        include("**/generated/")
    })
    
    // Delete IDEA caches
    delete("$rootDir/.idea/caches")
    delete("$rootDir/.idea/libraries")
    
    doLast {
        println("✅ Deep clean complete!")
        println("Next steps:")
        println("1. Click 'Sync Now' in Android Studio")
        println("2. Build -> Rebuild Project")
    }
}
