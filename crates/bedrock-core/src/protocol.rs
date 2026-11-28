//! Small, tested protocol primitives.
//!
//! This is not a complete Bedrock networking stack. Bedrock networking also
//! needs RakNet/UDP transport, session negotiation, encryption, authentication,
//! packet IDs, and version-specific packet schemas.

use thiserror::Error;

/// Bedrock network transport is built over UDP with RakNet framing.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TransportKind {
    UdpRakNet,
}

/// A protocol version must be selected explicitly; never guess the server version.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct BedrockProtocolVersion {
    pub major: u16,
    pub minor: u16,
    pub patch: u16,
}

/// Errors produced by bounded packet primitive decoders.
#[derive(Debug, Error, PartialEq, Eq)]
pub enum CodecError {
    #[error("input ended before the VarInt was complete")]
    Truncated,
    #[error("VarInt is longer than five bytes")]
    TooLong,
    #[error("VarInt exceeds the u32 range")]
    Overflow,
}

/// Encode an unsigned 32-bit VarInt into the supplied byte buffer.
pub fn write_varint(mut value: u32, output: &mut Vec<u8>) {
    loop {
        if value < 0x80 {
            output.push(value as u8);
            return;
        }

        output.push(((value as u8) & 0x7f) | 0x80);
        value >>= 7;
    }
}

/// Decode one unsigned 32-bit VarInt and return its value and bytes consumed.
///
/// The decoder is bounded to five bytes and rejects values that overflow u32.
pub fn read_varint(input: &[u8]) -> Result<(u32, usize), CodecError> {
    let mut result = 0u32;

    for index in 0..5 {
        let byte = *input.get(index).ok_or(CodecError::Truncated)?;

        if index == 4 && (byte & 0xf0) != 0 {
            return Err(CodecError::Overflow);
        }

        result |= u32::from(byte & 0x7f) << (index * 7);

        if (byte & 0x80) == 0 {
            return Ok((result, index + 1));
        }
    }

    Err(CodecError::TooLong)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn varint_round_trips_boundary_values() {
        let values = [0, 1, 127, 128, 255, 16_384, u32::MAX];

        for value in values {
            let mut encoded = Vec::new();
            write_varint(value, &mut encoded);
            assert_eq!(read_varint(&encoded), Ok((value, encoded.len())));
        }
    }

    #[test]
    fn varint_rejects_truncated_input() {
        assert_eq!(read_varint(&[0x80]), Err(CodecError::Truncated));
    }

    #[test]
    fn varint_rejects_overflow() {
        assert_eq!(
            read_varint(&[0xff, 0xff, 0xff, 0xff, 0x10]),
            Err(CodecError::Overflow)
        );
    }

    #[test]
    fn varint_rejects_more_than_five_bytes() {
        assert_eq!(
            read_varint(&[0x80, 0x80, 0x80, 0x80, 0x80]),
            Err(CodecError::TooLong)
        );
    }
}
