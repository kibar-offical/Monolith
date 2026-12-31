package com.monolith.app.core

import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

/**
 * Yüklenen .zip arşivlerini açıp dosya ve klasörlerini doğrudan repoya yüklenmek üzere
 * hazırlar; tekil veya zip içindeki .jks/.keystore dosyalarını repoya koymadan çıkarıp
 * LibSodium ile şifreleyerek GitHub Actions Secrets (KEYSTORE_BASE64) alanına taşır.
 */
object KeystoreSecretHelper {

    data class ExtractedEntry(
        val targetPath: String,
        val bytes: ByteArray
    )

    fun isKeystoreName(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".jks") || lower.endsWith(".keystore")
    }

    private fun shouldSkipEntry(path: String): Boolean {
        val norm = path.replace("\\", "/").trimStart('/')
        if (norm.isBlank()) return true
        val lower = norm.lowercase()
        val parts = lower.split("/")
        if (parts.any { it == "__macosx" || it == ".git" || it == ".gradle" || it == ".idea" || it == "build" }) {
            return true
        }
        val fileName = parts.last()
        return fileName == ".ds_store" || fileName == "thumbs.db" || fileName == "local.properties" || fileName.endsWith(".iml")
    }

    private fun stripCommonRoot(entries: List<ExtractedEntry>): List<ExtractedEntry> {
        if (entries.isEmpty()) return entries
        val firstSegments = entries.map { it.targetPath.substringBefore("/") }.distinct()
        if (firstSegments.size == 1 && entries.all { it.targetPath.contains("/") }) {
            val prefix = firstSegments.first() + "/"
            return entries.map { it.copy(targetPath = it.targetPath.removePrefix(prefix)) }
        }
        return entries
    }

    /**
     * Dosyayı analiz eder:
     * - .jks / .keystore ise: KEYSTORE_BASE64 secret'ına taşır ve boş liste döner (repoya yüklenmez).
     * - .zip ise: arşiv içini açar, gereksiz build/macOS dosyalarını ve keystore'u ayıklar,
     *   keystore'u KEYSTORE_BASE64 secret'ına taşır, ortak üst klasörü temizler ve dosya listesini döner.
     * - Diğer dosyalar için: tek elemanlı liste döner.
     */
    fun prepareEntriesForRepo(
        api: GitHubApi,
        targetFullName: String,
        displayName: String,
        defaultTargetPath: String,
        data: ByteArray,
        onLog: (String) -> Unit
    ): List<ExtractedEntry> {
        if (isKeystoreName(displayName)) {
            onLog("Keystore algılandı ($displayName): KEYSTORE_BASE64 secret'ına taşınıyor...")
            val b64 = Base64.encodeToString(data, Base64.NO_WRAP)
            val res = api.setRepoSecret(targetFullName, "KEYSTORE_BASE64", b64)
            if (res.ok) {
                onLog("[OK] $displayName repoya yüklenmeden KEYSTORE_BASE64 secret'ına kaydedildi.")
            } else {
                onLog("HATA (Secret yüklenemedi): ${res.error}. Güvenlik için $displayName repoya yüklenmedi.")
            }
            return emptyList()
        }

        if (!displayName.lowercase().endsWith(".zip")) {
            return listOf(ExtractedEntry(defaultTargetPath, data))
        }

        onLog("Zip açılıyor: $displayName ...")
        val rawEntries = mutableListOf<ExtractedEntry>()
        val foundKeystores = mutableListOf<Pair<String, ByteArray>>()
        val maxFileBytes = 25 * 1024 * 1024

        try {
            ZipInputStream(ByteArrayInputStream(data)).use { zis ->
                val buf = ByteArray(8192)
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val normPath = entry.name.replace("\\", "/").trimStart('/')
                    if (!entry.isDirectory && normPath.isNotBlank() && !shouldSkipEntry(normPath)) {
                        val out = ByteArrayOutputStream()
                        var r: Int
                        var total = 0
                        while (zis.read(buf).also { r = it } != -1) {
                            total += r
                            if (total <= maxFileBytes) {
                                out.write(buf, 0, r)
                            }
                        }
                        if (total <= maxFileBytes) {
                            val bytes = out.toByteArray()
                            if (isKeystoreName(normPath)) {
                                foundKeystores.add(normPath to bytes)
                            } else {
                                rawEntries.add(ExtractedEntry(normPath, bytes))
                            }
                        } else {
                            onLog("ATLANDI (25MB üstü): $normPath")
                        }
                    }
                    zis.closeEntry()
                }
            }
        } catch (e: Exception) {
            onLog("HATA (Zip açılamadı): ${e.message}")
            return emptyList()
        }

        if (foundKeystores.isNotEmpty()) {
            val (ksName, ksBytes) = foundKeystores.first()
            onLog("Zip içinde keystore algılandı ($ksName): KEYSTORE_BASE64 secret'ına taşınıyor...")
            val b64 = Base64.encodeToString(ksBytes, Base64.NO_WRAP)
            val res = api.setRepoSecret(targetFullName, "KEYSTORE_BASE64", b64)
            if (res.ok) {
                onLog("[OK] $ksName repoya yüklenmeden KEYSTORE_BASE64 secret'ına kaydedildi.")
            } else {
                onLog("HATA (Secret yüklenemedi): ${res.error}. Güvenlik için keystore repoya yüklenmedi.")
            }
        }

        val cleaned = stripCommonRoot(rawEntries)
        onLog("[OK] Zip açıldı: ${cleaned.size} dosya repoya yüklenmeye hazır.")
        return cleaned
    }
}
