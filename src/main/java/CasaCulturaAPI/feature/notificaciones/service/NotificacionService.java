package CasaCulturaAPI.feature.notificaciones.service;

import CasaCulturaAPI.feature.notificaciones.dto.NotificacionDto;

import java.util.List;

public interface NotificacionService {
    List<NotificacionDto> obtenerNotificacionesActivas();
    void liberarNotificacion(String clave, Long usuarioId);
    void liberarTodas(Long usuarioId);
}
