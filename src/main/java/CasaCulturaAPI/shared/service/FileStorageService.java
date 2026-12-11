package CasaCulturaAPI.shared.service;

import org.springframework.web.multipart.MultipartFile;

public interface FileStorageService {
    /**
     * Guarda una foto validada en el subdirectorio especificado dentro de la carpeta de uploads.
     * 
     * @param archivo Archivo multipart recibido en la petición
     * @param subdirectorio Nombre del subdirectorio (ej. "alumnos", "docentes")
     * @return Ruta URL relativa lista para servir (/uploads/fotos/{subdirectorio}/{nombreArchivo})
     */
    String guardarFoto(MultipartFile archivo, String subdirectorio);

    /**
     * Guarda una plantilla gráfica personalizada (credencial o diploma) validando formato y tamaño.
     *
     * @param archivo Archivo multipart recibido en la petición
     * @param tipo Tipo de plantilla ("credencial" o "diploma")
     * @param maxBytes Tamaño máximo permitido en bytes
     * @return Ruta URL relativa lista para servir (/uploads/plantillas/{tipo}/{nombreArchivo})
     */
    String guardarPlantilla(MultipartFile archivo, String tipo, long maxBytes);

    /**
     * Elimina un archivo físico existente si pertenece a la carpeta de uploads de manera segura.
     *
     * @param rutaRelativa Ruta relativa guardada en BD (ej. /uploads/fotos/alumnos/abc.jpg)
     */
    void eliminarArchivo(String rutaRelativa);
}
