package com.insutec.gestao_estagios.orientadores.repository;

import com.insutec.gestao_estagios.orientadores.entity.Orientador;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface OrientadorRepository extends JpaRepository<Orientador, Long> {

    Optional<Orientador> findByIdAndUsuario_Instituicao_Id(Long id, Long instituicaoId);

    /** termo vazio devolve todos os orientadores da instituição. */
    @Query("""
            select o from Orientador o join o.usuario u
            where u.instituicao.id = :instituicaoId
              and (:termo = ''
                   or lower(u.nomeCompleto) like lower(concat('%', :termo, '%'))
                   or lower(u.email) like lower(concat('%', :termo, '%')))
            """)
    Page<Orientador> pesquisar(@Param("instituicaoId") Long instituicaoId,
                               @Param("termo") String termo,
                               Pageable pageable);
}
