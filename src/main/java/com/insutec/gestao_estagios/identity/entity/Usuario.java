    package com.insutec.gestao_estagios.identity.entity;

    import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
    import jakarta.persistence.*;
    import lombok.Getter;
    import lombok.Setter;


    import java.time.Instant;
    import java.util.HashSet;
    import java.util.Set;

    @Getter
    @Setter
    @Entity
    @Table(name = "usuario")
    public class Usuario
    {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;

        @Column(name = "nome_completo", nullable = false,length = 150)
        private String nomeCompleto;

        /** Telefone de contacto (spec 2026-11-21); 30 caracteres para os telefones antigos migrados tal como estavam. */
        @Column(length = 30)
        private String telefone;
        @Column(name = "email", nullable = false, length = 254)
        private String email;

        @Column(name = "hash_senha", nullable = false, length = 255)
        private String hashSenha;

        @Column(name = "conta_ativa", nullable = false)
        private Boolean contaAtiva = true;

        @Column(name = "conta_nao_bloqueada", nullable = false)
        private Boolean contaNaoBloqueada = true;

        @Column(name = "alteracao_senha_obrigatoria", nullable = false)
        private Boolean alteracaoSenhaObrigatoria = false;

        @Column(name = "criado_em", nullable = false, updatable = false)
        private Instant criadoEm;

        @Column(name = "atualizado_em", nullable = false)
        private Instant atualizadoEm;

        // Preenchido para contas INSTITUICAO e ORIENTADOR.
        @ManyToOne(fetch = FetchType.LAZY)
        @JoinColumn(name = "instituicao_id")
        private Instituicao instituicao;

        @ManyToMany(fetch = FetchType.LAZY)
        @JoinTable(
                name = "usuario_papel",
                joinColumns = @JoinColumn(name = "usuario_id"),
                inverseJoinColumns = @JoinColumn(name = "papel_id")
        )
        private Set<Papel> papeis = new HashSet<>();

        @PrePersist
        protected  void aoCriar() {
            Instant agora = Instant.now();
            criadoEm = agora;
            atualizadoEm = agora;
        }

        @PreUpdate
        protected void aoAtualizar() {
            atualizadoEm = Instant.now();
        }

    }
