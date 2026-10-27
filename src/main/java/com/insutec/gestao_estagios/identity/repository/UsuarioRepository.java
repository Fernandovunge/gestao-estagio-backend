package com.insutec.gestao_estagios.identity.repository;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByEmail(String email);
    boolean existsByEmail(String email);
    boolean existsByPapeis_Nome(String nome);
    boolean existsByEmailAndIdNot(String email, Long id);

    long countByPapeis_NomeAndContaAtivaTrue(String nomePapel);

    /**
     * Pesquisa de contas para o admin. papel e ativa null = sem filtro;
     * termo vazio = sem filtro (procura no nome e no email).
     */
    @Query("""
            select u from Usuario u
            where (:papel is null or exists (
                      select 1 from Usuario u2 join u2.papeis p
                      where u2.id = u.id and p.nome = :papel))
              and (:ativa is null or u.contaAtiva = :ativa)
              and (:termo = ''
                   or lower(u.nomeCompleto) like lower(concat('%', :termo, '%'))
                   or lower(u.email) like lower(concat('%', :termo, '%')))
            """)
    Page<Usuario> pesquisar(@Param("papel") String papel,
                            @Param("termo") String termo,
                            @Param("ativa") Boolean ativa,
                            Pageable pageable);
}
