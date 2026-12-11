package CasaCulturaAPI.feature.auth.service;

import CasaCulturaAPI.feature.auth.dto.request.LoginRequest;
import CasaCulturaAPI.feature.auth.dto.response.TokenResponse;
import CasaCulturaAPI.shared.entity.EstadoRegistro;
import CasaCulturaAPI.exception.ResourceNotFoundException;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
import CasaCulturaAPI.security.JwtService;
import CasaCulturaAPI.feature.auth.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Override
    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest request) {
        var usuario = usuarioRepository.findByNombreUsuario(request.getNombreUsuario())
                .filter(x -> x.getEstado() == EstadoRegistro.ACTIVO)
                .orElseThrow(() -> new ResourceNotFoundException("Credenciales inválidas."));
        if (!passwordEncoder.matches(request.getPassword(), usuario.getPasswordHash())) {
            throw new ResourceNotFoundException("Credenciales inválidas.");
        }
        return buildTokenResponse(usuario);
    }

    @Override
    @Transactional(readOnly = true)
    public TokenResponse refresh(String nombreUsuario) {
        var usuario = usuarioRepository.findByNombreUsuario(nombreUsuario)
                .filter(x -> x.getEstado() == EstadoRegistro.ACTIVO)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Sesión no válida o usuario inactivo."));
        return buildTokenResponse(usuario);
    }

    private TokenResponse buildTokenResponse(CasaCulturaAPI.shared.entity.Usuario usuario) {
        boolean mustChange = Boolean.TRUE.equals(usuario.getDebeCambiarPassword());
        return TokenResponse.builder().token(jwtService.generateToken(usuario))
                .type("Bearer")
                .expiresIn(jwtService.getExpirationMillis())
                .mustChangePassword(mustChange)
                .debeCambiarPassword(mustChange)
                .build();
    }
}
