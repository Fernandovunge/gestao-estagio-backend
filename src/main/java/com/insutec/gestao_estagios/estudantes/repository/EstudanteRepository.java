package com.insutec.gestao_estagios.estudantes.repository;

import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EstudanteRepository extends JpaRepository<Estudante,Long> {

    Optional<Estudante> findByNumeroEstudante(String numeroEstudante);

    boolean existsByNumeroBiAndIdNot(String numeroBi, Long id);

    Optional<Estudante> findByNumeroEstudanteIgnoreCase(String numeroEstudante);

    boolean existsByNumeroEstudante(String numeroEstudante);
    /*
    boolean existsByEmail(String email);
    */
    /**
     *
     * @param numeroEstudante
     * @param nomeCompleto
     * @param pageable :permitem paginar os resultados, evitando devolver milhares de registos numa única resposta.
     * @return
     *
     * @descricao: Ele funciona como um motor de pesquisa global (Filtro "Geral").
     * Na prática, permite que um administrador digite um termo qualquer numa
     * barra de pesquisa e o Spring procure por esse termo em três campos diferentes
     * ao mesmo tempo.
     */
    Page<Estudante> findByNumeroEstudanteContainingIgnoreCaseOrUsuario_NomeCompletoContainingIgnoreCase(
            String numeroEstudante,
            String nomeCompleto,
            Pageable pageable
    );
}

