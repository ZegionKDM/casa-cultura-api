--liquibase formatted sql

--changeset sigec:001-must-change-password
--comment: Asegura la columna debe_cambiar_password con valor por defecto TRUE para nuevos usuarios
ALTER TABLE IF EXISTS usuarios
    ADD COLUMN IF NOT EXISTS debe_cambiar_password BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE IF EXISTS usuarios
    ALTER COLUMN debe_cambiar_password SET DEFAULT TRUE;
