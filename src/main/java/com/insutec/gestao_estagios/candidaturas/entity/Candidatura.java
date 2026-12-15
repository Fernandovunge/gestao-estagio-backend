package com.insutec.gestao_estagios.candidaturas.entity;

import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.vagas.entity.Vaga;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Candidatura de um estudante a uma vaga. As mudanças de estado passam
 * sempre por mudarPara, que valida a transição e grava o histórico.
 */
@Getter
@Entity
@DynamicUpdate // a compatibilidade é gravada à parte (sem mexer na versão)
@Table(name = "candidatura")
public class Candidatura {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vaga_id", nullable = false)
    private Vaga vaga;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estudante_id", nullable = false)
    private Estudante estudante;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoCandidatura estado;

    @Column(columnDefinition = "TEXT")
    private String mensagem;

    @Column(name = "submetida_em", nullable = false, updatable = false)
    private Instant submetidaEm;

    @Column(name = "atualizada_em", nullable = false)
    private Instant atualizadaEm;

    @Setter
    @Column(name = "prazo_resposta")
    private Instant prazoResposta;

    @Setter
    @Column(name = "observacoes_internas", columnDefinition = "TEXT")
    private String observacoesInternas;

    @Setter
    @Column(precision = 5, scale = 2)
    private BigDecimal compatibilidade;

    /** Cumpre os requisitos obrigatórios da vaga? null = ainda não calculado com o modelo atual de compatibilidade. */
    @Setter
    private Boolean elegivel;

    @Version
    @Column(nullable = false)
    private Long versao;

    @Setter
    @OneToOne(mappedBy = "candidatura", cascade = CascadeType.ALL, orphanRemoval = true,
            fetch = FetchType.LAZY)
    private Entrevista entrevista;

    @OneToMany(mappedBy = "candidatura", cascade = CascadeType.ALL)
    @OrderBy("ocorridoEm ASC, id ASC")
    private List<HistoricoCandidatura> historico = new ArrayList<>();

    protected Candidatura() {
    }

    public static Candidatura nova(Vaga vaga, Estudante estudante, String mensagem, Usuario autor) {
        Candidatura c = new Candidatura();
        c.vaga = vaga;
        c.estudante = estudante;
        c.mensagem = mensagem == null || mensagem.isBlank() ? null : mensagem.trim();
        c.estado = EstadoCandidatura.SUBMETIDA;
        c.submetidaEm = Instant.now();
        c.atualizadaEm = c.submetidaEm;
        c.historico.add(new HistoricoCandidatura(c, null, EstadoCandidatura.SUBMETIDA,
                OrigemTransicao.ESTUDANTE, autor, null));
        return c;
    }

    /**
     * Muda o estado, se a transição for permitida, e acrescenta a linha de
     * histórico. acao entra na mensagem de erro ("Não é possível <acao> ...").
     */
    public HistoricoCandidatura mudarPara(EstadoCandidatura destino, String acao,
                                          OrigemTransicao origem, Usuario autor, String observacao) {
        if (!estado.podeIrPara(destino)) {
            throw new RegraNegocioException(
                    "Não é possível " + acao + " uma candidatura no estado " + estado + ".");
        }
        HistoricoCandidatura linha = new HistoricoCandidatura(this, estado, destino, origem, autor, observacao);
        estado = destino;
        atualizadaEm = Instant.now();
        historico.add(linha);
        return linha;
    }

    /** Linha de histórico sem mudança de estado (ex.: entrevista reagendada). */
    public HistoricoCandidatura registarNota(String observacao, OrigemTransicao origem, Usuario autor) {
        HistoricoCandidatura linha = new HistoricoCandidatura(this, estado, estado, origem, autor, observacao);
        atualizadaEm = Instant.now();
        historico.add(linha);
        return linha;
    }

    /** Compatibilidade inicial, calculada ao candidatar-se (depois é atualizada em massa). */
    public void definirCompatibilidade(BigDecimal valor) {
        this.compatibilidade = valor;
    }
}
