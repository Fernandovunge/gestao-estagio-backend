package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.identity.entity.Usuario;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import java.util.stream.Collectors;
import com.insutec.gestao_estagios.estagios.dto.HorarioRequest;
import com.insutec.gestao_estagios.estagios.entity.LocalEstagio;
import com.insutec.gestao_estagios.estagios.entity.Modalidade;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.Set;
import com.insutec.gestao_estagios.estagios.dto.DataFimRequest;
import com.insutec.gestao_estagios.estagios.dto.EstagioResponse;
import com.insutec.gestao_estagios.estagios.dto.OrientadorRequest;
import com.insutec.gestao_estagios.estagios.dto.AcompanhamentoRequest;
import com.insutec.gestao_estagios.estagios.dto.HorarioEstagio;
import com.insutec.gestao_estagios.estagios.dto.PreparacaoRequest;
import com.insutec.gestao_estagios.estagios.dto.SupervisorRequest;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.EventoEstagio;
import com.insutec.gestao_estagios.estagios.entity.OrigemEstagio;
import com.insutec.gestao_estagios.orientadores.entity.Orientador;
import com.insutec.gestao_estagios.orientadores.repository.OrientadorRepository;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.supervisores.entity.Supervisor;
import com.insutec.gestao_estagios.supervisores.repository.SupervisorRepository;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.HashSet;

/** Preparação do estágio e alterações durante o estágio (spec da Fase 4, §2). */
@Service
public class EstagioService {

    static final String ESTADO_INVALIDO = "Esta alteração não é possível no estado atual do estágio.";

    private final AcessoEstagio acesso;
    private final SupervisorRepository supervisorRepository;
    private final OrientadorRepository orientadorRepository;
    private final HistoricoEstagios historico;
    private final ConsultaEstagioService consulta;
    private final UsuarioAtual usuarioAtual;
    private final PreparacaoEstagio preparacao;
    private final PlanoEstagioService planoEstagio;
    private final RecalculoPrazos recalculo;
    private final Clock relogio;

    public EstagioService(AcessoEstagio acesso, SupervisorRepository supervisorRepository,
                          OrientadorRepository orientadorRepository, HistoricoEstagios historico,
                          ConsultaEstagioService consulta, UsuarioAtual usuarioAtual,
                          PreparacaoEstagio preparacao, PlanoEstagioService planoEstagio, RecalculoPrazos recalculo,
                          Clock relogio) {
        this.planoEstagio = planoEstagio;
        this.recalculo = recalculo;
        this.acesso = acesso;
        this.supervisorRepository = supervisorRepository;
        this.orientadorRepository = orientadorRepository;
        this.historico = historico;
        this.consulta = consulta;
        this.usuarioAtual = usuarioAtual;
        this.preparacao = preparacao;
        this.relogio = relogio;
    }

    /** Empresa: supervisor, datas e horário. Só em preparação; pode repetir-se. */
    @Transactional
    public EstagioResponse preparar(Long id, PreparacaoRequest r, Authentication autor) {
        Estagio e = acesso.daEmpresa(id, autor);
        if (e.getEstado() != EstadoEstagio.EM_PREPARACAO) {
            throw new RegraNegocioException("Só é possível preparar um estágio em preparação.");
        }
        Supervisor supervisor = supervisorDaEmpresa(e, r.supervisorId());
        PreparacaoEstagio.Horario horario = preparacao.validar(HorarioEstagio.de(r));
        LocalDate confirmacao = LocalDate.ofInstant(e.getConfirmadoEm(), RegrasVaga.LUANDA);
        if (r.dataInicio().isBefore(confirmacao)) {
            throw new RegraNegocioException("A data de início não pode ser anterior à confirmação da candidatura.");
        }

        e.setSupervisor(supervisor);
        boolean semDatas = e.getDataInicio() == null || e.getDataFim() == null;
        preparacao.aplicar(e, horario);
        Usuario quem = usuarioAtual.usuario(autor);
        historico.registar(e, EventoEstagio.PREPARADO, OrigemEstagio.EMPRESA, quem, null);
        // Primeira vez com datas: entra o Plano Base da vaga, se a empresa ainda não pôs atividades (spec 2026-11-16).
        if (semDatas) {
            planoEstagio.aplicarPlanoBaseSePossivel(e, quem);
        }
        return consulta.paraResponse(e, autor);
    }

    /**
     * Estágio externo: o orientador confirma o horário que a empresa definiu (informado pelo estudante),
     * corrigindo-o se for preciso. Sem esta confirmação o estágio não começa.
     */
    @Transactional
    public EstagioResponse confirmarHorario(Long id, HorarioEstagio correcoes, Authentication autor) {
        Estagio e = doOrientadorDoExterno(id, autor);
        if (e.getEstado() != EstadoEstagio.EM_PREPARACAO) {
            throw new RegraNegocioException(ESTADO_INVALIDO);
        }
        if (correcoes != null) {
            PreparacaoEstagio.Horario h = preparacao.validar(correcoes);
            exigirSemChoqueComAcompanhamento(e, h.dias(), h.entrada(), h.saida());
            preparacao.aplicar(e, h);
        }
        e.setHorarioConfirmadoEm(java.time.Instant.now(relogio));
        historico.registar(e, EventoEstagio.PREPARADO, OrigemEstagio.ORIENTADOR, usuarioAtual.usuario(autor),
                "Horário confirmado: " + horario(e.getHoraEntrada(), e.getHoraSaida()));
        return consulta.paraResponse(e, autor);
    }

    /** Estágio externo: dias e horas do acompanhamento do orientador, fora do horário na empresa. */
    @Transactional
    public EstagioResponse definirAcompanhamento(Long id, AcompanhamentoRequest r, Authentication autor) {
        Estagio e = doOrientadorDoExterno(id, autor);
        if (e.getEstado().finalizado()) {
            throw new RegraNegocioException(ESTADO_INVALIDO);
        }
        if (!r.fim().isAfter(r.inicio())) {
            throw new RegraNegocioException("O fim do acompanhamento tem de ser depois do início.");
        }
        EnumSet<DayOfWeek> dias = EnumSet.copyOf(r.dias());
        if (coincide(e.getDiasTrabalho(), e.getHoraEntrada(), e.getHoraSaida(), dias, r.inicio(), r.fim())) {
            throw new RegraNegocioException(CHOQUE_ACOMPANHAMENTO);
        }
        e.setAcompanhamento(dias.stream().map(DayOfWeek::name).collect(Collectors.joining(","))
                + " " + r.inicio() + "-" + r.fim());
        historico.registar(e, EventoEstagio.ACOMPANHAMENTO_DEFINIDO, OrigemEstagio.ORIENTADOR, usuarioAtual.usuario(autor),
                e.getAcompanhamento());
        return consulta.paraResponse(e, autor);
    }

    static final String CHOQUE_ACOMPANHAMENTO = "O acompanhamento não pode coincidir com o horário na empresa.";

    /** Algum dia nos dois e as horas sobrepõem-se (tocar só na fronteira não conta). */
    static boolean coincide(Set<DayOfWeek> diasTrabalho, LocalTime entrada, LocalTime saida,
                            Set<DayOfWeek> diasAcompanhamento, LocalTime inicio, LocalTime fim) {
        return entrada != null && saida != null && diasTrabalho != null
                && diasAcompanhamento.stream().anyMatch(diasTrabalho::contains)
                && inicio.isBefore(saida) && fim.isAfter(entrada);
    }

    /** Ao mudar o horário de um externo, o acompanhamento já marcado continua fora dele. */
    private static void exigirSemChoqueComAcompanhamento(Estagio e, Set<DayOfWeek> dias, LocalTime entrada,
                                                         LocalTime saida) {
        String a = e.getAcompanhamento();
        if (!e.isExterno() || a == null || a.isBlank()) {
            return;
        }
        String[] partes = a.split(" ");
        Set<DayOfWeek> diasA = EnumSet.noneOf(DayOfWeek.class);
        for (String d : partes[0].split(",")) {
            diasA.add(DayOfWeek.valueOf(d));
        }
        String[] horas = partes[1].split("-");
        if (coincide(dias, entrada, saida, diasA, LocalTime.parse(horas[0]), LocalTime.parse(horas[1]))) {
            throw new RegraNegocioException(CHOQUE_ACOMPANHAMENTO);
        }
    }

    /** O orientador do estágio, e só num estágio externo (senão 404). */
    /** O orientador de um externo ou interno (faz o papel da empresa); nos outros, o estágio "não existe". */
    private Estagio doOrientadorQueAcompanha(Long id, Authentication autor) {
        Estagio e = acesso.doOrientador(id, autor);
        if (!e.isOrientadorAcompanha()) {
            throw new RecursoNaoEncontradoException("Estágio não encontrado.");
        }
        return e;
    }

    /** Só no externo: confirmar o horário da empresa e as sessões de acompanhamento (o interno não as tem). */
    private Estagio doOrientadorDoExterno(Long id, Authentication autor) {
        Estagio e = acesso.doOrientador(id, autor);
        if (!e.isExterno()) {
            throw new RecursoNaoEncontradoException("Estágio não encontrado.");
        }
        return e;
    }

    /**
     * Empresa ou supervisor (no interno, o professor-orientador), durante o estágio; no interno também em preparação.
     * Vale para os dias seguintes (o dia em curso já copiou o horário). No interno, os prazos calculados acompanham.
     */
    @Transactional
    public EstagioResponse alterarHorario(Long id, HorarioRequest r, Authentication autor) {
        Estagio e = acesso.daEmpresaOuSupervisor(id, autor);
        if (!(e.isInterno() && e.getEstado() == EstadoEstagio.EM_PREPARACAO)) {
            exigirEmCurso(e);
        }
        BigDecimal antesPorDia = e.getHoraEntrada() == null ? null
                : PrazosPorHoras.horasPorDia(e.getHoraEntrada(), e.getHoraSaida(), e.getPausaMinutos() == null ? 0 : e.getPausaMinutos());
        int pausa = r.pausaMinutos() == null ? PreparacaoEstagio.PAUSA_POR_OMISSAO : r.pausaMinutos();
        BigDecimal semanais = PreparacaoEstagio.horasSemanais(r.horaEntrada(), r.horaSaida(), pausa, e.getDiasTrabalho());
        exigirSemChoqueComAcompanhamento(e, e.getDiasTrabalho(), r.horaEntrada(), r.horaSaida());
        String antes = horario(e.getHoraEntrada(), e.getHoraSaida());
        e.setHoraEntrada(r.horaEntrada());
        e.setHoraSaida(r.horaSaida());
        e.setPausaMinutos(pausa);
        e.setHorasSemanais(semanais);
        OrigemEstagio origem = acesso.ehSupervisor(e, autor) ? OrigemEstagio.SUPERVISOR
                : acesso.ehAcompanhante(e, autor) ? OrigemEstagio.ORIENTADOR : OrigemEstagio.EMPRESA;
        historico.registar(e, EventoEstagio.HORARIO_ALTERADO, origem, usuarioAtual.usuario(autor),
                antes + " → " + horario(r.horaEntrada(), r.horaSaida()));
        if (e.isInterno()) {
            if (e.getEstado() == EstadoEstagio.EM_CURSO && antesPorDia != null) {
                recalculo.recalcular(e, usuarioAtual.usuario(autor), antesPorDia, hoje());
            } else {
                recalculo.recalcular(e, usuarioAtual.usuario(autor));
            }
        }
        return consulta.paraResponse(e, autor);
    }

    /** Empresa, durante o estágio. O supervisor anterior deixa de ver o estágio. */
    @Transactional
    public EstagioResponse trocarSupervisor(Long id, SupervisorRequest r, Authentication autor) {
        Estagio e = acesso.daEmpresa(id, autor);
        exigirEmCurso(e);
        Supervisor novo = supervisorDaEmpresa(e, r.supervisorId());
        String antes = e.getSupervisor() == null ? "—" : e.getSupervisor().getUsuario().getNomeCompleto();
        e.setSupervisor(novo);
        historico.registar(e, EventoEstagio.SUPERVISOR_TROCADO, OrigemEstagio.EMPRESA, usuarioAtual.usuario(autor),
                antes + " → " + novo.getUsuario().getNomeCompleto());
        return consulta.paraResponse(e, autor);
    }

    @Transactional
    public EstagioResponse mudarDataFim(Long id, DataFimRequest r, Authentication autor) {
        // No estágio externo ou interno a empresa não tem conta: é o orientador quem regista o prolongamento.
        boolean orientador = UsuarioAtual.temPapel(autor, "ORIENTADOR");
        Estagio e = orientador ? doOrientadorQueAcompanha(id, autor) : acesso.daEmpresa(id, autor);
        exigirEmCurso(e);
        if (r.dataFim().isBefore(hoje())) {
            throw new RegraNegocioException("A data de fim não pode ser anterior a hoje.");
        }
        preparacao.validarDatas(e.getDataInicio(), r.dataFim());
        LocalDate antes = e.getDataFim();
        e.setDataFim(r.dataFim());
        historico.registar(e, EventoEstagio.DATA_FIM_ALTERADA, orientador ? OrigemEstagio.ORIENTADOR : OrigemEstagio.EMPRESA,
                usuarioAtual.usuario(autor),
                antes + " → " + r.dataFim());
        return consulta.paraResponse(e, autor);
    }

    /** Coordenação: orientador ativo da instituição do estudante. */
    @Transactional
    public EstagioResponse atribuirOrientador(Long id, OrientadorRequest r, Authentication autor) {
        Estagio e = acesso.daCoordenacao(id, autor);
        if (e.getEstado().finalizado()) {
            throw new RegraNegocioException(ESTADO_INVALIDO);
        }
        Long instituicao = e.getEstudante().getInstituicao() == null ? null
                : e.getEstudante().getInstituicao().getId();
        Orientador orientador = orientadorRepository.findByIdAndUsuario_Instituicao_Id(r.orientadorId(), instituicao)
                .filter(o -> Boolean.TRUE.equals(o.getUsuario().getContaAtiva()))
                .orElseThrow(() -> new RegraNegocioException(
                        "O orientador tem de ser um orientador ativo da instituição do estudante."));
        e.setOrientador(orientador);
        historico.registar(e, EventoEstagio.ORIENTADOR_ATRIBUIDO, OrigemEstagio.COORDENACAO,
                usuarioAtual.usuario(autor), orientador.getUsuario().getNomeCompleto());
        return consulta.paraResponse(e, autor);
    }

    private static String horario(LocalTime entrada, LocalTime saida) {
        return (entrada == null ? "—" : entrada) + "–" + (saida == null ? "—" : saida);
    }

    private Supervisor supervisorDaEmpresa(Estagio e, Long supervisorId) {
        return supervisorRepository.findByIdAndEmpresa_Id(supervisorId, e.getEmpresa().getId())
                .filter(s -> Boolean.TRUE.equals(s.getUsuario().getContaAtiva()))
                .orElseThrow(() -> new RegraNegocioException(
                        "O supervisor tem de ser um supervisor ativo da sua empresa."));
    }

    private static void exigirEmCurso(Estagio e) {
        if (e.getEstado() != EstadoEstagio.EM_CURSO) {
            throw new RegraNegocioException(ESTADO_INVALIDO);
        }
    }

    private LocalDate hoje() {
        return LocalDate.now(relogio.withZone(RegrasVaga.LUANDA));
    }
}
