---
document_id: CAZKA-PRD-INFRA-001
title: CAZKA Infrastructure Repository Product Requirements Document
version: "0.1"
status: draft_for_review
language: id-ID
last_updated: 2026-11-22
parent_document:
  document_id: CAZKA-PRD-GEN-ENG-001
  version: "1.1"
  title: CAZKA General & Engineering PRD
related_artifacts:
  - CAZKA_Individual_Repository_PRD_Template_v0.8.md
  - CAZKA_Auth_Service_PRD_v0.8.md
  - CAZKA_Billing_Service_PRD_v0.1.md
  - CAZKA_Card_Service_PRD_v0.1.md
  - CAZKA_Core_Service_PRD_v0.1.md
  - CAZKA_Device_Registry_Service_PRD_v0.1.md
repository: infrastructure
component: Spring Cloud Config Server
port: PENDING
runtime_environment: development
audience:
  - CAZKA project team
  - Backend developers
  - Engineers responsible for centralized configuration and secrets
  - QA/Integration contributors
  - AI assistants and coding agents
---

# CAZKA — Infrastructure PRD

> Dokumen ini mendefinisikan repository `infrastructure` sebagai pusat konfigurasi CAZKA berbasis **Spring Cloud Config Server**. Repository ini bukan repository Infrastructure-as-Code. Cakupannya adalah penyediaan konfigurasi YAML terpusat dan integrasi AWS Secrets Manager sebagai secret backend, sesuai keputusan General & Engineering PRD.

## Instruksi untuk AI dan Kontributor

1. General & Engineering PRD v1.1 menjadi baseline produk dan engineering CAZKA.
2. Repository `infrastructure` hanya memiliki tanggung jawab konfigurasi terpusat melalui Spring Cloud Config Server. Jangan mengubahnya menjadi repository Terraform, CloudFormation, IaC, atau tempat seluruh operasi infrastruktur.
3. AWS Secrets Manager adalah secret store. Spring Cloud Config Server merupakan satu-satunya komponen backend CAZKA yang memiliki izin IAM untuk membaca secret CAZKA.
4. Backend service mengambil resolved configuration melalui Spring Cloud Config Client. Service tidak mengambil secret langsung dari AWS Secrets Manager dan tidak menerima secret injection terpisah melalui environment variable atau task configuration.
5. Secret tetap harus tersedia pada runtime property/configuration milik aplikasi yang memerlukannya setelah dikirim oleh Config Server. Jangan menyatakan bahwa secret tidak pernah berada di memory service client.
6. Jangan menyimpan nilai secret plaintext di Git, YAML yang di-commit, README, source code, test fixture, log, trace, atau output error.
7. Semua konfigurasi CAZKA menggunakan YAML. Jangan menambahkan `application.properties`, `bootstrap.properties`, atau file properties sebagai standar konfigurasi CAZKA.
8. Hanya ada satu runtime environment CAZKA pada prototype, yaitu `development`. Tidak boleh menambah profile runtime `test`, `staging`, atau `production`.
9. Pertahankan penamaan aplikasi, property, dan environment variable sesuai General PRD. Nama environment variable CAZKA memakai prefix `CAZKA_`, dan gunakan ejaan `POSTGRES`.
10. Autentikasi Config Client, pembatasan konfigurasi per aplikasi, port Config Server, lokasi Git config source, secret naming convention, dan strategi refresh merupakan item `PENDING` kecuali sudah dinyatakan eksplisit dalam dokumen ini.
11. Jangan menambahkan business API, tabel bisnis, MQTT topic, atau business rule ke repository ini.

## Status Keputusan

| Status | Makna |
|---|---|
| `DISETUJUI` | Sudah ditetapkan pada General & Engineering PRD atau disetujui eksplisit. |
| `PROPOSAL` | Rekomendasi teknis yang ditawarkan tetapi belum menjadi keputusan final. |
| `PENDING` | Memerlukan keputusan atau detail tambahan; jangan diimplementasikan dengan asumsi. |
| `NOT APPLICABLE` | Tidak relevan untuk repository ini; alasan dicantumkan. |
| `OUT OF SCOPE` | Bukan tanggung jawab repository ini. |

---

# 1. Kontrol Dokumen dan Riwayat Versi

| Atribut | Nilai |
|---|---|
| Nama dokumen | Infrastructure PRD |
| Document ID | `CAZKA-PRD-INFRA-001` |
| Repository | `infrastructure` |
| Komponen | Spring Cloud Config Server |
| Versi | `0.1` |
| Status | Draft for Review |
| Parent document | General & Engineering PRD v1.1 |
| Runtime environment | `development` |
| Port | `PENDING`; port default konvensional Spring Cloud Config Server `8888` dapat dipertimbangkan, tetapi belum ditetapkan CAZKA. |
| Database ownership | Tidak memiliki tabel bisnis pada database `cazka`. |
| Pemilik | Tim proyek CAZKA |
| Format | Markdown |

## 1.1 Riwayat Versi

| Versi | Tanggal | Perubahan | Status |
|---|---|---|---|
| 0.1 | 22 Nov 2026 | PRD individual pertama untuk repository `infrastructure`, berdasarkan General & Engineering PRD v1.1, keputusan Spring Cloud Config, dan referensi resmi Spring Cloud Config. | Draft for Review |

---

# 2. Referensi dan Source Artifacts

| Artefak | Versi/ID | Bagian yang digunakan | Catatan |
|---|---|---|---|
| General & Engineering PRD | v1.1 | Daftar 13 repository, penugasan `infrastructure`, konfigurasi YAML, satu environment, PostgreSQL tunggal, secret management, Logback, observability AWS. | Parent baseline. |
| Individual Repository PRD Template | v0.8 | Minimum contents dan engineering implementation convention per repository. | Diikuti; bagian yang tidak relevan dinyatakan `NOT APPLICABLE`. |
| Auth Service PRD | v0.8 | Contoh kebutuhan Config Client untuk datasource dan JWT signing secret. | Auth bukan pemilik Config Server/Secrets Manager. |
| Billing Service PRD | v0.1 | Contoh service yang mengambil konfigurasi melalui Config Server. | Tidak membaca secret langsung. |
| Card Service PRD | v0.1 | Contoh service yang mengambil datasource configuration dari Config Server. | Tidak membaca secret langsung. |
| Core Service PRD | v0.1 | Kebutuhan konfigurasi backend orchestration dan integrasi internal. | Tidak membaca secret langsung. |
| Device Registry Service PRD | v0.1 | Contoh `application.yml`, AWS IoT properties, dan resolved secret properties dari Config Server. | Tidak membaca secret langsung. |
| Spring Cloud Config Reference | Current official reference | Config Server, Config Client, Git environment repository, Config Data import, security, fail-fast. | Referensi teknis; kompatibilitas versi terhadap Spring Boot CAZKA wajib diverifikasi. |
| Spring Cloud Config AWS Secrets Manager Backend | Official reference | Backend AWS Secrets Manager, dependency AWS SDK, region, dan credential provider chain. | Referensi teknis; secret prefix/naming CAZKA masih pending. |

---

# 3. Component Overview

Repository `infrastructure` berisi aplikasi Spring Cloud Config Server yang menyediakan konfigurasi terpusat untuk backend CAZKA. Server ini menjadi titik akses backend untuk mendapatkan YAML configuration dan resolved secret properties yang bersumber dari AWS Secrets Manager.

Config Server mengurangi kebutuhan setiap service untuk mengakses AWS Secrets Manager secara langsung. Backend service cukup menjadi Spring Cloud Config Client dan meminta konfigurasi berdasarkan `spring.application.name` serta profile `development`.

## 3.1 Tujuan

1. Menyediakan satu sumber konfigurasi terpusat untuk seluruh backend Spring Boot CAZKA.
2. Menyajikan konfigurasi non-secret berbentuk YAML dari configuration source yang disepakati.
3. Mengambil secret dari AWS Secrets Manager menggunakan identity/IAM milik Config Server.
4. Memberikan hanya konfigurasi aplikasi yang berhak diminta oleh client tersebut.
5. Menyeragamkan property names dan konfigurasi lintas-service, termasuk datasource ke satu database PostgreSQL `cazka`.
6. Menghindari penyimpanan secret plaintext dalam Git dan repository aplikasi.
7. Mencatat aktivitas akses konfigurasi secara aman tanpa merekam nilai secret.
8. Menyediakan health, metrics, logs, dan traces untuk pemantauan layanan Config Server.

## 3.2 Jenis Konfigurasi

| Jenis | Contoh | Sumber yang ditetapkan |
|---|---|---|
| Shared non-secret configuration | Default timezone, format konfigurasi umum, property non-rahasia. | YAML configuration source; lokasi Git final `PENDING`. |
| Application-specific non-secret configuration | `server.port`, database host/port/name, AWS region/IoT endpoint, pool settings, service-specific URLs. | YAML configuration source; dapat dioverride sesuai aturan precedence yang ditetapkan. |
| Application-specific secret | PostgreSQL username/password, JWT signing material, AWS IoT control-plane credentials, dan secret aplikasi lain. | AWS Secrets Manager melalui Spring Cloud Config Server. |
| Config Server bootstrap configuration | Identitas aplikasi Config Server, AWS region, backend activation, security bootstrap, logging. | `application.yml` minimal yang diperlukan server untuk mulai bekerja; tidak boleh berisi secret plaintext. |

## 3.3 Non-goals

- Infrastructure-as-Code (Terraform, CloudFormation, CDK, dan sejenisnya).
- Pengelolaan data bisnis CAZKA.
- Menjadi service Auth atau penerbit JWT aplikasi.
- Menjadi proxy umum untuk seluruh AWS API.
- Mengelola provisioning Thing/certificate/policy perangkat; itu milik Device Registry Service.
- Menjadi MQTT broker atau MQTT data-plane client.
- Menyimpan semua konfigurasi dan secret sebagai plaintext di satu file YAML.
- Menambahkan runtime environment selain `development`.
- Menentukan konfigurasi bisnis seperti tarif atau minimum balance secara hard-coded.

---

# 4. Responsibilities, Scope, dan Boundary

## 4.1 In Scope

1. Menjalankan Spring Cloud Config Server.
2. Menyediakan endpoint Config Server standar untuk lookup konfigurasi berdasarkan application name dan profile.
3. Mengintegrasikan backend AWS Secrets Manager.
4. Memakai AWS identity/IAM role untuk akses AWS Secrets Manager melalui mekanisme credential provider chain yang didukung AWS SDK; tidak memakai static AWS access key di YAML.
5. Mengatur binding dan pemetaan secret agar hanya diberikan kepada application name yang berhak.
6. Mengamankan Config Server endpoint dengan autentikasi, otorisasi per application, dan HTTPS/TLS.
7. Mengatur sanitasi log agar property value, secret, dan credential tidak dicatat.
8. Menyediakan health indicator, metrics, trace, dan log ke observability AWS sesuai baseline CAZKA.
9. Menyediakan test untuk akses valid, akses tidak berhak, secret backend unavailable, dan configuration source unavailable.
10. Menjaga struktur configuration source tetap dapat ditinjau dan diberi versi.

## 4.2 Out of Scope

| Area | Owner | Batas Infrastructure |
|---|---|---|
| Login user dashboard dan JWT lifecycle | Auth Service | Config Server hanya menyajikan secret signing key jika diperlukan; tidak menerbitkan/memvalidasi token user. |
| Database bisnis | Auth/Card/Billing/Registry/Session/Telemetry/Analytics | Config Server tidak memiliki tabel pada `cazka`. |
| Station, locker, device, provisioning | Device Registry Service | Hanya menyuplai property AWS IoT yang dibutuhkan Registry; tidak membuat Thing/certificate. |
| RFID tap orchestration | Core Service | Tidak menerima event tap. |
| MQTT topic dan device state | Core/Telemetry/ESP32 | Tidak menjadi MQTT publisher/subscriber. |
| Billing/tariff/session/payment | Billing/Card/Session | Tidak memiliki business rules atau data finansial. |
| Frontend configuration | `cazka-dashboard` | Tidak menyediakan secret browser-side; secret backend tidak boleh dikirim ke frontend. |
| Firmware configuration | `cazka-esp32` | Tidak menyediakan private key device sebagai konfigurasi statis yang dapat diambil firmware secara umum. Credential device diberikan melalui provisioning Registry secara one-time. |
| Test orchestration lintas-service | `integration-test` | Infrastructure menyediakan endpoint config untuk pengujian terisolasi, tetapi bukan owner repository integration-test. |

## 4.3 Data Ownership

<badge color="success">Tidak memiliki tabel bisnis</badge>

Infrastructure tidak memiliki logical table ownership pada database PostgreSQL `cazka`. Tidak ada alasan bagi Config Server untuk membuka koneksi ke database aplikasi CAZKA.

| Resource | Ownership | Ketentuan |
|---|---|---|
| PostgreSQL database `cazka` | Tidak dimiliki | Config Server hanya menyediakan datasource properties untuk service lain. |
| `users`, `cards`, `wallet_transactions`, `tariff_configs`, dan tabel domain lainnya | Tidak dimiliki | Tidak boleh query atau mengubah tabel tersebut. |
| YAML non-secret configuration | Configuration stewardship | Dikelola melalui sumber YAML/Git yang finalnya masih `PENDING`. |
| AWS Secrets Manager secret | AWS Secrets Manager sebagai secret store; Config Server sebagai satu-satunya backend CAZKA reader | Config Server tidak menyalin secret ke Git atau menyimpannya sebagai plaintext file. |
| Config access metadata | Log/observability | Hanya metadata akses, tanpa nilai configuration/secret. |

## 4.4 Repository Interaction

| Client | Application name | Profile | Kebutuhan konfigurasi | Status |
|---|---|---|---|---|
| API Gateway | `api-gateway` | `development` | Server/gateway config, service routes, security-related properties yang diperlukan. | Client repository sudah ditetapkan; daftar property final mengikuti PRD Gateway. |
| Auth Service | `auth-service` | `development` | Datasource credentials, JWT signing/verification material, Auth-specific settings. | DISETUJUI sebagai pola integrasi. |
| Billing Service | `billing-service` | `development` | Datasource credentials dan Billing-specific settings. | DISETUJUI sebagai pola integrasi. |
| Card Service | `card-service` | `development` | Datasource credentials dan Card-specific settings. | DISETUJUI sebagai pola integrasi. |
| Core Service | `core-service` | `development` | Datasource jika kelak diperlukan, internal service URLs, IoT client properties jika Core memiliki transport MQTT. | Kebutuhan detail mengikuti Core PRD; ownership MQTT masih perlu reconciliation. |
| Device Registry Service | `device-registry-service` | `development` | Datasource credentials, AWS region/IoT endpoint/policy, AWS control-plane credential properties. | DISETUJUI sebagai pola integrasi. |
| Session Service | `session-service` | `development` | Datasource credentials dan Session-specific settings. | Mengikuti PRD Session. |
| Telemetry Service | `telemetry-service` | `development` | Datasource credentials, IoT/MQTT properties jika service memiliki transport tersebut. | Ownership transport harus dicocokkan dengan PRD Telemetry/Core. |
| Analytics Service | `analytics-service` | `development` | Datasource credentials dan Analytics-specific settings. | Mengikuti PRD Analytics. |
| Infrastructure Config Server | Application name server `PENDING` | Bukan Config Client CAZKA biasa | Bootstrap config server dan AWS Secrets Manager backend access. | Server tidak boleh bergantung pada dirinya sendiri untuk memperoleh konfigurasi bootstrap yang dibutuhkan agar server dapat berjalan. |
| Dashboard | `cazka-dashboard` | N/A | Frontend runtime configuration yang non-secret saja. | NOT APPLICABLE sebagai Spring Cloud Config Client pada baseline saat ini. |
| ESP32 | `cazka-esp32` | N/A | Device credential bundle one-time dari Registry; tidak mengambil Config Server secret. | NOT APPLICABLE sebagai Spring Cloud Config Client. |

---

# 5. Actors, Roles, dan Permissions

| Aktor/identitas | Permission yang diperlukan | Batasan |
|---|---|---|
| Config Server workload identity | Membaca secret CAZKA yang secara eksplisit diizinkan melalui IAM policy. | Tidak boleh menggunakan static AWS key; permission dibatasi pada secret namespace CAZKA. |
| Config Client identity untuk `auth-service` | Meminta konfigurasi `auth-service/development`. | Tidak boleh membaca `billing-service`, `card-service`, atau aplikasi lain. |
| Config Client identity untuk `billing-service` | Meminta konfigurasi `billing-service/development`. | Tidak boleh membaca konfigurasi service lain. |
| Config Client identity untuk service lain | Meminta konfigurasi sesuai application name miliknya. | Satu identitas tidak boleh dianggap berhak terhadap semua application names. |
| Authorized maintainer | Mengubah non-secret YAML configuration sesuai proses review proyek. | Tidak otomatis memperoleh akses baca seluruh secret. |
| Operator aplikasi | Melihat status kesehatan service sesuai hak akses. | Tidak boleh melihat nilai secret melalui actuator/config endpoint. |
| Unauthenticated caller | Tidak memiliki permission untuk mengambil konfigurasi. | Semua configuration endpoint harus ditolak kecuali health endpoint yang sengaja diekspos secara terbatas. |

**Aturan wajib:** authorization harus memeriksa kesesuaian identitas Config Client dengan path `{application}` yang diminta. Autentikasi saja belum cukup. Dokumentasi Spring Cloud Config menyatakan bahwa secara default client yang sudah terautentikasi masih dapat meminta konfigurasi application name lain jika pembatasan per-application tidak ditambahkan. Mekanisme autentikasi klien final CAZKA tetap `PENDING`, tetapi isolasi akses per application merupakan requirement keamanan yang wajib. [Spring Cloud Config Security](https://docs.spring.io/spring-cloud-config/reference/server/security.html).

---

# 6. Architecture dan Dependencies

## 6.1 High-Level Architecture

```text
                 Non-secret YAML configuration source
                     (Git source location PENDING)
                                  |
                                  v
                     +------------------------+
                     | Spring Cloud Config    |
                     | Server                  |
                     | Repository:             |
                     | infrastructure           |
                     +------------------------+
                                  |
                                  | AWS SDK / IAM workload identity
                                  v
                     +------------------------+
                     | AWS Secrets Manager     |
                     | Secret store             |
                     +------------------------+
                                  |
                                  | resolved properties, per app
                                  v
        +-------------------+----------------------------+
        |                   |                            |
        v                   v                            v
  auth-service        billing-service              card-service
  Config Client       Config Client                Config Client
        |                   |                            |
        +-------------------+----------------------------+
                            |
                   Other backend Config Clients
           api-gateway, core, registry, session,
                    telemetry, analytics
```

Alur penting:

1. Config Server mengambil non-secret YAML dari configuration source yang ditetapkan.
2. Config Server mengambil secret dari AWS Secrets Manager menggunakan identity/IAM miliknya.
3. Backend service meminta konfigurasi dengan application name dan profile `development`.
4. Config Server mengautentikasi client, memeriksa application-level authorization, lalu mengembalikan hanya property sources yang berhak diakses.
5. Config Client menempatkan resolved configuration pada Spring Environment milik aplikasi. Secret yang dibutuhkan datasource/client akan tersedia di memory/configuration properties service pemakai.
6. Service tidak memanggil AWS Secrets Manager secara langsung.

## 6.2 Dependency Direction

- Config Server bergantung pada Spring Cloud Config Server, Spring Security, AWS Secrets Manager backend, dan observability instrumentation.
- Config Server tidak bergantung pada business service API.
- Config Client bergantung pada Config Server saat bootstrap.
- Config Server tidak boleh mengambil konfigurasi bootstrap kritis dari dirinya sendiri.
- AWS Secrets Manager hanya diakses oleh Config Server menggunakan AWS SDK dan IAM authorization.
- Config Server tidak membuka akses database `cazka`.
- Config Client tidak menjadi AWS Secrets Manager principal.

## 6.3 Technology Baseline

| Area | Standard | Status |
|---|---|---|
| Language | Java 25 | DISETUJUI oleh General PRD. |
| Application framework | Spring Boot 4.1.1 | DISETUJUI oleh General PRD. |
| Configuration server | Spring Cloud Config Server | DISETUJUI. |
| Client support | Spring Cloud Config Client | DISETUJUI untuk backend Spring Boot. |
| Secret backend | Spring Cloud Config AWS Secrets Manager backend | DISETUJUI. |
| AWS SDK | AWS SDK for Java v2 Secrets Manager client | Implementasi yang direkomendasikan oleh referensi Spring; versi dikelola melalui dependency management. |
| Region | `ap-southeast-1` | DISETUJUI. |
| Configuration format | YAML | DISETUJUI. |
| Runtime profile | `development` saja | DISETUJUI. |
| Security | Spring Security | Implementation baseline; client auth method masih PENDING. |
| Logging | Logback + SLF4J, structured JSON, MDC | DISETUJUI. |
| Metrics/tracing | Micrometer + OpenTelemetry | DISETUJUI. |
| Observability backend | CloudWatch Logs, CloudWatch Metrics, AWS X-Ray melalui CloudWatch Transaction Search; CloudWatch Agent | DISETUJUI. |
| Persistence | Tidak ada database untuk Config Server | DISETUJUI untuk scope repository saat ini. |
| Build | Maven + Maven Wrapper | Mengikuti general engineering convention. |
| Spring Cloud BOM/release train version | Harus kompatibel dengan Spring Boot 4.1.1. | PENDING verifikasi versi yang dipilih. |

Spring Cloud Config menyediakan Config Server dan Config Client. Config Server menyediakan konfigurasi dengan pola `/{application}/{profile}[/{label}]`; Config Client menggunakan `spring.application.name` dan profile aktif untuk menentukan konfigurasi yang diminta. [Spring Cloud Config Reference](https://docs.spring.io/spring-cloud-config/docs/current/reference/html/).

## 6.4 Spring Cloud Compatibility

Versi Spring Cloud Config dan release train tidak boleh dipilih terpisah tanpa memeriksa compatibility dengan Spring Boot 4.1.1 yang menjadi baseline CAZKA.

- Gunakan Spring Cloud BOM untuk mengelola dependency Spring Cloud yang kompatibel.
- Jangan mengunci versi library Spring Cloud secara individual tanpa alasan.
- Versi final Spring Cloud BOM, Config Server, Config Client, dan AWS SDK dependency dicatat dalam PRD/repository setelah compatibility verification.
- Gunakan release stabil, bukan milestone, preview, atau snapshot untuk baseline implementasi kecuali ada approval khusus.

Status versi spesifik: `PENDING`.

---

# 7. Configuration Source dan Resolution Rules

## 7.1 Non-secret YAML Source

Spring Cloud Config membutuhkan environment repository untuk menyajikan property sources. Default Spring Cloud Config Server menggunakan Git repository, tetapi lokasi dan struktur configuration source CAZKA belum ditetapkan.

| Keputusan | Status | Catatan |
|---|---|---|
| Non-secret config disimpan dalam YAML | DISETUJUI | Tidak menggunakan `.properties`. |
| Konfigurasi dipusatkan melalui Spring Cloud Config | DISETUJUI | Seluruh backend Spring Boot CAZKA menjadi client. |
| Lokasi Git remote/repository untuk config files | PENDING | Jangan membuat repository baru tanpa persetujuan. Perlu diputuskan apakah konfigurasi berada pada repository `infrastructure` atau lokasi Git lain yang sudah disetujui. |
| Struktur file per service | PENDING detail | Rekomendasi: file bersama dan file per application, semuanya dengan profile `development`. |
| Branch/label konfigurasi | PENDING | General PRD tidak menetapkan branch/label. |
| Review dan approval perubahan config | PROPOSAL | Perubahan non-secret YAML harus melalui review sebelum digunakan. |

## 7.2 Application Name dan Profile

Config Client menggunakan `spring.application.name` yang sama dengan nama service pada struktur repository. Profile runtime tunggal adalah `development`.

Contoh resource lookup:

```text
/{application}/{profile}
/auth-service/development
/billing-service/development
/device-registry-service/development
```

Daftar application name wajib mengikuti tabel pada Section 4.4. Nama baru tidak boleh dibuat tanpa memperbarui General PRD.

## 7.3 Property Precedence

Config Server dapat menggabungkan property sources dari lebih dari satu backend. Urutan precedence antara shared YAML, service-specific YAML, dan AWS Secrets Manager harus ditentukan sebelum implementasi akhir.

**Requirement keamanan:**
- Secret hanya boleh berasal dari AWS Secrets Manager.
- Secret tidak boleh di-override oleh nilai plaintext yang tersimpan di Git.
- Nama property yang sama pada beberapa sumber harus dihindari sampai aturan precedence ditentukan.
- Jika property secret tidak tersedia atau gagal di-resolve, service yang membutuhkannya harus gagal bootstrap secara aman, bukan memakai kredensial kosong/default.

Aturan precedence teknis final: `PENDING`.

## 7.4 Shared vs Application-specific Configuration

- Shared YAML hanya untuk konfigurasi non-secret yang benar-benar sama dan aman digunakan beberapa service.
- Secret bersifat application-specific secara default.
- Jangan memasukkan password database, JWT signing key, AWS access secret, atau private key dalam shared secret namespace yang dapat dibaca semua service.
- Jika ada secret yang memang harus dipakai bersama, pemilik, tujuan, daftar client yang berhak, serta alasan harus disetujui dan didokumentasikan.

---

# 8. AWS Secrets Manager Integration

## 8.1 Responsibility

Config Server adalah satu-satunya backend CAZKA yang membaca AWS Secrets Manager. Config Server tidak bertindak sebagai secret store pengganti; AWS Secrets Manager tetap menjadi tempat penyimpanan rahasia.

Spring Cloud Config menyediakan AWS Secrets Manager Environment Repository melalui dependency AWS SDK for Java. Referensi resminya menunjukkan dependency `software.amazon.awssdk:secretsmanager`, region configuration, dan pemakaian AWS Default Credential Provider Chain. [AWS Secrets Manager Backend](https://docs.spring.io/spring-cloud-config/reference/server/environment-repository/aws-secrets-manager-backend.html).

## 8.2 Secret Types

| Secret category | Example property key | Client yang berhak | Catatan |
|---|---|---|---|
| PostgreSQL credential | `CAZKA_POSTGRES_USERNAME`, `CAZKA_POSTGRES_PASSWORD` | Service dengan database role masing-masing | Seluruh service memakai database `cazka`; credential disarankan dibatasi per logical table ownership. |
| Auth signing material | `CAZKA_AUTH_JWT_PRIVATE_KEY` atau property setara sesuai Auth PRD | `auth-service` | Format key dan nama final mengikuti Auth token design. |
| AWS IoT control-plane credential | Property credential yang diperlukan Registry untuk provisioning/revoke | `device-registry-service` | Tidak mengandung private key per device yang disimpan permanen. |
| Internal integration credential | Property spesifik service | Service terkait | Wajib application-scoped; tidak boleh menjadi shared global secret tanpa approval. |
| Config Client bootstrap authentication | Credential/certificate/token untuk meminta Config Server | Masing-masing Config Client | Mekanisme belum dipilih dan merupakan PENDING blocker untuk mengaktifkan secret access. |

## 8.3 IAM Permission

1. Hanya identity/workload Config Server yang memiliki `secretsmanager:GetSecretValue` pada secret namespace CAZKA yang disetujui.
2. Backend business service tidak boleh memiliki permission langsung ke AWS Secrets Manager.
3. Config Server menggunakan AWS workload identity/IAM role dan AWS SDK Default Credential Provider Chain.
4. Static AWS access key/secret key tidak boleh disimpan pada `application.yml`, Git, source code, maupun Logback configuration.
5. IAM policy harus membatasi ARN/prefix secret yang dapat dibaca; jangan memberi akses `secretsmanager:*` atau wildcard tanpa batas resource.
6. Kebutuhan `DescribeSecret` atau operasi read metadata lain harus mengikuti operasi SDK yang benar-benar digunakan dan dibatasi pada resource yang sama.
7. Metode pemberian IAM role ke proses Config Server bergantung pada platform runtime dan masih `PENDING`; jangan menambahkan credential AWS statis sebagai workaround.

## 8.4 Secret Naming dan Mapping

Secret naming convention final belum ditentukan. Proposal struktur yang perlu dipertimbangkan:

```text
/cazka/development/auth-service
/cazka/development/billing-service
/cazka/development/card-service
/cazka/development/core-service
/cazka/development/device-registry-service
```

Nama di atas adalah contoh proposal, bukan secret resource yang sudah dibuat atau keputusan final.

Syarat saat pola final dipilih:
- Ada pembatasan per application name.
- Tidak menggunakan secret global yang berisi seluruh kredensial semua service.
- Secret property key dipetakan ke format konfigurasi aplikasi secara konsisten.
- Nama secret, prefix, profile separator, dan JSON structure didokumentasikan.
- Tidak pernah memasukkan nilai secret dalam nama, metadata, atau tag resource.

Status secret naming, prefix, profile separator, dan JSON shape: `PENDING`.

## 8.5 Secret Lifecycle

- Secret dibuat dan dikelola pada AWS Secrets Manager melalui otoritas yang berwenang.
- Perubahan secret tidak dilakukan dengan mengubah YAML non-secret di Git.
- Nilai secret tidak dikirim ke dashboard atau browser.
- Secret tidak dicatat di log atau trace.
- Rotation policy, expiry, refresh propagation, dan pemulihan jika nilai baru gagal digunakan harus ditentukan.
- Tidak boleh menyatakan bahwa secret baru otomatis dipakai oleh semua client tanpa menetapkan mekanisme refresh/reload.

Secret rotation and refresh model: `PENDING`.

---

# 9. Config Server API dan Client Contract

## 9.1 Standard Config Server Resource

Spring Cloud Config menyediakan resource standar berdasarkan application, profile, dan optional label. Endpoint konfigurasi bukan Public CAZKA Business API dan bukan pengganti API Gateway.

| Resource form | Fungsi | Catatan |
|---|---|---|
| `/{application}/{profile}` | Mengambil konfigurasi aplikasi untuk profile. | Dipakai client dengan `development`. |
| `/{application}/{profile}/{label}` | Mengambil konfigurasi berdasarkan label/versi source jika backend mendukungnya. | Penggunaan label CAZKA masih PENDING. |
| `/{application}-{profile}.yml` | Bentuk resource YAML alternatif. | Akses tetap harus diamankan. |

## 9.2 Public CAZKA API

`NOT APPLICABLE` — Infrastructure tidak menyediakan endpoint bisnis `/api/v1` untuk dashboard. Config Server resource hanya untuk backend Config Client yang terautentikasi.

## 9.3 Internal CAZKA API

`NOT APPLICABLE` — Tidak ada `INT-*` contract yang ditetapkan pada API Schema untuk Infrastructure. Config Client menggunakan standard Spring Cloud Config protocol; bila ada kebutuhan internal contract khusus, perlu dicatat sebagai perubahan artefak kontrak.

## 9.4 API/MQTT Contract Change Control

- Jangan menambahkan API ID `API-INFRA-*` atau `INT-INFRA-*` tanpa kebutuhan dan approval.
- Jangan mengubah MQTT Catalog.
- Jangan memberikan URL Config Server ke dashboard browser sebagai sumber konfigurasi frontend.
- Jangan mempublikasikan endpoint konfigurasi tanpa autentikasi dan pembatasan application access.

---

# 10. Config Client Requirements

## 10.1 Client Requirements

Seluruh backend Spring Boot CAZKA harus:

1. Menggunakan Spring Cloud Config Client.
2. Menentukan `spring.application.name` sama dengan nama aplikasi yang terdaftar.
3. Menggunakan profile `development`.
4. Menentukan Config Server URI melalui property non-secret yang telah disetujui.
5. Menggunakan konfigurasi YAML.
6. Memakai konfigurasi required dari Config Server sebelum memulai operasi yang membutuhkan database atau secret.
7. Tidak memakai AWS Secrets Manager SDK/permission di business service hanya untuk membaca secret konfigurasi.
8. Tidak mempunyai duplikasi secret plaintext dalam local YAML, environment variable, source, atau test files.
9. Meneruskan kegagalan resolusi required configuration sebagai error bootstrap yang jelas dan tanpa menampilkan secret.
10. Memastikan property application-specific tidak dapat dibaca application lain.

## 10.2 Example Client `application.yml`

Contoh berikut adalah pola integrasi. URL Config Server dan authentication method masih perlu difinalisasi. Tidak ada secret value yang ditulis pada file ini.

```yaml
spring:
  application:
    name: auth-service
  profiles:
    active: development
  config:
    import: "configserver:${CAZKA_CONFIG_SERVER_URI}"
  cloud:
    config:
      fail-fast: true
      request-connect-timeout: 2000
      request-read-timeout: 5000
```

Catatan:
- Ubah `spring.application.name` sesuai service masing-masing.
- `CAZKA_CONFIG_SERVER_URI` adalah alamat Config Server dan bukan credential; nilai final/port masih PENDING.
- `fail-fast: true` direkomendasikan agar service tidak mulai dengan konfigurasi required yang tidak lengkap.
- Connect/read timeout pada contoh adalah proposal awal dan harus mengikuti hasil verifikasi terhadap kebutuhan/runtime; timeout final tetap konfigurabel.
- Properti authentication client tidak ditambahkan di contoh sebelum mekanisme autentikasi disepakati.

## 10.3 Datasource Properties Supplied to Backend Clients

Config Server harus dapat menyuplai nilai berikut sesuai hak service masing-masing. Property `CAZKA_POSTGRES_USERNAME` dan `CAZKA_POSTGRES_PASSWORD` berasal dari AWS Secrets Manager melalui Config Server.

```yaml
CAZKA_POSTGRES_HOST: localhost
CAZKA_POSTGRES_PORT: 5432
CAZKA_POSTGRES_DATABASE: cazka
CAZKA_POSTGRES_USERNAME: "<resolved-by-config-server>"
CAZKA_POSTGRES_PASSWORD: "<resolved-by-config-server>"
```

Snippet ini adalah bentuk logical property mapping, bukan file yang boleh di-commit dengan nilai secret. Service memakai datasource URL sesuai General PRD:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://${CAZKA_POSTGRES_HOST:localhost}:${CAZKA_POSTGRES_PORT:5432}/${CAZKA_POSTGRES_DATABASE:cazka}
    username: ${CAZKA_POSTGRES_USERNAME}
    password: ${CAZKA_POSTGRES_PASSWORD}
    hikari:
      maximum-pool-size: 15
      minimum-idle: 5
      connection-timeout: 2000
```

Config Server tidak memilih database terpisah per service. Semua datasource client menunjuk satu database PostgreSQL `cazka`; username/password masing-masing sebaiknya menggunakan role dengan privilege sesuai logical ownership, tetapi detail role/GRANT masih PENDING pada General PRD.

---

# 11. Configuration Precedence, Refresh, dan Bootstrap

## 11.1 Bootstrap Boundary

Config Server harus memiliki cukup konfigurasi lokal untuk memulai dirinya sendiri, termasuk:
- Application identity dan listener settings.
- AWS region untuk Secrets Manager backend.
- Aktivasi backend Secrets Manager.
- IAM/workload identity access melalui provider chain.
- Security bootstrap agar endpoint tidak terbuka.
- Logging/observability bootstrap yang tidak mengandung secret.

Config Server tidak boleh membutuhkan nilai yang hanya bisa diperoleh dari dirinya sendiri untuk dapat startup.

## 11.2 Client Bootstrap

Config Client membutuhkan lokasi Config Server dan mekanisme authentication terlebih dahulu. Karena itu, `CAZKA_CONFIG_SERVER_URI` dan mekanisme bootstrap identity merupakan pengecualian teknis terhadap property yang diambil dari remote config: client harus memiliki informasi minimum agar dapat meminta konfigurasi.

Bagaimana bootstrap credential atau certificate disediakan dengan aman masih `PENDING`. Jangan mengarang bahwa client tidak memerlukan bootstrap trust/identity sama sekali.

## 11.3 Fail-fast Behavior

| Kondisi | Expected behavior |
|---|---|
| Config Server tersedia dan response valid | Client melanjutkan startup menggunakan resolved configuration. |
| Config Server tidak dapat dihubungi sebelum bootstrap | Client gagal startup jika required configuration tidak tersedia. |
| AWS Secrets Manager unavailable saat property secret diperlukan | Config Server tidak boleh mengembalikan nilai default kosong; error harus terlihat dan tanpa membocorkan detail secret. |
| Secret property tidak ditemukan | Client yang memerlukannya gagal validasi konfigurasi/startup. |
| Client meminta application lain | Config Server menolak akses. |
| YAML property invalid | Config Server/Client gagal validasi dan mengeluarkan error tanpa secret values. |
| Config Server unavailable setelah client selesai bootstrap | Aplikasi yang sudah berjalan menggunakan resolved config yang telah dimuat sampai mekanisme refresh/recovery yang disepakati dijalankan. |

## 11.4 Refresh Strategy

Belum diputuskan apakah perubahan konfigurasi/secret akan diterapkan melalui:
- explicit refresh trigger,
- polling/periodic refresh,
- restart/reinitialization aplikasi secara terkontrol,
- atau mekanisme lain yang kompatibel dengan Spring Cloud Config.

Tidak boleh mengasumsikan `@RefreshScope`, Spring Cloud Bus, atau automatic secret rotation propagation sudah menjadi bagian prototype. Strategi final: `PENDING`.

---

# 12. Security and Trust Boundary

## 12.1 Security Requirements

1. Config Server hanya dapat diakses oleh client yang terdaftar.
2. Semua akses configuration endpoint wajib melewati authentication dan authorization.
3. Authorization harus membatasi requested `{application}` sesuai identitas client.
4. Koneksi client-server harus memakai TLS/HTTPS untuk melindungi credential dan resolved configuration saat transit.
5. IAM role Config Server mengikuti least privilege.
6. Business service tidak memperoleh AWS Secrets Manager permission.
7. Tidak ada AWS static access key yang disimpan di Git/YAML.
8. Tidak ada secret values dalam logs, traces, metrics labels, exceptions, audit event, response message, maupun screenshots/test artifacts.
9. Actuator endpoints harus dibatasi dan tidak mengekspos environment/configuration values.
10. Config Server tidak menampilkan properti dari aplikasi lain saat ada request unauthorized.
11. Application-specific secret tidak boleh tersalin ke shared configuration property source.
12. Client harus memverifikasi identitas server melalui TLS trust chain; skip certificate validation dilarang.

## 12.2 Config Client Authentication

Mekanisme authentication belum diputuskan. Pilihan yang dapat dievaluasi:
- OAuth2 client credentials dengan identity service-specific serta token audience/scope yang membatasi application name.
- Mutual TLS client certificate dengan mapping certificate identity ke application name.
- HTTP Basic hanya sebagai opsi sederhana jika secret client dapat dikelola aman dan isolasi per-client ditegakkan.

**Rekomendasi awal:** pilih mekanisme yang mendukung identitas unik per service dan authorization `principal == requested application name`. Hindari satu username/password global yang dipakai seluruh service.

Status pilihan teknis: `PENDING`.

## 12.3 Per-Application Authorization

Meskipun mekanisme authentication belum dipilih, policy yang wajib adalah:

```text
authenticated principal: auth-service
requested application:   auth-service
result:                  ALLOW

authenticated principal: auth-service
requested application:   billing-service
result:                  DENY
```

Aturan ini harus mencakup seluruh variasi path Config Server yang dapat mengakses property sources, bukan hanya endpoint utama. Hati-hati terhadap wildcard/path matching, label endpoint, file-format endpoint, dan endpoint actuator.

## 12.4 AWS IAM Boundary

| Principal | Permission |
|---|---|
| Config Server workload identity | Read secret CAZKA yang disetujui. |
| Auth/Card/Billing/Core/Registry/Session/Telemetry/Analytics | Tidak memiliki direct Secrets Manager read permission. |
| Dashboard browser | Tidak memiliki AWS Secrets Manager atau Config Server access. |
| ESP32 | Tidak memiliki Config Server/Secrets Manager access. |

ARN scope dan policy JSON final mengikuti secret naming convention yang belum disetujui; tetap PENDING.

---

# 13. Configuration Server Property Model

## 13.1 Common Property Naming

| Property/env name | Tujuan | Jenis | Source |
|---|---|---|---|
| `CAZKA_ENVIRONMENT` | Label observability/logging | Non-secret | YAML; `development`. |
| `CAZKA_CONFIG_SERVER_URI` | URI Config Server pada Config Client | Non-secret bootstrap | Local/bootstrap YAML atau config source yang telah ditetapkan; nilai final PENDING. |
| `CAZKA_POSTGRES_HOST` | Host PostgreSQL | Non-secret | YAML configuration source. |
| `CAZKA_POSTGRES_PORT` | Port PostgreSQL | Non-secret | YAML configuration source; default `5432`. |
| `CAZKA_POSTGRES_DATABASE` | Nama database tunggal | Non-secret | YAML configuration source; `cazka`. |
| `CAZKA_POSTGRES_USERNAME` | Database role username | Secret | AWS Secrets Manager melalui Config Server. |
| `CAZKA_POSTGRES_PASSWORD` | Database role password | Secret | AWS Secrets Manager melalui Config Server. |
| `CAZKA_AWS_REGION` | AWS region | Non-secret | YAML; `ap-southeast-1`. |
| `CAZKA_AWS_IOT_ENDPOINT` | AWS IoT ATS endpoint | Non-secret | YAML untuk client yang menggunakan IoT Core. |
| `CAZKA_AWS_IOT_POLICY_NAME` | Default IoT policy name | Non-secret | YAML; `ChargeLockerDeviceStrictPolicy` sesuai General PRD. |
| JWT signing properties | Auth signing material | Secret | AWS Secrets Manager melalui Config Server, hanya untuk Auth. |

## 13.2 Property Naming Rules

- Environment variables yang mewakili konfigurasi CAZKA memakai prefix `CAZKA_`.
- Nama `POSTGRES` harus dieja dengan benar.
- JSON API menggunakan camelCase, tetapi konfigurasi Spring/YAML mengikuti bentuk property Spring yang konsisten.
- Hindari duplikasi alias property untuk satu makna.
- Jangan menaruh secret default seperti `password: postgres`.
- Jangan menyimpan secret di `application.yml` yang masuk Git.
- Default localhost hanya boleh digunakan untuk non-secret host/port dalam developer-local context jika memang ditetapkan oleh General PRD; tidak boleh dipakai untuk menyamarkan kegagalan konfigurasi secret.

---

# 14. Repository Structure

Struktur berikut adalah rekomendasi untuk kode Config Server dalam repository `infrastructure`. Folder configuration source remote tidak dibuat sebagai repository baru sampai lokasi source disepakati.

```text
infrastructure/
├── src/
│   ├── main/
│   │   ├── java/com/cazka/infrastructure/
│   │   │   ├── ConfigServerApplication.java
│   │   │   ├── config/
│   │   │   │   ├── ConfigServerProperties.java
│   │   │   │   ├── AwsSecretsManagerProperties.java
│   │   │   │   └── ObservabilityProperties.java
│   │   │   ├── security/
│   │   │   │   ├── ConfigServerSecurityConfig.java
│   │   │   │   ├── ApplicationAccessPolicy.java
│   │   │   │   └── ConfigClientPrincipal.java
│   │   │   ├── secrets/
│   │   │   │   ├── SecretsBackendHealthIndicator.java
│   │   │   │   └── SecretsAccessPolicy.java
│   │   │   ├── observability/
│   │   │   │   └── ConfigAccessObservation.java
│   │   │   └── common/
│   │   │       └── RedactionRules.java
│   │   └── resources/
│   │       ├── application.yml
│   │       └── logback-spring.xml
│   └── test/
│       └── java/com/cazka/infrastructure/
│           ├── security/
│           ├── secrets/
│           ├── configuration/
│           └── observability/
├── pom.xml
├── mvnw
├── mvnw.cmd
└── README.md
```

Jika kebutuhan implementasi aktual tidak memerlukan custom property binding atau adapter tertentu, folder/class dapat disederhanakan. Jangan membuat abstraction yang tidak memiliki kebutuhan nyata.

## 14.1 Package Responsibility

| Package | Tanggung jawab | Batas |
|---|---|---|
| `config` | Binding typed properties untuk server, AWS region, source configuration, dan observability. | Tidak menyimpan secret value hard-coded. |
| `security` | Authentication filter chain, principal resolution, per-application authorization. | Tidak mengimplementasikan login user dashboard. |
| `secrets` | Integrasi dan health status AWS Secrets Manager backend. | Tidak menjadi secret management API umum. |
| `observability` | Metadata request, metrics/traces untuk access outcome. | Tidak mencatat property source contents. |
| `common` | Redaction dan helper teknis lintas fitur. | Tidak menampung business logic domain CAZKA. |

---

# 15. Class dan Module Responsibilities

| Class/module | Tanggung jawab | Boleh bergantung pada | Tidak boleh dilakukan |
|---|---|---|---|
| `ConfigServerApplication` | Bootstrap Spring Boot dan enable Config Server. | Spring Boot, Spring Cloud Config Server. | Mengandung secret value atau business flow. |
| `ConfigServerSecurityConfig` | Mengatur security filter chain dan endpoint policy. | Spring Security, application access policy. | Membuka seluruh Config Server endpoint untuk anonymous access. |
| `ApplicationAccessPolicy` | Membandingkan authenticated principal dengan requested application name dan menentukan allow/deny. | Principal resolver dan request path metadata. | Mengizinkan seluruh application untuk satu credential global tanpa kebutuhan eksplisit. |
| `ConfigClientPrincipal` | Merepresentasikan identitas client yang telah diautentikasi. | Mekanisme auth yang akhirnya dipilih. | Menyimpan client secret plaintext. |
| `ConfigServerProperties` | Typed binding property Config Server. | Spring configuration binding. | Memuat nilai secret yang ditulis langsung pada source. |
| `AwsSecretsManagerProperties` | Binding region/prefix/backend properties non-secret. | Spring configuration binding. | Menampung AWS static access key. |
| `SecretsBackendHealthIndicator` | Melaporkan ketersediaan backend secret tanpa mengekspos nilai atau nama rahasia sensitif. | AWS SDK health probe / Config repository status. | Mengembalikan secret contents pada health response. |
| `SecretsAccessPolicy` | Mengisolasi secret namespace dan access conditions jika diperlukan di atas repository-level access. | Application name mapping. | Mengambil/mengembalikan secret untuk client yang tidak berhak. |
| `ConfigAccessObservation` | Membuat safe metrics/traces/log context untuk request konfigurasi. | Micrometer, OpenTelemetry, MDC. | Menjadikan secret value sebagai span attribute atau metric label. |
| `RedactionRules` | Memfilter password, token, private key, certificate private material, dan sensitive header dari logs. | Logback/observability components. | Mengandalkan masking setelah secret sudah ditulis ke output. |

## 15.1 Design Patterns

| Pattern | Penerapan | Alasan | Batas |
|---|---|---|---|
| Dependency Injection | Spring-managed Config Server components. | Testability dan lifecycle management. | Hindari static/global service locator. |
| Adapter | AWS Secrets Manager integration di balik Spring Cloud Config EnvironmentRepository integration point. | Memisahkan backend secret dari security/observability concerns. | Jangan membangun custom SDK abstraction jika starter resmi telah mencukupi. |
| Policy Object | `ApplicationAccessPolicy`. | Memisahkan keputusan akses per application dari controller/filter wiring. | Policy harus fail-closed. |
| Configuration Properties | Typed property binding. | Validasi konfigurasi saat startup. | Jangan bind seluruh secret map secara luas tanpa kebutuhan. |

Tidak perlu menerapkan Repository Pattern, JPA Entity, Mapper, Factory, atau Transactional Outbox karena Config Server tidak memiliki business persistence pada scope saat ini.

---

# 16. DTO, Domain Model, dan Serialization

- Config Server menggunakan DTO/model standar dari Spring Cloud Config untuk response environment/property source.
- Jika diperlukan DTO internal tambahan untuk observability atau security, gunakan Java class biasa, bukan `record`, sesuai coding convention CAZKA.
- Jangan membuat DTO yang menyalin seluruh map resolved secret untuk kebutuhan audit/logging.
- Jangan expose AWS SDK model langsung ke API endpoint custom.
- Jangan membuat endpoint custom untuk mengembalikan seluruh secret map.
- Response Config Server memang berisi resolved configuration bagi authenticated client yang berhak; karena itu response harus dilindungi TLS dan authorization.
- Secret values tidak boleh di-serialize ke log/error response atau test report.

---

# 17. Configuration Server Bootstrap YAML

## 17.1 Example `application.yml`

Berikut skeleton konfigurasi awal. Ini belum merupakan file final yang siap dipakai karena port, source URI, secret prefix, application name, dan authentication method masih menunggu keputusan.

```yaml
server:
  port: ${CAZKA_SERVER_PORT}

spring:
  application:
    name: ${CAZKA_CONFIG_SERVER_APPLICATION_NAME}
  profiles:
    active: awssecretsmanager
  cloud:
    config:
      server:
        aws-secretsmanager:
          region: ${CAZKA_AWS_REGION:ap-southeast-1}
          prefix: ${CAZKA_AWS_SECRETS_PREFIX}
          # profile-separator, default-label, dan origin
          # ditetapkan setelah secret naming convention disetujui.

management:
  endpoints:
    web:
      exposure:
        include: health,info,metrics,prometheus
```

Catatan penting:
- `awssecretsmanager` pada snippet adalah Spring profile untuk mengaktifkan backend repository, bukan runtime environment tambahan CAZKA `test`, `staging`, atau `production`.
- `CAZKA_SERVER_PORT` belum ditetapkan; `8888` hanya kandidat default dan bukan keputusan final.
- `CAZKA_CONFIG_SERVER_APPLICATION_NAME` belum ditetapkan.
- `CAZKA_AWS_SECRETS_PREFIX` dan mapping secret names belum ditetapkan.
- Konfigurasi Git backend untuk non-secret YAML belum dimasukkan karena lokasi Git source masih PENDING.
- Pastikan management endpoint yang benar-benar digunakan saja diekspos. Daftar contoh di atas harus direview terhadap konfigurasi exporter/collector final; jangan membuka actuator environment/configuration endpoints.
- AWS credential provider chain menggunakan IAM/workload identity; jangan tambahkan static access key pada YAML.

## 17.2 Configuration Source Separation

| File/source | Isi yang diizinkan | Isi yang dilarang |
|---|---|---|
| Config Server `application.yml` | Bootstrap, region, server properties, backend activation, non-secret security settings. | Secret plaintext dan static AWS credentials. |
| Remote shared YAML | Shared non-secret CAZKA properties. | Database password, JWT private key, AWS secret key. |
| Remote service YAML | Non-secret properties spesifik application. | Secret values. |
| AWS Secrets Manager | Secret values terstruktur berdasarkan aplikasi/izin. | Secret milik aplikasi lain pada satu payload global yang dapat diakses luas. |
| Client `application.yml` | Application name, `development` profile, Config Server URI bootstrap, non-secret local defaults yang disetujui. | Secret aplikasi dalam plaintext. |

---

# 18. Error Handling dan Resilience

| Failure | Expected behavior | Log level | Recovery |
|---|---|---|---|
| AWS Secrets Manager unavailable | Config lookup yang membutuhkan secret gagal; tidak memberi nilai dummy/kosong. | ERROR pada kegagalan resolusi yang memblokir; WARN untuk gangguan sementara yang pulih otomatis. | Retry terbatas/transient sesuai AWS SDK/Config Server behavior; retry policy final perlu diverifikasi. |
| Secret not found | Return controlled configuration resolution failure; jangan disclose secret path sensitif ke client. | ERROR | Perbaiki secret mapping/metadata oleh maintainer berwenang. |
| IAM access denied | Config lookup gagal tertutup; jangan mencoba fallback static credential. | ERROR | Review IAM role/resource policy. |
| Config source/Git unavailable | Non-secret config lookup gagal sesuai source mode; jangan mengirim konfigurasi lama yang tidak diketahui statusnya tanpa policy. | ERROR/WARN sesuai availability impact. | Pulihkan source dan verifikasi loaded label/version. |
| Config client authentication failed | Request ditolak. | WARN | Periksa client identity/certificate/token. |
| Client requests other application | 403/denied; tidak ada property source yang dikembalikan. | WARN | Periksa policy dan identitas client. |
| Invalid YAML/property | Configuration load/validation gagal. | ERROR | Perbaiki YAML dan lakukan review. |
| Config Server unavailable during client bootstrap | Client yang wajib memperoleh remote configuration tidak melanjutkan startup. | ERROR pada client bootstrap; server-side outage dicatat. | Pulihkan Config Server atau akses source. |
| Secret rotation causes invalid credential | Client connection/authentication dapat gagal setelah refresh/reload. | ERROR pada client terkait, tanpa log secret. | Jalankan prosedur rollback/restore secret version yang disepakati. |

## 18.1 Retry Rules

- Retry hanya untuk transient network/service errors.
- Jangan retry authentication/authorization denial tanpa perubahan identity/policy.
- Jangan retry indefinitely.
- Retry/backoff configuration harus dapat dikendalikan melalui konfigurasi.
- AWS SDK retry dan Spring Cloud Config Client retry tidak boleh menimbulkan retry storm.
- Angka retry khusus Config Server masih perlu diselaraskan dengan global retry convention dan diuji.

## 18.2 Fail-Closed Rules

- Jika application authorization tidak dapat ditentukan, request harus ditolak.
- Jika secret source tidak dapat dipastikan valid, jangan menyajikan empty/default secret sebagai success.
- Jika client identity tidak ada atau invalid, jangan mengembalikan property source.
- Jika secret property tidak ada, service consumer yang memerlukannya harus gagal validasi required configuration.

---

# 19. Logging, Audit, Metrics, dan Tracing

## 19.1 Logging Standard

Gunakan Logback + SLF4J dengan structured JSON dan MDC sesuai General & Engineering PRD. Semua log Config Server minimal memuat field standar:

- `timestamp`
- `level`
- `service` (`infrastructure` atau application identity final setelah ditetapkan)
- `environment` (`development`)
- `logger`
- `message`
- `requestId`
- `traceId` jika tersedia
- `operation`
- `durationMs` jika relevan
- `outcome`
- `requestedApplication` jika aman
- `requestedProfile`
- `principalId` atau identifier client yang telah disamarkan
- `errorCode` jika ada

## 19.2 Log Operation Map

| Operation | Normal level | Rejection/failure level | Safe context fields |
|---|---|---|---|
| Config request success | INFO atau DEBUG sesuai volume | N/A | requestId, requestedApplication, profile, principalId, outcome, durationMs |
| Config request denied | WARN | WARN | requestId, principalId, requestedApplication, denial reason code |
| AWS Secrets Manager read success | DEBUG/INFO dengan sampling seperlunya | N/A | service identity, operation outcome, duration; tanpa secret name/value jika metadata sensitif |
| AWS Secrets Manager read failure | ERROR bila required config gagal | ERROR | AWS error category, operation, requestId; tanpa credential/secret response |
| Config source/Git fetch | INFO/DEBUG | ERROR | source type, label/commit identifier bila aman, outcome |
| YAML parse/binding failure | ERROR | ERROR | application, profile, property path non-sensitive, error category |
| Config client bootstrap check | INFO | ERROR | client application, profile, outcome |
| Health check | DEBUG/INFO | WARN/ERROR bila dependency kritis unhealthy | component name, health status saja |

## 19.3 Forbidden Logging

Dilarang mencatat:
- PostgreSQL password.
- JWT private key/signing secret.
- AWS access key/secret key/session token.
- AWS IoT private key atau device private key.
- Certificate private material.
- Full Config Server response/property sources.
- Authorization header, bearer token, HTTP Basic password, client secret.
- AWS Secrets Manager `SecretString` atau `SecretBinary`.
- Application configuration map secara keseluruhan.

## 19.4 Metrics

Metrics yang direkomendasikan:
- Config request count per outcome (success/denied/error).
- Config request latency.
- AWS Secrets Manager backend request latency/count/error.
- Config source repository fetch status/duration.
- Active client request count/concurrency jika tersedia.
- Config Server JVM/process health metrics.
- Config Client bootstrap failure count bila terobservasi melalui application logs/metrics.

Jangan memakai secret name/value, principal token, UID, atau high-cardinality ID sebagai metric label.

## 19.5 Tracing

- Trace harus membawa request correlation dari Config Client ke Config Server bila instrumentasi mendukungnya.
- AWS SDK call dapat ditelusuri melalui OpenTelemetry instrumentation yang sesuai.
- Span attributes hanya berisi operation, application name, profile, outcome, duration, dan status yang aman.
- Jangan menaruh secret value, bearer token, atau full property source pada span attributes/events.
- Backend observability menggunakan CloudWatch Logs, CloudWatch Metrics, dan AWS X-Ray/CloudWatch Transaction Search sesuai General PRD.

## 19.6 Audit

Audit akses konfigurasi menggunakan security/application log yang dapat ditelusuri. Audit metadata minimal mencatat siapa (client identity), kapan, application/profile yang diminta, outcome, dan correlation ID. Audit tidak menyimpan nilai secret atau semua konfigurasi.

Retensi log, retensi trace, retention metric, dan alert threshold numerik tetap `PENDING` sesuai General PRD.

---

# 20. Configuration dan Runtime Environment

## 20.1 Single Runtime Environment

CAZKA prototype hanya mempunyai satu runtime environment: `development`.

- Config Client memakai profile `development`.
- Tidak membuat file/profile runtime `test`, `staging`, atau `production`.
- Pengujian menggunakan mock/fake secret provider, disposable test resource, dan data test; bukan environment runtime tambahan.
- Developer-local execution bukan environment runtime baru.
- `awssecretsmanager` pada Config Server adalah backend activation profile, bukan environment CAZKA.

## 20.2 Config Server Settings

| Property | Purpose | Value/default | Status |
|---|---|---|---|
| `server.port` | Listener port Config Server | Kandidat `8888` | PENDING |
| `spring.application.name` | Identity Config Server | Kandidat `cazka-config-server` | PENDING |
| `spring.profiles.active` | AWS Secrets Manager backend activation | `awssecretsmanager` untuk backend profile | PROPOSAL berdasarkan referensi resmi; perlu verifikasi kompatibilitas versi. |
| `spring.cloud.config.server.aws-secretsmanager.region` | AWS region | `ap-southeast-1` | DISETUJUI |
| `spring.cloud.config.server.aws-secretsmanager.prefix` | Secret name prefix | Belum ditentukan | PENDING |
| Config Git `uri` | Lokasi YAML source non-secret | Belum ditentukan | PENDING |
| Config Client authentication | Membedakan client identity | Belum ditentukan | PENDING |
| App-level authorization | Restrict application access | Principal harus match application path | Requirement DISETUJUI; implementation detail PENDING |
| TLS | Enkripsi Config Server access | HTTPS/TLS wajib | Requirement security; termination/trust details PENDING |
| `CAZKA_ENVIRONMENT` | Observability environment label | `development` | DISETUJUI |

---

# 21. Testing Strategy

## 21.1 Test Types

| Test type | Tool/approach | Purpose |
|---|---|---|
| Unit test | JUnit 5 + Mockito | Application access policy, property validation, redaction, mapping. |
| Spring integration test | Spring Boot Test | Config Server startup, endpoint mapping, security filter chain, profile/application lookup. |
| Security test | Spring Security Test / MockMvc | Anonymous denial, valid identity, application-level access, cross-application denial. |
| AWS backend test | Mock AWS SDK client atau controlled test backend | Secret present/missing, IAM denial mapping, unavailable backend, malformed secret response. |
| Config source test | Controlled local Git fixture atau source stub | YAML source loading, application/profile lookup, source unavailable, invalid YAML. |
| Observability test | Log capture + metrics/tracing test | Tidak ada secret values, request metadata tersedia, metrics outcome benar. |
| Consumer contract test | Backend client test fixture | Auth/Card/Billing/Registry/Session/Telemetry/Gateway/Core/Analytics mendapat hanya konfigurasi aplikasinya. |

Tools spesifik untuk simulasi AWS (misalnya LocalStack atau stub server) belum menjadi standar wajib; pilih setelah test setup integration-test disepakati.

## 21.2 Mandatory Test Scenarios

| Test ID | Scenario | Expected result |
|---|---|---|
| INF-TEST-01 | Config Server starts with valid bootstrap YAML. | Server starts and health state is healthy. |
| INF-TEST-02 | `auth-service` requests its own `development` configuration. | Only authorized Auth properties are returned. |
| INF-TEST-03 | `auth-service` requests `billing-service` configuration. | Request denied; no property source/secret is returned. |
| INF-TEST-04 | Unauthenticated caller requests configuration. | Request denied. |
| INF-TEST-05 | AWS Secrets Manager returns a valid Auth secret set. | Resolved values available only to authorized Auth client. |
| INF-TEST-06 | AWS Secrets Manager is unavailable. | Required config lookup fails safely; no empty password fallback. |
| INF-TEST-07 | Requested secret is missing. | Configuration failure is explicit and secret-safe. |
| INF-TEST-08 | Config Server IAM identity lacks access to secret. | Access denied; no fallback to static credentials. |
| INF-TEST-09 | YAML source is unavailable. | Request fails according to source requirement; no unintended default success. |
| INF-TEST-10 | YAML syntax/property binding invalid. | Validation/load fails with non-sensitive error. |
| INF-TEST-11 | Secret-like property is included in logging context. | Redaction rules prevent secret value from being recorded. |
| INF-TEST-12 | Config response is inspected in test logs/reports. | Test reporting does not print resolved secret contents. |
| INF-TEST-13 | Wrong application name is requested with a valid identity. | Per-application authorization denies request. |
| INF-TEST-14 | Config Server health endpoint is requested anonymously. | Only explicitly approved health details are exposed; no environment/config endpoint is exposed. |
| INF-TEST-15 | Client requires remote config but Config Server is unreachable during bootstrap. | Client fails fast and does not start with incomplete required secrets. |
| INF-TEST-16 | Secret rotation/refresh simulation is executed after its mechanism is decided. | Only the approved refresh behavior occurs; no unverified auto-refresh assumption. |

## 21.3 Test Data and Secret Hygiene

- Gunakan dummy/test secret yang tidak pernah dipakai di AWS account atau environment nyata.
- Jangan memasukkan secret produksi ke test fixture.
- Test evidence harus menyamarkan semua configuration values yang berpotensi sensitif.
- Test harus berjalan konsisten dan tidak bergantung pada urutan.
- Tidak ada database Testcontainers yang diwajibkan untuk Config Server karena service ini tidak memiliki datasource bisnis.

---

# 22. Non-Functional Requirements

| ID | Category | Requirement | Validation |
|---|---|---|---|
| INF-NFR-01 | Security | Configuration hanya diberikan kepada authenticated client yang diizinkan untuk application name tersebut. | Security contract tests. |
| INF-NFR-02 | Confidentiality | Secret tidak tersimpan pada Git/YAML/log/trace/test output. | Repository scanning, log inspection, security test. |
| INF-NFR-03 | Reliability | Config Server gagal secara aman jika required secret tidak dapat diperoleh. | Failure tests. |
| INF-NFR-04 | Isolation | Client tidak dapat membaca konfigurasi/secret service lain. | Cross-application authorization tests. |
| INF-NFR-05 | Maintainability | Shared dan service-specific YAML memiliki struktur konsisten dan dapat ditinjau. | Configuration review. |
| INF-NFR-06 | Observability | Access outcome, latency, backend error, and server health terukur tanpa mengungkap secret. | Logs/metrics/traces tests. |
| INF-NFR-07 | Compatibility | Spring Cloud Config dependency harus kompatibel dengan Spring Boot 4.1.1 dan Java 25. | Dependency/build/integration verification. |
| INF-NFR-08 | Bootstrap correctness | Config Server dapat startup tanpa meminta konfigurasi dari dirinya sendiri. | Startup integration test. |
| INF-NFR-09 | Client bootstrap | Backend client yang memerlukan remote config tidak melanjutkan startup dengan required property yang hilang. | Config Client fail-fast test. |
| INF-NFR-10 | Performance | Latency/throughput target belum ditentukan. | PENDING load test. |

Target availability, latency, throughput, retention, RTO/RPO, cache TTL, dan alert thresholds tetap `PENDING`; jangan menuliskan angka target tanpa persetujuan.

---

# 23. Acceptance Criteria

1. Repository `infrastructure` berisi Spring Cloud Config Server, bukan IaC.
2. Config Server menggunakan YAML (`application.yml`) dan tidak memakai `application.properties`.
3. Config Server menggunakan AWS Secrets Manager backend di region `ap-southeast-1`.
4. Hanya identity Config Server yang memiliki AWS Secrets Manager read permission untuk secret CAZKA.
5. Backend Config Clients tidak mempunyai direct AWS Secrets Manager permission.
6. Setiap Config Client menggunakan application name yang sesuai dengan daftar repository CAZKA dan profile `development`.
7. Config Server menerapkan application-level authorization; Auth tidak dapat membaca secret Billing/Card/Registry dan sebaliknya.
8. Tidak ada secret value di Git, YAML committed, logs, traces, test output, error messages, atau README.
9. Secret property yang tidak tersedia menyebabkan required configuration gagal secara aman.
10. Config Server bootstrap tidak bergantung pada dirinya sendiri.
11. Config Server log menggunakan Logback + SLF4J structured JSON + MDC.
12. Metrics/traces/logs dapat ditelusuri melalui AWS observability backend tanpa menampilkan secret.
13. Semua mandatory test scenario pada Section 21.2 lulus, kecuali INF-TEST-16 yang menunggu keputusan refresh strategy; skenario ini harus lulus setelah strategi tersebut final.
14. Port, Git source, authentication mechanism, secret prefix, precedence, dan refresh strategy yang belum disetujui tetap ditandai PENDING dan tidak di-hard-code.
15. Tidak ada business table, business API, MQTT topic, atau business rule CAZKA yang dimasukkan ke repository ini.

---

# 24. Definition of Done

- [ ] General & Engineering PRD v1.1 dan PRD ini direview.
- [ ] Compatibility Spring Boot 4.1.1, Java 25, Spring Cloud Config, dan AWS SDK diverifikasi.
- [ ] Config Server bootstrap YAML sudah memiliki schema validation yang sesuai.
- [ ] AWS Secrets Manager backend sudah dapat diakses dengan Config Server IAM identity.
- [ ] Static AWS credentials tidak ada di source/configuration.
- [ ] Client authentication mechanism telah disetujui dan diterapkan.
- [ ] Per-application authorization telah diuji.
- [ ] Config Client setiap backend mengambil hanya application config sendiri.
- [ ] Secret redaction telah diuji untuk logs, traces, exceptions, dan test output.
- [ ] Error/fail-fast behavior saat Config Server atau secret backend tidak tersedia telah diuji.
- [ ] Logback JSON, CloudWatch Logs, CloudWatch Metrics, dan AWS X-Ray/CloudWatch Transaction Search instrumentation diverifikasi.

---

# 25. Risks, Assumptions, dan Constraints

| ID | Risk/assumption/constraint | Impact | Mitigation/validation | Status |
|---|---|---|---|---|
| INF-R-01 | Config Server menjadi central dependency bootstrap seluruh backend. | Gangguan server dapat menghambat startup service baru/restart. | Fail-safe design, health monitoring, clear bootstrap error, availability target. | DISETUJUI sebagai risk; numeric target PENDING. |
| INF-R-02 | Client yang terautentikasi masih dapat membaca aplikasi lain jika application-level authorization tidak diterapkan. | Kebocoran database/JWT/AWS secrets lintas-service. | Per-application principal-to-path authorization. | Wajib. |
| INF-R-03 | Secret ditulis di Git/YAML secara tidak sengaja. | Credential exposure. | Secret-only-in-Secrets-Manager rule, code/repo review, secret scanning. | Wajib. |
| INF-R-04 | Config Server memiliki IAM permission terlalu luas. | Dampak kompromi Config Server membesar. | IAM resource scoping dan least privilege. | Wajib. |
| INF-R-05 | Secret rotation tidak terpropagasi seperti yang diasumsikan. | Client dapat memakai credential lama atau gagal koneksi. | Tetapkan refresh/reload strategy dan test. | PENDING decision. |
| INF-R-06 | Git config source belum dipilih. | Implementasi Config Server non-secret source belum final. | Pilih lokasi dalam struktur multi-repo yang telah disetujui; jangan membuat repository baru tanpa approval. | PENDING. |
| INF-R-07 | Config Client bootstrap identity belum dipilih. | Client tidak dapat mengautentikasi request Config Server secara aman. | Tentukan OAuth2/mTLS/opsi lain per-service. | PENDING; blocker penggunaan secrets. |
| INF-R-08 | Spring Cloud release train belum dikunci untuk Boot 4.1.1. | Risiko dependency conflict/unsupported combination. | Compatibility verification dan BOM. | PENDING. |
| INF-R-09 | Secret naming/prefix dan property precedence belum ditentukan. | Property collision atau cross-application leakage. | Finalisasi naming, prefix, mapping, precedence sebelum secret dimasukkan. | PENDING. |

---

# 26. Pending Decisions

| ID | Decision needed | Why needed | Blocks what? | Status |
|---|---|---|---|---|
| INF-P-01 | Port Config Server | Diperlukan oleh setiap Config Client URI. `8888` hanya kandidat. | Bootstrap semua Config Client. | PENDING |
| INF-P-02 | `spring.application.name` Config Server | Diperlukan untuk identitas server dan observability. | Config Server configuration. | PENDING |
| INF-P-03 | Git URI/lokasi YAML non-secret source | Diperlukan untuk mengaktifkan Git Environment Repository. | Central non-secret configuration. | PENDING |
| INF-P-04 | Client authentication method | Diperlukan agar service dapat mengakses Config Server. | Secure Config Client bootstrap. | PENDING |
| INF-P-05 | Per-application identity provisioning | Diperlukan untuk membedakan Auth/Billing/Card/dll. | Secret isolation. | PENDING |
| INF-P-06 | AWS IAM workload identity mechanism | Diperlukan agar Config Server membaca Secrets Manager tanpa static key. | AWS secret backend. | PENDING |
| INF-P-07 | AWS Secrets Manager secret naming/prefix/profile separator | Diperlukan untuk memetakan application/profile ke secret yang tepat. | Secret lookup. | PENDING |
| INF-P-08 | AWS Secrets Manager JSON/property shape | Diperlukan untuk mapping secret keys ke Spring property names. | Client property resolution. | PENDING |
| INF-P-09 | Property source precedence | Diperlukan jika config berasal dari YAML Git dan AWS Secrets Manager. | Deterministic configuration resolution. | PENDING |
| INF-P-10 | Secret refresh/rotation/reload strategy | Diperlukan agar perubahan secret diterapkan dengan predictable behavior. | Runtime secret lifecycle. | PENDING |
| INF-P-11 | Spring Cloud BOM/release train | Harus kompatibel dengan Spring Boot 4.1.1. | Build compatibility. | PENDING |
| INF-P-12 | TLS certificate trust and renewal ownership | Diperlukan untuk HTTPS Config Server endpoint dan client trust. | Secure transport. | PENDING |
| INF-P-13 | Health/actuator endpoint exposure policy | Diperlukan untuk observability tanpa mengekspos environment/property values. | Health and monitoring access. | PENDING |
| INF-P-14 | Config Server cache TTL/refresh behavior | Perlu diketahui dampak backend lookup dan secret change propagation. | Performance and freshness. | PENDING |
| INF-P-15 | Backup/retention/availability target and RTO/RPO | Config Server merupakan dependency bootstrap. | Operational readiness. | PENDING |

---

# 27. Reconciliation dengan Artefak CAZKA

| Artefak | Kebutuhan reconciliation | Status |
|---|---|---|
| General & Engineering PRD v1.1 | Tambahkan keputusan final port, Git source, auth, secret prefix/naming, precedence, dan refresh setelah disepakati. | Menunggu keputusan. |
| Auth Service PRD v0.8 | Pastikan bootstrap URI/auth Config Client, datasource credentials, JWT signing material, dan fail-fast behavior mengikuti Infrastructure PRD final. | Perlu sinkronisasi setelah PENDING selesai. |
| Billing Service PRD v0.1 | Pastikan `billing-service` hanya memakai Config Client dan tidak mempunyai direct Secrets Manager permission. | Perlu sinkronisasi. |
| Card Service PRD v0.1 | Pastikan `card-service` hanya memakai Config Client dan tidak mempunyai direct Secrets Manager permission. | Perlu sinkronisasi. |
| Core Service PRD v0.1 | Pastikan `core-service` hanya memakai Config Client dan tidak mempunyai direct Secrets Manager permission. | Perlu sinkronisasi. |
| Device Registry Service PRD v0.1 | Konsisten dengan contoh `application.yml`, AWS IoT properties, dan tidak mengambil AWS secret langsung. | Perlu sinkronisasi. |
| Session Service PRD | Terapkan Config Client, app isolation, datasource credential source, YAML, dan Logback. | Belum dibuat. |
| Telemetry Service PRD | Terapkan Config Client, app isolation, datasource/IoT properties sesuai ownership final. | Belum dibuat. |
| Analytics Service PRD | Terapkan Config Client dan read-only secret scope sesuai kebutuhan. | Belum dibuat. |
| API Gateway PRD | Terapkan Config Client, route properties non-secret, dan bootstrap identity. | Belum dibuat. |
| Enum Catalog | Tidak ada enum bisnis yang dimiliki Infrastructure. | NOT APPLICABLE. |
| ERD | Tidak ada tabel bisnis Infrastructure pada ERD v0.4. | NOT APPLICABLE. |
| MQTT Catalog | Tidak ada MQTT topic yang dimiliki Infrastructure. | NOT APPLICABLE. |

---

# 28. References

1. Spring Cloud Config — https://docs.spring.io/spring-cloud-config/docs/current/reference/html/
2. Spring Cloud Config AWS Secrets Manager Backend — https://docs.spring.io/spring-cloud-config/reference/server/environment-repository/aws-secrets-manager-backend.html
3. Spring Cloud Config Security — https://docs.spring.io/spring-cloud-config/reference/server/security.html
4. Spring Cloud Config Client — https://docs.spring.io/spring-cloud-config/reference/client.html
5. AWS SDK for Java v2 Secrets Manager — https://docs.aws.amazon.com/sdk-for-java/latest/developer-guide/java_secrets-manager_code_examples.html

> Referensi eksternal di atas menjelaskan kemampuan framework. Referensi tersebut tidak menggantikan persetujuan CAZKA atas port, secret naming, authentication, IAM policy, dan konfigurasi spesifik proyek.
