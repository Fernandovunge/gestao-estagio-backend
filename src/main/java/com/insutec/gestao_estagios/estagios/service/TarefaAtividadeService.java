package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.dto.AtividadeDetalheResponse;
import com.insutec.gestao_estagios.estagios.dto.TarefaFeitaResponse;
import com.insutec.gestao_estagios.estagios.dto.TarefaRequest;
import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.AtividadeTarefa;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.eventos.PlanoAlterado;
import com.insutec.gestao_estagios.estagios.repository.AtividadeRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.function.Function;

/**
 * Tarefas (passos) de uma atividade — spec 2026-11-16 §5. O supervisor (orientador num externo) e a empresa
 * criam-nas e ajustam-nas, com justificação depois de o plano estar formalizado; o estagiário marca-as como feitas,
 * o que dá o progresso e passa a atividade a "Em execução". Só em atividades ainda não entregues.
 */
@Service
public class TarefaAtividadeService {

    static final String JA_ENTREGUE = "Esta atividade já foi entregue.";
    static final String FECHADA = "Esta atividade já não está aberta.";
    static final String NAO_ENCONTRADA = "Tarefa não encontrada.";

    private final AtividadeRepository atividades;
    private final AcessoEstagio acesso;
    private final PlanoEstagioService plano;
    private final SubmissaoAtividadeService submissoes;
    private final HistoricoAtividades historico;
    private final UsuarioAtual usuarioAtual;
    private final ApplicationEventPublisher eventos;
    private final Clock relogio;

    public TarefaAtividadeService(AtividadeRepository atividades, AcessoEstagio acesso, PlanoEstagioService plano,
                                  SubmissaoAtividadeService submissoes, HistoricoAtividades historico,
                                  UsuarioAtual usuarioAtual, ApplicationEventPublisher eventos, Clock relogio) {
        this.atividades = atividades;
        this.acesso = acesso;
        this.plano = plano;
        this.submissoes = submissoes;
        this.historico = historico;
        this.usuarioAtual = usuarioAtual;
        this.eventos = eventos;
        this.relogio = relogio;
    }

    static final int INTERVALO_MAXIMO_DIAS = 100;

    // ---------- Diário: tarefas feitas em cada dia ----------

    /**
     * Tarefas marcadas como feitas entre {@code de} e {@code ate} (inclusive, dias de Luanda), para o diário mostrar
     * o que o estagiário fez no plano em cada dia. Quem lê o estágio vê-as; o estagiário só depois do início.
     */
    @Transactional(readOnly = true)
    public List<TarefaFeitaResponse> feitasEntre(Long estagioId, LocalDate de, LocalDate ate, Authentication autor) {
        Estagio e = acesso.paraLeitura(estagioId, autor);
        if (ate.isBefore(de)) {
            throw new RegraNegocioException("A data final tem de ser igual ou posterior à inicial.");
        }
        if (ChronoUnit.DAYS.between(de, ate) >= INTERVALO_MAXIMO_DIAS) {
            throw new RegraNegocioException("O intervalo não pode passar de " + INTERVALO_MAXIMO_DIAS + " dias.");
        }
        if (acesso.planoOcultoAoEstudante(e, autor)) {
            return List.of();
        }
        Instant inicio = de.atStartOfDay(RegrasVaga.LUANDA).toInstant();
        Instant fim = ate.plusDays(1).atStartOfDay(RegrasVaga.LUANDA).toInstant();
        return atividades.tarefasFeitasEntre(e.getId(), inicio, fim).stream()
                .map(t -> new TarefaFeitaResponse(t.getFeitaEm().atZone(RegrasVaga.LUANDA).toLocalDate(),
                        t.getAtividade().getId(), t.getAtividade().getCodigo(), t.getAtividade().getTitulo(),
                        t.getId(), t.getTitulo(), t.getFeitaEm()))
                .toList();
    }

    // ---------- Quem detalha o plano ----------

    @Transactional
    public AtividadeDetalheResponse criar(Long atividadeId, TarefaRequest r, Authentication autor) {
        return comoEditor(atividadeId, r.justificacao(), autor, (a, quem, justificacao) -> {
            AtividadeTarefa t = new AtividadeTarefa();
            t.setAtividade(a);
            t.setOrdem(a.getTarefas().size() + 1);
            t.setTitulo(r.titulo().trim());
            t.setCriadaPor(quem);
            t.setCriadaEm(Instant.now(relogio));
            a.getTarefas().add(t);
            historico.registar(a, "TAREFA_CRIADA", quem, detalhe(t.getTitulo(), justificacao));
        });
    }

    @Transactional
    public AtividadeDetalheResponse editar(Long atividadeId, Long tarefaId, TarefaRequest r, Authentication autor) {
        return comoEditor(atividadeId, r.justificacao(), autor, (a, quem, justificacao) -> {
            AtividadeTarefa t = tarefa(a, tarefaId);
            if (!t.getTitulo().equals(r.titulo().trim())) {
                historico.registar(a, "TAREFA_ALTERADA", quem,
                        detalhe("«" + t.getTitulo() + "» → «" + r.titulo().trim() + "»", justificacao));
                t.setTitulo(r.titulo().trim());
            }
        });
    }

    @Transactional
    public AtividadeDetalheResponse apagar(Long atividadeId, Long tarefaId, String justificacao, Authentication autor) {
        return comoEditor(atividadeId, justificacao, autor, (a, quem, j) -> {
            AtividadeTarefa t = tarefa(a, tarefaId);
            a.getTarefas().remove(t);
            renumerar(a);
            historico.registar(a, "TAREFA_APAGADA", quem, detalhe(t.getTitulo(), j));
        });
    }

    @Transactional
    public AtividadeDetalheResponse ordenar(Long atividadeId, List<Long> ids, String justificacao, Authentication autor) {
        return comoEditor(atividadeId, justificacao, autor, (a, quem, j) -> {
            if (ids.size() != a.getTarefas().size() || !new HashSet<>(ids).equals(
                    new HashSet<>(a.getTarefas().stream().map(AtividadeTarefa::getId).toList()))) {
                throw new RegraNegocioException("Indique todas as tarefas da atividade, uma vez cada.");
            }
            var porId = a.getTarefas().stream().collect(java.util.stream.Collectors.toMap(AtividadeTarefa::getId, Function.identity()));
            for (int i = 0; i < ids.size(); i++) {
                porId.get(ids.get(i)).setOrdem(i + 1);
            }
            a.getTarefas().sort(java.util.Comparator.comparingInt(AtividadeTarefa::getOrdem));
            historico.registar(a, "TAREFAS_ORDENADAS", quem, j);
        });
    }

    private interface Alteracao {
        void aplicar(Atividade a, Usuario quem, String justificacao);
    }

    private AtividadeDetalheResponse comoEditor(Long atividadeId, String justificacaoPedida, Authentication autor,
                                                Alteracao alteracao) {
        Atividade a = atividade(atividadeId);
        Estagio e = comAcesso(() -> acesso.doEditorDoPlano(a.getEstagio().getId(), autor));
        PlanoEstagioService.exigirEmAndamento(e);
        exigirAberta(a);
        String justificacao = PlanoEstagioService.exigirJustificacao(plano.planoDe(e), justificacaoPedida);
        Usuario quem = usuarioAtual.usuario(autor);
        alteracao.aplicar(a, quem, justificacao);
        atividades.flush();
        eventos.publishEvent(new PlanoAlterado(e.getId(), quem.getId()));
        return submissoes.detalhe(a);
    }

    // ---------- Estagiário ----------

    @Transactional
    public AtividadeDetalheResponse marcar(Long atividadeId, Long tarefaId, boolean feita, Authentication autor) {
        Atividade a = doEstudante(atividadeId, autor);
        AtividadeTarefa t = tarefa(a, tarefaId);
        Usuario quem = usuarioAtual.usuario(autor);
        if (t.isFeita() != feita) {
            t.setFeita(feita);
            t.setFeitaEm(feita ? Instant.now(relogio) : null);
            historico.registar(a, feita ? "TAREFA_FEITA" : "TAREFA_DESFEITA", quem, t.getTitulo());
        }
        if (feita) {
            iniciar(a, quem);
        }
        atividades.flush();
        return submissoes.detalhe(a);
    }

    @Transactional
    public AtividadeDetalheResponse comecar(Long atividadeId, Authentication autor) {
        Atividade a = doEstudante(atividadeId, autor);
        if (a.getEstado() != EstadoAtividade.POR_SUBMETER) {
            throw new RegraNegocioException("Esta atividade já foi começada.");
        }
        iniciar(a, usuarioAtual.usuario(autor));
        atividades.flush();
        return submissoes.detalhe(a);
    }

    /** Pendente → Em execução, na primeira vez (não volta atrás ao desmarcar). */
    private void iniciar(Atividade a, Usuario quem) {
        if (a.getIniciadaEm() == null) {
            a.setIniciadaEm(Instant.now(relogio));
        }
        if (a.getEstado() == EstadoAtividade.POR_SUBMETER) {
            a.setEstado(EstadoAtividade.EM_EXECUCAO);
            historico.registar(a, "INICIADA", quem, null);
        }
    }

    private Atividade doEstudante(Long atividadeId, Authentication autor) {
        Atividade a = atividade(atividadeId);
        Estagio e = comAcesso(() -> acesso.doEstudante(a.getEstagio().getId(), autor));
        if (AcessoEstagio.antesDoInicio(e)) {
            // O plano ainda é interno da empresa: para o estudante, a atividade não existe (spec 2026-11-20).
            throw new RecursoNaoEncontradoException(SubmissaoAtividadeService.NAO_ENCONTRADA);
        }
        SemAcompanhamento.exigirAcompanhamento(e);
        if (e.getEstado() != EstadoEstagio.EM_CURSO && e.getEstado() != EstadoEstagio.CONCLUIDO) {
            throw new RegraNegocioException("O estágio não está em curso.");
        }
        exigirAberta(a);
        return a;
    }

    // ---------- Comum ----------

    private Atividade atividade(Long id) {
        return atividades.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException(SubmissaoAtividadeService.NAO_ENCONTRADA));
    }

    /** Fora do alcance de quem pede, a atividade "não existe" (como nas outras rotas). */
    private static Estagio comAcesso(java.util.function.Supplier<Estagio> acesso) {
        try {
            return acesso.get();
        } catch (RecursoNaoEncontradoException ex) {
            throw new RecursoNaoEncontradoException(SubmissaoAtividadeService.NAO_ENCONTRADA);
        }
    }

    private static void exigirAberta(Atividade a) {
        if (EstadoAtividade.ABERTOS.contains(a.getEstado())) {
            return;
        }
        boolean entregue = a.getEstado() == EstadoAtividade.SUBMETIDA || a.getEstado() == EstadoAtividade.VALIDADA
                || a.getEstado() == EstadoAtividade.REJEITADA;
        throw new RegraNegocioException(entregue ? JA_ENTREGUE : FECHADA);
    }

    private static AtividadeTarefa tarefa(Atividade a, Long tarefaId) {
        return a.getTarefas().stream().filter(t -> t.getId().equals(tarefaId)).findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException(NAO_ENCONTRADA));
    }

    private static void renumerar(Atividade a) {
        for (int i = 0; i < a.getTarefas().size(); i++) {
            a.getTarefas().get(i).setOrdem(i + 1);
        }
    }

    private static String detalhe(String texto, String justificacao) {
        return justificacao == null ? texto : texto + " — " + justificacao;
    }
}
