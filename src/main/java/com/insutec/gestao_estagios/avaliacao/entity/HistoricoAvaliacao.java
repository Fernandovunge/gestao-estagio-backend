package com.insutec.gestao_estagios.avaliacao.entity;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "avaliacao_historico")
public class HistoricoAvaliacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "avaliacao_id", nullable = false)
    private Avaliacao avaliacao;

    /** FICHA_SUBMETIDA, FICHA_ALTERADA, RELATORIO_ENTREGUE, CLASSIFICACAO_GUARDADA, FECHADA, REABERTA. */
    @Column(nullable = false, length = 30)
    private String evento;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "autor_id")
    private Usuario autor;

    @Column(length = 1000)
    private String detalhe;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;
}
