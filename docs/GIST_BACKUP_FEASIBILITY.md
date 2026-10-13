# Feasibility & Compliance: Encrypted GitHub Gist Backup for TeleVault

## 1. Overview & Risk Assessment
TeleVault allows users to back up their configuration and session credentials (including Telegram Bot API tokens and MTProto user session strings) to a remote GitHub Gist. 

> **HIGH-RISK WARNING**: An active MTProto user session string grants **FULL, UNRESTRICTED ACCESS** to the associated Telegram account. Anyone with access to the raw session string can read private chats, download personal media, post to groups/channels, and alter account settings. Therefore, storing this credential externally presents severe security risks if exposed. Storing it unencrypted is unacceptable under any circumstances.

---

## 2. Telegram API Terms of Service & Bot API Rules

### 2.1 Telegram API Terms of Service (MTProto)
- **Official Documentation**: [core.telegram.org/api/terms](https://core.telegram.org/api/terms)
- **Account Ownership & Identity**: Telegram API Terms explicitly prohibit unauthorized access to third-party accounts, deceptive practices, spam, or using tools to harvest data from users without consent.
- **Personal Backup Intended Use**: Using one's own API ID, API Hash, and Telegram user account to create private channels/supergroups for personal media and document backup is legitimate personal usage under Telegram's developer rules.
- **Bulk Storage & Rate Limiting**:
  - Telegram's backend enforces internal limits on file uploads, message frequency, and server-side RPC bandwidth.
  - Bulk storage transfers can trigger `FLOOD_WAIT_X` exceptions or account-level upload throttles if rate limits are exceeded.
  - Applications must strictly observe exponential backoff and rate limiting to avoid triggering automated spam/abuse detection systems.
  - *[verify]*: Telegram does not publish an exact hard gigabyte threshold for user cloud storage; however, excessive parallel streaming or continuous saturating uploads may lead to temporary session revocation or flood wait penalties.

### 2.2 Telegram Bot API Rules
- **Official Documentation**: [core.telegram.org/bots/faq](https://core.telegram.org/bots/faq)
- **File Size Limitations**: Standard Telegram Bot API servers enforce a 50 MB upload limit per file (extendable up to 2000 MB when running a self-hosted Telegram Bot API local server).
- **Rate Limits**: Bots are constrained to sending no more than ~30 messages per second globally and at most 1 message per second to a single group or chat. Multi-bot pooling distributes load but must never be used to spam or bypass Telegram server protections.

---

## 3. GitHub Terms of Service & Gist Security Model

### 3.1 Secret Gists are Unlisted, Not Private
- **Public Visibility via Direct Link**: GitHub "Secret" Gists are merely unlisted, meaning they are hidden from search engines and GitHub's public feed, but they are accessible to anyone who possesses the direct URL or gist ID.
- **Mandatory End-to-End Encryption**: Because secret gists lack access control lists (ACLs) or authentication barriers once the URL is known, all data stored in the gist payload **MUST BE CLIENT-SIDE ENCRYPTED** with authenticated encryption (AES-256-GCM) before leaving the device.
- **Payload Contents**: The stored gist JSON document must contain strictly authenticated ciphertext and key derivation metadata `{version, kdf_params, salt, nonce, ciphertext, tag}`. Neither the encryption passphrase, nor the GitHub PAT, nor any plaintext tokens or session strings may ever appear in the gist.

### 3.2 GitHub Acceptable Use & Token Permissions
- **GitHub Terms of Service**: GitHub prohibits storing plaintext malicious data, exposed API tokens, or compromised secrets on its infrastructure. Client-side encrypted ciphertext backups derived from high-entropy keys comply with storage guidelines.
- **Least-Privilege Token Scoping**:
  - The GitHub Personal Access Token (PAT) provided by the user must be restricted solely to the `gist` scope (or fine-grained PAT with Read & Write permissions for Gists only).
  - The application must validate this token before use and store it locally exclusively within Android Keystore-backed encrypted storage (`EncryptedSharedPreferences`).
