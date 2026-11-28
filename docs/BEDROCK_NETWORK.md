# Bedrock multiplayer engineering notes

## Current implementation
TSI Voxel can query a supplied HTTP(S) signalling base URL and read the documented `GET /v1/join` server metadata. This detects whether a server advertises a NetherNet join endpoint. It does not log in and does not open a game session.

## Why modern Bedrock is not a simple UDP socket

The current Bedrock protocol documentation describes NetherNet as a WebRTC transport. A client must:
1. Query `GET /v1/join` for server capability and metadata.
2. Create a WebRTC peer connection and the required reliable/unreliable data channels.
3. Complete ICE gathering and send the complete SDP offer to `POST /v1/join/{networkId}`.
4. Validate the returned SDP answer and its operator identity assertion.
5. Present a valid authenticated player identity assertion in the offer; this includes a GameServerToken and a detached signature bound to the WebRTC certificate fingerprint.
6. Establish DTLS/SCTP data channels, then run the Bedrock login and packet state machine.
7. Implement the matching version's packet codecs, compression/encryption, resource-pack negotiation, chunks, entities, player movement, inventory, events and disconnect handling.

The identity assertion must come from a legitimate supported account/authentication flow. Never hardcode, forge, share or bypass player tokens.

## Java protocol libraries
CloudburstMC/Protocol is a Java Bedrock packet protocol library. Its published connection module includes traditional RakNet transport, so it is useful for packet serialization and legacy compatibility but does not alone supply the modern NetherNet/WebRTC client plus Mojang account identity assertions.

## Current support status
- Server metadata probe: implemented.
- Authenticated Bedrock login: not implemented.
- NetherNet WebRTC transport: not implemented.
- Bedrock packet exchange: not implemented.
- Multiplayer world sync: not implemented.

Do not treat a successful metadata probe as a server login.
