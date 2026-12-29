package com.insutec.gestao_estagios.instituicao.entity;

import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "instituicao")
public class Instituicao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "nome", nullable = false, unique = true, length = 150)
    private String nome;

    @Column(name = "sigla", unique = true, length = 30)
    private String sigla;

    @Column(name = "email_contacto", length = 254)
    private String emailContacto;

    @Column(name = "telefone", length = 30)
    private String telefone;

    @Column(name = "morada", length = 200)
    private String morada;

    @Column(name = "conta_ativa", nullable = false)
    private Boolean contaAtiva = true;

    /** Máximo de estagiários (em preparação e em curso) por orientador; null = sem limite. */
    @Column(name = "limite_estagiarios_orientador")
    private Integer limiteEstagiariosOrientador;

    /** O logótipo da instituição (PNG ou JPG); null = mostra-se o selo «IN». */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "logotipo_ficheiro_id")
    private Ficheiro logotipo;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    protected Instituicao() {
    }

    @PrePersist
    protected void aoCriar() {
        Instant agora = Instant.now();
        criadoEm = agora;
        atualizadoEm = agora;
    }

    @PreUpdate
    protected void aoAtualizar() {
        atualizadoEm = Instant.now();
    }
}