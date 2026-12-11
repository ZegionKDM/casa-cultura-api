--liquibase formatted sql

--changeset sigec:003-persona-curp
--comment: Agrega columna CURP a personas para validación de duplicados en alta e importación masiva de alumnos
ALTER TABLE IF EXISTS personas
    ADD COLUMN IF NOT EXISTS curp VARCHAR(18);
