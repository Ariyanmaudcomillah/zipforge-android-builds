package com.example.data.zip

import com.example.data.model.BuildVariant

object WorkflowGenerator {

    const val WORKFLOW_PATH = ".github/workflows/zipforge-build.yml"

    fun generateWorkflowYaml(
        branch: String,
        variant: BuildVariant
    ): String {
        val safeBranch = branch.ifBlank { "main" }
        val gradleTask = variant.gradleTask
        return """
name: ZipForge Android APK Build

on:
  push:
    branches: [ "$safeBranch" ]
  workflow_dispatch:

jobs:
  build-apk:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout project
        uses: actions/checkout@v4

      - name: Set up JDK 21
        uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '21'

      - name: Set up Android SDK
        uses: android-actions/setup-android@v3

      - name: Inspect Gradle wrapper
        id: gradle-meta
        run: |
          if [ -f "./gradlew" ] && [ -f "gradle/wrapper/gradle-wrapper.jar" ]; then
            echo "use_wrapper=true" >> "${'$'}GITHUB_OUTPUT"
            echo "gradle_version=wrapper" >> "${'$'}GITHUB_OUTPUT"
          else
            echo "use_wrapper=false" >> "${'$'}GITHUB_OUTPUT"
            VER=""
            if [ -f "gradle/wrapper/gradle-wrapper.properties" ]; then
              VER=${'$'}(grep -oE 'gradle-[0-9]+\.[0-9]+(\.[0-9]+)?' gradle/wrapper/gradle-wrapper.properties | head -n1 | sed 's/gradle-//')
            fi
            if [ -z "${'$'}VER" ]; then
              VER="8.13"
            fi
            echo "gradle_version=${'$'}VER" >> "${'$'}GITHUB_OUTPUT"
          fi

      - name: Set up Gradle (Fallback)
        if: steps.gradle-meta.outputs.use_wrapper == 'false'
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: ${'$'}{{ steps.gradle-meta.outputs.gradle_version }}

      - name: Set up Gradle (Wrapper)
        if: steps.gradle-meta.outputs.use_wrapper == 'true'
        uses: gradle/actions/setup-gradle@v4

      - name: Prepare signing keystore & env
        run: |
          if [ ! -f "debug.keystore" ]; then
            keytool -genkeypair -v -keystore debug.keystore -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
          fi
          if [ ! -f ".env" ] && [ -f ".env.example" ]; then
            cp .env.example .env
          fi

      - name: Compile Android APK ($gradleTask)
        run: |
          if [ "${'$'}{{ steps.gradle-meta.outputs.use_wrapper }}" = "true" ]; then
            chmod +x ./gradlew
            ./gradlew $gradleTask --no-daemon --stacktrace
          else
            gradle $gradleTask --no-daemon --stacktrace
          fi

      - name: Collect APK files
        run: |
          mkdir -p build_artifacts
          find . -type f -name "*.apk" -path "*/outputs/apk/*" -exec cp {} build_artifacts/ \;
          ls -la build_artifacts/

      - name: Upload APK Artifact
        uses: actions/upload-artifact@v4
        with:
          name: zipforge-apk
          path: build_artifacts/*.apk
          if-no-files-found: error
""".trimIndent() + "\n"
    }
}
