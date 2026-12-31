package com.monolith.app.core

/**
 * Otomatik GitHub Actions .yml iş akışı üretici.
 * Yüklenen .zip arşivlerini otomatik açar, iç içe klasör olsa bile Gradle projesini bulur ve APK'yı Release olarak yayınlar.
 */
object YmlGenerator {

    enum class Template(val label: String, val subtitle: String) {
        ANDROID_DEBUG("ANDROID DEBUG APK", "Zip aç + Gradle assembleDebug + Release"),
        ANDROID_RELEASE("ANDROID RELEASE APK", "Zip aç + Gradle assembleRelease + Release"),
        CUSTOM_RELEASE("SADECE RELEASE YAYIN", "Mevcut APK'yı GitHub Release yap")
    }

    fun generate(
        template: Template,
        workflowName: String,
        branch: String,
        javaVersion: String,
        tagPrefix: String,
        releaseTitle: String,
        releaseBody: String,
        apkGlob: String
    ): String {
        val safeName = workflowName.ifBlank { "Monolith APK Build" }
        val safeBranch = branch.ifBlank { "main" }
        val safeJava = javaVersion.ifBlank { "17" }
        val safeTag = tagPrefix.ifBlank { "v1.0" }
        val safeTitle = releaseTitle.ifBlank { safeName }
        val safeBody = releaseBody.ifBlank { "Monolith ile otomatik derlendi." }
            .replace("\"", "'")
            .replace("\n", " ")

        return when (template) {
            Template.ANDROID_DEBUG -> buildAndroidYml(
                safeName, safeBranch, safeJava, "assembleDebug",
                safeTag, safeTitle, safeBody
            )

            Template.ANDROID_RELEASE -> buildAndroidYml(
                safeName, safeBranch, safeJava, "assembleRelease",
                safeTag, safeTitle, safeBody
            )

            Template.CUSTOM_RELEASE -> """
name: $safeName

on:
  push:
    branches: [ "$safeBranch" ]
  workflow_dispatch:

permissions:
  contents: write

jobs:
  release:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout repository
        uses: actions/checkout@v4
        with:
          fetch-depth: 1

      - name: Unzip archive if present
        run: |
          for z in *.zip; do
            [ -f "${'$'}z" ] || continue
            unzip -o "${'$'}z" -d _extracted
          done

      - name: Collect APKs
        run: |
          mkdir -p _monolith_out
          find . -type f -name "*.apk" -exec cp -f {} _monolith_out/ \;
          ls -la _monolith_out

      - name: Publish Release
        uses: softprops/action-gh-release@v2
        with:
          tag_name: $safeTag.${'$'}{{ github.run_number }}
          name: "$safeTitle #${'$'}{{ github.run_number }}"
          body: "$safeBody"
          files: ${apkGlob.ifBlank { "_monolith_out/*.apk" }}
        env:
          GITHUB_TOKEN: ${'$'}{{ secrets.GITHUB_TOKEN }}
""".trimIndent() + "\n"
        }
    }

    private fun buildAndroidYml(
        workflowName: String,
        branch: String,
        javaVersion: String,
        gradleTask: String,
        tagPrefix: String,
        releaseTitle: String,
        releaseBody: String
    ): String {
        return """
name: $workflowName

on:
  push:
    branches: [ "$branch" ]
  workflow_dispatch:

permissions:
  contents: write

jobs:
  build-apk:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout repository
        uses: actions/checkout@v4
        with:
          fetch-depth: 1

      - name: Set up JDK $javaVersion
        uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '$javaVersion'

      - name: Unzip project archive if uploaded as .zip
        run: |
          mkdir -p _work
          ZIP_FOUND=0
          for z in *.zip; do
            [ -f "${'$'}z" ] || continue
            echo "Arşiv açılıyor: ${'$'}z"
            unzip -q -o "${'$'}z" -d _work
            ZIP_FOUND=1
          done
          if [ "${'$'}ZIP_FOUND" -eq 0 ]; then
            echo "ZIP yok, doğrudan repo kökü kullanılacak."
          fi

      - name: Locate Gradle project root
        id: locate
        run: |
          ROOT="."
          if [ -d "_work" ]; then
            FOUND=$(find _work -maxdepth 4 \( -name "settings.gradle.kts" -o -name "settings.gradle" \) -print -quit)
            if [ -n "${'$'}FOUND" ]; then
              ROOT=$(dirname "${'$'}FOUND")
            else
              ROOT="_work"
            fi
          fi
          echo "Bulunan proje kökü: ${'$'}ROOT"
          echo "project_dir=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          ls -la "${'$'}ROOT"

      - name: Setup Gradle
        uses: gradle/actions/setup-gradle@v4
        with:
          cache-read-only: false

      - name: Build APK
        working-directory: ${'$'}{{ steps.locate.outputs.project_dir }}
        run: |
          if [ -f "./gradlew" ]; then
            chmod +x ./gradlew
            ./gradlew $gradleTask --no-daemon --build-cache --parallel
          else
            gradle $gradleTask --no-daemon --build-cache --parallel
          fi

      - name: Collect built APKs
        run: |
          mkdir -p _monolith_out
          find . -type f -path "*/outputs/apk/*" -name "*.apk" -exec cp -f {} _monolith_out/ \;
          if [ -z "$(ls -A _monolith_out)" ]; then
            find . -type f -name "*.apk" -exec cp -f {} _monolith_out/ \;
          fi
          ls -lh _monolith_out

      - name: Publish GitHub Release
        uses: softprops/action-gh-release@v2
        with:
          tag_name: $tagPrefix.${'$'}{{ github.run_number }}
          name: "$releaseTitle #${'$'}{{ github.run_number }}"
          body: "$releaseBody"
          files: _monolith_out/*.apk
        env:
          GITHUB_TOKEN: ${'$'}{{ secrets.GITHUB_TOKEN }}
""".trimIndent() + "\n"
    }
}
