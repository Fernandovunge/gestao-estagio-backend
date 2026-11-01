package com.insutec.gestao_estagios.avaliacao.entity;

import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/** Avaliação de um estágio (uma por estágio; nasce no início do estágio). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "avaliacao")
public class Avaliacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estagio_id", nullable = false, unique = true)
    private Estagio estagio;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoAvaliacao estado;

    @Column(name = "nota_final", precision = 4, scale = 1)
    private BigDecimal notaFinal;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ResultadoAvaliacao resultado;

    @Column(name = "motivo_resultado", length = 300)
    private String motivoResultado;

    /** Fechada sem a ficha da empresa (critério h retirado, pesos reajustados). */
    @Column(name = "sem_ficha", nullable = false)
    private boolean semFicha;

    @Column(length = 4000)
    private String parecer;

    @Column(name = "horas_validadas", precision = 6, scale = 1)
    private BigDecimal horasValidadas;

    @Column(name = "fechada_em")
    private Instant fechadaEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fechada_por_id")
    private Usuario fechadaPor;

    @Column(name = "criada_em", nullable = false)
    private Instant criadaEm;

    @Version
    private Long versao;
}
