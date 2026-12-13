#!/usr/bin/env python3
import json
import os
import re
import shutil
import sys
import xml.sax.saxutils as saxutils

build_id = sys.argv[1]
build_dir = os.path.join("builds", build_id)
cfg_path = os.path.join(build_dir, "config.json")
kt_path = os.path.join(build_dir, "MainActivity.kt")

with open(cfg_path, "r", encoding="utf-8") as f:
    cfg = json.load(f)

app_name = (cfg.get("appName") or "Studio App").strip()
package_name = (cfg.get("packageName") or "com.xcluice.studio.app").strip()
version_name = (cfg.get("versionName") or "1.0.0").strip().lstrip("vV") or "1.0.0"
version_code = int(cfg.get("versionCode") or 1)
accent = (cfg.get("accentColor") or "#01875F").strip()
if not re.match(r"^#[0-9A-Fa-f]{6}$", accent):
    accent = "#01875F"
permissions = cfg.get("permissions") or ["android.permission.INTERNET"]
if "android.permission.INTERNET" not in permissions:
    permissions.append("android.permission.INTERNET")

# 1. Write app/build.gradle.kts
gradle_kts = f"""plugins {{
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}}

android {{
    namespace = "{package_name}"
    compileSdk = 34

    defaultConfig {{
        applicationId = "{package_name}"
        minSdk = 26
        targetSdk = 34
        versionCode = {version_code}
        versionName = "{version_name}"
    }}

    signingConfigs {{
        create("release") {{
            storeFile = file("studio.jks")
            storePassword = "xcluicestudio"
            keyAlias = "xcluicestudio"
            keyPassword = "xcluicestudio"
        }}
    }}

    buildTypes {{
        release {{
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }}
    }}

    compileOptions {{
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }}

    kotlinOptions {{
        jvmTarget = "17"
    }}
}}

dependencies {{
    // Pure native Android OS APIs — ultra-fast cloud builds & tiny APKs
}}
"""
with open("app/build.gradle.kts", "w", encoding="utf-8") as f:
    f.write(gradle_kts)

# 2. Write AndroidManifest.xml
perm_xml = "\n".join(
    f'    <uses-permission android:name="{saxutils.escape(p)}" />'
    for p in permissions
    if re.match(r"^android\.permission\.[A-Z0-9_]+$", str(p))
)
manifest_xml = f"""<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
{perm_xml}

    <application
        android:allowBackup="true"
        android:icon="@drawable/ic_launcher"
        android:roundIcon="@drawable/ic_launcher"
        android:label="@string/app_name"
        android:theme="@android:style/Theme.Material.NoActionBar">
        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:windowSoftInputMode="adjustResize">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
"""
os.makedirs("app/src/main/res/values", exist_ok=True)
os.makedirs("app/src/main/res/drawable", exist_ok=True)
with open("app/src/main/AndroidManifest.xml", "w", encoding="utf-8") as f:
    f.write(manifest_xml)

# 3. Write strings.xml & crisp vector launcher icon
with open("app/src/main/res/values/strings.xml", "w", encoding="utf-8") as f:
    f.write(f'<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <string name="app_name">{saxutils.escape(app_name)}</string>\n</resources>\n')

icon_xml = f"""<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path android:fillColor="{accent}" android:pathData="M0,0h108v108h-108z"/>
    <path android:fillColor="#FFFFFF" android:pathData="M54,28L76,40.5L76,67.5L54,80L32,67.5L32,40.5Z" android:fillAlpha="0.22"/>
    <path android:fillColor="#FFFFFF" android:pathData="M54,36L69,44.5L69,63.5L54,72L39,63.5L39,44.5Z"/>
</vector>
"""
with open("app/src/main/res/drawable/ic_launcher.xml", "w", encoding="utf-8") as f:
    f.write(icon_xml)

# 4. Write MainActivity.kt with guaranteed matching package declaration
java_root = "app/src/main/java"
if os.path.exists(java_root):
    shutil.rmtree(java_root)
pkg_dir = os.path.join(java_root, *package_name.split("."))
os.makedirs(pkg_dir, exist_ok=True)

with open(kt_path, "r", encoding="utf-8") as f:
    code = f.read()

# Ensure package line matches package_name exactly
if re.search(r"^\s*package\s+[\w.]+", code, flags=re.MULTILINE):
    code = re.sub(r"^\s*package\s+[\w.]+", f"package {package_name}", code, count=1, flags=re.MULTILINE)
else:
    code = f"package {package_name}\n\n" + code

with open(os.path.join(pkg_dir, "MainActivity.kt"), "w", encoding="utf-8") as f:
    f.write(code)

slug = re.sub(r"[^a-z0-9]+", "-", app_name.lower()).strip("-") or "studio-app"
with open(os.environ.get("GITHUB_ENV", "/tmp/gh_env"), "a", encoding="utf-8") as f:
    f.write(f"STUDIO_APP_NAME={app_name}\n")
    f.write(f"STUDIO_APK_NAME={slug}-v{version_name}.apk\n")
    f.write(f"STUDIO_VERSION={version_name}\n")

print(f"Prepared build {build_id}: {app_name} ({package_name} v{version_name})")
