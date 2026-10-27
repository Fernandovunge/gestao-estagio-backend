package com.insutec.gestao_estagios.candidaturas.entity;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import jakarta.persistence.*;
import lombok.Getter;

import java.time.Instant;

/** Uma linha por transição (ou nota). Fonte das notificações e métricas futuras. */
@Getter
@Entity
@Table(name = "historico_candidatura")
public class HistoricoCandidatura {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "candidatura_id", nullable = false)
    private Candidatura candidatura;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_anterior", length = 20)
    private EstadoCandidatura estadoAnterior;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_novo", nullable = false, length = 20)
    private EstadoCandidatura estadoNovo;

    // null = sistema
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "autor_usuario_id")
    private Usuario autor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrigemTransicao origem;

    @Column(length = 2000)
    private String observacao;

    @Column(name = "ocorrido_em", nullable = false)
    private Instant ocorridoEm;

    protected HistoricoCandidatura() {
    }

    HistoricoCandidatura(Candidatura candidatura, EstadoCandidatura anterior, EstadoCandidatura novo,
                         OrigemTransicao origem, Usuario autor, String observacao) {
        this.candidatura = candidatura;
        this.estadoAnterior = anterior;
        this.estadoNovo = novo;
        this.origem = origem;
        this.autor = autor;
        this.observacao = observacao;
        this.ocorridoEm = Instant.now();
    }
}
