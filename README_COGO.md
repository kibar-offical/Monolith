# Monolith — Kişisel GitHub → APK Stüdyosu

Bu proje **Code on the Go (CoGo™)** üzerinde telefonda hızlı, sorunsuz ve çevrimdışı derlenecek şekilde **sıfır harici bağımlılıkla** (pure Kotlin + Android SDK) hazırlanmıştır.

## 1. CoGo'da Nasıl Derlenir?

1. `Monolith_CoGo_Project.zip` dosyasını telefonunda bir klasöre çıkar (`Monolith/`).
2. **Code on the Go (CoGo)** uygulamasını aç ve **Open Project** → `Monolith` klasörünü seç.
3. CoGo'nun güncel sürümü (26.38+ / 26.51, Gradle 9.6.1, AGP 9.3.1, dahili Kotlin 2.3.21) ile doğrudan **Sync & Build** yap.
4. Derleme bittiğinde oluşan APK'yı kur.

> **Eski CoGo sürümü (AGP 8.11.0 / 32-bit / Kotlin 1.9.22) kullanıyorsan:**
> - `build.gradle.kts` içinde `version "9.3.1"` yerine `version "8.11.0"` yaz ve `kotlin("android") version "1.9.22" apply false` satırını ekle.
> - `app/build.gradle.kts` içinde `plugins` bloğuna `id("org.jetbrains.kotlin.android")` ekle.

## 2. GitHub Token Nasıl Alınır?

1. GitHub → **Settings** → **Developer settings** → **Personal access tokens** → **Tokens (classic)** yoluna git.
2. **Generate new token (classic)** seç ve şu izinleri işaretle:
   - `repo` (gizli ve açık repoları oluşturmak, dosya yüklemek ve release APK indirmek için)
   - `workflow` (`.github/workflows/*.yml` dosyası yüklemek ve derlemeyi tetiklemek için)
   - `delete_repo` (**Hızlı Derleme** modunda iş bitince geçici gizli depoyu otomatik silmek için)
3. Oluşan `ghp_...` token'ını uygulamayı ilk açtığında **Kasa (Token)** ekranına yapıştır. Token cihazında **Android Keystore (AES-256-GCM)** ile şifrelenerek saklanır.

## 3. Uygulama Özellikleri

- **Tek Tıkla Gönderim (`GÖNDER`):** Mevcut repoyu seç veya sıfırdan **Gizli (Private) / Açık (Public)** repo oluştur. Telefonundan proje dosyalarını veya `.yml` dosyasını seç, açıklamanı yaz ve gönder.
- **Otomatik YML Oluşturucu:** Android APK Release için hazır GitHub Actions iş akışı şablonları (dal adı, Java sürümü, Gradle görevi, release başlığı özelleştirme ve canlı düzenleyici).
- **Obtainium Tarzı APK Takipçi (`YAYINLAR`):** Takip ettiğin veya yeni gönderdiğin repodaki GitHub Actions derleme durumunu ve son **Release**'i tarar. **Gizli repolardaki** APK'ları bile token ile doğrudan indirip kurulum ekranını açar.
- **Monokrom Anti-Slop Arayüz:** Yüksek kontrastlı siyah-beyaz tipografik sistem, keskin mimari çizgiler, gereksiz gölge ve renk karmaşası yok.

- **Yarım Daire Hızlı Derleme (`DERLE`):** Alt ortadaki yarım daire tuşuna bastığında ekran su dalgası animasyonuyla açılır. **İş bitince gizli depoyu sil** anahtarını ayarlayıp **Dosya Yükle**'ye bastığında geçici bir gizli repo açılır, APK hazırlanır, indirilir, kurulum ekranı açılır ve anahtar açıksa repo otomatik silinir.
