# Волна

Минималистичный кроссплатформенный мессенджер на базе Kotlin Multiplatform (форк `XPhotogram_KMP`) с собственным однобинарным бэкендом на Rust и встроенной файловой базой данных **VolnaDB** (512 МБ RAM + мгновенная запись в файл).

## Структура репозитория

- `shared/`, `androidApp/`, `desktopApp/`, `iosApp/` — клиент **Волна** (Kotlin Multiplatform + Compose Multiplatform, сине-голубая палитра, клиентское E2EE X25519 + ChaCha20-Poly1305 с выравниванием пакетов по 256 байт, `FLAG_SECURE` на Android).
- `backend/` — однобинарный сервер `volna-server` на Rust (HTTP REST + WebSocket на одном порту `:20833`, Argon2id, нулевое логирование IP, встроенная база **VolnaDB** с бюджетом 512 МБ и немедленной синхронизацией WAL-фреймов в `volna.vdb` с опциональным шифрованием диска `VOLNA_DB_KEY`).
- `.github/workflows/volna-builder.yml` — автоматическая сборка в GitHub Actions:
  - `volna-server-linux-x86_64` (один бинарник Rust)
  - `volna-android-apk` (Android APK)
  - `volna-desktop-*` (Linux / Windows / macOS)

## Быстрый запуск сервера (1 бинарник, 1 порт)

```bash
cd backend
cargo build --release
VOLNA_DB_MAX_MB=512 VOLNA_DB_PATH=data/volna.vdb ./target/release/volna-server --port 20833
```

Готовый бинарник для Linux x86_64 также лежит в `backend/bin/volna-server-linux-x86_64` (по умолчанию открывает `0.0.0.0:20833`). Клиенты KMP настроены на бэкенд `http://e1.aurorix.net:20833/api`.

Для шифрования файла базы данных на диске задайте `VOLNA_DB_KEY`.

## Сборка через GitHub Actions

1. Запушьте репозиторий в GitHub (`git push origin main`).
2. Откройте вкладку **Actions -> Volna Builder** — автоматически соберутся серверный бинарник, Android APK и Desktop-сборки.
3. При пуше тега `v1.0.0` автоматически создаётся GitHub Release со всеми артефактами.
