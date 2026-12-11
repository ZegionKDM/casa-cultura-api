package CasaCulturaAPI.feature.auth.service;

import CasaCulturaAPI.feature.auth.dto.request.RolRequest;
import CasaCulturaAPI.feature.auth.dto.response.RolResponse;
import CasaCulturaAPI.shared.entity.Rol;
import CasaCulturaAPI.exception.ResourceNotFoundException;
import CasaCulturaAPI.feature.auth.repository.RolRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class RolServiceImpl implements RolService {

    private final RolRepository repository;
    private final RolMapper mapper;

    @Override
    public RolResponse crear(RolRequest request) {
        throw new IllegalArgumentException("Los roles del sistema son persistentes y no se pueden crear.");
    }

    @Override
    public List<RolResponse> obtenerTodos() {
        return repository.findAll()
                .stream()
                .map(mapper::toResponse)
                .toList();
    }

    @Override
    public RolResponse obtenerPorId(Long id) {
        Rol rol = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Rol no encontrado."));
        return mapper.toResponse(rol);
    }

    @Override
    public RolResponse actualizar(Long id, RolRequest request) {
        throw new IllegalArgumentException("Los roles del sistema son persistentes y no se pueden modificar.");
    }

    @Override
    public void eliminar(Long id) {
        throw new IllegalArgumentException("Los roles del sistema son persistentes y no se pueden eliminar.");
    }

}
