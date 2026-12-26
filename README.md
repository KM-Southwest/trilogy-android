# Trilogy Workspace — Android Native (Tahap A1)

Aplikasi **Android Native** (**Kotlin + Jetpack Compose + Material 3**) yang terhubung langsung ke **Supabase & enkripsi `TWENC1`** yang sama dengan desktop PC.

## Fitur Tahap A1
- **Tema Black & Maroon** identik dengan PC (`TrilogyTheme.kt`).
- **Trio Orbit 3D animasi 60fps** (`TrioOrbit3D.kt`) — **Planer Merah**, **Keuangan Oren**, **Catatan Kuning**.
- **Supabase Auth + Auto-Refresh Token** (`400/401/403` JWT expired) (`SupabaseClient.kt`).
- **Enkripsi `TWENC1`** (`PBKDF2-HMAC-SHA256` 150.000 iterasi + Fernet AES-128-CBC + HMAC-SHA256) kompatibel penuh dengan Python (`TwEncCrypto.kt`).
- **Android Keystore (`EncryptedSharedPreferences`)** — passphrase cukup diisi **1×** di HP ini, tidak perlu diketik ulang tiap buka aplikasi (`SecureStore.kt`).
- **Ikon mata (`Visibility` / `VisibilityOff`)** di kolom Password & Passphrase.
- **Ikon aplikasi beruang putih kompas 3 arah** (`mipmap-*/ic_launcher.png`).

## Cara Build `.apk` Otomatis Tanpa Android Studio (GitHub Actions)
1. Buat repository baru di GitHub (mis. `trilogy-android-native`).
2. Upload **seluruh isi folder `android_native/`** (termasuk folder `.github/workflows/build-apk.yml`) ke repo tersebut.
3. Buka tab **`Actions`** di repo GitHub → workflow **`Build Trilogy Android APK`** otomatis berjalan (±2–4 menit).
4. Setelah centang hijau ✅, klik run-nya → download artifact **`TrilogyWorkspace-debug-apk`** → ekstrak & install `app-debug.apk` di HP Android!
