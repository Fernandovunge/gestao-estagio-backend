package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.candidaturas.service.EncerramentoCandidaturas;
import com.insutec.gestao_estagios.cursos.entity.PlanoCurso;
import com.insutec.gestao_estagios.cursos.service.PlanoCursoService;
import com.insutec.gestao_estagios.empresas.service.EmpresaInterna;
import com.insutec.gestao_estagios.estagios.dto.EstagioResponse;
import com.insutec.gestao_estagios.estagios.dto.NovoInternoRequest;
import com.insutec.gestao_estagios.estagios.dto.PrevisaoInternoRequest;
import com.insutec.gestao_estagios.estagios.dto.PrevisaoInternoResponse;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.EventoEstagio;
import com.insutec.gestao_estagios.estagios.entity.OrigemEstagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.repository.EstudanteRepository;
import com.insutec.gestao_estagios.externos.entity.EstadoPedidoExterno;
import com.insutec.gestao_estagios.externos.eventos.PedidoExternoMudou;
import com.insutec.gestao_estagios.externos.repository.PedidoEstagioExternoRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.orientadores.entity.Orientador;
import com.insutec.gestao_estagios.orientadores.repository.OrientadorRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** A coordenação cria o estágio interno com o plano do curso (spec 2026-11-23, secção 2). */
@Service
public class EstagioInternoService {

    static final String RETIRADA = "Retirada: o estudante tem um estágio interno.";
    static final String PEDIDO_EXTERNO = "O estudante passou a ter um estágio interno.";
    private static final DateTimeFormatter DD_MM = DateTimeFormatter.ofPattern("dd/MM");

    private final EstudanteRepository estudantes;
    private final OrientadorRepository orientadores;
    private final EstagioRepository estagios;
    private final PlanoCursoService planosCurso;
    private final PlanoEstagioService planoEstagio;
    private final EmpresaInterna empresaInterna;
    private final PreparacaoEstagio preparacao;
    private final EncerramentoCandidaturas encerramento;
    private final HistoricoEstagios historico;
    private final ConsultaEstagioService consulta;
    private final ContaService contaService;
    private final UsuarioAtual usuarioAtual;
    private final AvaliacaoProperties avaliacao;
    private final PedidoEstagioExternoRepository pedidosExternos;
    private final ApplicationEventPublisher eventos;
    private final Clock relogio;

    public EstagioInternoService(EstudanteRepository estudantes, OrientadorRepository orientadores, EstagioRepository estagios,
                                 PlanoCursoService planosCurso, PlanoEstagioService planoEstagio, EmpresaInterna empresaInterna,
                                 PreparacaoEstagio preparacao, EncerramentoCandidaturas encerramento, HistoricoEstagios historico,
                                 ConsultaEstagioService consulta, ContaService contaService, UsuarioAtual usuarioAtual,
                                 AvaliacaoProperties avaliacao,
                                 PedidoEstagioExternoRepository pedidosExternos, ApplicationEventPublisher eventos, Clock relogio) {
        this.estudantes = estudantes;
        this.orientadores = orientadores;
        this.estagios = estagios;
        this.planosCurso = planosCurso;
        this.planoEstagio = planoEstagio;
        this.empresaInterna = empresaInterna;
        this.preparacao = preparacao;
        this.encerramento = encerramento;
        this.historico = historico;
        this.consulta = consulta;
        this.contaService = contaService;
        this.usuarioAtual = usuarioAtual;
        this.avaliacao = avaliacao;
        this.pedidosExternos = pedidosExternos;
        this.eventos = eventos;
        this.relogio = relogio;
    }

    @Transactional(readOnly = true)
    public PrevisaoInternoResponse previsao(PrevisaoInternoRequest r, Authentication autor) {
        Estudante est = estudanteDaInstituicao(r.estudanteId(), autor);
        PlanoCurso plano = planoDoCurso(est);
        int pausa = r.pausaMinutos() == null ? PreparacaoEstagio.PAUSA_POR_OMISSAO : r.pausaMinutos();
        EnumSet<DayOfWeek> dias = EnumSet.copyOf(r.diasTrabalho());
        PreparacaoEstagio.horasSemanais(r.horaEntrada(), r.horaSaida(), pausa, dias);
        BigDecimal porDia = PrazosPorHoras.horasPorDia(r.horaEntrada(), r.horaSaida(), pausa);
        return new PrevisaoInternoResponse(dataFimProposta(plano, r.dataInicio(), dias, porDia), total(plano));
    }

    @Transactional
    public EstagioResponse criar(NovoInternoRequest r, Authentication autor) {
        Estudante est = estudanteDaInstituicao(r.estudanteId(), autor);
        if (estagios.existsByEstudante_IdAndEstadoNot(est.getId(), EstadoEstagio.INTERROMPIDO)) {
            throw new RegraNegocioException("O estudante já tem um estágio.");
        }
        PlanoCurso plano = planoDoCurso(est);
        Orientador orientador = orientadores.findByIdAndUsuario_Instituicao_Id(r.orientadorId(), est.getInstituicao().getId())
                .filter(o -> Boolean.TRUE.equals(o.getUsuario().getContaAtiva()))
                .orElseThrow(() -> new RegraNegocioException(
                        "O orientador tem de ser um orientador ativo da instituição do estudante."));

        // Primeiro o fim do plano (mensagem própria); as 80 h e o resto do horário valida a preparação.
        var h = r.horario();
        int pausa = h.pausaMinutos() == null ? PreparacaoEstagio.PAUSA_POR_OMISSAO : h.pausaMinutos();
        EnumSet<DayOfWeek> dias = EnumSet.copyOf(h.diasTrabalho());
        BigDecimal porDia = PrazosPorHoras.horasPorDia(h.horaEntrada(), h.horaSaida(), pausa);
        if (porDia.signum() > 0) {
            LocalDate fimDoPlano = fimDoPlano(plano, h.dataInicio(), dias, porDia);
            if (h.dataFim().isBefore(fimDoPlano)) {
                throw new RegraNegocioException("Com este horário, as " + horas(total(plano)) + " h do plano só terminam a "
                        + fimDoPlano.format(DD_MM) + ".");
            }
        }
        PreparacaoEstagio.Horario horario = preparacao.validar(h);

        Estagio e = new Estagio();
        e.setInterno(true);
        e.setEstudante(est);
        e.setEmpresa(empresaInterna.daInstituicao(est.getInstituicao()));
        e.setOrientador(orientador);
        e.setSetor(r.setor().trim());
        e.setEstado(EstadoEstagio.EM_PREPARACAO);
        e.setConfirmadoEm(relogio.instant());
        // Foi a coordenação que definiu o horário: não há confirmação do orientador.
        e.setHorarioConfirmadoEm(relogio.instant());
        preparacao.aplicar(e, horario);
        Estagio guardado = estagios.save(e);

        var quem = usuarioAtual.usuario(autor);
        planoEstagio.copiarPlanoDoCurso(guardado, plano, quem);
        historico.registar(guardado, EventoEstagio.CRIADO, OrigemEstagio.COORDENACAO, quem, "Estágio interno: " + guardado.getSetor());
        encerramento.retirarAtivasDoEstudante(est.getId(), RETIRADA);
        rejeitarPedidoExternoPendente(est, quem);
        return consulta.paraResponse(guardado, autor);
    }

    /** Um pedido de estágio externo por decidir deixa de fazer sentido: fica rejeitado e o estudante é avisado. */
    private void rejeitarPedidoExternoPendente(Estudante est, Usuario quem) {
        pedidosExternos.findByEstudante_IdOrderByCriadoEmDesc(est.getId()).stream()
                .filter(p -> p.getEstado() == EstadoPedidoExterno.PENDENTE)
                .forEach(p -> {
                    p.setEstado(EstadoPedidoExterno.REJEITADO);
                    p.setMotivoRejeicao(PEDIDO_EXTERNO);
                    p.setDecididoPor(quem);
                    p.setDecididoEm(relogio.instant());
                    eventos.publishEvent(new PedidoExternoMudou(p.getId(), quem.getId()));
                });
    }

    /** O mais tarde de dois dias de trabalho: o fim do plano e o dia em que se completam as horas mínimas. */
    public LocalDate dataFimProposta(PlanoCurso p, LocalDate inicio, Set<DayOfWeek> dias, BigDecimal horasPorDia) {
        LocalDate fimDoPlano = fimDoPlano(p, inicio, dias, horasPorDia);
        LocalDate minimas = PrazosPorHoras.diaEmQueCompleta(inicio, dias, horasPorDia, Set.of(),
                BigDecimal.valueOf(avaliacao.getHorasMinimas()));
        return fimDoPlano.isAfter(minimas) ? fimDoPlano : minimas;
    }

    private static LocalDate fimDoPlano(PlanoCurso p, LocalDate inicio, Set<DayOfWeek> dias, BigDecimal horasPorDia) {
        List<BigDecimal> horas = p.getModulos().stream().map(m -> m.getHoras()).toList();
        return PrazosPorHoras.modulos(inicio, dias, horasPorDia, Set.of(), horas).getLast().prazo();
    }

    private static BigDecimal total(PlanoCurso p) {
        return p.getModulos().stream().map(m -> m.getHoras()).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String horas(BigDecimal h) {
        return h.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private PlanoCurso planoDoCurso(Estudante est) {
        if (est.getCurso() == null) {
            throw new RegraNegocioException("O curso deste estudante ainda não tem plano do curso.");
        }
        return planosCurso.planoDoCurso(est.getCurso().getId())
                .filter(p -> !p.getModulos().isEmpty())
                .orElseThrow(() -> new RegraNegocioException("O curso deste estudante ainda não tem plano do curso."));
    }

    private Estudante estudanteDaInstituicao(Long id, Authentication autor) {
        Long inst = contaService.instituicaoDoAutor(autor).getId();
        return estudantes.findById(id)
                .filter(s -> s.getInstituicao() != null && s.getInstituicao().getId().equals(inst))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Estudante não encontrado."));
    }
}
