package com.insutec.gestao_estagios.orientadores.service;

import java.util.stream.Collectors;
import java.util.Map;
import java.util.List;
import com.insutec.gestao_estagios.estagios.repository.EstagioRepository;
import com.insutec.gestao_estagios.identity.dto.ContaCriadaResponse;
import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.identity.service.ContaService;
import com.insutec.gestao_estagios.instituicao.entity.Instituicao;
import com.insutec.gestao_estagios.orientadores.dto.CriarOrientadorRequest;
import com.insutec.gestao_estagios.orientadores.dto.OrientadorResponse;
import com.insutec.gestao_estagios.orientadores.entity.Orientador;
import com.insutec.gestao_estagios.orientadores.repository.OrientadorRepository;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import com.insutec.gestao_estagios.identity.service.AlteracaoEmailConsulta;
import com.insutec.gestao_estagios.orientadores.dto.EditarOrientadorRequest;
import com.insutec.gestao_estagios.shared.validacao.Telefone;
import com.insutec.gestao_estagios.shared.validacao.Texto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrientadorService {

    private static final String PAPEL = "ORIENTADOR";

    private final OrientadorRepository orientadorRepository;
    private final UsuarioRepository usuarioRepository;
    private final ContaService contaService;
    private final EstagioRepository estagioRepository;

    private final AlteracaoEmailConsulta emailPendente;

    public OrientadorService(OrientadorRepository orientadorRepository,
                             UsuarioRepository usuarioRepository,
                             ContaService contaService,
                             EstagioRepository estagioRepository,
                             AlteracaoEmailConsulta emailPendente) {
        this.emailPendente = emailPendente;
        this.orientadorRepository = orientadorRepository;
        this.usuarioRepository = usuarioRepository;
        this.contaService = contaService;
        this.estagioRepository = estagioRepository;
    }

    @Transactional
    public ContaCriadaResponse criar(CriarOrientadorRequest request, Authentication autor) {
        Instituicao instituicao = contaService.instituicaoDoAutor(autor);

        ContaService.ContaCriada conta = contaService.criarConta(new ContaService.NovaConta(
                request.nomeCompleto(), request.email(), PAPEL, instituicao));

        Orientador orientador = new Orientador();
        orientador.setUsuario(conta.usuario());
        orientador.setDepartamento(opcional(request.departamento()));
        orientadorRepository.save(orientador);

        return ContaCriadaResponse.de(conta, PAPEL);
    }

    @Transactional(readOnly = true)
    public Page<OrientadorResponse> listar(String termo, Pageable pageable, Authentication autor) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        String pesquisa = termo == null ? "" : termo.trim();
        Page<Orientador> pagina = orientadorRepository.pesquisar(instituicaoId, pesquisa, pageable);
        List<Long> ids = pagina.getContent().stream().map(Orientador::getId).toList();
        // Uma só contagem agrupada para a página inteira.
        Map<Long, Long> ativos = ids.isEmpty() ? Map.of()
                : estagioRepository.contarAtivosPorOrientador(ids).stream()
                        .collect(Collectors.toMap(l -> ((Number) l[0]).longValue(), l -> ((Number) l[1]).longValue()));
        return pagina.map(o -> OrientadorResponse.de(o, ativos.getOrDefault(o.getId(), 0L))
                .comEmailPendente(emailPendente.pendente(o.getId()).orElse(null)));
    }

    @Transactional
    public OrientadorResponse definirAtivo(Long id, boolean ativo, Authentication autor) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        Orientador orientador = orientadorRepository
                .findByIdAndUsuario_Instituicao_Id(id, instituicaoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Orientador não encontrado."));

        orientador.getUsuario().setContaAtiva(ativo);
        usuarioRepository.save(orientador.getUsuario());
        return OrientadorResponse.de(orientador).comEmailPendente(emailPendente.pendente(orientador.getId()).orElse(null));
    }

    @Transactional
    public OrientadorResponse editar(Long id, EditarOrientadorRequest r,
                                     Authentication autor) {
        Long instituicaoId = contaService.instituicaoDoAutor(autor).getId();
        Orientador orientador = orientadorRepository
                .findByIdAndUsuario_Instituicao_Id(id, instituicaoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Orientador não encontrado."));
        orientador.getUsuario().setNomeCompleto(r.nomeCompleto().trim());
        orientador.getUsuario().setTelefone(Telefone.normalizar(r.telefone()));
        orientador.setAreaEspecialidade(Texto.opcional(r.areaEspecialidade()));
        return OrientadorResponse.de(orientador).comEmailPendente(emailPendente.pendente(orientador.getId()).orElse(null));
    }

    /** Resumo para /api/me; null se o utilizador não for orientador. */
    @Transactional(readOnly = true)
    public OrientadorResponse obterResumo(Long usuarioId) {
        return orientadorRepository.findById(usuarioId)
                .map(OrientadorResponse::de)
                .orElse(null);
    }

    private static String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
