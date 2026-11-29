# Bedrock multiplayer networking

## Compatibility model

Bedrock networking is not one universal transport. Server support depends on the
server release, transport, authenticated identity, protocol codec, and server policy.

- Legacy dedicated servers may expose RakNet/UDP.
- Newer Bedrock dedicated-server releases use NetherNet over WebRTC. RakNet is
  deprecated for the Bedrock 26.60 client generation.
- A successful server metadata probe is not a login and is not proof of gameplay
  compatibility.
- Java Edition servers use a different protocol and require a separate client and
  world-state mapping layer.

The current Mojang protocol reference lists Bedrock 1.26.70-beta.26,
protocol 2259. This is a beta protocol reference and is not a promise of
stable-release compatibility.

## NetherNet connection sequence

The documented HTTP signaling flow is:

1. GET the server's /v1/join endpoint to discover NetherNet capability and metadata.
2. Create a WebRTC peer connection using full ICE gathering (trickle ICE disabled),
   TCP candidates disabled, max-bundle, and no STUN/TURN servers for the standard
   HTTP-signaling profile.
3. Create ordered ReliableDataChannel and unordered UnreliableDataChannel channels.
4. Create and set the local SDP offer, then wait for ICE gathering to complete.
5. Add the authenticated client a=identity assertion to the offer.
6. POST the complete SDP offer to /v1/join/{networkId}, with Content-Type
   application/sdp.
7. Validate the server a=identity assertion and its fingerprint signature.
   Strip the identity attribute before passing the SDP answer to WebRTC.
8. Set the remote SDP answer and wait for DTLS/SCTP and both data channels to open.
9. Apply NetherNet one-byte data framing. Reliable messages may be fragmented;
   unreliable messages must fit in a single SCTP message.

## Implementation status in 0.6.11

- Existing HTTP metadata probe: implemented.
- NetherNet one-byte reliable/unreliable framing and reliable fragment
  reassembly: implemented and covered by core unit tests.
- Android WebRTC library dependency: added.
- Android WebRTC peer creation, full ICE collection, SDP HTTP exchange, identity
  provider hand-off, and data-channel open/send/receive transport: implemented
  as a transport integration requiring an authenticated identity provider.
- A production identity provider that obtains the genuine Minecraft
  GameServerToken and signs/verifies the SDP identity assertions is not yet
  implemented. Microsoft/Xbox XSTS tokens are not interchangeable with this token.
- Bedrock packet codecs and state machine (NetworkSettings, Login, encryption,
  compression, resource packs, StartGame, chunks, entities, movement, inventory,
  chat, disconnect and transfer) are not yet connected to the transport.
- The game world does not yet apply incoming server-authoritative state.
- Java Edition protocol compatibility is a separate implementation.

Do not display a server as playable until authentication, server identity,
protocol negotiation, the Bedrock login sequence, and world synchronization
have all succeeded.

## Security requirements

Never forge or hardcode player tokens. Never accept an invalid or missing server
identity assertion. Prefer HTTPS signaling. Plain HTTP must only be enabled for
LAN intentionally and must be combined with persistent trust-on-first-use
verification and public-key pinning.
