package com.insutec.gestao_estagios.estagios.entity;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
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

    @Column(nullable = false, length = 2000)
    private String atividades;

    @Column(nullable = false, precision = 3, scale = 1)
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

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "registo_tarefa",
            joinColumns = @JoinColumn(name = "registo_id"),
            inverseJoinColumns = @JoinColumn(name = "tarefa_id"))
    private Set<Tarefa> tarefas = new HashSet<>();

    @Version
    private Long versao;
}
