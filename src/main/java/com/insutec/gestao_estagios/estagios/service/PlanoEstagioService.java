package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.dto.AtividadeResponse;
import com.insutec.gestao_estagios.estagios.dto.PlanoRequest;
import com.insutec.gestao_estagios.estagios.entity.Atividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoAtividade;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.PlanoModelo;
import com.insutec.gestao_estagios.estagios.entity.PlanoModeloAtividade;
import com.insutec.gestao_estagios.estagios.eventos.PlanoAlterado;
import com.insutec.gestao_estagios.estagios.repository.AtividadeRepository;
import com.insutec.gestao_estagios.identity.entity.Usuario;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Plano de atividades de um estágio (spec 2026-11-15). Na preparação é livre; depois do início só
 * mudam as atividades por submeter, e retirar uma é cancelá-la com motivo.
 */
@Service
public class PlanoEstagioService {

    static final String SO_POR_SUBMETER = "Só é possível alterar atividades por submeter.";
    static final String FORA_DO_PERIODO = "O prazo está fora do período do estágio.";
    static final String PRAZO_PASSADO = "O prazo deve ser hoje ou depois.";

    private final AcessoEstagio acesso;
    private final AtividadeRepository atividades;
    private final PlanoModeloService modelos;
    private final HistoricoAtividades historico;
    private final UsuarioAtual usuarioAtual;
    private final ApplicationEventPublisher eventos;
    private final Clock relogio;

    public PlanoEstagioService(AcessoEstagio acesso, AtividadeRepository atividades, PlanoModeloService modelos,
                               HistoricoAtividades historico, UsuarioAtual usuarioAtual,
                               ApplicationEventPublisher eventos, Clock relogio) {
        this.acesso = acesso;
        this.atividades = atividades;
        this.modelos = modelos;
        this.historico = historico;
        this.usuarioAtual = usuarioAtual;
        this.eventos = eventos;
        this.relogio = relogio;
    }

    @Transactional(readOnly = true)
    public List<AtividadeResponse> listar(Long estagioId, Authentication autor) {
        return lista(acesso.paraLeitura(estagioId, autor).getId());
    }

    @Transactional
    public List<AtividadeResponse> aplicarModelo(Long estagioId, Long modeloId, Authentication autor) {
        Estagio e = acesso.daEmpresa(estagioId, autor);
        if (e.getEstado() != EstadoEstagio.EM_PREPARACAO) {
            throw new RegraNegocioException("Só é possível aplicar um modelo na preparação.");
        }
        if (e.getDataInicio() == null || e.getDataFim() == null) {
            throw new RegraNegocioException("Defina as datas de início e fim antes de aplicar um modelo.");
        }
        PlanoModelo modelo = modelos.modeloAtivoDaEmpresa(modeloId, autor);
        Usuario quem = usuarioAtual.usuario(autor);
        atividades.apagar(atividades.findByEstagio_IdOrderByPrazoAscOrdemAsc(e.getId()).stream().map(Atividade::getId).toList());
        int ordem = 1;
        for (PlanoModeloAtividade m : modelo.getAtividades()) {
            LocalDate prazo = e.getDataInicio().plusDays(m.getDiaPrazo() - 1L);
            criar(e, ordem++, m.getTitulo(), m.getDescricao(), prazo.isAfter(e.getDataFim()) ? e.getDataFim() : prazo, quem,
                    "Do modelo «" + modelo.getNome() + "».");
        }
        eventos.publishEvent(new PlanoAlterado(e.getId(), quem.getId()));
        return lista(e.getId());
    }

    @Transactional
    public List<AtividadeResponse> gravar(Long estagioId, PlanoRequest r, Authentication autor) {
        Estagio e = acesso.doAutorDoPlano(estagioId, autor);
        boolean preparacao = e.getEstado() == EstadoEstagio.EM_PREPARACAO;
        if (!preparacao && e.getEstado() != EstadoEstagio.EM_CURSO) {
            throw new RegraNegocioException("O estágio já terminou.");
        }
        if (e.getDataInicio() == null || e.getDataFim() == null) {
            throw new RegraNegocioException("Defina as datas de início e fim antes de definir o plano.");
        }
        LocalDate hoje = LocalDate.now(relogio.withZone(RegrasVaga.LUANDA));
        Map<Long, Atividade> existentes = atividades.findByEstagio_IdOrderByPrazoAscOrdemAsc(e.getId()).stream()
                .collect(Collectors.toMap(Atividade::getId, Function.identity()));

        // 1) Validar tudo antes de mexer em qualquer coisa.
        Set<Long> pedidos = new HashSet<>();
        for (PlanoRequest.Item i : r.atividades()) {
            Atividade a = null;
            if (i.id() != null) {
                a = existentes.get(i.id());
                if (a == null || !pedidos.add(i.id())) {
                    throw new RegraNegocioException("Atividade não encontrada neste plano.");
                }
            }
            boolean muda = a == null || mudou(a, i);
            if (a != null && muda && (a.getEstado() != EstadoAtividade.POR_SUBMETER)) {
                throw new RegraNegocioException(SO_POR_SUBMETER);
            }
            boolean prazoNovo = a == null || !a.getPrazo().equals(i.prazo());
            if (prazoNovo && (i.prazo().isBefore(e.getDataInicio()) || i.prazo().isAfter(e.getDataFim()))) {
                throw new RegraNegocioException(FORA_DO_PERIODO);
            }
            if (!preparacao && prazoNovo && i.prazo().isBefore(hoje)) {
                throw new RegraNegocioException(PRAZO_PASSADO);
            }
        }
        List<Atividade> retiradas = existentes.values().stream()
                .filter(a -> !pedidos.contains(a.getId()) && a.getEstado() != EstadoAtividade.CANCELADA)
                .toList();
        if (!preparacao && !retiradas.isEmpty()) {
            if (retiradas.stream().anyMatch(a -> a.getEstado() != EstadoAtividade.POR_SUBMETER)) {
                throw new RegraNegocioException(SO_POR_SUBMETER);
            }
            if (r.motivo() == null || r.motivo().trim().length() < 5) {
                throw new RegraNegocioException("Indique o motivo para cancelar atividades.");
            }
        }

        // 2) Aplicar.
        Usuario quem = usuarioAtual.usuario(autor);
        boolean alterou = false;
        int ordem = 1;
        for (PlanoRequest.Item i : r.atividades()) {
            if (i.id() == null) {
                criar(e, ordem, i.titulo().trim(), vazioParaNull(i.descricao()), i.prazo(), quem, null);
                alterou = true;
            } else {
                Atividade a = existentes.get(i.id());
                if (mudou(a, i)) {
                    if (!a.getPrazo().equals(i.prazo())) {
                        a.setLembreteEnviado(false);
                    }
                    a.setTitulo(i.titulo().trim());
                    a.setDescricao(vazioParaNull(i.descricao()));
                    a.setPrazo(i.prazo());
                    historico.registar(a, "ALTERADA", quem, null);
                    alterou = true;
                }
                if (a.getOrdem() != ordem) {
                    a.setOrdem(ordem);
                }
            }
            ordem++;
        }
        if (preparacao && !retiradas.isEmpty()) {
            atividades.apagar(retiradas.stream().map(Atividade::getId).toList());
        }
        for (Atividade a : retiradas) {
            if (!preparacao) {
                a.setEstado(EstadoAtividade.CANCELADA);
                a.setMotivoCancelamento(r.motivo().trim());
                historico.registar(a, "CANCELADA", quem, r.motivo().trim());
            }
            alterou = true;
        }
        atividades.flush();
        if (alterou) {
            eventos.publishEvent(new PlanoAlterado(e.getId(), quem.getId()));
        }
        return lista(e.getId());
    }

    private void criar(Estagio e, int ordem, String titulo, String descricao, LocalDate prazo, Usuario quem, String detalhe) {
        Atividade a = new Atividade();
        a.setEstagio(e);
        a.setOrdem(ordem);
        a.setTitulo(titulo);
        a.setDescricao(descricao);
        a.setPrazo(prazo);
        a.setEstado(EstadoAtividade.POR_SUBMETER);
        a.setCriadaPor(quem);
        a.setCriadaEm(Instant.now(relogio));
        atividades.save(a);
        historico.registar(a, "CRIADA", quem, detalhe);
    }

    private static boolean mudou(Atividade a, PlanoRequest.Item i) {
        return !a.getTitulo().equals(i.titulo().trim())
                || !Objects.equals(a.getDescricao(), vazioParaNull(i.descricao()))
                || !a.getPrazo().equals(i.prazo());
    }

    private static String vazioParaNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private List<AtividadeResponse> lista(Long estagioId) {
        return atividades.findByEstagio_IdOrderByPrazoAscOrdemAsc(estagioId).stream()
                .map(AtividadeMapper::paraResponse).toList();
    }
}
