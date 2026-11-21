package com.insutec.gestao_estagios.avaliacao.entity;

import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Relatório (PDF) entregue pelo estudante: um por tipo. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "relatorio_estagio")
public class RelatorioEstagio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "avaliacao_id", nullable = false)
    private Avaliacao avaliacao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoRelatorio tipo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ficheiro_id", nullable = false)
    private Ficheiro ficheiro;

    @Column(name = "entregue_em", nullable = false)
    private Instant entregueEm;

    @Column(name = "no_prazo", nullable = false)
    private boolean noPrazo;

    @Column(name = "comentario_orientador", length = 2000)
    private String comentarioOrientador;

    @Column(name = "comentado_em")
    private Instant comentadoEm;

    /** Estágio sem acompanhamento: o orientador devolveu o relatório (ficha em falta ou ilegível). */
    @Column(name = "devolvido_em")
    private Instant devolvidoEm;

    @Column(name = "motivo_devolucao", length = 500)
    private String motivoDevolucao;
}
