//! Read-only inspection and validation for Bedrock add-on archives.
//!
//! No archive files are extracted by this module. Avoiding extraction also
//! avoids path traversal ("zip slip") problems during the initial import stage.

use std::{
    fs::File,
    io::{Cursor, Read, Seek},
    path::Path,
};

use serde::Deserialize;
use thiserror::Error;
use uuid::Uuid;
use zip::ZipArchive;

const MAX_MANIFEST_BYTES: u64 = 2 * 1024 * 1024;
const MAX_NESTED_PACK_BYTES: u64 = 128 * 1024 * 1024;

#[derive(Debug, Error)]
pub enum AddonError {
    #[error("unsupported file extension: expected .mcpack or .mcaddon")]
    UnsupportedExtension,
    #[error("archive is invalid: {0}")]
    InvalidArchive(String),
    #[error("manifest.json is missing")]
    MissingManifest,
    #[error("manifest.json is larger than the 2 MiB safety limit")]
    ManifestTooLarge,
    #[error("manifest JSON is invalid: {0}")]
    InvalidManifest(String),
    #[error("manifest header UUID is invalid")]
    InvalidHeaderUuid,
    #[error("manifest module UUID is invalid")]
    InvalidModuleUuid,
    #[error("manifest version must contain exactly three non-negative integers")]
    InvalidVersion,
    #[error("manifest must contain at least one module")]
    MissingModules,
    #[error("add-on archive contains no readable pack manifest")]
    EmptyAddonBundle,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PackageSummary {
    pub file_name: String,
    pub extension: String,
    pub packs: Vec<PackSummary>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PackSummary {
    pub name: String,
    pub description: Option<String>,
    pub header_uuid: String,
    pub version: [u32; 3],
    pub module_count: usize,
    pub module_types: Vec<String>,
}

#[derive(Debug, Deserialize)]
struct Manifest {
    header: Header,
    modules: Vec<Module>,
}

#[derive(Debug, Deserialize)]
struct Header {
    name: String,
    #[serde(default)]
    description: Option<String>,
    uuid: String,
    version: Vec<u32>,
}

#[derive(Debug, Deserialize)]
struct Module {
    #[serde(rename = "type")]
    kind: String,
    uuid: String,
    version: Vec<u32>,
}

/// Inspect a .mcpack or .mcaddon archive without extracting its contents.
pub fn inspect_package(path: impl AsRef<Path>) -> Result<PackageSummary, AddonError> {
    let path = path.as_ref();
    let extension = path
        .extension()
        .and_then(|value| value.to_str())
        .unwrap_or_default()
        .to_ascii_lowercase();

    if extension != "mcpack" && extension != "mcaddon" {
        return Err(AddonError::UnsupportedExtension);
    }

    let file_name = path
        .file_name()
        .and_then(|value| value.to_str())
        .unwrap_or("unnamed-package")
        .to_owned();

    let file = File::open(path)
        .map_err(|error| AddonError::InvalidArchive(error.to_string()))?;
    let mut archive = ZipArchive::new(file)
        .map_err(|error| AddonError::InvalidArchive(error.to_string()))?;

    let mut packs = Vec::new();

    if let Some(pack) = read_root_manifest(&mut archive)? {
        packs.push(pack);
    }

    if extension == "mcaddon" && packs.is_empty() {
        let entry_count = archive.len();

        for index in 0..entry_count {
            let bytes = {
                let mut entry = archive
                    .by_index(index)
                    .map_err(|error| AddonError::InvalidArchive(error.to_string()))?;

                if !entry.name().to_ascii_lowercase().ends_with(".mcpack") {
                    continue;
                }

                if entry.size() > MAX_NESTED_PACK_BYTES {
                    continue;
                }

                let mut bytes = Vec::with_capacity(entry.size() as usize);
                entry
                    .read_to_end(&mut bytes)
                    .map_err(|error| AddonError::InvalidArchive(error.to_string()))?;
                bytes
            };

            let cursor = Cursor::new(bytes);
            let mut nested = ZipArchive::new(cursor)
                .map_err(|error| AddonError::InvalidArchive(error.to_string()))?;

            if let Some(pack) = read_root_manifest(&mut nested)? {
                packs.push(pack);
            }
        }
    }

    if packs.is_empty() {
        return Err(if extension == "mcpack" {
            AddonError::MissingManifest
        } else {
            AddonError::EmptyAddonBundle
        });
    }

    Ok(PackageSummary {
        file_name,
        extension,
        packs,
    })
}

fn read_root_manifest<R: Read + Seek>(
    archive: &mut ZipArchive<R>,
) -> Result<Option<PackSummary>, AddonError> {
    let mut entry = match archive.by_name("manifest.json") {
        Ok(entry) => entry,
        Err(zip::result::ZipError::FileNotFound) => return Ok(None),
        Err(error) => return Err(AddonError::InvalidArchive(error.to_string())),
    };

    if entry.size() > MAX_MANIFEST_BYTES {
        return Err(AddonError::ManifestTooLarge);
    }

    let mut bytes = Vec::with_capacity(entry.size() as usize);
    entry
        .take(MAX_MANIFEST_BYTES + 1)
        .read_to_end(&mut bytes)
        .map_err(|error| AddonError::InvalidArchive(error.to_string()))?;

    if bytes.len() as u64 > MAX_MANIFEST_BYTES {
        return Err(AddonError::ManifestTooLarge);
    }

    let manifest: Manifest = serde_json::from_slice(&bytes)
        .map_err(|error| AddonError::InvalidManifest(error.to_string()))?;

    validate_manifest(manifest).map(Some)
}

fn validate_manifest(manifest: Manifest) -> Result<PackSummary, AddonError> {
    Uuid::parse_str(&manifest.header.uuid).map_err(|_| AddonError::InvalidHeaderUuid)?;
    let header_version = to_version(&manifest.header.version)?;

    if manifest.modules.is_empty() {
        return Err(AddonError::MissingModules);
    }

    let mut module_types = Vec::with_capacity(manifest.modules.len());

    for module in &manifest.modules {
        Uuid::parse_str(&module.uuid).map_err(|_| AddonError::InvalidModuleUuid)?;
        let _module_version = to_version(&module.version)?;
        module_types.push(module.kind.clone());
    }

    Ok(PackSummary {
        name: manifest.header.name,
        description: manifest.header.description,
        header_uuid: manifest.header.uuid,
        version: header_version,
        module_count: manifest.modules.len(),
        module_types,
    })
}

fn to_version(value: &[u32]) -> Result<[u32; 3], AddonError> {
    if value.len() != 3 {
        return Err(AddonError::InvalidVersion);
    }

    Ok([value[0], value[1], value[2]])
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_three_part_version() {
        assert_eq!(to_version(&[1, 20, 5]).unwrap(), [1, 20, 5]);
        assert!(matches!(to_version(&[1, 2]), Err(AddonError::InvalidVersion)));
    }

    #[test]
    fn rejects_invalid_header_uuid() {
        let manifest = Manifest {
            header: Header {
                name: "Test".into(),
                description: None,
                uuid: "not-a-uuid".into(),
                version: vec![1, 0, 0],
            },
            modules: vec![Module {
                kind: "resources".into(),
                uuid: "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa".into(),
                version: vec![1, 0, 0],
            }],
        };

        assert!(matches!(
            validate_manifest(manifest),
            Err(AddonError::InvalidHeaderUuid)
        ));
    }

    #[test]
    fn validates_a_pack_manifest() {
        let manifest = Manifest {
            header: Header {
                name: "Test Resource Pack".into(),
                description: Some("Unit test".into()),
                uuid: "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa".into(),
                version: vec![1, 0, 0],
            },
            modules: vec![Module {
                kind: "resources".into(),
                uuid: "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb".into(),
                version: vec![1, 0, 0],
            }],
        };

        let result = validate_manifest(manifest).unwrap();
        assert_eq!(result.name, "Test Resource Pack");
        assert_eq!(result.module_types, vec!["resources"]);
        assert_eq!(result.version, [1, 0, 0]);
    }
}
