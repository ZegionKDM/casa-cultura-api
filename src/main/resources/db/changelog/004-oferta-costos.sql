--liquibase formatted sql

--changeset sigec:004-oferta-costos
--comment: Agrega configuración de cobro de inscripción y montos de inscripción y mensualidad a ofertas_curso
ALTER TABLE IF EXISTS ofertas_curso
    ADD COLUMN IF NOT EXISTS cobra_inscripcion BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE IF EXISTS ofertas_curso
    ADD COLUMN IF NOT EXISTS costo_inscripcion DECIMAL(10, 2) NOT NULL DEFAULT 300.00;

ALTER TABLE IF EXISTS ofertas_curso
    ADD COLUMN IF NOT EXISTS costo_mensualidad DECIMAL(10, 2) NOT NULL DEFAULT 200.00;
