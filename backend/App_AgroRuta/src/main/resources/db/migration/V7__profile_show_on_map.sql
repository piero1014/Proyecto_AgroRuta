-- Sprint 7 (ADR-047): consentimiento explicito para aparecer en el mapa del mercado.
-- Por defecto FALSE: la ubicacion del perfil es privada hasta que el participante decida mostrarla.
ALTER TABLE participant_profiles ADD COLUMN show_on_map BOOLEAN DEFAULT FALSE NOT NULL;
