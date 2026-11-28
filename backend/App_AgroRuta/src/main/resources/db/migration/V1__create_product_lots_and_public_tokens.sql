-- Sprint 1: lotes de produccion y tokens publicos de trazabilidad (QR).
-- Compatible con PostgreSQL (y H2 en modo PostgreSQL para pruebas).

CREATE SEQUENCE lot_code_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE product_lots (
    id                       UUID                     PRIMARY KEY,
    code                     VARCHAR(40)              NOT NULL,
    product_type             VARCHAR(50)              NOT NULL,
    variety                  VARCHAR(50),
    quantity                 NUMERIC(14, 3)           NOT NULL,
    unit                     VARCHAR(10)              NOT NULL,
    location_description     VARCHAR(255)             NOT NULL,
    latitude                 DOUBLE PRECISION,
    longitude                DOUBLE PRECISION,
    producer_name            VARCHAR(150)             NOT NULL,
    production_date          DATE,
    harvest_date             DATE,
    parent_lot_id            UUID,
    traceability_status      VARCHAR(20)              NOT NULL,
    created_at               TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at               TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_product_lots_code UNIQUE (code),
    CONSTRAINT fk_product_lots_parent FOREIGN KEY (parent_lot_id) REFERENCES product_lots (id),
    CONSTRAINT ck_product_lots_quantity_positive CHECK (quantity > 0)
);

CREATE INDEX ix_product_lots_created_at ON product_lots (created_at);

CREATE TABLE public_lot_tokens (
    id           UUID                     PRIMARY KEY,
    token        VARCHAR(128)             NOT NULL,
    lot_id       UUID                     NOT NULL,
    status       VARCHAR(20)              NOT NULL,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at   TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uk_public_lot_tokens_token UNIQUE (token),
    CONSTRAINT fk_public_lot_tokens_lot FOREIGN KEY (lot_id) REFERENCES product_lots (id)
);

CREATE INDEX ix_public_lot_tokens_lot_id ON public_lot_tokens (lot_id);
