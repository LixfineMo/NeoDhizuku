import org.jetbrains.kotlin.konan.properties.loadProperties
import java.util.Properties

plugins {
    alias(libs.plugins.agp.app)
    alias(libs.plugins.ksp)
    alias(libs.plugins.compose.compiler)
}

val keystoreDir: String = "$rootDir/keystore"

fun loadKeystoreProps(vararg names: String): Properties? {
    val props = Properties()
    for (name in names) {
        val f: File = file("$keystoreDir/$name")
        if (!f.exists()) continue
        props.load(f.inputStream())
        return props
    }
    return null
}

/** 调试用签名：只在 debug 构建上使用 */
val debugKeystoreProps: Properties? = loadKeystoreProps("r0s.properties", "debug.properties")

/** 发布签名配置：keystore/release.properties */
val releaseKeystoreProps: Properties? = loadKeystoreProps("release.properties", "r0s.properties")

val testOnlyFlag: Boolean = (project.findProperty("neoTestOnly") as? String)?.toBoolean() ?: false

fun normalizeSignatureAllowlist(raw: String?): String {
    val source = raw.orEmpty()
    if (source.isEmpty()) return ""
    val seen = LinkedHashSet<String>()
    for (part in source.split(',', ';', ' ', '\n', '\r', '\t')) {
        val token = part.trim().uppercase()
        if (token.isNotEmpty()) seen.add(token)
    }
    val joined = StringBuilder()
    for (token in seen) {
        if (joined.isNotEmpty()) joined.append(',')
        joined.append(token)
    }
    return joined.toString()
}

val signatureAllowlist: String = normalizeSignatureAllowlist(
    System.getenv("DHIZUKU_SIGNATURE_SHA256")
        ?: project.findProperty("dhizukuSignatureSha256")?.toString()
)

/** original flavor 的 applicationId；可用 -PneoOfficialPackage=xxx 覆盖。 */
val officialPackageName: String = (project.findProperty("neoOfficialPackage") as? String)
    ?.takeIf { it.isNotBlank() } ?: "com.rosan.dhizuku"

/** provider authority 列表：保留原有三项并补当前 applicationId 派生项，去重后交给 manifest 占位符。 */
fun dhizukuAuthorities(appId: String): String = linkedSetOf(
    "com.neodhizuku.more.dhizuku_server.provider",
    "com.neodhizuku.more.server.provider",
    "com.rosan.dhizuku.server.provider",
    "$appId.dhizuku_server.provider",
    "$appId.server.provider"
).joinToString(";")



android {
    namespace = "com.neodhizuku.more"
    compileSdk = 37
    buildToolsVersion = "37.0.0"

    // namespace 固定为 com.neodhizuku.more（R 类、BuildConfig 都在其下），
    // applicationId 由下方两个 flavor 决定；清单用 ${applicationId} 占位符自动跟随。

    defaultConfig {
        minSdk = 26
        targetSdk = compileSdk

        applicationId = "com.neodhizuku.more"
        manifestPlaceholders["dhizukuAuthorities"] = dhizukuAuthorities("com.neodhizuku.more")

        val versionProps: Properties = org.jetbrains.kotlin.konan.file.File("$rootDir/version.properties").loadProperties()
        versionCode = versionProps.getProperty("versionCode").toInt()
        versionName = versionProps.getProperty("versionName")

        buildConfigField("String", "SIGNATURE_SHA256_ALLOWLIST", "\"$signatureAllowlist\"")

        // TEST ONLY：manifest 属性与关于页测试版徽标共用这一个构建期开关
        manifestPlaceholders["testOnly"] = testOnlyFlag.toString()
        buildConfigField("boolean", "TEST_ONLY", testOnlyFlag.toString())

        proguardFiles(
            getDefaultProguardFile("proguard-android-optimize.txt"),
            "proguard-rules.pro"
        )
    }

    // 一次 assemble 同时产出两个包名；Android Studio 可在 Build Variants 里切换。
    flavorDimensions += "package"
    productFlavors {
        create("modern") {
            dimension = "package"
            val id = "com.neodhizuku.more"
            applicationId = id
            manifestPlaceholders["dhizukuAuthorities"] = dhizukuAuthorities(id)
        }
        create("original") {
            dimension = "package"
            val id = officialPackageName
            applicationId = id
            manifestPlaceholders["dhizukuAuthorities"] = dhizukuAuthorities(id)
        }
    }

    signingConfigs {
        debugKeystoreProps?.let { props ->
            getByName("debug") {
                storeFile = file("$keystoreDir/${props.getProperty("storeFile")}")
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }

        create("release") {
            val props = releaseKeystoreProps
            if (props == null) {
                logger.warn(
                    "未找到 keystore/release.properties，release 将退回调试签名。" +
                        "正式发布前请配置自己的密钥，否则用户无法覆盖安装。"
                )
                debugKeystoreProps?.let { debug ->
                    storeFile = file("$keystoreDir/${debug.getProperty("storeFile")}")
                    storePassword = debug.getProperty("storePassword")
                    keyAlias = debug.getProperty("keyAlias")
                    keyPassword = debug.getProperty("keyPassword")
                }
            } else {
                storeFile = file("$keystoreDir/${props.getProperty("storeFile")}")
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        configureEach {
            isMinifyEnabled = false
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
        }
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
        }
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        buildConfig = true
        compose = true
        aidl = true
    }

    androidResources {
        @Suppress("UnstableApiUsage")
        generateLocaleConfig = true
    }

    packaging {
        jniLibs.excludes.add("lib/*/libandroidx.graphics.path.so")
        resources.excludes.addAll(arrayOf("META-INF/**", "DebugProbesKt.bin", "kotlin-tooling-metadata.json", "kotlin/**"))
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

kotlin {
    jvmToolchain(21)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    compileOnly(project(":hidden-api"))

    // Xposed API 桩：编译期可见，运行时由框架提供。
    val xposedStub = file("libs/xposed-api-82-stub.jar")
    if (xposedStub.exists()) {
        compileOnly(files(xposedStub))
    } else {
        compileOnly("de.robv.android.xposed:api:82")
    }
    // com.rosan.dhizuku.api.Dhizuku 等客户端类已经通过
    // :Dhizuku-SERVER_API -> api project(":Dhizuku-API") 间接提供，无需重复依赖。

    implementation(libs.androidx.core)
    implementation(libs.androidx.lifecycle)
    implementation(libs.androidx.activity.compose)
    implementation("androidx.biometric:biometric:1.1.0")

    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.navigation)
    implementation(libs.compose.materialIcons)
    implementation(libs.material)
    implementation(libs.compose.material3)

    // 液态玻璃底栏：真实背景采样 + 折射
    implementation(libs.miuix.blur)
    implementation(libs.miuix.ui)

    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    implementation(libs.room.ktx)

    implementation(libs.koin.core)
    implementation(libs.koin.android)
    implementation(libs.koin.compose)

    implementation(libs.accompanist.drawablepainter)

    implementation(libs.lsposed.hiddenapibypass)

    implementation(libs.rikka.shizuku.api)
    implementation(libs.rikka.shizuku.provider)

    implementation(project(":Dhizuku-SERVER_API"))

    debugImplementation(libs.compose.ui.tooling)
}

tasks.withType<JavaCompile> {
    options.compilerArgs.addAll(arrayOf("-Xlint:deprecation", "-Xlint:unchecked"))
}
