//! Autenticacion por cookies de sesion y firma `SAPISIDHASH` para InnerTube.

use std::collections::HashMap;

use sha1::{Digest, Sha1};

/// Sesion autenticada derivada de las cookies capturadas tras iniciar sesion en WebView.
#[derive(Clone, Debug)]
pub struct AuthSession {
    raw_cookie: String,
    cookie_map: HashMap<String, String>,
}

impl AuthSession {
    /// Crea una sesion parseando el header `Cookie` completo.
    pub fn from_cookie_header(raw_cookie: &str) -> Self {
        let mut cookie_map = HashMap::new();
        for pair in raw_cookie.split(';') {
            if let Some((key, value)) = pair.split_once('=') {
                let clean_key = key.trim();
                let clean_value = value.trim();
                if !clean_key.is_empty() && !clean_value.is_empty() {
                    cookie_map.insert(clean_key.to_owned(), clean_value.to_owned());
                }
            }
        }
        Self {
            raw_cookie: raw_cookie.trim().to_owned(),
            cookie_map,
        }
    }

    pub fn raw_cookie(&self) -> &str {
        &self.raw_cookie
    }

    pub fn is_authenticated(&self) -> bool {
        self.cookie_map.contains_key("SAPISID")
            || self.cookie_map.contains_key("__Secure-1PAPISID")
    }

    /// Construye el header `Authorization: SAPISIDHASH ...` exigido por `music.youtube.com`.
    pub fn build_authorization_header(&self, origin: &str, unix_secs: u64) -> Option<String> {
        let schemes = [
            ("SAPISIDHASH", "SAPISID"),
            ("SAPISID1PHASH", "__Secure-1PAPISID"),
            ("SAPISID3PHASH", "__Secure-3PAPISID"),
        ];

        let tokens: Vec<String> = schemes
            .iter()
            .filter_map(|(scheme, cookie_name)| {
                let sid_value = self.cookie_map.get(*cookie_name)?;
                let digest_input = format!("{unix_secs} {sid_value} {origin}");
                let hash_hex = format!("{:x}", Sha1::digest(digest_input.as_bytes()));
                Some(format!("{scheme} {unix_secs}_{hash_hex}"))
            })
            .collect();

        (!tokens.is_empty()).then(|| tokens.join(" "))
    }
}
