package com.insutec.gestao_estagios.avaliacao.entity;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;

/** Ficha oficial de avaliação pela empresa (8 critérios de 1 a 5), preenchida pelo supervisor. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "ficha_empresa")
public class FichaEmpresa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "avaliacao_id", nullable = false, unique = true)
    private Avaliacao avaliacao;

    private Integer desempenho;
    @Column(name = "rigor_iniciativa")
    private Integer rigorIniciativa;
    @Column(name = "dominio_tecnico")
    private Integer dominioTecnico;
    @Column(name = "trabalho_equipa")
    private Integer trabalhoEquipa;
    private Integer assiduidade;
    private Integer pontualidade;
    @Column(name = "relacoes_humanas")
    private Integer relacoesHumanas;
    private Integer responsabilidade;

    @Column(name = "sugestao_assiduidade")
    private Integer sugestaoAssiduidade;
    @Column(name = "sugestao_pontualidade")
    private Integer sugestaoPontualidade;

    @Column(length = 2000)
    private String comentario;

    /** Média dos 8 critérios (1 a 5), com 1 casa decimal. */
    @Column(precision = 2, scale = 1)
    private BigDecimal resultado;

    @Column(name = "horas_total", precision = 6, scale = 1)
    private BigDecimal horasTotal;

    @Column(name = "submetida_em")
    private Instant submetidaEm;

    @Column(name = "fora_do_prazo", nullable = false)
    private boolean foraDoPrazo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supervisor_id")
    private Usuario supervisor;

    /** Só no estágio externo: a ficha assinada e carimbada pela empresa (PDF). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ficheiro_id")
    private Ficheiro ficheiro;

    @Column(name = "atualizada_em", nullable = false)
    private Instant atualizadaEm;

    public Map<CriterioFicha, Integer> criterios() {
        Map<CriterioFicha, Integer> m = new EnumMap<>(CriterioFicha.class);
        put(m, CriterioFicha.DESEMPENHO, desempenho);
        put(m, CriterioFicha.RIGOR_INICIATIVA, rigorIniciativa);
        put(m, CriterioFicha.DOMINIO_TECNICO, dominioTecnico);
        put(m, CriterioFicha.TRABALHO_EQUIPA, trabalhoEquipa);
        put(m, CriterioFicha.ASSIDUIDADE, assiduidade);
        put(m, CriterioFicha.PONTUALIDADE, pontualidade);
        put(m, CriterioFicha.RELACOES_HUMANAS, relacoesHumanas);
        put(m, CriterioFicha.RESPONSABILIDADE, responsabilidade);
        return m;
    }

    public void definir(CriterioFicha c, Integer valor) {
        switch (c) {
            case DESEMPENHO -> desempenho = valor;
            case RIGOR_INICIATIVA -> rigorIniciativa = valor;
            case DOMINIO_TECNICO -> dominioTecnico = valor;
            case TRABALHO_EQUIPA -> trabalhoEquipa = valor;
            case ASSIDUIDADE -> assiduidade = valor;
            case PONTUALIDADE -> pontualidade = valor;
            case RELACOES_HUMANAS -> relacoesHumanas = valor;
            case RESPONSABILIDADE -> responsabilidade = valor;
        }
    }

    private static void put(Map<CriterioFicha, Integer> m, CriterioFicha c, Integer v) {
        if (v != null) {
            m.put(c, v);
        }
    }
}
