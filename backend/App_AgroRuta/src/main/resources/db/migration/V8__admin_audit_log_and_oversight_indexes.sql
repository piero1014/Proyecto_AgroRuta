-- Sprint 8 (ADR-048/049): auditoria de acciones administrativas e indices para las consultas de supervision.
-- No modifica ni borra datos existentes.

CREATE TABLE admin_audit_log (
    id           UUID                     PRIMARY KEY,
    occurred_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    user_id      UUID,
    username     VARCHAR(120)             NOT NULL,
    role         VARCHAR(20)              NOT NULL,
    action       VARCHAR(40)              NOT NULL,
    entity_type  VARCHAR(40)              NOT NULL,
    entity_id    VARCHAR(80),
    details      VARCHAR(2000)
);

CREATE INDEX ix_admin_audit_log_occurred_at ON admin_audit_log (occurred_at);

-- Consultas de supervision (listados por fecha y por participante)
CREATE INDEX ix_product_listings_created_at ON product_listings (created_at);
CREATE INDEX ix_product_listings_participant ON product_listings (participant_id);
CREATE INDEX ix_transport_listings_created_at ON transport_listings (created_at);
CREATE INDEX ix_negotiations_created_at ON negotiations (created_at);
CREATE INDEX ix_lot_events_occurred_at ON lot_events (occurred_at);
