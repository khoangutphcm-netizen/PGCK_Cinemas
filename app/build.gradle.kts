plugins {
    alias(libs.plugins.android.application)
    id("com.google.gms.google-services")
}

android {
    namespace = "com.example.pgck2"
    buildFeatures { resValues = true }
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.pgck2"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        val stripeBackendUrl = providers.gradleProperty("stripeBackendUrl").orElse("").get()
        require(stripeBackendUrl.isEmpty() || stripeBackendUrl.matches(Regex("https://[A-Za-z0-9-]+[.](onrender[.]com|vercel[.]app)/?"))) {
            "stripeBackendUrl must be an HTTPS origin on onrender.com or vercel.app"
        }
        resValue("string", "stripe_backend_url", stripeBackendUrl.trimEnd('/'))
        val stripeMonthLink = providers.gradleProperty("stripeSandboxMonthLink").orElse("").get().trim()
        val stripeYearLink = providers.gradleProperty("stripeSandboxYearLink").orElse("").get().trim()
        val sandboxLink = Regex("https://buy[.]stripe[.]com/test_[A-Za-z0-9]+")
        require((stripeMonthLink.isEmpty() && stripeYearLink.isEmpty()) ||
                (sandboxLink.matches(stripeMonthLink) && sandboxLink.matches(stripeYearLink) && stripeMonthLink != stripeYearLink)) {
            "Configure two different Stripe Sandbox Payment Links (https://buy.stripe.com/test_...)"
        }
        resValue("string", "stripe_sandbox_month_link", stripeMonthLink)
        resValue("string", "stripe_sandbox_year_link", stripeYearLink)

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            val localStripe = providers.gradleProperty("stripeLocal").orNull == "true"
            resValue("bool", "stripe_local_demo", localStripe.toString())
        }
        release {
            resValue("bool", "stripe_local_demo", "false")
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation("com.google.zxing:core:3.5.4")
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(platform("com.google.firebase:firebase-bom:35.0.0"))
    implementation("com.google.firebase:firebase-analytics")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-auth")

    // Media3 ExoPlayer, UI, MediaSession & HLS Adaptive Bitrate
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation("androidx.media3:media3-session:1.5.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.5.1")

    // Glide for image loading
    implementation(libs.glide)

    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}
