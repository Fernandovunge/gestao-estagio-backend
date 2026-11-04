package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.eventos.TarefaAtribuida;
import org.springframework.context.ApplicationEventPublisher;
import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.dto.HistoricoTarefaResponse;
import com.insutec.gestao_estagios.estagios.dto.MotivoCurtoRequest;
import com.insutec.gestao_estagios.estagios.dto.Ref;
import com.insutec.gestao_estagios.estagios.dto.TarefaDetalheResponse;
import com.insutec.gestao_estagios.estagios.dto.TarefaRequest;
import com.insutec.gestao_estagios.estagios.dto.TarefaResponse;
import com.insutec.gestao_estagios.estagios.entity.EstadoTarefa;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.HistoricoTarefa;
import com.insutec.gestao_estagios.estagios.entity.Tarefa;
import com.insutec.gestao_estagios.estagios.repository.HistoricoTarefaRepository;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.estagios.repository.TarefaRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.function.BiFunction;

/**
 * Tarefas do supervisor com conclusão por silêncio (spec da Fase 4, §5):
 * o estudante conclui e fica concluída logo; o supervisor pode reabrir
 * durante alguns dias.
 */
@Service
public class TarefaService {

    static final String TERMINOU = "O estágio já terminou.";
    static final String NAO_ENCONTRADA = "Tarefa não encontrada.";

    private final AcessoEstagio acesso;
    private final TarefaRepository tarefaRepository;
    private final HistoricoTarefaRepository historicoRepository;
    private final RegistoDiarioRepository registoRepository;
    private final RegistoService registoService;
    private final UsuarioAtual usuarioAtual;
    private final EstagiosProperties propriedades;
    private final Clock relogio;
    private final ApplicationEventPublisher eventos;

    public TarefaService(AcessoEstagio acesso, TarefaRepository tarefaRepository,
                         HistoricoTarefaRepository historicoRepository, RegistoDiarioRepository registoRepository,
                         RegistoService registoService, UsuarioAtual usuarioAtual,
                         EstagiosProperties propriedades, Clock relogio, ApplicationEventPublisher eventos) {
        this.eventos = eventos;
        this.acesso = acesso;
        this.tarefaRepository = tarefaRepository;
        this.historicoRepository = historicoRepository;
        this.registoRepository = registoRepository;
        this.registoService = registoService;
        this.usuarioAtual = usuarioAtual;
        this.propriedades = propriedades;
        this.relogio = relogio;
    }

    @Transactional
    public TarefaResponse criar(Long estagioId, TarefaRequest r, Authentication autor) {
        Estagio e = acesso.doAcompanhante(estagioId, autor);
        exigirAtivo(e);
        exigirDataValida(r.dataPrevista());
        Tarefa t = new Tarefa();
        t.setEstagio(e);
        preencher(t, r);
        t.setEstado(EstadoTarefa.ABERTA);
        t.setCriadoPor(usuarioAtual.usuario(autor));
        t.setCriadoEm(Instant.now(relogio));
        t = tarefaRepository.save(t);
        historico(t, "CRIADA", t.getCriadoPor(), null);
        eventos.publishEvent(new TarefaAtribuida(t.getId(), false, t.getCriadoPor().getId()));
        return paraResponse(t);
    }

    @Transactional
    public TarefaResponse editar(Long tarefaId, TarefaRequest r, Authentication autor) {
        Tarefa t = tarefa(tarefaId, autor, acesso::doAcompanhante);
        exigirAtivo(t.getEstagio());
        if (t.getEstado() != EstadoTarefa.ABERTA) {
            throw new RegraNegocioException("Só é possível alterar tarefas abertas.");
        }
        exigirDataValida(r.dataPrevista());
        preencher(t, r);
        return paraResponse(tarefaRepository.save(t));
    }

    @Transactional(readOnly = true)
    public List<TarefaResponse> listar(Long estagioId, EstadoTarefa estado, Authentication autor) {
        Estagio e = acesso.paraLeitura(estagioId, autor);
        List<Tarefa> tarefas = estado == null
                ? tarefaRepository.findByEstagio_IdOrderByDataPrevista(e.getId())
                : tarefaRepository.findByEstagio_IdAndEstado(e.getId(), estado);
        return tarefas.stream().map(this::paraResponse).toList();
    }

    @Transactional(readOnly = true)
    public TarefaDetalheResponse detalhe(Long tarefaId, Authentication autor) {
        Tarefa t = tarefa(tarefaId, autor, acesso::paraLeitura);
        return new TarefaDetalheResponse(
                paraResponse(t),
                registoRepository.findByTarefas_IdOrderByDataDesc(t.getId()).stream()
                        .map(registoService::paraResponse).toList(),
                historicoRepository.findByTarefa_IdOrderByCriadoEmAscIdAsc(t.getId()).stream()
                        .map(h -> new HistoricoTarefaResponse(h.getEvento(), Ref.de(h.getAutor()), h.getDetalhe(),
                                h.getCriadoEm()))
                        .toList());
    }

    /** Estudante (o supervisor pode reabrir) ou supervisor (definitiva). */
    @Transactional
    public TarefaResponse concluir(Long tarefaId, Authentication autor) {
        Tarefa t = tarefa(tarefaId, autor, acesso::paraLeitura);
        Estagio e = t.getEstagio();
        boolean estudante = acesso.ehEstudante(e, autor);
        if (!estudante && !acesso.ehAcompanhante(e, autor)) {
            throw new RecursoNaoEncontradoException(NAO_ENCONTRADA);
        }
        exigirAtivoOuReaberta(t);
        exigirAberta(t);

        Instant agora = Instant.now(relogio);
        Instant fimDoDiaPrevisto = t.getDataPrevista().plusDays(1).atStartOfDay(RegrasVaga.LUANDA).toInstant();
        Usuario quem = usuarioAtual.usuario(autor);
        t.setEstado(EstadoTarefa.CONCLUIDA);
        t.setConcluidaEm(agora);
        t.setConcluidaPor(quem);
        t.setConclusaoPeloEstudante(estudante);
        t.setNoPrazo(agora.isBefore(fimDoDiaPrevisto));
        historico(t, "CONCLUIDA", quem, null);
        return paraResponse(tarefaRepository.save(t));
    }

    /** Supervisor, só para conclusões do estudante e dentro do prazo. Possível mesmo com o estágio terminado. */
    @Transactional
    public TarefaResponse reabrir(Long tarefaId, MotivoCurtoRequest r, Authentication autor) {
        Tarefa t = tarefa(tarefaId, autor, acesso::doAcompanhante);
        Instant limite = podeReabrirAte(t);
        if (limite == null || !Instant.now(relogio).isBefore(limite)) {
            throw new RegraNegocioException("Só é possível reabrir tarefas concluídas pelo estudante há menos de "
                    + propriedades.getPrazoReabrirTarefaDias() + " dias.");
        }
        t.setEstado(EstadoTarefa.ABERTA);
        t.setReaberturas(t.getReaberturas() + 1);
        t.setConcluidaEm(null);
        t.setConcluidaPor(null);
        t.setNoPrazo(null);
        t.setConclusaoPeloEstudante(false);
        Usuario quem = usuarioAtual.usuario(autor);
        historico(t, "REABERTA", quem, r.motivo().trim());
        Tarefa gravada = tarefaRepository.save(t);
        eventos.publishEvent(new TarefaAtribuida(t.getId(), true, quem.getId()));
        return paraResponse(gravada);
    }

    @Transactional
    public TarefaResponse cancelar(Long tarefaId, MotivoCurtoRequest r, Authentication autor) {
        Tarefa t = tarefa(tarefaId, autor, acesso::doAcompanhante);
        exigirAtivoOuReaberta(t);
        exigirAberta(t);
        t.setEstado(EstadoTarefa.CANCELADA);
        t.setMotivoCancelamento(r.motivo().trim());
        historico(t, "CANCELADA", usuarioAtual.usuario(autor), t.getMotivoCancelamento());
        return paraResponse(tarefaRepository.save(t));
    }

    public TarefaResponse paraResponse(Tarefa t) {
        return new TarefaResponse(t.getId(), t.getTitulo(), t.getDescricao(), t.getDataPrevista(), t.getEstado(),
                t.getConcluidaEm(), Ref.de(t.getConcluidaPor()), t.getNoPrazo(), t.getReaberturas(),
                t.getMotivoCancelamento(), podeReabrirAte(t));
    }

    private Instant podeReabrirAte(Tarefa t) {
        if (t.getEstado() != EstadoTarefa.CONCLUIDA || !t.isConclusaoPeloEstudante() || t.getConcluidaEm() == null) {
            return null;
        }
        return t.getConcluidaEm().plus(Duration.ofDays(propriedades.getPrazoReabrirTarefaDias()));
    }

    private void preencher(Tarefa t, TarefaRequest r) {
        t.setTitulo(r.titulo().trim());
        t.setDescricao(r.descricao() == null || r.descricao().isBlank() ? null : r.descricao().trim());
        t.setDataPrevista(r.dataPrevista());
    }

    private void historico(Tarefa t, String evento, Usuario autor, String detalhe) {
        HistoricoTarefa h = new HistoricoTarefa();
        h.setTarefa(t);
        h.setEvento(evento);
        h.setAutor(autor);
        h.setDetalhe(detalhe);
        h.setCriadoEm(Instant.now(relogio));
        historicoRepository.save(h);
    }

    /** A tarefa, verificando o acesso ao seu estágio; fora do alcance dá 404 da tarefa. */
    private Tarefa tarefa(Long tarefaId, Authentication autor, BiFunction<Long, Authentication, Estagio> acessoAoEstagio) {
        Tarefa t = tarefaRepository.findById(tarefaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException(NAO_ENCONTRADA));
        try {
            acessoAoEstagio.apply(t.getEstagio().getId(), autor);
        } catch (RecursoNaoEncontradoException ex) {
            throw new RecursoNaoEncontradoException(NAO_ENCONTRADA);
        }
        return t;
    }

    private void exigirDataValida(LocalDate prevista) {
        if (prevista.isBefore(LocalDate.now(relogio.withZone(RegrasVaga.LUANDA)))) {
            throw new RegraNegocioException("A data prevista não pode ser anterior a hoje.");
        }
    }

    private static void exigirAberta(Tarefa t) {
        if (t.getEstado() != EstadoTarefa.ABERTA) {
            throw new RegraNegocioException("A tarefa não está aberta.");
        }
    }

    /**
     * Com o estágio terminado só se fecha (conclui ou cancela) uma tarefa que
     * o supervisor reabriu; senão ficaria aberta para sempre.
     */
    private static void exigirAtivoOuReaberta(Tarefa t) {
        if (t.getReaberturas() == 0) {
            exigirAtivo(t.getEstagio());
        }
    }

    private static void exigirAtivo(Estagio e) {
        if (e.getEstado().finalizado()) {
            throw new RegraNegocioException(TERMINOU);
        }
    }
}
