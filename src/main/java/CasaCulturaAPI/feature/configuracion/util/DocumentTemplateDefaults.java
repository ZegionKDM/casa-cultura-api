package CasaCulturaAPI.feature.configuracion.util;

/**
 * Fuente única de verdad con la configuración oficial de fábrica para las
 * plantillas de documentos (Credencial y Diploma) y los datos base de la institución.
 */
public final class DocumentTemplateDefaults {

    private DocumentTemplateDefaults() {
        // Clase utilitaria inmutable
    }

    public static final String TIPO_CREDENCIAL = "credencial";
    public static final String TIPO_DIPLOMA = "diploma";

    /**
     * En el diseño oficial de fábrica no existe imagen de fondo personalizada
     * (null indica al frontend que debe renderizar el diseño institucional oficial).
     */
    public static final String DEFAULT_CREDENCIAL_PLANTILLA_URL = null;
    public static final String DEFAULT_DIPLOMA_PLANTILLA_URL = null;

    public static final long MAX_CREDENCIAL_BYTES = 5L * 1024 * 1024;  // 5 MB
    public static final long MAX_DIPLOMA_BYTES = 10L * 1024 * 1024;    // 10 MB

    public static final String DEFAULT_NOMBRE_INSTITUCION =
            "Casa de la Cultura del H. Ayuntamiento de la Heroica Ciudad de Tlaxiaco";
    public static final String DEFAULT_NOMBRE_CORTO = "Casa de la Cultura de Tlaxiaco";
    public static final String DEFAULT_DIRECCION =
            "Fray Lucero #1, Barrio San Diego, Heroica Ciudad de Tlaxiaco, Oax.";
    public static final String DEFAULT_TELEFONO = "953 552 0214";
    public static final String DEFAULT_CORREO = "casacultura@tlaxiaco.gob.mx";
    public static final String DEFAULT_DIRECTOR = "Dirección de Cultura y Recreación";
    public static final String DEFAULT_HORARIO =
            "Lunes a Viernes de 8:00 AM a 6:00 PM, Sábados de 9:00 AM a 2:00 PM";
}
