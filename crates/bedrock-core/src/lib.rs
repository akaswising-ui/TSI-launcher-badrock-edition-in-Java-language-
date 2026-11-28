//! Rust core for the TSI Bedrock launcher.
//!
//! Android UI concerns stay outside the core so protocol and add-on logic can
//! be tested on desktop CI before JNI integration.

pub mod addon;
pub mod protocol;

/// Native core version, separate from the Android application version.
pub const CORE_VERSION: &str = env!("CARGO_PKG_VERSION");
