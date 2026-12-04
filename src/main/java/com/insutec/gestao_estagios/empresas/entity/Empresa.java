package com.insutec.gestao_estagios.empresas.entity;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;


@Getter
@Setter
@Entity
@Table(name = "empresa")
public class Empresa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String nome;

    @Column(nullable = false, unique = true, length = 30)
    private String nif;

    @Column(name = "email_contacto", nullable = false, length = 254, unique = true)
    private String emailContacto;

    @Column(length = 30)
    private String telefone;

    @Column(length = 255)
    private String endereco;

    @Column(name = "setor_atividade", length = 100)
    private String setorAtividade;

    /** Fase 5: pedido no cabeçalho da ficha oficial de avaliação. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private TipoEmpresa tipo;

    @Column(length = 120)
    private String localidade;

    /** Quem assina os protocolos e as declarações (spec 2026-11-21). */
    @Column(name = "representante_nome", length = 150)
    private String representanteNome;

    @Column(name = "representante_cargo", length = 100)
    private String representanteCargo;

    /** Opcional; o estudante vê-o na vaga. */
    @Column(length = 255)
    private String website;

    @Column(columnDefinition = "TEXT")
    private String descricao;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_aprovacao", nullable = false, length = 20)
    private EstadoAprovacaoEmpresa estadoAprovacao =
            EstadoAprovacaoEmpresa.PENDENTE;

    @Column(name = "conta_ativa", nullable = false)
    private Boolean contaAtiva = true;

    /** Recebe o relatório semanal por email (relatórios, passo 2; V30). */
    @Column(name = "relatorio_semanal", nullable = false)
    private boolean relatorioSemanal = true;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_responsavel_id", unique = true)
    private Usuario usuarioResponsavel;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "aprovada_por_usuario_id")
    private Usuario aprovadaPor;

    @Column(name = "aprovada_em")
    private Instant aprovadaEm;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    public Empresa() {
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

