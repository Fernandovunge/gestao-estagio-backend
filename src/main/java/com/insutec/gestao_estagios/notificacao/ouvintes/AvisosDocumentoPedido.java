package com.insutec.gestao_estagios.notificacao.ouvintes;

import com.insutec.gestao_estagios.documentos.entity.TipoDocumento;
import com.insutec.gestao_estagios.documentos.eventos.DocumentoObrigatorioPedido;
import com.insutec.gestao_estagios.documentos.repository.TipoDocumentoRepository;
import com.insutec.gestao_estagios.notificacao.service.Aviso;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

import static com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao.DOCUMENTO_PEDIDO;

/**
 * Um documento obrigatório novo: aviso aos estudantes da instituição (conta ativa) que ainda não o entregaram.
 * Email só a quem tem o estágio em preparação, porque o documento trava o início do estágio; os outros veem-no no sino.
 */
@Component
public class AvisosDocumentoPedido extends OuvinteAvisos {

    private static final String SEM_DOCUMENTO = """
            select e.usuario_id,
                   exists (select 1 from estagio s where s.estudante_id = e.usuario_id and s.estado = 'EM_PREPARACAO') as preparacao
            from estudante e join usuario u on u.id = e.usuario_id
            where e.instituicao_id = ? and u.conta_ativa
              and not exists (select 1 from documento_estudante d where d.estudante_id = e.usuario_id and d.tipo_documento_id = ?)
            """;

    private final TipoDocumentoRepository tipos;
    private final JdbcTemplate jdbc;
    private final NotificacaoService notificacoes;

    public AvisosDocumentoPedido(PlatformTransactionManager transacoes, TipoDocumentoRepository tipos, JdbcTemplate jdbc,
                                 NotificacaoService notificacoes) {
        super(transacoes);
        this.tipos = tipos;
        this.jdbc = jdbc;
        this.notificacoes = notificacoes;
    }

    @TransactionalEventListener
    public void aoPedirDocumento(DocumentoObrigatorioPedido ev) {
        executar(ev, () -> tipos.findById(ev.tipoId())
                // Entretanto pode ter deixado de ser pedido (desativado ou opcional): já não avisa.
                .filter(t -> Boolean.TRUE.equals(t.getObrigatorio()) && Boolean.TRUE.equals(t.getAtivo()))
                .ifPresent(t -> {
                    List<Aviso> avisos = jdbc.query(SEM_DOCUMENTO, (rs, i) -> aviso(t, rs.getLong(1), rs.getBoolean(2)),
                            t.getInstituicao().getId(), t.getId());
                    if (!avisos.isEmpty()) notificacoes.notificar(avisos, ev.autorId());
                }));
    }

    private static Aviso aviso(TipoDocumento t, Long estudante, boolean emPreparacao) {
        String mensagem = "A coordenação pede «" + t.getNome() + "». Envie-o em Documentos."
                + (emPreparacao ? " O seu estágio só começa depois de o entregar." : "");
        Aviso a = Aviso.de(estudante, DOCUMENTO_PEDIDO, "Documento novo pedido", mensagem, AvisosGerais.LINK_DOCUMENTOS,
                "tipo-documento:" + t.getId());
        return emPreparacao ? a : a.semEmail();
    }
}
