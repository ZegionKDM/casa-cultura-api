--liquibase formatted sql

--changeset sigec:002-grupo-docentes
--preconditions onFail:MARK_RAN onError:MARK_RAN
--precondition-sql-check expectedResult:3 SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = current_schema() AND table_name IN ('grupos', 'docentes', 'asignacion_docente')
--comment: Crea la tabla muchos-a-muchos grupo_docentes y migra los docentes ya asignados sin pérdida de datos
CREATE TABLE IF NOT EXISTS grupo_docentes (
    grupo_id BIGINT NOT NULL,
    docente_id BIGINT NOT NULL,
    PRIMARY KEY (grupo_id, docente_id),
    CONSTRAINT fk_grupo_docentes_grupo FOREIGN KEY (grupo_id) REFERENCES grupos (id) ON DELETE CASCADE,
    CONSTRAINT fk_grupo_docentes_docente FOREIGN KEY (docente_id) REFERENCES docentes (id) ON DELETE CASCADE
);

INSERT INTO grupo_docentes (grupo_id, docente_id)
SELECT DISTINCT ad.grupo_id, ad.docente_id
FROM asignacion_docente ad
WHERE (ad.fecha_fin IS NULL OR ad.fecha_fin >= CURRENT_DATE)
  AND NOT EXISTS (
      SELECT 1
      FROM grupo_docentes gd
      WHERE gd.grupo_id = ad.grupo_id
        AND gd.docente_id = ad.docente_id
  );
