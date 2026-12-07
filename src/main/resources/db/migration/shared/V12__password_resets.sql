-- Réinitialisation du mot de passe : un lien à usage unique par compte, envoyé via une file d'envoi.
CREATE TABLE password_resets (
    user_id BIGINT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(64) UNIQUE,
    expires_at TIMESTAMP WITH TIME ZONE,
    encrypted_mail_token VARCHAR(255),
    next_mail_attempt_at TIMESTAMP WITH TIME ZONE,
    last_requested_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_password_resets_mail_due ON password_resets(next_mail_attempt_at);
