# Droid Tunnel — Standalone Offline `.drcfg` Web Decryptor

This tool is completely separated from the Android app APK. It runs locally in any modern browser using the built-in Web Crypto API.

## How to Use Offline
1. Open `index.html` directly in Chrome, Firefox, Edge, or Safari (no server or internet connection required).
2. Switch between **Decrypt .drcfg** and **Encrypt .drcfg**.
3. Drop a `.drcfg` / `.json` file (or paste its JSON content).
4. Enter your passphrase / 2,048-character ultra key (or generate a new random key locally when encrypting).
5. Click **Decrypt Locally** or **Encrypt Locally**, then copy or download the result.

## Encryption & Privacy
- **Format `drcfg-encrypted-v2` (default):** `PBKDF2-HMAC-SHA256` (`600,000` rounds, 64-byte random salt) deriving two independent 256-bit keys for dual-layer cascaded `AES-256-GCM` with independent 96-bit IVs and header-bound AAD (`"drcfg-encrypted-v2:<iterations>"`).
- **Backward compatibility:** Still decrypts legacy `drcfg-encrypted-v1` files.
- **Ultra-key generator:** Uses `crypto.getRandomValues` with rejection sampling to create 2,048-character random keys locally. Store keys securely yourself—there is no master key or recovery backdoor.
- **Zero network:** Enforced by `<meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline';">`. Files and keys never leave your device.
