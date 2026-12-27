use thiserror::Error;

#[derive(Debug, Error)]
pub enum CoreError {
    #[error("postcard cozme hatasi: {0}")]
    Decode(#[from] postcard::Error),
    #[error("G/C hatasi: {0}")]
    StorageIo(#[from] std::io::Error),
    #[error("bozuk durum dosyasi: {0}")]
    CorruptState(String),
    #[error("gecersiz yedek dosyasi: {0}")]
    BackupInvalid(String),
    #[error("XML ayristirma hatasi: {0}")]
    XmlParse(String),
    #[error("gecersiz yerlesim: {0}")]
    LayoutInvalid(String),
    #[error("oge bulunamadi: {0}")]
    NotFound(String),
    #[error("veri boyutu siniri asildi")]
    PayloadTooLarge,
    #[error("ic hata: {0}")]
    Internal(String),
    #[error("desteklenmeyen daha yeni sema surumu: {0}")]
    NewerSchema(u32),
}

impl CoreError {
    #[optimize(size)]
    pub fn code(&self) -> u16 {
        match self {
            Self::Decode(_) => 1,
            Self::StorageIo(_) => 2,
            Self::CorruptState(_) => 3,
            Self::BackupInvalid(_) => 4,
            Self::XmlParse(_) => 5,
            Self::LayoutInvalid(_) => 6,
            Self::NotFound(_) => 7,
            Self::PayloadTooLarge => 8,
            Self::Internal(_) => 9,
            Self::NewerSchema(_) => 10,
        }
    }
}
