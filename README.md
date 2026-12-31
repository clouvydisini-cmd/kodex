# Kodex — AI Coding Agent untuk Android

<p align="center">
  <img src="docs/icon-512.png" alt="Kodex icon" width="128" />
</p>

**Kodex** adalah AI agent coding yang hidup di dalam aplikasi Android. Bukan sekadar chatbot: Kodex bisa membaca dan menulis file di workspace, menjalankan terminal sandbox, mengakses GitHub, Vercel, Supabase, SSH/VPS, dan API kustom lewat plugin — semuanya dengan alur izin yang transparan.

Dibangun dengan **Kotlin + Jetpack Compose + Material 3**, memakai endpoint OpenAI-compatible (default MALZAI DeepSeek 4.1 Flash 1017), dan build APK otomatis lewat **GitHub Actions**.

---

## Fitur utama

| Area | Yang bisa dilakukan |
|---|---|
| **Chat agent** | Streaming SSE, markdown + blok kode dengan tombol salin, riwayat percakapan lokal, stop, ulangi jawaban |
| **Agent loop** | Model memanggil tool lewat protokol ` ```tool ` JSON, hasil dikembalikan sebagai observasi, berulang sampai selesai (default maks. 12 langkah) |
| **Persetujuan tool** | Setiap tool minta izin dulu (Izinkan / Tolak). Bisa diubah ke auto-approve di Setelan |
| **Workspace** | File manager + editor kode monospace di penyimpanan privat aplikasi |
| **Terminal** | Shell sandbox `/system/bin/sh` dengan working directory workspace, output live, timeout 30 detik |
| **GitHub** | Buat repo, lihat repo, baca/tulis file lewat commit, list/buat issue, dan REST API generik |
| **Vercel** | List project, list deployment, REST API generik |
| **Supabase** | List project, jalankan SQL via Management API, REST API generik |
| **SSH / VPS** | Multi-server, autentikasi password atau private key, `ssh_exec`, baca/tulis file via SFTP |
| **Plugin kustom** | Ubah endpoint HTTP apa pun menjadi tool `plugin_<slug>` untuk agent |
| **System prompt** | Editor prompt lengkap, reset ke default; protokol tool & konteks workspace ditambahkan otomatis |
| **Model** | Base URL, API key, nama model, streaming, temperature, max tokens, max steps, tes koneksi |

### Tampilan

- Tema terang/gelap/sistem dengan palet **deep navy + teal + violet**.
- Bottom navigation empat tab: **Chat**, **Workspace**, **Koneksi**, **Setelan**.
- Empty state dengan kartu saran tugas, riwayat berbentuk bottom sheet, kartu tool dengan status berwarna.
- Dialog editor full-screen untuk token, SSH, plugin, dan system prompt.

---

## Cara pakai

### 1. Unduh APK

Setiap push ke branch `main`/`master` (atau `workflow_dispatch` manual) menjalankan workflow **Build Kodex APK**:

1. Buka repo di GitHub → tab **Actions**.
2. Pilih run terbaru → bagian **Artifacts** → unduh **Kodex-debug-apk**.
3. Ekstrak zip artifact, lalu pasang `Kodex-v1.0.0-debug.apk` di Android 8.0+ (aktifkan “Install unknown apps”).

> APK ini adalah **debug build** yang ditandatangani dengan debug keystore — cocok untuk dipasang dan diuji. Untuk Play Store, tambahkan release signing di Gradle.

### 2. Hubungkan tools

Buka tab **Koneksi**:

- **GitHub** — fine-grained PAT dengan izin Contents (read/write), Issues, Metadata.
- **Vercel** — access token dari Account Settings → Tokens.
- **Supabase** — Personal Access Token (`sbp_…`) untuk Management API.
- **SSH / VPS** — tambah server: host, port, username, password atau private key.
- **Plugin** — nama, deskripsi, method, URL, headers JSON.

Token dan kredensial disimpan terenkripsi di perangkat (Android Keystore + `EncryptedSharedPreferences`), tidak dimasukkan ke system prompt, dan tidak ditampilkan ke model.

### 3. Mulai ngoding

Di tab **Chat**, ketik permintaan atau pilih kartu saran. Contoh:

- “Buat REST API Express dengan endpoint CRUD dan tes di workspace.”
- “Cek deployment Vercel terakhir saya dan ringkas statusnya.”
- “Lihat isi repo `owner/repo`, jelaskan strukturnya, lalu buat issue untuk bug yang kamu temukan.”
- “Cek disk dan service yang gagal di VPS produksi.”

Saat agent ingin memakai tool, muncul kartu **Perlu izin** dengan argumen tool. Tekan **Izinkan** atau **Tolak**.

### 4. Atur agent

Tab **Setelan**:

- Ganti Base URL / API key / model lalu tekan **Tes koneksi model**.
- Atur Temperature, streaming, max output tokens, max langkah agent.
- Aktifkan **Auto-approve tool** bila ingin agent berjalan tanpa konfirmasi (gunakan hati-hati).
- Edit **System Prompt** untuk mengubah gaya dan aturan kerja agent.

---

## Endpoint default

```text
Base URL : https://malz-official.com/api/deepai/v1
Chat     : POST https://malz-official.com/api/deepai/v1/chat/completions
Models   : GET  https://malz-official.com/api/deepai/v1/models
Model    : deepseek-v4.1-flash-1017
API Key  : no-key (gateway publik, header Authorization diabaikan)
```

Gateway ini **tidak punya native tool calling / multimodal**. Karena itu Kodex memakai protokol tool berbasis teks yang bekerja di atas Chat Completions biasa:

```tool
{"name":"write_file","arguments":{"path":"hello.txt","content":"Halo dari Kodex"}}
```

Model membalas satu blok tool per langkah; aplikasi memvalidasi JSON, meminta izin, menjalankan tool secara lokal/di perangkat, lalu mengirim hasilnya kembali sebagai observasi. Protokolnya dijelaskan otomatis di system prompt. Semua request berurutan dengan jeda untuk menghormati rate limit 2 req/s burst 20, plus retry sekali bila kena 429/timeout.

---

## Daftar tool

**Workspace & terminal**

- `list_files`, `read_file`, `write_file`, `delete_file`, `search_files`
- `shell_exec` — `/system/bin/sh -c` di folder workspace, timeout 1–120 detik

**HTTP**

- `http_request` — GET/POST/PUT/PATCH/DELETE dengan header dan body opsional

**GitHub**

- `github_whoami`, `github_list_repos`, `github_create_repo`
- `github_read_file`, `github_write_file`, `github_list_issues`, `github_create_issue`
- `github_api` — REST API generik

**Vercel**

- `vercel_list_projects`, `vercel_list_deployments`, `vercel_api`

**Supabase**

- `supabase_list_projects`, `supabase_run_sql`, `supabase_api`

**SSH / VPS**

- `ssh_exec`, `ssh_read_file`, `ssh_write_file`

**Plugin**

- `plugin_<slug>` untuk setiap plugin aktif; argumen dikirim sebagai JSON body (non-GET) atau query string (GET)

---

## Arsitektur

```text
app/src/main/java/com/kodex/agent/
├── MainActivity.kt            # entry Compose + edge-to-edge
├── KodexViewModel.kt          # state UI, sesi agent, approval, workspace, terminal
├── data/
│   ├── Models.kt              # ChatMessage, Conversation, AppSettings, SSH, Plugin
│   └── Repositories.kt        # Settings (encrypted), Chat (JSON), Workspace (file)
├── network/
│   └── OpenAiClient.kt        # Chat Completions + streaming SSE + tes /models
├── agent/
│   ├── ToolModels.kt          # ToolSpec, ToolCall, parser argumen
│   ├── ToolRegistry.kt        # skema tool, system prompt, parser blok ```tool
│   ├── ToolExecutor.kt        # implementasi workspace, HTTP, GitHub, Vercel, Supabase, SSH, plugin
│   └── AgentEngine.kt         # loop ReAct, approval, retry, batas langkah
└── ui/
    ├── KodexRoot.kt           # Scaffold, bottom nav, riwayat
    ├── theme/Theme.kt         # palet terang/gelap + tipografi
    ├── components/            # Markdown renderer, kartu, logo, pill
    └── screens/               # Chat, Workspace, Connections, Settings
```

Penyimpanan lokal:

```text
filesDir/
├── chats/conversations.json   # riwayat percakapan
└── workspace/                 # file yang dibuat/diedit agent dan pengguna
```

---

## Build lokal

Prasyarat: **JDK 17**, **Android SDK platform 35**, **build-tools 35.0.0**.

```bash
git clone <repo-url> kodex
cd kodex
echo "sdk.dir=/path/ke/android-sdk" > local.properties
./gradlew testDebugUnitTest assembleDebug
```

Unit test JVM mencakup parser protokol tool, fallback `<tool>`, validasi JSON, isi system prompt, dan round-trip setelan. APK: `app/build/outputs/apk/debug/app-debug.apk`.

Workflow CI ada di `.github/workflows/android.yml`: checkout → JDK 17 → Android SDK 35 → `./gradlew assembleDebug` → upload artifact `Kodex-debug-apk`.

---

## Keamanan & batasan penting

- **Bukan root.** Terminal dan tool file hanya bekerja di sandbox privat aplikasi. Kodex tidak bisa membaca data aplikasi lain atau menjalankan perintah root tanpa akses khusus dari perangkat.
- **Tool result dikirim ke model.** Apa pun yang dibaca agent (isi file, output terminal, respons API) menjadi bagian dari konteks yang dikirim ke endpoint model. Jangan suruh agent membaca rahasia yang tidak boleh keluar dari perangkat.
- **Token tidak pernah masuk prompt.** Kredensial hanya dipakai di lapisan tool, bukan ditulis ke pesan.
- **Host key SSH tidak diverifikasi** (`StrictHostKeyChecking=no`) agar mudah dipakai di HP. Untuk produksi, pertimbangkan verifikasi known_hosts.
- **Auto-approve off by default.** Nyalakan hanya jika kamu paham risikonya.
- **HTTP cleartext diizinkan** untuk endpoint lokal/LAN. Utamakan HTTPS untuk layanan publik.
- **Tidak ada native tool calling / multimodal** di gateway default; agent bergantung pada kepatuhan model terhadap protokol JSON. Model yang tidak mengikuti instruksi dengan baik bisa gagal memanggil tool.
- **Debug build** belum ditandatangani untuk distribusi Play Store.
- Rate limit gateway default 2 req/s; agent menambahkan jeda dan retry terbatas.

---

## Lisensi

MIT — lihat [LICENSE](LICENSE).
