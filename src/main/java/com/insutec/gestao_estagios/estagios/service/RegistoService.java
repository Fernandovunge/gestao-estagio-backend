package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.eventos.RegistoAvaliado;
import org.springframework.context.ApplicationEventPublisher;
import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.dto.DevolucaoRequest;
import com.insutec.gestao_estagios.estagios.dto.FaltaRequest;
import com.insutec.gestao_estagios.estagios.entity.Aviso;
import com.insutec.gestao_estagios.estagios.dto.PresencaLocal;
import com.insutec.gestao_estagios.estagios.dto.LoteRequest;
import com.insutec.gestao_estagios.estagios.dto.PorValidarResponse;
import com.insutec.gestao_estagios.estagios.dto.LoteRegistosRequest;
import com.insutec.gestao_estagios.estagios.dto.Ref;
import com.insutec.gestao_estagios.estagios.dto.RegistoRequest;
import com.insutec.gestao_estagios.estagios.dto.RegistoResponse;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.EstadoRegisto;
import com.insutec.gestao_estagios.estagios.entity.EstadoTarefa;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.RegistoDiario;
import com.insutec.gestao_estagios.estagios.entity.Tarefa;
import com.insutec.gestao_estagios.estagios.repository.DiaEspecialRepository;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.estagios.repository.TarefaRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Registo diário do estudante e decisão do supervisor (spec da Fase 4, §3). */
@Service
public class RegistoService {

    private static final LocalDate SEM_INICIO = LocalDate.of(1900, 1, 1);
    private static final LocalDate SEM_FIM = LocalDate.of(2999, 12, 31);

    private final AcessoEstagio acesso;
    private final RegistoDiarioRepository registoRepository;
    private final DiaEspecialRepository diaEspecialRepository;
    private final TarefaRepository tarefaRepository;
    private final UsuarioAtual usuarioAtual;
    private final EstagiosProperties propriedades;
    private final Clock relogio;
    private final ApplicationEventPublisher eventos;

    public RegistoService(AcessoEstagio acesso, RegistoDiarioRepository registoRepository,
                          DiaEspecialRepository diaEspecialRepository, TarefaRepository tarefaRepository,
                          UsuarioAtual usuarioAtual, EstagiosProperties propriedades, Clock relogio,
                          ApplicationEventPublisher eventos) {
        this.eventos = eventos;
        this.acesso = acesso;
        this.registoRepository = registoRepository;
        this.diaEspecialRepository = diaEspecialRepository;
        this.tarefaRepository = tarefaRepository;
        this.usuarioAtual = usuarioAtual;
        this.propriedades = propriedades;
        this.relogio = relogio;
    }

    @Transactional
    public RegistoResponse criar(Long estagioId, RegistoRequest r, Authentication autor) {
        Estagio e = acesso.doEstudante(estagioId, autor);
        LocalDate hoje = hoje();
        LocalDate data = r.data();

        if (e.getEstado() != EstadoEstagio.EM_CURSO && e.getEstado() != EstadoEstagio.CONCLUIDO) {
            throw new RegraNegocioException("O estágio não está em curso.");
        }
        if (e.getInicioEfetivo() == null || data.isBefore(e.getInicioEfetivo()) || data.isAfter(e.getDataFim())) {
            throw new RegraNegocioException("A data está fora do período do estágio.");
        }
        if (data.isAfter(hoje)) {
            throw new RegraNegocioException("Não é possível registar dias futuros.");
        }
        // Fase 5: hoje marca-se com "Cheguei"/"Saí"; o registo à mão é só para dias passados.
        if (data.isEqual(hoje)) {
            throw new RegraNegocioException("Para hoje use a marcação de entrada e saída.");
        }
        if (hoje.isAfter(data.plusDays(propriedades.getPrazoRegistoDias()))) {
            throw new RegraNegocioException("O prazo para registar este dia terminou.");
        }
        if (diaEspecialRepository.findByEstagio_IdAndData(e.getId(), data).isPresent()) {
            throw new RegraNegocioException("Este dia está marcado como dia especial.");
        }
        if (registoRepository.findByEstagio_IdAndData(e.getId(), data).isPresent()) {
            throw new RecursoDuplicadoException("Já existe um registo para este dia.");
        }

        RegistoDiario registo = new RegistoDiario();
        registo.setEstagio(e);
        registo.setData(data);
        preencher(registo, r, e);
        registo.setEstado(EstadoRegisto.SUBMETIDO);
        registo.setAvisos(EnumSet.of(Aviso.SEM_MARCACAO));
        // Só se aceita dentro do prazo; o campo fica para quando os prazos mudarem.
        registo.setNoPrazo(true);
        registo.setSubmetidoEm(Instant.now(relogio));
        try {
            registo = registoRepository.saveAndFlush(registo);
        } catch (DataIntegrityViolationException ex) {
            throw new RecursoDuplicadoException("Já existe um registo para este dia.");
        }
        return paraResponse(registo);
    }

    /** Estudante: enquanto submetido, ou devolvido dentro do prazo de correção. */
    @Transactional
    public RegistoResponse editar(Long registoId, RegistoRequest r, Authentication autor) {
        RegistoDiario registo = registo(registoId, autor, acesso::doEstudante);
        if (registo.getEstado() == EstadoRegisto.VALIDADO) {
            throw new RegraNegocioException("Um registo validado não pode ser alterado.");
        }
        if (registo.getEstado() == EstadoRegisto.FALTA) {
            throw new RegraNegocioException("Um registo marcado como falta não pode ser alterado.");
        }
        if (registo.getEstado() == EstadoRegisto.ABERTO) {
            throw new RegraNegocioException("Feche o dia com a saída.");
        }
        if (registo.getEstado() == EstadoRegisto.DEVOLVIDO && !Instant.now(relogio).isBefore(prazoCorrecao(registo))) {
            throw new RegraNegocioException("O prazo para corrigir este registo terminou.");
        }
        BigDecimal horasMarcadas = registo.getHoras();
        preencher(registo, r, registo.getEstagio());
        // Dia marcado com "Cheguei"/"Saí": as horas vêm do servidor e não se mudam à mão (D4).
        if (registo.getEntradaEm() != null) {
            registo.setHoras(horasMarcadas);
        }
        registo.setEstado(EstadoRegisto.SUBMETIDO);
        registo.setDevolvidoEm(null);
        return paraResponse(registoRepository.save(registo));
    }

    @Transactional(readOnly = true)
    public Page<RegistoResponse> listar(Long estagioId, LocalDate de, LocalDate ate, EstadoRegisto estado,
                                        Pageable pageable, Authentication autor) {
        Estagio e = acesso.paraLeitura(estagioId, autor);
        Pageable pagina = PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), 100),
                Sort.by(Sort.Direction.DESC, "data"));
        boolean verLocalizacao = verLocalizacao(e, autor);
        return registoRepository.pesquisar(e.getId(), de == null ? SEM_INICIO : de, ate == null ? SEM_FIM : ate,
                estado, pagina).map(r -> paraResponse(r, verLocalizacao));
    }

    @Transactional
    public RegistoResponse validar(Long registoId, Authentication autor) {
        RegistoDiario registo = registo(registoId, autor, acesso::doAcompanhante);
        exigirSubmetido(registo);
        validar(registo, autor);
        return paraResponse(registoRepository.save(registo), true);
    }

    /** Supervisor: o estudante não esteve. Definitivo; o dia conta como falta (spec Fase 5, D8). */
    @Transactional
    public RegistoResponse marcarFalta(Long registoId, FaltaRequest f, Authentication autor) {
        RegistoDiario registo = registo(registoId, autor, acesso::doAcompanhante);
        if (registo.getEstado() == EstadoRegisto.VALIDADO) {
            throw new RegraNegocioException("Um registo validado não pode ser marcado como falta.");
        }
        if (registo.getEstado() != EstadoRegisto.ABERTO && registo.getEstado() != EstadoRegisto.SUBMETIDO) {
            throw new RegraNegocioException("Só é possível marcar falta em registos em aberto ou submetidos.");
        }
        registo.setEstado(EstadoRegisto.FALTA);
        registo.setMotivoFalta(f.motivo().trim());
        registo.setDecididoPor(usuarioAtual.usuario(autor));
        registo.setValidadoEm(null);
        RegistoDiario gravado = registoRepository.save(registo);
        eventos.publishEvent(new RegistoAvaliado(registo.getId(), true, registo.getDecididoPor().getId()));
        return paraResponse(gravado, true);
    }

    /** Coordenadas só para o supervisor do estágio, a coordenação e o ADMIN. */
    private boolean verLocalizacao(Estagio e, Authentication autor) {
        return acesso.ehAcompanhante(e, autor) || acesso.ehCoordenacao(e, autor)
                || UsuarioAtual.temPapel(autor, "ADMIN");
    }

    @Transactional
    public RegistoResponse devolver(Long registoId, DevolucaoRequest r, Authentication autor) {
        RegistoDiario registo = registo(registoId, autor, acesso::doAcompanhante);
        exigirSubmetido(registo);
        registo.setEstado(EstadoRegisto.DEVOLVIDO);
        registo.setComentarioDevolucao(r.comentario().trim());
        registo.setDevolvidoEm(Instant.now(relogio));
        registo.setDecididoPor(usuarioAtual.usuario(autor));
        RegistoDiario gravado = registoRepository.save(registo);
        eventos.publishEvent(new RegistoAvaliado(registo.getId(), false, registo.getDecididoPor().getId()));
        return paraResponse(gravado, true);
    }

    /** Tudo ou nada: se algum id não for um registo submetido deste estágio, nenhum é validado. */
    @Transactional
    public List<RegistoResponse> validarLote(Long estagioId, LoteRequest r, Authentication autor) {
        Estagio e = acesso.doAcompanhante(estagioId, autor);
        Map<Long, RegistoDiario> encontrados = registoRepository.findAllById(r.ids()).stream()
                .collect(Collectors.toMap(RegistoDiario::getId, Function.identity()));
        List<Long> invalidos = r.ids().stream().distinct()
                .filter(id -> {
                    RegistoDiario x = encontrados.get(id);
                    return x == null || !x.getEstagio().getId().equals(e.getId())
                            || x.getEstado() != EstadoRegisto.SUBMETIDO;
                })
                .sorted()
                .toList();
        if (!invalidos.isEmpty()) {
            throw new RegraNegocioException("Alguns registos não podem ser validados: "
                    + invalidos.stream().map(String::valueOf).collect(Collectors.joining(", ")) + ".");
        }
        return r.ids().stream().distinct()
                .map(encontrados::get)
                .peek(x -> validar(x, autor))
                .map(registoRepository::save)
                .sorted(Comparator.comparing(RegistoDiario::getData))
                .map(x -> paraResponse(x, true))
                .toList();
    }

    /** Os registos submetidos de todos os estagiários do supervisor (ou dos externos do orientador). */
    @Transactional(readOnly = true)
    public List<PorValidarResponse> porValidar(Authentication autor) {
        Long id = usuarioAtual.id(autor);
        List<RegistoDiario> lista = UsuarioAtual.temPapel(autor, "SUPERVISOR")
                ? registoRepository.findByEstadoAndEstagio_Supervisor_IdOrderByDataAscIdAsc(EstadoRegisto.SUBMETIDO, id)
                : registoRepository.findByEstadoAndEstagio_ExternoTrueAndEstagio_Orientador_IdOrderByDataAscIdAsc(
                        EstadoRegisto.SUBMETIDO, id);
        return lista.stream()
                .sorted(Comparator.comparing(RegistoDiario::getData).thenComparing(r -> nomeEstudante(r.getEstagio())))
                .map(RegistoService::paraFila)
                .toList();
    }

    /** Lote de vários estágios. Tudo ou nada, como o lote por estágio. */
    @Transactional
    public List<RegistoResponse> validarEntreEstagios(LoteRegistosRequest r, Authentication autor) {
        List<Long> ids = r.registoIds().stream().distinct().toList();
        Map<Long, RegistoDiario> encontrados = registoRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(RegistoDiario::getId, Function.identity()));
        List<Long> invalidos = ids.stream()
                .filter(id -> {
                    RegistoDiario x = encontrados.get(id);
                    return x == null || x.getEstado() != EstadoRegisto.SUBMETIDO
                            || !acesso.ehAcompanhante(x.getEstagio(), autor);
                })
                .sorted()
                .toList();
        if (!invalidos.isEmpty()) {
            throw new RegraNegocioException("Alguns registos não podem ser validados: "
                    + invalidos.stream().map(String::valueOf).collect(Collectors.joining(", ")) + ".");
        }
        return ids.stream()
                .map(encontrados::get)
                .peek(x -> validar(x, autor))
                .map(registoRepository::save)
                .sorted(Comparator.comparing(RegistoDiario::getData))
                .map(x -> paraResponse(x, true))
                .toList();
    }

    private static String nomeEstudante(Estagio e) {
        var u = e.getEstudante().getUsuario();
        return u == null || u.getNomeCompleto() == null ? "" : u.getNomeCompleto();
    }

    private static PorValidarResponse paraFila(RegistoDiario r) {
        Estagio e = r.getEstagio();
        return new PorValidarResponse(r.getId(), e.getId(), new Ref(e.getEstudante().getId(), nomeEstudante(e)),
                e.getEstudante().getNumeroEstudante(), r.getData(), r.getEntradaEm(), r.getSaidaEm(), r.getPausaMinutos(),
                r.getHoras(), r.getAvisos().stream().sorted().toList(), r.getAtividades(),
                r.getTarefas().stream().map(t -> t.getTitulo()).sorted().toList(), r.getSubmetidoEm());
    }

    public RegistoResponse paraResponse(RegistoDiario r) {
        return paraResponse(r, false);
    }

    /** verLocalizacao: só o supervisor do estágio, a coordenação e o ADMIN veem as coordenadas. */
    public RegistoResponse paraResponse(RegistoDiario r, boolean verLocalizacao) {
        Estagio e = r.getEstagio();
        boolean diaDeTrabalho = e.getDiasTrabalho() != null && e.getDiasTrabalho().contains(r.getData().getDayOfWeek());
        return new RegistoResponse(r.getId(), r.getData(), r.getAtividades(), r.getHoras(), r.getEstado(),
                r.isNoPrazo(), diaDeTrabalho, r.getComentarioDevolucao(), r.getSubmetidoEm(), r.getDevolvidoEm(),
                r.getValidadoEm(), r.getEstado() == EstadoRegisto.DEVOLVIDO ? prazoCorrecao(r) : null,
                r.getTarefas().stream()
                        .sorted(Comparator.comparing(Tarefa::getId))
                        .map(t -> new Ref(t.getId(), t.getTitulo()))
                        .toList(),
                r.getEntradaEm(), r.getSaidaEm(), r.getHoraEntradaPrevista(), r.getHoraSaidaPrevista(),
                r.getAvisos() == null ? List.of() : List.copyOf(r.getAvisos()),
                r.getMotivoFalta(),
                verLocalizacao && r.getEntradaEm() != null
                        ? new PresencaLocal(r.getEntradaLatitude(), r.getEntradaLongitude(), r.getEntradaDistanciaMetros())
                        : null,
                verLocalizacao && r.getSaidaEm() != null
                        ? new PresencaLocal(r.getSaidaLatitude(), r.getSaidaLongitude(), r.getSaidaDistanciaMetros())
                        : null);
    }

    private void preencher(RegistoDiario registo, RegistoRequest r, Estagio e) {
        BigDecimal dobro = r.horas().multiply(BigDecimal.valueOf(2));
        if (dobro.stripTrailingZeros().scale() > 0) {
            throw new RegraNegocioException("As horas devem ser em meias horas.");
        }
        registo.setAtividades(r.atividades().trim());
        registo.setHoras(r.horas());
        registo.setTarefas(tarefas(r.tarefaIds(), e, registo));
    }

    /**
     * Só tarefas abertas deste estágio, ou as que já estavam ligadas a este registo.
     * As ligações a tarefas já fechadas (concluídas ou canceladas) mantêm-se sempre.
     */
    Set<Tarefa> tarefas(List<Long> ids, Estagio e, RegistoDiario registo) {
        Set<Tarefa> fechadas = registo.getTarefas().stream()
                .filter(t -> t.getEstado() != EstadoTarefa.ABERTA)
                .collect(Collectors.toCollection(HashSet::new));
        if (ids == null || ids.isEmpty()) {
            return fechadas;
        }
        List<Long> distintos = ids.stream().distinct().toList();
        List<Tarefa> tarefas = tarefaRepository.findAllById(distintos);
        boolean validas = tarefas.size() == distintos.size() && tarefas.stream().allMatch(t ->
                t.getEstagio().getId().equals(e.getId())
                        && (t.getEstado() == EstadoTarefa.ABERTA || registo.getTarefas().contains(t)));
        if (!validas) {
            throw new RegraNegocioException("Só pode ligar tarefas abertas deste estágio.");
        }
        fechadas.addAll(tarefas);
        return fechadas;
    }

    private void validar(RegistoDiario registo, Authentication autor) {
        registo.setEstado(EstadoRegisto.VALIDADO);
        registo.setValidadoEm(Instant.now(relogio));
        registo.setDecididoPor(usuarioAtual.usuario(autor));
    }

    private static void exigirSubmetido(RegistoDiario registo) {
        if (registo.getEstado() != EstadoRegisto.SUBMETIDO) {
            throw new RegraNegocioException("Só é possível decidir registos submetidos.");
        }
    }

    /** O registo, verificando o acesso ao seu estágio; fora do alcance dá 404 do registo. */
    private RegistoDiario registo(Long registoId, Authentication autor,
                                  BiFunction<Long, Authentication, Estagio> acessoAoEstagio) {
        RegistoDiario registo = registoRepository.findById(registoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Registo não encontrado."));
        try {
            acessoAoEstagio.apply(registo.getEstagio().getId(), autor);
        } catch (RecursoNaoEncontradoException ex) {
            throw new RecursoNaoEncontradoException("Registo não encontrado.");
        }
        return registo;
    }

    private Instant prazoCorrecao(RegistoDiario r) {
        return r.getDevolvidoEm().plus(Duration.ofDays(propriedades.getPrazoCorrecaoDias()));
    }

    private LocalDate hoje() {
        return LocalDate.now(relogio.withZone(RegrasVaga.LUANDA));
    }
}
