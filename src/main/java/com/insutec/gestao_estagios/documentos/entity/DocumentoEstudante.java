package com.insutec.gestao_estagios.documentos.entity;

import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.armazenamento.Ficheiro;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "documento_estudante")
public class DocumentoEstudante {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estudante_id", nullable = false)
    private Estudante estudante;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tipo_documento_id", nullable = false)
    private TipoDocumento tipoDocumento;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ficheiro_id", nullable = false)
    private Ficheiro ficheiro;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoDocumento estado = EstadoDocumento.PENDENTE;

    @Column(name = "submetido_em", nullable = false)
    private Instant submetidoEm;

    @Column(name = "motivo_rejeicao", length = 500)
    private String motivoRejeicao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "validado_por_usuario_id")
    private Usuario validadoPor;

    @Column(name = "validado_em")
    private Instant validadoEm;

    /** Inconsistência relatada pelo estudante num documento do INSUTEC. */
    @Column(name = "mensagem_estudante", length = 1000)
    private String mensagemEstudante;

    @Column(name = "contestado_em")
    private Instant contestadoEm;

    @Enumerated(EnumType.STRING)
    @Column(name = "origem_validacao", length = 20)
    private OrigemValidacao origemValidacao;

    // Campos da verificação automática (IA), preenchidos numa fase futura.
    @Enumerated(EnumType.STRING)
    @Column(name = "verificacao_auto_resultado", length = 20)
    private ResultadoVerificacaoAuto verificacaoAutoResultado;

    @Column(name = "verificacao_auto_confianca", precision = 5, scale = 4)
    private BigDecimal verificacaoAutoConfianca;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "verificacao_auto_detalhes", columnDefinition = "jsonb")
    private String verificacaoAutoDetalhes;

    @Column(name = "verificacao_auto_em")
    private Instant verificacaoAutoEm;

    // Evita que dois pedidos simultâneos (reenvio e validação) se sobreponham.
    @Version
    @Column(nullable = false)
    private Long versao;
}
