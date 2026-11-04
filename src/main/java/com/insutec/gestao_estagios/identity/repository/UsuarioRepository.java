package com.insutec.gestao_estagios.identity.repository;

import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByEmail(String email);
    boolean existsByEmail(String email);
    boolean existsByPapeis_Nome(String nome);
    boolean existsByEmailAndIdNot(String email, Long id);

    long countByPapeis_NomeAndContaAtivaTrue(String nomePapel);

    /** Usado no login (sem transação aberta): só muda esta coluna. */
    @Modifying
    @Transactional
    @Query("update Usuario u set u.alteracaoSenhaObrigatoria = true, u.atualizadoEm = CURRENT_TIMESTAMP where u.id = :id")
    int exigirTrocaDeSenha(@Param("id") Long id);

    /** Usado na troca de senha (sem transação aberta): grava a nova e tira a troca obrigatória. */
    @Modifying
    @Transactional
    @Query("""
            update Usuario u set u.hashSenha = :hash, u.alteracaoSenhaObrigatoria = false,
                   u.atualizadoEm = CURRENT_TIMESTAMP
            where u.id = :id""")
    int atualizarSenha(@Param("id") Long id, @Param("hash") String hash);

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

    /** Contas ativas de um papel numa instituição (por exemplo a coordenação, INSTITUICAO). */
    List<Usuario> findByInstituicao_IdAndPapeis_NomeAndContaAtivaTrue(Long instituicaoId, String papel);

    /** Contas ativas de um papel (por exemplo ADMIN). */
    List<Usuario> findByPapeis_NomeAndContaAtivaTrue(String papel);

    /**
     * ADMIN ativos, bloqueados até ao fim da transação: duas desativações simultâneas
     * passam uma de cada vez e a segunda já vê a primeira (nunca ficam zero ADMIN).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u join u.papeis p where p.nome = 'ADMIN' and u.contaAtiva = true order by u.id")
    List<Usuario> adminsAtivosParaAtualizar();
}
