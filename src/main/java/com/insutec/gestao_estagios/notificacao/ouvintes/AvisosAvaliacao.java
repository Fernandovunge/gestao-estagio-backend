package com.insutec.gestao_estagios.notificacao.ouvintes;

import com.insutec.gestao_estagios.avaliacao.entity.Avaliacao;
import com.insutec.gestao_estagios.avaliacao.eventos.AvaliacaoRegistada;
import com.insutec.gestao_estagios.avaliacao.repository.AvaliacaoRepository;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.notificacao.service.Aviso;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

import static com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao.*;

/** Avisos da avaliação: ficha da empresa, relatórios e nota final. */
@Component
public class AvisosAvaliacao extends OuvinteAvisos {

    private final AvaliacaoRepository repositorio;
    private final NotificacaoService notificacoes;

    public AvisosAvaliacao(PlatformTransactionManager transacoes, AvaliacaoRepository repositorio,
                           NotificacaoService notificacoes) {
        super(transacoes);
        this.repositorio = repositorio;
        this.notificacoes = notificacoes;
    }

    @TransactionalEventListener
    public void aoRegistar(AvaliacaoRegistada ev) {
        if (!relevante(ev)) {
            return;
        }
        executar(ev, () -> repositorio.findById(ev.avaliacaoId()).ifPresent(a -> {
            Aviso aviso = aviso(a, ev);
            if (aviso != null && aviso.destinatarioId() != null) {
                notificacoes.notificar(List.of(aviso), ev.autorId());
            }
        }));
    }

    private static boolean relevante(AvaliacaoRegistada ev) {
        return switch (ev.evento()) {
            case "FICHA_SUBMETIDA", "INTERCALAR_COMENTADO", "FECHADA", "RELATORIO_DEVOLVIDO", "RELATORIO_REENVIADO" -> true;
            case "RELATORIO_ENTREGUE" -> ev.detalhe() != null && ev.detalhe().startsWith("FINAL");
            default -> false;
        };
    }

    private static Aviso aviso(Avaliacao a, AvaliacaoRegistada ev) {
        Estagio e = a.getEstagio();
        String ref = "avaliacao:" + a.getId();
        String nome = e.getEstudante().getUsuario().getNomeCompleto();
        Long estudante = e.getEstudante().getUsuario().getId();
        Long orientador = e.getOrientador() == null || e.getOrientador().getUsuario() == null ? null
                : e.getOrientador().getUsuario().getId();
        String linkOrientador = "/orientador/estagios/" + e.getId();
        return switch (ev.evento()) {
            case "FICHA_SUBMETIDA" -> Aviso.de(orientador, FICHA_SUBMETIDA, "Ficha da empresa submetida",
                    "A ficha de avaliação de " + nome + " foi submetida.", linkOrientador, ref);
            case "RELATORIO_ENTREGUE" -> Aviso.de(orientador, RELATORIO_ENTREGUE, "Relatório final entregue",
                    nome + " entregou o relatório final.", linkOrientador, ref);
            case "INTERCALAR_COMENTADO" -> Aviso.de(estudante, RELATORIO_COMENTADO, "Comentário no relatório",
                    "O orientador comentou o seu relatório intercalar.", "/estudante/estagio", ref);
            case "FECHADA" -> Aviso.de(estudante, NOTA_FECHADA, "Nota final disponível",
                    "A nota final do seu estágio já está disponível.", "/estudante/estagio", ref);
            case "RELATORIO_DEVOLVIDO" -> Aviso.de(estudante, RELATORIO_DEVOLVIDO, "Relatório devolvido",
                    "O orientador devolveu o seu relatório: " + ev.detalhe(), "/estudante/estagio", ref);
            case "RELATORIO_REENVIADO" -> Aviso.de(orientador, RELATORIO_REENVIADO, "Relatório corrigido",
                    nome + " enviou o relatório corrigido.", linkOrientador, ref);
            default -> null;
        };
    }
}
