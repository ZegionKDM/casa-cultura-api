package CasaCulturaAPI.feature.notificaciones.service;

import CasaCulturaAPI.feature.notificaciones.dto.NotificacionDto;

import java.util.List;

public interface NotificacionService {
    List<NotificacionDto> obtenerNotificacionesActivas();
    List<NotificacionDto> obtenerNotificacionesActivas(boolean soloSupervisor);
    void liberarNotificacion(String clave, Long usuarioId);
    void liberarNotificacion(String clave, Long usuarioId, boolean soloSupervisor);
    void liberarTodas(Long usuarioId);
    void liberarTodas(Long usuarioId, boolean soloSupervisor);
}
