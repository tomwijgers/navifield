# Feature Specification: Navidrome Auth & Settings

**Project:** Navifield  
**Milestone:** 1 — Foundation, Auth & Offline Catalog  
**Feature ID:** `1.3`  
**Est. PR Size:** M  
**Priority:** P0  
**Status:** Draft v1.0  
**Dependencies:** `1.1`, `1.2`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Enable users to connect, test, authenticate, and persist credentials for their self-hosted Navidrome server securely using Android Keystore encryption, and establish the Settings screen foundation.
* **In Scope:**
  * Server Setup / Onboarding UI (Server URL, Username, Password, "Test Connection", "Save & Sync").
  * URL validation & normalization (supporting `https://` and `http://` LAN/Tailscale hosts, optional custom ports and base paths, rejecting malformed URLs).
  * Subsonic/OpenSubsonic salted MD5 token authentication (`u`, `t = md5(password + salt)`, `s = randomSalt`, `v = 1.16.1`, `c = Navifield`, `f = json`).
  * Connectivity & credential validation via `/rest/ping`.
  * `SecretStore` implementation in `androidMain` encrypting secrets via Android Keystore AES-256-GCM wrapped around Jetpack DataStore (`datastore-preferences-core`), plus non-secret `AppPreferencesRepository` for server URL, username, and `ThemeMode`.
  * Settings screen foundation: Server & Sync section (connected URL/username, server version, "Edit Server", "Disconnect"), Appearance section (`Dark` / `Light` / `System` theme selector), and clean extension slots for later milestones (Audio Quality, Scrobbling, Storage, Gemini BYOK).
* **Out of Scope:**
  * Full library catalog syncing (`1.4`), audio quality transcoding preferences (`2.1`, `3.1`), or Gemini BYOK configuration (`5.1`).

## 2. User Flows & Functional Requirements

* **FR-1.3-01 (Server Connection Form & Validation):** The user can enter a Navidrome server URL, username, and password; the UI validates non-empty fields and well-formed `http`/`https` URLs before issuing network calls.
* **FR-1.3-02 (Test Connection via `/rest/ping`):** Tapping **"Test Connection"** computes a fresh salted auth query, calls `/rest/ping`, and displays either success (server version / OpenSubsonic identity) or a mapped `DomainError` message (`Unauthorized`, `NetworkUnavailable`, `InvalidUrl`, or `ServerError`).
* **FR-1.3-03 (Secure Credential Persistence):** Tapping **"Save & Sync"** stores the password inside `SecretStore` (Android Keystore AES-256-GCM over DataStore) and persists server URL + username in preferences, then routes to the main 3-tab app shell and triggers initial catalog sync (`1.4`).
* **FR-1.3-04 (Settings Foundation & Theme Selection):** Users can open Settings from Home to inspect the active server connection, change `ThemeMode` (`Dark` default, `Light`, `System`) with immediate UI update, or reconfigure credentials.
* **FR-1.3-05 (Clean Disconnect):** Tapping **"Disconnect"** confirms with the user, clears Navidrome credentials via `SecretStore.clearNavidromePassword()`, clears local catalog/playlists/telemetry/queue, permanent offline downloads (`files/offline_verified/`), lookahead cache (`cache/lookahead_verified/`), and cover art cache (`cache/cover_art/`), while preserving any optional Gemini BYOK API key unless the user clears it in Gemini settings (or chooses to clear all data), and returns to Server Setup.

## 3. Domain Rules & Business Logic

* **BR-1.3-01 (Salted Token Auth Generation):** Every authenticated Subsonic request must generate a fresh random salt (`>= 8` alphanumeric characters) and compute `t = lowercaseHex(md5(password + salt))` in pure Kotlin (`commonMain`), never transmitting plaintext passwords in query parameters.
* **BR-1.3-02 (Zero Secret Logging):** Passwords, salts, and computed auth tokens (`t`, `s`, `p`) must be redacted from all Ktor HTTP logging plugins and diagnostic logs.
* **BR-1.3-03 (No Deprecated Encryption APIs):** `EncryptedSharedPreferences` must not be used; `SecretStore` must use Android Keystore AES-256-GCM key wrapping over DataStore.
* **BR-1.3-04 (Subsonic Envelope Error Mapping):** Even when HTTP returns `200 OK`, if `subsonic-response.status == "failed"`, map `error.code == 40` (wrong username/password) or `50` (unauthorized) to `DomainError.Unauthorized`, and all other Subsonic error codes to `DomainError.ServerError(code, message)`.

## 4. Data Contracts & Interfaces

```kotlin
data class ServerConfig(
    val baseUrl: String,
    val username: String,
    val serverVersion: String? = null
)

interface SubsonicAuthSigner {
    fun signParams(username: String, password: String): Map<String, String>
}

interface AuthRepository {
    suspend fun testConnection(baseUrl: String, username: String, password: String): Result<ServerConfig>
    suspend fun saveConnection(config: ServerConfig, password: String)
    suspend fun disconnect(clearAllSecrets: Boolean = false)
    fun observeServerConfig(): Flow<ServerConfig?>
}
```

* **Navidrome Endpoint:** `GET <baseUrl>/rest/ping`

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Trailing Slash or Missing Scheme** | User enters `music.lan:4533/` or `192.168.1.10:4533`. | Trim whitespace and trailing slashes; if scheme is missing, reject deterministically with `DomainError.InvalidUrl` and display an inline hint to include `http://` or `https://` rather than silently guessing a scheme. |
| **Wrong Credentials (`code = 40`)** | `/rest/ping` returns HTTP 200 with Subsonic `status = "failed"`, `code = 40`. | Maps to `DomainError.Unauthorized`; inline error states "Invalid username or password" without clearing the URL field. |
| **Self-Signed / Unreachable LAN Server** | Timeout, DNS failure, or TLS handshake error. | Maps to `DomainError.NetworkUnavailable` (or TLS detail message without raw stack trace) and allows immediate retry or URL edit. |
| **Keystore Key Invalidation** | Device biometric/Keystore reset corrupts ciphertext in DataStore. | Fail safely by clearing unreadable secret, surfacing re-authentication prompt without crashing app startup. |

## 6. Acceptance Criteria

1. **AC-1.3-01 (Maps to FR-1.3-02, BR-1.3-01, BR-1.3-04):** Given saved Subsonic JSON fixture responses in `commonTest`, when `SubsonicAuthSigner` signs parameters and the client parses `/rest/ping` success and error `code=40` payloads, then unit tests verify exact MD5 token computation and `DomainError.Unauthorized` mapping.
2. **AC-1.3-02 (Maps to FR-1.3-03, BR-1.3-02, BR-1.3-03):** Given valid Navidrome credentials, when the user saves the connection, then the password is encrypted via `SecretStore` (no plaintext stored in DataStore preferences) and redacted from HTTP logs.
3. **AC-1.3-03 (Maps to FR-1.3-04, FR-1.3-05):** Given a connected app, when the user switches `ThemeMode` in Settings or taps Disconnect, then the theme updates immediately and Disconnect clears Navidrome credentials/data and returns to onboarding.
