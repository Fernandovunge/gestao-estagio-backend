package com.insutec.gestao_estagios.documentos.entity;

import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "tipo_documento")
public class TipoDocumento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "instituicao_id", nullable = false)
    private Instituicao instituicao;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(length = 500)
    private String descricao;

    @Column(nullable = false)
    private Boolean obrigatorio;

    // Sem efeito até existir a verificação automática por IA.
    @Column(name = "permite_validacao_automatica", nullable = false)
    private Boolean permiteValidacaoAutomatica = false;

    // A empresa vê os documentos deste tipo dos seus candidatos (Fase 2).
    @Column(name = "visivel_para_empresa", nullable = false)
    private Boolean visivelParaEmpresa = false;

    /** Quem emitiu o documento: o próprio estudante ou o INSUTEC (só rótulo; quem envia é sempre o estudante). */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrigemDocumento origem = OrigemDocumento.ESTUDANTE;

    /** A quem se aplica, se for obrigatório (pela fase do estágio do estudante). */
    @Enumerated(EnumType.STRING)
    @Column(name = "aplica_a", nullable = false, length = 20)
    private AplicaA aplicaA = AplicaA.TODOS;

    /** A coordenação tem de validar. Sem validação conta logo como entregue (sempre assim nos do INSUTEC). */
    @Column(name = "exige_validacao", nullable = false)
    private Boolean exigeValidacao = true;

    @Column(nullable = false)
    private Boolean ativo = true;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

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

    public AplicaA getAplicaA() {
        return aplicaA;
    }

    public void setAplicaA(AplicaA aplicaA) {
        this.aplicaA = aplicaA;
    }
}
