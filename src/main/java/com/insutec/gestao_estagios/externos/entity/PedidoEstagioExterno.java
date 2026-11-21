package com.insutec.gestao_estagios.externos.entity;

import com.insutec.gestao_estagios.estagios.entity.DiasTrabalhoConverter;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.LocalEstagio;
import com.insutec.gestao_estagios.estagios.entity.Modalidade;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.Set;

/** Pedido de um estudante para registar um estágio numa empresa que não está no sistema (spec 2026-11-01). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "pedido_estagio_externo")
public class PedidoEstagioExterno {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estudante_id", nullable = false)
    private Estudante estudante;

    @Column(name = "empresa_nome", nullable = false, length = 150)
    private String empresaNome;

    @Column(name = "empresa_nif", nullable = false, length = 30)
    private String empresaNif;

    @Column(name = "empresa_contacto", nullable = false, length = 254)
    private String empresaContacto;

    @Column(name = "empresa_localidade", length = 120)
    private String empresaLocalidade;

    @Column(name = "empresa_setor", length = 100)
    private String empresaSetor;

    /** PUBLICA ou PRIVADA (para a ficha oficial). */
    @Column(name = "empresa_tipo", length = 20)
    private String empresaTipo;

    @Column(name = "responsavel_nome", length = 150)
    private String responsavelNome;

    @Column(name = "responsavel_cargo", length = 120)
    private String responsavelCargo;

    @Column(name = "data_inicio", nullable = false)
    private LocalDate dataInicio;

    @Column(name = "data_fim", nullable = false)
    private LocalDate dataFim;

    /** Nulo num pedido de estágio já concluído (sem horário), como os outros campos do horário. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Modalidade modalidade;

    @Convert(converter = DiasTrabalhoConverter.class)
    @Column(name = "dias_trabalho", length = 80)
    private Set<DayOfWeek> diasTrabalho = EnumSet.noneOf(DayOfWeek.class);

    @Convert(converter = DiasTrabalhoConverter.class)
    @Column(name = "dias_presenciais", length = 80)
    private Set<DayOfWeek> diasPresenciais = EnumSet.noneOf(DayOfWeek.class);

    @Column(name = "hora_entrada")
    private LocalTime horaEntrada;

    @Column(name = "hora_saida")
    private LocalTime horaSaida;

    @Column(name = "pausa_minutos")
    private Integer pausaMinutos = 0;

    /** O estágio já terminou: o estudante envia as horas totais e o relatório final (spec 2026-11-21). */
    @Column(nullable = false)
    private boolean concluido;

    @Column(name = "horas_totais", precision = 6, scale = 1)
    private java.math.BigDecimal horasTotais;

    /** Só num pedido concluído: o relatório final, com a ficha da empresa anexada. Nunca se apaga. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "relatorio_ficheiro_id")
    private Ficheiro relatorio;

    @Embedded
    private LocalEstagio local;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "comprovativo_ficheiro_id", nullable = false)
    private Ficheiro comprovativo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoPedidoExterno estado = EstadoPedidoExterno.PENDENTE;

    @Column(name = "motivo_rejeicao", length = 500)
    private String motivoRejeicao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decidido_por_id")
    private Usuario decididoPor;

    @Column(name = "decidido_em")
    private Instant decididoEm;

    /** O estágio criado na aprovação. */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "estagio_id")
    private Estagio estagio;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @PrePersist
    void aoCriar() {
        criadoEm = Instant.now();
    }
}
