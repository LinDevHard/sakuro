# Network sources (SMB, WebDAV, FTP)

Date: 2026-12-24. Status: implemented on `feature/network-sources`.

## Goal

Browse a home server and play its videos with the same quality as local files:
resume, next episode, sidecar subtitles, upscaling. No account, no cloud, and
nothing that would keep the `foss` flavor out of F-Droid.

## Approaches considered

1. **Own browser and protocol clients behind a byte-stream contract (chosen).**
   Full control over errors, resume and UI. Three free-software clients.
2. A localhost HTTP proxy in front of the servers. Works with any engine, but
   opens a port other apps can reach and adds a second buffering layer.
3. Storage Access Framework providers from other apps. Almost no code, but the
   user has to install and configure a second app, and Android TV lacks it.

## Layers

| Layer | Module | Knows about |
|---|---|---|
| URI and byte-stream contract | `core-model` | nothing |
| Servers, credentials, protocols, discovery | `core-network` | `core-model` |
| Screens and state | `feature-network` | `core/*` |
| Playback | `engine-media3` | the contract in `core-model` only |
| Wiring | `androidApp`, `desktopApp` | everything |

- Media is addressed as `sakuro-net://<server id>/<path>`. The URI never holds a
  host, user name or password, so history and diagnostics cannot leak them, and
  editing a server keeps its watch progress.
- Protocol clients live in a source set shared by Android and desktop, so they
  run against real servers in plain JVM tests.
- Passwords are encrypted with an Android Keystore key and kept outside the
  server list. Desktop is a sandbox and keeps them in memory only.

## Protocols

| Protocol | Library (license) | Scope |
|---|---|---|
| SMB 2/3 | smbj, smbj-rpc (Apache-2.0, BSD-3-Clause) | share listing, NTLM, guest; SMB1 is not supported |
| WebDAV | Ktor Client with its OkHttp engine (Apache-2.0) | HTTP and HTTPS, Basic and Digest, range requests |
| FTP | Commons Net (Apache-2.0) | FTP, explicit TLS, implicit TLS on port 990 |

Ktor is the project's HTTP client of choice. It runs on the OkHttp engine because Ktor's own
CIO engine has community reports of failing against TLS 1.3-only servers. Ktor has no SMB or
FTP client, so those keep dedicated libraries.

An unknown TLS certificate is never accepted silently: the user sees its SHA-256
fingerprint and may trust that exact certificate for that server.

## UX

- The library's header opens **Network**: continue watching, saved servers,
  servers found nearby (mDNS) and "Open link".
- Adding a server accepts a pasted address (`smb://nas/Movies`) and fills in the
  rest. Saving first checks the connection and explains what went wrong.
- Folders come first, names sort naturally, and only folders and videos show.

## Out of scope

Server-side thumbnails and durations (each would read megabytes over the
network), uploads and file management, SFTP and NFS. DLNA followed in a
[design of its own](2026-12-24-dlna-source-design.md).
