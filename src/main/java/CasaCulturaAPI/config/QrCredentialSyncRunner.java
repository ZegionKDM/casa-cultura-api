package CasaCulturaAPI.config;

import CasaCulturaAPI.feature.alumnos.repository.AlumnoRepository;
import CasaCulturaAPI.shared.entity.Alumno;
import CasaCulturaAPI.util.CredentialHash;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/**
 * Sincroniza al arranque que todos los alumnos existentes tengan persistido su
 * qr_credential_hash consistente con SHA-256(matricula.trim().toUpperCase()),
 * evitando desfasajes entre el portal del alumno, credenciales impresas y el escáner QR.
 */
@Slf4j
@Component
@Order(20)
@RequiredArgsConstructor
public class QrCredentialSyncRunner implements ApplicationRunner {

    private final AlumnoRepository alumnoRepository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<Alumno> alumnos = alumnoRepository.findAll();
        int updated = 0;
        for (Alumno alumno : alumnos) {
            if (alumno.getMatricula() == null || alumno.getMatricula().isBlank()) {
                continue;
            }
            String canonical = alumno.getMatricula().trim().toUpperCase(Locale.ROOT);
            String expectedHash = CredentialHash.sha256(canonical);
            if (!expectedHash.equals(alumno.getQrCredentialHash())) {
                alumno.setQrCredentialHash(expectedHash);
                alumnoRepository.save(alumno);
                updated++;
            }
        }
        if (updated > 0) {
            log.info("QrCredentialSyncRunner: sincronizados {} alumno(s) con qr_credential_hash basado en matrícula.", updated);
        }
    }
}
