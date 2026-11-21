package com.insutec.gestao_estagios.externos.service;

import com.insutec.gestao_estagios.anoletivo.entity.AnoLetivo;
import com.insutec.gestao_estagios.anoletivo.repository.AnoLetivoRepository;
import com.insutec.gestao_estagios.avaliacao.AvaliacaoProperties;
import com.insutec.gestao_estagios.empresas.service.Nif;
import com.insutec.gestao_estagios.estagios.entity.EstadoEstagio;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.estagios.service.PreparacaoEstagio;
import com.insutec.gestao_estagios.estudantes.entity.Estudante;
import com.insutec.gestao_estagios.estudantes.service.EstudanteAtual;
import com.insutec.gestao_estagios.externos.dto.PedidoExternoRequest;
import com.insutec.gestao_estagios.externos.dto.PedidoExternoResponse;
import com.insutec.gestao_estagios.externos.entity.EstadoPedidoExterno;
import com.insutec.gestao_estagios.externos.entity.PedidoEstagioExterno;
import com.insutec.gestao_estagios.externos.eventos.PedidoExternoMudou;
import com.insutec.gestao_estagios.externos.repository.PedidoEstagioExternoRepository;
import com.insutec.gestao_estagios.shared.armazenamento.ArmazenamentoFicheiros;
import com.insutec.gestao_estagios.shared.armazenamento.RespostaFicheiro;
import com.insutec.gestao_estagios.shared.armazenamento.ValidadorPdf;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.shared.exception.RegraNegocioException;
import com.insutec.gestao_estagios.vagas.service.RegrasVaga;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/** O estudante regista um estágio numa empresa fora do sistema (spec 2026-11-01, Parte 2). */
@Service
public class PedidoExternoService {

    static final String PASTA = "externos";
    /** Teto de horas por dia do período (como o máximo de um registo diário). */
    static final int HORAS_POR_DIA = 12;

    private final PedidoEstagioExternoRepository repositorio;
    private final EstudanteAtual estudanteAtual;
    private final EstagioRepository estagioRepository;
    private final ArmazenamentoFicheiros armazenamento;
    private final PreparacaoEstagio preparacao;
    private final AnoLetivoRepository anosLetivos;
    private final AvaliacaoProperties avaliacao;
    private final Clock relogio;
    private final ApplicationEventPublisher eventos;

    public PedidoExternoService(PedidoEstagioExternoRepository repositorio, EstudanteAtual estudanteAtual,
                                EstagioRepository estagioRepository, ArmazenamentoFicheiros armazenamento,
                                PreparacaoEstagio preparacao, AnoLetivoRepository anosLetivos,
                                AvaliacaoProperties avaliacao, Clock relogio, ApplicationEventPublisher eventos) {
        this.anosLetivos = anosLetivos;
        this.avaliacao = avaliacao;
        this.eventos = eventos;
        this.repositorio = repositorio;
        this.estudanteAtual = estudanteAtual;
        this.estagioRepository = estagioRepository;
        this.armazenamento = armazenamento;
        this.preparacao = preparacao;
        this.relogio = relogio;
    }

    @Transactional
    public PedidoExternoResponse criar(PedidoExternoRequest r, MultipartFile comprovativo, MultipartFile relatorio,
                                       Authentication autor) {
        Estudante estudante = estudanteAtual.obter(autor);
        if (estagioRepository.existsByEstudante_IdAndEstadoNot(estudante.getId(), EstadoEstagio.INTERROMPIDO)) {
            throw new RegraNegocioException("Já tem um estágio.");
        }
        if (repositorio.existsByEstudante_IdAndEstadoIn(estudante.getId(), Set.of(EstadoPedidoExterno.PENDENTE))) {
            throw new RegraNegocioException("Já tem um pedido por decidir.");
        }
        boolean temRelatorio = relatorio != null && !relatorio.isEmpty();
        String nif = Nif.de(r.empresaNif());
        PreparacaoEstagio.Horario h = null;
        if (r.ehConcluido()) {
            validarConcluido(r, temRelatorio, estudante);
        } else {
            if (r.horasTotais() != null || r.dataInicio() != null || r.dataFim() != null || temRelatorio) {
                throw new RegraNegocioException("Estes dados só se indicam num estágio já concluído.");
            }
            if (r.horario() == null) {
                throw new RegraNegocioException("Indique as datas e o horário do estágio.");
            }
            h = preparacao.validar(r.horario());
        }

        PedidoEstagioExterno p = new PedidoEstagioExterno();
        p.setEstudante(estudante);
        p.setEmpresaNome(r.empresaNome().trim());
        p.setEmpresaNif(nif);
        p.setEmpresaContacto(contacto(r.empresaContacto()));
        p.setEmpresaLocalidade(vazioANulo(r.empresaLocalidade()));
        p.setEmpresaSetor(vazioANulo(r.empresaSetor()));
        p.setEmpresaTipo(vazioANulo(r.empresaTipo()));
        p.setResponsavelNome(vazioANulo(r.responsavelNome()));
        p.setResponsavelCargo(vazioANulo(r.responsavelCargo()));
        if (h != null) {
            p.setDataInicio(h.inicio());
            p.setDataFim(h.fim());
            p.setModalidade(h.modalidade());
            p.setDiasTrabalho(h.dias());
            p.setDiasPresenciais(h.presenciais());
            p.setHoraEntrada(h.entrada());
            p.setHoraSaida(h.saida());
            p.setPausaMinutos(h.pausa());
            p.setLocal(h.local());
        } else {
            p.setConcluido(true);
            p.setDataInicio(r.dataInicio());
            p.setDataFim(r.dataFim());
            p.setHorasTotais(r.horasTotais());
            p.setDiasTrabalho(null);
            p.setDiasPresenciais(null);
            p.setPausaMinutos(null);
            ValidadorPdf.validar(relatorio);
        }
        p.setEstado(EstadoPedidoExterno.PENDENTE);
        p.setComprovativo(armazenamento.guardarPdf(comprovativo, PASTA, estudante.getUsuario()));
        if (p.isConcluido()) {
            p.setRelatorio(armazenamento.guardarPdf(relatorio, PASTA, estudante.getUsuario(),
                    ArmazenamentoFicheiros.LIMITE_RELATORIO_BYTES));
        }
        try {
            // O índice único dos pendentes apanha dois pedidos ao mesmo tempo (o exists acima não chega).
            PedidoEstagioExterno gravado = repositorio.saveAndFlush(p);
            eventos.publishEvent(new PedidoExternoMudou(gravado.getId(), estudante.getUsuario().getId()));
            return PedidoExternoResponse.de(gravado);
        } catch (DataIntegrityViolationException e) {
            throw new RegraNegocioException("Já tem um pedido por decidir.");
        }
    }

    @Transactional(readOnly = true)
    public List<PedidoExternoResponse> meus(Authentication autor) {
        return repositorio.findByEstudante_IdOrderByCriadoEmDesc(estudanteAtual.obter(autor).getId()).stream()
                .map(PedidoExternoResponse::de).toList();
    }

    @Transactional
    public PedidoExternoResponse cancelar(Long id, Authentication autor) {
        PedidoEstagioExterno p = meu(id, autor);
        if (p.getEstado() != EstadoPedidoExterno.PENDENTE) {
            throw new RegraNegocioException("Só pode cancelar um pedido por decidir.");
        }
        p.setEstado(EstadoPedidoExterno.CANCELADO);
        p.setDecididoEm(relogio.instant());
        return PedidoExternoResponse.de(repositorio.save(p));
    }

    @Transactional(readOnly = true)
    public ResponseEntity<Resource> meuComprovativo(Long id, Authentication autor) {
        Long estudanteId = estudanteAtual.obter(autor).getId();
        PedidoEstagioExterno p = repositorio.findById(id)
                .filter(x -> x.getEstudante().getId().equals(estudanteId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido não encontrado."));
        return RespostaFicheiro.pdf(p.getComprovativo(),
                armazenamento.ler(p.getComprovativo()));
    }

    @Transactional(readOnly = true)
    public ResponseEntity<Resource> meuRelatorio(Long id, Authentication autor) {
        Long estudanteId = estudanteAtual.obter(autor).getId();
        PedidoEstagioExterno p = repositorio.findById(id)
                .filter(x -> x.getEstudante().getId().equals(estudanteId) && x.getRelatorio() != null)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido não encontrado."));
        return RespostaFicheiro.pdf(p.getRelatorio(), armazenamento.ler(p.getRelatorio()));
    }

    /** Estágio já concluído: datas no passado, dentro do ano letivo ativo ou do anterior, horas ≥ mínimo, relatório. */
    private void validarConcluido(PedidoExternoRequest r, boolean temRelatorio, Estudante estudante) {
        if (r.horario() != null) {
            throw new RegraNegocioException("Num estágio já concluído não se indica o horário.");
        }
        if (r.dataInicio() == null || r.dataFim() == null) {
            throw new RegraNegocioException("Indique as datas de início e de fim.");
        }
        LocalDate hoje = LocalDate.now(relogio.withZone(RegrasVaga.LUANDA));
        if (!r.dataFim().isBefore(hoje)) {
            throw new RegraNegocioException("A data de fim tem de ser anterior a hoje.");
        }
        if (!r.dataInicio().isBefore(r.dataFim())) {
            throw new RegraNegocioException("A data de início tem de ser anterior à data de fim.");
        }
        if (r.dataFim().isBefore(limiteAnoLetivo(estudante))) {
            throw new RegraNegocioException("Só são aceites estágios terminados no ano letivo atual ou no anterior.");
        }
        if (r.horasTotais() == null || r.horasTotais().signum() <= 0) {
            throw new RegraNegocioException("Indique as horas totais do estágio.");
        }
        if (r.horasTotais().compareTo(BigDecimal.valueOf(avaliacao.getHorasMinimas())) < 0) {
            throw new RegraNegocioException("O estágio tem " + r.horasTotais().stripTrailingZeros().toPlainString()
                    .replace('.', ',') + " horas; o mínimo é " + avaliacao.getHorasMinimas() + ".");
        }
        long maximo = (java.time.temporal.ChronoUnit.DAYS.between(r.dataInicio(), r.dataFim()) + 1) * HORAS_POR_DIA;
        if (r.horasTotais().compareTo(BigDecimal.valueOf(maximo)) > 0) {
            throw new RegraNegocioException("As horas totais não cabem no período indicado (no máximo " + maximo + " horas).");
        }
        if (!temRelatorio) {
            throw new RegraNegocioException("Envie o relatório final.");
        }
    }

    /** O início do ano letivo anterior ao ativo (o mais recente que acaba antes de o ativo começar), ou do ativo. */
    private LocalDate limiteAnoLetivo(Estudante estudante) {
        Long instituicao = estudante.getInstituicao() == null ? null : estudante.getInstituicao().getId();
        AnoLetivo ativo = (instituicao == null ? Optional.<AnoLetivo>empty()
                : anosLetivos.findByInstituicao_IdAndAtivoTrue(instituicao))
                .orElseThrow(() -> new RegraNegocioException("Não há um ano letivo ativo."));
        return anosLetivos.findByInstituicao_IdOrderByInicioDesc(instituicao).stream()
                .filter(a -> a.getFim().isBefore(ativo.getInicio()))
                .map(AnoLetivo::getInicio)
                .findFirst()
                .orElse(ativo.getInicio());
    }

    private PedidoEstagioExterno meu(Long id, Authentication autor) {
        Long estudanteId = estudanteAtual.obter(autor).getId();
        return repositorio.findByIdParaAtualizar(id)
                .filter(p -> p.getEstudante().getId().equals(estudanteId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido não encontrado."));
    }

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern TELEFONE = Pattern.compile("^\\+?[0-9 ()-]{6,30}$");

    /** Email (em minúsculas) ou telefone até 30 caracteres: vai para a ficha da empresa externa. */
    static String contacto(String c) {
        String t = c.trim();
        if (EMAIL.matcher(t).matches() && t.length() <= 254) {
            return t.toLowerCase(Locale.ROOT);
        }
        if (TELEFONE.matcher(t).matches()) {
            return t;
        }
        throw new RegraNegocioException("Indique um email ou um telefone (até 30 caracteres) da empresa.");
    }

    private static String vazioANulo(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
