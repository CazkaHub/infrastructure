# CAZKA Infrastructure — Spring Cloud Config Server

Repository `infrastructure` adalah **Spring Cloud Config Server** terpusat untuk menyediakan konfigurasi general (PostgreSQL, AWS IoT Core MQTT, JWT, Observability) dan mengambil credential langsung dari **AWS Secrets Manager** menggunakan fitur bawaan Spring Cloud Config Server.

---

## 1. Struktur yang Sangat Simple (Tanpa Kode Custom)

Tidak ada kode Java custom sama sekali di repository ini selain [`InfrastructureApplication.java`](./src/main/java/com/cazka/infrastructure/InfrastructureApplication.java) yang dianotasi dengan `@EnableConfigServer`.

### 1.1 Apa beda `src/main/resources/application.yml` dengan folder `config/`?
1. **[`src/main/resources/application.yml`](./src/main/resources/application.yml)** adalah konfigurasi milik **aplikasi Config Server ini sendiri** (jalan di port `8888`, mengatur koneksi Config Server ke folder `./config`, Git, dan AWS Secrets Manager).
2. **Folder [`config/`](./config)** adalah kumpulan **file konfigurasi general per-profile** yang akan diambil (di-load) oleh microservice lain:
   - [`config/application-postgres.yml`](./config/application-postgres.yml) $\rightarrow$ profile **`postgres`** (koneksi PostgreSQL 18, HikariCP, Hibernate `ddl-auto: validate`)
   - [`config/application-aws-iot.yml`](./config/application-aws-iot.yml) $\rightarrow$ profile **`aws-iot`** (koneksi MQTT AWS IoT Core `ap-southeast-1`, port `8883`)
   - [`config/application-jwt.yml`](./config/application-jwt.yml) $\rightarrow$ profile **`jwt`** (konfigurasi autentikasi JWT RS256)
   - [`config/application-observability.yml`](./config/application-observability.yml) $\rightarrow$ profile **`observability`** (Java 25 virtual threads, HTTP timeout/retry, ekspor OTLP ke AWS CloudWatch Agent)

*(Catatan: `config/application.yml` sudah dihapus agar tidak membingungkan; semua konfigurasi yang disediakan untuk service lain dipecah jelas berdasarkan nama profile-nya).*

---

## 2. Bagaimana Cara Kerja Pengambilan Nilai dari AWS Secrets Manager vs Lokal?

Spring Cloud Config Server sudah memiliki integrasi resmi bawaan dengan **AWS Secrets Manager** (`spring-cloud-config-server` + `software.amazon.awssdk:secretsmanager`).

Di dalam file [`config/application-postgres.yml`](./config/application-postgres.yml), nilai-nilai credential ditulis menggunakan key dengan format `<...>.<...>` beserta fallback lokal setelah tanda `:`:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://${cazka.postgres.host:localhost}:${cazka.postgres.port:5432}/${cazka.postgres.database:cazka}
    username: ${cazka.postgres.username:postgres}
    password: ${cazka.postgres.password:postgres}
```

### Flow Saat Deployment di AWS (`CAZKA_CONFIG_SERVER_PROFILES=git,aws-secretsmanager`)
1. Di **AWS Secrets Manager** (dengan `prefix: /cazka/secret`), Anda cukup menyimpan secret dengan nama **`/cazka/secret/application`** (atau per profile seperti **`/cazka/secret/application-postgres`**, **`/cazka/secret/application-aws-iot`**, **`/cazka/secret/application-jwt`**) dengan key `<...>.<...>` seperti ini:
   ```json
   {
     "cazka.postgres.host": "cazka-pg18.xxxx.ap-southeast-1.rds.amazonaws.com",
     "cazka.postgres.port": "5432",
     "cazka.postgres.database": "cazka",
     "cazka.postgres.username": "cazka_user",
     "cazka.postgres.password": "password-rahasia-dari-secret-manager",
     "cazka.aws.iot.endpoint": "xxxxxx-ats.iot.ap-southeast-1.amazonaws.com",
     "cazka.aws.iot.root-ca-pem": "-----BEGIN CERTIFICATE-----\nMIIDQTCCAimg...\n-----END CERTIFICATE-----",
     "cazka.aws.iot.certificate-pem": "-----BEGIN CERTIFICATE-----\nMIIDWTCCAkGg...\n-----END CERTIFICATE-----",
     "cazka.aws.iot.private-key-pem": "-----BEGIN RSA PRIVATE KEY-----\nMIIEpAIBAAK...\n-----END RSA PRIVATE KEY-----",
     "cazka.jwt.public-key": "-----BEGIN PUBLIC KEY-----\nMIIBIjANBgkq...\n-----END PUBLIC KEY-----",
     "cazka.jwt.private-key": "-----BEGIN PRIVATE KEY-----\nMIIEvQIBADAN...\n-----END PRIVATE KEY-----"
   }
   ```
2. Ketika microservice (misal `device-registry-service`) meminta profile `postgres,aws-iot` ke Config Server:
   - Config Server otomatis mengambil file `application-postgres.yml` & `application-aws-iot.yml` dari Git **DAN** mengambil key `cazka.postgres.*` & `cazka.aws.iot.*` langsung dari **AWS Secrets Manager**.
   - Karena `aws-secretsmanager` diset `order: 1` (prioritas tertinggi), nilai dari AWS Secrets Manager otomatis mengisi `${cazka.postgres.password:postgres}` dan `${cazka.postgres.host:localhost}`!
   - **Hasilnya:** Tidak perlu expose credential DB/IoT/JWT ke environment variable OS ataupun CI/CD pipeline!

### Flow Saat Dicoba di Lokal (`CAZKA_CONFIG_SERVER_PROFILES=native` — default)
1. Saat dijalankan di lokal, Config Server otomatis memakai profile `native` (hanya membaca folder `./config` di lokal dan **tidak** konek ke AWS Secrets Manager).
2. Karena tidak mengambil dari AWS Secrets Manager, maka `${cazka.postgres.host:localhost}` dan `${cazka.postgres.password:postgres}` otomatis memakai nilai default setelah tanda `:` (yaitu `localhost:5432/cazka`, user `postgres`, password `postgres`).
3. Jika ada file profile baru yang ditambahkan ke folder `config/` (misal `config/application-redis.yml`), langsung terbaca tanpa perlu rebuild Config Server!

---

## 3. Cara Pakai di Masing-Masing Microservice

Di repository masing-masing microservice (yang mengurus port dan config spesifiknya sendiri), cukup tambahkan dependency `spring-cloud-starter-config` dan pilih profile general apa saja yang mau diambil dari Config Server pada `application.yml` service tersebut:

```yaml
server:
  port: 8082

spring:
  application:
    name: device-registry-service
  config:
    import: "configserver:${CAZKA_CONFIG_SERVER_URI:http://localhost:8888}"
  cloud:
    config:
      # Tinggal pilih profile general yang mau di-load dari Config Server
      profile: postgres,aws-iot,jwt,observability
```
