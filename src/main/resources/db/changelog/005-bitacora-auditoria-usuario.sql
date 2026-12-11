--liquibase formatted sql

--changeset sigec:005-bitacora-auditoria-usuario
--comment: Agrega columnas de auditoría de usuario (creado_por, modificado_por) a entidades base y crea la tabla bitacora_actividad

ALTER TABLE IF EXISTS alumnos ADD COLUMN IF NOT EXISTS creado_por VARCHAR(100);
ALTER TABLE IF EXISTS alumnos ADD COLUMN IF NOT EXISTS modificado_por VARCHAR(100);

ALTER TABLE IF EXISTS asignacion_docente ADD COLUMN IF NOT EXISTS creado_por VARCHAR(100);
ALTER TABLE IF EXISTS asignacion_docente ADD COLUMN IF NOT EXISTS modificado_por VARCHAR(100);

ALTER TABLE IF EXISTS asistencias ADD COLUMN IF NOT EXISTS creado_por VARCHAR(100);
ALTER TABLE IF EXISTS asistencias ADD COLUMN IF NOT EXISTS modificado_por VARCHAR(100);

ALTER TABLE IF EXISTS categorias_edad ADD COLUMN IF NOT EXISTS creado_por VARCHAR(100);
ALTER TABLE IF EXISTS categorias_edad ADD COLUMN IF NOT EXISTS modificado_por VARCHAR(100);

ALTER TABLE IF EXISTS configuracion_institucion ADD COLUMN IF NOT EXISTS creado_por VARCHAR(100);
ALTER TABLE IF EXISTS configuracion_institucion ADD COLUMN IF NOT EXISTS modificado_por VARCHAR(100);

ALTER TABLE IF EXISTS cursos ADD COLUMN IF NOT EXISTS creado_por VARCHAR(100);
ALTER TABLE IF EXISTS cursos ADD COLUMN IF NOT EXISTS modificado_por VARCHAR(100);

ALTER TABLE IF EXISTS docentes ADD COLUMN IF NOT EXISTS creado_por VARCHAR(100);
ALTER TABLE IF EXISTS docentes ADD COLUMN IF NOT EXISTS modificado_por VARCHAR(100);

ALTER TABLE IF EXISTS email_template_config ADD COLUMN IF NOT EXISTS creado_por VARCHAR(100);
ALTER TABLE IF EXISTS email_template_config ADD COLUMN IF NOT EXISTS modificado_por VARCHAR(100);

ALTER TABLE IF EXISTS grupos ADD COLUMN IF NOT EXISTS creado_por VARCHAR(100);
ALTER TABLE IF EXISTS grupos ADD COLUMN IF NOT EXISTS modificado_por VARCHAR(100);

ALTER TABLE IF EXISTS horarios ADD COLUMN IF NOT EXISTS creado_por VARCHAR(100);
ALTER TABLE IF EXISTS horarios ADD COLUMN IF NOT EXISTS modificado_por VARCHAR(100);

ALTER TABLE IF EXISTS inscripciones ADD COLUMN IF NOT EXISTS creado_por VARCHAR(100);
ALTER TABLE IF EXISTS inscripciones ADD COLUMN IF NOT EXISTS modificado_por VARCHAR(100);

ALTER TABLE IF EXISTS notificaciones_liberadas ADD COLUMN IF NOT EXISTS creado_por VARCHAR(100);
ALTER TABLE IF EXISTS notificaciones_liberadas ADD COLUMN IF NOT EXISTS modificado_por VARCHAR(100);

ALTER TABLE IF EXISTS ofertas_curso ADD COLUMN IF NOT EXISTS creado_por VARCHAR(100);
ALTER TABLE IF EXISTS ofertas_curso ADD COLUMN IF NOT EXISTS modificado_por VARCHAR(100);

ALTER TABLE IF EXISTS pagos ADD COLUMN IF NOT EXISTS creado_por VARCHAR(100);
ALTER TABLE IF EXISTS pagos ADD COLUMN IF NOT EXISTS modificado_por VARCHAR(100);

ALTER TABLE IF EXISTS personas ADD COLUMN IF NOT EXISTS creado_por VARCHAR(100);
ALTER TABLE IF EXISTS personas ADD COLUMN IF NOT EXISTS modificado_por VARCHAR(100);

ALTER TABLE IF EXISTS roles ADD COLUMN IF NOT EXISTS creado_por VARCHAR(100);
ALTER TABLE IF EXISTS roles ADD COLUMN IF NOT EXISTS modificado_por VARCHAR(100);

ALTER TABLE IF EXISTS usuarios ADD COLUMN IF NOT EXISTS creado_por VARCHAR(100);
ALTER TABLE IF EXISTS usuarios ADD COLUMN IF NOT EXISTS modificado_por VARCHAR(100);

CREATE TABLE IF NOT EXISTS bitacora_actividad (
    id BIGSERIAL PRIMARY KEY,
    modulo VARCHAR(40) NOT NULL,
    accion VARCHAR(100) NOT NULL,
    tipo_operacion VARCHAR(30) NOT NULL,
    entidad_id BIGINT,
    titulo VARCHAR(255) NOT NULL,
    subtitulo VARCHAR(500),
    resumen VARCHAR(500),
    identificador VARCHAR(100),
    estado VARCHAR(50),
    usuario_username VARCHAR(100),
    usuario_nombre VARCHAR(200),
    usuario_rol VARCHAR(60),
    detalles_json TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    creado_por VARCHAR(100),
    modificado_por VARCHAR(100)
);

CREATE INDEX IF NOT EXISTS idx_bitacora_modulo ON bitacora_actividad (modulo);
CREATE INDEX IF NOT EXISTS idx_bitacora_created_at ON bitacora_actividad (created_at DESC);
CREATE INDEX IF NOT EXISTS idx_bitacora_usuario_username ON bitacora_actividad (usuario_username);
