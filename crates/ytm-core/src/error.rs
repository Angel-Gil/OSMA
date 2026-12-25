//! Errores tipados del nucleo `ytm-core`.

use std::fmt;

/// Error publico devuelto por las operaciones de red, parseo y resolucion de audio.
#[derive(Clone, Debug, PartialEq, Eq)]
pub enum CoreError {
    Network(String),
    HttpStatus { status: u16, message: String },
    Parse(String),
    StreamUnavailable(String),
    InvalidInput(String),
}

impl fmt::Display for CoreError {
    fn fmt(&self, formatter: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            Self::Network(message) => write!(formatter, "Error de red: {message}"),
            Self::HttpStatus { status, message } => {
                if message.is_empty() {
                    write!(formatter, "Error HTTP {status}")
                } else {
                    write!(formatter, "Error HTTP {status}: {message}")
                }
            }
            Self::Parse(message) => write!(formatter, "Error al procesar respuesta: {message}"),
            Self::StreamUnavailable(message) => {
                write!(formatter, "Audio no disponible: {message}")
            }
            Self::InvalidInput(message) => write!(formatter, "Entrada invalida: {message}"),
        }
    }
}

impl std::error::Error for CoreError {}

impl From<reqwest::Error> for CoreError {
    fn from(error: reqwest::Error) -> Self {
        Self::Network(error.without_url().to_string())
    }
}

impl From<serde_json::Error> for CoreError {
    fn from(error: serde_json::Error) -> Self {
        Self::Parse(error.to_string())
    }
}
