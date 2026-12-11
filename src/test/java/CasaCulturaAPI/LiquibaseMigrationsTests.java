package CasaCulturaAPI;

import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

class LiquibaseMigrationsTests {

    private static final String CHANGELOG = "db/changelog/db.changelog-master.yaml";

    @Test
    void migracionesSeAplicanEnOrdenSobreEsquemaExistenteSinPerderDatos() throws Exception {
        String url = "jdbc:h2:mem:lb_existing_" + System.nanoTime() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1";
        try (Connection conn = DriverManager.getConnection(url, "sa", "");
             Statement st = conn.createStatement()) {

            // Simular BD previa (local / producción) SIN las nuevas columnas ni tablas
            st.execute("CREATE TABLE personas (id BIGSERIAL PRIMARY KEY, nombre VARCHAR(80))");
            st.execute("CREATE TABLE roles (id BIGSERIAL PRIMARY KEY, nombre VARCHAR(50))");
            st.execute("CREATE TABLE usuarios (id BIGSERIAL PRIMARY KEY, nombre_usuario VARCHAR(80))");
            st.execute("CREATE TABLE cursos (id BIGSERIAL PRIMARY KEY, nombre VARCHAR(120))");
            st.execute("CREATE TABLE categorias_edad (id BIGSERIAL PRIMARY KEY, nombre VARCHAR(80))");
            st.execute("CREATE TABLE ofertas_curso (id BIGSERIAL PRIMARY KEY, curso_id BIGINT, tipo VARCHAR(80))");
            st.execute("CREATE TABLE grupos (id BIGSERIAL PRIMARY KEY, oferta_id BIGINT, nombre_grupo VARCHAR(120))");
            st.execute("CREATE TABLE docentes (id BIGSERIAL PRIMARY KEY, persona_id BIGINT)");
            st.execute("CREATE TABLE asignacion_docente (id BIGSERIAL PRIMARY KEY, grupo_id BIGINT, docente_id BIGINT, fecha_inicio DATE, fecha_fin DATE)");
            st.execute("CREATE TABLE alumnos (id BIGSERIAL PRIMARY KEY, persona_id BIGINT, matricula VARCHAR(30))");
            st.execute("CREATE TABLE inscripciones (id BIGSERIAL PRIMARY KEY, alumno_id BIGINT, grupo_id BIGINT)");
            st.execute("CREATE TABLE pagos (id BIGSERIAL PRIMARY KEY, inscripcion_id BIGINT)");
            st.execute("CREATE TABLE asistencias (id BIGSERIAL PRIMARY KEY)");
            st.execute("CREATE TABLE horarios (id BIGSERIAL PRIMARY KEY)");
            st.execute("CREATE TABLE configuracion_institucion (id BIGSERIAL PRIMARY KEY)");
            st.execute("CREATE TABLE email_template_config (id BIGSERIAL PRIMARY KEY)");
            st.execute("CREATE TABLE notificaciones_liberadas (id BIGSERIAL PRIMARY KEY)");

            // Datos existentes previos a la migración
            st.execute("INSERT INTO personas (id, nombre) VALUES (1, 'Docente Uno')");
            st.execute("INSERT INTO docentes (id, persona_id) VALUES (10, 1)");
            st.execute("INSERT INTO cursos (id, nombre) VALUES (1, 'Guitarra')");
            st.execute("INSERT INTO ofertas_curso (id, curso_id, tipo) VALUES (100, 1, 'SEMESTRAL')");
            st.execute("INSERT INTO grupos (id, oferta_id, nombre_grupo) VALUES (200, 100, 'Grupo A')");
            st.execute("INSERT INTO asignacion_docente (id, grupo_id, docente_id, fecha_inicio, fecha_fin) VALUES (1, 200, 10, DATE '2026-01-01', NULL)");

            runLiquibase(conn);
        }

        try (Connection verifyConn = DriverManager.getConnection(url, "sa", "");
             Statement st = verifyConn.createStatement()) {
            // Verificar 004-oferta-costos: columnas con valores por defecto en filas existentes
            try (ResultSet rs = st.executeQuery("SELECT cobra_inscripcion, costo_inscripcion, costo_mensualidad, creado_por, modificado_por FROM ofertas_curso WHERE id = 100")) {
                assertTrue(rs.next());
                assertTrue(rs.getBoolean("cobra_inscripcion"));
                assertEquals(0, rs.getBigDecimal("costo_inscripcion").compareTo(new java.math.BigDecimal("300.00")));
                assertEquals(0, rs.getBigDecimal("costo_mensualidad").compareTo(new java.math.BigDecimal("200.00")));
                assertNull(rs.getString("creado_por"));
                assertNull(rs.getString("modificado_por"));
            }

            // Verificar 002-grupo-docentes: migración de asignaciones previas sin duplicados
            try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM grupo_docentes WHERE grupo_id = 200 AND docente_id = 10")) {
                assertTrue(rs.next());
                assertEquals(1, rs.getInt(1));
            }

            // Verificar 003-persona-curp y 005-bitacora-auditoria-usuario
            try (ResultSet rs = st.executeQuery("SELECT curp, creado_por FROM personas WHERE id = 1")) {
                assertTrue(rs.next());
                assertNull(rs.getString("curp"));
            }
            try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM bitacora_actividad")) {
                assertTrue(rs.next());
                assertEquals(0, rs.getInt(1));
            }
            st.execute("SHUTDOWN");
        }
    }

    @Test
    void migracionesNoFallanEnBaseDeDatosVacia() throws Exception {
        String url = "jdbc:h2:mem:lb_empty_" + System.nanoTime() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH";
        try (Connection conn = DriverManager.getConnection(url, "sa", "")) {
            assertDoesNotThrow(() -> runLiquibase(conn));
        }
    }

    private void runLiquibase(Connection conn) throws Exception {
        Database database = DatabaseFactory.getInstance()
                .findCorrectDatabaseImplementation(new JdbcConnection(conn));
        try (Liquibase liquibase = new Liquibase(CHANGELOG, new ClassLoaderResourceAccessor(), database)) {
            liquibase.update("");
        }
    }
}
