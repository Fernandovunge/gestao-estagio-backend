package com.insutec.gestao_estagios.estagios.entity;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

/** O que o estudante fez num dia (um por data). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "registo_diario")
public class RegistoDiario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estagio_id", nullable = false)
    private Estagio estagio;

    @Column(nullable = false)
    private LocalDate data;

    /** Vazio enquanto ABERTO. */
    @Column(length = 2000)
    private String atividades;

    /** Vazio enquanto ABERTO. */
    @Column(precision = 3, scale = 1)
    private BigDecimal horas;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EstadoRegisto estado;

    /** A primeira submissão foi feita dentro do prazo. */
    @Column(name = "no_prazo", nullable = false)
    private boolean noPrazo;

    @Column(name = "comentario_devolucao", length = 1000)
    private String comentarioDevolucao;

    @Column(name = "submetido_em", nullable = false)
    private Instant submetidoEm;

    @Column(name = "devolvido_em")
    private Instant devolvidoEm;

    @Column(name = "validado_em")
    private Instant validadoEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decidido_por_id")
    private Usuario decididoPor;

    // ---- Presença (Fase 5) ----

    @Column(name = "entrada_em")
    private Instant entradaEm;
    @Column(name = "entrada_latitude")
    private Double entradaLatitude;
    @Column(name = "entrada_longitude")
    private Double entradaLongitude;
    @Column(name = "entrada_distancia_metros")
    private Integer entradaDistanciaMetros;

    @Column(name = "saida_em")
    private Instant saidaEm;
    @Column(name = "saida_latitude")
    private Double saidaLatitude;
    @Column(name = "saida_longitude")
    private Double saidaLongitude;
    @Column(name = "saida_distancia_metros")
    private Integer saidaDistanciaMetros;

    /** Cópia do horário em vigor na entrada: os avisos não mudam se o horário mudar depois. */
    @Column(name = "hora_entrada_prevista")
    private LocalTime horaEntradaPrevista;
    @Column(name = "hora_saida_prevista")
    private LocalTime horaSaidaPrevista;
    @Column(name = "pausa_minutos")
    private Integer pausaMinutos;

    @Convert(converter = AvisosConverter.class)
    @Column(length = 200)
    private Set<Aviso> avisos = EnumSet.noneOf(Aviso.class);

    @Column(name = "motivo_falta", length = 1000)
    private String motivoFalta;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "registo_tarefa",
            joinColumns = @JoinColumn(name = "registo_id"),
            inverseJoinColumns = @JoinColumn(name = "tarefa_id"))
    private Set<Tarefa> tarefas = new HashSet<>();

    @Version
    private Long versao;
}
