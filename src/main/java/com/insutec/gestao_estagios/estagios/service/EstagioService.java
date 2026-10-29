package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.dto.DataFimRequest;
import com.insutec.gestao_estagios.estagios.dto.EstagioResponse;
import com.insutec.gestao_estagios.estagios.dto.OrientadorRequest;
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
    private final EstagiosProperties propriedades;
    private final Clock relogio;

    public EstagioService(AcessoEstagio acesso, SupervisorRepository supervisorRepository,
                          OrientadorRepository orientadorRepository, HistoricoEstagios historico,
                          ConsultaEstagioService consulta, UsuarioAtual usuarioAtual,
                          EstagiosProperties propriedades, Clock relogio) {
        this.acesso = acesso;
        this.supervisorRepository = supervisorRepository;
        this.orientadorRepository = orientadorRepository;
        this.historico = historico;
        this.consulta = consulta;
        this.usuarioAtual = usuarioAtual;
        this.propriedades = propriedades;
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
        validarDatas(r.dataInicio(), r.dataFim());
        LocalDate confirmacao = LocalDate.ofInstant(e.getConfirmadoEm(), RegrasVaga.LUANDA);
        if (r.dataInicio().isBefore(confirmacao)) {
            throw new RegraNegocioException("A data de início não pode ser anterior à confirmação da candidatura.");
        }
        if (new HashSet<>(r.diasTrabalho()).size() != r.diasTrabalho().size()) {
            throw new RegraNegocioException("Os dias de trabalho não podem repetir-se.");
        }

        e.setSupervisor(supervisor);
        e.setDataInicio(r.dataInicio());
        e.setDataFim(r.dataFim());
        e.setHorasSemanais(r.horasSemanais());
        e.setDiasTrabalho(EnumSet.copyOf(r.diasTrabalho()));
        historico.registar(e, EventoEstagio.PREPARADO, OrigemEstagio.EMPRESA, usuarioAtual.usuario(autor), null);
        return consulta.paraResponse(e);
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
        return consulta.paraResponse(e);
    }

    @Transactional
    public EstagioResponse mudarDataFim(Long id, DataFimRequest r, Authentication autor) {
        Estagio e = acesso.daEmpresa(id, autor);
        exigirEmCurso(e);
        if (r.dataFim().isBefore(hoje())) {
            throw new RegraNegocioException("A data de fim não pode ser anterior a hoje.");
        }
        validarDatas(e.getDataInicio(), r.dataFim());
        LocalDate antes = e.getDataFim();
        e.setDataFim(r.dataFim());
        historico.registar(e, EventoEstagio.DATA_FIM_ALTERADA, OrigemEstagio.EMPRESA, usuarioAtual.usuario(autor),
                antes + " → " + r.dataFim());
        return consulta.paraResponse(e);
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
        return consulta.paraResponse(e);
    }

    private Supervisor supervisorDaEmpresa(Estagio e, Long supervisorId) {
        return supervisorRepository.findByIdAndEmpresa_Id(supervisorId, e.getEmpresa().getId())
                .filter(s -> Boolean.TRUE.equals(s.getUsuario().getContaAtiva()))
                .orElseThrow(() -> new RegraNegocioException(
                        "O supervisor tem de ser um supervisor ativo da sua empresa."));
    }

    private void validarDatas(LocalDate inicio, LocalDate fim) {
        if (!fim.isAfter(inicio)) {
            throw new RegraNegocioException("A data de fim tem de ser depois da data de início.");
        }
        if (fim.isAfter(inicio.plusMonths(propriedades.getDuracaoMaximaMeses()))) {
            throw new RegraNegocioException("O estágio não pode durar mais de "
                    + propriedades.getDuracaoMaximaMeses() + " meses.");
        }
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
