package com.insutec.gestao_estagios.estagios.entity;

import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.empresas.entity.Empresa;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.orientadores.entity.Orientador;
import com.insutec.gestao_estagios.supervisores.entity.Supervisor;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.Set;

/** Estágio nascido de uma candidatura confirmada (spec da Fase 4) ou de um pedido de estágio externo aprovado. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "estagio")
public class Estagio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Nulo num estágio externo. */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "candidatura_id", unique = true)
    private Candidatura candidatura;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estudante_id", nullable = false)
    private Estudante estudante;

    /** Nula num estágio externo. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vaga_id")
    private Vaga vaga;

    /** Numa empresa fora do sistema: o orientador faz o papel da empresa (spec 2026-11-01). */
    @Column(nullable = false)
    private boolean externo;

    /** No próprio INSUTEC, com o plano do curso; o professor-orientador acompanha (spec 2026-11-23). */
    @Column(nullable = false)
    private boolean interno;

    /** Só no interno: o setor do INSUTEC onde decorre (ex.: «Departamento de Informática»). */
    @Column(length = 120)
    private String setor;

    /** Só no interno em curso: o dia da última mudança de horário (âncora do recálculo dos prazos). */
    @Column(name = "prazos_ancora")
    private LocalDate prazosAncora;

    /** As horas previstas desde o início efetivo até à âncora, com os horários que vigoraram. */
    @Column(name = "prazos_horas_ancora", precision = 6, scale = 1)
    private BigDecimal prazosHorasAncora;

    /** Estágio externo registado depois de terminar: sem diário, plano, presença nem horário (spec 2026-11-21). */
    @Column(name = "sem_acompanhamento", nullable = false)
    private boolean semAcompanhamento;

    /** Só sem acompanhamento: as horas totais declaradas pela empresa (no lugar das horas validadas). */
    @Column(name = "horas_declaradas", precision = 6, scale = 1)
    private java.math.BigDecimal horasDeclaradas;

    /** Só no externo: quando o orientador confirmou o horário da empresa. */
    @Column(name = "horario_confirmado_em")
    private Instant horarioConfirmadoEm;

    /** Só no externo: dias e horas do acompanhamento do orientador, ex.: "MONDAY,WEDNESDAY 17:00-18:00". */
    @Column(length = 200)
    private String acompanhamento;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empresa_id", nullable = false)
    private Empresa empresa;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supervisor_id")
    private Supervisor supervisor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "orientador_id")
    private Orientador orientador;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EstadoEstagio estado;

    @Column(name = "data_inicio")
    private LocalDate dataInicio;

    @Column(name = "data_fim")
    private LocalDate dataFim;

    /** Dia em que passou a EM_CURSO; os dias antes não contam como faltas. */
    @Column(name = "inicio_efetivo")
    private LocalDate inicioEfetivo;

    /** Calculadas a partir do horário (Fase 5); na Fase 4 eram escritas pela empresa. */
    @Column(name = "horas_semanais", precision = 4, scale = 1)
    private BigDecimal horasSemanais;

    @Convert(converter = DiasTrabalhoConverter.class)
    @Column(name = "dias_trabalho", length = 80)
    private Set<DayOfWeek> diasTrabalho = EnumSet.noneOf(DayOfWeek.class);

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Modalidade modalidade;

    /** Só em HIBRIDO: os dias em que a localização é verificada. */
    @Convert(converter = DiasTrabalhoConverter.class)
    @Column(name = "dias_presenciais", length = 80)
    private Set<DayOfWeek> diasPresenciais = EnumSet.noneOf(DayOfWeek.class);

    @Embedded
    private LocalEstagio local;

    @Column(name = "hora_entrada")
    private LocalTime horaEntrada;

    @Column(name = "hora_saida")
    private LocalTime horaSaida;

    @Column(name = "pausa_minutos")
    private Integer pausaMinutos;

    /** Dia da interrupção; os indicadores contam só até à véspera. */
    @Column(name = "interrompido_em")
    private LocalDate interrompidoEm;

    @Column(name = "motivo_interrupcao", length = 1000)
    private String motivoInterrupcao;

    /** Quando a candidatura foi confirmada: a data de início não pode ser anterior. */
    @Column(name = "confirmado_em", nullable = false)
    private Instant confirmadoEm;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    @Version
    private Long versao;

    @PrePersist
    void aoCriar() {
        Instant agora = Instant.now();
        criadoEm = agora;
        atualizadoEm = agora;
    }

    @PreUpdate
    void aoAtualizar() {
        atualizadoEm = Instant.now();
    }

    /** O orientador acompanha no lugar da empresa (valida o diário, verifica as entregas): no externo e no interno. */
    public boolean isOrientadorAcompanha() {
        return externo || interno;
    }
}
