package com.insutec.gestao_estagios.candidaturas.service;

import com.insutec.gestao_estagios.shared.pesquisa.Pesquisa;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.insutec.gestao_estagios.candidaturas.dto.CandidaturaResponse;
import com.insutec.gestao_estagios.candidaturas.dto.HistoricoResponse;
import com.insutec.gestao_estagios.candidaturas.entity.Candidatura;
import com.insutec.gestao_estagios.candidaturas.entity.EstadoCandidatura;
import com.insutec.gestao_estagios.candidaturas.entity.OrigemTransicao;
import com.insutec.gestao_estagios.candidaturas.repository.CandidaturaRepository;
import com.insutec.gestao_estagios.empresas.service.EmpresaAtual;
import com.insutec.gestao_estagios.estudantes.dto.PerfilEstudanteResponse;
import com.insutec.gestao_estagios.estudantes.service.CvService;
import com.insutec.gestao_estagios.estudantes.service.PerfilEstudanteService;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.shared.seguranca.UsuarioAtual;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import com.insutec.gestao_estagios.anoletivo.repository.AnoLetivoRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import java.util.Arrays;
import java.util.function.Function;
import org.springframework.data.domain.PageRequest;

/**
 * Consultas de candidaturas. O estudante nunca recebe as observações
 * internas da empresa (nem na candidatura, nem no histórico).
 */
@Service
@Transactional(readOnly = true)
public class ConsultaCandidaturaService {

    private static final ZoneId LUANDA = ZoneId.of("Africa/Luanda");
    private static final Instant SEMPRE = Instant.parse("9999-01-01T00:00:00Z");

    private final AcessoCandidatura acesso;
    private final CandidaturaRepository candidaturaRepository;
    private final CandidaturaMapper mapper;
    private final UsuarioAtual usuarioAtual;
    private final EmpresaAtual empresaAtual;
    private final ContaService contaService;
    private final PerfilEstudanteService perfilService;
    private final CvService cvService;
    private final AnoLetivoRepository anos;

    /** Os cartões da lista da coordenação: em aberto, confirmadas e terminadas (todos os outros estados). */
    public static final List<EstadoCandidatura> EM_ABERTO = List.of(EstadoCandidatura.SUBMETIDA,
            EstadoCandidatura.EM_ENTREVISTA, EstadoCandidatura.APROVADA);
    public static final List<EstadoCandidatura> TERMINADAS = Arrays.stream(EstadoCandidatura.values())
            .filter(e -> !EM_ABERTO.contains(e) && e != EstadoCandidatura.CONFIRMADA).toList();

    public ConsultaCandidaturaService(AcessoCandidatura acesso, CandidaturaRepository candidaturaRepository,
                                      CandidaturaMapper mapper, UsuarioAtual usuarioAtual,
                                      EmpresaAtual empresaAtual, ContaService contaService,
                                      PerfilEstudanteService perfilService, CvService cvService,
                                      AnoLetivoRepository anos) {
        this.anos = anos;
        this.acesso = acesso;
        this.candidaturaRepository = candidaturaRepository;
        this.mapper = mapper;
        this.usuarioAtual = usuarioAtual;
        this.empresaAtual = empresaAtual;
        this.contaService = contaService;
        this.perfilService = perfilService;
        this.cvService = cvService;
    }

    public Page<CandidaturaResponse> minhas(EstadoCandidatura estado, Pageable pageable, Authentication autor) {
        return candidaturaRepository.doEstudante(usuarioAtual.id(autor), estado, pageable)
                .map(mapper::paraEstudante);
    }

    /** @param ordenar null (mais recentes primeiro) ou "compatibilidade" */
    public Page<CandidaturaResponse> daEmpresa(Long vagaId, EstadoCandidatura estado, String ordenar,
                                               Pageable pageable, Authentication autor) {
        if (ordenar != null && !ordenar.equals("compatibilidade")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ordenação inválida. Utilize compatibilidade.");
        }
        Long empresaId = empresaAtual.obter(autor).getId();
        Page<Candidatura> pagina = ordenar == null
                ? candidaturaRepository.daEmpresa(empresaId, vagaId, estado, pageable)
                : candidaturaRepository.daEmpresaPorCompatibilidade(empresaId, vagaId, estado, pageable);
        return pagina.map(mapper::completa);
    }

    /**
     * Candidaturas dos estudantes da instituição. Sem estados = todos; {@code de} e {@code ate} são dias de
     * Luanda, os dois incluídos (o ano letivo do painel); null = sem limite.
     */
    public Page<CandidaturaResponse> daInstituicao(FiltroCandidaturas f, Pageable pageable, Authentication autor) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        Collection<EstadoCandidatura> estados = f.estados() == null || f.estados().isEmpty()
                ? List.of(EstadoCandidatura.values()) : f.estados();
        Instant de = f.de() == null ? Instant.EPOCH : f.de().atStartOfDay(LUANDA).toInstant();
        Instant ate = f.ate() == null ? SEMPRE : f.ate().plusDays(1).atStartOfDay(LUANDA).toInstant();
        // O ano letivo (submetidas no ano): só sem datas explícitas, que mandam (as ligações do painel).
        if (f.anoLetivoId() != null && f.de() == null && f.ate() == null) {
            var ano = anos.findByIdAndInstituicao_Id(f.anoLetivoId(), instituicaoId)
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Ano letivo não encontrado."));
            de = ano.getInicio().atStartOfDay(LUANDA).toInstant();
            ate = ano.getFim().plusDays(1).atStartOfDay(LUANDA).toInstant();
        }
        String termo = Pesquisa.like(f.termo());
        return candidaturaRepository.daInstituicao(instituicaoId, estados, f.vagaId(), f.estudanteId(), f.cursoId(),
                        de, ate, termo, f.empresaId(), pageable)
                .map(mapper::completa);
    }

    /** Os números dos cartões: a mesma lista com os estados de cada cartão (igual à lista por construção). */
    public Contagens contagens(FiltroCandidaturas f, Authentication autor) {
        var um = PageRequest.of(0, 1);
        Function<List<EstadoCandidatura>, Long> total = estados -> daInstituicao(
                new FiltroCandidaturas(estados, f.vagaId(), f.estudanteId(), f.cursoId(), f.de(), f.ate(), f.termo(),
                        f.empresaId(), f.anoLetivoId()), um, autor).getTotalElements();
        return new Contagens(total.apply(EM_ABERTO), total.apply(List.of(EstadoCandidatura.CONFIRMADA)), total.apply(TERMINADAS));
    }

    public record Contagens(long emAberto, long confirmadas, long terminadas) {
    }

    /**
     * Filtros da lista de candidaturas da coordenação; null = sem filtro. termo: nome ou número do estudante ou título
     * da vaga; anoLetivoId: submetidas no ano (ignorado com de/ate).
     */
    public record FiltroCandidaturas(List<EstadoCandidatura> estados, Long vagaId, Long estudanteId, Long cursoId,
                                     LocalDate de, LocalDate ate, String termo, Long empresaId, Long anoLetivoId) {
        public FiltroCandidaturas(List<EstadoCandidatura> estados, Long vagaId, Long estudanteId, Long cursoId,
                                  LocalDate de, LocalDate ate) {
            this(estados, vagaId, estudanteId, cursoId, de, ate, null, null, null);
        }
    }

    public CandidaturaResponse detalhe(Long id, Authentication autor) {
        Candidatura c = acesso.paraLeitura(id, autor);
        return ehEstudante(autor) ? mapper.paraEstudante(c) : mapper.completa(c);
    }

    public List<HistoricoResponse> historico(Long id, Authentication autor) {
        Candidatura c = acesso.paraLeitura(id, autor);
        boolean estudante = ehEstudante(autor);
        return c.getHistorico().stream()
                .map(h -> new HistoricoResponse(h.getEstadoAnterior(), h.getEstadoNovo(), h.getOrigem(),
                        estudante && h.getOrigem() == OrigemTransicao.EMPRESA ? null : h.getObservacao(),
                        h.getOcorridoEm()))
                .toList();
    }

    /** Perfil do candidato para a empresa, sem a situação documental. */
    public PerfilEstudanteResponse candidato(Long id, Authentication autor) {
        Candidatura c = acesso.daEmpresa(id, autor);
        return perfilService.obterDoEstudante(c.getEstudante().getId()).semDocumentacao();
    }

    public ResponseEntity<Resource> cvDoCandidato(Long id, Authentication autor) {
        Candidatura c = acesso.daEmpresa(id, autor);
        return cvService.descarregarDoEstudante(c.getEstudante().getId());
    }

    private static boolean ehEstudante(Authentication autor) {
        return UsuarioAtual.temPapel(autor, "ESTUDANTE");
    }
}
