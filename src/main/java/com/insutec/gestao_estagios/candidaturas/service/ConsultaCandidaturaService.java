package com.insutec.gestao_estagios.candidaturas.service;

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

import java.util.List;

/**
 * Consultas de candidaturas. O estudante nunca recebe as observações
 * internas da empresa (nem na candidatura, nem no histórico).
 */
@Service
@Transactional(readOnly = true)
public class ConsultaCandidaturaService {

    private final AcessoCandidatura acesso;
    private final CandidaturaRepository candidaturaRepository;
    private final CandidaturaMapper mapper;
    private final UsuarioAtual usuarioAtual;
    private final EmpresaAtual empresaAtual;
    private final ContaService contaService;
    private final PerfilEstudanteService perfilService;
    private final CvService cvService;

    public ConsultaCandidaturaService(AcessoCandidatura acesso, CandidaturaRepository candidaturaRepository,
                                      CandidaturaMapper mapper, UsuarioAtual usuarioAtual,
                                      EmpresaAtual empresaAtual, ContaService contaService,
                                      PerfilEstudanteService perfilService, CvService cvService) {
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

    public Page<CandidaturaResponse> daInstituicao(EstadoCandidatura estado, Long vagaId, Long estudanteId,
                                                   Pageable pageable, Authentication autor) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        return candidaturaRepository.daInstituicao(instituicaoId, estado, vagaId, estudanteId, pageable)
                .map(mapper::completa);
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
