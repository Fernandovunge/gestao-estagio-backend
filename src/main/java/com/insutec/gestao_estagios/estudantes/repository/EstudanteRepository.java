package com.insutec.gestao_estagios.estudantes.repository;

import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EstudanteRepository extends JpaRepository<Estudante,Long> {

    Optional<Estudante> findByNumeroEstudante(String numeroEstudante);

    Optional<Estudante> findByNumeroEstudanteIgnoreCase(String numeroEstudante);

    /** Pode haver mais de um se dois números só diferirem nas maiúsculas (a base distingue-os). */
    List<Estudante> findAllByNumeroEstudanteIgnoreCase(String numeroEstudante);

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

    /** Estudantes com conta ativa da instituição que ainda não têm documento deste tipo (pelo nº de estudante). */
    @org.springframework.data.jpa.repository.Query("""
            select e from Estudante e
            where e.instituicao.id = :instituicaoId
              and e.usuario.contaAtiva = true
              and not exists (select 1 from DocumentoEstudante d
                              where d.estudante.id = e.id and d.tipoDocumento.id = :tipoId)
            order by e.numeroEstudante
            """)
    Page<Estudante> semDocumentoDoTipo(@org.springframework.data.repository.query.Param("instituicaoId") Long instituicaoId,
                                       @org.springframework.data.repository.query.Param("tipoId") Long tipoId,
                                       Pageable pageable);
}
