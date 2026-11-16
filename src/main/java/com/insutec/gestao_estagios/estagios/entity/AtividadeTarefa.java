package com.insutec.gestao_estagios.estagios.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import com.insutec.gestao_estagios.identity.entity.Usuario;

import java.time.Instant;

/** Passo de uma atividade, detalhado depois da seleção; o estagiário marca-o como feito (dá o progresso). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "atividade_tarefa")
public class AtividadeTarefa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "atividade_id", nullable = false)
    private Atividade atividade;

    @Column(nullable = false)
    private int ordem;

    @Column(nullable = false, length = 200)
    private String titulo;

    @Column(nullable = false)
    private boolean feita;

    @Column(name = "feita_em")
    private Instant feitaEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "criada_por_id")
    private Usuario criadaPor;

    @Column(name = "criada_em", nullable = false)
    private Instant criadaEm;
}
