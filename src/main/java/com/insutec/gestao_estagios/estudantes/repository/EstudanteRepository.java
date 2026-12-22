package com.insutec.gestao_estagios.estudantes.repository;

import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EstudanteRepository extends JpaRepository<Estudante,Long> {

    /** Os estudantes destes cursos, filtrados por nome, número ou email (termo vazio = todos). */
    @org.springframework.data.jpa.repository.Query("""
            select e from Estudante e where e.curso.id in :cursos and (:termo = '' or lower(e.usuario.nomeCompleto) like concat('%', :termo, '%')
              or lower(e.numeroEstudante) like concat('%', :termo, '%') or lower(e.usuario.email) like concat('%', :termo, '%'))
            """)
    org.springframework.data.domain.Page<Estudante> dosCursos(
            @org.springframework.data.repository.query.Param("cursos") java.util.Collection<Long> cursos,
            @org.springframework.data.repository.query.Param("termo") String termo, org.springframework.data.domain.Pageable pageable);

    /**
     * A lista da coordenação com os filtros que o painel abre: curso, só contas ativas e só alguns ids
     * (os aptos); {@code soIds = false} ignora {@code ids}. Termo vazio = todos.
     */
    @org.springframework.data.jpa.repository.Query("""
            select e from Estudante e
            where (:cursoId is null or e.curso.id = :cursoId)
              and (:soAtivos = false or e.usuario.contaAtiva = true)
              and (:soIds = false or e.id in :ids)
              and (:termo = '' or lower(e.usuario.nomeCompleto) like concat('%', :termo, '%')
                   or lower(e.numeroEstudante) like concat('%', :termo, '%'))
            """)
    Page<Estudante> filtrar(@org.springframework.data.repository.query.Param("cursoId") Long cursoId,
                            @org.springframework.data.repository.query.Param("soAtivos") boolean soAtivos,
                            @org.springframework.data.repository.query.Param("soIds") boolean soIds,
                            @org.springframework.data.repository.query.Param("ids") java.util.Collection<Long> ids,
                            @org.springframework.data.repository.query.Param("termo") String termo,
                            Pageable pageable);

    boolean existsByNumeroBiAndIdNot(String numeroBi, Long id);

    boolean existsByNumeroBi(String numeroBi);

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

