# Bedrock server interoperability

## Target architecture

The game renderer and local world remain independent of the Bedrock protocol implementation.

    Voxel Game
       |
    Game Network API
       |
    Bedrock Session State Machine
       |
    Bedrock Packet Codec (versioned)
       |
    Transport Adapter
       |-----------------------------|
    NetherNet / WebRTC         Legacy RakNet / UDP
    (modern versions)          (older versions only)

## Current compatibility facts

The Bedrock protocol reference lists protocol version 2259 for game version 1.26.70-beta.26, published on 2026-11-17. The stable server/client rollout is moving to NetherNet. Mojang's server help says that from the 2026-10-29 networking change, self-hosted BDS servers should use 26.60 or newer, open TCP and UDP port 19132, and set `transport=nethernet`.

NetherNet is not a RakNet packet wrapper. Mojang's partner guide specifies:
- HTTPS capability check using `GET /v1/join`.
- SDP offer/answer exchange using `POST /v1/join/{networkId}`.
- WebRTC over DTLS/SCTP with reliable and unreliable data channels.
- A client identity assertion containing a GameServerToken and a detached signature bound to the WebRTC certificate fingerprint.
- Validation of the server identity assertion and trust handling.

The client identity assertion is a real authentication requirement. Do not hardcode, forge, reuse or bypass player tokens. Implement a supported account flow and key handling before attempting authenticated multiplayer.

## Java libraries

CloudburstMC/Protocol is an Apache-2.0 Java Bedrock packet protocol library and documents versioned Bedrock codecs. It is useful as a packet-codec dependency after checking its current version support. It does not, by itself, make this game's rendering, authentication, or modern NetherNet client implementation complete.

## Explicit status

The current TSI Voxel build only has a local single-player prototype. It does not connect to Java or Bedrock servers. Server compatibility must remain marked experimental until a real test client can authenticate and complete login, receive chunks, move, break/place blocks, synchronize entities and disconnect cleanly against a versioned server test matrix.
