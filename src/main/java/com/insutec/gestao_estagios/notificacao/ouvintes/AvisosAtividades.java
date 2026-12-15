package com.insutec.gestao_estagios.notificacao.ouvintes;

import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.SubmissaoAtividade;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeCorrecaoPedida;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeDecidida;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeNaoEntregue;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeNovoPrazo;
import com.insutec.gestao_estagios.estagios.eventos.AtividadePrazoProximo;
import com.insutec.gestao_estagios.estagios.eventos.AtividadeSubmetida;
import com.insutec.gestao_estagios.estagios.eventos.PlanoAlterado;
import com.insutec.gestao_estagios.estagios.repository.AtividadeRepository;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.notificacao.service.Aviso;
import com.insutec.gestao_estagios.notificacao.service.NotificacaoService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import static com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao.*;
import com.insutec.gestao_estagios.estagios.service.AcessoEstagio;

/** Avisos do plano de atividades (spec 2026-11-15). */
@Component
public class AvisosAtividades extends OuvinteAvisos {

    private static final String LINK_ESTUDANTE = AvisosEstagio.LINK_ESTUDANTE;
    private static final DateTimeFormatter DIA_MES = DateTimeFormatter.ofPattern("dd/MM");

    private final AtividadeRepository atividades;
    private final EstagioRepository estagios;
    private final NotificacaoService notificacoes;

    public AvisosAtividades(PlatformTransactionManager transacoes, AtividadeRepository atividades,
                            EstagioRepository estagios, NotificacaoService notificacoes) {
        super(transacoes);
        this.atividades = atividades;
        this.estagios = estagios;
        this.notificacoes = notificacoes;
    }

    @TransactionalEventListener
    public void aoAlterarPlano(PlanoAlterado ev) {
        // Antes de formalizado (preparação), o plano é interno da empresa: o estagiário não é avisado (spec 2026-11-20).
        executar(ev, () -> estagios.findById(ev.estagioId())
                .filter(e -> !AcessoEstagio.antesDoInicio(e))
                .ifPresent(e -> enviar(List.of(Aviso.de(
                estudante(e), PLANO_ALTERADO, "Plano de atividades atualizado",
                "O plano de atividades do seu estágio foi atualizado.", LINK_ESTUDANTE, "plano:" + e.getId())),
                ev.autorId())));
    }

    @TransactionalEventListener
    public void aoAproximarPrazo(AtividadePrazoProximo ev) {
        executar(ev, () -> atividades.findById(ev.atividadeId()).ifPresent(a -> enviar(List.of(Aviso.de(
                estudante(a.getEstagio()), ATIVIDADE_PRAZO, "Prazo a terminar",
                "«" + a.getTitulo() + "» termina a " + diaMes(a.getPrazo()) + ".", LINK_ESTUDANTE, ref(a))), null)));
    }

    @TransactionalEventListener
    public void aoSubmeter(AtividadeSubmetida ev) {
        executar(ev, () -> atividades.findById(ev.atividadeId()).ifPresent(a -> {
            Estagio e = a.getEstagio();
            boolean novaVersao = a.getSubmissoes().size() > 1;
            enviar(semNulos(List.of(Aviso.de(acompanhante(e), ATIVIDADE_SUBMETIDA,
                    novaVersao ? "Nova versão submetida" : "Atividade submetida",
                    novaVersao ? nome(e) + " enviou uma nova versão de «" + a.getTitulo() + "»."
                            : nome(e) + " submeteu «" + a.getTitulo() + "».", linkAcompanhante(e), ref(a)))), ev.autorId());
        }));
    }

    @TransactionalEventListener
    public void aoDecidir(AtividadeDecidida ev) {
        executar(ev, () -> atividades.findById(ev.atividadeId()).ifPresent(a -> {
            boolean validada = a.getEstado() == EstadoAtividade.VALIDADA;
            SubmissaoAtividade s = a.ultimaSubmissao();
            // Etiquetas do documento de estruturação: Concluída / Não validada (spec 2026-11-16 §8).
            String mensagem = validada
                    ? "«" + a.getTitulo() + "» foi validada e está concluída."
                    : "«" + a.getTitulo() + "» não foi validada: " + curto(s == null ? null : s.getComentario(), 200);
            enviar(List.of(Aviso.de(estudante(a.getEstagio()), ATIVIDADE_DECIDIDA,
                    validada ? "Atividade concluída" : "Atividade não validada", mensagem, LINK_ESTUDANTE, ref(a))),
                    ev.autorId());
        }));
    }

    @TransactionalEventListener
    public void aoPedirCorrecoes(AtividadeCorrecaoPedida ev) {
        executar(ev, () -> atividades.findById(ev.atividadeId()).ifPresent(a -> {
            SubmissaoAtividade s = a.ultimaSubmissao();
            enviar(List.of(Aviso.de(estudante(a.getEstagio()), ATIVIDADE_CORRECAO, "Correções pedidas",
                    "«" + a.getTitulo() + "»: " + curto(s == null ? null : s.getComentario(), 200)
                            + " Envie a nova versão até " + diaMes(a.getPrazo()) + ".", LINK_ESTUDANTE, ref(a))),
                    ev.autorId());
        }));
    }

    @TransactionalEventListener
    public void aoFalharPrazo(AtividadeNaoEntregue ev) {
        executar(ev, () -> atividades.findById(ev.atividadeId()).ifPresent(a -> {
            Estagio e = a.getEstagio();
            String m = "«" + a.getTitulo() + "» não foi entregue até " + diaMes(a.getPrazo()) + ".";
            List<Aviso> lista = new ArrayList<>();
            lista.add(Aviso.de(estudante(e), ATIVIDADE_NAO_ENTREGUE, "Atividade não entregue", m, LINK_ESTUDANTE, ref(a)));
            lista.add(Aviso.de(acompanhante(e), ATIVIDADE_NAO_ENTREGUE, "Atividade não entregue",
                    nome(e) + ": " + m, linkAcompanhante(e), ref(a)));
            enviar(semNulos(lista), null);
        }));
    }

    @TransactionalEventListener
    public void aoDarNovoPrazo(AtividadeNovoPrazo ev) {
        executar(ev, () -> atividades.findById(ev.atividadeId()).ifPresent(a -> enviar(List.of(Aviso.de(
                estudante(a.getEstagio()), ATIVIDADE_NOVO_PRAZO, "Novo prazo",
                "«" + a.getTitulo() + "»: novo prazo até " + diaMes(a.getPrazo()) + ".", LINK_ESTUDANTE, ref(a))),
                ev.autorId())));
    }

    private void enviar(List<Aviso> avisos, Long autorId) {
        if (!avisos.isEmpty()) {
            notificacoes.notificar(avisos, autorId);
        }
    }

    private static String ref(Atividade a) {
        return "atividade:" + a.getId();
    }

    private static String diaMes(LocalDate d) {
        return DIA_MES.format(d);
    }

    private static String nome(Estagio e) {
        Usuario u = e.getEstudante().getUsuario();
        return u == null || u.getNomeCompleto() == null ? "O estagiário" : u.getNomeCompleto();
    }

    private static Long estudante(Estagio e) {
        return id(e.getEstudante().getUsuario());
    }

    /** Quem verifica as entregas: o supervisor; num externo ou interno, o orientador. */
    private static Long acompanhante(Estagio e) {
        if (e.isOrientadorAcompanha()) {
            return e.getOrientador() == null ? null : id(e.getOrientador().getUsuario());
        }
        return e.getSupervisor() == null ? null : id(e.getSupervisor().getUsuario());
    }

    private static String linkAcompanhante(Estagio e) {
        return (e.isOrientadorAcompanha() ? "/orientador/estagios/" : "/supervisor/estagios/") + e.getId();
    }

    private static List<Aviso> semNulos(List<Aviso> avisos) {
        return avisos.stream().filter(a -> a.destinatarioId() != null).toList();
    }

    private static Long id(Usuario u) {
        return u == null ? null : u.getId();
    }
}
