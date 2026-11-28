-- Sprint 4: ejecucion del transporte, seguimiento GPS, observaciones ambientales y entrega.
-- Compatible con PostgreSQL (y H2 en modo PostgreSQL para pruebas). No modifica datos ni eventos existentes.

-- ---------------------------------------------------------------- Operacion de transporte (ejecucion)
CREATE TABLE transport_operations (
    id                               UUID                     PRIMARY KEY,
    logistics_agreement_id           UUID                     NOT NULL,
    carrier_participant_id           UUID                     NOT NULL,
    shipper_participant_id           UUID                     NOT NULL,
    related_commercial_agreement_id  UUID,
    status                           VARCHAR(20)              NOT NULL,
    cargo_description                VARCHAR(200)             NOT NULL,
    quantity                         NUMERIC(14, 3)           NOT NULL,
    unit                             VARCHAR(10)              NOT NULL,
    origin_description               VARCHAR(255)             NOT NULL,
    destination_description          VARCHAR(255)             NOT NULL,
    planned_pickup_at                TIMESTAMP WITH TIME ZONE,
    planned_delivery_at              TIMESTAMP WITH TIME ZONE,
    tracking_interval_minutes        INTEGER                  NOT NULL,
    vehicle_plate                    VARCHAR(10),
    vehicle_type                     VARCHAR(50),
    vehicle_description              VARCHAR(200),
    driver_name                      VARCHAR(150),
    assigned_at                      TIMESTAMP WITH TIME ZONE,
    ready_at                         TIMESTAMP WITH TIME ZONE,
    started_at                       TIMESTAMP WITH TIME ZONE,
    arrived_at                       TIMESTAMP WITH TIME ZONE,
    delivered_at                     TIMESTAMP WITH TIME ZONE,
    completed_at                     TIMESTAMP WITH TIME ZONE,
    cancelled_at                     TIMESTAMP WITH TIME ZONE,
    cancel_reason                    VARCHAR(500),
    created_at                       TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at                       TIMESTAMP WITH TIME ZONE NOT NULL,
    version                          BIGINT                   NOT NULL,
    CONSTRAINT fk_transport_operations_agreement FOREIGN KEY (logistics_agreement_id) REFERENCES logistics_agreements (id),
    CONSTRAINT fk_transport_operations_carrier FOREIGN KEY (carrier_participant_id) REFERENCES participants (id),
    CONSTRAINT fk_transport_operations_shipper FOREIGN KEY (shipper_participant_id) REFERENCES participants (id),
    CONSTRAINT fk_transport_operations_commercial FOREIGN KEY (related_commercial_agreement_id) REFERENCES commercial_agreements (id),
    CONSTRAINT ck_transport_operations_interval CHECK (tracking_interval_minutes BETWEEN 10 AND 360),
    CONSTRAINT ck_transport_operations_quantity CHECK (quantity > 0)
);
CREATE INDEX ix_transport_operations_agreement ON transport_operations (logistics_agreement_id);
CREATE INDEX ix_transport_operations_status ON transport_operations (status);

-- Lotes transportados: conserva lote, padre y lote original (genealogia) con su codigo legible.
CREATE TABLE transport_operation_lots (
    id                      UUID           PRIMARY KEY,
    transport_operation_id  UUID           NOT NULL,
    item_order              INTEGER        NOT NULL,
    lot_id                  UUID           NOT NULL,
    lot_code                VARCHAR(40)    NOT NULL,
    parent_lot_id           UUID,
    root_lot_id             UUID           NOT NULL,
    root_lot_code           VARCHAR(40)    NOT NULL,
    quantity                NUMERIC(14, 3) NOT NULL,
    unit                    VARCHAR(10)    NOT NULL,
    CONSTRAINT fk_transport_operation_lots_operation FOREIGN KEY (transport_operation_id) REFERENCES transport_operations (id),
    CONSTRAINT fk_transport_operation_lots_lot FOREIGN KEY (lot_id) REFERENCES product_lots (id),
    CONSTRAINT fk_transport_operation_lots_root FOREIGN KEY (root_lot_id) REFERENCES product_lots (id),
    CONSTRAINT ck_transport_operation_lots_quantity CHECK (quantity > 0)
);
CREATE INDEX ix_transport_operation_lots_lot ON transport_operation_lots (lot_id);
CREATE INDEX ix_transport_operation_lots_operation ON transport_operation_lots (transport_operation_id);

-- ---------------------------------------------------------------- Entrega
CREATE TABLE deliveries (
    id                       UUID                     PRIMARY KEY,
    transport_operation_id   UUID                     NOT NULL,
    receiver_participant_id  UUID                     NOT NULL,
    receiver_capability      VARCHAR(20)              NOT NULL,
    delivered_at             TIMESTAMP WITH TIME ZONE NOT NULL,
    recorded_at              TIMESTAMP WITH TIME ZONE NOT NULL,
    reception_status         VARCHAR(30)              NOT NULL,
    observations             VARCHAR(1000),
    CONSTRAINT uk_deliveries_operation UNIQUE (transport_operation_id),
    CONSTRAINT fk_deliveries_operation FOREIGN KEY (transport_operation_id) REFERENCES transport_operations (id),
    CONSTRAINT fk_deliveries_receiver FOREIGN KEY (receiver_participant_id) REFERENCES participants (id)
);

CREATE TABLE delivery_lots (
    id                     UUID           PRIMARY KEY,
    delivery_id            UUID           NOT NULL,
    operation_lot_id       UUID           NOT NULL,
    lot_id                 UUID           NOT NULL,
    lot_code               VARCHAR(40)    NOT NULL,
    root_lot_id            UUID           NOT NULL,
    transported_quantity   NUMERIC(14, 3) NOT NULL,
    delivered_quantity     NUMERIC(14, 3) NOT NULL,
    unit                   VARCHAR(10)    NOT NULL,
    CONSTRAINT fk_delivery_lots_delivery FOREIGN KEY (delivery_id) REFERENCES deliveries (id),
    CONSTRAINT fk_delivery_lots_operation_lot FOREIGN KEY (operation_lot_id) REFERENCES transport_operation_lots (id),
    CONSTRAINT fk_delivery_lots_lot FOREIGN KEY (lot_id) REFERENCES product_lots (id),
    -- Nunca se entrega mas de lo transportado
    CONSTRAINT ck_delivery_lots_quantities
        CHECK (delivered_quantity >= 0 AND delivered_quantity <= transported_quantity)
);

-- ---------------------------------------------------------------- Seguimiento GPS (no son eventos de trazabilidad)
CREATE TABLE tracking_points (
    id                      UUID                     PRIMARY KEY,
    transport_operation_id  UUID                     NOT NULL,
    client_point_id         UUID,
    captured_at             TIMESTAMP WITH TIME ZONE NOT NULL,
    received_at             TIMESTAMP WITH TIME ZONE NOT NULL,
    latitude                DOUBLE PRECISION         NOT NULL,
    longitude               DOUBLE PRECISION         NOT NULL,
    gps_accuracy_meters     DOUBLE PRECISION,
    speed                   DOUBLE PRECISION,
    source                  VARCHAR(20)              NOT NULL,
    device_reference        VARCHAR(100),
    CONSTRAINT fk_tracking_points_operation FOREIGN KEY (transport_operation_id) REFERENCES transport_operations (id),
    -- Idempotencia del reenvio offline (varios NULL permitidos)
    CONSTRAINT uk_tracking_points_client UNIQUE (transport_operation_id, client_point_id),
    CONSTRAINT ck_tracking_points_coordinates
        CHECK (latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180),
    CONSTRAINT ck_tracking_points_accuracy CHECK (gps_accuracy_meters IS NULL OR gps_accuracy_meters >= 0),
    CONSTRAINT ck_tracking_points_speed CHECK (speed IS NULL OR speed >= 0)
);
CREATE INDEX ix_tracking_points_timeline ON tracking_points (transport_operation_id, captured_at);

-- ---------------------------------------------------------------- Observaciones ambientales
CREATE TABLE environmental_observations (
    id                      UUID                     PRIMARY KEY,
    transport_operation_id  UUID                     NOT NULL,
    client_observation_id   UUID,
    variable                VARCHAR(30)              NOT NULL,
    observed_value          NUMERIC(8, 2)            NOT NULL,
    unit                    VARCHAR(10)              NOT NULL,
    scope                   VARCHAR(30)              NOT NULL,
    source_type             VARCHAR(30)              NOT NULL,
    sensor_reference        VARCHAR(100),
    provider                VARCHAR(100),
    captured_at             TIMESTAMP WITH TIME ZONE NOT NULL,
    received_at             TIMESTAMP WITH TIME ZONE NOT NULL,
    latitude                DOUBLE PRECISION,
    longitude               DOUBLE PRECISION,
    CONSTRAINT fk_environmental_observations_operation FOREIGN KEY (transport_operation_id) REFERENCES transport_operations (id),
    CONSTRAINT uk_environmental_observations_client UNIQUE (transport_operation_id, client_observation_id)
);
CREATE INDEX ix_environmental_observations_timeline ON environmental_observations (transport_operation_id, captured_at);
