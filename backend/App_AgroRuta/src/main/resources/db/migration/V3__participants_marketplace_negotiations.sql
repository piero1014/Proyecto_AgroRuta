-- Sprint 3: participantes, marketplace de productos y de transporte, negociaciones y acuerdos.
-- Compatible con PostgreSQL (y H2 en modo PostgreSQL para pruebas). No modifica datos ni eventos existentes.

-- ---------------------------------------------------------------- Participantes
CREATE TABLE participants (
    id                UUID                     PRIMARY KEY,
    display_name      VARCHAR(150)             NOT NULL,
    participant_type  VARCHAR(20)              NOT NULL,
    status            VARCHAR(20)              NOT NULL,
    registered_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE participant_capabilities (
    participant_id  UUID        NOT NULL,
    capability      VARCHAR(20) NOT NULL,
    CONSTRAINT pk_participant_capabilities PRIMARY KEY (participant_id, capability),
    CONSTRAINT fk_participant_capabilities_participant FOREIGN KEY (participant_id) REFERENCES participants (id)
);

-- ---------------------------------------------------------------- Lotes: cantidad comprometida en acuerdos
ALTER TABLE product_lots ADD COLUMN committed_quantity NUMERIC(14, 3) DEFAULT 0 NOT NULL;
-- Disponible + comprometido nunca supera la cantidad de origen (lo asignado a sublotes es la diferencia).
ALTER TABLE product_lots ADD CONSTRAINT ck_product_lots_committed_range
    CHECK (committed_quantity >= 0 AND available_quantity + committed_quantity <= quantity);

-- ---------------------------------------------------------------- Marketplace de productos
CREATE TABLE product_listings (
    id                    UUID                     PRIMARY KEY,
    listing_type          VARCHAR(20)              NOT NULL,   -- OFFER | PURCHASE_REQUEST
    participant_id        UUID                     NOT NULL,
    acting_capability     VARCHAR(20)              NOT NULL,
    product_type          VARCHAR(50)              NOT NULL,
    variety               VARCHAR(50),
    quantity              NUMERIC(14, 3)           NOT NULL,
    committed_quantity    NUMERIC(14, 3)           NOT NULL,
    unit                  VARCHAR(10)              NOT NULL,
    quality               VARCHAR(100),
    location_description  VARCHAR(255)             NOT NULL,
    latitude              DOUBLE PRECISION,
    longitude             DOUBLE PRECISION,
    available_from        DATE,
    required_by           DATE,
    price_mode            VARCHAR(20),
    unit_price            NUMERIC(14, 4),
    currency              VARCHAR(3),
    terms                 VARCHAR(1000),
    status                VARCHAR(20)              NOT NULL,
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    closed_at             TIMESTAMP WITH TIME ZONE,
    CONSTRAINT fk_product_listings_participant FOREIGN KEY (participant_id) REFERENCES participants (id),
    CONSTRAINT ck_product_listings_quantities
        CHECK (quantity > 0 AND committed_quantity >= 0 AND committed_quantity <= quantity)
);
CREATE INDEX ix_product_listings_search ON product_listings (listing_type, status, product_type);

CREATE TABLE product_listing_lots (
    id                  UUID           PRIMARY KEY,
    listing_id          UUID           NOT NULL,
    item_order          INTEGER        NOT NULL,
    lot_id              UUID           NOT NULL,
    quantity            NUMERIC(14, 3) NOT NULL,
    committed_quantity  NUMERIC(14, 3) NOT NULL,
    CONSTRAINT fk_product_listing_lots_listing FOREIGN KEY (listing_id) REFERENCES product_listings (id),
    CONSTRAINT fk_product_listing_lots_lot FOREIGN KEY (lot_id) REFERENCES product_lots (id),
    CONSTRAINT uk_product_listing_lots UNIQUE (listing_id, lot_id),
    CONSTRAINT ck_product_listing_lots_quantities
        CHECK (quantity > 0 AND committed_quantity >= 0 AND committed_quantity <= quantity)
);
CREATE INDEX ix_product_listing_lots_lot ON product_listing_lots (lot_id);

-- ---------------------------------------------------------------- Marketplace de transporte
CREATE TABLE transport_listings (
    id                               UUID                     PRIMARY KEY,
    listing_type                     VARCHAR(20)              NOT NULL,   -- TRANSPORT_OFFER | TRANSPORT_REQUEST
    participant_id                   UUID                     NOT NULL,
    acting_capability                VARCHAR(20)              NOT NULL,
    vehicle_type                     VARCHAR(50),
    cargo_description                VARCHAR(200),
    product_type                     VARCHAR(50),
    quantity                         NUMERIC(14, 3)           NOT NULL,   -- capacidad (oferta) o carga (solicitud)
    unit                             VARCHAR(10)              NOT NULL,
    origin_description               VARCHAR(255)             NOT NULL,   -- zona de operacion o recojo
    origin_latitude                  DOUBLE PRECISION,
    origin_longitude                 DOUBLE PRECISION,
    destination_description          VARCHAR(255),
    destination_latitude             DOUBLE PRECISION,
    destination_longitude            DOUBLE PRECISION,
    routes_description               VARCHAR(500),
    available_from                   DATE,
    available_until                  DATE,
    required_date                    DATE,
    refrigeration                    BOOLEAN                  NOT NULL,
    price_mode                       VARCHAR(20),
    unit_price                       NUMERIC(14, 4),
    pricing_basis                    VARCHAR(20),
    currency                         VARCHAR(3),
    terms                            VARCHAR(1000),
    related_commercial_agreement_id  UUID,
    status                           VARCHAR(20)              NOT NULL,
    created_at                       TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at                       TIMESTAMP WITH TIME ZONE NOT NULL,
    closed_at                        TIMESTAMP WITH TIME ZONE,
    CONSTRAINT fk_transport_listings_participant FOREIGN KEY (participant_id) REFERENCES participants (id),
    CONSTRAINT ck_transport_listings_quantity CHECK (quantity > 0)
);
CREATE INDEX ix_transport_listings_search ON transport_listings (listing_type, status);

-- ---------------------------------------------------------------- Negociaciones (productos y transporte)
CREATE TABLE negotiations (
    id                             UUID                     PRIMARY KEY,
    market                         VARCHAR(20)              NOT NULL,   -- PRODUCT | TRANSPORT
    product_listing_id             UUID,
    transport_listing_id           UUID,
    requester_participant_id       UUID                     NOT NULL,
    requester_capability           VARCHAR(20)              NOT NULL,
    recipient_participant_id       UUID                     NOT NULL,
    recipient_capability           VARCHAR(20)              NOT NULL,
    status                         VARCHAR(20)              NOT NULL,
    cargo_description              VARCHAR(200),
    pickup_location_description    VARCHAR(255),
    delivery_location_description  VARCHAR(255),
    service_date                   DATE,
    accepted_proposal_id           UUID,
    close_reason                   VARCHAR(500),
    created_at                     TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at                     TIMESTAMP WITH TIME ZONE NOT NULL,
    closed_at                      TIMESTAMP WITH TIME ZONE,
    version                        BIGINT                   NOT NULL,
    CONSTRAINT fk_negotiations_product_listing FOREIGN KEY (product_listing_id) REFERENCES product_listings (id),
    CONSTRAINT fk_negotiations_transport_listing FOREIGN KEY (transport_listing_id) REFERENCES transport_listings (id),
    CONSTRAINT fk_negotiations_requester FOREIGN KEY (requester_participant_id) REFERENCES participants (id),
    CONSTRAINT fk_negotiations_recipient FOREIGN KEY (recipient_participant_id) REFERENCES participants (id),
    CONSTRAINT ck_negotiations_subject CHECK (
        (market = 'PRODUCT' AND product_listing_id IS NOT NULL AND transport_listing_id IS NULL) OR
        (market = 'TRANSPORT' AND transport_listing_id IS NOT NULL AND product_listing_id IS NULL))
);
CREATE INDEX ix_negotiations_product_listing ON negotiations (product_listing_id);
CREATE INDEX ix_negotiations_transport_listing ON negotiations (transport_listing_id);

-- Propuestas: historial inmutable (cotizacion inicial + contraofertas). Nunca se actualizan.
CREATE TABLE negotiation_proposals (
    id                          UUID                     PRIMARY KEY,
    negotiation_id              UUID                     NOT NULL,
    sequence_number             INTEGER                  NOT NULL,
    proposed_by_participant_id  UUID                     NOT NULL,
    quantity                    NUMERIC(14, 3)           NOT NULL,
    unit                        VARCHAR(10)              NOT NULL,
    unit_price                  NUMERIC(14, 4)           NOT NULL,
    pricing_basis               VARCHAR(20)              NOT NULL,
    currency                    VARCHAR(3)               NOT NULL,
    total_amount                NUMERIC(18, 2)           NOT NULL,
    message                     VARCHAR(1000),
    expires_at                  TIMESTAMP WITH TIME ZONE,
    created_at                  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_negotiation_proposals_negotiation FOREIGN KEY (negotiation_id) REFERENCES negotiations (id),
    CONSTRAINT fk_negotiation_proposals_participant FOREIGN KEY (proposed_by_participant_id) REFERENCES participants (id),
    CONSTRAINT uk_negotiation_proposals_sequence UNIQUE (negotiation_id, sequence_number),
    CONSTRAINT ck_negotiation_proposals_values CHECK (quantity > 0 AND unit_price > 0)
);

ALTER TABLE negotiations ADD CONSTRAINT fk_negotiations_accepted_proposal
    FOREIGN KEY (accepted_proposal_id) REFERENCES negotiation_proposals (id);

-- ---------------------------------------------------------------- Acuerdos comerciales (compraventa)
CREATE TABLE commercial_agreements (
    id                     UUID                     PRIMARY KEY,
    negotiation_id         UUID                     NOT NULL,
    listing_id             UUID                     NOT NULL,
    listing_type           VARCHAR(20)              NOT NULL,
    seller_participant_id  UUID                     NOT NULL,
    seller_capability      VARCHAR(20)              NOT NULL,
    buyer_participant_id   UUID                     NOT NULL,
    buyer_capability       VARCHAR(20)              NOT NULL,
    product_type           VARCHAR(50)              NOT NULL,
    variety                VARCHAR(50),
    quantity               NUMERIC(14, 3)           NOT NULL,
    unit                   VARCHAR(10)              NOT NULL,
    unit_price             NUMERIC(14, 4)           NOT NULL,
    currency               VARCHAR(3)               NOT NULL,
    total_amount           NUMERIC(18, 2)           NOT NULL,
    terms                  VARCHAR(1000),
    status                 VARCHAR(20)              NOT NULL,
    accepted_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    cancelled_at           TIMESTAMP WITH TIME ZONE,
    cancel_reason          VARCHAR(500),
    CONSTRAINT uk_commercial_agreements_negotiation UNIQUE (negotiation_id),
    CONSTRAINT fk_commercial_agreements_negotiation FOREIGN KEY (negotiation_id) REFERENCES negotiations (id),
    CONSTRAINT fk_commercial_agreements_listing FOREIGN KEY (listing_id) REFERENCES product_listings (id),
    CONSTRAINT fk_commercial_agreements_seller FOREIGN KEY (seller_participant_id) REFERENCES participants (id),
    CONSTRAINT fk_commercial_agreements_buyer FOREIGN KEY (buyer_participant_id) REFERENCES participants (id)
);

-- Cantidad comprometida por lote en cada acuerdo: conserva la trazabilidad individual de cada lote.
CREATE TABLE commercial_agreement_lots (
    id               UUID           PRIMARY KEY,
    agreement_id     UUID           NOT NULL,
    listing_item_id  UUID           NOT NULL,
    lot_id           UUID           NOT NULL,
    lot_code         VARCHAR(40)    NOT NULL,
    root_lot_id      UUID           NOT NULL,
    quantity         NUMERIC(14, 3) NOT NULL,
    unit             VARCHAR(10)    NOT NULL,
    CONSTRAINT fk_commercial_agreement_lots_agreement FOREIGN KEY (agreement_id) REFERENCES commercial_agreements (id),
    CONSTRAINT fk_commercial_agreement_lots_item FOREIGN KEY (listing_item_id) REFERENCES product_listing_lots (id),
    CONSTRAINT fk_commercial_agreement_lots_lot FOREIGN KEY (lot_id) REFERENCES product_lots (id),
    CONSTRAINT fk_commercial_agreement_lots_root FOREIGN KEY (root_lot_id) REFERENCES product_lots (id),
    CONSTRAINT ck_commercial_agreement_lots_quantity CHECK (quantity > 0)
);
CREATE INDEX ix_commercial_agreement_lots_lot ON commercial_agreement_lots (lot_id);
CREATE INDEX ix_commercial_agreement_lots_root ON commercial_agreement_lots (root_lot_id);

ALTER TABLE transport_listings ADD CONSTRAINT fk_transport_listings_commercial_agreement
    FOREIGN KEY (related_commercial_agreement_id) REFERENCES commercial_agreements (id);

-- ---------------------------------------------------------------- Acuerdos logisticos (servicio de transporte)
CREATE TABLE logistics_agreements (
    id                               UUID                     PRIMARY KEY,
    negotiation_id                   UUID                     NOT NULL,
    transport_listing_id             UUID                     NOT NULL,
    listing_type                     VARCHAR(20)              NOT NULL,
    carrier_participant_id           UUID                     NOT NULL,
    shipper_participant_id           UUID                     NOT NULL,
    shipper_capability               VARCHAR(20)              NOT NULL,
    cargo_description                VARCHAR(200)             NOT NULL,
    quantity                         NUMERIC(14, 3)           NOT NULL,
    unit                             VARCHAR(10)              NOT NULL,
    pickup_location_description      VARCHAR(255)             NOT NULL,
    delivery_location_description    VARCHAR(255)             NOT NULL,
    service_date                     DATE                     NOT NULL,
    refrigeration_required           BOOLEAN                  NOT NULL,
    unit_price                       NUMERIC(14, 4)           NOT NULL,
    pricing_basis                    VARCHAR(20)              NOT NULL,
    currency                         VARCHAR(3)               NOT NULL,
    total_amount                     NUMERIC(18, 2)           NOT NULL,
    terms                            VARCHAR(1000),
    related_commercial_agreement_id  UUID,
    status                           VARCHAR(20)              NOT NULL,
    accepted_at                      TIMESTAMP WITH TIME ZONE NOT NULL,
    cancelled_at                     TIMESTAMP WITH TIME ZONE,
    cancel_reason                    VARCHAR(500),
    CONSTRAINT uk_logistics_agreements_negotiation UNIQUE (negotiation_id),
    CONSTRAINT fk_logistics_agreements_negotiation FOREIGN KEY (negotiation_id) REFERENCES negotiations (id),
    CONSTRAINT fk_logistics_agreements_listing FOREIGN KEY (transport_listing_id) REFERENCES transport_listings (id),
    CONSTRAINT fk_logistics_agreements_carrier FOREIGN KEY (carrier_participant_id) REFERENCES participants (id),
    CONSTRAINT fk_logistics_agreements_shipper FOREIGN KEY (shipper_participant_id) REFERENCES participants (id),
    CONSTRAINT fk_logistics_agreements_commercial FOREIGN KEY (related_commercial_agreement_id) REFERENCES commercial_agreements (id)
);
