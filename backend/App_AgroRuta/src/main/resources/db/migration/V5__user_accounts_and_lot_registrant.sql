-- Sprint 5 (ADR-042): cuentas de usuario con rol y registrante del lote. No modifica datos existentes.

CREATE TABLE user_accounts (
    id              UUID                     PRIMARY KEY,
    username        VARCHAR(60)              NOT NULL,
    password_hash   VARCHAR(100)             NOT NULL,
    role            VARCHAR(20)              NOT NULL,
    participant_id  UUID,
    status          VARCHAR(20)              NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    last_login_at   TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uq_user_accounts_username UNIQUE (username),
    CONSTRAINT fk_user_accounts_participant FOREIGN KEY (participant_id) REFERENCES participants (id),
    CONSTRAINT ck_user_accounts_role CHECK (role IN ('ADMIN', 'REGULATOR', 'OPERATOR')),
    CONSTRAINT ck_user_accounts_status CHECK (status IN ('ACTIVE', 'DISABLED')),
    -- Un operador representa exactamente un participante; administrador y regulador no representan ninguno.
    CONSTRAINT ck_user_accounts_participant CHECK (
        (role = 'OPERATOR' AND participant_id IS NOT NULL) OR (role <> 'OPERATOR' AND participant_id IS NULL))
);

CREATE INDEX ix_user_accounts_participant ON user_accounts (participant_id);

-- Participante (autenticado) que registro el lote. Nulo en lotes previos a la autenticacion.
ALTER TABLE product_lots ADD COLUMN registered_by_participant_id UUID;
