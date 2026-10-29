package com.insutec.gestao_estagios.estagios.entity;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;

/** Tarefa dada pelo supervisor; o estudante conclui-a (conclusão por silêncio). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "tarefa")
public class Tarefa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estagio_id", nullable = false)
    private Estagio estagio;

    @Column(nullable = false, length = 150)
    private String titulo;

    @Column(length = 2000)
    private String descricao;

    @Column(name = "data_prevista", nullable = false)
    private LocalDate dataPrevista;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EstadoTarefa estado;

    @Column(name = "concluida_em")
    private Instant concluidaEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "concluida_por_id")
    private Usuario concluidaPor;

    /** Só uma conclusão do estudante pode ser reaberta pelo supervisor. */
    @Column(name = "conclusao_pelo_estudante", nullable = false)
    private boolean conclusaoPeloEstudante;

    @Column(name = "no_prazo")
    private Boolean noPrazo;

    @Column(nullable = false)
    private int reaberturas;

    @Column(name = "motivo_cancelamento", length = 1000)
    private String motivoCancelamento;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "criado_por_id")
    private Usuario criadoPor;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Version
    private Long versao;
}
