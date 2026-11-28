-- Sprint 2: historial de trazabilidad (eventos y movimientos) y genealogia de lotes (division en sublotes).
-- Compatible con PostgreSQL (y H2 en modo PostgreSQL para pruebas).

-- Cantidad disponible (no asignada a sublotes) y lote original (raiz de la genealogia).
ALTER TABLE product_lots ADD COLUMN available_quantity NUMERIC(14, 3);
ALTER TABLE product_lots ADD COLUMN root_lot_id UUID;

-- Lotes existentes del Sprint 1: son lotes originales con toda su cantidad disponible.
UPDATE product_lots SET available_quantity = quantity, root_lot_id = id;

ALTER TABLE product_lots ALTER COLUMN available_quantity SET NOT NULL;
ALTER TABLE product_lots ALTER COLUMN root_lot_id SET NOT NULL;

-- Nunca se puede asignar mas cantidad de la que tiene el lote (ultima barrera ante doble division).
ALTER TABLE product_lots ADD CONSTRAINT ck_product_lots_available_range
    CHECK (available_quantity >= 0 AND available_quantity <= quantity);
ALTER TABLE product_lots ADD CONSTRAINT fk_product_lots_root
    FOREIGN KEY (root_lot_id) REFERENCES product_lots (id);

CREATE INDEX ix_product_lots_root_lot_id ON product_lots (root_lot_id);
CREATE INDEX ix_product_lots_parent_lot_id ON product_lots (parent_lot_id);

-- Eventos de trazabilidad. Son de solo insercion: las correcciones se registran como eventos nuevos.
-- event_type es VARCHAR sin CHECK para que agregar tipos solo requiera cambiar el enum Java y el contrato.
CREATE TABLE lot_events (
    id                          UUID                     PRIMARY KEY,
    lot_id                      UUID                     NOT NULL,
    event_type                  VARCHAR(40)              NOT NULL,
    source                      VARCHAR(20)              NOT NULL,
    occurred_at                 TIMESTAMP WITH TIME ZONE NOT NULL,
    recorded_at                 TIMESTAMP WITH TIME ZONE NOT NULL,
    description                 VARCHAR(500)             NOT NULL,
    location_description        VARCHAR(255),
    latitude                    DOUBLE PRECISION,
    longitude                   DOUBLE PRECISION,
    from_location_description   VARCHAR(255),
    from_latitude               DOUBLE PRECISION,
    from_longitude              DOUBLE PRECISION,
    to_location_description     VARCHAR(255),
    to_latitude                 DOUBLE PRECISION,
    to_longitude                DOUBLE PRECISION,
    quantity                    NUMERIC(14, 3),
    unit                        VARCHAR(10),
    actor_name                  VARCHAR(150),
    public_visible              BOOLEAN                  NOT NULL,
    related_lot_id              UUID,
    related_event_id            UUID,
    related_operation_id        UUID,
    CONSTRAINT fk_lot_events_lot FOREIGN KEY (lot_id) REFERENCES product_lots (id),
    CONSTRAINT fk_lot_events_related_lot FOREIGN KEY (related_lot_id) REFERENCES product_lots (id),
    CONSTRAINT fk_lot_events_related_event FOREIGN KEY (related_event_id) REFERENCES lot_events (id),
    CONSTRAINT ck_lot_events_quantity_positive CHECK (quantity IS NULL OR quantity > 0)
);

CREATE INDEX ix_lot_events_lot_timeline ON lot_events (lot_id, occurred_at, recorded_at);
