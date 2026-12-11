package CasaCulturaAPI.feature.catalogo.repository;

import CasaCulturaAPI.shared.entity.Grupo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GrupoRepository extends JpaRepository<Grupo, Long> {
    boolean existsByCategoriaId(Long categoriaId);
    long countByCategoriaId(Long categoriaId);
    List<Grupo> findByDocentesId(Long docenteId);
}
