# DLNA media servers

Date: 2026-12-24. Status: implemented on `feature/dlna-source`; builds on [network sources](2026-12-24-network-sources-design.md).

## Goal

Browse Plex, Jellyfin, MiniDLNA, routers and other UPnP media servers on the
Network screen like SMB, WebDAV and FTP servers: resume, next episode and
subtitles included.

## Approaches considered

1. **A `ProtocolClient` with readable paths (chosen).** The client maps
   `/Movies/Show/01.mkv` to the server's object IDs, so breadcrumbs, history, the
   queue and subtitle matching work unchanged. Renaming a folder on the server
   loses the progress of its videos.
2. Object IDs in the URI. Survives renames, but some servers reassign IDs on a
   rescan, and breadcrumbs and the player would need a second naming system.
3. The item's HTTP URL handed to the player. Least code, but history would keep
   home addresses and break when they change; no next episode or subtitles.

A UPnP library would bring a whole device stack for one search and one call, so
the client is our own: SSDP over `DatagramChannel`, SOAP over Ktor.

## Discovery

- `SsdpServerDiscovery` repeats an `M-SEARCH` while the hub is on screen, next to
  mDNS. It is plain JVM code: desktop uses it too.
- Android holds a `MulticastLock` meanwhile. Replies are unicast, so this is a
  precaution for Wi-Fi hardware that filters too much.
- A description is read only from the private address that sent the reply, and its
  control URL must stay on that host.

## Identity

`NetworkServer.device` keeps the permanent device ID (UDN) and the path of the
description. Host and port are the last known address. When the server does not
answer there, the client searches for the ID and saves the new address, so the
server and its watch progress survive a new address.

## Browsing and playback

- `Browse` is paged. Titles become file names: `/` is replaced, a missing
  extension comes from the resource, and repeated titles get ` (2)`.
- Subtitles a server offers appear as files beside the video.
- The original resource is preferred over converted ones and is read with range
  requests. Seeking in a converted stream may be slow or impossible.
- Cached object IDs and addresses are dropped and looked up once more when the
  server no longer knows them.

## UX

There is nothing to fill in, so tapping a nearby media server saves and opens it.
Its menu offers Rename and Remove. The manual form does not list DLNA.

## Out of scope

Casting to TVs, thumbnails, server-side search, entering a DLNA address by hand,
IPv6-only servers and servers that require a login.
