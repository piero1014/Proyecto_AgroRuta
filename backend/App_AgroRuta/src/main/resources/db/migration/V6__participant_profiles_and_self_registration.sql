-- Sprint 6 (ADR-044): auto-registro desde la app y perfil privado del participante. No modifica datos existentes.

-- El correo es el usuario de las cuentas auto-registradas: se amplia el largo permitido.
ALTER TABLE user_accounts ALTER COLUMN username SET DATA TYPE VARCHAR(120);

-- Datos de contacto y del rol. PRIVADOS: solo los lee el propio participante (GET /profile) y nunca se
-- exponen en /participants ni en la ficha publica. Un participante creado por el administrador no tiene fila.
CREATE TABLE participant_profiles (
    participant_id         UUID                     PRIMARY KEY,
    registration_role      VARCHAR(20)              NOT NULL,   -- PRODUCER | CARRIER | COLLECTOR
    document_type          VARCHAR(10)              NOT NULL,   -- DNI | RUC | CE
    document_number        VARCHAR(20)              NOT NULL,
    phone                  VARCHAR(20)              NOT NULL,
    email                  VARCHAR(120)             NOT NULL,   -- en minusculas
    location_description   VARCHAR(255)             NOT NULL,
    latitude               DOUBLE PRECISION,
    longitude              DOUBLE PRECISION,
    operation_zone         VARCHAR(255),                         -- zona de produccion / de operacion
    business_type          VARCHAR(100),                         -- tipo de productor / tipo de negocio
    main_products          VARCHAR(500),                         -- lista separada por ';'
    vehicle_type           VARCHAR(50),
    vehicle_capacity       NUMERIC(14, 3),
    vehicle_capacity_unit  VARCHAR(10),
    vehicle_details        VARCHAR(255),
    commercial_info        VARCHAR(500),
    created_at             TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at             TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_participant_profiles_participant FOREIGN KEY (participant_id) REFERENCES participants (id),
    CONSTRAINT uq_participant_profiles_email UNIQUE (email),
    CONSTRAINT ck_participant_profiles_role CHECK (registration_role IN ('PRODUCER', 'CARRIER', 'COLLECTOR')),
    CONSTRAINT ck_participant_profiles_doc CHECK (document_type IN ('DNI', 'RUC', 'CE')),
    CONSTRAINT ck_participant_profiles_coords CHECK ((latitude IS NULL) = (longitude IS NULL)),
    CONSTRAINT ck_participant_profiles_capacity CHECK (vehicle_capacity IS NULL OR vehicle_capacity > 0)
);
