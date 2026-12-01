use thiserror::Error;

#[derive(Error, Debug)]
pub enum OtiumError {
    #[error("I/O error: {0}")]
    Io(#[from] std::io::Error),
}

pub type Result<T> = std::result::Result<T, OtiumError>;
