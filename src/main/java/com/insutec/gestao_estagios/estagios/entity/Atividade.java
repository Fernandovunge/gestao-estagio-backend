package com.insutec.gestao_estagios.estagios.entity;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Atividade do plano de um estágio, definida pela empresa (ou pelo orientador num externo). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "atividade")
public class Atividade {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estagio_id", nullable = false)
    private Estagio estagio;

    @Column(nullable = false)
    private int ordem;

    @Column(nullable = false, length = 150)
    private String titulo;

    @Column(length = 2000)
    private String descricao;

    @Column(nullable = false)
    private LocalDate prazo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoAtividade estado;

    @Column(name = "lembrete_enviado", nullable = false)
    private boolean lembreteEnviado;

    @Column(name = "motivo_cancelamento", length = 1000)
    private String motivoCancelamento;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "criada_por_id")
    private Usuario criadaPor;

    @Column(name = "criada_em", nullable = false)
    private Instant criadaEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fase_id")
    private AtividadeFase fase;

    @Column(length = 10)
    private String codigo;

    @Column(length = 500)
    private String objetivo;

    @ManyToMany
    @JoinTable(name = "atividade_competencia", joinColumns = @JoinColumn(name = "atividade_id"),
            inverseJoinColumns = @JoinColumn(name = "competencia_id"))
    @OrderBy("nome")
    private java.util.Set<com.insutec.gestao_estagios.competencias.entity.Competencia> competencias = new java.util.LinkedHashSet<>();

    @Column(length = 2000)
    private String orientacoes;

    @Column(name = "data_inicio_prevista")
    private LocalDate dataInicioPrevista;

    @Column(length = 120)
    private String responsavel;

    @Column(name = "resultado_esperado", length = 500)
    private String resultadoEsperado;

    @Column(name = "criterio_conclusao", length = 500)
    private String criterioConclusao;

    @Column(length = 300)
    private String evidencia;

    /** Prazo calculado pelas horas do módulo (interno); deixa de o ser quando alguém o muda à mão. */
    @Column(name = "prazo_calculado", nullable = false)
    private boolean prazoCalculado;

    /** Quando o estagiário começou (primeira tarefa marcada ou "Começar"). */
    @Column(name = "iniciada_em")
    private Instant iniciadaEm;

    /** Quando o supervisor validou. */
    @Column(name = "concluida_em")
    private Instant concluidaEm;

    @OneToMany(mappedBy = "atividade", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("ordem")
    private List<AtividadeTarefa> tarefas = new ArrayList<>();

    @OneToMany(mappedBy = "atividade", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("numero")
    private List<SubmissaoAtividade> submissoes = new ArrayList<>();

    @Version
    private Long versao;

    /** A entrega mais recente, ou null se nunca foi submetida. */
    public SubmissaoAtividade ultimaSubmissao() {
        return submissoes.isEmpty() ? null : submissoes.get(submissoes.size() - 1);
    }
}
