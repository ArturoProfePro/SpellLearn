# Security policy

Do not open public issues for security vulnerabilities or leaked API keys.

- Report vulnerabilities privately via GitHub Security Advisories for this repository.
- Never commit API keys (`oc_sk_...`, Gemini/Groq/OpenRouter keys, `api_key`, `token`, etc.) or
  personal config files (`spelllearn-client.properties`, `spelllearn-server.properties`).
- The mod stores AI credentials only in user/server config files, never in source or player NBT.
- If a key was exposed, revoke/rotate it immediately with the provider.

The current supported line is Minecraft 1.20.1 / Forge 47.4.x, mod version 1.0.x.
