-- ============================================================================
-- SIGEC - Casa de la Cultura de Tlaxiaco
-- Script de limpieza de datos de prueba para despliegue a producción
-- Trunca registros operativos y usuarios de prueba SIN borrar la estructura
-- de las tablas ni los catálogos institucionales base.
--
-- Uso recomendado (PostgreSQL local):
--   psql -U postgres -d CasaCultura -f scripts/clean_test_data.sql
--
-- Después de ejecutar este script, al iniciar el backend con:
--   INITIAL_ADMIN_USER=admin_prod
--   INITIAL_ADMIN_PASSWORD=TuPasswordSegura2026!
-- InitialAdminInitializer creará automáticamente los 4 roles base
-- (SUPER_ADMIN, SUPERVISOR, DOCENTE, ALUMNO) y el único Super Administrador
-- inicial con cambio obligatorio de contraseña en el primer inicio de sesión.
-- ============================================================================

BEGIN;

TRUNCATE TABLE
    asistencias,
    pagos,
    inscripciones,
    asignacion_docente,
    horarios,
    grupos,
    ofertas_curso,
    cursos,
    categorias_edad,
    alumnos,
    docentes,
    notificaciones_liberadas,
    usuarios,
    personas
RESTART IDENTITY CASCADE;

-- Opcional: si también deseas reiniciar los roles (InitialAdminInitializer los recreará al arrancar):
-- TRUNCATE TABLE roles RESTART IDENTITY CASCADE;

COMMIT;
