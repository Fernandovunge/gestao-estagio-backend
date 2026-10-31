package com.insutec.gestao_estagios.estagios.service;

import com.insutec.gestao_estagios.estagios.EstagiosProperties;
import com.insutec.gestao_estagios.estagios.dto.MarcacaoRequest;
import com.insutec.gestao_estagios.estagios.dto.PresencaHojeResponse;
import com.insutec.gestao_estagios.estagios.dto.RegistoResponse;
import com.insutec.gestao_estagios.estagios.dto.SaidaManualRequest;
import com.insutec.gestao_estagios.estagios.dto.SaidaRequest;
import com.insutec.gestao_estagios.estagios.entity.Aviso;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.entity.EstadoRegisto;
import com.insutec.gestao_estagios.estagios.entity.Estagio;
import com.insutec.gestao_estagios.estagios.entity.RegistoDiario;
import com.insutec.gestao_estagios.estagios.repository.DiaEspecialRepository;
import com.insutec.gestao_estagios.estagios.repository.RegistoDiarioRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoDuplicadoException;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;

/**
 * Marcação do dia com a hora do servidor (spec da Fase 5, §2, D4–D5):
 * "Cheguei" abre o registo, "Saí" fecha-o com as atividades e calcula as horas.
 */
@Service
public class PresencaService {

    private static final BigDecimal MEIA_HORA = new BigDecimal("0.5");

    private final AcessoEstagio acesso;
    private final RegistoDiarioRepository registoRepository;
    private final DiaEspecialRepository diaRepository;
    private final RegistoService registoService;
    private final EstagiosProperties propriedades;
    private final Clock relogio;

    public PresencaService(AcessoEstagio acesso, RegistoDiarioRepository registoRepository,
                           DiaEspecialRepository diaRepository, RegistoService registoService,
                           EstagiosProperties propriedades, Clock relogio) {
        this.acesso = acesso;
        this.registoRepository = registoRepository;
        this.diaRepository = diaRepository;
        this.registoService = registoService;
        this.propriedades = propriedades;
        this.relogio = relogio;
    }

    /** "Cheguei": cria o registo do dia em ABERTO, com o horário em vigor copiado. */
    @Transactional
    public RegistoResponse entrada(Long estagioId, MarcacaoRequest m, Authentication autor) {
        Estagio e = acesso.doEstudante(estagioId, autor);
        Instant agora = Instant.now(relogio);
        LocalDate hoje = LocalDate.ofInstant(agora, RegrasVaga.LUANDA);

        if (e.getEstado() != EstadoEstagio.EM_CURSO) {
            throw new RegraNegocioException("O estágio não está em curso.");
        }
        if (e.getInicioEfetivo() == null || hoje.isBefore(e.getInicioEfetivo()) || hoje.isAfter(e.getDataFim())) {
            throw new RegraNegocioException("Hoje não está dentro do período do estágio.");
        }
        if (diaRepository.findByEstagio_IdAndData(e.getId(), hoje).isPresent()) {
            throw new RegraNegocioException("Hoje está marcado como dia especial.");
        }
        if (registoRepository.findByEstagio_IdAndData(e.getId(), hoje).isPresent()) {
            throw new RecursoDuplicadoException("Já marcou a entrada hoje.");
        }

        RegistoDiario r = new RegistoDiario();
        r.setEstagio(e);
        r.setData(hoje);
        r.setEstado(EstadoRegisto.ABERTO);
        r.setNoPrazo(true);
        r.setSubmetidoEm(agora);
        r.setEntradaEm(agora);
        r.setHoraEntradaPrevista(e.getHoraEntrada());
        r.setHoraSaidaPrevista(e.getHoraSaida());
        r.setPausaMinutos(e.getPausaMinutos());
        r.setAvisos(Avisos.daEntrada(e, r, agora, m == null ? null : m.latitude(), m == null ? null : m.longitude(),
                m == null ? null : m.precisaoMetros(), propriedades.getToleranciaMinutos()));
        // Privacidade: as coordenadas só ficam guardadas nos dias em que o local é verificado.
        if (m != null && Avisos.verificaLocal(e, r)) {
            r.setEntradaLatitude(m.latitude());
            r.setEntradaLongitude(m.longitude());
            r.setEntradaDistanciaMetros(Avisos.distancia(e, m.latitude(), m.longitude()));
        }
        try {
            r = registoRepository.saveAndFlush(r);
        } catch (DataIntegrityViolationException ex) {
            throw new RecursoDuplicadoException("Já marcou a entrada hoje.");
        }
        return registoService.paraResponse(r);
    }

    /** "Saí": fecha o registo ABERTO de hoje. */
    @Transactional
    public RegistoResponse saida(Long estagioId, SaidaRequest s, Authentication autor) {
        Estagio e = acesso.doEstudante(estagioId, autor);
        Instant agora = Instant.now(relogio);
        LocalDate hoje = LocalDate.ofInstant(agora, RegrasVaga.LUANDA);
        RegistoDiario r = registoRepository.findByEstagio_IdAndData(e.getId(), hoje)
                .filter(x -> x.getEstado() == EstadoRegisto.ABERTO)
                .orElseThrow(() -> new RegraNegocioException("Ainda não marcou a entrada hoje."));

        fechar(r, agora, s.atividades(), s.tarefaIds());
        if (Avisos.verificaLocal(e, r)) {
            r.setSaidaLatitude(s.latitude());
            r.setSaidaLongitude(s.longitude());
            r.setSaidaDistanciaMetros(Avisos.distancia(e, s.latitude(), s.longitude()));
        }
        r.getAvisos().addAll(Avisos.daSaida(e, r, agora, s.latitude(), s.longitude(), s.precisaoMetros(),
                propriedades.getToleranciaMinutos()));
        return registoService.paraResponse(registoRepository.save(r));
    }

    /** Saída esquecida: hora escrita à mão, dentro do prazo de registo do dia. */
    @Transactional
    public RegistoResponse saidaManual(Long registoId, SaidaManualRequest s, Authentication autor) {
        RegistoDiario r = registoRepository.findById(registoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Registo não encontrado."));
        try {
            acesso.doEstudante(r.getEstagio().getId(), autor);
        } catch (RecursoNaoEncontradoException ex) {
            throw new RecursoNaoEncontradoException("Registo não encontrado.");
        }
        if (r.getEstado() != EstadoRegisto.ABERTO) {
            throw new RegraNegocioException("Só é possível registar a saída de um dia em aberto.");
        }
        LocalDate hoje = LocalDate.now(relogio.withZone(RegrasVaga.LUANDA));
        if (hoje.isAfter(r.getData().plusDays(propriedades.getPrazoRegistoDias()))) {
            throw new RegraNegocioException("O prazo para registar este dia terminou.");
        }
        Instant saida = r.getData().atTime(s.horaSaida()).atZone(RegrasVaga.LUANDA).toInstant();
        if (!saida.isAfter(r.getEntradaEm())) {
            throw new RegraNegocioException("A hora de saída tem de ser depois da entrada.");
        }
        if (saida.isAfter(Instant.now(relogio))) {
            throw new RegraNegocioException("A hora de saída não pode ser no futuro.");
        }
        fechar(r, saida, s.atividades(), s.tarefaIds());
        r.getAvisos().add(Aviso.SAIDA_MANUAL);
        r.getAvisos().addAll(Avisos.saidaAntecipada(r.getEstagio(), r, saida, propriedades.getToleranciaMinutos()));
        return registoService.paraResponse(registoRepository.save(r));
    }

    @Transactional(readOnly = true)
    public PresencaHojeResponse hoje(Long estagioId, Authentication autor) {
        Estagio e = acesso.paraLeitura(estagioId, autor);
        LocalDate hoje = LocalDate.now(relogio.withZone(RegrasVaga.LUANDA));
        boolean diaDeTrabalho = e.getDiasTrabalho() != null && e.getDiasTrabalho().contains(hoje.getDayOfWeek());
        boolean especial = diaRepository.findByEstagio_IdAndData(e.getId(), hoje).isPresent();
        RegistoResponse registo = registoRepository.findByEstagio_IdAndData(e.getId(), hoje)
                .map(registoService::paraResponse)
                .orElse(null);
        return new PresencaHojeResponse(hoje, diaDeTrabalho, especial, registo);
    }

    private void fechar(RegistoDiario r, Instant saida, String atividades, java.util.List<Long> tarefaIds) {
        BigDecimal horas = CalculoHoras.horasDoDia(r.getEntradaEm(), saida, r.getPausaMinutos());
        if (horas.compareTo(MEIA_HORA) < 0) {
            throw new RegraNegocioException("Esteve menos de meia hora; não é possível fechar o dia.");
        }
        if (r.getAvisos() == null) {
            r.setAvisos(EnumSet.noneOf(Aviso.class));
        }
        r.setSaidaEm(saida);
        r.setHoras(horas);
        r.setAtividades(atividades.trim());
        r.setTarefas(registoService.tarefas(tarefaIds, r.getEstagio(), r));
        r.setEstado(EstadoRegisto.SUBMETIDO);
        r.setSubmetidoEm(saida);
    }
}
